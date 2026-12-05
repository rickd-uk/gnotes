package main

import (
	"bytes"
	"crypto/subtle"
	"database/sql"
	"encoding/json"
	"errors"
	"io"
	"mime"
	"net/http"
	"regexp"
	"strconv"
	"time"
	"unicode/utf8"
)

const mobileRecoveryPath = mobilePrefix + "recovery/check"
const mobileRecoveryMaxBytes = 16 * 1024

var mobileRecoveryDigest = regexp.MustCompile(`^[0-9a-f]{64}$`)

type mobileRecoveryInput struct {
	AccountID   string   `json:"account_id"`
	Epoch       string   `json:"epoch"`
	Action      string   `json:"action"`
	Artifact    string   `json:"artifact_sha256"`
	NoteIDs     []string `json:"note_ids"`
	Password    string   `json:"password"`
	MFACode     string   `json:"mfa_code"`
	PrivacyCode string   `json:"privacy_code"`
}
type mobileRecoveryResult struct {
	AccountID  string   `json:"account_id"`
	Epoch      string   `json:"epoch"`
	Action     string   `json:"action"`
	Artifact   string   `json:"artifact_sha256"`
	NoteIDs    []string `json:"note_ids"`
	Authorized bool     `json:"authorized"`
}
type mobileRecoveryIdentity struct {
	session  mobileSession
	password []byte
	privacy  privacySettings
}

// Decode outside the database transaction. Reject ambiguous/duplicate fields,
// invalid Unicode, null strings, excess credentials and unbounded note lists.
func decodeMobileRecovery(w http.ResponseWriter, r *http.Request) (mobileRecoveryInput, *mobileHTTPError) {
	var input mobileRecoveryInput
	invalid := mobileFailure(400, "invalid_request", "Supply a bounded local recovery check.")
	media, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || media != "application/json" || r.URL.RawQuery != "" {
		return input, invalid
	}
	encoded, err := io.ReadAll(http.MaxBytesReader(w, r.Body, mobileRecoveryMaxBytes))
	if err != nil {
		var large *http.MaxBytesError
		if errors.As(err, &large) {
			return input, mobileFailure(413, "payload_too_large", "Recovery request is too large.")
		}
		return input, invalid
	}
	defer clear(encoded)
	if !utf8.Valid(encoded) || !validMobileJSONUnicode(encoded) {
		return input, invalid
	}
	decoder := json.NewDecoder(bytes.NewReader(encoded))
	opening, err := decoder.Token()
	if err != nil || opening != json.Delim('{') {
		return input, invalid
	}
	fields := map[string]json.RawMessage{}
	for decoder.More() {
		name, err := decoder.Token()
		if err != nil {
			return input, invalid
		}
		key, ok := name.(string)
		if !ok || fields[key] != nil {
			return input, invalid
		}
		var raw json.RawMessage
		if decoder.Decode(&raw) != nil {
			return input, invalid
		}
		fields[key] = raw
	}
	closing, err := decoder.Token()
	if err != nil || closing != json.Delim('}') || decoder.Decode(new(any)) != io.EOF || len(fields) != 8 {
		return input, invalid
	}
	for name, target := range map[string]*string{"account_id": &input.AccountID, "epoch": &input.Epoch, "action": &input.Action,
		"artifact_sha256": &input.Artifact, "password": &input.Password, "mfa_code": &input.MFACode, "privacy_code": &input.PrivacyCode} {
		raw := fields[name]
		if len(raw) == 0 || raw[0] != '"' || json.Unmarshal(raw, target) != nil {
			return input, invalid
		}
	}
	raw := fields["note_ids"]
	if len(raw) == 0 || raw[0] != '[' {
		return input, invalid
	}
	var ids []json.RawMessage
	if json.Unmarshal(raw, &ids) != nil || len(ids) < 1 || len(ids) > 100 {
		return input, invalid
	}
	seen := map[string]bool{}
	for _, raw := range ids {
		var id string
		if len(raw) == 0 || raw[0] != '"' || json.Unmarshal(raw, &id) != nil || !mobileUUIDPattern.MatchString(id) || seen[id] {
			return input, invalid
		}
		seen[id] = true
		input.NoteIDs = append(input.NoteIDs, id)
	}
	if !mobileUUIDPattern.MatchString(input.AccountID) || !mobileUUIDPattern.MatchString(input.Epoch) || !mobileRecoveryDigest.MatchString(input.Artifact) ||
		len(input.Password) < 1 || len(input.Password) > 72 || len(input.MFACode) > 128 || len(input.PrivacyCode) > 12 {
		return input, invalid
	}
	switch input.Action {
	case "review", "copy", "export", "retain":
	default:
		return input, invalid
	}
	if input.PrivacyCode != "" && !validPrivacyCode(input.PrivacyCode) {
		return input, invalid
	}
	return input, nil
}
func mobileRecoveryPrivacy(r *http.Request, tx *sql.Tx, userID int) (privacySettings, error) {
	var settings privacySettings
	err := tx.QueryRowContext(r.Context(), "SELECT code_hash,hide_titles,revision FROM privacy_settings WHERE user_id=?", userID).
		Scan(&settings.Hash, &settings.HideTitles, &settings.Revision)
	if errors.Is(err, sql.ErrNoRows) {
		return settings, nil
	}
	return settings, err
}
func mobileRecoveryOwnership(r *http.Request, tx *sql.Tx, userID int, ids []string) *mobileHTTPError {
	for _, id := range ids {
		var version int64
		var deleted bool
		var current sql.NullInt64
		err := tx.QueryRowContext(r.Context(), `SELECT registry.version,registry.deleted,n.sync_version
   FROM mobile_sync_notes registry LEFT JOIN notes n ON n.sync_id=registry.note_id AND n.user_id=registry.user_id
   WHERE registry.note_id=? AND registry.user_id=?`, id, userID).Scan(&version, &deleted, &current)
		if errors.Is(err, sql.ErrNoRows) {
			return mobileFailure(404, "note_unavailable", "This note is not available.")
		}
		if err != nil || version <= 0 || (deleted && current.Valid) || (!deleted && (!current.Valid || current.Int64 != version)) {
			return mobileUnavailable()
		}
	}
	return nil
}
func mobileRecoveryRequestIdentity(input mobileRecoveryInput, session mobileSession) *mobileHTTPError {
	if input.AccountID != session.AccountID {
		return mobileFailure(403, "access_denied", "Sign in to the original account.")
	}
	if input.Epoch != session.Epoch {
		return mobileFailure(409, "epoch_mismatch", "Server dataset changed. Refresh before recovery.")
	}
	return nil
}

