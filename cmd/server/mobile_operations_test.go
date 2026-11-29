package main

import (
	"context"
	"encoding/hex"
	"encoding/json"
	"io"
	"net/http/httptest"
	"reflect"
	"sort"
	"strings"
	"sync"
	"testing"
	"time"

	"gnotes/internal/db"
)

func mobileTestUUID(t *testing.T) string {
	t.Helper()
	id, err := newMobileUUID()
	if err != nil {
		t.Fatal(err)
	}
	return id
}

func mobileCreateInput(t *testing.T, f mobileTestFixture) map[string]any {
	t.Helper()
	return map[string]any{"epoch": f.epoch, "operation_id": mobileTestUUID(t), "action": "create",
		"note_id": mobileTestUUID(t), "title": "Draft", "content": "*first*", "tags": []string{"Work", "personal"}}
}

func mobileEditInput(t *testing.T, create map[string]any, version string) map[string]any {
	t.Helper()
	return map[string]any{"epoch": create["epoch"], "operation_id": mobileTestUUID(t), "action": "edit",
		"note_id": create["note_id"], "base_version": version, "title": "Updated", "content": "Phone edit", "tags": []string{"Work", "personal"}}
}

func mobileOperationJSON(t *testing.T, input map[string]any) string {
	t.Helper()
	encoded, err := json.Marshal(input)
	if err != nil {
		t.Fatal(err)
	}
	return string(encoded)
}

