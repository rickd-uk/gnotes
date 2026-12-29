package main

import (
	"bytes"
	"context"
	"database/sql"
	"encoding/json"
	"errors"
	"fmt"
	"html"
	"html/template"
	"io"
	"log"
	"mime"
	"net"
	"net/http"
	"os"
	"os/signal"
	"regexp"
	"slices"
	"strconv"
	"strings"
	"syscall"
	"time"
	_ "time/tzdata"

	"github.com/yuin/goldmark"
	"github.com/yuin/goldmark-highlighting/v2"
	"github.com/yuin/goldmark/ast"
	"github.com/yuin/goldmark/extension"
	"github.com/yuin/goldmark/parser"
	"github.com/yuin/goldmark/renderer"
	markdownhtml "github.com/yuin/goldmark/renderer/html"
	"github.com/yuin/goldmark/text"
	"github.com/yuin/goldmark/util"
	"gnotes/internal/db"
	"gnotes/internal/dictionary"
	"gnotes/internal/models"
)

const (
	maxJSONBodyBytes  = 2 * 1024 * 1024
	maxNoteTitleBytes = 4 * 1024
	maxNoteBodyBytes  = 1024 * 1024
	maxSearchBytes    = 4 * 1024
)

var markdownRenderer = goldmark.New(
	goldmark.WithParserOptions(parser.WithBlockParsers(util.Prioritized(displayMathParser{}, 850)), parser.WithInlineParsers(util.Prioritized(inlineDisplayMathParser{}, 150))),
	goldmark.WithRendererOptions(markdownhtml.WithHardWraps(), renderer.WithNodeRenderers(util.Prioritized(displayMathRenderer{}, 500))),
	goldmark.WithExtensions(
		extension.GFM,
		highlighting.NewHighlighting(
			highlighting.WithStyle("github"),
			highlighting.WithGuessLanguage(false),
		),
	),
)

// mdToHTML renders Markdown and highlights fenced code blocks that name a
// recognized language. Unlabelled and unknown languages remain plain code.
var codeBlockOpening = regexp.MustCompile(`<pre(?:\s[^>]*)?>`)

func mdToHTML(raw string) string {
	source := []byte(raw)
	document := markdownRenderer.Parser().Parse(text.NewReader(source))
	renderIndentedText(document, source)
	var languages []string
	ast.Walk(document, func(node ast.Node, entering bool) (ast.WalkStatus, error) {
		if entering {
			switch block := node.(type) {
			case *ast.FencedCodeBlock:
				languages = append(languages, string(block.Language(source)))
			case *ast.CodeBlock:
				languages = append(languages, "")
			}
		}
		return ast.WalkContinue, nil
	})
	var buf bytes.Buffer
	if err := markdownRenderer.Renderer().Render(&buf, source, document); err != nil {
		return raw // Fallback to raw text if it fails
	}
	index := 0
	return codeBlockOpening.ReplaceAllStringFunc(buf.String(), func(opening string) string {
		if index >= len(languages) {
			return opening
		}
		language := languages[index]
		index++
		return strings.TrimSuffix(opening, ">") + ` data-code-language="` + html.EscapeString(language) + `">`
	})
}

func main() {
	if len(os.Args) > 1 && os.Args[1] == "db" {
		if err := runDatabaseCommand(context.Background(), os.Args[2:], os.Stdout); err != nil {
			log.Fatal(err)
		}
		return
	}
	if err := run(); err != nil {
		log.Fatal(err)
	}
}

