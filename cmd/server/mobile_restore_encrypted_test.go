//go:build cgo && (sqlite_fts5 || fts5)

package main

import (
	"bytes"
	"context"
	"crypto/sha256"
	"os"
	"path/filepath"
	"testing"

	"gnotes/internal/storage"
)

func TestMobileRestoreRejectsMissingWrongKeyWithoutChangingCandidate(t *testing.T) {
	key := []byte("0123456789abcdef0123456789abcdef")
	f := newMobileFixture(t, key)
	t.Setenv("DATABASE_PATH", f.path)
	t.Setenv("GNOTES_DATABASE_KEY_FILE", "")
	t.Setenv("GNOTES_REQUIRE_ENCRYPTION", "")
	t.Setenv("GNOTES_VOLATILE_KEY", "")
	path := filepath.Join(t.TempDir(), "candidate.db")
	if err := storage.Copy(context.Background(), f.path, key, path, key); err != nil {
		t.Fatal(err)
	}
	before, err := os.ReadFile(path)
	if err != nil {
		t.Fatal(err)
	}
	wrong := filepath.Join(t.TempDir(), "wrong.key")
	if err := storage.GenerateKey(wrong); err != nil {
		t.Fatal(err)
	}
	for _, extra := range [][]string{nil, {"--key-file", wrong}} {
		args := append([]string{"prepare-restore", "--source", path}, extra...)
		if err := runDatabaseCommand(context.Background(), args, &bytes.Buffer{}); err == nil {
			t.Fatal("restore preparation accepted a missing/wrong database key")
		}
		after, err := os.ReadFile(path)
		if err != nil || sha256.Sum256(before) != sha256.Sum256(after) {
			t.Fatal("key rejection changed the candidate database")
		}
	}
}
