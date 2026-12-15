package main

import (
	"encoding/json"
	"net/http"
	"sort"
	"strconv"
	"strings"

	"github.com/yuin/goldmark/ast"
	taskast "github.com/yuin/goldmark/extension/ast"
	"github.com/yuin/goldmark/text"

	"gnotes/internal/db"
)

type todoLine struct {
	Index  int    `json:"index"`
	Source string `json:"source"`
}

type todoNote struct {
	ID       int        `json:"id"`
	Title    string     `json:"title"`
	Revision int64      `json:"revision"`
	Locked   bool       `json:"locked"`
	Tasks    []todoLine `json:"tasks"`
}

type todoPage struct {
	Notes     []todoNote `json:"notes"`
	NextAfter int        `json:"next_after,omitempty"`
}

func markdownTaskLines(markdown string) []todoLine {
	// Goldmark provides the real task marker position, including within nested
	// lists and quotes. Raw source retains formatting when a client edits it.
	source := []byte(markdown)
	starts := []int{0}
	for index := 0; index < len(source); index++ {
		switch source[index] {
		case '\r':
			if index+1 < len(source) && source[index+1] == '\n' {
				index++
			}
			starts = append(starts, index+1)
		case '\n':
			starts = append(starts, index+1)
		}
	}
	starts = append(starts, len(source)+1)

	var tasks []todoLine
	document := markdownRenderer.Parser().Parse(text.NewReader(source))
	ast.Walk(document, func(node ast.Node, entering bool) (ast.WalkStatus, error) {
		if entering && node.Kind() == taskast.KindTaskCheckBox {
			segments := node.Parent().Lines()
			if segments.Len() != 0 {
				segment := segments.At(0)
				if segment.Start+2 < len(source) && source[segment.Start] == '[' {
					index := sort.SearchInts(starts, segment.Start+1) - 1
					end := min(starts[index+1], len(source))
					tasks = append(tasks, todoLine{index, strings.TrimRight(markdown[starts[index]:end], "\r\n")})
				}
			}
		}
		return ast.WalkContinue, nil
	})
	return tasks
}

func listTodoNotesHandler(w http.ResponseWriter, r *http.Request) {
	if r.Method != http.MethodGet {
		http.Error(w, "Method not allowed", http.StatusMethodNotAllowed)
		return
	}
	var id, after int
	for _, item := range []struct {
		name string
		dest *int
	}{{"id", &id}, {"after", &after}} {
		if value := r.URL.Query().Get(item.name); value != "" {
			number, err := strconv.Atoi(value)
			if err != nil || number <= 0 {
				http.Error(w, "Invalid note ID", http.StatusBadRequest)
				return
			}
			*item.dest = number
		}
	}
	const pageSize = 24
	query := `SELECT id,title,content,revision,locked FROM notes
		WHERE user_id=? AND id>? AND archived_at IS NULL AND deleted_at IS NULL AND privacy_locked=0
		  AND (instr(content,'[ ]') > 0 OR instr(content,'[x]') > 0 OR instr(content,'[X]') > 0)`
	args := []any{userIDFromRequest(r), after}
	if id != 0 {
		query += " AND id=?"
		args = append(args, id)
	}
	rows, err := db.DB.QueryContext(r.Context(), query+" ORDER BY id LIMIT ?", append(args, pageSize+1)...)
	if err != nil {
		http.Error(w, "Could not load to-dos", http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	page := todoPage{Notes: make([]todoNote, 0)}
	count, lastID := 0, 0
	for rows.Next() {
		if count == pageSize {
			page.NextAfter = lastID
			break
		}
		var note todoNote
		var markdown string
		if err := rows.Scan(&note.ID, &note.Title, &markdown, &note.Revision, &note.Locked); err != nil {
			http.Error(w, "Could not load to-dos", http.StatusInternalServerError)
			return
		}
		count++
		lastID = note.ID
		note.Tasks = markdownTaskLines(markdown)
		if len(note.Tasks) > 0 {
			page.Notes = append(page.Notes, note)
		}
	}
	if rows.Err() != nil {
		http.Error(w, "Could not load to-dos", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(page)
}