// A request-specific confirmation, not a bearer grant or write permission. It
// authorizes immediate handling of already-preserved local text, never returns
// server text, unlocks a note, replays an operation or restores a deleted note.
func mobileRecoveryHandler(w http.ResponseWriter, r *http.Request) {
	mobileHeaders(w)
	if r.Method != http.MethodPost {
		w.Header().Set("Allow", http.MethodPost)
		mobileError(w, 405, "method_not_allowed", "Use POST.", false)
		return
	}
	input, failure := decodeMobileRecovery(w, r)
	defer func() { input.Password = ""; input.MFACode = ""; input.PrivacyCode = "" }()
	var payload any
	if failure == nil {
		payload, failure = readMobileRequest(r, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
			if !validCSRFToken(r.Header.Get("X-CSRF-Token"), session.CSRFToken) {
				return nil, mobileFailure(403, "csrf_invalid", "Refresh your session before trying again.")
			}
			if failure := mobileRecoveryRequestIdentity(input, session); failure != nil {
				return nil, failure
			}
			var identity mobileRecoveryIdentity
			identity.session = session
			if tx.QueryRowContext(r.Context(), "SELECT password_hash FROM users WHERE id=? AND active=1", session.UserID).Scan(&identity.password) != nil {
				return nil, mobileUnavailable()
			}
			var err error
			identity.privacy, err = mobileRecoveryPrivacy(r, tx, session.UserID)
			if err != nil {
				return nil, mobileUnavailable()
			}
			return identity, nil
		})
	}
	if failure == nil {
		identity := payload.(mobileRecoveryIdentity)
		allowed, wait, err := consumePersistentLimit("mobile-recovery", strconv.Itoa(identity.session.UserID), 12, 15*time.Minute)
		if err != nil {
			failure = mobileUnavailable()
		} else if !allowed {
			setRetryAfter(w, wait)
			failure = mobileFailure(429, "rate_limited", "Too many recovery attempts. Try again later.")
		}
		if failure == nil && (!passwordMatches(identity.password, input.Password) ||
			(len(identity.privacy.Hash) > 0 && !passwordMatches(identity.privacy.Hash, input.PrivacyCode))) {
			failure = mobileFailure(403, "recovery_proof_invalid", "Check your account password and privacy code.")
		}
		if failure == nil {
			payload, failure = runMobileRequest(r, true, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
				return commitMobileRecovery(r, tx, session, input, identity)
			})
		}
	}
	if r.Context().Err() != nil {
		return
	}
	if failure != nil {
		mobileError(w, failure.Status, failure.Code, failure.Message, failure.Retryable)
		return
	}
	json.NewEncoder(w).Encode(payload)
}

// Recheck identity, security revisions and current registry ownership in the
// same transaction that consumes MFA. Password/privacy bcrypt ran before entry.
func commitMobileRecovery(r *http.Request, tx *sql.Tx, session mobileSession, input mobileRecoveryInput, identity mobileRecoveryIdentity) (any, *mobileHTTPError) {
	if failure := mobileRecoveryRequestIdentity(input, session); failure != nil {
		return nil, failure
	}
	if session.UserID != identity.session.UserID {
		return nil, mobileFailure(403, "access_denied", "Sign in to the original account.")
	}
	var password []byte
	if tx.QueryRowContext(r.Context(), "SELECT password_hash FROM users WHERE id=? AND active=1", session.UserID).Scan(&password) != nil {
		return nil, mobileUnavailable()
	}
	privacy, err := mobileRecoveryPrivacy(r, tx, session.UserID)
	if err != nil {
		return nil, mobileUnavailable()
	}
	if subtle.ConstantTimeCompare(password, identity.password) != 1 || privacy.Revision != identity.privacy.Revision ||
		subtle.ConstantTimeCompare(privacy.Hash, identity.privacy.Hash) != 1 {
		return nil, mobileFailure(409, "security_changed", "Account security changed. Enter fresh recovery proofs.")
	}
	if failure := mobileRecoveryOwnership(r, tx, session.UserID, input.NoteIDs); failure != nil {
		return nil, failure
	}
	if err := authorizeMFALogin(tx, session.UserID, input.MFACode, time.Now()); err != nil {
		if errors.Is(err, errMFARequired) || errors.Is(err, errMFAInvalid) {
			return nil, mobileFailure(403, "mfa_proof_required", "Enter a fresh authenticator code or unused recovery code.")
		}
		return nil, mobileUnavailable()
	}
	if err := clearPrivacyProofLimit(tx, session.UserID, "mobile-recovery"); err != nil {
		return nil, mobileUnavailable()
	}
	return mobileRecoveryResult{session.AccountID, session.Epoch, input.Action, input.Artifact, input.NoteIDs, true}, nil
}
