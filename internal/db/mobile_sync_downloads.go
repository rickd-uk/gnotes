package db

import (
	"crypto/rand"
	"database/sql"
)

func migrateMobileSyncDownloads(tx *sql.Tx) error {
	if _, err := tx.Exec(`
	CREATE TABLE IF NOT EXISTS mobile_sync_security (
		id INTEGER PRIMARY KEY CHECK(id = 1),
		token_key BLOB NOT NULL CHECK(typeof(token_key) = 'blob' AND length(token_key) = 32)
	);
	CREATE TABLE IF NOT EXISTS mobile_sync_snapshots (
		id TEXT PRIMARY KEY NOT NULL CHECK(` + syncUUIDCheck("id") + `),
		user_id INTEGER NOT NULL UNIQUE REFERENCES users(id) ON DELETE CASCADE,
		epoch TEXT NOT NULL CHECK(` + syncUUIDCheck("epoch") + `),
		boundary INTEGER NOT NULL CHECK(typeof(boundary) = 'integer' AND boundary >= 0),
		expires_at INTEGER NOT NULL,
		note_count INTEGER NOT NULL DEFAULT 0 CHECK(typeof(note_count) = 'integer' AND note_count >= 0)
	);
	CREATE TABLE IF NOT EXISTS mobile_sync_snapshot_items (
		snapshot_id TEXT NOT NULL REFERENCES mobile_sync_snapshots(id) ON DELETE CASCADE,
		position INTEGER NOT NULL CHECK(typeof(position) = 'integer' AND position > 0),
		note_id TEXT NOT NULL REFERENCES mobile_sync_notes(note_id) ON DELETE RESTRICT,
		PRIMARY KEY(snapshot_id, position)
	);`); err != nil {
		return err
	}
	key := make([]byte, 32)
	if _, err := rand.Read(key); err != nil {
		return err
	}
	defer clear(key)
	_, err := tx.Exec("INSERT OR IGNORE INTO mobile_sync_security(id,token_key) VALUES(1,?)", key)
	return err
}
