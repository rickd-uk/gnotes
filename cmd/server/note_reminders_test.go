package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"strings"
	"testing"
	"time"
)

func TestNoteRemindersRespectAccountAndVisibility(t *testing.T) {
	_, _, login, _ := recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, `INSERT INTO notes (id,user_id,title,content,created_at,archived_at,deleted_at,privacy_locked,revisit_date)
		VALUES (1,1,'Visible','text',?,NULL,NULL,0,''),
		       (2,1,'Archived','text',?,?,NULL,0,'2026-12-27'),
		       (3,1,'Deleted','text',?,NULL,?,0,'2026-12-27'),
		       (4,1,'Private','text',?,NULL,NULL,1,'2026-12-27'),
		       (5,2,'Other account','text',?,NULL,NULL,0,'2026-12-27')`,
		now, now, now, now, now, now, now)
	mux := http.NewServeMux()
	registerNoteReminderRoutes(mux)
	call := func(method, query, body string, csrf bool) *httptest.ResponseRecorder {
		r := httptest.NewRequest(method, "/api/notes/reminders"+query, strings.NewReader(body))
		r.AddCookie(login.cookie)
		r.Header.Set("Content-Type", "application/json")
		if csrf {
			r.Header.Set("X-CSRF-Token", login.csrf)
		}
		w := httptest.NewRecorder()
		mux.ServeHTTP(w, r)
		return w
	}
	const date = `{"revisit_date":"2028-02-29"}`
	for _, tc := range []struct {
		query, body string
		csrf        bool
		want        int
	}{
		{"?id=1", date, false, 403},
		{"?id=1", `{"revisit_date":"2027-02-29"}`, true, 400},
		{"?id=1", `{}`, true, 400},
		{"?id=2", date, true, 404},
		{"?id=3", date, true, 404},
		{"?id=4", date, true, 404},
		{"?id=5", date, true, 404},
		{"?id=1", date, true, 204},
	} {
		if got := call(http.MethodPut, tc.query, tc.body, tc.csrf); got.Code != tc.want {
			t.Fatalf("PUT %s = %d, want %d: %s", tc.query, got.Code, tc.want, got.Body)
		}
	}
	got := call(http.MethodGet, "", "", false)
	var rows []noteReminder
	if err := json.Unmarshal(got.Body.Bytes(), &rows); got.Code != 200 || got.Header().Get("Cache-Control") != "no-store" ||
		err != nil || len(rows) != 1 || rows[0] != (noteReminder{ID: 1, Title: "Visible", RevisitDate: "2028-02-29"}) {
		t.Fatalf("unexpected reminders: %d %s", got.Code, got.Body)
	}
	if got := call(http.MethodPut, "?id=1", `{"revisit_date":""}`, true); got.Code != 204 {
		t.Fatalf("clear = %d: %s", got.Code, got.Body)
	}
	if got := call(http.MethodGet, "", "", false); strings.TrimSpace(got.Body.String()) != "[]" {
		t.Fatalf("reminders after clear: %s", got.Body)
	}
}

func TestNoteRemindersBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	mustRecoveryExec(t, "INSERT INTO notes (id,user_id,title,content,created_at) VALUES (1,1,'Revisit this','Original text',?)", time.Now().UTC())
	mux := vimBrowserMux()
	registerNoteReminderRoutes(mux)
	mux.HandleFunc("/api/notes/get", protect(getNoteHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 360)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-1')`)
	browser.script(`
		document.querySelector('#note-1 .note-actions-toggle').click();
		[...document.querySelectorAll('#note-1 .note-history-action')].find(button => button.textContent === 'Reminder…').click();
	`)
	browser.wait(`!document.getElementById('reminder-form').hidden`)
	browser.script(`document.getElementById('reminder-date').value = formatLocalDateKey(new Date()); document.getElementById('reminder-form').requestSubmit();`)
	browser.wait(`!document.getElementById('reminders-dialog').open && document.getElementById('reminders-open').textContent.includes('1 due')`)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('app-shell').hidden && document.getElementById('reminders-open').textContent.includes('1 due')`)
	browser.script(`document.getElementById('reminders-open').click();`)
	browser.wait(`document.querySelector('#reminders-list h3')?.textContent === 'Due'`)
	browser.script(`document.querySelector('.reminder-row button[aria-label]').click(); document.getElementById('reminder-snooze').click();`)
	browser.wait(`document.querySelector('#reminders-list h3')?.textContent === 'Upcoming' &&
		document.querySelector('#reminders-list time')?.dateTime === new Date(Date.parse(formatLocalDateKey(new Date())) + 86400000).toISOString().slice(0, 10) &&
		document.getElementById('reminders-open').textContent === 'Reminders'`)
	browser.script(`document.querySelector('.reminder-note').click();`)
	browser.wait(`editingNoteId === 1 && currentEdit(1).content === 'Original text'`)
	browser.script(`document.getElementById('reminders-open').click();`)
	browser.wait(`document.querySelector('#reminders-list h3')?.textContent === 'Upcoming'`)
	browser.script(`document.querySelector('.reminder-row button[aria-label]').click(); document.getElementById('reminder-clear').click();`)
	browser.wait(`document.getElementById('reminders-status').textContent.startsWith('No reminders.')`)
}
