/* Shared by the browser and the Android Markdown reader. */
(() => {
  const elements = 'h[1-6]|p|a|blockquote|pre|code|ul|ol|li|hr|strong|em|del|s|table|thead|tbody|tr|th|td|img|kbd|mark';
  const selectorPattern = new RegExp(`^\\.markdown-body(?: *(?: +|>) *(?:${elements}))*$`, 'i');
  const propertyPattern = /^(?:color|background(?:-color)?|font(?:-family|-size|-style|-weight)|line-height|letter-spacing|word-spacing|text-(?:align|transform|decoration(?:-line|-color|-style|-thickness)?)|margin(?:-(?:top|right|bottom|left|block|inline)(?:-start|-end)?)?|padding(?:-(?:top|right|bottom|left|block|inline)(?:-start|-end)?)?|border(?:-(?:top|right|bottom|left))?(?:-color|-width|-style)?|border-radius|list-style-type|display)$/;
  const functions = new Set(['rgb', 'rgba', 'hsl', 'hsla', 'hwb', 'oklch', 'oklab', 'lab', 'lch', 'calc', 'min', 'max', 'clamp']);

  function compile(source, scope) {
    // Parse the supported subset before introducing any stylesheet into the document.
    const input = source.replace(/\/\*[\s\S]*?\*\//g, '').trim();
    const rules = [];
    let start = 0;
    let body = -1;
    let depth = 0;
    let nested = false;
    let ignored = 0;
    for (const brace of input.matchAll(/[{}]/g)) {
      if (brace[0] === '{') {
        if (depth++ === 0) body = brace.index;
        else nested = true;
        continue;
      }
      if (depth > 0 && --depth > 0) continue;
      const selectors = input.slice(start, body).split(',').map(selector => selector.trim().toLowerCase().replace(/\s+/g, ' '));
      const declarationsText = input.slice(body + 1, brace.index);
      start = brace.index + 1;
      const supported = !nested && body >= 0 && selectors.every(selector => selectorPattern.test(selector));
      nested = false;
      body = -1;
      if (!supported) {
        ignored++;
        continue;
      }
      const declarations = [];
      for (const declaration of declarationsText.split(';')) {
        if (!declaration.trim()) continue;
        const colon = declaration.indexOf(':');
        const name = declaration.slice(0, colon).trim().toLowerCase();
        const value = declaration.slice(colon + 1).trim();
        if (colon < 0 || !propertyPattern.test(name) || !/^[\w\s#.,%+/*()'"-]+$/u.test(value) ||
            [...value.matchAll(/([\w-]+)\s*\(/g)].some(([, fn]) => !functions.has(fn.toLowerCase())) ||
            !CSS.supports(name, value)) {
          ignored++;
          continue;
        }
        declarations.push(`${name}: ${value};`);
      }
      if (!declarations.length) continue;
      const scoped = selectors.map(selector => {
        if (selector === '.markdown-body') return scope;
        // Keep specificity equal so later styles override earlier styles.
        const rooted = selector.replace(/^\.markdown-body/, scope);
        return `${scope} :where(${rooted})`;
      });
      rules.push(`${scoped.join(', ')} { ${declarations.join(' ')} }`);
    }
    if (input.slice(start).trim()) ignored++;
    return { css: rules.join('\n'), ignored };
  }

  window.GnotesMarkdownStyles = { compile };
})();
