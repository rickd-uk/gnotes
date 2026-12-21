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

func TestMarkdownStylesAccountStorage(t *testing.T) {
	_, _, login, _ := recoveryFixture(t)
	mux := http.NewServeMux()
	registerMarkdownStylesRoute(mux)

	unauthenticated := httptest.NewRecorder()
	mux.ServeHTTP(unauthenticated, httptest.NewRequest(http.MethodGet, markdownStylesPath, nil))
	if unauthenticated.Code != http.StatusUnauthorized {
		t.Fatalf("unauthenticated read returned %d", unauthenticated.Code)
	}
	write := func(tag, css string, csrf bool, status int) {
		t.Helper()
		body, err := json.Marshal(markdownStyle{Tag: tag, CSS: css})
		if err != nil {
			t.Fatal(err)
		}
		response := authenticatedRequest(t, mux.ServeHTTP, http.MethodPut, markdownStylesPath, string(body), login, csrf)
		if response.Code != status {
			t.Fatalf("write returned %d, want %d: %s", response.Code, status, response.Body)
		}
	}
	read := func(userID int) []markdownStyle {
		t.Helper()
		response := httptest.NewRecorder()
		markdownStylesHandler(response, tagsTestRequest(http.MethodGet, markdownStylesPath, nil, userID))
		var result struct{ Styles []markdownStyle }
		if err := json.Unmarshal(response.Body.Bytes(), &result); err != nil || response.Code != 200 {
			t.Fatalf("read returned %d: %s", response.Code, response.Body)
		}
		return result.Styles
	}
	const css = ".markdown-body h2 { color: teal; }"
	write("", css, false, 403)
	write("", css, true, 200)
	write(" #AI Music ", css, true, 200)
	write("bad/tag", css, true, 400)
	write("", strings.Repeat("x", maxMarkdownCSSBytes+1), true, 400)
	styles := read(1)
	if len(styles) != 2 || styles[0] != (markdownStyle{CSS: css}) || styles[1] != (markdownStyle{Tag: "ai-music", CSS: css}) {
		t.Fatalf("unexpected stored styles: %+v", styles)
	}
	if len(read(2)) != 0 {
		t.Fatal("styles leaked across accounts")
	}
	write("ai-music", "  ", true, 200)
	if styles := read(1); len(styles) != 1 || styles[0].Tag != "" {
		t.Fatalf("clearing tag CSS changed the wrong scope: %+v", styles)
	}
}

func TestMarkdownStylesBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	recoveryFixture(t)
	mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,tags,created_at) VALUES(1,'Tagged','## Heading','[\"music\"]',?),(1,'Plain','## Heading','[]',?)", time.Now().UTC(), time.Now().UTC())
	mux := http.NewServeMux()
	registerDictionaryRoutes(mux)
	registerMarkdownStylesRoute(mux)
	mux.HandleFunc("/api/auth/config", authConfigHandler)
	mux.HandleFunc("/api/auth/login", loginHandler)
	mux.HandleFunc("/api/auth/me", protect(meHandler, false))
	mux.HandleFunc("/api/draft", protect(getDraftHandler, false))
	mux.HandleFunc("/api/notes/page", protect(pagedListNotesHandler, false))
	mux.HandleFunc("/api/notes/trash-page", protect(pagedTrashNotesHandler, false))
	mux.HandleFunc("/api/notes/preview", protect(previewNoteHandler, true))
	mux.Handle("/", http.FileServer(http.Dir("../../public")))
	server := httptest.NewServer(securityHeaders(mux))
	defer server.Close()
	browser := newRecoveryBrowser(t)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('auth-screen').hidden`)
	browser.script(`document.getElementById('auth-username').value='rick';document.getElementById('auth-password').value='original password';document.getElementById('auth-form').requestSubmit();`)
	browser.wait(`!document.getElementById('app-shell').hidden && loadedNotes.size === 2`)
	browser.script(`document.getElementById('markdown-style-open').click()`)
	browser.wait(`!document.querySelector('#markdown-style-form fieldset').disabled && document.querySelector('#markdown-style-category').options.length > 0`)
	browser.script(`
		const category = document.getElementById('markdown-style-category');
		const source = document.getElementById('markdown-style-source');
		const sample = document.getElementById('markdown-style-sample');
		const names = new Set();
		for (const option of category.options) {
			category.value = option.value;
			category.dispatchEvent(new Event('change'));
			const buttons = document.querySelectorAll('#markdown-style-recipes button');
			if (buttons.length < 2) throw new Error('Expected multiple recipes in each category');
			for (const button of buttons) {
				const name = button.textContent;
				if (names.has(name)) throw new Error('Duplicate recipe name: ' + name);
				names.add(name);
				button.click();
				const {css, ignored} = GnotesMarkdownStyles.compile(source.value, '#markdown-style-sample');
				if (!css || ignored || source.value.length > source.maxLength) throw new Error('Invalid recipe: ' + name);
				if (button.getAttribute('aria-pressed') !== 'true') throw new Error('Recipe selection did not update');
				if (name === 'Midnight Console' && (getComputedStyle(sample).backgroundColor !== 'rgb(20, 27, 39)' ||
					getComputedStyle(document.querySelector('#note-content-2')).backgroundColor === 'rgb(20, 27, 39)')) {
					throw new Error('Trying a recipe must update only the sample');
				}
			}
		}
		if (names.size <= 30) throw new Error('Expected more than 30 recipes');
		document.getElementById('markdown-style-restore').click();
		if (source.value !== '') throw new Error('Restore did not recover the original draft');
	`)
	browser.call("POST", "/window/rect", map[string]int{"width": 520, "height": 800})
	browser.script(`
		const panel = document.querySelector('.markdown-style-recipes').getBoundingClientRect();
		const preview = document.querySelector('.markdown-style-preview').getBoundingClientRect();
		const editor = document.querySelector('.markdown-style-source').getBoundingClientRect();
		if (preview.top < panel.bottom || editor.top < preview.bottom) throw new Error('Expected a stacked layout on a narrow screen');
		const category = document.getElementById('markdown-style-category');
		category.value = [...category.options].find(option => option.text === 'Planning and reference').value;
		category.dispatchEvent(new Event('change'));
		[...document.querySelectorAll('#markdown-style-recipes button')].find(button => button.textContent === 'Teal Sections').click();
		document.getElementById('markdown-style-form').requestSubmit();
	`)
	browser.wait(`getComputedStyle(document.querySelector('#note-content-2 h2')).color === 'rgb(6, 62, 58)' && !document.getElementById('markdown-style-save').disabled`)
	browser.script(`
		document.getElementById('markdown-style-source').value = '.markdown-body h2 { display: inline-block; color: teal; background: url(/ignored); } body { color: red; }';
		document.getElementById('markdown-style-form').requestSubmit();
	`)
	browser.wait(`getComputedStyle(document.querySelector('#note-content-2 h2')).color === 'rgb(0, 128, 128)'`)
	browser.script(`
		if (getComputedStyle(document.querySelector('#note-content-2 h2')).display !== 'inline-block' ||
			getComputedStyle(document.body).color === 'rgb(255, 0, 0)' ||
			getComputedStyle(document.querySelector('#note-content-2 h2')).backgroundImage !== 'none') throw new Error('CSS scope or declaration filtering failed');
		const target = document.getElementById('markdown-style-target');
		target.value = '#'; target.dispatchEvent(new Event('change'));
		document.getElementById('markdown-style-tag').value = 'Music';
		const sampleHeading = document.querySelector('#markdown-style-sample h2');
		if (getComputedStyle(sampleHeading).color !== 'rgb(0, 128, 128)') throw new Error('Tag sample should inherit the global style');
		const source = document.getElementById('markdown-style-source');
		source.value = '.markdown-body > h2 { color: purple; }';
		source.dispatchEvent(new Event('input'));
		if (getComputedStyle(sampleHeading).color !== 'rgb(128, 0, 128)') throw new Error('CSS edit did not update the sample');
		document.getElementById('markdown-style-form').requestSubmit();
	`)
	browser.wait(`getComputedStyle(document.querySelector('#note-content-1 h2')).color === 'rgb(128, 0, 128)'`)
	browser.navigate(server.URL)
	browser.wait(`!document.getElementById('app-shell').hidden && document.querySelector('#note-content-1 h2') &&
		getComputedStyle(document.querySelector('#note-content-1 h2')).color === 'rgb(128, 0, 128)' &&
		getComputedStyle(document.querySelector('#note-content-2 h2')).color === 'rgb(0, 128, 128)'`)
	browser.script(`openNoteEditor(1,false); toggleNotePreview(1);`)
	browser.wait(`document.querySelector('#edit-preview-1 h2') && getComputedStyle(document.querySelector('#edit-preview-1 h2')).color === 'rgb(128, 0, 128)'`)
}
