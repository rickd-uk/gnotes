package main

import (
	"net/http/httptest"
	"os"
	"strings"
	"testing"
	"time"
)

func TestNoteContentsBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	now := time.Now().UTC()
	filler := strings.Repeat("Paragraph between sections.\n\n", 30)
	content := "Overview\n========\n\n## **Repeat**\n\n" + filler +
		"```markdown\n## Code sample\n```\n\n### Repeat\n\n" + filler
	mustRecoveryExec(t, "INSERT INTO notes (id,user_id,title,content,created_at) VALUES (1,1,'Outline note',?,?),(2,1,'Plain note','No sections',?)", content, now, now)
	server := httptest.NewServer(securityHeaders(vimBrowserMux()))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 360)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-1 .note-contents summary')`)
	browser.script(`
		if (document.querySelector('#note-2 .note-contents')) throw new Error('Plain note has an outline');
		if (document.querySelector('#note-1 .note-contents ol')) throw new Error('Closed outline already allocated its list');
		applyDensityMode(1);
	`)
	collectionClick(browser, "#note-1 .note-contents summary")
	browser.wait(`[...document.querySelectorAll('#note-1 .note-contents button')].map(button => button.textContent).join('|') === 'Overview|Repeat|Repeat'`)
	vimBrowserKeys(browser, "#note-1 .note-contents li:last-child button", "\uE007")
	browser.wait(`document.activeElement === document.querySelector('#note-content-1 h3') && document.getElementById('note-content-1').scrollTop > 300`)
	browser.script(`
		const body = document.getElementById('note-content-1');
		if (editingNoteId !== null || getComputedStyle(body).overflowY !== 'auto') throw new Error('Jump opened editing or left the compact preview clipped');
		document.querySelector('#note-1 .note-contents summary').click();
	`)
	browser.wait(`document.getElementById('note-content-1').scrollTop === 0`)
	browser.script(`
		const outline = document.querySelector('#note-1 .note-contents');
		toggleNoteRoll(1);
		if (outline.getClientRects().length) throw new Error('Rolled-up note shows its outline');
		toggleNoteRoll(1);
		applyDensityMode(2);
		if (outline.getClientRects().length) throw new Error('Titles-only note shows its outline');
		applyDensityMode(0);
		applyEditorMode(true);
		openNoteEditor(1, false, true);
		const draft = document.getElementById('edit-content-1');
		draft.value = '## Rewritten\n\nNew body';
		draft.dispatchEvent(new Event('input', { bubbles: true }));
		updateNote(1);
	`)
	browser.wait(`editingNoteId === null && document.querySelector('#note-content-1 h2')?.textContent === 'Rewritten'`)
	collectionClick(browser, "#note-1 .note-contents summary")
	browser.wait(`document.querySelector('#note-1 .note-contents button')?.textContent === 'Rewritten' && document.querySelectorAll('#note-1 .note-contents button').length === 1`)
}
