package main

import (
	"database/sql"
	"encoding/json"
	"errors"
	"net/http"
	"net/url"
	"regexp"
	"strconv"
	"strings"
	"time"

	"gnotes/internal/db"
	"gnotes/internal/models"
)

const mobilePrefix = "/api/mobile/v1/"
const mobilePageItems = 100
const mobilePageBytes = 8 * 1024 * 1024

var mobileUUIDPattern = regexp.MustCompile(`^[0-9a-f]{8}-[0-9a-f]{4}-4[0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$`)

func registerMobileRoutes(mux *http.ServeMux) {
	mux.HandleFunc(mobilePrefix+"session", mobileRead(mobileSessionHandler))
	mux.HandleFunc(mobilePrefix+"notes/", mobileRead(mobileNoteHandler))
	mux.HandleFunc(mobilePrefix+"snapshots", mobileCreateSnapshot)
	mux.HandleFunc(mobilePrefix+"snapshots/page", mobileRead(mobileSnapshotPageHandler))
	mux.HandleFunc(mobilePrefix+"changes", mobileRead(mobileChangesHandler))
	mux.HandleFunc(mobilePrefix+"operations", mobileOperationHandler)
	mux.HandleFunc(mobileRecoveryPath, mobileRecoveryHandler)
	// Unknown/unimplemented mobile routes must not fall through to web assets.
	mux.HandleFunc(mobilePrefix, func(w http.ResponseWriter, r *http.Request) {
		mobileError(w, http.StatusNotFound, "endpoint_unavailable", "This mobile endpoint is not available.", false)
	})
}

type mobileSession struct {
	UserID                         int
	AccountID, Username, CSRFToken string
	Epoch                          string
}

// Authentication and note reads share one short transaction. In particular, an
// account deactivation or ownership change cannot be mixed with a newer note
// read after authenticating against an older database snapshot.
func mobileRead(handler func(*http.Request, *sql.Tx, mobileSession) (any, *mobileHTTPError)) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		mobileHeaders(w)
		if r.Method != http.MethodGet {
			w.Header().Set("Allow", http.MethodGet)
			mobileError(w, http.StatusMethodNotAllowed, "method_not_allowed", "Use GET.", false)
			return
		}
		payload, failure := readMobileRequest(r, handler)
		if r.Context().Err() != nil {
			return
		}
		if failure != nil {
			mobileError(w, failure.Status, failure.Code, failure.Message, failure.Retryable)
			return
		}
		// The read transaction has ended before any potentially slow HTTP write.
		json.NewEncoder(w).Encode(payload)
	}
}

type mobileHTTPError struct {
	Status        int
	Code, Message string
	Retryable     bool
}

func mobileFailure(status int, code, message string) *mobileHTTPError {
	return &mobileHTTPError{status, code, message, status == http.StatusServiceUnavailable}
}

func mobileUnavailable() *mobileHTTPError {
	return mobileFailure(http.StatusServiceUnavailable, "temporarily_unavailable", "Mobile data is temporarily unavailable.")
}

func readMobileRequest(r *http.Request, handler func(*http.Request, *sql.Tx, mobileSession) (any, *mobileHTTPError)) (any, *mobileHTTPError) {
	return runMobileRequest(r, false, handler)
}

