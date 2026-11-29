//go:build cgo && (sqlite_fts5 || fts5)

package db

import (
	"path/filepath"
	"reflect"
	"testing"
)

func syncHistoryFixture(t *testing.T, key []byte) string {
	t.Helper()
	path := filepath.Join(t.TempDir(), "history.db")
	if err := InitDBWithKey(path, key); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { DB.Close() })
	syncExec(t, `INSERT INTO users(username,password_hash,created_at)
		VALUES('alice',X'00',CURRENT_TIMESTAMP),('bob',X'00',CURRENT_TIMESTAMP)`)
	return path
}

func TestMobileSyncHistoryTracksPrivacyBulkAndDeletion(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		path := syncHistoryFixture(t, key)
		syncExec(t, `INSERT INTO notes(user_id,title,content,created_at) VALUES
			(1,'SecretTitle','SecretBody',CURRENT_TIMESTAMP),
			(1,'Another','SecretBody',CURRENT_TIMESTAMP),
			(2,'Other account','SecretBody',CURRENT_TIMESTAMP)`)
		initial := readSyncState(t)
		if len(initial.History) != 3 || len(initial.Registry) != 3 {
			t.Fatalf("insert history missing: %+v", initial)
		}
		// Exercise bulk writes with recursive triggers enabled. Privacy and text
		// revisions must not duplicate each other's semantic changes.
		syncExec(t, "PRAGMA recursive_triggers=ON")
		syncExec(t, "UPDATE notes SET content='SecretBody edited',revision=revision+1 WHERE user_id=1")
		syncExec(t, "UPDATE notes SET privacy_locked=1,privacy_hide_title=1 WHERE user_id=1")
		syncExec(t, "UPDATE notes SET archived_at='2026-11-29' WHERE user_id=1")
		syncExec(t, "UPDATE notes SET deleted_at='2026-11-29' WHERE user_id=1")
		beforeNoop := readSyncState(t)
		if beforeNoop.Sequence != 11 || len(beforeNoop.History) != 11 {
			t.Fatalf("bulk events missing/duplicated: %+v", beforeNoop)
		}
		syncExec(t, "UPDATE notes SET privacy_locked=1,content=content WHERE user_id=1")
		syncExec(t, "UPDATE notes SET rendered_content='<p>SecretBody</p>'")
		if after := readSyncState(t); !reflect.DeepEqual(beforeNoop, after) {
			t.Fatal("no-op/cache writes changed history")
		}
		syncExec(t, "DELETE FROM notes WHERE user_id=1 AND deleted_at IS NOT NULL")
		deleted := readSyncState(t)
		if deleted.Sequence != 13 || len(deleted.History) != 13 || len(deleted.Registry) != 3 || len(deleted.Notes) != 1 {
			t.Fatalf("deletion history missing: %+v", deleted)
		}
		for _, original := range initial.Notes {
			var identity syncRegistryEntry
			if err := DB.QueryRow("SELECT note_id,user_id,version,deleted FROM mobile_sync_notes WHERE note_id=?", original.UUID).
				Scan(&identity.NoteID, &identity.UserID, &identity.Version, &identity.Deleted); err != nil {
				t.Fatal(err)
			}
			if original.Owner.Int64 == 1 {
				if !identity.Deleted || identity.Version <= beforeNoop.Sequence {
					t.Fatalf("no final tombstone: %+v", identity)
				}
			} else if identity.Deleted || identity.Version != original.Version {
				t.Fatalf("bulk action crossed accounts: %+v", identity)
			}
		}
		// There are deliberately no payload columns: future readers must resolve
		// current permissions/content instead of returning an old private body.
		assertSyncColumns(t, "mobile_sync_events", []string{"user_id", "sequence", "note_id"})
		assertSyncColumns(t, "mobile_sync_notes", []string{"note_id", "user_id", "version", "deleted"})
		DB.Close()
		if err := InitDBWithKey(path, key); err != nil {
			t.Fatal(err)
		}
		if after := readSyncState(t); !reflect.DeepEqual(deleted, after) {
			t.Fatal("restart lost or duplicated deletion history")
		}
	})
}

