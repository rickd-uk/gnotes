package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"

	"gnotes/internal/db"
)

func TestNoteHistory(t *testing.T) {
	_, _, login, _ := recoveryFixture(t)
	mustRecoveryExec(t, "INSERT INTO notes(id,user_id,title,content) VALUES (10,1,'Original','a')")
	mux := http.NewServeMux()
	mux.HandleFunc("/api/notes/history", protect(noteHistoryHandler, false))
	mux.HandleFunc("/api/notes/update", protect(updateNoteHandler, true))
	const path = "/api/notes/history?id=10"

	read := func(suffix string) *httptest.ResponseRecorder {
		t.Helper()
		return authenticatedRequest(t, mux.ServeHTTP, http.MethodGet, path+suffix, "", login, false)
	}
	write := func(body string, status int) {
		t.Helper()
		got := authenticatedRequest(t, mux.ServeHTTP, http.MethodPut, "/api/notes/update?id=10", body, login, true)
		if got.Code != status {
			t.Fatalf("update returned %d, want %d: %s", got.Code, status, got.Body)
		}
	}
	type historyPage struct {
		Revision int64              `json:"revision"`
		Entries  []noteHistoryEntry `json:"entries"`
		Current  noteHistoryText    `json:"current"`
		Version  noteHistoryText    `json:"version"`
		More     bool               `json:"more"`
	}
	decode := func(suffix string) historyPage {
		t.Helper()
		response := read(suffix)
		var data historyPage
		if err := json.Unmarshal(response.Body.Bytes(), &data); err != nil || response.Code != http.StatusOK ||
			response.Header().Get("Cache-Control") != "no-store" {
			t.Fatalf("history returned %d: %s", response.Code, response.Body)
		}
		return data
	}
	if data := decode(""); len(data.Entries) != 0 {
		t.Fatalf("new note recorded history before any edits: %+v", data)
	}

	write(`{"title":"Updated","content":"b","revision":0}`, http.StatusNoContent)
	write(`{"title":"Updated","content":"b","revision":0}`, http.StatusNoContent)
	write(`{"title":"Updated","content":"b","revision":1}`, http.StatusNoContent)
	data := decode("")
	if len(data.Entries) != 2 || data.Revision != 2 ||
		data.Entries[0].Revision != 1 || data.Entries[0].SavedAt == "" ||
		data.Entries[1] != (noteHistoryEntry{Revision: 0}) {
		t.Fatalf("unexpected recorded revisions: %+v", data)
	}
	data = decode("&version=0")
	if data.Version != (noteHistoryText{Title: "Original", Content: "a"}) ||
		data.Current != (noteHistoryText{Title: "Updated", Content: "b"}) {
		t.Fatalf("unexpected version comparison: %+v", data)
	}
	write(`{"title":"Original","content":"a","revision":1}`, http.StatusConflict)
	write(`{"title":"Original","content":"a","revision":2}`, http.StatusNoContent)
	if data := decode("&version=1"); data.Current.Content != "a" || data.Version.Content != "b" {
		t.Fatalf("restore lost the replaced version: %+v", data)
	}

	// Maintenance writes use the text-revision trigger rather than incrementing
	// the revision in the SQL statement.
	for range 31 {
		mustRecoveryExec(t, "UPDATE notes SET content=content || '!' WHERE id=10")
	}
	page := decode("")
	if len(page.Entries) != 30 || !page.More || page.Entries[0].Revision != 34 {
		t.Fatalf("unexpected first history page: %+v", page)
	}
	page = decode("&before=5")
	if len(page.Entries) != 4 || page.More || page.Entries[0].Revision != 4 || page.Entries[3].Revision != 0 {
		t.Fatalf("unexpected older history page: %+v", page)
	}

	other := httptest.NewRecorder()
	noteHistoryHandler(other, tagsTestRequest(http.MethodGet, path+"&version=0", nil, 2))
	if other.Code != http.StatusNotFound {
		t.Fatalf("cross-account history returned %d", other.Code)
	}
	mustRecoveryExec(t, "UPDATE notes SET privacy_locked=1 WHERE id=10")
	if got := read("&version=0"); got.Code != http.StatusNotFound {
		t.Fatalf("private history returned %d", got.Code)
	}
	mustRecoveryExec(t, "UPDATE notes SET privacy_locked=0, deleted_at=CURRENT_TIMESTAMP WHERE id=10")
	if got := read(""); got.Code != http.StatusNotFound {
		t.Fatalf("trashed note history returned %d", got.Code)
	}
	mustRecoveryExec(t, "DELETE FROM notes WHERE id=10")
	var count int
	if err := db.DB.QueryRow("SELECT count(*) FROM note_history WHERE note_id=10").Scan(&count); err != nil || count != 0 {
		t.Fatalf("history remained after permanent deletion: count=%d, err=%v", count, err)
	}
}

func TestNoteHistoryBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	mustRecoveryExec(t, "INSERT INTO notes(id,user_id,title,content,created_at) VALUES (10,1,'History browser','First line',CURRENT_TIMESTAMP)")
	mustRecoveryExec(t, "UPDATE notes SET content=? WHERE id=10", "First line\n<em>Added line</em>")
	mux := vimBrowserMux()
	mux.HandleFunc("/api/notes/history", protect(noteHistoryHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)

	browser := newRecoveryBrowser(t)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`loadedNotes.has(10) && !notesLoading`)
	browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride",
		"params": map[string]any{"width": 1280, "height": 900, "deviceScaleFactor": 1, "mobile": false}})
	browser.script(`
		quickActions = ['delete', 'favorite', 'archive'];
		refreshQuickActions();
		applyEditorMode(true);
		openNoteEditor(10);
		const footer = document.querySelector('#note-10 .editor-footer');
		if (footer.querySelector('.note-history-action').getClientRects().length) throw new Error('History visible in editor footer');
		const quick = footer.querySelector('.note-quick-actions button').getBoundingClientRect();
		const tool = [...footer.querySelectorAll('.note-safe-actions button')].find(button => button.getClientRects().length).getBoundingClientRect();
		if (Math.abs(quick.top + quick.height / 2 - tool.top - tool.height / 2) > 1) throw new Error('Editor toolbar icons are misaligned');
		if (footer.querySelector('.customize-note-buttons').getClientRects().length) throw new Error('Customize visible in editor footer');
		updateNote(10);
	`)
	browser.wait(`editingNoteId === null && !notesLoading`)
	browser.script(`applyQuickActions([])`)
	for _, viewportWidth := range []int{1280, 320} {
		browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride",
			"params": map[string]any{"width": viewportWidth, "height": 900, "deviceScaleFactor": 1, "mobile": false}})
		browser.script(`
			const toggle = document.querySelector('#note-10 .note-actions-toggle');
			toggle.click();
			const menu = document.querySelector('#note-10 .note-tools');
			const rect = menu.getBoundingClientRect();
			if (rect.left < 7 || rect.right > innerWidth - 7) throw new Error('Note menu overflows viewport');
			const icons = [...menu.querySelectorAll('.note-action')].filter(button => button.getClientRects().length);
			if (icons.length !== 9 || rect.width > 290) throw new Error('Note menu: ' + icons.length + ' icons in ' + rect.width + 'px at viewport ' + innerWidth);
			const seen = [];
			for (const button of icons) {
				const bounds = button.getBoundingClientRect();
				if (bounds.width !== bounds.height || bounds.left < rect.left || bounds.right > rect.right || getComputedStyle(button).borderRadius !== '50%') throw new Error('Note tool must be circular and inside the menu');
				for (const other of seen) {
					if (Math.max(bounds.left-other.right, other.left-bounds.right, bounds.top-other.bottom, other.top-bounds.bottom) < 9) throw new Error('Note tools too close together');
				}
				seen.push(bounds);
				if (bounds.width < 24 || bounds.height < 48 ||
					button.querySelector('.icon').getBoundingClientRect().width < 24) throw new Error('Note menu icon or button is too small');
			}
			const history = menu.querySelector('.note-history-action');
			const customize = menu.querySelector('.customize-note-buttons');
			if ([history, customize].some(button => parseFloat(getComputedStyle(button).fontSize) < 16 || button.offsetHeight < 48) ||
				customize.getBoundingClientRect().top - history.getBoundingClientRect().bottom < 8) throw new Error('Note menu labels are too small or crowded');
			toggle.click();
		`)
	}
	browser.script(`
		const action = document.querySelector('#note-10 button[aria-label="Note history"]');
		if (action.getClientRects().length || noteHistoryDialog.open) throw new Error('History visible before opening the menu');
		document.querySelector('#note-10 .note-actions-toggle').click();
		if (!action.getClientRects().length) throw new Error('History action missing from menu');
		action.click();
	`)
	browser.wait(`noteHistoryDialog.open && !noteHistoryRestore.hidden && noteHistoryVersion.options.length === 2`)
	browser.script(`
		if (!noteHistoryDiff.querySelector('ins')?.textContent.includes('<em>Added line</em>') || noteHistoryDiff.querySelector('em')) throw new Error('Comparison did not display literal source');
		window.confirm = () => true;
		noteHistoryRestore.click();
	`)
	browser.wait(`!noteHistoryDialog.open && !notesLoading && loadedNotes.get(10).content === 'First line'`)
	browser.script(`openNoteHistory(10);`)
	browser.wait(`noteHistoryDialog.open && noteHistoryVersion.options.length === 3 && !noteHistoryRestore.hidden`)
	browser.script(`if (!noteHistoryDiff.querySelector('del')?.textContent.includes('Added line')) throw new Error('Replaced version missing after restore'); noteHistoryRestore.click();`)
	browser.wait(`!noteHistoryDialog.open && !notesLoading && loadedNotes.get(10).content.includes('Added line')`)
}
