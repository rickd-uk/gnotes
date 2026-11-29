//go:build cgo && (sqlite_fts5 || fts5)

package db

import (
	"database/sql"
	"fmt"
	"path/filepath"
	"reflect"
	"regexp"
	"sync"
	"testing"

	"gnotes/internal/storage"
)

var canonicalSyncUUID = regexp.MustCompile(`^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$`)

func syncStorageModes(t *testing.T, test func(*testing.T, []byte)) {
	t.Helper()
	t.Run("plaintext", func(t *testing.T) { test(t, nil) })
	t.Run("encrypted", func(t *testing.T) {
		test(t, []byte("0123456789abcdef0123456789abcdef"))
	})
}

func syncExec(t *testing.T, query string, args ...any) sql.Result {
	t.Helper()
	result, err := DB.Exec(query, args...)
	if err != nil {
		t.Fatal(err)
	}
	return result
}

type syncStateSnapshot struct {
	Epoch    string
	Sequence int64
	Accounts []string
	Notes    []syncNoteSnapshot
	History  []syncHistoryEntry
	Registry []syncRegistryEntry
}

type syncHistoryEntry struct {
	UserID, Sequence int64
	NoteID           string
}

type syncRegistryEntry struct {
	NoteID  string
	UserID  sql.NullInt64
	Version int64
	Deleted bool
}

type syncNoteSnapshot struct {
	ID                   int64
	UUID                 string
	Version, BrowserRev  int64
	Title, Content, Tags sql.NullString
	Owner                sql.NullInt64
}

