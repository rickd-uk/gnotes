(() => {
  const marker = /^(\s*(?:>\s*)*(?:[-+*]|\d+[.)])[ \t]+\[)([ xX])(\])(?:[ \t]+|$)/;
  const metadata = /[ \t]+`todo:(\d{4}-\d{2}-\d{2}(?:T\d{2}:\d{2}Z)?|);(high|medium|low|none)`(?=[ \t]*$)/;
  const levels = { none: 0, low: 1, medium: 2, high: 3 };
  const labels = { none: 'No priority', low: '↓ Low', medium: '→ Medium', high: '↑ High' };

  const pad = number => String(number).padStart(2, '0');

  function localDate(value = new Date()) {
    return `${String(value.getFullYear()).padStart(4, '0')}-${pad(value.getMonth() + 1)}-${pad(value.getDate())}`;
  }

  function validDue(value) {
    if (!/^\d{4}-\d{2}-\d{2}(T(?:[01]\d|2[0-3]):[0-5]\dZ)?$/.test(value)) return false;
    const date = new Date(value.slice(0, 10) + 'T00:00:00Z');
    return !isNaN(date) && date.toISOString().slice(0, 10) === value.slice(0, 10) && !value.startsWith('0000');
  }

  function read(markdown, lineIndex) {
    const line = markdown.split(/\r\n|\n|\r/)[lineIndex] || '';
    return readLine(line, lineIndex);
  }

  function readLine(line, lineIndex) {
    const match = line.match(marker);
    if (!match) return null;
    const suffix = line.match(metadata);
    return {
      lineIndex, offset: match[1].length, checked: match[2] !== ' ',
      due: validDue(suffix?.[1] || '') ? suffix[1] : '',
      priority: suffix?.[2] || 'none',
      label: line.slice(match[0].length, suffix?.index).trim() || 'Untitled item', source: line,
    };
  }

  function apply(markdown, task, changes) {
    const parts = markdown.split(/(\r\n|\n|\r)/);
    const index = task.lineIndex * 2;
    const line = parts[index];
    if (line !== task.source) return markdown;
    if ('checked' in changes) {
      parts[index] = line.slice(0, task.offset) + (changes.checked ? 'x' : ' ') + line.slice(task.offset + 1);
    } else {
      const body = line.replace(metadata, '');
      const end = body.replace(/[ \t]+$/, '').length;
      const suffix = changes.due || changes.priority !== 'none'
        ? ` \`todo:${changes.due};${changes.priority}\`` : '';
      parts[index] = body.slice(0, end) + suffix + body.slice(end);
    }
    return parts.join('');
  }

  function group(task, now = new Date()) {
    if (task.checked) return 'Completed';
    if (!task.due) return 'No date';
    const today = localDate(now);
    const deadline = task.due.includes('T') ? new Date(task.due) : null;
    const day = deadline ? localDate(deadline) : task.due;
    if (day < today || (deadline && deadline < now)) return 'Overdue';
    return day === today ? 'Today' : 'Upcoming';
  }

  const dateFormat = new Intl.DateTimeFormat(undefined, { month: 'short', day: 'numeric', year: 'numeric' });
  const timeFormat = new Intl.DateTimeFormat(undefined, {
    month: 'short', day: 'numeric', year: 'numeric', hour: 'numeric', minute: '2-digit',
  });

  function describe(task) {
    if (!task.due) return '';
    return task.due.includes('T') ? timeFormat.format(new Date(task.due))
      : dateFormat.format(new Date(task.due + 'T12:00'));
  }

  function mount({ request, owner, openNote, startChecklist, onSaved, includeNote }) {
    const dialog = document.getElementById('todos-dialog');
    const details = document.getElementById('todo-details');
    const list = document.getElementById('todo-list');
    const status = document.getElementById('todo-status');
    const undoButton = document.getElementById('todo-undo');
    const date = document.getElementById('todo-date');
    const time = document.getElementById('todo-time');
    const priority = document.getElementById('todo-priority');
    let notes = [];
    let only = null;
    let initialLine = null;
    let busy = false;
    let undo = null;
    let edit = null;
    let generation = 0;
    let completedOpen = false;
    let clock;

    function button(label, action, className = '') {
      const result = document.createElement('button');
      result.type = 'button';
      result.className = className;
      result.textContent = label;
      result.addEventListener('click', action);
      return result;
    }

    function render() {
      const focused = document.activeElement?.dataset.todoFocus;
      const now = new Date();
      const groups = new Map(['Overdue', 'Today', 'Upcoming', 'No date', 'Completed'].map(title => [title, []]));
      for (const note of notes) {
        if (only !== null && note.id !== only) continue;
        for (const { index, source } of note.tasks) {
          const task = readLine(source, index);
          if (task) groups.get(group(task, now)).push({ note, task });
        }
      }
      const fragment = document.createDocumentFragment();
      for (const [title, entries] of groups) {
        if (!entries.length) continue;
        const completed = title === 'Completed';
        const section = document.createElement(completed ? 'details' : 'section');
        section.className = 'todos-group';
        section.dataset.group = title;
        const heading = document.createElement(completed ? 'summary' : 'h3');
        heading.textContent = completed ? `Completed (${entries.length})` : title;
        section.append(heading);
        if (completed) {
          section.open = completedOpen;
          section.addEventListener('toggle', () => { if (section.isConnected) completedOpen = section.open; });
        }
        entries.sort((left, right) => levels[right.task.priority] - levels[left.task.priority] ||
          (left.task.due || 'z').localeCompare(right.task.due || 'z'));
        const byNote = new Map();
        for (const entry of entries) {
          if (!byNote.has(entry.note.id)) byNote.set(entry.note.id, []);
          byNote.get(entry.note.id).push(entry);
        }
        for (const rows of byNote.values()) {
          const note = rows[0].note;
          const noteTitle = button(note.title || 'Untitled note', () => openNote(note.id), 'todos-note');
          noteTitle.disabled = busy;
          noteTitle.dataset.todoFocus = `note:${title}:${note.id}`;
          section.append(noteTitle);
          for (const { task } of rows) {
            const row = document.createElement('div');
            row.className = 'todo-row';
            const checkbox = document.createElement('input');
            checkbox.type = 'checkbox';
            checkbox.dataset.todoFocus = `checked:${note.id}:${task.lineIndex}`;
            checkbox.checked = task.checked;
            checkbox.disabled = busy || note.locked;
            checkbox.setAttribute('aria-label', task.label);
            checkbox.addEventListener('change', () => save(note, task, { checked: checkbox.checked }));
            const text = document.createElement('span');
            text.className = 'todo-text';
            text.textContent = task.label;
            row.append(checkbox, text);
            const taskDetail = [describe(task), task.priority !== 'none' ? labels[task.priority] : ''].filter(Boolean).join(' · ');
            const properties = button(taskDetail, () => openDetails(note, task), 'todo-properties');
            if (!taskDetail) {
              properties.append(document.getElementById('todo-schedule-icon').content.cloneNode(true));
              properties.title = 'Set due date or priority';
            }
            properties.dataset.priority = task.priority;
            properties.dataset.todoFocus = `details:${note.id}:${task.lineIndex}`;
            properties.disabled = busy || note.locked;
            properties.setAttribute('aria-label', `${task.label}: ${taskDetail || 'Set due date or priority'}`);
            row.append(properties);
            section.append(row);
          }
        }
        fragment.append(section);
      }
      if (!fragment.childNodes.length && !busy) {
        const empty = document.createElement('p');
        empty.textContent = 'No checklist items to show.';
        fragment.append(empty);
      }
      list.replaceChildren(fragment);
      undoButton.hidden = !undo;
      undoButton.disabled = busy;
      if (focused && !busy) {
        [...list.querySelectorAll('[data-todo-focus]')].find(control => control.dataset.todoFocus === focused)?.focus({ preventScroll: true });
      }
    }

    async function refresh() {
      const session = owner(), ticket = generation;
      if (!session || !dialog.open) return;
      busy = true;
      render();
      status.textContent = 'Loading to-dos…';
      try {
        const result = [];
        const query = new URLSearchParams();
        if (only !== null) query.set('id', only);
        let after = 0;
        do {
          if (after) query.set('after', after);
          const response = await request(`/api/notes/todos?${query}`, { cache: 'no-store' });
          if (!response.ok) throw new Error();
          const page = await response.json();
          if (owner() !== session || ticket !== generation) return;
          result.push(...page.notes.filter(includeNote));
          after = page.next_after;
        } while (after);
        notes = result;
        status.textContent = '';
      } catch {
        if (owner() === session && ticket === generation) status.textContent = 'Could not load to-dos. Close and reopen to retry.';
      } finally {
        if (owner() === session && ticket === generation) {
          busy = false;
          render();
          if (initialLine !== null) {
            const note = notes.find(note => note.id === only && !note.locked);
            const line = note?.tasks.find(line => line.index === initialLine);
            initialLine = null;
            if (line) openDetails(note, readLine(line.source, line.index));
          }
        }
      }
    }

    async function save(note, task, changes, undoing = false) {
      if (busy || note.locked) return;
      const session = owner(), ticket = generation;
      busy = true;
      render();
      status.textContent = 'Saving…';
      let problem = '';
      try {
        const source = await request(`/api/notes/get?id=${note.id}`, { cache: 'no-store' });
        if (!source.ok) throw new Error();
        const current = await source.json();
        if (owner() !== session || ticket !== generation) return;
        if (current.revision !== note.revision || current.locked || current.privacy_locked) throw new Error();
        const content = apply(current.content, task, changes);
        if (content === current.content) {
          status.textContent = '';
          return;
        }
        const response = await request(`/api/notes/update?id=${note.id}`, {
          method: 'PUT', headers: { 'Content-Type': 'application/json' },
          body: JSON.stringify({ title: note.title, content, revision: note.revision }),
        });
        if (owner() !== session) return;
        if (response.ok) onSaved(note.id);
        if (ticket !== generation) return;
        if (!response.ok) {
          problem = 'Could not save this change. The current note has been reloaded.';
        } else {
          const revision = response.headers.get('X-Gnotes-Revision');
          if (revision === null) throw new Error();
          const updated = read(content, task.lineIndex);
          note.tasks.find(line => line.index === task.lineIndex).source = updated.source;
          note.revision = Number(revision);
          undo = !undoing && changes.checked === true ? { note, task: updated } : null;
          status.textContent = changes.checked ? 'To-do completed.' : 'To-do saved.';
        }
      } catch {
        problem = 'Could not confirm the save. The current note has been reloaded.';
      } finally {
        if (owner() === session && ticket === generation) {
          busy = false;
          if (problem) {
            undo = null;
            notes = [];
            await refresh();
            if (owner() === session && ticket === generation && !status.textContent) status.textContent = problem;
          } else {
            render();
            if (undo) undoButton.focus();
          }
        }
      }
    }

    function openDetails(note, task) {
      if (!task) return;
      document.getElementById('todo-detail-label').textContent = task.label;
      const deadline = task.due.includes('T') ? new Date(task.due) : null;
      date.value = deadline ? localDate(deadline) : task.due;
      time.disabled = !date.value;
      time.value = deadline ? `${pad(deadline.getHours())}:${pad(deadline.getMinutes())}` : '';
      edit = { note, task, initialDate: date.value, initialTime: time.value };
      priority.value = task.priority;
      details.showModal();
    }

    function reset() {
      generation++;
      if (details.open) details.close();
      if (dialog.open) dialog.close();
      notes = []; undo = null; edit = null; busy = false;
      completedOpen = false;
      clearInterval(clock);
      list.replaceChildren();
      document.getElementById('todo-detail-label').textContent = '';
      document.getElementById('todo-detail-form').reset();
      status.textContent = '';
    }

    function open(id = null, line = null) {
      if (!owner() || dialog.open) return;
      only = id;
      initialLine = line;
      dialog.showModal();
      clock = setInterval(() => { if (!busy && !details.open) render(); }, 30_000);
      refresh();
    }

    dialog.addEventListener('close', () => { if (!dialog.open) reset(); });
    document.getElementById('todos-open').addEventListener('click', () => open());
    document.getElementById('todos-close').addEventListener('click', () => dialog.close());
    document.getElementById('todos-new').addEventListener('click', () => { dialog.close(); startChecklist(); });
    document.getElementById('todo-undo').addEventListener('click', () => {
      if (undo) save(undo.note, undo.task, { checked: false }, true);
    });
    document.getElementById('todo-detail-cancel').addEventListener('click', () => details.close());
    for (const [id, offset] of [['todo-today', 0], ['todo-tomorrow', 1]]) {
      document.getElementById(id).addEventListener('click', () => {
        const value = new Date();
        value.setDate(value.getDate() + offset);
        date.value = localDate(value);
        time.disabled = false;
      });
    }
    date.addEventListener('input', () => { time.disabled = !date.value; });
    document.getElementById('todo-no-date').addEventListener('click', () => {
      date.value = ''; time.value = ''; time.disabled = true;
    });
    document.getElementById('todo-detail-form').addEventListener('submit', event => {
      event.preventDefault();
      if (!edit) return;
      const deadline = date.value && time.value ? new Date(`${date.value}T${time.value}`) : null;
      const due = date.value === edit.initialDate && time.value === edit.initialTime ? edit.task.due
        : deadline && !isNaN(deadline) ? deadline.toISOString().slice(0, 16) + 'Z' : date.value;
      if (due && !validDue(due)) return;
      const current = edit;
      edit = null;
      details.close();
      save(current.note, current.task, { due, priority: priority.value });
    });
    return { open, reset };
  }

  function cardDetails(checkbox, task, open) {
    const item = checkbox.closest('li');
    const container = checkbox.parentElement;
    if (!item || container.querySelector(':scope > .todo-note-details')) return;
    const due = describe(task);
    const priority = task.priority !== 'none' ? labels[task.priority] : '';
    const caption = [due, priority].filter(Boolean).join(' · ');
    const code = [...container.querySelectorAll('code')].find(candidate =>
      candidate.closest('li') === item && candidate.textContent === `todo:${task.due};${task.priority}`);
    if (code && caption) code.hidden = true;
    const control = document.createElement('button');
    control.type = 'button';
    control.className = 'todo-note-details';
    control.dataset.caption = caption || '⋯';
    control.title = 'To-do details';
    control.setAttribute('aria-label', `To-do details for ${task.label}${caption ? ', ' + caption : ''}`);
    control.addEventListener('click', open);
    if (code) code.after(control);
    else {
      const nested = container.querySelector(':scope > ul, :scope > ol');
      container.insertBefore(control, nested);
    }
  }

  globalThis.GnotesTodos = { mount, readLine, cardDetails };
})();
