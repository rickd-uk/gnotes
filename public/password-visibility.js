/* Visibility stays in this form only. No credential copies or browser storage. */
window.GnotesPasswordVisibility = (() => {
  'use strict';
  const controls = [];
  const eye = '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="M2 12s3.5-7 10-7 10 7 10 7-3.5 7-10 7S2 12 2 12Z"/><circle cx="12" cy="12" r="3"/><path class="password-eye-slash" d="m3 3 18 18"/></svg>';
  for (const input of document.querySelectorAll('input[type="password"][id*="password"]')) {
    const wrapper = document.createElement('span');
    wrapper.className = 'password-entry';
    input.before(wrapper);
    wrapper.append(input);
    const button = document.createElement('button');
    button.type = 'button';
    button.className = 'password-visibility';
    button.setAttribute('aria-controls', input.id);
    button.innerHTML = eye;
    function hide() { input.type = 'password'; update(); }
    function update() {
      const visible = input.type === 'text';
      button.setAttribute('aria-label', visible ? 'Hide password' : 'Show password');
      button.title = visible ? 'Hide password' : 'Show password';
      button.setAttribute('aria-pressed', String(visible));
      button.disabled = input.disabled;
    }
    button.addEventListener('click', () => {
      if (input.disabled) return;
      const start = input.selectionStart, end = input.selectionEnd;
      input.type = input.type === 'password' ? 'text' : 'password';
      update();
      input.focus({ preventScroll: true });
      if (start !== null && end !== null) input.setSelectionRange(start, end);
    });
    input.form?.addEventListener('submit', hide, true);
    input.form?.addEventListener('reset', hide);
    input.closest('dialog')?.addEventListener('close', hide);
    new MutationObserver(update).observe(input, { attributes: true, attributeFilter: ['disabled'] });
    wrapper.append(button);
    update();
    controls.push(hide);
  }
  const hideAll = () => controls.forEach(hide => hide());
  window.addEventListener('pagehide', hideAll);
  document.addEventListener('visibilitychange', () => { if (document.hidden) hideAll(); });
  return { hideAll };
})();
