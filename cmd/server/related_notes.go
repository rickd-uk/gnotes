package main

import (
	"database/sql"
	"encoding/json"
	"errors"
	"net/http"
	"slices"
	"sort"
	"strings"
	"unicode"
	"unicode/utf8"

	"gnotes/internal/db"
	"gnotes/internal/models"
)

const relatedStopWords = " about after again all also and any are because been before being between both but can could did does doing down " +
	"each few first for from had has have here how http https into its just last like made make many more most much new nor not now " +
	"off once one only other our out over own same see she should some than that the their them then there these they this those through " +
	"too under until use used very was way well were what when where which while who will with would you your "

type relatedNote struct {
	noteLinkTarget
	SharedTags  []string `json:"shared_tags,omitempty"`
	SharedWords []string `json:"shared_words,omitempty"`
}

func relatedWordSeparator(char rune) bool {
	return !unicode.IsLetter(char) && !unicode.IsMark(char)
}

func relatedKeywords(title, content string) []string {
	const maxWords = 16
	keywords := make([]string, 0, maxWords)
	seen := make(map[string]bool)
	for _, text := range []string{title, content} {
		for word := range strings.FieldsFuncSeq(text, relatedWordSeparator) {
			if size := utf8.RuneCountInString(word); size < 3 || size > 32 {
				continue
			}
			word = strings.ToLower(word)
			if seen[word] || strings.Contains(relatedStopWords, " "+word+" ") {
				continue
			}
			keywords = append(keywords, word)
			if len(keywords) == maxWords {
				return keywords
			}
			seen[word] = true
		}
	}
	return keywords
}

func relatedNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Use GET", http.StatusMethodNotAllowed)
		return
	}
	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}
	userID := userIDFromRequest(r)
	ctx := r.Context()
	const loadError = "Could not load related notes"
	const visible = "n.user_id = ? AND n.deleted_at IS NULL AND n.privacy_locked = 0"
	tx, err := db.DB.BeginTx(ctx, &sql.TxOptions{ReadOnly: true})
	if err != nil {
		http.Error(w, loadError, http.StatusInternalServerError)
		return
	}
	defer tx.Rollback()

	var title, content string
	var sourceTags models.Tags
	err = tx.QueryRowContext(ctx, `SELECT coalesce(n.title, ''), coalesce(n.content, ''), n.tags FROM notes n
		WHERE n.id = ? AND `+visible, id, userID).Scan(&title, &content, &sourceTags)
	if errors.Is(err, sql.ErrNoRows) {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}
	if err != nil {
		http.Error(w, loadError, http.StatusInternalServerError)
		return
	}

	const candidate = visible + " AND n.id <> ? AND n.archived_at IS NULL"
	words := relatedKeywords(title, content)
	// Tags and the trigram index identify candidates across the account. The
	// final word check excludes matches that only occur inside larger words.
	wordMatches := "SELECT id FROM notes WHERE 0"
	args := []any{userID, id, sourceTags}
	if len(words) != 0 {
		wordMatches = `SELECT n.id FROM notes_fts JOIN notes n ON n.id = notes_fts.rowid
			WHERE ` + candidate + ` AND notes_fts MATCH ?
			ORDER BY bm25(notes_fts, 2.0, 1.0), n.id DESC LIMIT 200`
		args = append(args, userID, id, `"`+strings.Join(words, `" OR "`)+`"`)
	}
	rows, err := tx.QueryContext(ctx, `WITH tag_matches AS (
			SELECT n.id FROM notes n, json_each(n.tags) AS tag
			WHERE `+candidate+` AND tag.value IN (SELECT value FROM json_each(?))
			GROUP BY n.id ORDER BY count(*) DESC, n.id DESC LIMIT 100
		), word_matches AS (`+wordMatches+`), matches AS (
			SELECT id FROM tag_matches UNION SELECT id FROM word_matches
		)
		SELECT n.id, coalesce(n.title, ''), coalesce(n.content, ''), n.tags
		FROM matches JOIN notes n ON n.id = matches.id ORDER BY n.id DESC`, args...)
	if err != nil {
		http.Error(w, loadError, http.StatusInternalServerError)
		return
	}
	defer rows.Close()

	related := make([]relatedNote, 0)
	sourceWords := make(map[string]bool, len(words))
	for _, word := range words {
		sourceWords[word] = true
	}
	for rows.Next() {
		var note relatedNote
		var text string
		var tags models.Tags
		if err := rows.Scan(&note.ID, &note.Title, &text, &tags); err != nil {
			http.Error(w, loadError, http.StatusInternalServerError)
			return
		}
		for _, tag := range sourceTags {
			if slices.Contains(tags, tag) {
				note.SharedTags = append(note.SharedTags, tag)
			}
		}
		matches := make(map[string]bool)
		if len(words) != 0 {
			for _, field := range []string{note.Title, text} {
				for word := range strings.FieldsFuncSeq(field, relatedWordSeparator) {
					word = strings.ToLower(word)
					if sourceWords[word] {
						matches[word] = true
					}
				}
			}
			for _, word := range words {
				if matches[word] {
					note.SharedWords = append(note.SharedWords, word)
				}
			}
		}
		if len(note.SharedTags)+len(note.SharedWords) != 0 {
			related = append(related, note)
		}
	}
	if rows.Err() != nil {
		http.Error(w, loadError, http.StatusInternalServerError)
		return
	}
	sort.SliceStable(related, func(left, right int) bool {
		if a, b := len(related[left].SharedTags), len(related[right].SharedTags); a != b {
			return a > b
		}
		return len(related[left].SharedWords) > len(related[right].SharedWords)
	})
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "application/json")
	_ = json.NewEncoder(w).Encode(related[:min(12, len(related))])
}