// Request bodies must be read before entering this transaction. Write handlers
// must validate CSRF here and commit before their payload is sent to the client.
func runMobileRequest(r *http.Request, write bool, handler func(*http.Request, *sql.Tx, mobileSession) (any, *mobileHTTPError)) (any, *mobileHTTPError) {
	cookie, err := r.Cookie(sessionCookieName)
	if err != nil || cookie.Value == "" {
		return nil, mobileFailure(http.StatusUnauthorized, "authentication_required", "Sign in to continue.")
	}
	tx, err := db.DB.BeginTx(r.Context(), &sql.TxOptions{ReadOnly: !write})
	if err != nil {
		return nil, mobileUnavailable()
	}
	defer tx.Rollback()
	var session mobileSession
	var expires time.Time
	err = tx.QueryRowContext(r.Context(), `
		SELECT users.id, users.sync_id, users.username, sessions.csrf_token, sessions.expires_at
		FROM sessions JOIN users ON users.id=sessions.user_id
		WHERE sessions.token_hash=? AND users.active=1`, hashToken(cookie.Value)).
		Scan(&session.UserID, &session.AccountID, &session.Username, &session.CSRFToken, &expires)
	if errors.Is(err, sql.ErrNoRows) || (err == nil && !expires.After(time.Now())) {
		return nil, mobileFailure(http.StatusUnauthorized, "authentication_required", "Sign in to continue.")
	}
	if err != nil {
		return nil, mobileUnavailable()
	}
	if err := tx.QueryRowContext(r.Context(), "SELECT epoch FROM mobile_sync_state WHERE id=1").Scan(&session.Epoch); err != nil ||
		!mobileUUIDPattern.MatchString(session.AccountID) || !mobileUUIDPattern.MatchString(session.Epoch) {
		return nil, mobileUnavailable()
	}
	if write && !validCSRFToken(r.Header.Get("X-CSRF-Token"), session.CSRFToken) {
		return nil, mobileFailure(http.StatusForbidden, "csrf_invalid", "Refresh your session before trying again.")
	}
	payload, failure := handler(r, tx, session)
	if failure != nil {
		return nil, failure
	}
	if write {
		if err := tx.Commit(); err != nil {
			return nil, mobileUnavailable()
		}
	}
	return payload, nil
}

func mobileHeaders(w http.ResponseWriter) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("X-Content-Type-Options", "nosniff")
}

type mobileErrorDetail struct {
	Code      string `json:"code"`
	Message   string `json:"message"`
	Retryable bool   `json:"retryable"`
}

func mobileError(w http.ResponseWriter, status int, code, message string, retryable bool) {
	mobileHeaders(w)
	w.WriteHeader(status)
	json.NewEncoder(w).Encode(struct {
		Error mobileErrorDetail `json:"error"`
	}{mobileErrorDetail{code, message, retryable}})
}

func mobileSessionHandler(r *http.Request, _ *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
	if r.URL.RawQuery != "" {
		return nil, mobileFailure(http.StatusBadRequest, "invalid_request", "This endpoint takes no query parameters.")
	}
	return struct {
		Protocol     int            `json:"protocol"`
		AccountID    string         `json:"account_id"`
		Epoch        string         `json:"epoch"`
		Username     string         `json:"username"`
		CSRFToken    string         `json:"csrf_token"`
		Capabilities []string       `json:"capabilities"`
		Limits       map[string]int `json:"limits"`
	}{1, session.AccountID, session.Epoch, session.Username, session.CSRFToken,
		[]string{"read", "snapshot", "changes", "create", "edit", "local_recovery"}, map[string]int{
			"request_bytes": maxJSONBodyBytes, "title_bytes": maxNoteTitleBytes,
			"content_bytes": maxNoteBodyBytes, "page_items": mobilePageItems, "page_bytes": mobilePageBytes,
		}}, nil
}

func mobileNoteHandler(r *http.Request, tx *sql.Tx, session mobileSession) (any, *mobileHTTPError) {
	id := strings.TrimPrefix(r.URL.Path, mobilePrefix+"notes/")
	query, err := url.ParseQuery(r.URL.RawQuery)
	if err != nil || !mobileUUIDPattern.MatchString(id) || len(query) != 1 || len(query["epoch"]) != 1 || !mobileUUIDPattern.MatchString(query.Get("epoch")) {
		return nil, mobileFailure(http.StatusBadRequest, "invalid_request", "Supply a valid note ID and one epoch.")
	}
	if query.Get("epoch") != session.Epoch {
		return nil, mobileFailure(http.StatusConflict, "epoch_mismatch", "The server dataset changed. Reconcile your local notes.")
	}
	record, err := loadMobileNote(r, tx, session.UserID, id)
	if errors.Is(err, sql.ErrNoRows) {
		return nil, mobileFailure(http.StatusNotFound, "note_unavailable", "This note is not available.")
	}
	if err != nil {
		return nil, mobileUnavailable()
	}
	return record, nil
}