func run() error {
	// initialize SQLite
	databasePath := os.Getenv("DATABASE_PATH")
	if databasePath == "" {
		databasePath = "gnotes.db"
	}
	key, err := databaseKey()
	if err != nil {
		return err
	}
	defer clear(key)
	if err := db.InitDBWithKey(databasePath, key); err != nil {
		return fmt.Errorf("database startup: %w", err)
	}
	defer db.DB.Close()
	if err := dictionary.Load(); err != nil {
		return fmt.Errorf("offline dictionary: %w", err)
	}
	recoverySettings, err := loadRecoveryConfig()
	if err != nil {
		return fmt.Errorf("password recovery configuration: %w", err)
	}
	recovery := newRecoveryService(db.DB, recoverySettings)
	recoveryContext, stopRecovery := context.WithCancel(context.Background())
	recovery.start(recoveryContext)
	defer func() { stopRecovery(); recovery.wg.Wait() }()
	if err := cleanupAbuseData(time.Now()); err != nil {
		return fmt.Errorf("could not clean expired security data: %w", err)
	}

	// Authentication is public; all note and administration routes are protected.
	mux := http.NewServeMux()
	registerMobileRoutes(mux)
	mux.HandleFunc("/api/auth/register", registerHandler)
	mux.HandleFunc("/api/auth/login", loginHandler)
	registerMFARoutes(mux)
	mux.HandleFunc("/api/auth/config", authConfigHandler)
	mux.HandleFunc("/api/auth/me", protect(meHandler, false))
	mux.HandleFunc("/api/auth/password", protect(changePasswordHandler, true))
	mux.HandleFunc("/api/features", protect(featurePreferencesHandler, false))
	mux.HandleFunc("/api/auth/recovery/request", recovery.requestReset)
	mux.HandleFunc("/api/auth/recovery/reset", recovery.resetPassword)
	mux.HandleFunc("/api/auth/email/request", protect(recovery.requestVerification, true))
	mux.HandleFunc("/api/auth/email/verify", recovery.verifyEmail)
	mux.HandleFunc("/api/auth/logout", protect(logoutHandler, true))
	mux.HandleFunc("/api/draft", protect(getDraftHandler, false))
	mux.HandleFunc("/api/draft/update", protect(updateDraftHandler, true))
	mux.HandleFunc("/api/draft/finalize", protect(finalizeDraftHandler, true))
	mux.HandleFunc("/api/notes/create", protect(createNoteHandler, true))
	mux.HandleFunc("/api/notes/list", protect(listNotesHandler, false))
	mux.HandleFunc("/api/notes/todos", protect(listTodoNotesHandler, false))
	registerNoteReminderRoutes(mux)
	mux.HandleFunc("/api/notes/page", protect(pagedListNotesHandler, false))
	mux.HandleFunc("/api/notes/get", protect(getNoteHandler, false))
	mux.HandleFunc("/api/notes/link-targets", protect(noteLinkTargetsHandler, false))
	mux.HandleFunc("/api/notes/backlinks", protect(noteBacklinksHandler, false))
	mux.HandleFunc("/api/notes/related", protect(relatedNotesHandler, false))
	mux.HandleFunc("/api/notes/search", protect(searchNotesHandler, false))
	mux.HandleFunc("/api/notes/search-page", protect(pagedSearchNotesHandler, false))
	mux.HandleFunc("/api/notes/update", protect(updateNoteHandler, true))
	mux.HandleFunc("/api/notes/history", protect(noteHistoryHandler, false))
	mux.HandleFunc("/api/notes/preview", protect(previewNoteHandler, true))
	mux.HandleFunc("/api/notes/tags", protect(updateNoteTagsHandler, true))
	mux.HandleFunc("/api/tags", protect(tagsHandler, false))
	registerMarkdownStylesRoute(mux)
	registerDictionaryRoutes(mux)
	mux.HandleFunc("/api/notes/color", protect(updateNoteColorHandler, true))
	mux.HandleFunc("/api/notes/favorite", protect(favoriteNoteHandler, true))
	mux.HandleFunc("/api/notes/favorite-date", protect(favoriteDateNotesHandler, true))
	mux.HandleFunc("/api/notes/lock", protect(lockNoteHandler, true))
	mux.HandleFunc("/api/privacy", protect(privacyStatusHandler, false))
	mux.HandleFunc("/api/privacy/code", protect(privacyCodeHandler, true))
	mux.HandleFunc("/api/privacy/notes", protect(privacyNoteHandler, true))
	mux.HandleFunc("/api/notes/pin", protect(pinNoteHandler, true))
	mux.HandleFunc("/api/notes/unpin-all", protect(unpinAllNotesHandler, true))
	mux.HandleFunc("/api/notes/delete", protect(deleteNoteHandler, true))
	mux.HandleFunc("/api/notes/delete-all", protect(deleteAllNotesHandler, true))
	mux.HandleFunc("/api/notes/delete-active", protect(deleteActiveNotesHandler, true))
	mux.HandleFunc("/api/notes/delete-archived", protect(deleteArchivedNotesHandler, true))
	mux.HandleFunc("/api/notes/trash", protect(trashNotesHandler, false))
	mux.HandleFunc("/api/notes/trash-page", protect(pagedTrashNotesHandler, false))
	mux.HandleFunc("/api/notes/archive", protect(noteArchiveHandler, false))
	mux.HandleFunc("/api/notes/archived", protect(archivedNotesHandler, false))
	mux.HandleFunc("/api/notes/unarchive", protect(unarchiveNoteHandler, true))
	mux.HandleFunc("/api/notes/restore", protect(restoreNotesHandler, true))
	mux.HandleFunc("/api/notes/empty-trash", protect(emptyTrashHandler, true))
	mux.HandleFunc("/api/notes/offline", protect(offlineSnapshotHandler, false))
	mux.HandleFunc("/api/notes/export", protect(exportNotesHandler, false))
	mux.HandleFunc("/api/notes/import", protect(importNotesHandler, true))
	mux.HandleFunc("/api/notes/transfer-list", protect(transferListHandler, false))
	mux.HandleFunc("/api/backups/download", protect(backupDownloadHandler, true))
	mux.HandleFunc("/api/admin/backups/status", protect(requireAdmin(backupControlStatusHandler), false))
	mux.HandleFunc("/api/admin/backups/action", protect(requireAdmin(backupControlActionHandler), true))
	mux.HandleFunc("/api/admin/overview", protect(requireAdmin(adminOverviewHandler), false))
	mux.HandleFunc("/api/admin/signups", protect(requireAdmin(adminSignupsHandler), true))
	mux.HandleFunc("/api/admin/registration-policy", protect(requireAdmin(adminRegistrationPolicyHandler), true))
	mux.HandleFunc("/api/admin/login-policy", protect(requireAdmin(adminLoginPolicyHandler), true))
	mux.HandleFunc("/api/admin/invitations/create", protect(requireAdmin(adminCreateInvitationHandler), true))
	mux.HandleFunc("/api/admin/invitations/revoke", protect(requireAdmin(adminRevokeInvitationHandler), true))
	mux.HandleFunc("/api/admin/users/status", protect(requireAdmin(adminUserStatusHandler), true))
	mux.HandleFunc("/api/admin/users/revoke", protect(requireAdmin(adminRevokeSessionsHandler), true))
	mux.HandleFunc("/api/admin/users/delete", protect(requireAdmin(adminDeleteUserHandler), true))
	mux.HandleFunc("/api/health", healthCheck)

	// serve frontend
	fileServer := http.FileServer(http.Dir("./public"))
	mux.Handle("/", fileServer)

	port := os.Getenv("PORT")
	if port == "" {
		port = "8080"
	}
	host := os.Getenv("HOST")
	if host == "" {
		host = "127.0.0.1"
	}
	address := net.JoinHostPort(host, port)
	server := &http.Server{
		Addr:              address,
		Handler:           securityHeaders(mux),
		ReadHeaderTimeout: 10 * time.Second,
		ReadTimeout:       30 * time.Second,
		WriteTimeout:      60 * time.Second,
		IdleTimeout:       120 * time.Second,
		MaxHeaderBytes:    1 << 20,
	}
	listener, err := net.Listen("tcp", address)
	if err != nil {
		return fmt.Errorf("could not listen on %s: %w", address, err)
	}
	fmt.Printf("gnotes started at http://%s\n", address)

	serverErrors := make(chan error, 1)
	go func() {
		if err := server.Serve(listener); err != nil && !errors.Is(err, http.ErrServerClosed) {
			serverErrors <- err
		}
	}()

	shutdownSignal, stop := signal.NotifyContext(context.Background(), os.Interrupt, syscall.SIGTERM)
	defer stop()
	select {
	case err := <-serverErrors:
		return err
	case <-shutdownSignal.Done():
		log.Println("gnotes shutting down")
	}

	shutdownContext, cancel := context.WithTimeout(context.Background(), 10*time.Second)
	defer cancel()
	if err := server.Shutdown(shutdownContext); err != nil {
		return fmt.Errorf("graceful shutdown failed: %w", err)
	}
	return nil
}