func mobileOperationRequest(f mobileTestFixture, raw string, login testLogin, csrf string) *httptest.ResponseRecorder {
	r := httptest.NewRequest("POST", mobilePrefix+"operations", strings.NewReader(raw))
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

func mobileOperationAck(t *testing.T, f mobileTestFixture, raw string, login testLogin) map[string]any {
	t.Helper()
	result := mobileTestJSON(t, mobileOperationRequest(f, raw, login, login.csrf), 200)
	mobileTestKeys(t, result, "operation_id", "note_id", "outcome", "committed_version")
	if result["outcome"] != "committed" {
		t.Fatal("missing commit acknowledgement")
	}
	if _, ok := result["committed_version"].(string); !ok {
		t.Fatal("committed version lost integer precision")
	}
	return result
}

func mobileOperationCounts(t *testing.T) [5]int64 {
	t.Helper()
	var counts [5]int64
	if err := db.DB.QueryRow(`SELECT (SELECT count(*) FROM notes),(SELECT count(*) FROM mobile_sync_events),
		(SELECT count(*) FROM mobile_sync_notes),(SELECT count(*) FROM mobile_sync_receipts),sequence
		FROM mobile_sync_state WHERE id=1`).Scan(&counts[0], &counts[1], &counts[2], &counts[3], &counts[4]); err != nil {
		t.Fatal(err)
	}
	return counts
}

type mobileDroppedWriter struct {
	*httptest.ResponseRecorder
	writes int
}

func (w *mobileDroppedWriter) Write([]byte) (int, error) {
	w.writes++
	return 0, io.ErrClosedPipe
}

func TestMobileOperations(t *testing.T) {
	runMobileOperationTests(t, nil)
}

// This persisted v1 encoding must survive future refactors/server upgrades.
// Expected value was calculated independently using Python hmac/struct.
func TestMobileOperationDigestV1Compatibility(t *testing.T) {
	key := make([]byte, 32)
	for i := range key {
		key[i] = byte(i)
	}
	session := mobileSession{AccountID: "00000000-0000-4000-8000-000000000004"}
	operation := mobileOperation{
		Epoch: "00000000-0000-4000-8000-000000000001", OperationID: "00000000-0000-4000-8000-000000000002",
		Action: "edit", NoteID: "00000000-0000-4000-8000-000000000003", BaseVersion: "42",
		Title: "A", Content: "Line 1\n日本語", Tags: []string{"Work", "personal"},
	}
	const expected = "d2578c9a312c5198d6f4c4bd8a73d785e5ef6c7986f76c4bb3fbe55b25bd9173"
	if got := hex.EncodeToString(mobileOperationDigest(key, session, operation)); got != expected {
		t.Fatal("v1 receipt digest changed; existing acknowledgements would stop replaying")
	}
}

func runMobileOperationTests(t *testing.T, key []byte) {
	t.Run("create-lost-response-and-canonical-replay", func(t *testing.T) {
		f := newMobileFixture(t, key)
		input := mobileCreateInput(t, f)
		input["content"] = `日本語 😀 literal \uD800`
		raw := mobileOperationJSON(t, input)
		r := httptest.NewRequest("POST", mobilePrefix+"operations", strings.NewReader(raw))
		r.AddCookie(f.login.cookie)
		r.Header.Set("Content-Type", "application/json")
		r.Header.Set("X-CSRF-Token", f.login.csrf)
		dropped := &mobileDroppedWriter{ResponseRecorder: httptest.NewRecorder()}
		f.mux.ServeHTTP(dropped, r)
		if dropped.writes == 0 || mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("response did not fail after the complete commit")
		}
		ack := mobileOperationAck(t, f, raw, f.login)
		if ack["operation_id"] != input["operation_id"] || ack["note_id"] != input["note_id"] || ack["committed_version"] != "1" {
			t.Fatal("retry changed operation identity/result")
		}
		// Whitespace/key ordering and equivalent Unicode escapes are transport
		// differences, not a different immutable typed payload.
		keys := make([]string, 0, len(input))
		for name := range input {
			keys = append(keys, name)
		}
		sort.Sort(sort.Reverse(sort.StringSlice(keys)))
		var fields []string
		for _, name := range keys {
			value, _ := json.Marshal(input[name])
			fields = append(fields, `"`+name+`" : `+string(value))
		}
		reordered := "{\n" + strings.Join(fields, ",\n") + "\n}"
		reordered = strings.ReplaceAll(reordered, "😀", `\ud83d\ude00`)
		if replay := mobileOperationAck(t, f, reordered, f.login); !reflect.DeepEqual(ack, replay) || mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("canonical replay duplicated the note/event/receipt")
		}
		note := mobileTestJSON(t, f.request("GET", f.notePath(input["note_id"].(string)), f.login), 200)
		if note["content"] != input["content"] || !reflect.DeepEqual(note["tags"], []any{"personal", "work"}) {
			t.Fatal("create altered text or bypassed normal tag rules")
		}
		for _, change := range []string{"title", "content", "note_id", "tags"} {
			changed := make(map[string]any)
			for name, value := range input {
				changed[name] = value
			}
			if change == "note_id" {
				changed[change] = mobileTestUUID(t)
			} else if change == "tags" {
				changed[change] = []string{"personal", "Work"}
			} else {
				changed[change] = "Different"
			}
			mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, changed), f.login, f.login.csrf), 409, "operation_id_reused")
		}
		if mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("reused operation ID changed committed state")
		}
	})

	t.Run("edit-browser-conflicts-and-archive", func(t *testing.T) {
		f := newMobileFixture(t, key)
		create := mobileCreateInput(t, f)
		mobileOperationAck(t, f, mobileOperationJSON(t, create), f.login)
		edit := mobileEditInput(t, create, "1")
		raw := mobileOperationJSON(t, edit)
		ack := mobileOperationAck(t, f, raw, f.login)
		if ack["committed_version"] != "2" {
			t.Fatal("edit did not advance version")
		}
		stale := authenticatedRequest(t, protect(updateNoteHandler, true), "PUT", "/api/notes/update?id=1",
			`{"title":"Web","content":"Stale browser","revision":0}`, f.login, true)
		if stale.Code != 409 {
			t.Fatal("phone edit failed to invalidate the browser revision")
		}
		current := authenticatedRequest(t, protect(updateNoteHandler, true), "PUT", "/api/notes/update?id=1",
			`{"title":"Web","content":"New browser edit","revision":1}`, f.login, true)
		if current.Code != 204 {
			t.Fatalf("browser update failed: %d", current.Code)
		}
		if replay := mobileOperationAck(t, f, raw, f.login); !reflect.DeepEqual(ack, replay) {
			t.Fatal("lost edit response did not retain original receipt")
		}
		staleEdit := mobileEditInput(t, create, "2")
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, staleEdit), f.login, f.login.csrf), 409, "version_conflict")
		mustRecoveryExec(t, "UPDATE notes SET favorited=1,archived_at=CURRENT_TIMESTAMP WHERE id=1")
		staleEdit["base_version"] = "3"
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, staleEdit), f.login, f.login.csrf), 409, "version_conflict")
		staleEdit["operation_id"], staleEdit["base_version"] = mobileTestUUID(t), "4"
		archiveAck := mobileOperationAck(t, f, mobileOperationJSON(t, staleEdit), f.login)
		note := mobileTestJSON(t, f.request("GET", f.notePath(create["note_id"].(string)), f.login), 200)
		if archiveAck["committed_version"] != "5" || note["state"] != "archived" || note["favorited"] != true || note["content"] != "Phone edit" {
			t.Fatal("archived edit lost metadata or overwrote without a valid base")
		}
		before := mobileOperationCounts(t)
		staleEdit["operation_id"], staleEdit["base_version"] = mobileTestUUID(t), "5"
		noop := mobileOperationAck(t, f, mobileOperationJSON(t, staleEdit), f.login)
		after := mobileOperationCounts(t)
		if noop["committed_version"] != "5" || after[1] != before[1] || after[4] != before[4] || after[3] != before[3]+1 {
			t.Fatal("no-op edit produced a material event or lost its acknowledgement")
		}
	})

	t.Run("receipt-before-lock-deletion-and-new-session", func(t *testing.T) {
		f := newMobileFixture(t, key)
		create := mobileCreateInput(t, f)
		createRaw := mobileOperationJSON(t, create)
		created := mobileOperationAck(t, f, createRaw, f.login)
		edit := mobileEditInput(t, create, "1")
		editRaw := mobileOperationJSON(t, edit)
		edited := mobileOperationAck(t, f, editRaw, f.login)
		for _, change := range []string{
			"privacy_locked=1,privacy_hide_title=1,content='NeverReturnThisPrivateBody'", "locked=1",
			"deleted_at=CURRENT_TIMESTAMP",
		} {
			mustRecoveryExec(t, "UPDATE notes SET "+change+" WHERE id=1")
			before := mobileOperationCounts(t)
			if !reflect.DeepEqual(created, mobileOperationAck(t, f, createRaw, f.login)) ||
				!reflect.DeepEqual(edited, mobileOperationAck(t, f, editRaw, f.login)) || mobileOperationCounts(t) != before {
				t.Fatal("receipt replay reapplied an operation after a state transition")
			}
		}
		mustRecoveryExec(t, "DELETE FROM notes WHERE id=1")
		db.DB.Close()
		if err := db.InitDBWithKey(f.path, key); err != nil {
			t.Fatal(err)
		}
		if !reflect.DeepEqual(edited, mobileOperationAck(t, f, editRaw, f.login)) {
			t.Fatal("restart/deletion lost the original edit acknowledgement")
		}
		newCreate := mobileCreateInput(t, f)
		newCreate["note_id"] = create["note_id"]
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, newCreate), f.login, f.login.csrf), 409, "note_id_used")
		changed := mobileEditInput(t, create, "1")
		changed["operation_id"] = create["operation_id"]
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, changed), f.login, f.login.csrf), 409, "operation_id_reused")
		// Session/CSRF rotation must not be part of the immutable payload digest.
		r := httptest.NewRequest("POST", "/api/auth/login", nil)
		r.AddCookie(f.login.cookie)
		w := httptest.NewRecorder()
		finishAuthentication(w, r, 1, "rick", "user")
		fresh := mfaTestLogin(t, w)
		mobileTestError(t, mobileOperationRequest(f, editRaw, f.login, f.login.csrf), 401, "authentication_required")
		if !reflect.DeepEqual(edited, mobileOperationAck(t, f, editRaw, fresh)) {
			t.Fatal("reauthentication changed the receipt")
		}
		mustRecoveryExec(t, "DELETE FROM users WHERE id=1")
		if counts := mobileOperationCounts(t); counts[0] != 0 || counts[3] != 0 || counts[2] != 1 {
			t.Fatal("account deletion lost reservation or retained receipts")
		}
	})

	t.Run("locks-trash-ownership-and-account-scoping", func(t *testing.T) {
		f := newMobileFixture(t, key)
		create := mobileCreateInput(t, f)
		mobileOperationAck(t, f, mobileOperationJSON(t, create), f.login)
		for _, condition := range []string{"locked", "privacy_locked"} {
			mustRecoveryExec(t, "UPDATE notes SET "+condition+"=1 WHERE id=1")
			edit := mobileEditInput(t, create, "1")
			mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.login, f.login.csrf), 423, "note_locked")
			mustRecoveryExec(t, "UPDATE notes SET "+condition+"=0 WHERE id=1")
		}
		mustRecoveryExec(t, "UPDATE notes SET deleted_at=CURRENT_TIMESTAMP WHERE id=1")
		edit := mobileEditInput(t, create, "1")
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.login, f.login.csrf), 404, "note_unavailable")
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.other, f.other.csrf), 404, "note_unavailable")
		edit["note_id"] = mobileTestUUID(t)
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.other, f.other.csrf), 404, "note_unavailable")
		other := mobileCreateInput(t, f)
		other["operation_id"] = create["operation_id"]
		mobileOperationAck(t, f, mobileOperationJSON(t, other), f.other)
		if counts := mobileOperationCounts(t); counts[0] != 2 || counts[3] != 2 {
			t.Fatal("operation identities were not isolated per account")
		}
	})

	t.Run("receipt-failure-rolls-back-and-output-follows-commit", func(t *testing.T) {
		f := newMobileFixture(t, key)
		create := mobileCreateInput(t, f)
		raw := mobileOperationJSON(t, create)
		for _, timing := range []string{"BEFORE", "AFTER"} {
			mustRecoveryExec(t, "CREATE TRIGGER fail_receipt "+timing+` INSERT ON mobile_sync_receipts
				BEGIN SELECT RAISE(ABORT,'injected receipt failure'); END`)
			mobileTestError(t, mobileOperationRequest(f, raw, f.login, f.login.csrf), 503, "temporarily_unavailable")
			if mobileOperationCounts(t) != [5]int64{} {
				t.Fatal("failed receipt left note/event/UUID/version effects")
			}
			mustRecoveryExec(t, "DROP TRIGGER fail_receipt")
		}
		r := httptest.NewRequest("POST", mobilePrefix+"operations", strings.NewReader(raw))
		r.AddCookie(f.login.cookie)
		r.Header.Set("Content-Type", "application/json")
		r.Header.Set("X-CSRF-Token", f.login.csrf)
		response := &mobilePoolCheckingWriter{ResponseRecorder: httptest.NewRecorder(), check: func() error {
			ctx, cancel := context.WithTimeout(context.Background(), time.Second)
			defer cancel()
			var count int
			return db.DB.QueryRowContext(ctx, "SELECT count(*) FROM mobile_sync_receipts").Scan(&count)
		}}
		f.mux.ServeHTTP(response, r)
		if response.err != nil || mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("operation did not commit/release SQL before HTTP output")
		}
		mobileTestJSON(t, response.ResponseRecorder, 200)
		mustRecoveryExec(t, `CREATE TRIGGER fail_receipt AFTER INSERT ON mobile_sync_receipts
			BEGIN SELECT RAISE(ABORT,'injected edit failure'); END`)
		edit := mobileEditInput(t, create, "1")
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.login, f.login.csrf), 503, "temporarily_unavailable")
		var content string
		var version, revision int64
		if err := db.DB.QueryRow("SELECT content,sync_version,revision FROM notes WHERE id=1").Scan(&content, &version, &revision); err != nil ||
			content != "*first*" || version != 1 || revision != 0 || mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("failed edit receipt left a partial text/revision/event commit")
		}
	})

	t.Run("concurrent-delivery", func(t *testing.T) {
		f := newMobileFixture(t, key)
		db.DB.SetMaxOpenConns(2)
		create := mobileCreateInput(t, f)
		raw := mobileOperationJSON(t, create)
		const attempts = 8
		results := make(chan *httptest.ResponseRecorder, attempts)
		var wait sync.WaitGroup
		for range attempts {
			wait.Add(1)
			go func() {
				defer wait.Done()
				results <- mobileOperationRequest(f, raw, f.login, f.login.csrf)
			}()
		}
		wait.Wait()
		close(results)
		var expected map[string]any
		for response := range results {
			if response.Code == 503 {
				response = mobileOperationRequest(f, raw, f.login, f.login.csrf)
			}
			ack := mobileTestJSON(t, response, 200)
			if expected == nil {
				expected = ack
			} else if !reflect.DeepEqual(expected, ack) {
				t.Fatal("concurrent delivery returned different committed receipts")
			}
		}
		if mobileOperationCounts(t) != [5]int64{1, 1, 1, 1, 1} {
			t.Fatal("concurrent delivery duplicated commit effects")
		}
		one, two := mobileEditInput(t, create, "1"), mobileEditInput(t, create, "1")
		two["content"] = "Other edit"
		edits := make(chan *httptest.ResponseRecorder, 2)
		for _, edit := range []map[string]any{one, two} {
			raw := mobileOperationJSON(t, edit)
			wait.Add(1)
			go func() {
				defer wait.Done()
				edits <- mobileOperationRequest(f, raw, f.login, f.login.csrf)
			}()
		}
		wait.Wait()
		close(edits)
		for response := range edits {
			if response.Code != 200 && response.Code != 409 && response.Code != 503 {
				t.Fatalf("unexpected concurrent edit result: %d", response.Code)
			}
		}
		a, b := mobileOperationRequest(f, mobileOperationJSON(t, one), f.login, f.login.csrf), mobileOperationRequest(f, mobileOperationJSON(t, two), f.login, f.login.csrf)
		if !((a.Code == 200 && b.Code == 409) || (a.Code == 409 && b.Code == 200)) {
			t.Fatalf("concurrent stale edits did not have one winner: %d/%d", a.Code, b.Code)
		}
		if counts := mobileOperationCounts(t); counts[0] != 1 || counts[1] != 2 || counts[3] != 2 || counts[4] != 2 {
			t.Fatal("stale concurrent edit left extra effects")
		}
	})

	t.Run("strict-validation-no-consumed-identity", func(t *testing.T) {
		f := newMobileFixture(t, key)
		create := mobileCreateInput(t, f)
		raw := mobileOperationJSON(t, create)
		for _, csrf := range []string{"", "bad", f.other.csrf} {
			mobileTestError(t, mobileOperationRequest(f, raw, f.login, csrf), 403, "csrf_invalid")
		}
		mobileTestError(t, mobileOperationRequest(f, raw, testLogin{}, ""), 401, "authentication_required")
		mobileTestError(t, f.request("GET", mobilePrefix+"operations", f.login), 405, "method_not_allowed")
		for _, malformed := range []string{"{}", "[]", "null", raw + raw, strings.Replace(raw, `"tags":["Work","personal"]`, `"tags":[null]`, 1),
			strings.Replace(raw, `"title":"Draft"`, `"title":null`, 1), strings.Replace(raw, `"content":"*first*"`, `"content":"\ud800"`, 1),
			strings.Replace(raw, `"content":"*first*"`, `"content":"\udfff"`, 1), `{"epoch":"` + f.epoch + `",` + raw[1:],
			strings.Replace(raw, `"tags":["Work","personal"]`, `"tags":null`, 1), raw[:len(raw)-1] + `,"unknown":true}`, string([]byte{0xff})} {
			mobileTestError(t, mobileOperationRequest(f, malformed, f.login, f.login.csrf), 400, "invalid_request")
		}
		for _, base := range []any{nil, float64(1), "0", "01", "-1", "+1", "9223372036854775808"} {
			edit := mobileEditInput(t, create, "1")
			edit["base_version"] = base
			mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, edit), f.login, f.login.csrf), 400, "invalid_request")
		}
		badText := mobileCreateInput(t, f)
		badText["title"], badText["content"] = " ", "\n"
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, badText), f.login, f.login.csrf), 400, "invalid_request")
		mobileTestError(t, mobileOperationRequest(f, strings.Repeat(" ", maxJSONBodyBytes+1), f.login, f.login.csrf), 413, "payload_too_large")
		wrongEpoch := mobileCreateInput(t, f)
		wrongEpoch["epoch"] = mobileTestUUID(t)
		mobileTestError(t, mobileOperationRequest(f, mobileOperationJSON(t, wrongEpoch), f.login, f.login.csrf), 409, "epoch_mismatch")
		if mobileOperationCounts(t) != [5]int64{} {
			t.Fatal("rejected operation consumed identity or changed data")
		}
		mobileOperationAck(t, f, raw, f.login)
	})

	t.Run("large-versions-and-content-free-storage", func(t *testing.T) {
		f := newMobileFixture(t, key)
		mustRecoveryExec(t, "UPDATE mobile_sync_state SET sequence=9007199254740992 WHERE id=1")
		create := mobileCreateInput(t, f)
		create["title"], create["content"] = "PrivateMarkerTitle", "PrivateMarkerBody"
		ack := mobileOperationAck(t, f, mobileOperationJSON(t, create), f.login)
		if ack["committed_version"] != "9007199254740993" {
			t.Fatal("create receipt lost version precision")
		}
		edit := mobileEditInput(t, create, "9007199254740993")
		ack = mobileOperationAck(t, f, mobileOperationJSON(t, edit), f.login)
		if ack["committed_version"] != "9007199254740994" {
			t.Fatal("edit precondition/receipt lost version precision")
		}
		rows, err := db.DB.Query("PRAGMA table_info(mobile_sync_receipts)")
		if err != nil {
			t.Fatal(err)
		}
		var columns []string
		for rows.Next() {
			var cid, notNull, pk int
			var name, kind string
			var defaultValue any
			if err := rows.Scan(&cid, &name, &kind, &notNull, &defaultValue, &pk); err != nil {
				rows.Close()
				t.Fatal(err)
			}
			columns = append(columns, name)
		}
		if err := rows.Err(); err != nil {
			rows.Close()
			t.Fatal(err)
		}
		rows.Close()
		if !reflect.DeepEqual(columns, []string{"user_id", "epoch", "operation_id", "payload_digest", "note_id", "committed_version"}) {
			t.Fatal("receipt storage contains fields beyond digest/commit metadata")
		}
		var digestLength, keyLength int
		if err := db.DB.QueryRow("SELECT length(payload_digest) FROM mobile_sync_receipts LIMIT 1").Scan(&digestLength); err != nil {
			t.Fatal(err)
		}
		if err := db.DB.QueryRow("SELECT length(digest_key) FROM mobile_sync_receipt_keys WHERE epoch=?", f.epoch).Scan(&keyLength); err != nil || digestLength != 32 || keyLength != 32 {
			t.Fatal("receipt digest/key size is invalid")
		}
	})

	t.Run("upload-events-integrate-with-downloads", func(t *testing.T) {
		f := newMobileFixture(t, key)
		snapshot := newMobileTestSnapshot(t, f, f.login)
		create := mobileCreateInput(t, f)
		mobileOperationAck(t, f, mobileOperationJSON(t, create), f.login)
		edit := mobileEditInput(t, create, "1")
		mobileOperationAck(t, f, mobileOperationJSON(t, edit), f.login)
		page, records := mobilePageResponse(t, f, snapshot.Cursor, true, f.login)
		if page["has_more"] != false || len(records) != 2 {
			t.Fatal("uploads failed to publish exactly their material changes")
		}
		for _, record := range records {
			if record["note_id"] != create["note_id"] || record["version"] != "2" || record["content"] != edit["content"] {
				t.Fatal("upload events downloaded a stale note state")
			}
		}
	})
}
