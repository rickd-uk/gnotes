# Signed APK upgrade rehearsal

This drill builds baseline commit `34e0c99591e95c4e0974f2ef54cfdf2cae744f4d`
(0.2.5, versionCode 8) and the committed current app. The current-version assertion
is filled from the exported build's versionCode, so future version bumps keep
the exact-version check.
Both use the separate application ID `dev.rickd.gnotes.preview.upgradedrill`
and the label **GNotes Upgrade Drill**. Only identity/label and instrumentation
fixtures differ from the committed app sources. Builds use the same local debug
signing key. This verifies Android's signed replacement and UID/Keystore/data
retention on the Pixel; production signing/key custody remains a separate gate.

The baseline creates synthetic data through its actual schema-1 notebook and
schema-2 account-work databases. Its device-wrapped key, private marker file,
preferences nonce, notes, drafts, quarantined partition, retry hold and frozen
request must survive `adb install -r` of the newer APK. Verification opens the
normal database names inside this isolated identity, checks the schema upgrades,
then exercises recovery copies, staged archives and editor buffers after reopen.
It never calls the server. Both fixture tests assert the isolated package name
before opening any paths. The current build also runs the real activity lock test.

From the repository root, run `python3 android/upgrade-drill/prepare.py`. It exports
both source trees to a fresh `/tmp/gnotes-apk-upgrade-*` directory and prints the
directory and exact source commits. It performs no device operations. In each
exported directory, build with:

```sh
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ANDROID_HOME=/opt/android-sdk ./gradlew :app:assembleDebug :app:assembleDebugAndroidTest
```

Run `:app:lintDebug` in the current export as well. Before installation, confirm
the drill package is absent using `adb shell pm list packages
dev.rickd.gnotes.preview.upgradedrill`; stop if it already exists and inspect it.
Use the SDK's `aapt2 dump badging` to verify the two application IDs and versions,
and `apksigner verify --print-certs` to confirm both app APKs have the same valid
certificate. Never substitute the owner's normal package into these commands.

Install the baseline app APK and its instrumentation APK from the baseline export,
then seed it:

```sh
adb shell am instrument -w -e class dev.rickd.gnotes.testing.BaselineSeedTest dev.rickd.gnotes.preview.upgradedrill.test/androidx.test.runner.AndroidJUnitRunner
```

Require `OK (1 test)` before continuing. Use `adb install -r` for the current app
APK and current instrumentation APK; do not clear data or uninstall between builds.
Run both post-upgrade checks, requiring each to pass:

```sh
adb shell am instrument -w -e class dev.rickd.gnotes.testing.ApkUpgradeVerificationTest dev.rickd.gnotes.preview.upgradedrill.test/androidx.test.runner.AndroidJUnitRunner
adb shell am instrument -w -e class dev.rickd.gnotes.security.MainActivityLockTest dev.rickd.gnotes.preview.upgradedrill.test/androidx.test.runner.AndroidJUnitRunner
```

After all checks pass, remove only the two drill packages created by this run:

```sh
adb uninstall dev.rickd.gnotes.preview.upgradedrill.test
adb uninstall dev.rickd.gnotes.preview.upgradedrill
adb shell am start -n dev.rickd.gnotes.preview/dev.rickd.gnotes.MainActivity
```

On failure, preserve the drill installation for inspection. This test does not
claim coverage of abrupt power loss, physical full-storage, every historical APK,
or a future production signing-key transition.

## Optimized release variant

`python3 android/upgrade-drill/prepare.py --minified` exports the same baseline
and a current build with `testBuildType = "release"`. Only in that temporary
export, the release variant uses the debug signing configuration so the real
signed replacement can be rehearsed without a production key. R8 optimization
stays enabled and the production release source set is unchanged.

The export also applies `retain-test-api.gradle`. Before app shrinking, R8
TraceReferences generates member-level keep rules from the instrumentation's
actual bytecode and dependencies. These rules retain the names and members of
the API the separate test APK calls, including `androidx.tracing.Trace`. Preserving
names also covers Kotlin default-interface bridges that mapping alone can miss. Without
them, the runner can crash before discovering tests because app R8 has removed
or merged shared dependency classes. The generated rules are at
`app/build/upgrade-drill-test-api.pro` and apply only to the temporary drill app.
TraceReferences reports missing definitions as visible warnings: current test
dependencies reference hidden instrumentation methods, desktop JavaBeans and
the compile-time Error Prone enum. These warnings do not replace device checks.

This is an optimized **instrumentation-compatible rehearsal**, with extra API
retention for tests. Passing it does not prove that the unmodified production
release's exact shrinking configuration works. Keep startup/runtime checks on
the ordinary release separate; do not copy the generated rules into production.

Build the baseline as above. In the current export use:

```sh
JAVA_HOME=/usr/lib/jvm/java-17-openjdk ANDROID_HOME=/opt/android-sdk ./gradlew :app:assembleRelease :app:assembleReleaseAndroidTest :app:lintRelease
```

Current APK paths become `app/build/outputs/apk/release/app-release.apk` and
`app/build/outputs/apk/androidTest/release/app-release-androidTest.apk`. Apply the
same identity/certificate verification, baseline seeding, replacement, post-upgrade
checks and cleanup. The single `EditorBufferProcessTest` instrumentation fixture
is excluded from this export because it requires a service in `src/debug`; no
debug-only service is added to the release app. Other instrumentation sources are
compiled against the release variant. R8 mapping files stay in the temporary
build's outputs for diagnosing optimized stack traces. This does not configure
production signing in the repository or change the owner's installed preview.
The export applies `release-test-rules.pro` only to instrumentation: it suppresses
the compile-time JDK enum referenced by Error Prone annotations in test dependencies,
matching R8's generated missing rule. Production app keep rules are unchanged.

If resuming an existing failed optimized drill, preserve its data. Rebuild and
replace only the current app/test APKs with `adb install -r`, then run verification
and the activity lock test. Do not reinstall/seed the baseline or clear data.