func decodeJSONBody(w http.ResponseWriter, r *http.Request, destination any) error {
	mediaType, _, err := mime.ParseMediaType(r.Header.Get("Content-Type"))
	if err != nil || mediaType != "application/json" {
		return errors.New("content type must be application/json")
	}
	r.Body = http.MaxBytesReader(w, r.Body, maxJSONBodyBytes)
	decoder := json.NewDecoder(r.Body)
	decoder.DisallowUnknownFields()
	if err := decoder.Decode(destination); err != nil {
		return err
	}
	if err := decoder.Decode(&struct{}{}); !errors.Is(err, io.EOF) {
		return errors.New("request must contain one JSON object")
	}
	return nil
}

func createNoteHandler(w http.ResponseWriter, r *http.Request) {
	// only allow POST requests
	if r.Method != http.MethodPost {
		http.Error(w, "Method not allowed", 405)
		return
	}

	// decode incoming json
	var n models.Note
	err := decodeJSONBody(w, r, &n)
	if err != nil {
		http.Error(w, "Invalid input", 400)
		return
	}
	if err := validateNoteText(n.Title, n.Content); err != nil {
		http.Error(w, err.Error(), http.StatusBadRequest)
		return
	}

	n.CreatedAt = time.Now()
	n.PrivacyLocked, n.PrivacyHideTitle = false, false
	n.Revision = 0
	n.Tags, err = normalizeTags(n.Tags)
	if err != nil {
		http.Error(w, err.Error(), 400)
		return
	}
	// insert into sqlite
	renderedContent := mdToHTML(n.Content)
	query := `INSERT INTO notes (user_id, title, content, rendered_content, created_at, tags, locked) VALUES(?,?,?,?,?,?,?)`
	result, err := db.DB.Exec(query, userIDFromRequest(r), n.Title, n.Content, renderedContent, n.CreatedAt, n.Tags, n.Locked)
	if err != nil {
		http.Error(w, "Database error", 500)
		return
	}

	// get ID of note we just created
	id, err := result.LastInsertId()
	if err != nil {
		http.Error(w, "Database error", http.StatusInternalServerError)
		return
	}
	n.ID = int(id)
	n.HTMLContent = template.HTML(renderedContent)

	// respond with creted note (including its new ID)
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(http.StatusCreated)
	json.NewEncoder(w).Encode(n)
}

func listNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}
	// quey db
	rows, err := db.DB.Query("SELECT id, title, content, created_at, pinned, background_color, tags, favorited, locked, privacy_locked, privacy_hide_title, revision FROM notes WHERE user_id = ? AND deleted_at IS NULL AND archived_at IS NULL ORDER BY pinned DESC, created_at DESC", userIDFromRequest(r))
	if err != nil {
		http.Error(w, "Query error", 500)
		return
	}
	defer rows.Close() // always close to free up db con

	allNotes := make([]models.Note, 0)

	for rows.Next() {
		var n models.Note
		// scan cols. into struct fields
		err := rows.Scan(&n.ID, &n.Title, &n.Content, &n.CreatedAt, &n.Pinned, &n.BackgroundColor, &n.Tags, &n.Favorited, &n.Locked, &n.PrivacyLocked, &n.PrivacyHideTitle, &n.Revision)
		if err != nil {
			log.Println("Scan error:", err)
			http.Error(w, "Could not load notes", http.StatusInternalServerError)
			return
		}
		n.HTMLContent = template.HTML(mdToHTML(n.Content)) // convert it to HTML
		allNotes = append(allNotes, n)
	}
	if err := rows.Err(); err != nil {
		http.Error(w, "Could not load notes", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(allNotes)
}

func searchNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}

	queryText := r.URL.Query().Get("q")
	if len(queryText) > maxSearchBytes {
		http.Error(w, "Search text is too long", http.StatusBadRequest)
		return
	}
	scope := r.URL.Query().Get("scope")
	if scope == "" {
		scope = "all"
	}
	if scope != "all" && scope != "title" && scope != "content" {
		http.Error(w, "Invalid search scope", http.StatusBadRequest)
		return
	}

	conditions := []string{"user_id = ?", "deleted_at IS NULL", "archived_at IS NULL", "privacy_locked = 0"}
	args := []any{userIDFromRequest(r)}
	location, err := searchTimeZone(r)
	if err != nil {
		http.Error(w, "Invalid time zone", http.StatusBadRequest)
		return
	}

	fromDate, err := parseSearchDateInLocation(r.URL.Query().Get("from"), location)
	if err != nil {
		http.Error(w, "Invalid start date", http.StatusBadRequest)
		return
	}
	toDate, err := parseSearchDateInLocation(r.URL.Query().Get("to"), location)
	if err != nil {
		http.Error(w, "Invalid end date", http.StatusBadRequest)
		return
	}
	if !fromDate.IsZero() && !toDate.IsZero() && fromDate.After(toDate) {
		http.Error(w, "Start date must not be after end date", http.StatusBadRequest)
		return
	}
	if !fromDate.IsZero() {
		conditions = append(conditions, "created_at >= ?")
		args = append(args, fromDate)
	}
	if !toDate.IsZero() {
		conditions = append(conditions, "created_at < ?")
		args = append(args, toDate.AddDate(0, 0, 1))
	}

	if queryText != "" {
		matchCase := r.URL.Query().Get("match_case") == "true"
		matchExpression := func(column string) string {
			if matchCase {
				return "instr(" + column + ", ?) > 0"
			}
			return "instr(lower(" + column + "), lower(?)) > 0"
		}

		switch scope {
		case "title":
			conditions = append(conditions, matchExpression("title"))
			args = append(args, queryText)
		case "content":
			conditions = append(conditions, matchExpression("content"))
			args = append(args, queryText)
		default:
			conditions = append(conditions, "("+matchExpression("title")+" OR "+matchExpression("content")+")")
			args = append(args, queryText, queryText)
		}
	}

	query := "SELECT id, title, content, created_at, pinned, background_color, tags, favorited, locked, privacy_locked, privacy_hide_title, revision FROM notes WHERE " +
		strings.Join(conditions, " AND ") +
		" ORDER BY pinned DESC, created_at DESC"
	rows, err := db.DB.Query(query, args...)
	if err != nil {
		http.Error(w, "Search failed", http.StatusInternalServerError)
		return
	}
	defer rows.Close()

	matches := make([]models.Note, 0)
	for rows.Next() {
		var n models.Note
		if err := rows.Scan(&n.ID, &n.Title, &n.Content, &n.CreatedAt, &n.Pinned, &n.BackgroundColor, &n.Tags, &n.Favorited, &n.Locked, &n.PrivacyLocked, &n.PrivacyHideTitle, &n.Revision); err != nil {
			log.Println("Search scan error:", err)
			http.Error(w, "Search failed", http.StatusInternalServerError)
			return
		}
		n.HTMLContent = template.HTML(mdToHTML(n.Content))
		matches = append(matches, n)
	}
	if err := rows.Err(); err != nil {
		http.Error(w, "Search failed", http.StatusInternalServerError)
		return
	}

	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(matches)
}

