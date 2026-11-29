package db

import (
	"context"
	"path/filepath"
	"testing"

	"gnotes/internal/storage"
)

func TestLegacyRestoreGetsFirstEpochOnlyOnStartup(t *testing.T) {
	path := filepath.Join(t.TempDir(), "legacy.db")
	var err error
	DB, err = storage.Open(path, nil, "rwc")
	if err != nil {
		t.Fatal(err)
	}
	initSchema(path) // Pre-mobile schema, without normal startup's sync migration.
	if _, err := DB.Exec("INSERT INTO notes(title,content,created_at) VALUES('Legacy','Keep',CURRENT_TIMESTAMP)"); err != nil {
		t.Fatal(err)
	}
	epoch, err := PrepareMobileRestore(context.Background(), DB)
	if err != nil || epoch != "" {
		t.Fatalf("legacy preparation must not invent/migrate sync schema: %q %v", epoch, err)
	}
	var tables int
	if err := DB.QueryRow("SELECT count(*) FROM sqlite_master WHERE name='mobile_sync_state'").Scan(&tables); err != nil || tables != 0 {
		t.Fatal("legacy preparation migrated the schema")
	}
	DB.Close()
	InitDB(path)
	t.Cleanup(func() { DB.Close() })
	if err := DB.QueryRow("SELECT epoch FROM mobile_sync_state WHERE id=1").Scan(&epoch); err != nil || len(epoch) != 36 {
		t.Fatal("normal startup did not initialize a fresh legacy epoch")
	}
	var content string
	if err := DB.QueryRow("SELECT content FROM notes WHERE title='Legacy'").Scan(&content); err != nil || content != "Keep" {
		t.Fatal("legacy restore/startup changed source note")
	}
}
