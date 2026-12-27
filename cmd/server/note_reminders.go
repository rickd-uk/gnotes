package main

import (
	"encoding/json"
	"net/http"
	"time"

	"gnotes/internal/db"
)

const activeReminderNote = "user_id = ? AND deleted_at IS NULL AND archived_at IS NULL AND privacy_locked = 0"

type noteReminder struct {
	ID          int    `json:"id"`
	Title       string `json:"title"`
	RevisitDate string `json:"revisit_date"`
}

func registerNoteReminderRoutes(mux *http.ServeMux) {
	mux.HandleFunc("GET /api/notes/reminders", protect(listNoteReminders, false))
	mux.HandleFunc("PUT /api/notes/reminders", protect(updateNoteReminder, true))
}

func listNoteReminders(w http.ResponseWriter, r *http.Request) {
	rows, err := db.DB.QueryContext(r.Context(), `
		SELECT id, coalesce(title, ''), revisit_date FROM notes
		WHERE `+activeReminderNote+` AND revisit_date <> ''
		ORDER BY revisit_date, id`, userIDFromRequest(r))
	if err != nil {
		http.Error(w, "Could not load reminders", http.StatusInternalServerError)
		return
	}
	defer rows.Close()
	reminders := make([]noteReminder, 0)
	for rows.Next() {
		var reminder noteReminder
		if err := rows.Scan(&reminder.ID, &reminder.Title, &reminder.RevisitDate); err != nil {
			http.Error(w, "Could not load reminders", http.StatusInternalServerError)
			return
		}
		reminders = append(reminders, reminder)
	}
	if rows.Err() != nil {
		http.Error(w, "Could not load reminders", http.StatusInternalServerError)
		return
	}
	w.Header().Set("Cache-Control", "no-store")
	w.Header().Set("Content-Type", "application/json")
	json.NewEncoder(w).Encode(reminders)
}

func validRevisitDate(value string) bool {
	if value == "" {
		return true
	}
	date, err := time.Parse(time.DateOnly, value)
	return err == nil && date.Year() > 0 && date.Format(time.DateOnly) == value
}

func updateNoteReminder(w http.ResponseWriter, r *http.Request) {
	id, ok := noteIDFromRequest(w, r)
	if !ok {
		return
	}
	var input struct {
		RevisitDate *string `json:"revisit_date"`
	}
	if err := decodeJSONBody(w, r, &input); err != nil || input.RevisitDate == nil || !validRevisitDate(*input.RevisitDate) {
		http.Error(w, "Supply a revisit date in YYYY-MM-DD format or an empty string to clear it", http.StatusBadRequest)
		return
	}
	result, err := db.DB.ExecContext(r.Context(), "UPDATE notes SET revisit_date = ? WHERE id = ? AND "+activeReminderNote,
		*input.RevisitDate, id, userIDFromRequest(r))
	if err != nil {
		http.Error(w, "Could not save reminder", http.StatusInternalServerError)
		return
	}
	count, err := result.RowsAffected()
	if err != nil {
		http.Error(w, "Could not save reminder", http.StatusInternalServerError)
		return
	}
	if count == 0 {
		http.Error(w, "Note not found", http.StatusNotFound)
		return
	}
	w.WriteHeader(http.StatusNoContent)
}
