# Backend release review: v0.8.0-rc.24

Reviewed November 29, 2026 before release/deployment.

## Issues

No deployment-blocking issue found in the reviewed authentication/CSRF handling,
privacy and ownership resolution, revision checks, idempotent operations, additive
schema migration, signed pagination, or staged restore paths. No browser assets
are changed by this release. This is the server foundation, not a runnable Android
app or proof of Android local durability/conflict recovery.

## Improvements

The implementation adds immutable identities and full note-state sync versions,
content-free change/deletion records, authenticated download/upload endpoints,
durable keyed retry receipts and restore epoch renewal. Restore preparation runs
before service interruption, rejects known live-file aliases, and checkpoints its
candidate before installation. Current token replay cannot reveal historical
private content. Existing browser text revisions remain enforced.

After mobile clients begin using the API, retain mobile-aware restore tooling.
The previous rc.23 image is suitable for immediate initial-deployment rollback
before any mobile client adoption; older restore tools must not install a
mobile-era backup without preparing a new epoch.

## Summary

Local `make check` and `make test-operations` passed, including Go/race/vet,
ShellCheck, real-server SQLite/SQLCipher restore rehearsals and HTTP rejection of
old restored cursors/uploads. Targeted tests cover failed receipts/restores,
concurrent requests, page boundary changes, account isolation and Unicode/digest
compatibility. Release CI and encrypted pre-update backup validation remain the
deployment gates. Android implementation and physical-device validation follow.
