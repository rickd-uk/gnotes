package main

import (
	"bytes"
	"crypto/hmac"
	"crypto/rand"
	"crypto/sha256"
	"database/sql"
	"encoding/base64"
	"encoding/json"
	"errors"
	"fmt"
	"io"
	"mime"
	"net/http"
	"net/url"
	"strconv"
	"strings"
	"time"
	"unicode/utf8"
)

const mobileTokenMaxBytes = 2048
const mobileSnapshotLifetime = 24 * time.Hour
const mobileCursorLifetime = 30 * 24 * time.Hour
const mobilePageEnvelopeBytes = 4096
const mobileTokenDomain = "gnotes-mobile-v1\x00"

type mobileDownloadToken struct {
	Kind       string `json:"k"`
	AccountID  string `json:"a"`
	Epoch      string `json:"e"`
	SnapshotID string `json:"s,omitempty"`
	Position   int64  `json:"p"`
	Expires    int64  `json:"x"`
}

func mobileSigningKey(r *http.Request, tx *sql.Tx) ([]byte, error) {
	var key []byte
	err := tx.QueryRowContext(r.Context(), "SELECT token_key FROM mobile_sync_security WHERE id=1").Scan(&key)
	if err == nil && len(key) != 32 {
		err = errors.New("invalid mobile token key")
	}
	return key, err
}

func signMobileToken(key []byte, token mobileDownloadToken) string {
	payload, _ := json.Marshal(token) // Only bounded strings/integers; cannot fail.
	mac := hmac.New(sha256.New, key)
	mac.Write([]byte(mobileTokenDomain))
	mac.Write(payload)
	return base64.RawURLEncoding.EncodeToString(payload) + "." + base64.RawURLEncoding.EncodeToString(mac.Sum(nil))
}

func parseMobileToken(key []byte, raw, kind string, session mobileSession) (mobileDownloadToken, *mobileHTTPError) {
	var token mobileDownloadToken
	invalid := mobileFailure(http.StatusBadRequest, "invalid_request", "Supply a valid download token.")
	if len(raw) == 0 || len(raw) > mobileTokenMaxBytes {
		return token, invalid
	}
	payloadPart, signaturePart, ok := strings.Cut(raw, ".")
	if !ok {
		return token, invalid
	}
	payload, err := base64.RawURLEncoding.Strict().DecodeString(payloadPart)
	if err != nil {
		return token, invalid
	}
	signature, err := base64.RawURLEncoding.Strict().DecodeString(signaturePart)
	if err != nil {
		return token, invalid
	}
	mac := hmac.New(sha256.New, key)
	mac.Write([]byte(mobileTokenDomain))
	mac.Write(payload)
	if !hmac.Equal(signature, mac.Sum(nil)) {
		return token, invalid
	}
	decoder := json.NewDecoder(bytes.NewReader(payload))
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(&token); err != nil || decoder.Decode(new(any)) != io.EOF || token.Kind != kind || token.Position < 0 ||
		!mobileUUIDPattern.MatchString(token.AccountID) || !mobileUUIDPattern.MatchString(token.Epoch) ||
		(kind == "snapshot" && !mobileUUIDPattern.MatchString(token.SnapshotID)) || (kind == "changes" && token.SnapshotID != "") {
		return token, invalid
	}
	if token.AccountID != session.AccountID {
		return token, mobileFailure(http.StatusForbidden, "access_denied", "This token belongs to a different account.")
	}
	if token.Epoch != session.Epoch {
		return token, mobileFailure(http.StatusConflict, "epoch_mismatch", "The server dataset changed. Reconcile your local notes.")
	}
	if token.Expires <= time.Now().Unix() {
		return token, expiredMobileToken(kind)
	}
	return token, nil
}

func expiredMobileToken(kind string) *mobileHTTPError {
	if kind == "snapshot" {
		return mobileFailure(http.StatusGone, "snapshot_expired", "Start a new snapshot; preserve pending local edits.")
	}
	return mobileFailure(http.StatusGone, "cursor_expired", "Download a new snapshot; preserve pending local edits.")
}

