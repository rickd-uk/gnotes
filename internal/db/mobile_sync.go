package db

import (
	"database/sql"
	"fmt"
	"strings"
)

// These UUIDs identify rows, not credentials. SQLite's randomblob allows ordinary
// browser/maintenance inserts to receive identities without a Go-only SQL function.
const syncUUIDSQL = `(lower(hex(randomblob(4))) || '-' || lower(hex(randomblob(2))) ||
	'-4' || lower(substr(hex(randomblob(2)), 2)) || '-' ||
	substr('89ab', (random() & 3) + 1, 1) || lower(substr(hex(randomblob(2)), 2)) ||
	'-' || lower(hex(randomblob(6))))`

func syncUUIDCheck(column string) string {
	return fmt.Sprintf(`length(%[1]s) = 36 AND
		substr(%[1]s,9,1) = '-' AND substr(%[1]s,14,1) = '-' AND
		substr(%[1]s,19,1) = '-' AND substr(%[1]s,24,1) = '-' AND
		substr(%[1]s,15,1) = '4' AND substr(%[1]s,20,1) IN ('8','9','a','b') AND
		length(replace(%[1]s,'-','')) = 32 AND
		replace(%[1]s,'-','') NOT GLOB '*[^0-9a-f]*'`, column)
}

// migrateMobileSync installs storage; HTTP handlers own the mobile protocol.
// All new DDL, identity backfills and trigger installation commit together.
// Browser revisions are never
// rewritten here. The epoch persists across ordinary restarts; restore tooling
// must rotate it before a future mobile protocol is enabled.
func migrateMobileSync(database *sql.DB) error {
	tx, err := database.Begin()
	if err != nil {
		return err
	}
	defer tx.Rollback()

	for _, table := range []string{"users", "notes"} {
		if err := addSyncColumn(tx, table, "sync_id", `TEXT NOT NULL DEFAULT '' CHECK(sync_id = '' OR (`+syncUUIDCheck("sync_id")+`))`); err != nil {
			return err
		}
	}
	if err := addSyncColumn(tx, "notes", "sync_version", `INTEGER NOT NULL DEFAULT 0 CHECK(typeof(sync_version) = 'integer' AND sync_version >= 0)`); err != nil {
		return err
	}
	if _, err := tx.Exec(`CREATE TABLE IF NOT EXISTS mobile_sync_state (
		id INTEGER PRIMARY KEY CHECK(id = 1),
		epoch TEXT NOT NULL CHECK(` + syncUUIDCheck("epoch") + `),
		sequence INTEGER NOT NULL CHECK(typeof(sequence) = 'integer' AND sequence >= 0)
	);
	INSERT INTO mobile_sync_state(id, epoch, sequence)
		SELECT 1, ` + syncUUIDSQL + `, 0 WHERE NOT EXISTS (SELECT 1 FROM mobile_sync_state);
	UPDATE users SET sync_id = ` + syncUUIDSQL + ` WHERE sync_id = '';
	UPDATE notes SET sync_id = ` + syncUUIDSQL + ` WHERE sync_id = '';
	CREATE UNIQUE INDEX IF NOT EXISTS idx_users_sync_id ON users(sync_id) WHERE sync_id <> '';
	CREATE UNIQUE INDEX IF NOT EXISTS idx_notes_sync_id ON notes(sync_id) WHERE sync_id <> '';`); err != nil {
		return err
	}

	// An ordered O(n) backfill gives each pre-existing note a distinct version.
	// Close the result before writing: the application uses one SQL connection.
	rows, err := tx.Query("SELECT id FROM notes WHERE sync_version = 0 ORDER BY id")
	if err != nil {
		return err
	}
	var ids []int64
	for rows.Next() {
		var id int64
		if err := rows.Scan(&id); err != nil {
			rows.Close()
			return err
		}
		ids = append(ids, id)
	}
	if err := rows.Err(); err != nil {
		rows.Close()
		return err
	}
	if err := rows.Close(); err != nil {
		return err
	}
	for _, id := range ids {
		if _, err := tx.Exec("UPDATE mobile_sync_state SET sequence = sequence + 1 WHERE id = 1"); err != nil {
			return err
		}
		if _, err := tx.Exec("UPDATE notes SET sync_version = (SELECT sequence FROM mobile_sync_state WHERE id = 1) WHERE id = ?", id); err != nil {
			return err
		}
	}
	if err := migrateMobileSyncHistory(tx); err != nil {
		return err
	}
	if err := migrateMobileSyncDownloads(tx); err != nil {
		return err
	}
	if err := migrateMobileSyncReceipts(tx); err != nil {
		return err
	}

	// Explicit field comparisons exclude no-op SQL, rendered-content caches and
	// the nested update performed by notes_text_revision. NULLs compare safely.
	fields := []string{"user_id", "title", "content", "created_at", "deleted_at", "archived_at", "pinned", "locked", "privacy_locked", "privacy_hide_title", "favorited", "background_color", "tags"}
	var changed []string
	for _, field := range fields {
		changed = append(changed, "new."+field+" IS NOT old."+field)
	}
	if _, err := tx.Exec(`
	CREATE TRIGGER IF NOT EXISTS users_sync_identity_insert AFTER INSERT ON users
	WHEN new.sync_id = '' BEGIN
		UPDATE users SET sync_id = ` + syncUUIDSQL + ` WHERE id = new.id;
	END;
	CREATE TRIGGER IF NOT EXISTS users_sync_identity_immutable BEFORE UPDATE OF sync_id ON users
	WHEN old.sync_id <> '' AND new.sync_id IS NOT old.sync_id BEGIN
		SELECT RAISE(ABORT, 'Account sync identity is immutable');
	END;
	CREATE TRIGGER IF NOT EXISTS notes_sync_identity_immutable BEFORE UPDATE OF sync_id ON notes
	WHEN old.sync_id <> '' AND new.sync_id IS NOT old.sync_id BEGIN
		SELECT RAISE(ABORT, 'Note sync identity is immutable');
	END;
	CREATE TRIGGER IF NOT EXISTS notes_sync_row_id_immutable BEFORE UPDATE OF id ON notes
	WHEN new.id IS NOT old.id BEGIN
		SELECT RAISE(ABORT, 'Note row identity is immutable');
	END;
	CREATE TRIGGER IF NOT EXISTS notes_sync_identity_unused BEFORE INSERT ON notes
	WHEN EXISTS (SELECT 1 FROM notes WHERE id = new.id) OR
		EXISTS (SELECT 1 FROM mobile_sync_notes WHERE note_id = new.sync_id) BEGIN
		SELECT RAISE(ABORT, 'Note sync identity is already used');
	END;
	DROP TRIGGER IF EXISTS notes_sync_insert;
	DROP TRIGGER IF EXISTS notes_sync_update;
	DROP TRIGGER IF EXISTS notes_sync_delete;
	CREATE TRIGGER notes_sync_insert AFTER INSERT ON notes BEGIN
		UPDATE mobile_sync_state SET sequence = sequence + 1 WHERE id = 1;
		UPDATE notes SET
			sync_id = CASE WHEN new.sync_id = '' THEN ` + syncUUIDSQL + ` ELSE new.sync_id END,
			sync_version = (SELECT sequence FROM mobile_sync_state WHERE id = 1)
		WHERE id = new.id;
		INSERT INTO mobile_sync_notes(note_id, user_id, version, deleted)
			SELECT sync_id, user_id, sync_version, 0 FROM notes WHERE id = new.id;
		INSERT INTO mobile_sync_events(user_id, sequence, note_id)
			SELECT user_id, sync_version, sync_id FROM notes
			WHERE id = new.id AND user_id IS NOT NULL;
	END;
	CREATE TRIGGER notes_sync_update AFTER UPDATE OF ` + strings.Join(fields, ",") + ` ON notes
	WHEN ` + strings.Join(changed, " OR ") + ` BEGIN
		UPDATE mobile_sync_state SET sequence = sequence + 1 WHERE id = 1;
		UPDATE notes SET sync_version = (SELECT sequence FROM mobile_sync_state WHERE id = 1) WHERE id = new.id;
		UPDATE mobile_sync_notes SET user_id = new.user_id,
			version = (SELECT sequence FROM mobile_sync_state WHERE id = 1)
			WHERE note_id = new.sync_id;
		INSERT INTO mobile_sync_events(user_id, sequence, note_id)
			SELECT new.user_id, sequence, new.sync_id FROM mobile_sync_state
			WHERE id = 1 AND new.user_id IS NOT NULL;
		-- The former owner needs a removal notification. A future feed must
		-- resolve ownership at read time, never return the new owner's text.
		INSERT INTO mobile_sync_events(user_id, sequence, note_id)
			SELECT old.user_id, sequence, old.sync_id FROM mobile_sync_state
			WHERE id = 1 AND old.user_id IS NOT new.user_id AND
				EXISTS (SELECT 1 FROM users WHERE id = old.user_id);
	END;
	CREATE TRIGGER notes_sync_delete AFTER DELETE ON notes BEGIN
		UPDATE mobile_sync_state SET sequence = sequence + 1 WHERE id = 1;
		UPDATE mobile_sync_notes SET deleted = 1,
			version = (SELECT sequence FROM mobile_sync_state WHERE id = 1)
			WHERE note_id = old.sync_id;
		-- During an account's FK cascade the parent may already be gone.
		-- Account history is removed by cascade; the UUID reservation survives.
		INSERT INTO mobile_sync_events(user_id, sequence, note_id)
			SELECT old.user_id, sequence, old.sync_id FROM mobile_sync_state
			WHERE id = 1 AND EXISTS (SELECT 1 FROM users WHERE id = old.user_id);
	END;`); err != nil {
		return err
	}
	return tx.Commit()
}

// Identifiers/declarations here are static migration inputs, never user input.
func addSyncColumn(tx *sql.Tx, table, column, declaration string) error {
	rows, err := tx.Query("PRAGMA table_info(" + table + ")")
	if err != nil {
		return err
	}
	found := false
	for rows.Next() {
		var cid, notNull, primaryKey int
		var name, dataType string
		var defaultValue any
		if err := rows.Scan(&cid, &name, &dataType, &notNull, &defaultValue, &primaryKey); err != nil {
			rows.Close()
			return err
		}
		found = found || name == column
	}
	if err := rows.Err(); err != nil {
		rows.Close()
		return err
	}
	if err := rows.Close(); err != nil {
		return err
	}
	if found {
		return nil
	}
	_, err = tx.Exec("ALTER TABLE " + table + " ADD COLUMN " + column + " " + declaration)
	return err
}
