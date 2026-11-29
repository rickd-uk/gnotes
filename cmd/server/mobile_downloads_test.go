package main

import (
	"context"
	"encoding/base64"
	"encoding/json"
	"fmt"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"gnotes/internal/db"
)

type mobileTestSnapshot struct {
	ID      string    `json:"snapshot_id"`
	Token   string    `json:"page_token"`
	Cursor  string    `json:"changes_cursor"`
	Expires time.Time `json:"expires_at"`
}

func mobileSnapshotRequest(f mobileTestFixture, body string, login testLogin, csrf string) *httptest.ResponseRecorder {
	r := httptest.NewRequest("POST", mobilePrefix+"snapshots", strings.NewReader(body))
	r.Header.Set("Content-Type", "application/json")
	if login.cookie != nil {
		r.AddCookie(login.cookie)
	}
	if csrf != "" {
		r.Header.Set("X-CSRF-Token", csrf)
	}
	w := httptest.NewRecorder()
	f.mux.ServeHTTP(w, r)
	return w
}

func newMobileTestSnapshot(t *testing.T, f mobileTestFixture, login testLogin) mobileTestSnapshot {
	t.Helper()
	w := mobileSnapshotRequest(f, `{"epoch":"`+f.epoch+`"}`, login, login.csrf)
	object := mobileTestJSON(t, w, 201)
	mobileTestKeys(t, object, "snapshot_id", "page_token", "changes_cursor", "expires_at")
	var snapshot mobileTestSnapshot
	if err := json.Unmarshal(w.Body.Bytes(), &snapshot); err != nil || !mobileUUIDPattern.MatchString(snapshot.ID) ||
		len(snapshot.Token) == 0 || len(snapshot.Token) > mobileTokenMaxBytes || len(snapshot.Cursor) == 0 ||
		len(snapshot.Cursor) > mobileTokenMaxBytes || time.Until(snapshot.Expires) < 23*time.Hour || time.Until(snapshot.Expires) > 25*time.Hour {
		t.Fatalf("invalid snapshot metadata: %v", err)
	}
	return snapshot
}

func mobilePageResponse(t *testing.T, f mobileTestFixture, token string, changes bool, login testLogin) (map[string]any, []map[string]any) {
	t.Helper()
	path := mobilePrefix + "snapshots/page?token=" + token
	if changes {
		path = mobilePrefix + "changes?cursor=" + token
	}
	w := f.request("GET", path, login)
	object := mobileTestJSON(t, w, 200)
	if w.Body.Len() > mobilePageBytes {
		t.Fatalf("encoded page exceeds advertised bound: %d", w.Body.Len())
	}
	rawRecords, ok := object["records"].([]any)
	if !ok || len(rawRecords) > mobilePageItems {
		t.Fatal("records must be a bounded JSON array")
	}
	records := make([]map[string]any, 0, len(rawRecords))
	for _, raw := range rawRecords {
		record, ok := raw.(map[string]any)
		if !ok {
			t.Fatal("invalid download record")
		}
		if _, ok := record["version"].(string); !ok {
			t.Fatal("record version must remain a decimal string")
		}
		records = append(records, record)
	}
	return object, records
}

func mobileChangedToken(t *testing.T, raw string, change func(*mobileDownloadToken)) string {
	t.Helper()
	encoded, _, _ := strings.Cut(raw, ".")
	payload, err := base64.RawURLEncoding.DecodeString(encoded)
	if err != nil {
		t.Fatal(err)
	}
	var token mobileDownloadToken
	if err := json.Unmarshal(payload, &token); err != nil {
		t.Fatal(err)
	}
	change(&token)
	var key []byte
	if err := db.DB.QueryRow("SELECT token_key FROM mobile_sync_security WHERE id=1").Scan(&key); err != nil {
		t.Fatal(err)
	}
	defer clear(key)
	return signMobileToken(key, token)
}

func TestMobileDownloads(t *testing.T) {
	runMobileDownloadTests(t, nil)
}

