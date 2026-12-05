package main

import (
	"context"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
	"time"

	"gnotes/internal/db"
)

type mobileTestFixture struct {
	mux   *http.ServeMux
	login testLogin
	other testLogin
	epoch string
	path  string
}

type mobilePoolCheckingWriter struct {
	*httptest.ResponseRecorder
	check func() error
	err   error
}

func (w *mobilePoolCheckingWriter) Write(body []byte) (int, error) {
	if w.check != nil {
		w.err = w.check()
		w.check = nil
	}
	return w.ResponseRecorder.Write(body)
}

func newMobileFixture(t *testing.T, key []byte) mobileTestFixture {
	t.Helper()
	path := filepath.Join(t.TempDir(), "mobile.db")
	if err := db.InitDBWithKey(path, key); err != nil {
		t.Fatal(err)
	}
	t.Cleanup(func() { db.DB.Close() })
	mustRecoveryExec(t, `INSERT INTO users(id,username,password_hash,created_at)
		VALUES(1,'rick',X'00',CURRENT_TIMESTAMP),(2,'other',X'00',CURRENT_TIMESTAMP)`)
	login := func(id int, name string) testLogin {
		w := httptest.NewRecorder()
		finishAuthentication(w, httptest.NewRequest("POST", "/api/auth/login", nil), id, name, "user")
		if w.Code != http.StatusOK || len(w.Result().Cookies()) != 1 {
			t.Fatalf("fixture session failed: %d %s", w.Code, w.Body.String())
		}
		var result struct {
			CSRF string `json:"csrf_token"`
		}
		if err := json.Unmarshal(w.Body.Bytes(), &result); err != nil || result.CSRF == "" {
			t.Fatalf("fixture session missing CSRF: %v", err)
		}
		return testLogin{cookie: w.Result().Cookies()[0], csrf: result.CSRF}
	}
	f := mobileTestFixture{mux: http.NewServeMux(), login: login(1, "rick"), other: login(2, "other"), path: path}
	registerMobileRoutes(f.mux)
	if err := db.DB.QueryRow("SELECT epoch FROM mobile_sync_state WHERE id=1").Scan(&f.epoch); err != nil {
		t.Fatal(err)
	}
	return f
}

func (f mobileTestFixture) request(method, path string, login testLogin) *httptest.ResponseRecorder {
	r := httptest.NewRequest(method, path, nil)
	if login.cookie != nil {
		r.AddCookie(login.cookie)
	}
	w := httptest.NewRecorder()
	f.mux.ServeHTTP(w, r)
	return w
}

func (f mobileTestFixture) notePath(id string) string {
	return mobilePrefix + "notes/" + id + "?epoch=" + f.epoch
}

func mobileNoteUUID(t *testing.T, id int) string {
	t.Helper()
	var uuid string
	if err := db.DB.QueryRow("SELECT sync_id FROM notes WHERE id=?", id).Scan(&uuid); err != nil {
		t.Fatal(err)
	}
	return uuid
}

func mobileTestJSON(t *testing.T, w *httptest.ResponseRecorder, status int) map[string]any {
	t.Helper()
	if w.Code != status || w.Header().Get("Cache-Control") != "no-store" ||
		!strings.HasPrefix(w.Header().Get("Content-Type"), "application/json") {
		t.Fatalf("mobile HTTP response: %d %v %s", w.Code, w.Header(), w.Body.String())
	}
	var result map[string]any
	if err := json.Unmarshal(w.Body.Bytes(), &result); err != nil {
		t.Fatalf("invalid JSON: %v: %s", err, w.Body.String())
	}
	return result
}

func mobileTestError(t *testing.T, w *httptest.ResponseRecorder, status int, code string) {
	t.Helper()
	result := mobileTestJSON(t, w, status)
	detail, ok := result["error"].(map[string]any)
	if !ok || detail["code"] != code || detail["message"] == "" || detail["retryable"] != (status == 503) {
		t.Fatalf("incorrect mobile error: %s", w.Body.String())
	}
	if w.Header().Get("Set-Cookie") != "" {
		t.Fatal("mobile error cleared or changed a session cookie")
	}
}

func mobileTestKeys(t *testing.T, record map[string]any, fields ...string) {
	t.Helper()
	if len(record) != len(fields) {
		t.Fatalf("unexpected record fields: %+v", record)
	}
	for _, field := range fields {
		if _, exists := record[field]; !exists {
			t.Fatalf("missing %s: %+v", field, record)
		}
	}
}

