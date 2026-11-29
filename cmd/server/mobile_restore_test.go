package main

import (
	"bytes"
	"context"
	"crypto/sha256"
	"encoding/hex"
	"os"
	"path/filepath"
	"reflect"
	"testing"

	"gnotes/internal/db"
	"gnotes/internal/storage"
)

func TestMobileRestore(t *testing.T) {
	runMobileRestoreTests(t, nil)
}

func runMobileRestoreTests(t *testing.T, key []byte) {
	t.Run("older-backup-invalidates-cursors-and-outbox", func(t *testing.T) {
		f := newMobileFixture(t, key)
		t.Setenv("DATABASE_PATH", f.path)
		t.Setenv("GNOTES_DATABASE_KEY_FILE", "")
		t.Setenv("GNOTES_REQUIRE_ENCRYPTION", "")
		t.Setenv("GNOTES_VOLATILE_KEY", "")
		create := mobileCreateInput(t, f)
		createRaw := mobileOperationJSON(t, create)
		mobileOperationAck(t, f, createRaw, f.login)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		sessionBefore := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200)
		var oldDigestKey, oldTokenKey []byte
		if err := db.DB.QueryRow("SELECT digest_key FROM mobile_sync_receipt_keys WHERE epoch=?", f.epoch).Scan(&oldDigestKey); err != nil {
			t.Fatal(err)
		}
		if err := db.DB.QueryRow("SELECT token_key FROM mobile_sync_security WHERE id=1").Scan(&oldTokenKey); err != nil {
			t.Fatal(err)
		}
		backup := filepath.Join(t.TempDir(), "backup.db")
		if len(key) == 0 {
			mustRecoveryExec(t, "VACUUM INTO ?", backup)
		} else if err := storage.Copy(context.Background(), f.path, key, backup, key); err != nil {
			t.Fatal(err)
		}
		beforeBytes, err := os.ReadFile(backup)
		if err != nil {
			t.Fatal(err)
		}
		edit := mobileEditInput(t, create, "1")
		editRaw := mobileOperationJSON(t, edit)
		mobileOperationAck(t, f, editRaw, f.login)
		laterCreate := mobileCreateInput(t, f)
		laterRaw := mobileOperationJSON(t, laterCreate)
		mobileOperationAck(t, f, laterRaw, f.login)
		candidate := filepath.Join(t.TempDir(), "staged.db")
		if err := os.WriteFile(candidate, beforeBytes, 0600); err != nil {
			t.Fatal(err)
		}
		args := []string{"prepare-restore", "--source", candidate}
		if len(key) != 0 {
			keyPath := filepath.Join(t.TempDir(), "test-only.key")
			if err := os.WriteFile(keyPath, []byte(hex.EncodeToString(key)+"\n"), 0600); err != nil {
				t.Fatal(err)
			}
			args = append(args, "--key-file", keyPath)
		}
		if err := runDatabaseCommand(context.Background(), args, &bytes.Buffer{}); err != nil {
			t.Fatal(err)
		}
		if counts := mobileOperationCounts(t); counts[0] != 2 || counts[3] != 3 || counts[4] != 3 {
			t.Fatal("preparing candidate changed the original running database")
		}
		afterBytes, _ := os.ReadFile(backup)
		if sha256.Sum256(beforeBytes) != sha256.Sum256(afterBytes) {
			t.Fatal("restore preparation modified source backup")
		}
		// Publish ONLY the main candidate bytes. This detects an epoch/receipt
		// reset left solely in WAL that a rename-based restorer would lose.
		published := filepath.Join(t.TempDir(), "published.db")
		preparedBytes, err := os.ReadFile(candidate)
		if err != nil {
			t.Fatal(err)
		}
		if err := os.WriteFile(published, preparedBytes, 0600); err != nil {
			t.Fatal(err)
		}
		db.DB.Close()
		if err := db.InitDBWithKey(published, key); err != nil {
			t.Fatal(err)
		}
		session := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200)
		restoredEpoch := session["epoch"].(string)
		if restoredEpoch == f.epoch || session["account_id"] != sessionBefore["account_id"] {
			t.Fatal("restore reused the dataset epoch or changed account identity")
		}
		for _, path := range []string{mobilePrefix + "snapshots/page?token=" + snapshot.Token, mobilePrefix + "changes?cursor=" + snapshot.Cursor} {
			mobileTestError(t, f.request("GET", path, f.login), 409, "epoch_mismatch")
		}
		for _, raw := range []string{createRaw, editRaw, laterRaw} {
			mobileTestError(t, mobileOperationRequest(f, raw, f.login, f.login.csrf), 409, "epoch_mismatch")
		}
		if counts := mobileOperationCounts(t); counts != [5]int64{1, 1, 1, 0, 1} {
			t.Fatalf("old outbox reappeared or restore changed note/version data: %v", counts)
		}
		var snapshots int
		if err := db.DB.QueryRow("SELECT count(*) FROM mobile_sync_snapshots").Scan(&snapshots); err != nil || snapshots != 0 {
			t.Fatal("restored snapshot manifests survived epoch reset")
		}
		var digestKey, tokenKey []byte
		if err := db.DB.QueryRow("SELECT digest_key FROM mobile_sync_receipt_keys WHERE epoch=?", restoredEpoch).Scan(&digestKey); err != nil {
			t.Fatal(err)
		}
		if err := db.DB.QueryRow("SELECT token_key FROM mobile_sync_security WHERE id=1").Scan(&tokenKey); err != nil {
			t.Fatal(err)
		}
		if bytes.Equal(oldDigestKey, digestKey) || !bytes.Equal(oldTokenKey, tokenKey) {
			t.Fatal("receipt key not renewed or token key not retained for explicit epoch rejection")
		}
		f.epoch = restoredEpoch
		note := mobileTestJSON(t, f.request("GET", f.notePath(create["note_id"].(string)), f.login), 200)
		if note["content"] != create["content"] || note["note_id"] != create["note_id"] || note["version"] != "1" {
			t.Fatal("restore changed original note identity/content/version")
		}
		fresh := mobileCreateInput(t, f)
		ack := mobileOperationAck(t, f, mobileOperationJSON(t, fresh), f.login)
		db.DB.Close()
		if err := db.InitDBWithKey(published, key); err != nil {
			t.Fatal(err)
		}
		if got := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200); got["epoch"] != restoredEpoch ||
			!reflect.DeepEqual(ack, mobileOperationAck(t, f, mobileOperationJSON(t, fresh), f.login)) {
			t.Fatal("normal reboot reset restored epoch or lost new receipt")
		}
	})

	t.Run("reset-transaction-rollback-and-live-file-guard", func(t *testing.T) {
		f := newMobileFixture(t, key)
		t.Setenv("GNOTES_DATABASE_KEY_FILE", "")
		t.Setenv("GNOTES_REQUIRE_ENCRYPTION", "")
		t.Setenv("GNOTES_VOLATILE_KEY", "")
		t.Setenv("DATABASE_PATH", f.path)
		var guardKeyArgs []string
		if len(key) != 0 {
			keyPath := filepath.Join(t.TempDir(), "test-guard.key")
			if err := os.WriteFile(keyPath, []byte(hex.EncodeToString(key)+"\n"), 0600); err != nil {
				t.Fatal(err)
			}
			guardKeyArgs = []string{"--key-file", keyPath}
		}
		create := mobileCreateInput(t, f)
		raw := mobileOperationJSON(t, create)
		ack := mobileOperationAck(t, f, raw, f.login)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		mustRecoveryExec(t, `CREATE TRIGGER fail_restore BEFORE INSERT ON mobile_sync_receipt_keys
			BEGIN SELECT RAISE(ABORT,'injected restore failure'); END`)
		if _, err := db.PrepareMobileRestore(context.Background(), db.DB); err == nil {
			t.Fatal("injected restore preparation succeeded")
		}
		if result := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200); result["epoch"] != f.epoch ||
			!reflect.DeepEqual(ack, mobileOperationAck(t, f, raw, f.login)) {
			t.Fatal("failed restore changed epoch, signing key or receipts")
		}
		mobilePageResponse(t, f, snapshot.Token, false, f.login)
		ctx, cancel := context.WithCancel(context.Background())
		cancel()
		if _, err := db.PrepareMobileRestore(ctx, db.DB); err == nil {
			t.Fatal("canceled restore preparation succeeded")
		}
		alias := filepath.Join(t.TempDir(), "alias.db")
		if err := os.Link(f.path, alias); err != nil {
			t.Fatal(err)
		}
		link := filepath.Join(t.TempDir(), "symlink.db")
		if err := os.Symlink(f.path, link); err != nil {
			t.Fatal(err)
		}
		for _, path := range []string{f.path, alias, link} {
			args := append([]string{"prepare-restore", "--source", path}, guardKeyArgs...)
			if err := runDatabaseCommand(context.Background(), args, &bytes.Buffer{}); err == nil {
				t.Fatal("prepare-restore accepted live file or alias")
			}
		}
		if result := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200); result["epoch"] != f.epoch {
			t.Fatal("failed guard changed live epoch")
		}
	})
}
