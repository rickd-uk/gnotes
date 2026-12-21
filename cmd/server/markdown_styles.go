package main

import (
	"encoding/json"
	"net/http"
	"strings"

	"gnotes/internal/db"
	"gnotes/internal/models"
)

const markdownStylesPath = "/api/markdown-styles"
const maxMarkdownCSSBytes = 8 * 1024
const maxMarkdownTagStyles = 32

type markdownStyle struct {
	Tag string `json:"tag"`
	CSS string `json:"css"`
}

func registerMarkdownStylesRoute(mux *http.ServeMux) {
	mux.HandleFunc(markdownStylesPath, func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("Cache-Control", "no-store")
		protect(markdownStylesHandler, r.Method != http.MethodGet)(w, r)
	})
}

func markdownStylesHandler(w http.ResponseWriter, r *http.Request) {
	userID := userIDFromRequest(r)
	ctx := r.Context()
	switch r.Method {
	case http.MethodGet:
		rows, err := db.DB.QueryContext(ctx, `SELECT tag, css FROM markdown_styles WHERE user_id = ? ORDER BY tag`, userID)
		if err != nil {
			http.Error(w, "Could not load Markdown styles", 500)
			return
		}
		defer rows.Close()
		styles := []markdownStyle{}
		for rows.Next() {
			var style markdownStyle
			if err := rows.Scan(&style.Tag, &style.CSS); err != nil {
				http.Error(w, "Could not load Markdown styles", 500)
				return
			}
			styles = append(styles, style)
		}
		if rows.Err() != nil {
			http.Error(w, "Could not load Markdown styles", 500)
			return
		}
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(map[string]any{"styles": styles})
	case http.MethodPut:
		var input struct {
			Tag *string `json:"tag"`
			CSS *string `json:"css"`
		}
		r.Body = http.MaxBytesReader(w, r.Body, 64*1024)
		if decodeJSONBody(w, r, &input) != nil || input.Tag == nil || input.CSS == nil {
			http.Error(w, "Supply a tag and CSS", 400)
			return
		}
		style := markdownStyle{Tag: *input.Tag, CSS: strings.TrimSpace(*input.CSS)}
		if len(style.CSS) > maxMarkdownCSSBytes {
			http.Error(w, "Use up to 8 KiB of CSS per style", 400)
			return
		}
		if style.Tag != "" {
			tags, err := normalizeTags(models.Tags{style.Tag})
			if err != nil {
				http.Error(w, err.Error(), 400)
				return
			}
			style.Tag = tags[0]
		}
		if style.CSS == "" {
			if _, err := db.DB.ExecContext(ctx, `DELETE FROM markdown_styles WHERE user_id = ? AND tag = ?`, userID, style.Tag); err != nil {
				http.Error(w, "Could not clear Markdown style", 500)
				return
			}
		} else {
			result, err := db.DB.ExecContext(ctx, `INSERT INTO markdown_styles (user_id, tag, css)
				SELECT ?, ?, ? WHERE ? = '' OR EXISTS (SELECT 1 FROM markdown_styles WHERE user_id = ? AND tag = ?)
					OR (SELECT COUNT(*) FROM markdown_styles WHERE user_id = ? AND tag <> '') < ?
				ON CONFLICT (user_id, tag) DO UPDATE SET css = excluded.css`,
				userID, style.Tag, style.CSS, style.Tag, userID, style.Tag, userID, maxMarkdownTagStyles)
			if err != nil {
				http.Error(w, "Could not save Markdown style", 500)
				return
			}
			if count, _ := result.RowsAffected(); count == 0 {
				http.Error(w, "Use up to 32 Markdown tag styles", http.StatusBadRequest)
				return
			}
		}
		w.Header().Set("Content-Type", "application/json")
		json.NewEncoder(w).Encode(style)
	default:
		w.Header().Set("Allow", "GET, PUT")
		http.Error(w, "Use GET or PUT", http.StatusMethodNotAllowed)
	}
}