func newMobileUUID() (string, error) {
	var value [16]byte
	if _, err := rand.Read(value[:]); err != nil {
		return "", err
	}
	value[6] = (value[6] & 0x0f) | 0x40
	value[8] = (value[8] & 0x3f) | 0x80
	return fmt.Sprintf("%x-%x-%x-%x-%x", value[:4], value[4:6], value[6:8], value[8:10], value[10:]), nil
}

// Decode before opening a database transaction: a slow upload cannot hold the
// application's single connection. Duplicate/unknown fields and invalid UTF-8
// are rejected instead of silently choosing one of several epoch values.
func decodeMobileSnapshotEpoch(w http.ResponseWriter, r *http.Request) (string, *mobileHTTPError) {
	invalid := mobileFailure(http.StatusBadRequest, "invalid_request", "Supply one JSON object containing only epoch.")
	mediaType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || mediaType != "application/json" {
		return "", invalid
	}
	encoded, err := io.ReadAll(http.MaxBytesReader(w, r.Body, maxJSONBodyBytes))
	if err != nil {
		var tooLarge *http.MaxBytesError
		if errors.As(err, &tooLarge) {
			return "", mobileFailure(http.StatusRequestEntityTooLarge, "payload_too_large", "The snapshot request is too large.")
		}
		return "", invalid
	}
	if !utf8.Valid(encoded) {
		return "", invalid
	}
	decoder := json.NewDecoder(bytes.NewReader(encoded))
	opening, err := decoder.Token()
	if err != nil || opening != json.Delim('{') || !decoder.More() {
		return "", invalid
	}
	field, err := decoder.Token()
	if err != nil || field != "epoch" {
		return "", invalid
	}
	var epoch string
	if decoder.Decode(&epoch) != nil || !mobileUUIDPattern.MatchString(epoch) || decoder.More() {
		return "", invalid
	}
	closing, err := decoder.Token()
	if err != nil || closing != json.Delim('}') || decoder.Decode(new(any)) != io.EOF {
		return "", invalid
	}
	return epoch, nil
}

func mobileCreateSnapshot(w http.ResponseWriter, r *http.Request) {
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
	epoch, failure := decodeMobileSnapshotEpoch(w, r)
	var payload any
	if failure == nil {
		payload, failure = runMobileRequest(r, true, func(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
			if epoch != session.Epoch {
				return nil, mobileFailure(http.StatusConflict, "epoch_mismatch", "The server dataset changed. Reconcile your local notes.")
			}
			return createMobileSnapshot(r, tx, session)
		})
	}
	if r.Context().Err() != nil {
		return
	}
	if failure != nil {
		mobileError(w, failure.Status, failure.Code, failure.Message, failure.Retryable)
		return
	}
	w.WriteHeader(http.StatusCreated)
	json.NewEncoder(w).Encode(payload)
}