func readSyncState(t *testing.T) syncStateSnapshot {
	t.Helper()
	var state syncStateSnapshot
	if err := DB.QueryRow("SELECT epoch,sequence FROM mobile_sync_state WHERE id=1").Scan(&state.Epoch, &state.Sequence); err != nil {
		t.Fatal(err)
	}
	rows, err := DB.Query("SELECT sync_id FROM users ORDER BY id")
	if err != nil {
		t.Fatal(err)
	}
	for rows.Next() {
		var id string
		if err := rows.Scan(&id); err != nil {
			t.Fatal(err)
		}
		state.Accounts = append(state.Accounts, id)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	rows.Close()
	rows, err = DB.Query("SELECT id,sync_id,sync_version,revision,title,content,tags,user_id FROM notes ORDER BY id")
	if err != nil {
		t.Fatal(err)
	}
	for rows.Next() {
		var note syncNoteSnapshot
		if err := rows.Scan(&note.ID, &note.UUID, &note.Version, &note.BrowserRev, &note.Title, &note.Content, &note.Tags, &note.Owner); err != nil {
			t.Fatal(err)
		}
		state.Notes = append(state.Notes, note)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	rows.Close()
	rows, err = DB.Query("SELECT user_id,sequence,note_id FROM mobile_sync_events ORDER BY user_id,sequence")
	if err != nil {
		t.Fatal(err)
	}
	for rows.Next() {
		var event syncHistoryEntry
		if err := rows.Scan(&event.UserID, &event.Sequence, &event.NoteID); err != nil {
			t.Fatal(err)
		}
		state.History = append(state.History, event)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	rows.Close()
	rows, err = DB.Query("SELECT note_id,user_id,version,deleted FROM mobile_sync_notes ORDER BY note_id")
	if err != nil {
		t.Fatal(err)
	}
	defer rows.Close()
	for rows.Next() {
		var identity syncRegistryEntry
		if err := rows.Scan(&identity.NoteID, &identity.UserID, &identity.Version, &identity.Deleted); err != nil {
			t.Fatal(err)
		}
		state.Registry = append(state.Registry, identity)
	}
	if err := rows.Err(); err != nil {
		t.Fatal(err)
	}
	return state
}

func TestMobileSyncMigrationAndRestart(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		path := filepath.Join(t.TempDir(), "legacy.db")
		legacy, err := storage.Open(path, key, "rwc")
		if err != nil {
			t.Fatal(err)
		}
		_, err = legacy.Exec(`
		CREATE TABLE users(id INTEGER PRIMARY KEY AUTOINCREMENT, username TEXT UNIQUE NOT NULL,
			password_hash BLOB NOT NULL, created_at DATETIME NOT NULL);
		CREATE TABLE notes(id INTEGER PRIMARY KEY AUTOINCREMENT, user_id INTEGER REFERENCES users(id),
			title TEXT, content TEXT, created_at DATETIME, revision INTEGER NOT NULL DEFAULT 0,
			tags TEXT NOT NULL DEFAULT '[]', archived_at DATETIME, deleted_at DATETIME,
			privacy_locked INTEGER NOT NULL DEFAULT 0);
		INSERT INTO users(id,username,password_hash,created_at) VALUES
			(1,'alice',X'00','2026-11-01'),(2,'bob',X'00','2026-11-02');
		INSERT INTO notes(id,user_id,title,content,created_at,revision,tags,archived_at,deleted_at,privacy_locked) VALUES
			(11,1,'Keep 日本語','  Markdown **unchanged**', '2026-11-01',17,'["work"]',NULL,NULL,0),
			(12,2,'Private archive','secret','2026-11-02',23,'[]','2026-11-03',NULL,1),
			(13,NULL,NULL,NULL,'2026-11-03',0,'[]',NULL,'2026-11-04',0);`)
		legacy.Close()
		if err != nil {
			t.Fatal(err)
		}
		if err := InitDBWithKey(path, key); err != nil {
			t.Fatal(err)
		}
		t.Cleanup(func() { DB.Close() })
		before := readSyncState(t)
		if !canonicalSyncUUID.MatchString(before.Epoch) || before.Sequence != 3 {
			t.Fatalf("invalid epoch/initial sequence: %+v", before)
		}
		seen := map[string]bool{before.Epoch: true}
		for _, id := range before.Accounts {
			if !canonicalSyncUUID.MatchString(id) || seen[id] {
				t.Fatalf("invalid or duplicate account identity: %q", id)
			}
			seen[id] = true
		}
		for i, note := range before.Notes {
			if !canonicalSyncUUID.MatchString(note.UUID) || seen[note.UUID] || note.Version != int64(i+1) {
				t.Fatalf("invalid note identity/version: %+v", note)
			}
			seen[note.UUID] = true
		}
		if len(before.Accounts) != 2 || len(before.Notes) != 3 ||
			before.Notes[0].Title.String != "Keep 日本語" || before.Notes[0].Content.String != "  Markdown **unchanged**" ||
			before.Notes[0].BrowserRev != 17 || before.Notes[0].Tags.String != `["work"]` ||
			before.Notes[1].BrowserRev != 23 || before.Notes[2].Owner.Valid || before.Notes[2].Content.Valid {
			t.Fatalf("migration changed legacy source data: %+v", before)
		}
		var private int
		var archive, deleted sql.NullString
		if err := DB.QueryRow("SELECT privacy_locked,archived_at,deleted_at FROM notes WHERE id=12").Scan(&private, &archive, &deleted); err != nil || private != 1 || !archive.Valid || deleted.Valid {
			t.Fatalf("collection/privacy changed: %d %v %v %v", private, archive, deleted, err)
		}
		for range 2 {
			DB.Close()
			if err := InitDBWithKey(path, key); err != nil {
				t.Fatal(err)
			}
			if after := readSyncState(t); !reflect.DeepEqual(before, after) {
				t.Fatalf("identities, versions or source changed on restart:\nbefore=%+v\nafter=%+v", before, after)
			}
		}
	})
}

func TestMobileSyncVersionsTrackMaterialChanges(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		if err := InitDBWithKey(filepath.Join(t.TempDir(), "versions.db"), key); err != nil {
			t.Fatal(err)
		}
		t.Cleanup(func() { DB.Close() })
		syncExec(t, "PRAGMA recursive_triggers=ON")
		syncExec(t, `INSERT INTO users(username,password_hash,created_at) VALUES('alice',X'00',CURRENT_TIMESTAMP),('bob',X'00',CURRENT_TIMESTAMP)`)
		result := syncExec(t, `INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Initial','Original',CURRENT_TIMESTAMP)`)
		id, err := result.LastInsertId()
		if err != nil || id != 1 {
			t.Fatalf("insert ID changed by triggers: %d %v", id, err)
		}
		initial := readSyncState(t)
		if initial.Sequence != 1 || initial.Notes[0].Version != 1 || !canonicalSyncUUID.MatchString(initial.Notes[0].UUID) ||
			!canonicalSyncUUID.MatchString(initial.Accounts[0]) || initial.Accounts[0] == initial.Accounts[1] {
			t.Fatalf("new rows lack distinct identities/versions: %+v", initial)
		}
		changes := []string{
			"title=NULL", "title='New title'", "content='Maintenance edit'",
			"content='Browser edit',revision=revision+1", "tags='[\"work\"]'",
			"pinned=1", "favorited=1", "background_color='sage'", "locked=1",
			"privacy_locked=1", "privacy_hide_title=1", "archived_at='2026-11-29'",
			"deleted_at='2026-11-30'", "user_id=2", "created_at='2026-11-01'",
		}
		for i, change := range changes {
			syncExec(t, "UPDATE notes SET "+change+" WHERE id=1")
			got := readSyncState(t)
			if got.Sequence != int64(i+2) || got.Notes[0].Version != got.Sequence || got.Notes[0].UUID != initial.Notes[0].UUID {
				t.Fatalf("%s did not advance exactly once: %+v", change, got)
			}
			wantEvents, events := 1, 0
			if change == "user_id=2" {
				wantEvents = 2 // Notify both the former and current owner.
			}
			for _, event := range got.History {
				if event.Sequence == got.Sequence && event.NoteID == initial.Notes[0].UUID {
					events++
				}
			}
			if events != wantEvents || got.Registry[0].Version != got.Sequence ||
				got.Registry[0].Deleted || got.Registry[0].UserID != got.Notes[0].Owner {
				t.Fatalf("%s not captured in registry/history: %+v", change, got)
			}
		}
		before := readSyncState(t)
		for _, update := range []string{
			"rendered_content='<p>new cache</p>'", "revision=revision+1",
			"title=title,content=content,tags=tags,privacy_locked=privacy_locked,deleted_at=deleted_at",
		} {
			syncExec(t, "UPDATE notes SET "+update+" WHERE id=1")
			got := readSyncState(t)
			if got.Sequence != before.Sequence || got.Notes[0].Version != before.Notes[0].Version ||
				!reflect.DeepEqual(got.History, before.History) || !reflect.DeepEqual(got.Registry, before.Registry) {
				t.Fatalf("cache/bookkeeping/no-op advanced version: %s %+v", update, got)
			}
		}
		syncExec(t, "DELETE FROM notes WHERE id=1")
		after := readSyncState(t)
		if len(after.Notes) != 0 || after.Sequence != before.Sequence+1 {
			t.Fatalf("delete did not advance sequence: %+v", after)
		}
	})
}

