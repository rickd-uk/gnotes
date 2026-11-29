package db

import (
	"crypto/rand"
	"database/sql"
)

func migrateMobileSyncReceipts(tx *sql.Tx) error {
	if _, err := tx.Exec(`
	CREATE TABLE IF NOT EXISTS mobile_sync_receipt_keys (
		epoch TEXT PRIMARY KEY NOT NULL CHECK(` + syncUUIDCheck("epoch") + `),
		digest_key BLOB NOT NULL CHECK(typeof(digest_key) = 'blob' AND length(digest_key) = 32)
	);
	CREATE TABLE IF NOT EXISTS mobile_sync_receipts (
		user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
		epoch TEXT NOT NULL REFERENCES mobile_sync_receipt_keys(epoch) ON DELETE RESTRICT,
		operation_id TEXT NOT NULL CHECK(` + syncUUIDCheck("operation_id") + `),
		payload_digest BLOB NOT NULL CHECK(typeof(payload_digest) = 'blob' AND length(payload_digest) = 32),
		note_id TEXT NOT NULL REFERENCES mobile_sync_notes(note_id) ON DELETE RESTRICT,
		committed_version INTEGER NOT NULL CHECK(typeof(committed_version) = 'integer' AND committed_version > 0),
		PRIMARY KEY(user_id,epoch,operation_id)
	);`); err != nil {
		return err
	}
	key := make([]byte, 32)
	if _, err := rand.Read(key); err != nil {
		return err
	}
	defer clear(key)
	_, err := tx.Exec(`INSERT OR IGNORE INTO mobile_sync_receipt_keys(epoch,digest_key)
		SELECT epoch,? FROM mobile_sync_state WHERE id=1`, key)
	return err
}
