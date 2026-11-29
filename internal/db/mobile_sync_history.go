package db

import "database/sql"

// History contains references only. Feed handlers must read the current note and
// authorization in the same read transaction, never serialize old event payloads.
// Keep UUID reservations after deletion (including account deletion), so an old
// queued create cannot reuse a previously committed note's identity.
func migrateMobileSyncHistory(tx *sql.Tx) error {
	_, err := tx.Exec(`
	CREATE TABLE IF NOT EXISTS mobile_sync_notes (
		note_id TEXT PRIMARY KEY NOT NULL CHECK(` + syncUUIDCheck("note_id") + `),
		user_id INTEGER REFERENCES users(id) ON DELETE SET NULL,
		version INTEGER NOT NULL CHECK(typeof(version) = 'integer' AND version > 0),
		deleted INTEGER NOT NULL CHECK(deleted IN (0,1))
	);
	CREATE INDEX IF NOT EXISTS idx_mobile_sync_notes_user ON mobile_sync_notes(user_id);
	CREATE TABLE IF NOT EXISTS mobile_sync_events (
		user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
		sequence INTEGER NOT NULL CHECK(typeof(sequence) = 'integer' AND sequence > 0),
		note_id TEXT NOT NULL REFERENCES mobile_sync_notes(note_id) ON DELETE RESTRICT,
		PRIMARY KEY(user_id, sequence)
	);
	-- Backfill the existing foundation without changing UUIDs or versions.
	-- The first feed starts from a snapshot, not from hypothetical old events.
	INSERT INTO mobile_sync_notes(note_id, user_id, version, deleted)
		SELECT sync_id, user_id, sync_version, 0 FROM notes
		WHERE NOT EXISTS (SELECT 1 FROM mobile_sync_notes WHERE note_id = notes.sync_id);
	INSERT INTO mobile_sync_events(user_id, sequence, note_id)
		SELECT user_id, sync_version, sync_id FROM notes
		WHERE user_id IS NOT NULL AND NOT EXISTS (
			SELECT 1 FROM mobile_sync_events
			WHERE user_id = notes.user_id AND sequence = notes.sync_version
		);
	`)
	return err
}
