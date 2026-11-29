# Online ordering and refresh fix: 0.2.1

## Problem

The owner questioned the download wording and thought the newest displayed note
was from November 8, then confirmed the latest notes were present.

## Cause

The 0.2.0 reader sorted its list alphabetically and updated at sign-in/manual
Refresh only. It lacked note dates and a last-successful-check indicator. These
confirmed implementation gaps made freshness unclear; the owner's confirmation
established that the latest data had reached the phone.

## Fix

The sign-in action is labeled Sign in and loads notes automatically. Active is
the default view; readable notes use newest creation date first with pinned notes
first. Archive/Trash use their own dates. Dates and last-check status are visible.
The resumed online screen polls incremental changes every 15 seconds and checks
immediately on return. Background/hidden screens stop scheduling traffic.

Each page commits its clean cache before the in-memory cursor advances; process
restart always establishes a fresh baseline. Tombstones guard against older
duplicate events, privacy/deletion transitions purge visible content immediately,
and open notes receive updates. Transient failures retain an explicitly stale
committed copy and back off; automatic checks respect server Retry-After.
Identity/auth/epoch/structural errors hide an unsafe baseline. Local editable
notes and backup files remain independent; online writes are not added.

## Prevention and validation

35 ordinary JVM tests, debug/test APK builds and lint (zero errors) passed.
Regression cases cover date ordering, lifecycle polling/stopping, an open note's
edit/privacy transitions, stale-copy labeling, rate limits, and cursor behavior
after failed database commits, including keeping privacy guards after failed disk
writes. The actual Kotlin client passed integration against
the isolated Go TLS server, including post-login edits, privacy changes, new notes
and deletion through the incremental endpoint. No production note data or key was
accessed. Installed with `adb install -r` on Pixel 6a/Android 17, preserving app
data. Six storage/recovery/cache/HTTPS checks and three native screen tests passed
across direct instrumentation runs (nine checks total). Native cases cover MFA
field clearing, privacy revalidation/sign-out, and automatic edit/privacy updates
through the actual resumed-screen lifecycle. The first screen-test attempt failed
in the old transitive Espresso input injector before exercising app code; pinning
the test-only `espresso-core:3.7.0` fixed it. This fix is documented in the
[Android Test release notes](https://developer.android.com/jetpack/androidx/releases/test).
The application APK is unchanged by that test dependency update: SHA-256
`8b60cc198a64a741797d0de15cf8441521b43279804c161a20ea6f35eb36cea6`.
The normal app was reopened successfully after testing. Full reboot/disk-failure
and daily-use synchronization gates remain separate work.