func createMobileSnapshot(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
	key, err := mobileSigningKey(r, tx)
	if err != nil {
		return nil, mobileUnavailable()
	}
	defer clear(key)
	id, err := newMobileUUID()
	if err != nil {
		return nil, mobileUnavailable()
	}
	var boundary int64
	if err := tx.QueryRowContext(r.Context(), "SELECT sequence FROM mobile_sync_state WHERE id=1").Scan(&boundary); err != nil {
		return nil, mobileUnavailable()
	}
	expires := time.Now().Add(mobileSnapshotLifetime).Unix()
	for _, statement := range []struct {
		query string
		args  []any
	}{
		{"DELETE FROM mobile_sync_snapshots WHERE user_id=?", []any{session.UserID}},
		{"INSERT INTO mobile_sync_snapshots(id,user_id,epoch,boundary,expires_at) VALUES(?,?,?,?,?)", []any{id, session.UserID, session.Epoch, boundary, expires}},
		{`INSERT INTO mobile_sync_snapshot_items(snapshot_id,position,note_id)
			SELECT ?,row_number() OVER (ORDER BY id),sync_id FROM notes WHERE user_id=?`, []any{id, session.UserID}},
		{`UPDATE mobile_sync_snapshots SET note_count=(SELECT count(*) FROM mobile_sync_snapshot_items WHERE snapshot_id=?) WHERE id=?`, []any{id, id}},
	} {
		if _, err := tx.ExecContext(r.Context(), statement.query, statement.args...); err != nil {
			return nil, mobileUnavailable()
		}
	}
	return struct {
		SnapshotID    string    `json:"snapshot_id"`
		PageToken     string    `json:"page_token"`
		ChangesCursor string    `json:"changes_cursor"`
		ExpiresAt     time.Time `json:"expires_at"`
	}{id, signMobileToken(key, mobileDownloadToken{"snapshot", session.AccountID, session.Epoch, id, 0, expires}),
		signMobileToken(key, mobileDownloadToken{"changes", session.AccountID, session.Epoch, "", boundary, time.Now().Add(mobileCursorLifetime).Unix()}),
		time.Unix(expires, 0).UTC()}, nil
}

type mobileDownloadRef struct {
	Position int64
	NoteID   string
}

type mobileSnapshotPage struct {
	SnapshotID    string            `json:"snapshot_id"`
	Records       []json.RawMessage `json:"records"`
	NextPageToken *string           `json:"next_page_token"`
	Complete      bool              `json:"complete"`
}

type mobileChangesPage struct {
	Records    []json.RawMessage `json:"records"`
	NextCursor string            `json:"next_cursor"`
	HasMore    bool              `json:"has_more"`
}

func mobileTokenQuery(r *http.Request, name string) (string, *mobileHTTPError) {
	query, err := url.ParseQuery(r.URL.RawQuery)
	if err != nil || len(query) != 1 || len(query[name]) != 1 || len(query.Get(name)) == 0 || len(query.Get(name)) > mobileTokenMaxBytes {
		return "", mobileFailure(http.StatusBadRequest, "invalid_request", "Supply exactly one download token.")
	}
	return query.Get(name), nil
}

func loadMobileRefs(r *http.Request, tx *sql.Tx, query string, args ...any) ([]mobileDownloadRef, error) {
	rows, err := tx.QueryContext(r.Context(), query, args...)
	if err != nil {
		return nil, err
	}
	defer rows.Close()
	var refs []mobileDownloadRef
	for rows.Next() {
		var ref mobileDownloadRef
		if err := rows.Scan(&ref.Position, &ref.NoteID); err != nil {
			return nil, err
		}
		refs = append(refs, ref)
	}
	return refs, rows.Err()
}

// Only invoke this for references already authorized by an account-scoped event
// or snapshot manifest. A former owner receives removal, never the new owner's
// content. The public single-note route intentionally keeps returning 404.
func loadMobileDownloadRecord(r *http.Request, tx *sql.Tx, userID int, id string) (any, error) {
	record, err := loadMobileNote(r, tx, userID, id)
	if !errors.Is(err, sql.ErrNoRows) {
		return record, err
	}
	var version int64
	if err := tx.QueryRowContext(r.Context(), "SELECT version FROM mobile_sync_notes WHERE note_id=?", id).Scan(&version); err != nil {
		return nil, err
	}
	return mobileDeletedNote{"deleted", id, strconv.FormatInt(version, 10)}, nil
}

// Reserve envelope/token space and commas, bounding actual JSON bytes rather
// than source-text length. 8 MiB permits a legal 1 MiB note escaped sixfold.
func mobileDownloadRecords(r *http.Request, tx *sql.Tx, userID int, refs []mobileDownloadRef) ([]json.RawMessage, int, error) {
	records := make([]json.RawMessage, 0)
	used := mobilePageEnvelopeBytes
	for i, ref := range refs {
		if i == mobilePageItems {
			break
		}
		record, err := loadMobileDownloadRecord(r, tx, userID, ref.NoteID)
		if err != nil {
			return nil, 0, err
		}
		encoded, err := json.Marshal(record)
		if err != nil {
			return nil, 0, err
		}
		if used+len(encoded)+1 > mobilePageBytes {
			if i == 0 {
				return nil, 0, errors.New("note exceeds mobile response limit")
			}
			break
		}
		records = append(records, encoded)
		used += len(encoded) + 1
	}
	return records, len(records), nil
}

