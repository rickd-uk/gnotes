package main

import (
	"database/sql"
	"encoding/json"
	"errors"
	"net/http"
	"strconv"

	"gnotes/internal/db"
)

type noteHistoryEntry struct {
	Revision int64  `json:"revision"`
	SavedAt  string `json:"saved_at,omitempty"`
}

type noteHistoryText struct {
	Title   string `json:"title"`
	Content string `json:"content"`
}

func noteHistoryHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Use GET", http.StatusMethodNotAllowed)
		return
	}
	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}
	query := r.URL.Query()
	var requested, before int64
	for _, parameter := range []struct {
		name  string
		value *int64
	}{{"version", &requested}, {"before", &before}} {
		if query.Has(parameter.name) {
			value, err := strconv.ParseInt(query.Get(parameter.name), 10, 64)
			if err != nil || value < 0 {
				http.Error(w, "Invalid history revision", http.StatusBadRequest)
				return
			}
			*parameter.value = value
		}
	}

	w.Header().Set("Cache-Control", "no-store")
	ctx := r.Context()
	tx, err := db.DB.BeginTx(ctx, &sql.TxOptions{ReadOnly: true})
	if err != nil {
		http.Error(w, "Could not read note history", http.StatusInternalServerError)
		return
	}
	defer tx.Rollback()

	var response struct {
		Revision int64              `json:"revision"`
		Locked   bool               `json:"locked"`
		Current  *noteHistoryText   `json:"current,omitempty"`
		Version  *noteHistoryText   `json:"version,omitempty"`
		Entries  []noteHistoryEntry `json:"entries,omitempty"`
		More     bool               `json:"more,omitempty"`
	}
	var private bool
	err = tx.QueryRowContext(ctx, `SELECT revision, locked, privacy_locked FROM notes
		WHERE id = ? AND user_id = ? AND deleted_at IS NULL`, id, userIDFromRequest(r)).
		Scan(&response.Revision, &response.Locked, &private)
	if errors.Is(err, sql.ErrNoRows) || private {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}
	if err != nil {
		http.Error(w, "Could not read note history", http.StatusInternalServerError)
		return
	}

	if query.Has("version") {
		response.Current = &noteHistoryText{}
		response.Version = &noteHistoryText{}
		err = tx.QueryRowContext(ctx, "SELECT coalesce(title,''), coalesce(content,'') FROM notes WHERE id = ?", id).
			Scan(&response.Current.Title, &response.Current.Content)
		if err == nil {
			err = tx.QueryRowContext(ctx, "SELECT title, content FROM note_history WHERE note_id = ? AND revision = ?", id, requested).
				Scan(&response.Version.Title, &response.Version.Content)
		}
		if errors.Is(err, sql.ErrNoRows) {
			http.Error(w, "Version not found", http.StatusNotFound)
			return
		}
	} else {
		const pageSize = 30
		var rows *sql.Rows
		rows, err = tx.QueryContext(ctx, `SELECT revision, coalesce(saved_at,'') FROM note_history
			WHERE note_id = ? AND (? = 0 OR revision < ?)
			ORDER BY revision DESC LIMIT ?`, id, query.Has("before"), before, pageSize+1)
		if err == nil {
			defer rows.Close()
			for rows.Next() {
				var entry noteHistoryEntry
				if err = rows.Scan(&entry.Revision, &entry.SavedAt); err != nil {
					break
				}
				response.Entries = append(response.Entries, entry)
			}
			if err == nil {
				err = rows.Err()
			}
			if len(response.Entries) > pageSize {
				response.Entries = response.Entries[:pageSize]
				response.More = true
			}
		}
	}
	if err != nil {
		http.Error(w, "Could not read note history", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(response)
}
