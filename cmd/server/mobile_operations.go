package main

import (
	"bytes"
	"crypto/hmac"
	"crypto/sha256"
	"database/sql"
	"encoding/binary"
	"encoding/json"
	"errors"
	"io"
	"mime"
	"net/http"
	"strconv"
	"time"
	"unicode/utf8"

	"gnotes/internal/models"
)

type mobileOperation struct {
	Epoch, OperationID, Action, NoteID string
	Title, Content, BaseVersion        string
	Tags                               models.Tags
	Base                               int64
	NormalizedTags                     models.Tags
	Rendered                           string
	InvalidText                        bool
}

type mobileReceipt struct {
	OperationID      string `json:"operation_id"`
	NoteID           string `json:"note_id"`
	Outcome          string `json:"outcome"`
	CommittedVersion string `json:"committed_version"`
}

func mobileOperationHandler(w http.ResponseWriter, r *http.Request) {
	mobileHeaders(w)
	if r.Method != http.MethodPost {
		w.Header().Set("Allow", http.MethodPost)
		mobileError(w, http.StatusMethodNotAllowed, "method_not_allowed", "Use POST.", false)
		return
	}
	if cookie, err := r.Cookie(sessionCookieName); err != nil || cookie.Value == "" {
		mobileError(w, http.StatusUnauthorized, "authentication_required", "Sign in to continue.", false)
		return
	}
	operation, failure := decodeMobileOperation(w, r)
	var payload any
	if failure == nil {
		// Authenticate/verify CSRF before costly rendering. A successful replay
		// needs only this read snapshot. New writes recheck everything below in
		// their commit transaction, including any concurrent receipt insertion.
		payload, failure = readMobileRequest(r, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
			if !validCSRFToken(r.Header.Get("X-CSRF-Token"), session.CSRFToken) {
				return nil, mobileFailure(http.StatusForbidden, "csrf_invalid", "Refresh your session before trying again.")
			}
			receipt, _, failure := findMobileReceipt(r, tx, session, operation)
			if failure != nil {
				return nil, failure
			}
			if receipt != nil {
				return *receipt, nil
			}
			return nil, nil
		})
	}
	if failure == nil && payload == nil && r.Context().Err() == nil {
		// Rendering and normalization are pure work outside the SQL transaction.
		// Business-validation errors are returned only AFTER receipt lookup: an
		// immutable successful operation remains replayable after rules change.
		operation.NormalizedTags, _ = normalizeTags(operation.Tags)
		operation.InvalidText = validateNoteText(operation.Title, operation.Content) != nil || operation.NormalizedTags == nil
		if !operation.InvalidText {
			operation.Rendered = mdToHTML(operation.Content)
		}
		payload, failure = runMobileRequest(r, true, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
			return commitMobileOperation(r, tx, session, operation)
		})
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

func decodeMobileOperation(w http.ResponseWriter, r *http.Request) (mobileOperation, *mobileHTTPError) {
	var operation mobileOperation
	invalid := mobileFailure(http.StatusBadRequest, "invalid_request", "Supply a complete valid create or edit operation.")
	mediaType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || mediaType != "application/json" || r.URL.RawQuery != "" {
		return operation, invalid
	}
	encoded, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxJSONBodyBytes))
	if err != nil {
		var tooLarge *http.MaxBytesError
		if errors.As(err, &tooLarge) {
			return operation, mobileFailure(http.StatusRequestEntityTooLarge, "payload_too_large", "The operation request is too large.")
		}
		return operation, invalid
	}
	if !utf8.Valid(encoded) || !validMobileJSONUnicode(encoded) {
		return operation, invalid
	}
	decoder := json.NewDecoder(bytes.NewReader(encoded))
	opening, err := decoder.Token()
	if err != nil || opening != json.Delim('{') {
		return operation, invalid
	}
	fields := map[string]json.RawMessage{}
	for decoder.More() {
		field, err := decoder.Token()
		if err != nil {
			return operation, invalid
		}
		name, ok := field.(string)
		if !ok || fields[name] != nil {
			return operation, invalid
		}
		var raw json.RawMessage
		if err := decoder.Decode(&raw); err != nil {
			return operation, invalid
		}
		fields[name] = raw
	}
	closing, err := decoder.Token()
	if err != nil || closing != json.Delim('}') || decoder.Decode(new(any)) != io.EOF {
		return operation, invalid
	}
	stringsByName := map[string]*string{
		"epoch": &operation.Epoch, "operation_id": &operation.OperationID, "action": &operation.Action,
		"note_id": &operation.NoteID, "title": &operation.Title, "content": &operation.Content,
	}
	for field, target := range stringsByName {
		raw := fields[field]
		if len(raw) == 0 || raw[0] != '"' || json.Unmarshal(raw, target) != nil {
			return operation, invalid
		}
	}
	if !mobileUUIDPattern.MatchString(operation.Epoch) || !mobileUUIDPattern.MatchString(operation.OperationID) ||
		!mobileUUIDPattern.MatchString(operation.NoteID) || len(fields["tags"]) == 0 || fields["tags"][0] != '[' {
		return operation, invalid
	}
	// Decode tag elements individually: encoding/json accepts null into a
	// string as an empty value, which is not a valid typed operation payload.
	var tags []json.RawMessage
	if json.Unmarshal(fields["tags"], &tags) != nil {
		return operation, invalid
	}
	operation.Tags = models.Tags{}
	for _, raw := range tags {
		var tag string
		if len(raw) == 0 || raw[0] != '"' || json.Unmarshal(raw, &tag) != nil {
			return operation, invalid
		}
		operation.Tags = append(operation.Tags, tag)
	}
	if operation.Action == "edit" {
		raw := fields["base_version"]
		if len(fields) != 8 || len(raw) == 0 || raw[0] != '"' || json.Unmarshal(raw, &operation.BaseVersion) != nil {
			return operation, invalid
		}
		operation.Base, err = strconv.ParseInt(operation.BaseVersion, 10, 64)
		if err != nil || operation.Base <= 0 || strconv.FormatInt(operation.Base, 10) != operation.BaseVersion {
			return operation, invalid
		}
	} else if operation.Action != "create" || len(fields) != 7 {
		return operation, invalid
	}
	return operation, nil
}

