package main

import (
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"testing"
	"time"
)

func TestSimpleModeBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	for _, width := range []int{320, 1024} {
		t.Run(fmt.Sprint(width), func(t *testing.T) {
			recoveryFixture(t)
			mustRecoveryExec(t, `INSERT INTO feature_preferences(user_id,organization,writing_tools,note_controls,appearance,advanced_editing,offline_reading) VALUES(2,0,0,0,0,0,0)`)
			mustRecoveryExec(t, `INSERT INTO notes(user_id,title,content,tags,created_at) VALUES(2,'Simple test','Keep my note','["work"]',?)`, time.Now().UTC())
			mux := http.NewServeMux()
			registerDictionaryRoutes(mux)
			mux.HandleFunc("/api/auth/config", authConfigHandler)
			mux.HandleFunc("/api/auth/login", loginHandler)
			mux.HandleFunc("/api/auth/me", protect(meHandler, false))
			mux.HandleFunc("/api/auth/logout", protect(logoutHandler, true))
			mux.HandleFunc("/api/features", protect(featurePreferencesHandler, false))
			mux.HandleFunc("/api/draft", protect(getDraftHandler, false))
			mux.HandleFunc("/api/draft/update", protect(updateDraftHandler, true))
			mux.HandleFunc("/api/notes/page", protect(pagedListNotesHandler, false))
			mux.HandleFunc("/api/notes/trash-page", protect(pagedTrashNotesHandler, false))
			mux.HandleFunc("/api/notes/update", protect(updateNoteHandler, true))
			mux.HandleFunc("/api/notes/preview", protect(previewNoteHandler, true))
			mux.HandleFunc("/api/tags", protect(tagsHandler, false))
			mux.Handle("/", http.FileServer(http.Dir("../../public")))
			server := httptest.NewServer(securityHeaders(mux))
			defer server.Close()
			browser := newRecoveryBrowser(t)
			browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride", "params": map[string]any{"width": width, "height": 800, "deviceScaleFactor": 1, "mobile": false}})
			browser.navigate(server.URL)
			browser.wait(`!document.getElementById('auth-screen').hidden`)
			browser.script(`document.getElementById('auth-username').value='other';document.getElementById('auth-password').value='original password';document.getElementById('auth-form').requestSubmit();`)
			browser.wait(`!document.getElementById('app-shell').hidden && loadedNotes.size===1 && !notesLoading && spellingReady`)
			browser.script(`window.visible=selector=>[...document.querySelectorAll(selector)].some(el=>el.getClientRects().length && getComputedStyle(el).visibility!=='hidden');
     if(GnotesFeatures.enabled('organization')||visible('#favorites-quick-open')||visible('.vim-toggle')||visible('.date-section-favorite'))throw new Error('Advanced controls leaked into Simple mode');
     if(!visible('.delete-btn')||!visible('#trash-toggle')||!visible('#account-control'))throw new Error('Simple essentials missing');
     if(GnotesFeatures.actionAllowed('note:archive')||GnotesFeatures.actionAllowed('control:archived-quick-open')||GnotesFeatures.actionAllowed('vim-mode'))throw new Error('Hidden shortcuts available');
     if(document.documentElement.scrollWidth>innerWidth)throw new Error('Page overflows');
     window.simpleNote=[...loadedNotes.keys()][0];openNoteEditor(simpleNote,true);`)
			browser.wait(`Boolean(richEdit)`)
			browser.script(`richEdit.editor.commands.setContent('<p>Edited in Simple mode</p>');updateNote(simpleNote);`)
			browser.wait(`editingNoteId===null && !pendingNoteEdits.size && loadedNotes.get(simpleNote).content.includes('Edited in Simple mode')`)
			browser.script(`GnotesFeatures.open();document.querySelector('[data-feature="organization"]').click();`)
			browser.wait(`GnotesFeatures.enabled('organization') && document.getElementById('features-status').textContent.includes('Saved')`)
			browser.script(`document.getElementById('features-close').click();toggleNoteActions(simpleNote);if(!visible('#favorites-quick-open')||!visible('[aria-label="Edit note tags"]')||!GnotesFeatures.actionAllowed('note:archive')||visible('.vim-toggle'))throw new Error('Individual feature choices inconsistent');localStorage.clear();`)
			browser.navigate(server.URL)
			browser.wait(`!document.getElementById('app-shell').hidden && !notesLoading && loadedNotes.size===1`)
			browser.script(`window.visible=selector=>[...document.querySelectorAll(selector)].some(el=>el.getClientRects().length && getComputedStyle(el).visibility!=='hidden');window.simpleNote=[...loadedNotes.keys()][0];if(!GnotesFeatures.enabled('organization')||GnotesFeatures.enabled('writing_tools')||!loadedNotes.get(simpleNote)?.tags.includes('work'))throw new Error('Preferences or note tags lost across reload');GnotesFeatures.open();document.getElementById('features-full').click();`)
			browser.wait(`GnotesFeatures.enabled('advanced_editing') && document.getElementById('features-status').textContent.includes('Saved')`)
			browser.script(`if(!visible('.vim-toggle')||!GnotesFeatures.actionAllowed('control:archived-quick-open'))throw new Error('Full mode incomplete');applyNewNoteArea(false);applyDensityMode(2);rolledNoteIds.add(simpleNote);renderLoadedNotes();document.getElementById('features-simple').click();`)
			browser.wait(`!GnotesFeatures.enabled('organization') && document.getElementById('features-status').textContent.includes('Saved')`)
			browser.script(`if(document.getElementById('note-form').hidden||document.getElementById('notes-list').classList.contains('density-titles')||document.querySelector('.note-card.is-rolled-up')||!rolledNoteIds.has(simpleNote)||densityIndex!==2)throw new Error('Simple mode hid writing/reading or discarded saved display choices');document.getElementById('features-close').click();GnotesFeatures.save({theme:'dark'});`)
			browser.wait(`document.documentElement.dataset.theme==='dark'`)
			browser.script(`if(!loadedNotes.get(simpleNote).tags.includes('work')||!loadedNotes.get(simpleNote).content.includes('Edited in Simple mode'))throw new Error('Switching modes changed data');document.getElementById('account-control').open=true;document.getElementById('preferences-open').click();`)
			browser.wait(`document.getElementById('preferences-dialog').open && visible('#note-body-size') && visible('#feature-theme')`)
			browser.script(`if(!visible('#note-body-size')||!visible('#feature-theme')||visible('#font-choices')||visible('#note-max-height'))throw new Error('Simple controls wrong '+JSON.stringify({text:visible('#note-body-size'),theme:visible('#feature-theme'),fonts:visible('#font-choices'),height:visible('#note-max-height'),open:document.getElementById('font-settings').open}));document.getElementById('preferences-dialog').close();document.getElementById('logout-button').click();`)
			browser.wait(`!document.getElementById('auth-screen').hidden`)
			browser.script(`document.getElementById('auth-username').value='rick';document.getElementById('auth-password').value='original password';document.getElementById('auth-form').requestSubmit();`)
			browser.wait(`!document.getElementById('app-shell').hidden && currentUser?.username==='rick' && !notesLoading`)
			browser.script(`if(!GnotesFeatures.enabled('organization')||!GnotesFeatures.enabled('advanced_editing')||document.documentElement.dataset.theme!=='light')throw new Error('Account preferences leaked to admin');document.getElementById('account-control').open=true;if(!visible('#admin-open'))throw new Error('Administrator controls missing');`)
		})
	}
}