func TestMobileSyncRollbackAndIdentityGuards(t *testing.T) {
	syncStorageModes(t, func(t *testing.T, key []byte) {
		if err := InitDBWithKey(filepath.Join(t.TempDir(), "rollback.db"), key); err != nil {
			t.Fatal(err)
		}
		t.Cleanup(func() { DB.Close() })
		syncExec(t, `INSERT INTO users(username,password_hash,created_at) VALUES('alice',X'00',CURRENT_TIMESTAMP)`)
		syncExec(t, `INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Keep','Keep',CURRENT_TIMESTAMP)`)
		before := readSyncState(t)
		tx, err := DB.Begin()
		if err != nil {
			t.Fatal(err)
		}
		if _, err := tx.Exec(`UPDATE notes SET content='Uncommitted';
			INSERT INTO notes(title,content) VALUES('Uncommitted','Uncommitted');
			DELETE FROM notes WHERE id=1;`); err != nil {
			tx.Rollback()
			t.Fatal(err)
		}
		if err := tx.Rollback(); err != nil {
			t.Fatal(err)
		}
		if after := readSyncState(t); !reflect.DeepEqual(before, after) {
			t.Fatalf("rollback retained sync state: before=%+v after=%+v", before, after)
		}
		for _, table := range []string{"users", "notes"} {
			for _, replacement := range []string{"", "not-a-uuid", "00000000-0000-4000-8000-000000000000"} {
				if _, err := DB.Exec("UPDATE "+table+" SET sync_id=? WHERE id=1", replacement); err == nil {
					t.Fatalf("changed immutable %s identity to %q", table, replacement)
				}
			}
		}
		for _, id := range []string{before.Notes[0].UUID, "NOT-A-UUID", "00000000-0000-4000-8000-00000000000G"} {
			if _, err := DB.Exec("INSERT INTO notes(title,content,sync_id) VALUES('Duplicate','Duplicate',?)", id); err == nil {
				t.Fatalf("inserted duplicate/invalid note UUID: %q", id)
			}
		}
		if after := readSyncState(t); !reflect.DeepEqual(before, after) {
			t.Fatal("rejected identity write changed note/sequence")
		}
		// Overflow must fail closed instead of converting SQLite INTEGER to REAL
		// and losing the monotonic 64-bit protocol identity.
		syncExec(t, "UPDATE mobile_sync_state SET sequence=9223372036854775807 WHERE id=1")
		if _, err := DB.Exec("UPDATE notes SET title='Overflow' WHERE id=1"); err == nil {
			t.Fatal("sequence overflow accepted")
		}
		after := readSyncState(t)
		if after.Sequence != 9223372036854775807 || !reflect.DeepEqual(before.Notes, after.Notes) {
			t.Fatalf("overflow changed state: %+v", after)
		}
	})
}