// Go replaces unpaired JSON surrogate escapes with U+FFFD. Reject those escapes
// instead so saving a note never silently changes the submitted text. Literal
// escaped backslashes and valid surrogate pairs retain their exact meaning.
func validMobileJSONUnicode(encoded []byte) bool {
	for i := 0; i < len(encoded); i++ {
		if encoded[i] != '\\' {
			continue
		}
		i++
		if i >= len(encoded) {
			return false
		}
		if encoded[i] != 'u' {
			continue
		}
		if i+4 >= len(encoded) {
			return false
		}
		value, err := strconv.ParseUint(string(encoded[i+1:i+5]), 16, 16)
		if err != nil {
			return false
		}
		i += 4
		if value >= 0xdc00 && value <= 0xdfff {
			return false
		}
		if value >= 0xd800 && value <= 0xdbff {
			if i+6 >= len(encoded) || encoded[i+1] != '\\' || encoded[i+2] != 'u' {
				return false
			}
			low, err := strconv.ParseUint(string(encoded[i+3:i+7]), 16, 16)
			if err != nil || low < 0xdc00 || low > 0xdfff {
				return false
			}
			i += 6
		}
	}
	return true
}

func mobileOperationDigest(key []byte, session mobileSession, operation mobileOperation) []byte {
	mac := hmac.New(sha256.New, key)
	mac.Write([]byte("gnotes-mobile-operation-v1\x00"))
	writeLength := func(length uint64) {
		var encoded [8]byte
		binary.BigEndian.PutUint64(encoded[:], length)
		mac.Write(encoded[:])
	}
	writeString := func(value string) {
		writeLength(uint64(len(value)))
		mac.Write([]byte(value))
	}
	for _, value := range []string{session.AccountID, operation.Epoch, operation.OperationID, operation.Action,
		operation.NoteID, operation.BaseVersion, operation.Title, operation.Content} {
		writeString(value)
	}
	writeLength(uint64(len(operation.Tags)))
	for _, tag := range operation.Tags {
		writeString(tag)
	}
	return mac.Sum(nil)
}

func findMobileReceipt(r *http.Request, tx *sql.Tx, session mobileSession, operation mobileOperation) (*mobileReceipt, []byte, *mobileHTTPError) {
	if operation.Epoch != session.Epoch {
		return nil, nil, mobileFailure(http.StatusConflict, "epoch_mismatch", "The server dataset changed. Reconcile your local notes.")
	}
	var key []byte
	if err := tx.QueryRowContext(r.Context(), "SELECT digest_key FROM mobile_sync_receipt_keys WHERE epoch=?", session.Epoch).Scan(&key); err != nil || len(key) != 32 {
		return nil, nil, mobileUnavailable()
	}
	digest := mobileOperationDigest(key, session, operation)
	clear(key)
	var storedDigest []byte
	var storedNoteID string
	var storedVersion int64
	err := tx.QueryRowContext(r.Context(), `SELECT payload_digest,note_id,committed_version FROM mobile_sync_receipts
		WHERE user_id=? AND epoch=? AND operation_id=?`, session.UserID, session.Epoch, operation.OperationID).
		Scan(&storedDigest, &storedNoteID, &storedVersion)
	if err == nil {
		if !hmac.Equal(storedDigest, digest) {
			return nil, nil, mobileFailure(http.StatusConflict, "operation_id_reused", "This operation ID was already used with a different payload.")
		}
		if storedNoteID != operation.NoteID {
			return nil, nil, mobileUnavailable()
		}
		return &mobileReceipt{operation.OperationID, storedNoteID, "committed", strconv.FormatInt(storedVersion, 10)}, digest, nil
	}
	if !errors.Is(err, sql.ErrNoRows) {
		return nil, nil, mobileUnavailable()
	}
	return nil, digest, nil
}

