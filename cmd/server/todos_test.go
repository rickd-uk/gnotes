package main

import (
	"context"
	"encoding/json"
	"fmt"
	"net/http"
	"net/http/httptest"
	"path/filepath"
	"reflect"
	"strings"
	"testing"
	"time"

	"gnotes/internal/db"
)

func TestMarkdownTaskLines(t *testing.T) {
	markdown := "見出し\r\n\r\n- [ ] **first**\r\n  - [x] nested\r\n\r\n> 1. [X] quoted\r\n\r\n~~~text\r\n- [ ] ignored\r\n~~~\r\n\r\n    - [ ] indented code\r\n"
	want := []todoLine{{2, "- [ ] **first**"}, {3, "  - [x] nested"}, {5, "> 1. [X] quoted"}}
	if got := markdownTaskLines(markdown); !reflect.DeepEqual(got, want) {
		t.Fatalf("task lines = %v, want %v", got, want)
	}
}

func TestTodoNotesRespectAccountAndPrivacy(t *testing.T) {
	db.InitDB(filepath.Join(t.TempDir(), "todos.db"))
	t.Cleanup(func() { db.DB.Close() })
	owner := insertPageTestUser(t, "tasks")
	other := insertPageTestUser(t, "other-tasks")
	now := time.Now()
	for _, row := range []struct {
		owner             int
		title, content    string
		archived, deleted any
		private, readOnly bool
	}{
		{owner, "Visible", "- [ ] bring tea", nil, nil, false, true},
		{owner, "Private", "- [ ] hidden", nil, nil, true, false},
		{owner, "Archived", "- [ ] archived", now, nil, false, false},
		{owner, "Recycled", "- [ ] recycled", nil, now, false, false},
		{owner, "Code", "```\n- [ ] example\n```", nil, nil, false, false},
		{other, "Other account", "- [ ] someone else's", nil, nil, false, false},
	} {
		if _, err := db.DB.Exec(`INSERT INTO notes
			(user_id,title,content,created_at,archived_at,deleted_at,privacy_locked,locked)
			VALUES (?,?,?,?,?,?,?,?)`, row.owner, row.title, row.content, now, row.archived, row.deleted, row.private, row.readOnly); err != nil {
			t.Fatal(err)
		}
	}

	req := httptest.NewRequest(http.MethodGet, "/api/notes/todos", nil)
	req = req.WithContext(context.WithValue(req.Context(), authContextKey{}, authSession{UserID: owner, Username: "tasks"}))
	rec := httptest.NewRecorder()
	listTodoNotesHandler(rec, req)
	if rec.Code != http.StatusOK || rec.Header().Get("Cache-Control") != "no-store" {
		t.Fatalf("response = %d, cache control = %q", rec.Code, rec.Header().Get("Cache-Control"))
	}
	var result todoPage
	if err := json.Unmarshal(rec.Body.Bytes(), &result); err != nil {
		t.Fatal(err)
	}
	if len(result.Notes) != 1 || result.Notes[0].Title != "Visible" || !result.Notes[0].Locked ||
		!reflect.DeepEqual(result.Notes[0].Tasks, []todoLine{{0, "- [ ] bring tea"}}) {
		t.Fatalf("unexpected task notes: %+v", result)
	}
}

func TestTodoPageContinuesPastNonTaskCandidates(t *testing.T) {
	db.InitDB(filepath.Join(t.TempDir(), "todo-pages.db"))
	t.Cleanup(func() { db.DB.Close() })
	userID := insertPageTestUser(t, "task-pages")
	now := time.Now()
	for range 24 {
		if _, err := db.DB.Exec("INSERT INTO notes (user_id,title,content,created_at) VALUES (?,'Code',?,?)",
			userID, "```\n- [ ] example\n```", now); err != nil {
			t.Fatal(err)
		}
	}
	result, err := db.DB.Exec("INSERT INTO notes (user_id,title,content,created_at) VALUES (?,'Last',?,?)",
		userID, "Background never sent\n\n- [ ] Visible task", now)
	if err != nil {
		t.Fatal(err)
	}
	id, err := result.LastInsertId()
	if err != nil {
		t.Fatal(err)
	}
	request := func(query string) todoPage {
		t.Helper()
		req := httptest.NewRequest(http.MethodGet, "/api/notes/todos"+query, nil)
		req = req.WithContext(context.WithValue(req.Context(), authContextKey{}, authSession{UserID: userID}))
		rec := httptest.NewRecorder()
		listTodoNotesHandler(rec, req)
		if rec.Code != http.StatusOK {
			t.Fatalf("status = %d: %s", rec.Code, rec.Body.String())
		}
		if strings.Contains(rec.Body.String(), "Background never sent") {
			t.Fatal("task summary included unrelated note text")
		}
		var page todoPage
		if err := json.Unmarshal(rec.Body.Bytes(), &page); err != nil {
			t.Fatal(err)
		}
		return page
	}
	page := request("")
	if len(page.Notes) != 0 || page.NextAfter == 0 {
		t.Fatalf("unexpected first page: %+v", page)
	}
	for _, query := range []string{fmt.Sprintf("?after=%d", page.NextAfter), fmt.Sprintf("?id=%d", id)} {
		next := request(query)
		if len(next.Notes) != 1 || int64(next.Notes[0].ID) != id || next.NextAfter != 0 {
			t.Fatalf("unexpected page for %s: %+v", query, next)
		}
	}
}
