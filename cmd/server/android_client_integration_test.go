package main

import (
	"encoding/base64"
	"fmt"
	"net/http"
	"net/http/httptest"
	"os"
	"os/exec"
	"path/filepath"
	"testing"
	"time"

	"github.com/pquerna/otp/totp"
)

// Runs the actual Kotlin mobile client against real Go auth/MFA/download handlers.
// Opt-in: it requires the Android workstation toolchain and never uses production.
func TestAndroidClientIntegration(t *testing.T) {
	if os.Getenv("GNOTES_ANDROID_INTEGRATION") != "1" {
		t.Skip("opt-in Kotlin/Go integration")
	}
	f := newMobileFixture(t, nil)
	hash, err := hashPassword("Synthetic Android password")
	if err != nil {
		t.Fatal(err)
	}
	mustRecoveryExec(t, "UPDATE users SET password_hash=?", hash)
	privacyHash, err := hashPassword("123456")
	if err != nil {
		t.Fatal(err)
	}
	mustRecoveryExec(t, "INSERT INTO privacy_settings(user_id,code_hash,revision) VALUES(1,?,1)", privacyHash)

	const secret = "JBSWY3DPEHPK3PXP"
	mustRecoveryExec(t, "INSERT INTO mfa_factors(user_id,secret,enabled_at) VALUES(1,?,?)", secret, time.Now())
	for _, code := range []string{"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb", "cccccccccccccccccccccccccccccccc", "dddddddddddddddddddddddddddddddd", "eeeeeeeeeeeeeeeeeeeeeeeeeeeeeeee"} {
		mustRecoveryExec(t, "INSERT INTO mfa_recovery_codes(user_id,code_hash) VALUES(1,?)", recoveryCodeHash(code))
	}
	mustRecoveryExec(t, "INSERT INTO mfa_recovery_codes(user_id,code_hash) VALUES(1,?)",
		recoveryCodeHash("aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa"))
	for i := 1; i <= 205; i++ {
		var archived, trashed any
		if i == 203 {
			archived = time.Now()
		}
		if i == 204 {
			trashed = time.Now()
		}
		mustRecoveryExec(t, `INSERT INTO notes(user_id,title,content,created_at,archived_at,deleted_at,privacy_locked,privacy_hide_title)
			VALUES(1,?,?,CURRENT_TIMESTAMP,?,?,?,?)`, fmt.Sprintf("Synthetic %d", i), "Synthetic body", archived, trashed, i == 205, i == 205)
	}
	mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(2,'OTHER ACCOUNT SECRET','OTHER ACCOUNT SECRET',CURRENT_TIMESTAMP)")
	recoveryIDs := map[string]string{"private": mobileNoteUUID(t, 205), "deleted": mobileNoteUUID(t, 2), "other": mobileNoteUUID(t, 206)}
	f.mux.HandleFunc("/__fixture/recovery-context", func(w http.ResponseWriter, r *http.Request) { writeMFAJSON(w, recoveryIDs) })
	f.mux.HandleFunc("/api/auth/login", loginHandler)
	f.mux.HandleFunc("/api/auth/logout", protect(logoutHandler, true))
	f.mux.HandleFunc("/__fixture/change-after-load", func(w http.ResponseWriter, r *http.Request) {
		mustRecoveryExec(t, "UPDATE notes SET content='Edited after initial load' WHERE id=3")
		mustRecoveryExec(t, "UPDATE notes SET privacy_locked=1,privacy_hide_title=1 WHERE id=4")
		mustRecoveryExec(t, "DELETE FROM notes WHERE id=5")
		mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'New after foreground poll','Incremental update works',CURRENT_TIMESTAMP)")
		writeMFAJSON(w, map[string]bool{"ok": true})
	})
	f.mux.HandleFunc("/__fixture/totp", func(w http.ResponseWriter, r *http.Request) {
		code, err := totp.GenerateCode(secret, time.Now())
		if err != nil {
			http.Error(w, "fixture factor unavailable", 500)
			return
		}
		writeMFAJSON(w, map[string]string{"code": code})
	})
	changed := false
	server := httptest.NewTLSServer(http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		f.mux.ServeHTTP(w, r)
		if r.URL.Path == "/api/mobile/v1/snapshots/page" && !changed {
			changed = true
			mustRecoveryExec(t, "UPDATE notes SET privacy_locked=1,privacy_hide_title=1 WHERE id=1")
			mustRecoveryExec(t, "DELETE FROM notes WHERE id=2")
			mustRecoveryExec(t, "INSERT INTO notes(user_id,title,content,created_at) VALUES(1,'After snapshot boundary','Catch-up works',CURRENT_TIMESTAMP)")
		}
	}))
	defer server.Close()
	root, err := filepath.Abs("../../android")
	if err != nil {
		t.Fatal(err)
	}
	command := exec.Command("./gradlew", ":app:testDebugUnitTest", "--tests", "*LiveMobileIntegrationTest", "--rerun-tasks", "--console=plain")
	command.Dir = root
	command.Env = append(os.Environ(), "JAVA_HOME=/usr/lib/jvm/java-17-openjdk", "ANDROID_HOME=/opt/android-sdk",
		"GNOTES_ANDROID_TEST_URL="+server.URL,
		"GNOTES_ANDROID_TEST_CERT="+base64.StdEncoding.EncodeToString(server.Certificate().Raw))
	output, err := command.CombinedOutput()
	if err != nil {
		t.Fatalf("Kotlin/Go integration failed: %v\n%s", err, output)
	}
	t.Log("Kotlin client passed real TLS login, MFA/recovery codes, paginated snapshot/catch-up, later incremental updates, privacy, deletion, account isolation and logout, plus request-bound local recovery proof/ownership/MFA checks")
}