func parseSearchDateInLocation(value string, location *time.Location) (time.Time, error) {
	if value == "" {
		return time.Time{}, nil
	}
	return time.ParseInLocation("2006-01-02", value, location)
}

func searchTimeZone(r *http.Request) (*time.Location, error) {
	value := r.URL.Query().Get("timezone")
	if value == "" {
		return time.Local, nil
	}
	if len(value) > 100 {
		return nil, errors.New("time zone is too long")
	}
	return time.LoadLocation(value)
}

func pinNoteHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost && r.Method != http.MethodPut {
		http.Error(w, "Use POST or PUT", http.StatusMethodNotAllowed)
		return
	}

	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}

	result, err := db.DB.Exec(
		"UPDATE notes SET pinned = CASE pinned WHEN 1 THEN 0 ELSE 1 END WHERE id = ? AND user_id = ? AND deleted_at IS NULL AND archived_at IS NULL",
		id, userIDFromRequest(r),
	)
	if err != nil {
		http.Error(w, "Could not change pin", http.StatusInternalServerError)
		return
	}
	rowsAffected, err := result.RowsAffected()
	if err != nil {
		http.Error(w, "Could not change pin", http.StatusInternalServerError)
		return
	}
	if rowsAffected == 0 {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}

func unpinAllNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost && r.Method != http.MethodPut {
		http.Error(w, "Use POST or PUT", http.StatusMethodNotAllowed)
		return
	}
	if _, err := db.DB.Exec(
		"UPDATE notes SET pinned = 0 WHERE user_id = ? AND deleted_at IS NULL AND archived_at IS NULL AND pinned = 1",
		userIDFromRequest(r),
	); err != nil {
		http.Error(w, "Could not unpin notes", http.StatusInternalServerError)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func previewNoteHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Use POST", http.StatusMethodNotAllowed)
		return
	}
	var input struct {
		Content string `json:"content"`
	}
	if err := decodeJSONBody(w, r, &input); err != nil {
		http.Error(w, "Invalid input", http.StatusBadRequest)
		return
	}
	if len(input.Content) > maxNoteBodyBytes {
		http.Error(w, "Note content is too long", http.StatusBadRequest)
		return
	}
	w.Header().Set("Content-Type", "application/json")
	w.Header().Set("Cache-Control", "no-store")
	json.NewEncoder(w).Encode(map[string]string{"html_content": mdToHTML(input.Content)})
}

func updateNoteHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPut && r.Method != http.MethodPost {
		http.Error(w, "Use PUT or POST", http.StatusMethodNotAllowed)
		return
	}

	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}

	var n struct {
		models.Note
		Revision *int64 `json:"revision"`
	}
	if err := decodeJSONBody(w, r, &n); err != nil {
		http.Error(w, "Invalid input", http.StatusBadRequest)
		return
	}
	if err := validateNoteText(n.Title, n.Content); err != nil {
		http.Error(w, err.Error(), http.StatusBadRequest)
		return
	}
	if !validRevision(w, n.Revision) {
		return
	}

	var tags any
	normalizedTags := n.Tags
	if n.Tags != nil {
		normalized, err := normalizeTags(n.Tags)
		if err != nil {
			http.Error(w, err.Error(), 400)
			return
		}
		tags = normalized
		normalizedTags = normalized
	}
	var revision int64
	err := db.DB.QueryRowContext(r.Context(),
		"UPDATE notes SET title = ?, content = ?, rendered_content = ?, tags = COALESCE(?, tags), revision = revision + 1 WHERE id = ? AND user_id = ? AND deleted_at IS NULL AND locked = 0 AND privacy_locked = 0 AND revision = ? RETURNING revision",
		n.Title,
		n.Content,
		mdToHTML(n.Content),
		tags,
		id,
		userIDFromRequest(r),
		*n.Revision,
	).Scan(&revision)
	if errors.Is(err, sql.ErrNoRows) {
		var title, content string
		var locked, private bool
		var currentTags models.Tags
		err = db.DB.QueryRowContext(r.Context(), "SELECT title,content,tags,locked,privacy_locked,revision FROM notes WHERE id=? AND user_id=? AND deleted_at IS NULL", id, userIDFromRequest(r)).Scan(&title, &content, &currentTags, &locked, &private, &revision)
		if errors.Is(err, sql.ErrNoRows) {
			http.Error(w, "Note not found", http.StatusNotFound)
			return
		}
		if err == nil && (locked || private) {
			http.Error(w, "Note is locked. Unlock it before editing.", http.StatusLocked)
			return
		}
		if err == nil {
			// A response may have been lost. Retrying an identical write is safe.
			sameTags := n.Tags == nil || slices.Equal(currentTags, normalizedTags)
			if title != n.Title || content != n.Content || !sameTags {
				http.Error(w, "This note changed in another window. Your edits have not replaced it.", http.StatusConflict)
				return
			}
		}
	}
	if err != nil {
		http.Error(w, "Update failed", http.StatusInternalServerError)
		return
	}
	writeRevision(w, revision)
	w.WriteHeader(http.StatusNoContent)
}

