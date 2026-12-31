package main

import (
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestEditorResizeBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	now := time.Now().UTC()
	mustRecoveryExec(t, "INSERT INTO notes (id,user_id,title,content,created_at) VALUES (1,1,'Resize note','Original body',?),(2,1,'Another note','Second body',?)", now, now)
	server := httptest.NewServer(securityHeaders(vimBrowserMux()))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 1440)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-1')`)
	position := browser.script(`
		openNoteEditor(1, false);
		window.liveEditor = richEdit;
		richEdit.editor.commands.setContent('<p>Text edited before resizing</p>');
		window.sizeBeforeDrag = document.getElementById('note-1').getBoundingClientRect().toJSON();
		const grip = document.querySelector('.editor-resize-handle').getBoundingClientRect();
		return {x: Math.round(grip.x + grip.width / 2), y: Math.round(grip.y + grip.height / 2)};
	`).(map[string]any)
	dragMouse := func(position map[string]any, dx, dy int) {
		x, y := int(position["x"].(float64)), int(position["y"].(float64))
		browser.call("POST", "/actions", map[string]any{"actions": []any{map[string]any{
			"type": "pointer", "id": "editor-drag", "parameters": map[string]any{"pointerType": "mouse"},
			"actions": []any{
				map[string]any{"type": "pointerMove", "duration": 0, "x": x, "y": y},
				map[string]any{"type": "pointerDown", "button": 0},
				map[string]any{"type": "pointerMove", "duration": 250, "x": x + dx, "y": y + dy},
				map[string]any{"type": "pointerUp", "button": 0},
			},
		}}})
	}
	dragMouse(position, -100, 100)
	browser.wait(`noteEditorWidth === 840 && Boolean(noteEditorHeight) &&
		JSON.parse(localStorage.getItem(uiStateStorageKey())).noteEditorHeight === noteEditorHeight`)
	position = browser.script(`
		window.resized = document.getElementById('note-1').getBoundingClientRect().toJSON();
		if (Math.abs(resized.height - Math.max(480, sizeBeforeDrag.height + 200)) > 1 || Math.abs(resized.left + resized.width / 2 - innerWidth / 2) > 1)
			throw new Error('Corner drag did not resize around the center');
		if (richEdit !== liveEditor || currentEdit(1).content !== 'Text edited before resizing') throw new Error('Resizing disturbed the current edit');
		const header = document.querySelector('#note-1 .note-top-row').getBoundingClientRect();
		return {x: Math.round(header.x + header.width / 2), y: Math.round(header.y + header.height / 2)};
	`).(map[string]any)
	dragMouse(position, 125, -80)
	browser.wait(`JSON.parse(localStorage.getItem(uiStateStorageKey())).noteEditorPosition?.x === 125 &&
		JSON.parse(localStorage.getItem(uiStateStorageKey())).noteEditorPosition?.y === -80`)
	browser.script(`
		window.moved = document.getElementById('note-1').getBoundingClientRect().toJSON();
		if (moved.left !== resized.left + 125 || moved.top !== resized.top - 80 || moved.width !== resized.width || moved.height !== resized.height ||
			richEdit !== liveEditor || currentEdit(1).content !== 'Text edited before resizing')
			throw new Error('Moving changed the dimensions or disturbed the current edit');
		document.querySelector('.editor-expand-toggle').click();
		const full = document.getElementById('note-1').getBoundingClientRect();
		if (full.left !== 0 || full.top !== 0 || full.width !== visualViewport.width || full.height !== visualViewport.height || document.querySelector('.editor-resize-handle').getClientRects().length)
			throw new Error('Full-screen editor did not fill the viewport or hide the handle');
		document.querySelector('.editor-expand-toggle').click();
		const restored = document.getElementById('note-1').getBoundingClientRect();
		if (restored.left !== moved.left || restored.top !== moved.top || restored.width !== moved.width || restored.height !== moved.height)
			throw new Error('Full screen lost the custom size or position');
	`)
	vimBrowserKeys(browser, ".editor-resize-handle", "\uE014")
	browser.wait(`noteEditorWidth === 864 && richEdit === liveEditor`)
	browser.script(`updateNote(1);`)
	browser.wait(`editingNoteId === null && loadedNotes.get(1).content === 'Text edited before resizing'`)
	browser.script(`
		openNoteEditor(2, false);
		const card = document.getElementById('note-2').getBoundingClientRect();
		if (card.width !== 864 || card.height !== noteEditorHeight || card.left + card.width / 2 !== innerWidth / 2 + 125 ||
			card.top + card.height / 2 !== innerHeight / 2 - 80) throw new Error('Next note did not inherit size and position');
		updateNote(2);
	`)
	browser.wait(`editingNoteId === null`)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-1')`)
	browser.script(`
		openNoteEditor(1, false);
		const card = document.getElementById('note-1').getBoundingClientRect();
		if (card.width !== 864 || card.height !== noteEditorHeight || card.left + card.width / 2 !== innerWidth / 2 + 125 ||
			card.top + card.height / 2 !== innerHeight / 2 - 80) throw new Error('Custom size and position did not survive reload');
	`)
	browser.script(`
		const handle = document.querySelector('.editor-resize-handle');
		for (let i = 0; i < 50; i++) {
			for (const key of ['ArrowLeft', 'ArrowUp'])
				handle.dispatchEvent(new KeyboardEvent('keydown', {key, bubbles: true}));
		}
		const modal = document.getElementById('note-1').getBoundingClientRect();
		const body = richEdit.editor.view.dom.getBoundingClientRect();
		if (modal.width !== 640 || modal.height !== 480 || body.height < 80 ||
			document.getElementById('note-editor-width').min !== '640')
			throw new Error('Minimum editor size did not preserve writing space');
	`)
	browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride",
		"params": map[string]any{"width": 390, "height": 400, "deviceScaleFactor": 1, "mobile": false}})
	browser.wait(`document.getElementById('note-1').getBoundingClientRect().width === 390`)
	browser.script(`
		const card = document.getElementById('note-1').getBoundingClientRect();
		const done = document.querySelector('.edit-done').getBoundingClientRect();
		if (card.height > 320 || done.bottom > card.bottom || card.top < 0 || card.left < 0 || card.right > innerWidth ||
			currentEdit(1).content !== 'Text edited before resizing')
			throw new Error('Resized editor or its controls exceed the phone viewport');
	`)
	vimBrowserKeys(browser, ".editor-resize-handle", "\uE011")
	browser.wait(`noteEditorHeight === null && noteEditorWidth === 1040`)
	position = browser.script(`
		const grip = document.querySelector('.editor-resize-handle').getBoundingClientRect();
		return {x: grip.x + grip.width / 2, y: grip.y + grip.height / 2};
	`).(map[string]any)
	for _, step := range []struct {
		event  string
		points []map[string]any
	}{
		{"touchStart", []map[string]any{{"x": position["x"], "y": position["y"]}}},
		{"touchMove", []map[string]any{{"x": position["x"], "y": position["y"].(float64) + 60}}},
		{"touchEnd", []map[string]any{}},
	} {
		browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Input.dispatchTouchEvent",
			"params": map[string]any{"type": step.event, "touchPoints": step.points}})
	}
	browser.wait(`noteEditorWidth === 1040 && noteEditorHeight === 480 && document.getElementById('note-1').getBoundingClientRect().height === 320 &&
		JSON.parse(localStorage.getItem(uiStateStorageKey())).noteEditorHeight === noteEditorHeight`)
}
