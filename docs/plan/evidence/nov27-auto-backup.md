# Automatic backups and large archives — November 27

## Implemented

- Settings configures a SAF folder, daily enable/disable, optional encryption, a
  saved password, manual “Back up now”, and last result.
- Android WorkManager schedules a unique 24-hour periodic worker. The worker
  starts a short-lived headless Flutter engine, reuses the existing immutable
  native snapshot and Dart archive/encryption pipeline, and writes through the
  persisted SAF tree permission. No Activity is required.
- Automatic files use `Clockrove-auto-<UTC timestamp>.clockrove`; a `.partial`
  suffix is used until the write and size check finish, then the document is
  renamed. Partial files are pruned on the next run.
- Retention keeps the newest backup for each of the last 7 days, each of the
  last 4 weeks, each of the last 12 months, and every represented year. Only
  managed automatic files are deleted; manual exports and unrelated files are
  untouched.
- Encryption remains optional. The automatic password is stored encrypted with
  an Android Keystore AES-GCM key so unattended runs can decrypt it. Plaintext
  automatic files are detected during restore and previewed without a password.
- CLKROVE2 v3 uses 64-bit archive lengths and a 64-bit archive bound. The old
  64 MiB/4 GiB caps are gone; the new portable ceiling is 256 TiB of 64 KiB
  frames, limited only by the storage provider and free space. v2 envelopes
  and v1 archives remain readable.

## Repair: headless entrypoint never ran (November 29)

Every “Back up now” attempt recorded `TIMEOUT`, which surfaced as “The last
automatic backup failed: The backup took too long and was stopped.” The worker
engine started, but no Dart ran, and the only evidence was the nine-minute
bridge timeout.

- The `@pragma('vm:entry-point')` worker function lived in
  `lib/auto_backup_worker.dart`, which no app code imports. A release snapshot
  contains only libraries reachable from `main`, so `autoBackupMain` was absent
  and the engine had nothing to run. The entrypoint now lives in the root library
  (`lib/main.dart`) and delegates to `runAutoBackup`.
- The engine is started with the two-argument `DartEntrypoint(bundle, function)`,
  so the bundle and function slots cannot be swapped by a differing third-argument
  order across Flutter versions.
- Dart now reports `workerStarted` before `beginSession`. The worker waits at most
  60 s for that signal and records `ENGINE_UNAVAILABLE` (localized as “Clockrove
  could not start the background backup service.”) instead of a misleading
  timeout, so a future entrypoint or engine regression fails quickly and clearly.
- `AutoBackupEntrypointTest` and the new `AutoBackupWorkerBridgeTest` cover the
  root-library entrypoint and the start/outcome handshake; the Dart worker test
  asserts the new first call and that the root library exposes the entrypoint.
- The `TaskConversationDeviceTest` comment step was flaky: it re-used cached
  accessibility nodes after focus and text changes (actions on a stale Flutter
  semantics node are dropped) and asserted only after a single pass. It now
  re-reads the live field for each strategy, clears a partial attempt before
  retrying, and retries set-text, paste, key events and shell input within a
  bounded deadline with the actual field text in the failure message.

Device/WorkManager validation of this repair remains open until the next exact-head
Android run and an owner check against a real provider.

## Validation status

- Local: `dart format` parsed all changed Dart files; catalog generation and
  catalog parity passed for all 17 locales. No local build or test ran.
- CI/device: exact-head
  [run 46102928746](https://github.com/centerionware/Clockrove/actions/runs/46102928746)
  passed static, Dart, Android/release builds, native tests, and the API 24/35
  device journeys, including plaintext backup selection and transactional restore.
  WorkManager/headless-engine execution, Google Drive SAF behavior, Keystore
  access after reboot, and retention against a real provider are not yet
  evidenced.
- Known limits: Android may delay periodic work under Doze/battery restrictions;
  a force-stop prevents unattended runs until the app is opened; Google Drive
  and the selected filesystem impose their own per-file and quota limits.

## Open acceptance

- Run the Android instrumentation/device journey on API 24 and 35: choose a
  folder, enable plaintext and encrypted plans, run now, force-close, verify a
  scheduled/worker run, and restore both forms.
- Verify a backup larger than 4 GiB on Drive or local storage if the test device
  has enough space; do not claim it from a compile-only check.
- Confirm retention deletes only automatic sets and that an interrupted run
  leaves no restore-visible partial.