func assertSyncColumns(t *testing.T, table string, expected []string) {
	t.Helper()
	rows, err := DB.Query("PRAGMA table_info(" + table + ")")
	if err != nil {
		t.Fatal(err)
	}
	defer rows.Close()
	var columns []string
	for rows.Next() {
		var cid, notNull, pk int
		var name, dataType string
		var defaultValue any
		if err := rows.Scan(&cid, &name, &dataType, &notNull, &defaultValue, &pk); err != nil {
			t.Fatal(err)
		}
		columns = append(columns, name)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	if !reflect.DeepEqual(columns, expected) {
		t.Fatalf("%s must contain references only: %v", table, columns)
	}
}

func TestMobileSyncHistoryOwnershipAndAccountDeletion(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		syncHistoryFixture(t, key)
		syncExec(t, "INSERT INTO notes(title,content) VALUES('Legacy unowned','Keep')")
		unowned := readSyncState(t)
		if len(unowned.History) != 0 || len(unowned.Registry) != 1 || unowned.Registry[0].UserID.Valid {
			t.Fatalf("unowned note disclosed: %+v", unowned)
		}
		syncExec(t, "UPDATE notes SET user_id=1 WHERE user_id IS NULL")
		syncExec(t, "UPDATE notes SET user_id=2 WHERE id=1")
		moved := readSyncState(t)
		wantEvents := []syncHistoryEntry{
			{UserID: 1, Sequence: 2, NoteID: unowned.Notes[0].UUID},
			{UserID: 1, Sequence: 3, NoteID: unowned.Notes[0].UUID},
			{UserID: 2, Sequence: 3, NoteID: unowned.Notes[0].UUID},
		}
		if !reflect.DeepEqual(moved.History, wantEvents) || moved.Registry[0].UserID.Int64 != 2 {
			t.Fatalf("ownership transition did not notify both accounts: %+v", moved)
		}
		// Deleting the former owner removes their history, not the current note.
		syncExec(t, "DELETE FROM users WHERE id=1")
		formerDeleted := readSyncState(t)
		if len(formerDeleted.History) != 1 || formerDeleted.History[0].UserID != 2 || len(formerDeleted.Notes) != 1 {
			t.Fatalf("former-owner cascade affected another account: %+v", formerDeleted)
		}
		// Deleting the current owner cascades note deletion. The parent may
		// already be gone when the note trigger runs; no FK violation is allowed.
		syncExec(t, "DELETE FROM users WHERE id=2")
		deleted := readSyncState(t)
		if len(deleted.Notes) != 0 || len(deleted.History) != 0 || len(deleted.Registry) != 1 ||
			!deleted.Registry[0].Deleted || deleted.Registry[0].UserID.Valid || deleted.Registry[0].Version != 4 {
			t.Fatalf("account deletion left data or lost UUID reservation: %+v", deleted)
		}
		if _, err := DB.Exec("INSERT INTO notes(title,sync_id) VALUES('Reused',?)", unowned.Notes[0].UUID); err == nil {
			t.Fatal("account deletion made a note UUID reusable")
		}
		rows, err := DB.Query("PRAGMA foreign_key_check")
		if err != nil {
			t.Fatal(err)
		}
		defer rows.Close()
		if rows.Next() {
			t.Fatal("account deletion left inconsistent foreign keys")
		}
		if err := rows.Err(); err != nil {
			t.Fatal(err)
		}
	})
}

func TestMobileSyncHistoryCannotReuseDeletedIdentity(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		syncHistoryFixture(t, key)
		syncExec(t, "INSERT INTO notes(user_id,title,content) VALUES(1,'Keep','Keep')")
		before := readSyncState(t)
		for _, statement := range []string{
			"INSERT OR REPLACE INTO notes(id,user_id,title) VALUES(1,1,'Replace')",
			"INSERT OR REPLACE INTO notes(user_id,title,sync_id) VALUES(1,'Replace',?)",
			"UPDATE notes SET id=42 WHERE id=1",
		} {
			var err error
			if statement == "INSERT OR REPLACE INTO notes(user_id,title,sync_id) VALUES(1,'Replace',?)" {
				_, err = DB.Exec(statement, before.Notes[0].UUID)
			} else {
				_, err = DB.Exec(statement)
			}
			if err == nil {
				t.Fatalf("identity replacement accepted: %s", statement)
			}
		}
		if after := readSyncState(t); !reflect.DeepEqual(before, after) {
			t.Fatal("rejected replacement changed history")
		}
		syncExec(t, "DELETE FROM notes WHERE id=1")
		deleted := readSyncState(t)
		for _, prefix := range []string{"INSERT", "INSERT OR REPLACE", "INSERT OR IGNORE"} {
			if _, err := DB.Exec(prefix+" INTO notes(user_id,title,sync_id) VALUES(2,'Reused',?)", before.Notes[0].UUID); err == nil {
				t.Fatalf("%s reused a deleted UUID", prefix)
			}
		}
		if after := readSyncState(t); !reflect.DeepEqual(deleted, after) {
			t.Fatal("rejected recreation changed tombstone/history")
		}
		const clientID = "00000000-0000-4000-8000-000000000001"
		syncExec(t, "INSERT INTO notes(user_id,title,sync_id) VALUES(2,'New client note',?)", clientID)
		created := readSyncState(t)
		if len(created.Notes) != 1 || created.Notes[0].UUID != clientID ||
			created.Notes[0].Version != deleted.Sequence+1 || len(created.Registry) != 2 {
			t.Fatalf("unused client UUID was not preserved: %+v", created)
		}
	})
}

