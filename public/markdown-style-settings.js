(() => {
  const path = '/api/markdown-styles';
  const root = '.note-content.markdown-body[data-markdown-tags]';
  const dialog = document.getElementById('markdown-style-dialog');
  const form = document.getElementById('markdown-style-form');
  const fields = form.querySelector('fieldset');
  const target = document.getElementById('markdown-style-target');
  const tag = document.getElementById('markdown-style-tag');
  const source = document.getElementById('markdown-style-source');
  const status = document.getElementById('markdown-style-status');
  const retry = document.getElementById('markdown-style-retry');
  const save = document.getElementById('markdown-style-save');
  const category = document.getElementById('markdown-style-category');
  const recipeButtons = document.getElementById('markdown-style-recipes');
  const recipeStatus = document.getElementById('markdown-style-recipe-status');
  const recipeRetry = document.getElementById('markdown-style-recipe-retry');
  const restore = document.getElementById('markdown-style-restore');
  const sample = document.getElementById('markdown-style-sample');
  const style = document.createElement('style');
  const previewStyle = document.createElement('style');
  document.head.append(style, previewStyle);
  let request;
  let styles = new Map();
  let ready = false;
  let pending;
  let selection = '';
  const drafts = new Map();
  const beforeRecipe = new Map();
  let categories = [];
  let recipeRequest;

  function setDisabled(disabled) {
    fields.disabled = disabled;
    save.disabled = disabled;
  }

  function updatePreview() {
    const layers = selection ? [styles.get('') ?? '', source.value] : [source.value];
    previewStyle.textContent = layers.map(css => GnotesMarkdownStyles.compile(css, '#markdown-style-sample').css).join('\n');
    restore.hidden = !beforeRecipe.has(selection);
    for (const button of recipeButtons.children) {
      button.setAttribute('aria-pressed', String(button.dataset.css === source.value));
    }
  }

  function showRecipes() {
    recipeButtons.replaceChildren();
    for (const {name, rules} of categories[category.value].recipes) {
      const button = document.createElement('button');
      button.type = 'button';
      button.className = 'markdown-style-secondary';
      button.textContent = name;
      button.dataset.css = rules.join('\n\n');
      button.addEventListener('click', () => {
        if (source.value === button.dataset.css) return;
        if (!beforeRecipe.has(selection)) beforeRecipe.set(selection, source.value);
        source.value = button.dataset.css;
        status.textContent = '';
        updatePreview();
      });
      recipeButtons.append(button);
    }
    updatePreview();
  }

  async function loadRecipes() {
    if (categories.length || recipeRequest) return;
    recipeRetry.hidden = true;
    recipeStatus.textContent = 'Loading recipes…';
    recipeRequest = (async () => {
      try {
        const response = await fetch('/markdown-style-recipes.json');
        if (!response.ok) throw new Error();
        const catalog = await response.json();
        // The sample is static HTML shipped with the built-in recipes.
        sample.innerHTML = catalog.sampleHtml.join('\n');
        categories = catalog.categories;
        category.replaceChildren(...categories.map(({name}, index) => new Option(name, String(index))));
        category.disabled = false;
        showRecipes();
        recipeStatus.textContent = '';
      } catch {
        recipeStatus.textContent = 'Could not load style recipes.';
        recipeRetry.hidden = false;
      } finally {
        recipeRequest = null;
      }
    })();
    await recipeRequest;
  }

  function apply() {
    style.textContent = [...styles.keys()].sort().map(key => {
      const selector = key ? `${root}:where([data-markdown-tags~=${CSS.escape(key)}])` : root;
      return GnotesMarkdownStyles.compile(styles.get(key), selector).css;
    }).join('\n');
  }

  function showScope(key) {
    selection = key;
    target.replaceChildren(new Option('All notes', ''));
    for (const name of [...styles.keys()].sort()) {
      if (name) target.add(new Option(`#${name}`, name));
    }
    target.add(new Option('Add a tag style…', '#'));
    target.value = key;
    tag.closest('label').hidden = key !== '#';
    tag.required = key === '#';
    source.value = drafts.get(key) ?? styles.get(key) ?? '';
    updatePreview();
  }

  async function load() {
    if (!request || pending) return pending;
    const fetchForAccount = request;
    setDisabled(true);
    retry.hidden = true;
    status.textContent = 'Loading styles…';
    pending = (async () => {
      try {
        const response = await fetchForAccount(path);
        if (!response.ok) throw new Error();
        const data = await response.json();
        if (request !== fetchForAccount) return;
        styles = new Map(data.styles.map(({tag, css}) => [tag, css]));
        ready = true;
        apply();
        if (!styles.has(selection) && selection !== '#') selection = '';
        showScope(selection);
        status.textContent = '';
      } catch {
        if (request !== fetchForAccount) return;
        status.textContent = 'Could not load Markdown styles.';
        retry.hidden = false;
      } finally {
        if (request === fetchForAccount) {
          setDisabled(!ready);
          pending = null;
        }
      }
    })();
    return pending;
  }

  function reset() {
    request = null;
    pending = null;
    ready = false;
    styles.clear();
    drafts.clear();
    beforeRecipe.clear();
    style.textContent = '';
    dialog.close();
    form.reset();
    showScope('');
  }

  target.addEventListener('change', () => {
    drafts.set(selection, source.value);
    showScope(target.value);
    status.textContent = '';
  });
  category.addEventListener('change', showRecipes);
  recipeRetry.addEventListener('click', loadRecipes);
  source.addEventListener('input', updatePreview);
  restore.addEventListener('click', () => {
    source.value = beforeRecipe.get(selection);
    beforeRecipe.delete(selection);
    updatePreview();
  });
  document.getElementById('markdown-style-close').addEventListener('click', () => dialog.close());
  retry.addEventListener('click', load);
  form.addEventListener('submit', async event => {
    event.preventDefault();
    if (!ready || pending) return;
    const fetchForAccount = request;
    const name = selection === '#' ? tag.value.trim() : selection;
    if (selection === '#' && !name) {
      status.textContent = 'Enter a tag name.';
      return;
    }
    const css = source.value.trim();
    const ignored = GnotesMarkdownStyles.compile(css, root).ignored;
    setDisabled(true);
    status.textContent = 'Saving…';
    pending = (async () => {
      try {
        const response = await fetchForAccount(path, {
          method: 'PUT', headers: {'Content-Type': 'application/json'}, body: JSON.stringify({tag: name, css}),
        });
        if (!response.ok) throw new Error((await response.text()).trim());
        const saved = await response.json();
        if (fetchForAccount !== request) return;
        if (saved.css) styles.set(saved.tag, saved.css);
        else styles.delete(saved.tag);
        drafts.delete(selection);
        beforeRecipe.delete(selection);
        tag.value = '';
        apply();
        showScope(saved.css ? saved.tag : '');
        status.textContent = ignored ? 'Saved. Unsupported rules or declarations were skipped.' : 'Saved to your account.';
      } catch (error) {
        if (fetchForAccount === request) status.textContent = error.message || 'Could not save Markdown style.';
      } finally {
        if (fetchForAccount === request) {
          setDisabled(false);
          pending = null;
        }
      }
    })();
    await pending;
  });

  window.GnotesMarkdownStyleSettings = {
    start(fetchForAccount) {
      reset();
      request = (...args) => fetchForAccount(...args);
      return load();
    },
    open() {
      if (!request) return;
      dialog.showModal();
      loadRecipes();
      if (!pending) {
        drafts.clear();
        beforeRecipe.clear();
        tag.value = '';
        showScope('');
        load();
      }
    },
    reset,
  };
})();