var allowedNoteColors = map[string]struct{}{
	"":         {},
	"mist":     {},
	"sage":     {},
	"peach":    {},
	"lavender": {},
	"butter":   {},
	"rose":     {},
}

func updateNoteColorHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPut && r.Method != http.MethodPost {
		http.Error(w, "Use PUT or POST", http.StatusMethodNotAllowed)
		return
	}
	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}
	var input struct {
		Color string `json:"color"`
	}
	if err := decodeJSONBody(w, r, &input); err != nil {
		http.Error(w, "Invalid input", http.StatusBadRequest)
		return
	}
	if _, ok := allowedNoteColors[input.Color]; !ok {
		http.Error(w, "Invalid note color", http.StatusBadRequest)
		return
	}
	result, err := db.DB.Exec(
		"UPDATE notes SET background_color = ? WHERE id = ? AND user_id = ? AND deleted_at IS NULL AND archived_at IS NULL AND locked = 0 AND privacy_locked = 0",
		input.Color,
		id,
		userIDFromRequest(r),
	)
	if err != nil {
		http.Error(w, "Could not update note color", http.StatusInternalServerError)
		return
	}
	rowsAffected, err := result.RowsAffected()
	if err != nil {
		http.Error(w, "Could not update note color", http.StatusInternalServerError)
		return
	}
	if rowsAffected == 0 {
		noteEditRejected(w, r, id)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func deleteNoteHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodDelete && r.Method != http.MethodPost {
		http.Error(w, "Use DELETE or POST", http.StatusMethodNotAllowed)
		return
	}
	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}
	result, err := db.DB.Exec(
		"UPDATE notes SET deleted_at = ? WHERE id = ? AND user_id = ? AND deleted_at IS NULL AND archived_at IS NULL",
		time.Now(),
		id,
		userIDFromRequest(r),
	)
	if err != nil {
		http.Error(w, "Delete failed", http.StatusInternalServerError)
		return
	}
	rowsAffected, err := result.RowsAffected()
	if err != nil {
		http.Error(w, "Delete failed", http.StatusInternalServerError)
		return
	}
	if rowsAffected == 0 {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func deleteAllNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Use POST", http.StatusMethodNotAllowed)
		return
	}
	if _, err := db.DB.Exec(
		"UPDATE notes SET deleted_at = ? WHERE user_id = ? AND deleted_at IS NULL AND archived_at IS NULL",
		time.Now(), userIDFromRequest(r),
	); err != nil {
		http.Error(w, "Delete failed", http.StatusInternalServerError)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func trashNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}

	rows, err := db.DB.Query(
		"SELECT id, title, content, created_at, deleted_at, tags, locked, privacy_locked, privacy_hide_title FROM notes WHERE user_id = ? AND deleted_at IS NOT NULL ORDER BY deleted_at DESC",
		userIDFromRequest(r),
	)
	if err != nil {
		http.Error(w, "Query error", http.StatusInternalServerError)
		return
	}
	defer rows.Close()

	trash := make([]models.Note, 0)
	for rows.Next() {
		var n models.Note
		if err := rows.Scan(&n.ID, &n.Title, &n.Content, &n.CreatedAt, &n.DeletedAt, &n.Tags, &n.Locked, &n.PrivacyLocked, &n.PrivacyHideTitle); err != nil {
			log.Println("Trash scan error:", err)
			http.Error(w, "Could not load trash", http.StatusInternalServerError)
			return
		}
		trash = append(trash, n)
	}
	if err := rows.Err(); err != nil {
		http.Error(w, "Query error", http.StatusInternalServerError)
		return
	}

	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(trash)
}

func restoreNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodPost {
		http.Error(w, "Use POST", http.StatusMethodNotAllowed)
		return
	}

	idValue := r.URL.Query().Get("id")
	if idValue == "" {
		http.Error(w, "ID is required", http.StatusBadRequest)
		return
	}

	query := "UPDATE notes SET deleted_at = NULL WHERE user_id = ? AND deleted_at IS NOT NULL"
	args := []any{userIDFromRequest(r)}
	if idValue != "all" {
		id, err := strconv.Atoi(idValue)
		if err != nil || id < 1 {
			http.Error(w, "Valid note ID required", http.StatusBadRequest)
			return
		}
		query += " AND id = ?"
		args = append(args, id)
	}

	result, err := db.DB.Exec(query, args...)
	if err != nil {
		http.Error(w, "Restore failed", http.StatusInternalServerError)
		return
	}
	rowsAffected, err := result.RowsAffected()
	if err != nil {
		http.Error(w, "Restore failed", http.StatusInternalServerError)
		return
	}
	if rowsAffected == 0 && idValue != "all" {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}

	w.WriteHeader(http.StatusNoContent)
}

func validateNoteText(title, content string) error {
	if strings.TrimSpace(title) == "" && strings.TrimSpace(content) == "" {
		return errors.New("a title or content is required")
	}
	return validateNoteSize(title, content)
}

func validateNoteSize(title, content string) error {
	if len(title) > maxNoteTitleBytes {
		return errors.New("note title is too long")
	}
	if len(content) > maxNoteBodyBytes {
		return errors.New("note content is too long")
	}
	return nil
}

func noteIDFromRequest(w http.ResponseWriter, r *http.Request) (int, bool) {
	id, err := strconv.Atoi(r.URL.Query().Get("id"))
	if err != nil || id < 1 {
		http.Error(w, "Valid note ID required", http.StatusBadRequest)
		return 0, false
	}
	return id, true
}

func emptyTrashHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodDelete && r.Method != http.MethodPost {
		http.Error(w, "Use DELETE or POST", http.StatusMethodNotAllowed)
		return
	}

	if _, err := db.DB.Exec("DELETE FROM notes WHERE user_id = ? AND deleted_at IS NOT NULL", userIDFromRequest(r)); err != nil {
		http.Error(w, "Could not empty trash", http.StatusInternalServerError)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}

func healthCheck(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet && r.Method != http.MethodHead {
		http.Error(w, "Use GET or HEAD", http.StatusMethodNotAllowed)
		return
	}

	ctx, cancel := context.WithTimeout(r.Context(), 2*time.Second)
	defer cancel()
	if err := db.DB.PingContext(ctx); err != nil {
		http.Error(w, "Database is unavailable", http.StatusServiceUnavailable)
		return
	}

	w.Header().Set("Content-Type", "text/plain; charset=utf-8")
	if r.Method == http.MethodHead {
		return
	}
	fmt.Fprint(w, "Backend is healthy and SQLite is connected.")
}
