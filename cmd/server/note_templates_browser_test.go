package main

import (
	"net/http/httptest"
	"os"
	"testing"
)

func TestNoteTemplatesBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	server := httptest.NewServer(securityHeaders(vimBrowserMux()))
	t.Cleanup(server.Close)
	browser := newCollectionBrowser(t, 360)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick'; document.getElementById('auth-password').value='original password'; document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && Boolean(richDraft)`)

	const picker = `
		window.openTemplates = () => document.getElementById('draft-templates').click();
		window.chooseTemplate = name => document.querySelector('#note-templates-dialog [data-template="' + name + '"]').click();
	`
	browser.script(picker + `
		openTemplates();
		if (!document.getElementById('note-templates-dialog').open) throw new Error('Template picker did not open');
		document.querySelector('#note-templates-dialog form button').click();
	`)
	browser.wait(`!document.getElementById('note-templates-dialog').open && draftVersion === 0`)
	browser.script(`openTemplates(); chooseTemplate('meeting');`)
	browser.wait(`draftSavedVersion===draftVersion && document.querySelector('#new-rich-editor h2')?.textContent === 'Attendees' && document.querySelector('#new-rich-editor input[type=checkbox]') && document.getElementById('draft-status').textContent === ''`)

	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('app-shell').hidden && currentDraft().content.includes('## Decisions')`)
	browser.script(picker + `
		const title = document.getElementById('title');
		title.value = 'Kept title';
		richDraft.editor.commands.insertContentAt(1, '<p>Kept <strong>formatting</strong></p>');
		openTemplates(); chooseTemplate('reading');
		if (currentDraft().title !== 'Kept title' || !currentDraft().content.startsWith('Kept **formatting**') || !currentDraft().content.includes('## Decisions') || !currentDraft().content.includes('## Highlights')) throw new Error('Rich insertion lost draft text or formatting');
		document.getElementById('markdown-source-enabled').click();
		window.preProject = currentDraft().content;
		openTemplates(); chooseTemplate('project');
		if (richDraft || !currentDraft().content.startsWith(preProject) || !currentDraft().content.includes('- [ ] Review the result')) throw new Error('Source insertion lost draft text');
		document.getElementById('draft-vim-toggle').click();
	`)
	browser.wait(`Boolean(vimDraft)`)
	browser.script(`
		const before = currentDraft().content;
		openTemplates(); chooseTemplate('meeting');
		if (!vimDraft.getMarkdown().startsWith(before) || !currentDraft().content.slice(before.length).includes('## Decisions')) throw new Error('Vim insertion lost draft text');
		document.getElementById('note-form').requestSubmit();
	`)
	browser.wait(`[...loadedNotes.values()].some(note => note.title === 'Kept title' && note.content.includes('- [ ] Review the result'))`)
}
