package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"reflect"
	"testing"
	"time"
)

func TestRelatedNotesRankingAndVisibility(t *testing.T) {
	_, _, login, _ := recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, `INSERT INTO notes (id,user_id,title,content,tags,created_at,archived_at,deleted_at,privacy_locked)
		VALUES (1,1,'Quartz','orchard', '["field","weekend"]',?,NULL,NULL,0),
		       (2,1,'Shared tags','unrelated','["field","weekend"]',?,NULL,NULL,0),
		       (3,1,'One tag','orchard','["field"]',?,NULL,NULL,0),
		       (4,1,'Word matches','QUARTZ orchard','[]',?,NULL,NULL,0),
		       (5,1,'Substring','quartzite orchards','[]',?,NULL,NULL,0),
		       (6,2,'Another account','quartz orchard','["field","weekend"]',?,NULL,NULL,0),
		       (7,1,'Private','quartz orchard','["field","weekend"]',?,NULL,NULL,1),
		       (8,1,'Archived','quartz orchard','["field","weekend"]',?,?,NULL,0),
		       (9,1,'Trash','quartz orchard','["field","weekend"]',?,NULL,?,0),
		       (10,1,'The','and only','[]',?,NULL,NULL,0),
		       (11,1,'The','and only','["field"]',?,NULL,NULL,0)`,
		now, now, now, now, now, now, now, now, now, now, now, now, now)
	call := func(query string) *httptest.ResponseRecorder {
		req := httptest.NewRequest(http.MethodGet, "/api/notes/related?id="+query, nil)
		req.AddCookie(login.cookie)
		rec := httptest.NewRecorder()
		protect(relatedNotesHandler, false)(rec, req)
		return rec
	}
	rec := call("1")
	var got []relatedNote
	want := []relatedNote{
		{noteLinkTarget{2, "Shared tags"}, []string{"field", "weekend"}, nil},
		{noteLinkTarget{3, "One tag"}, []string{"field"}, []string{"orchard"}},
		{noteLinkTarget{11, "The"}, []string{"field"}, nil},
		{noteLinkTarget{4, "Word matches"}, nil, []string{"quartz", "orchard"}},
	}
	if err := json.Unmarshal(rec.Body.Bytes(), &got); rec.Code != 200 || rec.Header().Get("Cache-Control") != "no-store" || err != nil || !reflect.DeepEqual(got, want) {
		t.Fatalf("related notes = %d %s, want %+v", rec.Code, rec.Body, want)
	}
	for _, id := range []string{"6", "7", "9", "999"} {
		if rec := call(id); rec.Code != 404 {
			t.Errorf("inaccessible source %s = %d: %s", id, rec.Code, rec.Body)
		}
	}
	if rec := call("10"); rec.Code != 200 || rec.Body.String() != "[]\n" {
		t.Fatalf("unmatched note = %d: %s", rec.Code, rec.Body)
	}
	if rec := call("11"); rec.Code != 200 || json.Unmarshal(rec.Body.Bytes(), &got) != nil || len(got) != 3 || got[0].ID != 3 {
		t.Fatalf("tag-only source = %d: %s", rec.Code, rec.Body)
	}
}

func TestRelatedNotesBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, `INSERT INTO notes (id,user_id,title,content,tags,created_at)
		VALUES (1,1,'Quartz journal','Field record','["field"]',?),
		       (2,1,'Earlier & <survey>','Quartz specimens','["field"]',?),
		       (3,1,'Pointer','[Read it](/?note=1)','[]',?)`, now, now.Add(-48*time.Hour), now.Add(-time.Hour))
	mustRecoveryExec(t, `WITH RECURSIVE filler(i) AS (SELECT 1 UNION ALL SELECT i+1 FROM filler WHERE i < 55)
		INSERT INTO notes (user_id,title,content,created_at) SELECT 1,'Filler','unrelated',? FROM filler`, now.Add(-24*time.Hour))
	mux := vimBrowserMux()
	mux.HandleFunc("/api/notes/related", protect(relatedNotesHandler, false))
	mux.HandleFunc("/api/notes/backlinks", protect(noteBacklinksHandler, false))
	mux.HandleFunc("/api/notes/get", protect(getNoteHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 360)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-1') && !loadedNotes.has(2)`)
	browser.script(`
		document.querySelector('#note-1 .note-actions-toggle').click();
		document.querySelector('#note-1 button[aria-label="Show notes linking here"]').click();
	`)
	browser.wait(`document.querySelector('#note-backlinks-list button[data-note-id="3"]')?.textContent === 'Pointer'`)
	browser.script(`
		document.getElementById('note-backlinks-close').click();
		[...document.querySelectorAll('#note-1 .note-history-action')].find(button => button.textContent === 'Related notes…').click();
	`)
	browser.wait(`document.getElementById('note-backlinks-title').textContent === 'Related notes' &&
		document.querySelector('#note-backlinks-list button[data-note-id="2"]')?.textContent === 'Earlier & <survey>#field · quartz'`)
	browser.script(`document.querySelector('#note-backlinks-list button[data-note-id="2"]').click();`)
	browser.wait(`editingNoteId === 2 && currentEdit(2).content === 'Quartz specimens'`)
}
