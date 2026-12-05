package main

import (
	"database/sql"
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"strings"
	"testing"
	"time"

	"gnotes/internal/db"
)

func recoveryTestInput(t *testing.T, f mobileTestFixture, ids []string) mobileRecoveryInput {
	t.Helper()
	var account string
	if err := db.DB.QueryRow("SELECT sync_id FROM users WHERE id=1").Scan(&account); err != nil {
		t.Fatal(err)
	}
	return mobileRecoveryInput{account, f.epoch, "copy", strings.Repeat("a", 64), ids, "Synthetic recovery password", "", ""}
}
func recoveryTestRequest(t *testing.T, f mobileTestFixture, input mobileRecoveryInput, login testLogin) *httptest.ResponseRecorder {
	t.Helper()
	raw, err := json.Marshal(input)
	if err != nil {
		t.Fatal(err)
	}
	r := httptest.NewRequest("POST", mobileRecoveryPath, strings.NewReader(string(raw)))
	r.Header.Set("Content-Type", "application/json")
	r.Header.Set("X-CSRF-Token", login.csrf)
	if login.cookie != nil {
		r.AddCookie(login.cookie)
	}
	w := httptest.NewRecorder()
	f.mux.ServeHTTP(w, r)
	return w
}
func recoveryTestPassword(t *testing.T) []byte {
	t.Helper()
	hash, err := hashPassword("Synthetic recovery password")
	if err != nil {
		t.Fatal(err)
	}
	mustRecoveryExec(t, "UPDATE users SET password_hash=?", hash)
	return hash
}
func recoveryTestNote(t *testing.T, owner int) string {
	t.Helper()
	mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at,privacy_locked,privacy_hide_title) VALUES(?,'PRIVATE TITLE','PRIVATE BODY',CURRENT_TIMESTAMP,1,1)", owner)
	var id int
	if err := db.DB.QueryRow("SELECT MAX(id) FROM notes").Scan(&id); err != nil {
		t.Fatal(err)
	}
	return mobileNoteUUID(t, id)
}
func TestMobileRecoveryAuthorization(t *testing.T) {
	for _, key := range [][]byte{nil, []byte("synthetic-encrypted-recovery-key")} {
		name := "plain"
		if key != nil {
			name = "encrypted"
		}
		t.Run(name, func(t *testing.T) {
			f := newMobileFixture(t, key)
			recoveryTestPassword(t)
			note := recoveryTestNote(t, 1)
			other := recoveryTestNote(t, 2)
			input := recoveryTestInput(t, f, []string{note})
			privacy, err := hashPassword("123456")
			if err != nil {
				t.Fatal(err)
			}
			mustRecoveryExec(t, "INSERT INTO privacy_settings(user_id,code_hash,revision) VALUES(1,?,1)", privacy)
			mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "recovery_proof_invalid")
			input.PrivacyCode = "123456"
			before := mobileOperationCounts(t)
			response := recoveryTestRequest(t, f, input, f.login)
			result := mobileTestJSON(t, response, 200)
			mobileTestKeys(t, result, "account_id", "epoch", "action", "artifact_sha256", "note_ids", "authorized")
			if result["authorized"] != true || result["artifact_sha256"] != input.Artifact || result["action"] != "copy" {
				t.Fatal("authorization not bound to request")
			}
			if strings.Contains(response.Body.String(), "PRIVATE") || strings.Contains(response.Body.String(), input.Password) || strings.Contains(response.Body.String(), input.PrivacyCode) {
				t.Fatal("recovery check leaked text or proof")
			}
			if mobileOperationCounts(t) != before {
				t.Fatal("recovery changed notes/events/operations")
			}
			locked := mobileTestJSON(t, f.request("GET", f.notePath(note), f.login), 200)
			if locked["kind"] != "private" {
				t.Fatal("recovery unlocked normal reading")
			}
			mustRecoveryExec(t, "DELETE FROM notes WHERE sync_id=?", note)
			mobileTestJSON(t, recoveryTestRequest(t, f, input, f.login), 200) // Owned tombstone permits local recovery only.
			input.NoteIDs = []string{other}
			otherReply := recoveryTestRequest(t, f, input, f.login)
			mobileTestError(t, otherReply, 404, "note_unavailable")
			input.NoteIDs = []string{"90000000-0000-4000-8000-000000000009"}
			unknown := recoveryTestRequest(t, f, input, f.login)
			mobileTestError(t, unknown, 404, "note_unavailable")
			if unknown.Body.String() != otherReply.Body.String() {
				t.Fatal("UUID existence leaked across accounts")
			}
			input.NoteIDs = []string{note}
			input.Password = "incorrect"
			mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "recovery_proof_invalid")
		})
	}
}
func TestMobileRecoveryMFAAndOwnership(t *testing.T) {
	f := newMobileFixture(t, nil)
	recoveryTestPassword(t)
	note := recoveryTestNote(t, 1)
	input := recoveryTestInput(t, f, []string{note})
	mustRecoveryExec(t, "INSERT INTO mfa_factors(user_id,secret,enabled_at) VALUES(1,'JBSWY3DPEHPK3PXP',CURRENT_TIMESTAMP)")
	const code = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
	mustRecoveryExec(t, "INSERT INTO mfa_recovery_codes(user_id,code_hash) VALUES(1,?)", recoveryCodeHash(code))
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "mfa_proof_required")
	input.MFACode = code
	// An invalid batch cannot partially authorize or spend its MFA proof.
	input.NoteIDs = append(input.NoteIDs, "90000000-0000-4000-8000-000000000009")
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 404, "note_unavailable")
	input.NoteIDs = []string{note}
	mobileTestJSON(t, recoveryTestRequest(t, f, input, f.login), 200)
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "mfa_proof_required")
	mustRecoveryExec(t, "DELETE FROM mfa_factors WHERE user_id=1")
	mustRecoveryExec(t, "UPDATE notes SET user_id=2 WHERE sync_id=?", note)
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 404, "note_unavailable")
}
func TestMobileRecoveryValidationAndLimits(t *testing.T) {
	f := newMobileFixture(t, nil)
	recoveryTestPassword(t)
	note := recoveryTestNote(t, 1)
	input := recoveryTestInput(t, f, []string{note})
	mobileTestError(t, recoveryTestRequest(t, f, input, testLogin{}), 401, "authentication_required")
	noCSRF := f.login
	noCSRF.csrf = ""
	mobileTestError(t, recoveryTestRequest(t, f, input, noCSRF), 403, "csrf_invalid")
	input.Epoch = "90000000-0000-4000-8000-000000000009"
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 409, "epoch_mismatch")
	input.Epoch = f.epoch
	input.AccountID = "90000000-0000-4000-8000-000000000009"
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "access_denied")
	input = recoveryTestInput(t, f, []string{note})
	raw, _ := json.Marshal(input)
	for _, bad := range []string{`null`, `[]`, string(raw) + ` {}`, strings.Replace(string(raw), `"password":`, `"password":null,"ignored":`, 1),
		strings.Replace(string(raw), `"action":"copy"`, `"action":"copy","action":"copy"`, 1),
		strings.Replace(string(raw), `"action":"copy"`, `"action":"upload"`, 1),
		strings.Replace(string(raw), `"note_ids":["`+note+`"]`, `"note_ids":[]`, 1),
		strings.Replace(string(raw), `"note_ids":["`+note+`"]`, `"note_ids":["`+note+`","`+note+`"]`, 1),
		strings.Replace(string(raw), `"mfa_code":""`, `"mfa_code":"\ud800"`, 1)} {
		r := httptest.NewRequest("POST", mobileRecoveryPath, strings.NewReader(bad))
		r.AddCookie(f.login.cookie)
		r.Header.Set("Content-Type", "application/json")
		r.Header.Set("X-CSRF-Token", f.login.csrf)
		w := httptest.NewRecorder()
		f.mux.ServeHTTP(w, r)
		mobileTestError(t, w, 400, "invalid_request")
	}
	r := httptest.NewRequest("POST", mobileRecoveryPath, strings.NewReader(strings.Repeat(" ", mobileRecoveryMaxBytes+1)))
	r.Header.Set("Content-Type", "application/json")
	w := httptest.NewRecorder()
	f.mux.ServeHTTP(w, r)
	mobileTestError(t, w, 413, "payload_too_large")
	mobileTestError(t, f.request("GET", mobileRecoveryPath, f.login), 405, "method_not_allowed")
	input.Password = "incorrect"
	for i := 0; i < 12; i++ {
		mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 403, "recovery_proof_invalid")
	}
	limited := recoveryTestRequest(t, f, input, f.login)
	mobileTestError(t, limited, 429, "rate_limited")
	if limited.Header().Get("Retry-After") == "" {
		t.Fatal("rate limit lacks retry deadline")
	}
}
func TestMobileRecoveryRechecksSecurityBeforeConsumingMFA(t *testing.T) {
	for _, change := range []string{"password", "privacy", "revoke", "disable", "transfer", "epoch"} {
		t.Run(change, func(t *testing.T) {
			f := newMobileFixture(t, nil)
			hash := recoveryTestPassword(t)
			note := recoveryTestNote(t, 1)
			input := recoveryTestInput(t, f, []string{note})
			identity := mobileRecoveryIdentity{session: mobileSession{UserID: 1, AccountID: input.AccountID, Epoch: f.epoch}, password: hash}
			switch change {
			case "password":
				mustRecoveryExec(t, "UPDATE users SET password_hash=X'1234' WHERE id=1")
			case "privacy":
				mustRecoveryExec(t, "INSERT INTO privacy_settings(user_id,code_hash,revision) VALUES(1,X'1234',1)")
			case "revoke":
				mustRecoveryExec(t, "DELETE FROM sessions WHERE user_id=1")
			case "disable":
				mustRecoveryExec(t, "UPDATE users SET active=0 WHERE id=1")
			case "transfer":
				mustRecoveryExec(t, "UPDATE notes SET user_id=2 WHERE sync_id=?", note)
			case "epoch":
				mustRecoveryExec(t, "UPDATE mobile_sync_state SET epoch='90000000-0000-4000-8000-000000000009'")
			}
			r := httptest.NewRequest("POST", mobileRecoveryPath, nil)
			r.AddCookie(f.login.cookie)
			r.Header.Set("X-CSRF-Token", f.login.csrf)
			_, failure := runMobileRequest(r, true, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
				return commitMobileRecovery(r, tx, session, input, identity)
			})
			if failure == nil {
				t.Fatal("changed account/ownership/security authorized recovery")
			}
		})
	}
}

// Security-only proof consumption must roll back if the transaction cannot commit.
func TestMobileRecoveryMFARollback(t *testing.T) {
	f := newMobileFixture(t, nil)
	recoveryTestPassword(t)
	note := recoveryTestNote(t, 1)
	input := recoveryTestInput(t, f, []string{note})
	input.MFACode = "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"
	mustRecoveryExec(t, "INSERT INTO mfa_factors(user_id,secret,enabled_at) VALUES(1,'JBSWY3DPEHPK3PXP',?)", time.Now())
	mustRecoveryExec(t, "INSERT INTO mfa_recovery_codes(user_id,code_hash) VALUES(1,?)", recoveryCodeHash(input.MFACode))
	mustRecoveryExec(t, "CREATE TRIGGER fail_recovery_limit BEFORE DELETE ON rate_limits WHEN OLD.scope='mobile-recovery' BEGIN SELECT RAISE(ABORT,'synthetic failure'); END")
	mobileTestError(t, recoveryTestRequest(t, f, input, f.login), 503, "temporarily_unavailable")
	mustRecoveryExec(t, "DROP TRIGGER fail_recovery_limit")
	mobileTestJSON(t, recoveryTestRequest(t, f, input, f.login), 200)
}
