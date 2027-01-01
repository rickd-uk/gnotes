package main

import (
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestTodosBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	body := "# Project\n\n- [ ] Send **draft**  \n- [x] Done already\n\nNotes stay here.\n"
	mustRecoveryExec(t, "INSERT INTO notes (user_id,title,content,created_at) VALUES (1,'Planning',?,?)", body, time.Now().UTC())
	mux := vimBrowserMux()
	mux.HandleFunc("/api/notes/todos", protect(listTodoNotesHandler, false))
	mux.HandleFunc("/api/notes/get", protect(getNoteHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)
	t.Setenv("GNOTES_PUBLIC_URL", server.URL)

	browser := newRecoveryBrowser(t)
	browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride",
		"params": map[string]any{"width": 360, "height": 800, "deviceScaleFactor": 1, "mobile": false}})
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('.note-card') && !notesLoading`)
	browser.script(`document.getElementById('todos-open').click();`)
	browser.wait(`document.querySelectorAll('.todo-row').length === 2 && document.querySelector('#todo-list details')?.open === false`)
	browser.script(`if (document.documentElement.scrollWidth > innerWidth) throw new Error('To-dos overflow'); document.querySelector('.todo-properties').click();`)
	browser.wait(`document.getElementById('todo-details').open`)
	browser.script(`document.getElementById('todo-tomorrow').click(); document.getElementById('todo-time').value='08:30'; document.getElementById('todo-priority').value='high'; document.getElementById('todo-detail-form').requestSubmit();`)
	browser.wait(`document.querySelector('.todo-properties[data-priority=high]') && document.querySelector('.todos-group h3').textContent === 'Upcoming'`)
	browser.script(`document.querySelector('.todo-row input').click();`)
	browser.wait(`!document.getElementById('todo-undo').hidden && !document.getElementById('todo-undo').disabled && document.querySelector('#todo-list details summary').textContent === 'Completed (2)'`)
	browser.script(`document.getElementById('todo-undo').click();`)
	browser.wait(`document.querySelector('.todos-group h3')?.textContent === 'Upcoming' && document.getElementById('todo-undo').hidden`)
	browser.script(`window.planningId = [...loadedNotes.values()].find(note => note.title === 'Planning').id;`)
	mustRecoveryExec(t, "UPDATE notes SET content=content || ?, rendered_content=NULL, revision=revision+1 WHERE title='Planning'", "Newer text from another window.\n")
	browser.script(`document.querySelector('.todo-row input').click();`)
	browser.wait(`document.getElementById('todo-status').textContent.includes('current note has been reloaded') && !document.querySelector('.todo-row input').checked`)
	browser.script(`document.querySelector('.todos-note').click();`)
	browser.wait(`!document.getElementById('todos-dialog').open && editingNoteId !== null`)
	browser.script(`const edit = currentEdit(editingNoteId); if (!edit.content.includes('- [ ] Send **draft**') || !edit.content.includes(';high') || !edit.content.includes('Notes stay here.') || !edit.content.includes('Newer text from another window.')) throw new Error('Task edit did not preserve the source'); updateNote(editingNoteId);`)
	browser.wait(`editingNoteId === null && !notesLoading`)
	browser.script(`document.querySelector('#note-'+planningId+' .todo-note-details').click();`)
	browser.wait(`document.getElementById('todo-details').open && document.getElementById('todo-time').value === '08:30'`)
	browser.script(`document.getElementById('todo-detail-cancel').click(); document.getElementById('todos-close').click();`)
	browser.wait(`!document.getElementById('todos-dialog').open`)
	browser.script(`document.querySelector('#note-'+planningId+' .note-content input').click();`)
	browser.wait(`!document.getElementById('note-action-toast').hidden && document.querySelector('#note-action-toast button')`)
	browser.script(`document.querySelector('#note-action-toast button').click();`)
	browser.wait(`!document.querySelector('#note-'+planningId+' .note-content input').checked && !document.querySelector('#note-'+planningId+' .note-content input').disabled`)

	browser.script(`document.getElementById('draft-new-checklist').click();`)
	browser.wait(`document.activeElement?.closest('#new-rich-editor') && document.querySelector('#new-rich-editor input[type=checkbox]')`)
	vimBrowserKeys(browser, "#new-rich-editor .tiptap", "Buy green tea\uE007Get bread")
	browser.wait(`currentDraft().content.includes('- [ ] Buy green tea') && currentDraft().content.includes('- [ ] Get bread')`)
	browser.script(`
		const item = document.querySelector('#new-rich-editor ul[data-type="taskList"] > li');
		const box = item.querySelector('input').getBoundingClientRect();
		const paragraph = item.querySelector('p');
		const range = document.createRange();
		range.setStart(paragraph.firstChild, 0);
		range.setEnd(paragraph.firstChild, 1);
		const first = range.getBoundingClientRect();
		if (Math.abs((box.top + box.bottom - first.top - first.bottom) / 2) > 2)
			throw Error('Checkbox and first line are misaligned');
	`)
	browser.script(`document.getElementById('title').value='Shopping'; document.getElementById('note-form').requestSubmit();`)
	browser.wait(`[...loadedNotes.values()].some(note => note.title === 'Shopping' && note.content.includes('- [ ] Buy green tea'))`)
	browser.script(`richDraft.focus();`)
	vimBrowserKeys(browser, "#new-rich-editor .tiptap", "Kept paragraph")
	browser.script(`document.getElementById('draft-new-checklist').click();`)
	browser.wait(`document.activeElement?.closest('#new-rich-editor') && document.querySelector('#new-rich-editor input[type=checkbox]')`)
	vimBrowserKeys(browser, "#new-rich-editor .tiptap", "Appended task")
	browser.wait(`currentDraft().content.includes('Kept paragraph') && currentDraft().content.includes('- [ ] Appended task')`)
}