func mobileSnapshotPageHandler(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
	raw, failure := mobileTokenQuery(r, "token")
	if failure != nil {
		return nil, failure
	}
	key, err := mobileSigningKey(r, tx)
	if err != nil {
		return nil, mobileUnavailable()
	}
	defer clear(key)
	token, failure := parseMobileToken(key, raw, "snapshot", session)
	if failure != nil {
		return nil, failure
	}
	var count, expires int64
	err = tx.QueryRowContext(r.Context(), "SELECT note_count,expires_at FROM mobile_sync_snapshots WHERE id=? AND user_id=? AND epoch=?",
		token.SnapshotID, session.UserID, session.Epoch).Scan(&count, &expires)
	if errors.Is(err, sql.ErrNoRows) || (err == nil && expires <= time.Now().Unix()) {
		return nil, expiredMobileToken("snapshot")
	}
	if err != nil || token.Expires != expires || token.Position > count {
		return nil, mobileUnavailable()
	}
	refs, err := loadMobileRefs(r, tx, `SELECT position,note_id FROM mobile_sync_snapshot_items
		WHERE snapshot_id=? AND position>? ORDER BY position LIMIT ?`, token.SnapshotID, token.Position, mobilePageItems+1)
	if err != nil {
		return nil, mobileUnavailable()
	}
	for i, ref := range refs {
		if ref.Position != token.Position+int64(i)+1 || ref.Position > count {
			return nil, mobileUnavailable()
		}
	}
	if len(refs) < mobilePageItems+1 && token.Position+int64(len(refs)) != count {
		return nil, mobileUnavailable()
	}
	records, consumed, err := mobileDownloadRecords(r, tx, session.UserID, refs)
	if err != nil {
		return nil, mobileUnavailable()
	}
	page := mobileSnapshotPage{token.SnapshotID, records, nil, consumed == len(refs)}
	if !page.Complete {
		token.Position = refs[consumed-1].Position
		next := signMobileToken(key, token)
		page.NextPageToken = &next
	}
	return page, nil
}

func mobileChangesHandler(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
	raw, failure := mobileTokenQuery(r, "cursor")
	if failure != nil {
		return nil, failure
	}
	key, err := mobileSigningKey(r, tx)
	if err != nil {
		return nil, mobileUnavailable()
	}
	defer clear(key)
	token, failure := parseMobileToken(key, raw, "changes", session)
	if failure != nil {
		return nil, failure
	}
	var sequence int64
	if err := tx.QueryRowContext(r.Context(), "SELECT sequence FROM mobile_sync_state WHERE id=1").Scan(&sequence); err != nil {
		return nil, mobileUnavailable()
	}
	if token.Position > sequence {
		return nil, mobileFailure(http.StatusConflict, "epoch_mismatch", "The server dataset changed. Reconcile your local notes.")
	}
	refs, err := loadMobileRefs(r, tx, `SELECT sequence,note_id FROM mobile_sync_events
		WHERE user_id=? AND sequence>? ORDER BY sequence LIMIT ?`, session.UserID, token.Position, mobilePageItems+1)
	if err != nil {
		return nil, mobileUnavailable()
	}
	records, consumed, err := mobileDownloadRecords(r, tx, session.UserID, refs)
	if err != nil {
		return nil, mobileUnavailable()
	}
	if consumed > 0 {
		token.Position = refs[consumed-1].Position
	}
	token.Expires = time.Now().Add(mobileCursorLifetime).Unix()
	return mobileChangesPage{records, signMobileToken(key, token), consumed < len(refs)}, nil
}
