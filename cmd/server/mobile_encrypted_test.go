//go:build cgo && (sqlite_fts5 || fts5)

package main

import "testing"

func TestMobileReadsEncrypted(t *testing.T) {
	runMobileReadTests(t, []byte("0123456789abcdef0123456789abcdef"))
}

func TestMobileDownloadsEncrypted(t *testing.T) {
	runMobileDownloadTests(t, []byte("0123456789abcdef0123456789abcdef"))
}

func TestMobileOperationsEncrypted(t *testing.T) {
	runMobileOperationTests(t, []byte("0123456789abcdef0123456789abcdef"))
}

func TestMobileRestoreEncrypted(t *testing.T) {
	runMobileRestoreTests(t, []byte("0123456789abcdef0123456789abcdef"))
}