type mobileDeletedNote struct {
	Kind    string `json:"kind"`
	NoteID  string `json:"note_id"`
	Version string `json:"version"`
}

type mobilePrivateNote struct {
	Kind      string  `json:"kind"`
	NoteID    string  `json:"note_id"`
	Version   string  `json:"version"`
	State     string  `json:"state"`
	Title     *string `json:"title"`
	HideTitle bool    `json:"hide_title"`
	ReadOnly  bool    `json:"read_only"`
}

type mobileReadableNote struct {
	Kind            string      `json:"kind"`
	NoteID          string      `json:"note_id"`
	Version         string      `json:"version"`
	State           string      `json:"state"`
	Title           string      `json:"title"`
	Content         string      `json:"content"`
	Tags            models.Tags `json:"tags"`
	CreatedAt       time.Time   `json:"created_at"`
	ArchivedAt      *time.Time  `json:"archived_at"`
	DeletedAt       *time.Time  `json:"deleted_at"`
	Pinned          bool        `json:"pinned"`
	Favorited       bool        `json:"favorited"`
	BackgroundColor string      `json:"background_color"`
	ReadOnly        bool        `json:"read_only"`
}

// Filter by registry ownership BEFORE returning even a tombstone. This endpoint
// deliberately cannot be used as a global UUID-existence oracle.
func loadMobileNote(r *http.Request, tx *sql.Tx, userID int, id string) (any, error) {
	var version int64
	var deleted bool
	var noteID, noteVersion sql.NullInt64
	var title, content, color sql.NullString
	var created, archived, trashed sql.NullTime
	var pinned, favorited, readOnly, private, hideTitle sql.NullBool
	var tags models.Tags
	err := tx.QueryRowContext(r.Context(), `
		SELECT registry.version,registry.deleted,n.id,n.sync_version,n.title,n.content,n.tags,
			n.created_at,n.archived_at,n.deleted_at,n.pinned,n.favorited,n.background_color,
			n.locked,n.privacy_locked,n.privacy_hide_title
		FROM mobile_sync_notes registry LEFT JOIN notes n
			ON n.sync_id=registry.note_id AND n.user_id=registry.user_id
		WHERE registry.note_id=? AND registry.user_id=?`, id, userID).
		Scan(&version, &deleted, &noteID, &noteVersion, &title, &content, &tags,
			&created, &archived, &trashed, &pinned, &favorited, &color, &readOnly, &private, &hideTitle)
	if err != nil {
		return nil, err
	}
	base := mobileDeletedNote{"deleted", id, strconv.FormatInt(version, 10)}
	if deleted && !noteID.Valid {
		return base, nil
	}
	if deleted || !noteID.Valid || !noteVersion.Valid || noteVersion.Int64 != version ||
		!private.Valid || !hideTitle.Valid || !readOnly.Valid {
		return nil, errors.New("inconsistent mobile note registry")
	}
	state := "active"
	if trashed.Valid {
		state = "trashed"
	} else if archived.Valid {
		state = "archived"
	}
	if private.Bool {
		var visibleTitle *string
		if !hideTitle.Bool {
			visibleTitle = &title.String
		}
		return mobilePrivateNote{"private", id, base.Version, state, visibleTitle, hideTitle.Bool, readOnly.Bool}, nil
	}
	if !created.Valid {
		return nil, errors.New("note creation time is missing")
	}
	if tags == nil {
		tags = models.Tags{}
	}
	return mobileReadableNote{"note", id, base.Version, state, title.String, content.String, tags,
		created.Time.UTC(), mobileUTC(archived), mobileUTC(trashed), pinned.Bool, favorited.Bool, color.String, readOnly.Bool}, nil
}

func mobileUTC(value sql.NullTime) *time.Time {
	if !value.Valid {
		return nil
	}
	stamp := value.Time.UTC()
	return &stamp
}