func TestMobileReads(t *testing.T) {
	runMobileReadTests(t, nil)
}

func runMobileReadTests(t *testing.T, key []byte) {
	t.Run("session", func(t *testing.T) {
		f := newMobileFixture(t, key)
		result := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200)
		var accountID string
		if err := db.DB.QueryRow("SELECT sync_id FROM users WHERE id=1").Scan(&accountID); err != nil {
			t.Fatal(err)
		}
		if result["protocol"] != float64(1) || result["account_id"] != accountID || result["epoch"] != f.epoch ||
			result["username"] != "rick" || result["csrf_token"] != f.login.csrf ||
			!reflect.DeepEqual(result["capabilities"], []any{"read", "snapshot", "changes", "create", "edit", "local_recovery"}) {
			t.Fatalf("session identity/capability mismatch: %+v", result)
		}
		limits, ok := result["limits"].(map[string]any)
		if !ok || limits["content_bytes"] != float64(maxNoteBodyBytes) || limits["request_bytes"] != float64(maxJSONBodyBytes) ||
			limits["page_bytes"] != float64(mobilePageBytes) {
			t.Fatalf("incorrect limits: %+v", result)
		}
		other := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.other), 200)
		if other["account_id"] == accountID || other["username"] != "other" || other["csrf_token"] != f.other.csrf {
			t.Fatal("session exposed another account's identity/CSRF")
		}
		mustRecoveryExec(t, "UPDATE users SET username='renamed' WHERE id=1")
		renamed := mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200)
		if renamed["account_id"] != accountID || renamed["username"] != "renamed" {
			t.Fatal("identity changed with display name or session served stale name")
		}
	})

	t.Run("readable-collections-and-large-version", func(t *testing.T) {
		f := newMobileFixture(t, key)
		created := time.Date(2026, 11, 29, 10, 2, 3, 0, time.FixedZone("JST", 9*3600))
		mustRecoveryExec(t, `INSERT INTO notes(user_id,title,content,tags,created_at,pinned,favorited,locked,background_color)
			VALUES(1,'日本語','**Markdown** <script>text</script>','["work"]',?,1,1,1,'sage')`, created)
		id := mobileNoteUUID(t, 1)
		for _, state := range []string{"active", "archived", "trashed"} {
			if state == "archived" {
				mustRecoveryExec(t, "UPDATE notes SET archived_at=? WHERE id=1", created.Add(time.Hour))
			}
			if state == "trashed" {
				mustRecoveryExec(t, "UPDATE notes SET deleted_at=? WHERE id=1", created.Add(2*time.Hour))
			}
			record := mobileTestJSON(t, f.request("GET", f.notePath(id), f.login), 200)
			mobileTestKeys(t, record, "kind", "note_id", "version", "state", "title", "content", "tags", "created_at", "archived_at", "deleted_at", "pinned", "favorited", "background_color", "read_only")
			if record["kind"] != "note" || record["note_id"] != id || record["state"] != state ||
				record["content"] != "**Markdown** <script>text</script>" || record["title"] != "日本語" ||
				record["created_at"] != "2026-11-29T01:02:03Z" || record["read_only"] != true ||
				record["pinned"] != true || record["favorited"] != true || record["background_color"] != "sage" ||
				!reflect.DeepEqual(record["tags"], []any{"work"}) {
				t.Fatalf("note lost source/collection metadata: %+v", record)
			}
			if state == "active" && (record["archived_at"] != nil || record["deleted_at"] != nil) {
				t.Fatal("active note has non-null collection dates")
			}
			if state != "active" && record["archived_at"] != "2026-11-29T02:02:03Z" {
				t.Fatal("archive date lost/not UTC")
			}
			if state == "trashed" && record["deleted_at"] != "2026-11-29T03:02:03Z" {
				t.Fatal("trash date lost/not UTC")
			}
		}
		mustRecoveryExec(t, "UPDATE mobile_sync_state SET sequence=9007199254740992 WHERE id=1")
		mustRecoveryExec(t, "UPDATE notes SET title='Large revision',tags='null' WHERE id=1")
		record := mobileTestJSON(t, f.request("GET", f.notePath(id), f.login), 200)
		if record["version"] != "9007199254740993" || !reflect.DeepEqual(record["tags"], []any{}) {
			t.Fatalf("version precision/empty tag array lost: %+v", record)
		}
	})

	t.Run("private-redaction-in-every-collection", func(t *testing.T) {
		f := newMobileFixture(t, key)
		mustRecoveryExec(t, `INSERT INTO notes(user_id,title,content,tags,created_at,locked,privacy_locked)
			VALUES(1,'SecretTitle','SecretBody','["SecretTag"]',CURRENT_TIMESTAMP,1,1)`)
		id := mobileNoteUUID(t, 1)
		for _, state := range []string{"active", "archived", "trashed"} {
			if state == "archived" {
				mustRecoveryExec(t, "UPDATE notes SET archived_at=CURRENT_TIMESTAMP WHERE id=1")
			}
			if state == "trashed" {
				mustRecoveryExec(t, "UPDATE notes SET deleted_at=CURRENT_TIMESTAMP WHERE id=1")
			}
			for _, hide := range []bool{false, true} {
				mustRecoveryExec(t, "UPDATE notes SET privacy_hide_title=? WHERE id=1", hide)
				response := f.request("GET", f.notePath(id), f.login)
				record := mobileTestJSON(t, response, 200)
				mobileTestKeys(t, record, "kind", "note_id", "version", "state", "title", "hide_title", "read_only")
				if record["kind"] != "private" || record["state"] != state || record["hide_title"] != hide || record["read_only"] != true ||
					(hide && record["title"] != nil) || (!hide && record["title"] != "SecretTitle") ||
					strings.Contains(response.Body.String(), "SecretBody") || strings.Contains(response.Body.String(), "SecretTag") ||
					(hide && strings.Contains(response.Body.String(), "SecretTitle")) {
					t.Fatalf("privacy response leaked content/state: %s", response.Body.String())
				}
			}
		}
		mustRecoveryExec(t, "UPDATE notes SET privacy_locked=0 WHERE id=1")
		unlocked := mobileTestJSON(t, f.request("GET", f.notePath(id), f.login), 200)
		if unlocked["kind"] != "note" || unlocked["content"] != "SecretBody" || unlocked["state"] != "trashed" {
			t.Fatal("unlock did not restore current readable state")
		}
	})

	t.Run("ownership-deletion-and-nonexistence", func(t *testing.T) {
		f := newMobileFixture(t, key)
		mustRecoveryExec(t, `INSERT INTO notes(user_id,title,content,created_at) VALUES
			(1,'Own','Secret',CURRENT_TIMESTAMP),(2,'Other','OtherSecret',CURRENT_TIMESTAMP),
			(NULL,'Unowned','LegacySecret',CURRENT_TIMESTAMP)`)
		own, other, unowned := mobileNoteUUID(t, 1), mobileNoteUUID(t, 2), mobileNoteUUID(t, 3)
		unknown := "00000000-0000-4000-8000-000000000000"
		unknownResponse := f.request("GET", f.notePath(unknown), f.login)
		mobileTestError(t, unknownResponse, 404, "note_unavailable")
		for _, id := range []string{other, unowned} {
			response := f.request("GET", f.notePath(id), f.login)
			mobileTestError(t, response, 404, "note_unavailable")
			if response.Body.String() != unknownResponse.Body.String() {
				t.Fatal("unowned note existence disclosed")
			}
		}
		mustRecoveryExec(t, "DELETE FROM notes WHERE id=1")
		tombstone := mobileTestJSON(t, f.request("GET", f.notePath(own), f.login), 200)
		mobileTestKeys(t, tombstone, "kind", "note_id", "version")
		if tombstone["kind"] != "deleted" || tombstone["note_id"] != own || tombstone["version"] != "4" {
			t.Fatalf("wrong tombstone: %+v", tombstone)
		}
		mobileTestError(t, f.request("GET", f.notePath(own), f.other), 404, "note_unavailable")
		mustRecoveryExec(t, "UPDATE notes SET user_id=1 WHERE id=2")
		mobileTestError(t, f.request("GET", f.notePath(other), f.other), 404, "note_unavailable")
		mobileTestJSON(t, f.request("GET", f.notePath(other), f.login), 200)
	})

	t.Run("validation-and-routing", func(t *testing.T) {
		f := newMobileFixture(t, key)
		id := "00000000-0000-4000-8000-000000000000"
		for _, target := range []string{
			mobilePrefix + "session?account_id=2", mobilePrefix + "notes/1?epoch=" + f.epoch,
			mobilePrefix + "notes/", mobilePrefix + "notes/" + id,
			f.notePath(id) + "&epoch=" + f.epoch, f.notePath(id) + "&user_id=2",
			mobilePrefix + "notes/" + id + "?epoch=bad", f.notePath(id) + "&bad=%zz",
		} {
			mobileTestError(t, f.request("GET", target, f.login), 400, "invalid_request")
		}
		mobileTestError(t, f.request("GET", mobilePrefix+"notes/"+id+"?epoch="+id, f.login), 409, "epoch_mismatch")
		for _, target := range []string{mobilePrefix + "session", f.notePath(id)} {
			w := f.request("POST", target, f.login)
			mobileTestError(t, w, 405, "method_not_allowed")
			if w.Header().Get("Allow") != "GET" {
				t.Fatal("missing method guidance")
			}
		}
		mobileTestError(t, f.request("GET", mobilePrefix+"unsupported", f.login), 404, "endpoint_unavailable")
	})

	for _, condition := range []string{"missing-cookie", "invalid-cookie", "expired", "revoked", "inactive", "account-deleted"} {
		t.Run("authentication-"+condition, func(t *testing.T) {
			f := newMobileFixture(t, key)
			login := f.login
			switch condition {
			case "missing-cookie":
				login = testLogin{}
			case "invalid-cookie":
				login.cookie = &http.Cookie{Name: sessionCookieName, Value: "not-a-session"}
			case "expired":
				mustRecoveryExec(t, "UPDATE sessions SET expires_at=? WHERE user_id=1", time.Now().Add(-time.Hour))
			case "revoked":
				mustRecoveryExec(t, "DELETE FROM sessions WHERE user_id=1")
			case "inactive":
				mustRecoveryExec(t, "UPDATE users SET active=0 WHERE id=1")
			case "account-deleted":
				mustRecoveryExec(t, "DELETE FROM users WHERE id=1")
			}
			for _, path := range []string{mobilePrefix + "session", f.notePath("00000000-0000-4000-8000-000000000000")} {
				mobileTestError(t, f.request("GET", path, login), 401, "authentication_required")
			}
		})
	}

	t.Run("backend-failures-preserve-session", func(t *testing.T) {
		f := newMobileFixture(t, key)
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Keep','Secret',CURRENT_TIMESTAMP)")
		id := mobileNoteUUID(t, 1)
		mustRecoveryExec(t, "UPDATE mobile_sync_notes SET version=version+1")
		mobileTestError(t, f.request("GET", f.notePath(id), f.login), 503, "temporarily_unavailable")
		mustRecoveryExec(t, "DELETE FROM mobile_sync_state")
		mobileTestError(t, f.request("GET", mobilePrefix+"session", f.login), 503, "temporarily_unavailable")
		db.DB.Close()
		mobileTestError(t, f.request("GET", mobilePrefix+"session", f.login), 503, "temporarily_unavailable")
	})

	t.Run("release-database-before-http-write", func(t *testing.T) {
		f := newMobileFixture(t, key)
		request := httptest.NewRequest("GET", mobilePrefix+"session", nil)
		request.AddCookie(f.login.cookie)
		response := &mobilePoolCheckingWriter{ResponseRecorder: httptest.NewRecorder(), check: func() error {
			ctx, cancel := context.WithTimeout(context.Background(), time.Second)
			defer cancel()
			var one int
			return db.DB.QueryRowContext(ctx, "SELECT 1").Scan(&one)
		}}
		f.mux.ServeHTTP(response, request)
		if response.err != nil {
			t.Fatalf("HTTP output held the only database connection: %v", response.err)
		}
		mobileTestJSON(t, response.ResponseRecorder, 200)
	})

	t.Run("cancellation-preserves-session", func(t *testing.T) {
		f := newMobileFixture(t, key)
		ctx, cancel := context.WithCancel(context.Background())
		cancel()
		request := httptest.NewRequest("GET", mobilePrefix+"session", nil).WithContext(ctx)
		request.AddCookie(f.login.cookie)
		response := httptest.NewRecorder()
		f.mux.ServeHTTP(response, request)
		if response.Body.Len() != 0 || response.Header().Get("Set-Cookie") != "" {
			t.Fatal("canceled request reported an authentication result or changed cookie")
		}
		mobileTestJSON(t, f.request("GET", mobilePrefix+"session", f.login), 200)
	})
}