func commitMobileOperation(r *http.Request, tx *sql.Tx, session mobileSession, operation mobileOperation) (any, *mobileHTTPError) {
	receipt, digest, failure := findMobileReceipt(r, tx, session, operation)
	if failure != nil {
		return nil, failure
	}
	if receipt != nil {
		return *receipt, nil
	}
	if operation.InvalidText {
		return nil, mobileFailure(http.StatusBadRequest, "invalid_request", "Supply valid note text and tags.")
	}
	if operation.Action == "create" {
		var used int
		if err := tx.QueryRowContext(r.Context(), "SELECT count(*) FROM mobile_sync_notes WHERE note_id=?", operation.NoteID).Scan(&used); err != nil {
			return nil, mobileUnavailable()
		}
		if used != 0 {
			return nil, mobileFailure(http.StatusConflict, "note_id_used", "This note ID was already used. Reconcile your local note.")
		}
		if _, err := tx.ExecContext(r.Context(), `INSERT INTO notes(user_id,sync_id,title,content,rendered_content,tags,created_at)
			VALUES(?,?,?,?,?,?,?)`, session.UserID, operation.NoteID, operation.Title, operation.Content,
			operation.Rendered, operation.NormalizedTags, time.Now().UTC()); err != nil {
			return nil, mobileUnavailable()
		}
	} else {
		var version, registryVersion int64
		var trashed sql.NullTime
		var readOnly, private, deleted bool
		err := tx.QueryRowContext(r.Context(), `SELECT n.sync_version,n.deleted_at,n.locked,n.privacy_locked,registry.version,registry.deleted
			FROM notes n JOIN mobile_sync_notes registry ON registry.note_id=n.sync_id AND registry.user_id=n.user_id
			WHERE n.sync_id=? AND n.user_id=?`, operation.NoteID, session.UserID).
			Scan(&version, &trashed, &readOnly, &private, &registryVersion, &deleted)
		if errors.Is(err, sql.ErrNoRows) || (err == nil && trashed.Valid) {
			return nil, mobileFailure(http.StatusNotFound, "note_unavailable", "This note is not available.")
		}
		if err != nil || version != registryVersion || deleted {
			return nil, mobileUnavailable()
		}
		if readOnly || private {
			return nil, mobileFailure(http.StatusLocked, "note_locked", "Unlock this note before editing.")
		}
		if version != operation.Base {
			return nil, mobileFailure(http.StatusConflict, "version_conflict", "This note changed. Review both versions.")
		}
		result, err := tx.ExecContext(r.Context(), `UPDATE notes SET title=?,content=?,tags=?,rendered_content=?,revision=revision+1
			WHERE sync_id=? AND user_id=? AND sync_version=? AND deleted_at IS NULL AND locked=0 AND privacy_locked=0`,
			operation.Title, operation.Content, operation.NormalizedTags, operation.Rendered, operation.NoteID, session.UserID, operation.Base)
		if err != nil {
			return nil, mobileUnavailable()
		}
		if count, err := result.RowsAffected(); err != nil || count != 1 {
			return nil, mobileUnavailable()
		}
	}
	var committed int64
	if err := tx.QueryRowContext(r.Context(), "SELECT sync_version FROM notes WHERE sync_id=? AND user_id=?", operation.NoteID, session.UserID).Scan(&committed); err != nil {
		return nil, mobileUnavailable()
	}
	if _, err := tx.ExecContext(r.Context(), `INSERT INTO mobile_sync_receipts(user_id,epoch,operation_id,payload_digest,note_id,committed_version)
		VALUES(?,?,?,?,?,?)`, session.UserID, session.Epoch, operation.OperationID, digest, operation.NoteID, committed); err != nil {
		return nil, mobileUnavailable()
	}
	return mobileReceipt{operation.OperationID, operation.NoteID, "committed", strconv.FormatInt(committed, 10)}, nil
}
