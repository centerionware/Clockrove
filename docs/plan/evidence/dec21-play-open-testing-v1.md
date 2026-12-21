# December 21 Play open testing and V1.0.0 production promotion

Owner approved production release and requested that every validated main push
publish to open testing first, while version tags promote the already uploaded
open testing bundle to production without building another AAB. The first release
starts both tracks at versionName `1.0.0`; the last previously published
versionCode was `219512456` on closed testing, so sequential allocation had to
continue from `219512457` rather than restarting at `1` (Play rejects lower codes).

## Changes

- `.github/workflows/play-delivery.yml`: main pushes target open testing `beta`.
  Tag `vMMM.mmm.ppp` runs only the `promote` job after verify (no Flutter/Android
  build); it promotes the latest completed open testing release to `production`.
  Both paths share the serialized `play-publishing` queue.
- `fastlane/Fastfile`: `allocate_code`/`deliver_play` are open-testing upload only;
  `promote_play` copies the latest completed `beta` release's `versionCode` to
  `production`, verifies its versionName matches the tag, and commits the Play
  edit with automatic review submission.
- `fastlane/versioning.rb`: versionCode is `1` when Play history is empty, else
  `max published + 1` (removed the seconds-since-2020 floor). Open testing names
  use the `1.0.N` series starting at `1.0.0`; production names come from
  `vMAJOR.MINOR.PATCH`.
- README updated; repository variable `PRODUCTION_READY=true` enabled.

## Validation and delivery evidence

- PR #161 carried the CI/CD change only and used the existing
  `skip-android-validation` label; Validate run 50871638486 passed via the
  `bypass` job. Merged as main commit `c251a7d7`.
- The first main Play delivery run 50871773395 failed the new release version
  test because the initial `1.0.0` name did not match the `1.0.N` regex's
  positive-patch branch; no AAB was uploaded. PR #162 fixed the matcher and was
  merged as main commit `06419dda`; its main delivery run
  [50872109637](https://github.com/centerionware/Clockrove/actions/runs/50872109637)
  attempt 1 hit transient Maven Central HTTP 429 during Gradle resolution before
  upload, and attempt 2 passed. Logs show `Allocated Android versionCode 219512457
  and versionName 1.0.0` and `Updating track 'beta'... Successfully finished the
  upload to Google Play` at 2026-12-21 18:53:42 UTC.
- Lightweight tag `v1.0.0` points at main commit
  `06419ddaaa8b7d3657304923cb09bc3e394fc5e4`. Its Play delivery run
  [50874350921](https://github.com/centerionware/Clockrove/actions/runs/50874350921)
  passed `verify` and `promote` in 37s; `publish` was skipped. Logs show
  `Promoted open testing versionCode 219512457 (1.0.0) to production; review
  approval and availability are separate` at 18:55:14 UTC.

## Remaining external gates

Play review approval and live production availability are not proven by a
successful API promotion; tester installation, physical-device and store-listing
checks remain separate evidence.
