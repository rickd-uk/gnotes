window.GnotesNoteReminders = {
  mount({ request, owner, today, openNote }) {
    const path = "/api/notes/reminders";
    const launch = document.getElementById("reminders-open");
    const dialog = document.getElementById("reminders-dialog");
    const title = document.getElementById("reminders-title");
    const status = document.getElementById("reminders-status");
    const list = document.getElementById("reminders-list");
    const form = document.getElementById("reminder-form");
    const date = document.getElementById("reminder-date");
    const clear = document.getElementById("reminder-clear");
    const snooze = document.getElementById("reminder-snooze");
    const formatter = new Intl.DateTimeFormat(undefined, { dateStyle: "medium", timeZone: "UTC" });
    let rows = [];
    let view;
    let read = 0;
    let saving = false;

    function setStatus(message = "") {
      status.textContent = message;
      status.hidden = !message;
    }

    function updateBadge() {
      const currentDate = today();
      const due = rows.filter(row => row.revisit_date <= currentDate).length;
      launch.textContent = due ? `Reminders (${due} due)` : "Reminders";
    }

    async function load() {
      const account = owner();
      if (!account) return false;
      const requestID = ++read;
      const response = await request(path);
      if (!response.ok) throw new Error("Could not load reminders.");
      const result = await response.json();
      if (requestID !== read || owner() !== account) return false;
      rows = result;
      updateBadge();
      return true;
    }

    async function refreshBadge() {
      if (dialog.open) return;
      try { await load(); } catch { /* Opening the panel surfaces load errors. */ }
    }

    function renderList() {
      const currentDate = today();
      list.replaceChildren();
      list.hidden = false;
      form.hidden = true;
      title.textContent = "Reminders";
      setStatus(rows.length ? "" : "No reminders. Use Reminder… in a note’s menu to set one.");
      for (const [label, due] of [["Due", true], ["Upcoming", false]]) {
        const group = rows.filter(row => (row.revisit_date <= currentDate) === due);
        if (!group.length) continue;
        const heading = document.createElement("h3");
        heading.textContent = label;
        list.append(heading);
        for (const row of group) {
          const entry = document.createElement("div");
          entry.className = "reminder-row";
          const note = document.createElement("button");
          note.type = "button";
          note.className = "reminder-note";
          note.textContent = row.title || "Untitled note";
          note.addEventListener("click", () => {
            dialog.close();
            openNote(row.id);
          });
          const time = document.createElement("time");
          time.dateTime = row.revisit_date;
          time.textContent = formatter.format(new Date(row.revisit_date));
          const edit = document.createElement("button");
          edit.type = "button";
          edit.textContent = "Edit reminder";
          edit.setAttribute("aria-label", `Edit reminder for ${note.textContent}`);
          edit.addEventListener("click", () => {
            view = { id: row.id, fromList: true };
            renderEditor(row.revisit_date);
          });
          entry.append(note, time, edit);
          list.append(entry);
        }
      }
    }

    function renderEditor(savedDate) {
      title.textContent = "Note reminder";
      list.hidden = true;
      form.hidden = false;
      setStatus();
      date.value = savedDate;
      clear.hidden = !savedDate;
      snooze.hidden = !savedDate || savedDate > today();
      date.focus();
    }

    async function open(id = null) {
      if (!owner() || dialog.open || saving) return;
      const opened = view = { id, fromList: false };
      title.textContent = id === null ? "Reminders" : "Note reminder";
      list.replaceChildren();
      form.hidden = true;
      setStatus("Loading reminders…");
      dialog.showModal();
      try {
        if (!await load() || view !== opened || !dialog.open) return;
        if (id === null) renderList();
        else renderEditor(rows.find(row => row.id === id)?.revisit_date || "");
      } catch {
        if (view === opened && dialog.open) setStatus("Could not load reminders.");
      }
    }

    function setSaving(active) {
      saving = active;
      for (const control of form.elements) control.disabled = active;
    }

    async function save(value) {
      const editing = view;
      const account = owner();
      if (!editing?.id || !account || saving) return;
      setSaving(true);
      try {
        const response = await request(`${path}?id=${editing.id}`, {
          method: "PUT",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ revisit_date: value }),
        });
        if (owner() !== account) return;
        if (!response.ok) {
          if (dialog.open) setStatus(response.status === 404 ? "This note is no longer available for reminders." : "Could not save the reminder.");
          return;
        }
        if (dialog.open && editing.fromList) {
          form.hidden = true;
          setStatus("Refreshing reminders…");
          try {
            if (await load() && dialog.open) {
              view = { id: null, fromList: false };
              renderList();
              document.getElementById("reminders-close").focus();
            }
          } catch {
            if (owner() === account && dialog.open) setStatus("Reminder saved. Reopen this panel to refresh the list.");
          }
        } else {
          dialog.close();
          await refreshBadge();
        }
      } catch {
        if (owner() === account && dialog.open) {
          form.hidden = false;
          setStatus("Could not confirm the reminder. Try again.");
        }
      } finally {
        if (owner() === account) setSaving(false);
      }
    }

    launch.addEventListener("click", () => open());
    document.getElementById("reminders-close").addEventListener("click", () => dialog.close());
    window.addEventListener("focus", refreshBadge);
    setInterval(() => {
      if (owner() && !document.hidden) updateBadge();
    }, 60_000);
    form.addEventListener("submit", event => {
      event.preventDefault();
      save(date.value);
    });
    clear.addEventListener("click", () => save(""));
    snooze.addEventListener("click", () => {
      const tomorrow = new Date(today());
      tomorrow.setUTCDate(tomorrow.getUTCDate() + 1);
      save(tomorrow.toISOString().slice(0, 10));
    });

    return {
      open,
      refreshBadge,
      reset() {
        read++;
        view = null;
        rows = [];
        updateBadge();
        dialog.close();
        list.replaceChildren();
        form.reset();
        form.hidden = true;
        setStatus();
        setSaving(false);
      },
    };
  },
};
