package main

import (
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestPreviewNoteNavigationBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, `INSERT INTO notes (id,user_id,title,content,created_at,locked,privacy_locked)
		VALUES (1,1,'Original note','[Next](/?note=2)',?,0,0),
		       (2,1,'Linked note','[Third](/?note=3) · [Private](/?note=4)',?,0,0),
		       (3,1,'Read-only note','Read-only body',?,1,0),
		       (4,1,'Private note','Private body',?,0,1)`, now, now, now, now)
	mux := vimBrowserMux()
	mux.HandleFunc("/api/notes/get", protect(getNoteHandler, false))
	server := httptest.NewServer(securityHeaders(mux))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 1200)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && loadedNotes.size === 4`)
	browser.script(`
		applyEditorMode(true);
		openNoteEditor(1, false);
		document.getElementById('edit-content-1').value = 'Unsaved text\n\n[Next](/?note=2)';
		toggleNotePreview(1);
	`)
	browser.wait(`document.querySelector('#edit-preview-1 a[href="/?note=2"]')`)
	browser.script(`document.querySelector('#edit-preview-1 a[href="/?note=2"]').click();`)
	browser.wait(`document.querySelector('.linked-preview-header h2')?.textContent === 'Linked note'`)
	browser.script(`
		const preview = document.getElementById('edit-preview-1');
		if (editingNoteId !== 1 || document.querySelectorAll('.note-card.is-editing').length !== 1 ||
			preview.textContent.includes('Unsaved text') || document.getElementById('edit-title-1').getClientRects().length)
			throw new Error('Linked note did not replace the original preview in one modal');
		preview.querySelector('a[href="/?note=4"]').click();
	`)
	browser.wait(`document.getElementById('note-action-toast').textContent.includes('Unlock the linked note')`)
	browser.script(`
		const preview = document.getElementById('edit-preview-1');
		if (preview.textContent.includes('Private body')) throw new Error('Private contents rendered');
		preview.querySelector('a[href="/?note=3"]').click();
	`)
	browser.wait(`document.querySelector('.linked-preview-header h2').textContent === 'Read-only note' &&
		document.getElementById('edit-preview-1').textContent.includes('Read-only body')`)
	browser.script(`document.querySelector('.linked-preview-header button').click();`)
	browser.wait(`document.querySelector('.linked-preview-header h2').textContent === 'Linked note' &&
		document.activeElement.getAttribute('href') === '/?note=3'`)
	browser.script(`document.querySelector('.linked-preview-header button').click();`)
	browser.wait(`document.querySelector('.linked-preview-header').hidden &&
		document.getElementById('edit-preview-1').textContent.includes('Unsaved text')`)
	outsideClick := func() {
		browser.call("POST", "/actions", map[string]any{"actions": []any{map[string]any{
			"type": "pointer", "id": "preview-outside", "parameters": map[string]string{"pointerType": "mouse"},
			"actions": []any{
				map[string]any{"type": "pointerMove", "duration": 0, "x": 5, "y": 10},
				map[string]any{"type": "pointerDown", "button": 0},
				map[string]any{"type": "pointerUp", "button": 0},
			},
		}}})
		browser.wait(`editingNoteId === null && document.getElementById('note-edit-backdrop').hidden &&
			!document.querySelector('.note-card.is-editing') && !pendingNoteEdits.size`)
	}
	browser.script(`document.querySelector('#edit-preview-1 a[href="/?note=2"]').click();`)
	browser.wait(`document.querySelector('.linked-preview-header h2')?.textContent === 'Linked note'`)
	outsideClick()
	browser.script(`
		if (loadedNotes.get(1).content !== 'Unsaved text\n\n[Next](/?note=2)') throw new Error('Closing lost the original edit');
		openNoteEditor(1, false);
		toggleNotePreview(1);
	`)
	browser.wait(`document.querySelector('#edit-preview-1 a[href="/?note=2"]')`)
	browser.script(`
		window.realPreviewFetch = fetch;
		window.fetch = (url, options) => url === '/api/notes/get?id=2'
			? new Promise(resolve => window.finishPreviewLink = () => realPreviewFetch(url, options).then(response => {
				window.previewLinkReturned = true;
				resolve(response);
			}))
			: realPreviewFetch(url, options);
		document.querySelector('#edit-preview-1 a[href="/?note=2"]').click();
	`)
	browser.wait(`Boolean(window.finishPreviewLink)`)
	outsideClick()
	browser.script(`finishPreviewLink(); window.fetch = realPreviewFetch;`)
	browser.wait(`window.previewLinkReturned && !document.querySelector('.note-card.is-editing') &&
		document.getElementById('note-edit-backdrop').hidden`)
}
