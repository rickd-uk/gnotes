package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestDisplayMathBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Landauer test',?,?)", exampleDisplayMath, time.Now().UTC())
	mux := http.NewServeMux()
	mux.HandleFunc("/api/auth/config", authConfigHandler)
	mux.HandleFunc("/api/auth/login", loginHandler)
	mux.HandleFunc("/api/auth/me", protect(meHandler, false))
	mux.HandleFunc("/api/draft/update", protect(updateDraftHandler, true))
	mux.HandleFunc("/api/draft/finalize", protect(finalizeDraftHandler, true))
	mux.HandleFunc("/api/draft", protect(getDraftHandler, false))
	mux.HandleFunc("/api/notes/page", protect(pagedListNotesHandler, false))
	mux.HandleFunc("/api/notes/preview", protect(previewNoteHandler, true))
	mux.HandleFunc("/api/tags", protect(tagsHandler, false))
	mux.Handle("/", http.FileServer(http.Dir("../../public")))
	server := httptest.NewServer(securityHeaders(mux))
	defer server.Close()
	browser := newCollectionBrowser(t, 1024)
	browser.navigate(server.URL)
	source, _ := json.Marshal(exampleDisplayMath)
	pasted, _ := json.Marshal(pastedDisplayMath)
	pastedRendered, _ := json.Marshal(mdToHTML(pastedDisplayMath))
	rendered, _ := json.Marshal(mdToHTML(exampleDisplayMath + "\n\n\\[\n\\badcommand\n\\]"))
	browser.script(`
      const source = ` + string(source) + `;
      const host = document.createElement('div');
      document.body.append(host);
      renderEditorPreview(host, ` + string(rendered) + `);
      if (host.querySelectorAll('math[display="block"]').length !== 3 ||
          !host.querySelector('msub') || !host.querySelector('msup') ||
          !host.querySelector('math').getBoundingClientRect().height) {
        throw new Error('Display equations did not render as MathML: ' + host.innerHTML);
      }
      if (host.querySelector('.display-math:last-child').textContent !== '\\badcommand') {
        throw new Error('Invalid TeX lost its source');
      }
      const editor = GnotesRichEditor.mount(host, source);
      if (host.querySelectorAll('pre[data-display-math]').length !== 3 ||
          !editor.preservesContent(source) ||
          !editor.getMarkdown().includes('E_{\\min}=k_BT\\ln 2')) {
        throw new Error('Rich editor lost an equation: ' + editor.getMarkdown());
      }
      editor.setMarkdown('');
      const clipboardData = new DataTransfer();
      clipboardData.setData('text/plain', source);
      editor.editor.view.dom.dispatchEvent(Object.defineProperty(new Event('paste', { bubbles: true, cancelable: true }), 'clipboardData', { value: clipboardData }));
      if (host.querySelectorAll('pre[data-display-math]').length !== 3 || !editor.preservesContent(source)) {
        throw new Error('Pasted display equations were changed: ' + editor.getMarkdown());
      }
      editor.setMarkdown('');
      clipboardData.setData('text/plain', ` + string(pasted) + `);
      editor.editor.view.dom.dispatchEvent(Object.defineProperty(new Event('paste', { bubbles: true, cancelable: true }), 'clipboardData', { value: clipboardData }));
      if (host.querySelectorAll('[data-inline-display-math]').length !== 3 ||
          editor.getMarkdown().trim() !== ` + string(pasted) + `) {
        throw new Error('Inline paste changed the source: ' + editor.getMarkdown());
      }
      editor.destroy();
      renderEditorPreview(host, ` + string(pastedRendered) + `);
      if (host.querySelectorAll('math[display="block"]').length !== 3 ||
          !host.textContent.includes('At room temperature')) {
        throw new Error('Inline paste did not preview as display math: ' + host.innerHTML);
      }
    `)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick';document.getElementById('auth-password').value='original password';document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`document.querySelectorAll('.note-view math[display="block"]').length === 3`)
	browser.wait(`Boolean(richDraft) && !notesLoading`)
	browser.script(`
	  const source = '\\[\n\nE_{\\min}=k_BT\\ln 2\n\n\\]';
	  const clipboardData = new DataTransfer();
	  clipboardData.setData('text/plain', source);
	  richDraft.editor.view.dom.dispatchEvent(Object.defineProperty(new Event('paste', { bubbles: true, cancelable: true }), 'clipboardData', { value: clipboardData }));
	  if (currentDraft().content.trim() !== source) throw Error('Composer changed source: ' + JSON.stringify(currentDraft().content));
	  document.getElementById('note-save').click();
	`)
	browser.wait(`!draftFinalizing && loadedNotes.size === 2`)
	browser.script(`
	  const note = [...loadedNotes.values()].find(n => !n.title);
	  if (!document.querySelector('#note-content-' + note.id + ' math msub')) throw Error('Saved formula is plain text: ' + note.html_content);
	`)
	// Typing into rich paragraphs (or pasting from a plain-text editor)
	// takes the normal text serializer path, including its Markdown escaping.
	browser.script(`
	  const formula = 'E_{\\min}=k_BT\\ln 2';
	  const arrow = '(A,B,C)\\rightarrow(A,B,C\\oplus(A\\land B))';
	  const lines = ['\\[', formula, '\\]', 'Mathematically:', '\\[ ' + arrow + ' \\]'];
	  richDraft.editor.commands.setContent({
	    type: 'doc', content: lines.map(text => ({type:'paragraph', content:[{type:'text', text}]}))
	  });
	  document.getElementById('title').value = 'Rich text math';
	  scheduleDraftSave();
	  document.getElementById('note-save').click();
	`)
	browser.wait(`!draftFinalizing && loadedNotes.size === 3`)
	browser.script(`
	  const note = [...loadedNotes.values()].find(n => n.title === 'Rich text math');
	  const body = document.getElementById('note-content-' + note.id);
	  if (!body.querySelector('msub') || ![...body.querySelectorAll('mo')].some(n => n.textContent === '→') ||
	      body.querySelectorAll('math').length !== 2) throw Error('Rich text equations lost their structure: ' + JSON.stringify(note.content));
	`)
	browser.script(`window.mathNoteID = [...loadedNotes.values()].find(n => n.title === 'Rich text math').id; openNoteEditor(mathNoteID, false);`)
	browser.wait(`editingNoteId === mathNoteID`)
	browser.script(`document.getElementById('edit-preview-toggle-' + mathNoteID).click();`)
	browser.wait(`document.querySelector('.note-editor-preview:not([hidden]) msub') && [...document.querySelectorAll('.note-editor-preview mo')].some(n => n.textContent === '→')`)
}