func TestMobileSyncMigrationFailureIsAtomic(t *testing.T) {
	database, err := storage.Open(filepath.Join(t.TempDir(), "failed-migration.db"), nil, "rwc")
	if err != nil {
		t.Fatal(err)
	}
	defer database.Close()
	if _, err := database.Exec(`CREATE TABLE users(id INTEGER PRIMARY KEY,username TEXT);
		CREATE TABLE notes(id INTEGER PRIMARY KEY);
		INSERT INTO users VALUES(1,'keep');
		CREATE TRIGGER injected_failure BEFORE UPDATE ON users BEGIN
			SELECT RAISE(ABORT,'injected migration failure'); END;`); err != nil {
		t.Fatal(err)
	}
	if err := migrateMobileSync(database); err == nil {
		t.Fatal("injected migration failure succeeded")
	}
	var count int
	if err := database.QueryRow("SELECT count(*) FROM sqlite_master WHERE name='mobile_sync_state'").Scan(&count); err != nil || count != 0 {
		t.Fatalf("failed migration left state table: %d %v", count, err)
	}
	if _, err := database.Exec("SELECT sync_id FROM users"); err == nil {
		t.Fatal("failed migration left identity column")
	}
	if _, err := database.Exec("SELECT sync_version FROM notes"); err == nil {
		t.Fatal("failed migration left version column")
	}
	var username string
	if err := database.QueryRow("SELECT username FROM users WHERE id=1").Scan(&username); err != nil || username != "keep" {
		t.Fatalf("failed migration changed source data: %q %v", username, err)
	}
}

func TestMobileSyncConcurrentInsertVersions(t *testing.T) {
	path := filepath.Join(t.TempDir(), "concurrent-sync.db")
	InitDB(path)
	t.Cleanup(func() { DB.Close() })
	syncExec(t, "INSERT INTO users(username,password_hash,created_at) VALUES('writer',X'00',CURRENT_TIMESTAMP)")
	// Two independent pools exercise SQLite's write transactions, not just the
	// application's one-connection pool serializing goroutines for us.
	other, err := storage.Open(path, nil, "rw")
	if err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { other.Close() })
	const writes = 20
	failures := make(chan error, writes)
	var wg sync.WaitGroup
	for i := range writes {
		writer := DB
		if i%2 == 1 {
			writer = other
		}
		wg.Add(1)
		go func() {
			defer wg.Done()
			_, err := writer.Exec("INSERT INTO notes(user_id,title,content) VALUES(1,?, 'Keep')", fmt.Sprint(i))
			failures <- err
		}()
	}
	wg.Wait()
	close(failures)
	for err := range failures {
		if err != nil {
			t.Fatal(err)
		}
	}
	var notes, identities, versions int
	if err := DB.QueryRow("SELECT count(*),count(DISTINCT sync_id),count(DISTINCT sync_version) FROM notes").Scan(&notes, &identities, &versions); err != nil {
		t.Fatal(err)
	}
	if state := readSyncState(t); notes != writes || identities != writes || versions != writes || state.Sequence != writes ||
		len(state.History) != writes || len(state.Registry) != writes {
		t.Fatalf("concurrent identity/version collision: notes=%d identities=%d versions=%d sequence=%d", notes, identities, versions, state.Sequence)
	}
}
