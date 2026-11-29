package main

import (
	"context"
	"errors"
	"flag"
	"fmt"
	"io"
	"os"
	"time"

	"gnotes/internal/db"
	"gnotes/internal/storage"
)

func databaseKey() ([]byte, error) {
	path := os.Getenv("GNOTES_DATABASE_KEY_FILE")
	if path != "" {
		return readDatabaseKey(path)
	}
	if os.Getenv("GNOTES_REQUIRE_ENCRYPTION") == "1" || os.Getenv("GNOTES_VOLATILE_KEY") == "1" {
		return nil, errors.New("database encryption is required; supply GNOTES_DATABASE_KEY_FILE")
	}
	return nil, nil
}

func readDatabaseKey(path string) ([]byte, error) {
	if os.Getenv("GNOTES_VOLATILE_KEY") == "1" {
		if err := storage.CheckVolatileKey(path); err != nil {
			return nil, err
		}
	}
	return storage.ReadKey(path)
}

// Database commands operate on explicit files, never start HTTP, and never
// initialize or migrate the application schema during verification/recovery.
// prepare-restore explicitly renews mobile metadata on an offline staged copy.
func runDatabaseCommand(ctx context.Context, args []string, output io.Writer) error {
	if len(args) == 0 {
		return errors.New("usage: gnotes db keygen|encrypt|snapshot|verify|recovery-test|prepare-restore [options]")
	}
	flags := flag.NewFlagSet("gnotes db "+args[0], flag.ContinueOnError)
	flags.SetOutput(output)
	source := flags.String("source", "", "source database file")
	destination := flags.String("output", "", "new destination file (must not exist)")
	keyFile := flags.String("key-file", os.Getenv("GNOTES_DATABASE_KEY_FILE"), "private database key file")
	if err := flags.Parse(args[1:]); err != nil {
		return err
	}
	if flags.NArg() != 0 {
		return errors.New("unexpected database command arguments")
	}
	if args[0] == "keygen" {
		if *destination == "" || *source != "" {
			return errors.New("keygen requires --output KEY_FILE")
		}
		if err := storage.GenerateKey(*destination); err != nil {
			return err
		}
		fmt.Fprintln(output, "Database recovery key created. Keep a separate offline copy; key contents are never printed.")
		return nil
	}
	if args[0] != "encrypt" && args[0] != "snapshot" && args[0] != "verify" && args[0] != "recovery-test" && args[0] != "prepare-restore" {
		return errors.New("unknown database command")
	}
	if *source == "" {
		return errors.New("database command requires --source DATABASE_FILE")
	}
	if *keyFile == "" && (os.Getenv("GNOTES_REQUIRE_ENCRYPTION") == "1" || os.Getenv("GNOTES_VOLATILE_KEY") == "1") {
		return errors.New("database encryption is required; supply --key-file")
	}
	var key []byte
	if *keyFile != "" {
		var err error
		key, err = readDatabaseKey(*keyFile)
		if err != nil {
			return err
		}
		defer clear(key)
	}
	ctx, cancel := context.WithTimeout(ctx, 10*time.Minute)
	defer cancel()
	if args[0] == "prepare-restore" {
		if *destination != "" {
			return errors.New("prepare-restore modifies a staged --source and does not accept --output")
		}
		info, err := os.Lstat(*source)
		if err != nil || !info.Mode().IsRegular() {
			return errors.New("prepare-restore requires a regular staged database file")
		}
		if live, err := os.Stat(os.Getenv("DATABASE_PATH")); err == nil && os.SameFile(info, live) {
			return errors.New("prepare-restore must target a staged copy, never DATABASE_PATH")
		}
		database, err := storage.Open(*source, key, "rw")
		if err != nil {
			return err
		}
		defer database.Close()
		if err := storage.Verify(database); err != nil {
			return err
		}
		epoch, err := db.PrepareMobileRestore(ctx, database)
		if err != nil {
			return fmt.Errorf("could not prepare staged mobile restore: %w", err)
		}
		if err := storage.Verify(database); err != nil {
			return err
		}
		// Restore scripts publish the main file with rename. Explicitly persist
		// the committed epoch there rather than depending on last-close behavior.
		var busy, frames, checkpointed int
		if err := database.QueryRowContext(ctx, "PRAGMA wal_checkpoint(TRUNCATE)").Scan(&busy, &frames, &checkpointed); err != nil || busy != 0 {
			return errors.New("could not checkpoint staged restore metadata")
		}
		if err := database.Close(); err != nil {
			return err
		}
		file, err := os.OpenFile(*source, os.O_RDWR, 0)
		if err != nil {
			return err
		}
		err = file.Sync()
		closeErr := file.Close()
		if err != nil || closeErr != nil {
			return errors.New("could not sync staged restore database")
		}
		if epoch == "" {
			fmt.Fprintln(output, "Legacy restore candidate verified; startup will initialize a fresh mobile sync identity.")
		} else {
			fmt.Fprintln(output, "Staged restore prepared with a new mobile sync identity. Clients must resynchronize and preserve local edits.")
		}
		return nil
	}
	if args[0] == "recovery-test" {
		if *destination != "" {
			return errors.New("recovery-test does not accept an output file")
		}
		return testDatabaseRecovery(ctx, *source, key, output)
	}
	if args[0] == "verify" {
		if *destination != "" {
			return errors.New("verify does not accept an output file")
		}
		database, err := storage.Open(*source, key, "ro")
		if err != nil {
			return err
		}
		defer database.Close()
		if err := storage.Verify(database); err != nil {
			return err
		}
		fmt.Fprintln(output, "Database integrity and schema verified.")
		return nil
	}
	if len(key) != 32 || *destination == "" {
		return errors.New("encrypt/snapshot requires --key-file KEY_FILE and --output NEW_DATABASE_FILE")
	}
	var sourceKey []byte
	if args[0] == "snapshot" {
		sourceKey = key
	}
	if err := storage.Copy(ctx, *source, sourceKey, *destination, key); err != nil {
		return err
	}
	fmt.Fprintln(output, "Verified encrypted database created; source is unchanged.")
	return nil
}
