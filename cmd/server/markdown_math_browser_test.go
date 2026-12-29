package main

import (
	"encoding/json"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"
)

func TestDisplayMathBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	server := httptest.NewServer(http.FileServer(http.Dir("../../public")))
	defer server.Close()
	browser := newRecoveryBrowser(t)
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
      editor.editor.view.dom.dispatchEvent(new ClipboardEvent('paste', { clipboardData, bubbles: true, cancelable: true }));
      if (host.querySelectorAll('pre[data-display-math]').length !== 3 || !editor.preservesContent(source)) {
        throw new Error('Pasted display equations were changed: ' + editor.getMarkdown());
      }
      editor.setMarkdown('');
      clipboardData.setData('text/plain', ` + string(pasted) + `);
      editor.editor.view.dom.dispatchEvent(new ClipboardEvent('paste', { clipboardData, bubbles: true, cancelable: true }));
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
}
