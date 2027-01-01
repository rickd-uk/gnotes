package main

import (
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestNoteLinkModesBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, `INSERT INTO notes (id,user_id,title,content,created_at)
		VALUES (1,1,'Plain note','Selected text',?),
		       (2,1,'Table note','Before [example]

| One | Two |
| --- | --- |
| A | B |',?),
		       (3,1,'Link target','Destination text',?)`, now, now, now)
	mux := vimBrowserMux()
	mux.HandleFunc("/api/notes/link-targets", protect(noteLinkTargetsHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 360)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && loadedNotes.size === 3`)

	pickTarget := func() {
		browser.wait(`document.getElementById('rich-link-dialog').open && document.activeElement.id === 'rich-link-note-query' &&
			document.querySelector('#rich-link-note-results [data-note-id="3"]')`)
		browser.script(`document.querySelector('#rich-link-note-results [data-note-id="3"]').click();`)
	}
	browser.script(`
		openNoteEditor(1, false);
		richEdit.editor.commands.setTextSelection({from:1,to:9});
		document.querySelector('#note-1 .note-link-button').click();
	`)
	pickTarget()
	browser.wait(`richEdit.editor.view.dom.querySelector('a[href="/?note=3"]')?.textContent === 'Selected'`)
	browser.script(`updateNote(1);`)
	browser.wait(`editingNoteId === null`)

	point := browser.script(`
		openNoteEditor(2, false, true);
		const input = document.getElementById('edit-content-2');
		if (!input.classList.contains('force-source')) throw new Error('Expected the table note to remain in source mode');
		window.tableBody = input.value;
		input.setSelectionRange(0, 'Before [example]'.length);
		const r = input.getBoundingClientRect();
		return [Math.round(r.left + 24), Math.round(r.top + 10)];
	`).([]any)
	browser.call("POST", "/actions", map[string]any{"actions": []any{map[string]any{"type": "pointer", "id": "link-menu",
		"parameters": map[string]string{"pointerType": "mouse"}, "actions": []any{
			map[string]any{"type": "pointerMove", "duration": 0, "x": point[0], "y": point[1]},
			map[string]any{"type": "pointerDown", "button": 2},
			map[string]any{"type": "pointerUp", "button": 2},
		}}}})
	browser.wait(`!document.getElementById('note-context-menu').hidden && !document.getElementById('note-context-link').hidden`)
	browser.script(`document.getElementById('note-context-link').click();`)
	pickTarget()
	browser.script(`
		const link = '[Before \\[example\\]](/?note=3)';
		if (currentEdit(2).content !== link + tableBody.slice('Before [example]'.length) || richEdit) throw new Error('Link altered the table or did not replace the selection');
		setVimMode(true);
	`)
	browser.wait(`Boolean(vimEdit)`)
	browser.script(`
		window.beforeVim = vimEdit.getMarkdown();
		vimEdit.selectRange(beforeVim.length);
		const body = vimEdit.view.contentDOM;
		body.dispatchEvent(new PointerEvent('contextmenu', {bubbles:true,cancelable:true,pointerType:'mouse',button:2,clientX:12,clientY:100}));
		if (document.getElementById('note-context-menu').hidden) throw new Error('Vim did not expose a link menu');
		document.getElementById('note-context-link').click();
	`)
	pickTarget()
	browser.wait(`vimEdit.getMarkdown() === beforeVim + '[Link target](/?note=3)'`)
	browser.script(`updateNote(2);`)
	browser.wait(`editingNoteId === null && loadedNotes.get(2).content.endsWith('[Link target](/?note=3)')`)
	browser.script(`document.querySelector('#note-form .note-link-button').click();`)
	pickTarget()
	browser.wait(`draftSavedVersion===draftVersion && vimDraft.getMarkdown() === '[Link target](/?note=3)' && document.getElementById('draft-status').textContent === ''`)
}
