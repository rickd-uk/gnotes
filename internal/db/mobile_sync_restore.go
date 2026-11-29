package db

import (
	"context"
	"crypto/rand"
	"database/sql"
	"errors"
)

// PrepareMobileRestore operates ONLY on an offline/staged restore candidate.
// It does not migrate the application schema or change notes/accounts/versions.
// A pre-mobile backup gets its first epoch when normal startup migrates it.
// The caller must checkpoint/close this database before publishing its main file.
func PrepareMobileRestore(ctx context.Context, database *sql.DB) (string, error) {
	tx, err := database.BeginTx(ctx, nil)
	if err != nil {
		return "", err
	}
	defer tx.Rollback()
	rows, err := tx.QueryContext(ctx, `SELECT name FROM sqlite_master WHERE type='table' AND name IN
		('mobile_sync_state','mobile_sync_snapshot_items','mobile_sync_snapshots',
		'mobile_sync_receipts','mobile_sync_receipt_keys')`)
	if err != nil {
		return "", err
	}
	tables := map[string]bool{}
	for rows.Next() {
		var name string
		if err := rows.Scan(&name); err != nil {
			rows.Close()
			return "", err
		}
		tables[name] = true
	}
	if err := rows.Err(); err != nil {
		rows.Close()
		return "", err
	}
	if err := rows.Close(); err != nil {
		return "", err
	}
	if !tables["mobile_sync_state"] {
		return "", nil
	}
	var previous, epoch string
	if err := tx.QueryRowContext(ctx, "SELECT epoch FROM mobile_sync_state WHERE id=1").Scan(&previous); err != nil {
		return "", err
	}
	for epoch == "" || epoch == previous {
		if err := tx.QueryRowContext(ctx, "SELECT "+syncUUIDSQL).Scan(&epoch); err != nil {
			return "", err
		}
	}
	// These names are fixed schema identifiers, never user-supplied SQL.
	for _, table := range []string{"mobile_sync_snapshot_items", "mobile_sync_snapshots", "mobile_sync_receipts", "mobile_sync_receipt_keys"} {
		if tables[table] {
			if _, err := tx.ExecContext(ctx, "DELETE FROM "+table); err != nil {
				return "", err
			}
		}
	}
	result, err := tx.ExecContext(ctx, "UPDATE mobile_sync_state SET epoch=? WHERE id=1", epoch)
	if err != nil {
		return "", err
	}
	if count, err := result.RowsAffected(); err != nil || count != 1 {
		return "", errors.New("restore candidate has no unique sync state")
	}
	if tables["mobile_sync_receipt_keys"] {
		key := make([]byte, 32)
		if _, err := rand.Read(key); err != nil {
			return "", err
		}
		defer clear(key)
		if _, err := tx.ExecContext(ctx, "INSERT INTO mobile_sync_receipt_keys(epoch,digest_key) VALUES(?,?)", epoch, key); err != nil {
			return "", err
		}
	}
	// Retain the download signing key: old signed tokens then report a clear
	// epoch_mismatch rather than a signature error. Epoch binding rejects them.
	if err := tx.Commit(); err != nil {
		return "", err
	}
	return epoch, nil
}