func runMobileDownloadTests(t *testing.T, key []byte) {
	t.Run("empty-and-replacement", func(t *testing.T) {
		f := newMobileFixture(t, key)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		page, records := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if len(records) != 0 || page["complete"] != true || page["next_page_token"] != nil || page["snapshot_id"] != snapshot.ID {
			t.Fatal("empty snapshot did not finish")
		}
		changes, records := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		if len(records) != 0 || changes["has_more"] != false || changes["next_cursor"] == "" {
			t.Fatal("empty cursor did not finish")
		}
		newMobileTestSnapshot(t, f, f.login)
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots/page?token="+snapshot.Token, f.login), 410, "snapshot_expired")
		// Replacing a manifest must not invalidate the independent change cursor.
		mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
	})

	t.Run("membership-live-state-and-catchup", func(t *testing.T) {
		f := newMobileFixture(t, key)
		tx, err := db.DB.Begin()
		if err != nil {
			t.Fatal(err)
		}
		for i := range 205 {
			if _, err := tx.Exec(`INSERT INTO notes(user_id,title,content,created_at,privacy_locked,archived_at,deleted_at)
				VALUES(1,?,?,CURRENT_TIMESTAMP,?,CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END,CASE WHEN ? THEN CURRENT_TIMESTAMP ELSE NULL END)`,
				fmt.Sprintf("Title-%d", i), fmt.Sprintf("Body-%d", i), i%7 == 6, i%3 == 2, i%5 == 4); err != nil {
				tx.Rollback()
				t.Fatal(err)
			}
		}
		if err := tx.Commit(); err != nil {
			t.Fatal(err)
		}
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(2,'OtherAccount','OtherAccountSecret',CURRENT_TIMESTAMP)")
		firstID, lockedID, deletedID, movedID := mobileNoteUUID(t, 1), mobileNoteUUID(t, 101), mobileNoteUUID(t, 102), mobileNoteUUID(t, 103)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		firstPage, firstRecords := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if len(firstRecords) != 100 || firstPage["complete"] != false {
			t.Fatal("expected bounded first page")
		}
		states, kinds := map[string]bool{}, map[string]bool{}
		for _, record := range firstRecords {
			states[record["state"].(string)] = true
			kinds[record["kind"].(string)] = true
		}
		if !states["active"] || !states["archived"] || !states["trashed"] || !kinds["private"] {
			t.Fatal("snapshot omitted a collection or privacy state")
		}
		mustRecoveryExec(t, "UPDATE notes SET privacy_locked=1,privacy_hide_title=1,content='LateSecret' WHERE id IN (1,101)")
		mustRecoveryExec(t, "DELETE FROM notes WHERE id=102")
		mustRecoveryExec(t, "UPDATE notes SET user_id=2,content='NewOwnerSecret' WHERE id=103")
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'AfterBoundary','New',CURRENT_TIMESTAMP)")
		newID := mobileNoteUUID(t, 207)
		_, replay := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if replay[0]["note_id"] != firstID || replay[0]["kind"] != "private" || replay[0]["title"] != nil {
			t.Fatal("replayed snapshot disclosed a now-private note")
		}
		all := make(map[string]map[string]any)
		for _, record := range firstRecords {
			all[record["note_id"].(string)] = record
		}
		page := firstPage
		for page["complete"] != true {
			var records []map[string]any
			page, records = mobilePageResponse(t, f, page["next_page_token"].(string), false, f.login)
			for _, record := range records {
				id := record["note_id"].(string)
				if all[id] != nil {
					t.Fatal("static manifest duplicated a member")
				}
				all[id] = record
			}
		}
		if len(all) != 205 || all[newID] != nil || all[lockedID]["kind"] != "private" ||
			all[deletedID]["kind"] != "deleted" || all[movedID]["kind"] != "deleted" || page["next_page_token"] != nil {
			t.Fatal("snapshot membership/state changed or skipped a removed member")
		}
		changes, records := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		if changes["has_more"] != false || len(records) != 5 {
			t.Fatalf("expected five account-scoped catch-up events, got %d", len(records))
		}
		for _, record := range records {
			all[record["note_id"].(string)] = record
			encoded, _ := json.Marshal(record)
			if strings.Contains(string(encoded), "LateSecret") || strings.Contains(string(encoded), "NewOwnerSecret") || strings.Contains(string(encoded), "OtherAccountSecret") {
				t.Fatal("catch-up disclosed private or other-account content")
			}
		}
		if all[firstID]["kind"] != "private" || all[newID]["kind"] != "note" || all[movedID]["kind"] != "deleted" {
			t.Fatal("snapshot plus catch-up did not converge")
		}
		mobilePageResponse(t, f, changes["next_cursor"].(string), true, f.login)
	})

	t.Run("change-pagination-and-current-redaction", func(t *testing.T) {
		f := newMobileFixture(t, key)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Hidden','HistoricSecret',CURRENT_TIMESTAMP)")
		id := mobileNoteUUID(t, 1)
		tx, err := db.DB.Begin()
		if err != nil {
			t.Fatal(err)
		}
		for i := range 103 {
			if _, err := tx.Exec("UPDATE notes SET content=? WHERE id=1", fmt.Sprintf("HistoricSecret-%d", i)); err != nil {
				tx.Rollback()
				t.Fatal(err)
			}
		}
		if _, err := tx.Exec("UPDATE notes SET privacy_locked=1,privacy_hide_title=1 WHERE id=1"); err != nil {
			tx.Rollback()
			t.Fatal(err)
		}
		if err := tx.Commit(); err != nil {
			t.Fatal(err)
		}
		page, records := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		if page["has_more"] != true || len(records) != 100 {
			t.Fatal("changes were not paginated")
		}
		for _, record := range records {
			mobileTestKeys(t, record, "kind", "note_id", "version", "state", "title", "hide_title", "read_only")
			if record["kind"] != "private" || record["title"] != nil || record["note_id"] != id || record["version"] != "105" {
				t.Fatal("historical event returned stale content/version")
			}
		}
		lastPage, remaining := mobilePageResponse(t, f, page["next_cursor"].(string), true, f.login)
		if lastPage["has_more"] != false || len(remaining) != 5 {
			t.Fatal("cursor skipped remaining changes")
		}
		mustRecoveryExec(t, "DELETE FROM notes WHERE id=1")
		_, replay := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		for _, record := range replay {
			mobileTestKeys(t, record, "kind", "note_id", "version")
			if record["kind"] != "deleted" || record["version"] != "106" {
				t.Fatal("replayed history resurrected a deleted body")
			}
		}
	})

	t.Run("token-scope-tampering-and-expiry", func(t *testing.T) {
		f := newMobileFixture(t, key)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		for _, changes := range []bool{false, true} {
			path, token := mobilePrefix+"snapshots/page?token=", snapshot.Token
			if changes {
				path, token = mobilePrefix+"changes?cursor=", snapshot.Cursor
			}
			mobileTestError(t, f.request("GET", path+token, f.other), 403, "access_denied")
			mobileTestError(t, f.request("GET", path+token, testLogin{}), 401, "authentication_required")
			for _, bad := range []string{"bad", "X" + token[1:], token + "x", strings.Repeat("x", mobileTokenMaxBytes+1)} {
				mobileTestError(t, f.request("GET", path+bad, f.login), 400, "invalid_request")
			}
			mobileTestError(t, f.request("GET", path+token+"&extra=1", f.login), 400, "invalid_request")
			param := "token"
			if changes {
				param = "cursor"
			}
			mobileTestError(t, f.request("GET", path+token+"&"+param+"="+token, f.login), 400, "invalid_request")
			expired := mobileChangedToken(t, token, func(token *mobileDownloadToken) { token.Expires = time.Now().Add(-time.Hour).Unix() })
			code := "snapshot_expired"
			if changes {
				code = "cursor_expired"
			}
			mobileTestError(t, f.request("GET", path+expired, f.login), 410, code)
		}
		mobileTestError(t, f.request("GET", mobilePrefix+"changes?cursor="+snapshot.Token, f.login), 400, "invalid_request")
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots/page?token="+snapshot.Cursor, f.login), 400, "invalid_request")
		future := mobileChangedToken(t, snapshot.Cursor, func(token *mobileDownloadToken) { token.Position = 1000 })
		mobileTestError(t, f.request("GET", mobilePrefix+"changes?cursor="+future, f.login), 409, "epoch_mismatch")
		mustRecoveryExec(t, "UPDATE mobile_sync_state SET epoch='00000000-0000-4000-8000-000000000001'")
		mobileTestError(t, f.request("GET", mobilePrefix+"changes?cursor="+snapshot.Cursor, f.login), 409, "epoch_mismatch")
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots/page?token="+snapshot.Token, f.login), 409, "epoch_mismatch")
	})

	t.Run("snapshot-validation-csrf-and-rollback", func(t *testing.T) {
		f := newMobileFixture(t, key)
		body := `{"epoch":"` + f.epoch + `"}`
		for _, csrf := range []string{"", "wrong", f.other.csrf} {
			mobileTestError(t, mobileSnapshotRequest(f, body, f.login, csrf), 403, "csrf_invalid")
		}
		mobileTestError(t, mobileSnapshotRequest(f, body, testLogin{}, ""), 401, "authentication_required")
		for _, bad := range []string{"{}", "[]", "null", body + body, `{"epoch":null}`, `{"epoch":"bad"}`,
			`{"epoch":"` + f.epoch + `","epoch":"` + f.epoch + `"}`, `{"epoch":"` + f.epoch + `","extra":1}`, string([]byte{0xff})} {
			mobileTestError(t, mobileSnapshotRequest(f, bad, f.login, f.login.csrf), 400, "invalid_request")
		}
		mobileTestError(t, mobileSnapshotRequest(f, strings.Repeat(" ", maxJSONBodyBytes+1), f.login, f.login.csrf), 413, "payload_too_large")
		mobileTestError(t, mobileSnapshotRequest(f, `{"epoch":"00000000-0000-4000-8000-000000000001"}`, f.login, f.login.csrf), 409, "epoch_mismatch")
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots", f.login), 405, "method_not_allowed")
		request := httptest.NewRequest("POST", mobilePrefix+"snapshots", strings.NewReader(body))
		request.AddCookie(f.login.cookie)
		request.Header.Set("X-CSRF-Token", f.login.csrf)
		request.Header.Set("Content-Type", "text/plain")
		response := httptest.NewRecorder()
		f.mux.ServeHTTP(response, request)
		mobileTestError(t, response, 400, "invalid_request")
		var count int
		if err := db.DB.QueryRow("SELECT count(*) FROM mobile_sync_snapshots").Scan(&count); err != nil || count != 0 {
			t.Fatal("rejected requests created snapshot metadata")
		}
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Keep','Secret',CURRENT_TIMESTAMP)")
		before := newMobileTestSnapshot(t, f, f.login)
		mustRecoveryExec(t, `CREATE TRIGGER fail_snapshot BEFORE INSERT ON mobile_sync_snapshot_items
			BEGIN SELECT RAISE(ABORT,'injected snapshot failure'); END`)
		mobileTestError(t, mobileSnapshotRequest(f, body, f.login, f.login.csrf), 503, "temporarily_unavailable")
		page, records := mobilePageResponse(t, f, before.Token, false, f.login)
		if page["snapshot_id"] != before.ID || len(records) != 1 {
			t.Fatal("failed replacement destroyed the previous snapshot")
		}
		mustRecoveryExec(t, "DROP TRIGGER fail_snapshot")
		mustRecoveryExec(t, "DELETE FROM mobile_sync_snapshot_items WHERE snapshot_id=?", before.ID)
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots/page?token="+before.Token, f.login), 503, "temporarily_unavailable")
	})

	t.Run("encoded-byte-budget-and-progress", func(t *testing.T) {
		f := newMobileFixture(t, key)
		empty := newMobileTestSnapshot(t, f, f.login)
		body, title := strings.Repeat("\x00", maxNoteBodyBytes), strings.Repeat("<", maxNoteTitleBytes)
		if err := validateNoteText(title, body); err != nil {
			t.Fatalf("size fixture must be a legal imported note: %v", err)
		}
		for range 2 {
			mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,?,?,CURRENT_TIMESTAMP)", title, body)
		}
		snapshot := newMobileTestSnapshot(t, f, f.login)
		for _, changes := range []bool{false, true} {
			token := snapshot.Token
			if changes {
				token = empty.Cursor
			}
			first, records := mobilePageResponse(t, f, token, changes, f.login)
			if len(records) != 1 || records[0]["content"] != body || records[0]["title"] != title {
				t.Fatal("encoded page did not preserve a maximum-size note")
			}
			if changes {
				if first["has_more"] != true {
					t.Fatal("large change feed prematurely completed")
				}
				token = first["next_cursor"].(string)
			} else {
				if first["complete"] != false {
					t.Fatal("large snapshot prematurely completed")
				}
				token = first["next_page_token"].(string)
			}
			last, remaining := mobilePageResponse(t, f, token, changes, f.login)
			if len(remaining) != 1 || remaining[0]["note_id"] == records[0]["note_id"] ||
				(changes && last["has_more"] != false) || (!changes && last["complete"] != true) {
				t.Fatal("byte-limited download skipped, duplicated or stalled")
			}
		}
	})

	t.Run("restart-and-account-cleanup", func(t *testing.T) {
		f := newMobileFixture(t, key)
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Keep','Keep',CURRENT_TIMESTAMP),(2,'Other','Other',CURRENT_TIMESTAMP)")
		snapshot := newMobileTestSnapshot(t, f, f.login)
		newMobileTestSnapshot(t, f, f.other)
		db.DB.Close()
		if err := db.InitDBWithKey(f.path, key); err != nil {
			t.Fatal(err)
		}
		page, records := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if page["complete"] != true || len(records) != 1 || records[0]["content"] != "Keep" {
			t.Fatal("restart lost snapshot, session or signing key")
		}
		mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		mustRecoveryExec(t, "DELETE FROM users WHERE id=2")
		var snapshots, items int
		if err := db.DB.QueryRow("SELECT count(*) FROM mobile_sync_snapshots").Scan(&snapshots); err != nil {
			t.Fatal(err)
		}
		if err := db.DB.QueryRow("SELECT count(*) FROM mobile_sync_snapshot_items").Scan(&items); err != nil || snapshots != 1 || items != 1 {
			t.Fatal("account cleanup crossed accounts or left snapshot references")
		}
		mobilePageResponse(t, f, snapshot.Token, false, f.login)
	})

	t.Run("byte-boundary-replay", func(t *testing.T) {
		f := newMobileFixture(t, key)
		large := strings.Repeat("\x00", maxNoteBodyBytes)
		for range 2 {
			mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Big',?,CURRENT_TIMESTAMP)", large)
		}
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Tail','Keep',CURRENT_TIMESTAMP)")
		snapshot := newMobileTestSnapshot(t, f, f.login)
		original, first := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if len(first) != 1 || original["complete"] != false {
			t.Fatal("expected byte-limited original page")
		}
		mustRecoveryExec(t, "UPDATE notes SET privacy_locked=1,privacy_hide_title=1 WHERE id=1")
		// Redaction shrinks the replay, moving its continuation boundary. Both
		// the old acknowledged continuation and a replay must cover all members.
		replayed, replay := mobilePageResponse(t, f, snapshot.Token, false, f.login)
		if len(replay) != 3 || replayed["complete"] != true || replay[0]["kind"] != "private" {
			t.Fatal("replayed page did not adapt to current redaction/byte size")
		}
		continued, tail := mobilePageResponse(t, f, original["next_page_token"].(string), false, f.login)
		if continued["complete"] != true || len(tail) != 2 || tail[0]["note_id"] == first[0]["note_id"] ||
			tail[0]["note_id"] != replay[1]["note_id"] || tail[1]["note_id"] != replay[2]["note_id"] {
			t.Fatal("old continuation skipped members after byte boundary changed")
		}
		_, catchup := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		if len(catchup) != 1 || catchup[0]["kind"] != "private" || catchup[0]["note_id"] != first[0]["note_id"] {
			t.Fatal("catch-up did not redact an already-acknowledged old page")
		}
	})

	t.Run("snapshot-commit-before-output-and-expiry", func(t *testing.T) {
		f := newMobileFixture(t, key)
		body := `{"epoch":"` + f.epoch + `"}`
		r := httptest.NewRequest("POST", mobilePrefix+"snapshots", strings.NewReader(body))
		r.AddCookie(f.login.cookie)
		r.Header.Set("Content-Type", "application/json")
		r.Header.Set("X-CSRF-Token", f.login.csrf)
		response := &mobilePoolCheckingWriter{ResponseRecorder: httptest.NewRecorder(), check: func() error {
			ctx, cancel := context.WithTimeout(context.Background(), time.Second)
			defer cancel()
			var count int
			if err := db.DB.QueryRowContext(ctx, "SELECT count(*) FROM mobile_sync_snapshots WHERE user_id=1").Scan(&count); err != nil {
				return err
			}
			if count != 1 {
				return fmt.Errorf("snapshot is not committed before output")
			}
			return nil
		}}
		f.mux.ServeHTTP(response, r)
		if response.err != nil {
			t.Fatal(response.err)
		}
		mobileTestJSON(t, response.ResponseRecorder, 201)
		var snapshot mobileTestSnapshot
		if err := json.Unmarshal(response.Body.Bytes(), &snapshot); err != nil {
			t.Fatal(err)
		}
		mustRecoveryExec(t, "UPDATE mobile_sync_snapshots SET expires_at=? WHERE id=?", time.Now().Add(-time.Hour).Unix(), snapshot.ID)
		mobileTestError(t, f.request("GET", mobilePrefix+"snapshots/page?token="+snapshot.Token, f.login), 410, "snapshot_expired")
	})
}