func TestAppearanceContrastBrowser(t *testing.T) {
	if os.Getenv("GNOTES_BROWSER_CHECK") != "1" {
		t.Skip("optional local Chromium check")
	}
	for _, width := range []int{320, 1024} {
		t.Run(fmt.Sprint(width), func(t *testing.T) {
			recoveryFixture(t)
			mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'Dark contrast','Visible note controls',?)", time.Now().UTC())
			mux := http.NewServeMux()
			registerDictionaryRoutes(mux)
			mux.HandleFunc("/api/auth/config", authConfigHandler)
			mux.HandleFunc("/api/auth/login", loginHandler)
			mux.HandleFunc("/api/auth/me", protect(meHandler, false))
			mux.HandleFunc("/api/features", protect(featurePreferencesHandler, false))
			mux.HandleFunc("/api/draft", protect(getDraftHandler, false))
			mux.HandleFunc("/api/notes/preview", protect(previewNoteHandler, true))
			mux.HandleFunc("/api/notes/page", protect(pagedListNotesHandler, false))
			mux.HandleFunc("/api/notes/trash-page", protect(pagedTrashNotesHandler, false))
			mux.HandleFunc("/api/tags", protect(tagsHandler, false))
			mux.Handle("/", http.FileServer(http.Dir("../../public")))
			server := httptest.NewServer(securityHeaders(mux))
			defer server.Close()
			browser := newRecoveryBrowser(t)
			browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": "Emulation.setDeviceMetricsOverride", "params": map[string]any{"width": width, "height": 900, "deviceScaleFactor": 1, "mobile": false}})
			browser.navigate(server.URL)
			browser.wait(`!document.getElementById('auth-screen').hidden`)
			browser.script(`document.getElementById('auth-username').value='rick';document.getElementById('auth-password').value='original password';document.getElementById('auth-form').requestSubmit();`)
			browser.wait(`!notesLoading && loadedNotes.size===1 && !document.getElementById('app-shell').hidden`)
			browser.script(`document.documentElement.dataset.theme='dark';document.getElementById('preferences-open').click();document.getElementById('font-settings').open=true;window.assertDarkContrast=()=>{const canvas=document.createElement('canvas');canvas.width=canvas.height=1;const ctx=canvas.getContext('2d');const luminance=color=>{ctx.clearRect(0,0,1,1);ctx.fillStyle=color;ctx.fillRect(0,0,1,1);const data=ctx.getImageData(0,0,1,1).data;return [...data].slice(0,3).map(v=>{v/=255;return v<=.04045?v/12.92:((v+.055)/1.055)**2.4;}).reduce((sum,v,i)=>sum+v*[.2126,.7152,.0722][i],0);};for(const button of document.querySelectorAll('.display-options button,.font-choices button[aria-pressed="true"],.width-presets button[aria-pressed="true"],.note-actions-toggle,.latest-marker,.archive-btn')){const bg=getComputedStyle(button).backgroundColor;const background=luminance(bg==='rgba(0, 0, 0, 0)'?getComputedStyle(document.getElementById('view-menu')).backgroundColor:bg);for(const label of [button,...button.querySelectorAll('span')]){const text=luminance(getComputedStyle(label).color),ratio=(Math.max(text,background)+.05)/(Math.min(text,background)+.05);if(ratio<4.5)throw new Error('Unreadable dark Appearance control: '+button.textContent.trim()+' contrast='+ratio.toFixed(2));}}};applyNewNoteArea(true);applyFavoritesInMain(true);applyLinkStyle(true);assertDarkContrast();if(getComputedStyle(document.querySelector('.note-actions')).opacity!=='1')throw new Error('Dark note actions faded');toggleNoteActions([...loadedNotes.keys()][0]);assertDarkContrast();toggleNoteActions([...loadedNotes.keys()][0]);for(const button of document.querySelectorAll('.width-presets button')){if(button.textContent.trim()||!button.querySelector('svg')||!button.getAttribute('aria-label')||!button.title)throw new Error('Width preset missing icon or accessible label');}`)
			browser.script(`applyNewNoteArea(false);applyFavoritesInMain(false);applyLinkStyle(false);assertDarkContrast();applyFontMode('writer');assertDarkContrast();document.documentElement.dataset.theme='light';applyNewNoteArea(true);applyFavoritesInMain(true);applyLinkStyle(true);if(getComputedStyle(document.getElementById('new-note-area-toggle')).backgroundColor!=='rgb(230, 238, 233)'||getComputedStyle(document.querySelector('.font-choices [aria-pressed="true"]')).backgroundColor!=='rgb(220, 232, 226)')throw new Error('Light selected colors changed');`)
			browser.script(`
				const picker = document.getElementById('feature-theme');
				picker.value = 'dark';
				picker.dispatchEvent(new Event('change'));
			`)
			browser.wait(`document.documentElement.dataset.theme==='dark' && !document.getElementById('feature-theme').disabled`)
			browser.script(`
				const range = document.getElementById('feature-brightness');
				const picker = document.getElementById('feature-theme');
				if (!range.getClientRects().length || picker.selectedOptions[0].text !== 'Dark Slate') throw new Error('Slate brightness control missing');
				const defaultSlate = getComputedStyle(document.body).backgroundColor;
				range.value = 0;
				range.dispatchEvent(new Event('input'));
				if (getComputedStyle(document.body).backgroundColor === defaultSlate) throw new Error('Brightness does not preview');
				assertDarkContrast();
				range.value = 100;
				range.dispatchEvent(new Event('input'));
				assertDarkContrast();
				range.value = 23;
				range.dispatchEvent(new Event('input'));
				window.slateColor = getComputedStyle(document.body).backgroundColor;
				range.dispatchEvent(new Event('change'));
			`)
			browser.wait(`!document.getElementById('feature-brightness').disabled`)
			browser.script(`
				const picker = document.getElementById('feature-theme');
				picker.value = 'forest';
				picker.dispatchEvent(new Event('change'));
			`)
			browser.wait(`document.documentElement.dataset.theme==='forest' && !document.getElementById('feature-theme').disabled`)
			browser.script(`
				const range = document.getElementById('feature-brightness');
				if (getComputedStyle(document.body).backgroundColor === slateColor || range.value !== '23') throw new Error('Forest theme or saved brightness missing');
				assertDarkContrast();
				range.value = 100;
				range.dispatchEvent(new Event('input'));
				assertDarkContrast();
			`)
			browser.navigate(server.URL)
			browser.wait(`loadedNotes.size===1 && document.documentElement.dataset.theme==='forest' && document.getElementById('feature-brightness').value==='23'`)
			browser.script(`document.documentElement.dataset.theme = 'dark';
				const listBody = document.querySelector('#notes-list .note-content.markdown-body');
				const sampleStyle = document.createElement('style');
				sampleStyle.textContent = '.note-content.markdown-body[data-markdown-tags], .note-content.markdown-body[data-markdown-tags] p { background: ivory; color: darkolivegreen; }';
				document.head.append(sampleStyle);
				for (const node of [listBody, ...listBody.querySelectorAll('p')]) {
					const style = getComputedStyle(node);
					if (style.backgroundColor !== 'rgba(0, 0, 0, 0)' || style.color !== 'rgb(232, 235, 238)') throw Error('List preview colors override Dark Slate');
				}
				openNoteEditor([...loadedNotes.keys()][0], false);`)
			browser.wait(`Boolean(richEdit)`)
			browser.script(`document.querySelector('.edit-preview-toggle').click()`)
			browser.wait(`document.querySelector('.note-editor-preview:not([hidden]) p')?.textContent === 'Visible note controls'`)
			browser.script(`
				const preview = document.querySelector('.note-editor-preview');
				for (const node of [preview, preview.querySelector('p')]) {
					const style = getComputedStyle(node);
					if (style.backgroundColor !== 'rgba(0, 0, 0, 0)' || style.color !== 'rgb(232, 235, 238)') throw Error('Rendered modal preview lost Dark Slate colors');
				}
				document.querySelector('.edit-preview-toggle').click();
			`)
			browser.wait(`document.querySelector('.note-editor-preview').hidden && richEdit.getMarkdown().includes('Visible note controls')`)
			cdp := func(command string, params map[string]any) map[string]any {
				return browser.call("POST", "/goog/cdp/execute", map[string]any{"cmd": command, "params": params}).(map[string]any)
			}
			cdp("DOM.enable", map[string]any{})
			cdp("CSS.enable", map[string]any{})
			root := cdp("DOM.getDocument", map[string]any{})["root"].(map[string]any)["nodeId"]
			for _, target := range []string{".note-card.is-editing .rich-format-toggle", ".note-link-button", ".note-card.is-editing .source-toggle", ".note-card.is-editing .vim-toggle", ".editor-expand-toggle", ".note-card.is-editing .rich-format-toolbar button", ".edit-preview-toggle", ".edit-done", ".account-menu .menu-entry", ".account-menu .offline-reading-link", "#tags-cancel", ".tool-choice", ".toolbar-button"} {
				node := cdp("DOM.querySelector", map[string]any{"nodeId": root, "selector": target})["nodeId"]
				for _, state := range []string{"hover", "focus-visible"} {
					cdp("CSS.forcePseudoState", map[string]any{"nodeId": node, "forcedPseudoClasses": []string{state}})
					browser.script(fmt.Sprintf(`const style = getComputedStyle(document.querySelector(%q));
						if (style.backgroundColor !== 'rgb(64, 86, 108)' || style.color !== 'rgb(232, 235, 238)')
							throw Error(%q + ' has ' + style.color + ' on ' + style.backgroundColor);`, target, target+" "+state))
				}
				cdp("CSS.forcePseudoState", map[string]any{"nodeId": node, "forcedPseudoClasses": []string{}})
			}
		})
	}
}