func TestMobileSyncEventFailureRollsBackNoteWrite(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		syncHistoryFixture(t, key)
		syncExec(t, "INSERT INTO notes(user_id,title,content) VALUES(1,'Keep','Keep')")
		before := readSyncState(t)
		syncExec(t, `CREATE TRIGGER injected_event_failure BEFORE INSERT ON mobile_sync_events
			BEGIN SELECT RAISE(ABORT,'injected history failure'); END`)
		for _, query := range []string{
			"UPDATE notes SET content='Unrecorded' WHERE id=1",
			"UPDATE notes SET privacy_locked=1 WHERE id=1",
			"DELETE FROM notes WHERE id=1",
			"INSERT INTO notes(user_id,title) VALUES(1,'Unrecorded')",
		} {
			if _, err := DB.Exec(query); err == nil {
				t.Fatalf("write committed without its event: %s", query)
			}
			if after := readSyncState(t); !reflect.DeepEqual(before, after) {
				t.Fatalf("event failure left a partial note/version/registry write: %s", query)
			}
		}
	})
}

func TestMobileSyncHistoryBackfillsExistingFoundation(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		path := syncHistoryFixture(t, key)
		syncExec(t, "INSERT INTO notes(user_id,title,content) VALUES(1,'Keep','Original')")
		syncExec(t, "UPDATE notes SET content='Latest' WHERE id=1")
		before := readSyncState(t)
		// Model the previous local storage slice: identities/versions exist,
		// but no history tables do. Installation must not reseed those versions.
		syncExec(t, "DROP TABLE mobile_sync_events; DROP TABLE mobile_sync_notes;")
		DB.Close()
		if err := InitDBWithKey(path, key); err != nil {
			t.Fatal(err)
		}
		after := readSyncState(t)
		if after.Epoch != before.Epoch || after.Sequence != before.Sequence ||
			!reflect.DeepEqual(after.Notes, before.Notes) || !reflect.DeepEqual(after.Accounts, before.Accounts) ||
			len(after.Registry) != 1 || len(after.History) != 1 || after.History[0].Sequence != before.Sequence {
			t.Fatalf("history migration changed foundation or failed to seed current state: %+v", after)
		}
		DB.Close()
		if err := InitDBWithKey(path, key); err != nil {
			t.Fatal(err)
		}
		if reopened := readSyncState(t); !reflect.DeepEqual(after, reopened) {
			t.Fatal("repeated migration duplicated or changed seeded history")
		}
		syncExec(t, "UPDATE notes SET privacy_locked=1 WHERE id=1")
		if state := readSyncState(t); state.Sequence != before.Sequence+1 || len(state.History) != 2 {
			t.Fatal("upgraded triggers do not append subsequent history")
		}
	})
}

// A transaction rollback must undo history from every write, including a
// deletion that would otherwise permanently reserve an identity as deleted.
func TestMobileSyncHistoryTransactionRollback(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		syncHistoryFixture(t, key)
		syncExec(t, "INSERT INTO notes(user_id,title,content) VALUES(1,'Keep','Keep')")
		before := readSyncState(t)
		tx, err := DB.Begin()
		if err != nil {
			t.Fatal(err)
		}
		defer tx.Rollback()
		if _, err := tx.Exec(`UPDATE notes SET user_id=2,privacy_locked=1 WHERE id=1;
			INSERT INTO notes(user_id,title) VALUES(2,'Rolled back');
			DELETE FROM notes WHERE id=1;`); err != nil {
			t.Fatal(err)
		}
		if err := tx.Rollback(); err != nil {
			t.Fatal(err)
		}
		if after := readSyncState(t); !reflect.DeepEqual(before, after) {
			t.Fatal("rollback retained events or changed UUID reservations")
		}
	})
}
