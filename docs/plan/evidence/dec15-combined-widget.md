# December 15 Combined widget refresh

## M4 status

[PR #159](https://github.com/centerionware/Clockrove/pull/159) addresses a
recurring symptom from [issue #144](https://github.com/centerionware/Clockrove/issues/144).
After a Timer widget starts or stops work, Timer widgets agree with one another
but expanded Combined can keep or return to the previous state.

The owner recalls the widget updating correctly before the transparent
background. The [December 8 change](https://github.com/centerionware/Clockrove/commit/6716f09230ec6c32902a9c2b0cb8770c926f4f75)
also replaced the nested timer with a timer bound directly to the root layout.
Issue #144 was opened on December 10. The [December 13 change](https://github.com/centerionware/Clockrove/commit/cbec6c929dc9b74f0558ce5b31e6b8f24fdceb5c)
kept the adapter identity stable across timer changes. This came after the
initial report. No launcher trace identifies a first failing revision.

PR #159 moves the timer into the first row of the task list so a collection
reload fetches the current timer too. A host that misses the reload can still
display a cached row. The timer can scroll out of view with the tasks.
Compact Combined still uses the standalone timer.

## Earlier validation failures

[Validate 49435525918](https://github.com/centerionware/Clockrove/actions/runs/49435525918)
on `0bbaf59e` passed the localization audit and parity, Dart checks, Android
build and native unit tests. Both API 24 and 35 reported two failures in the
31 case instrumentation suite.

- Both screenshots showed the correct running job and the different configured
  task filter. The host check searched for the timer from the widget root.
  The new row must be accessed through the attached list child.
- The final task is at position 30 after adding row zero. The host check still
  expected position 29. The task identifier still ends in 29.

[Correction c409d68d](https://github.com/centerionware/Clockrove/commit/c409d68d19dc4655aa8e974b28fca4524f0dbd59)
updates the host lookups, verifies the replacement task title and routes
collection taps through one template with explicit actions. Stop checks the
displayed session. Start checks the current widget binding. The original
failed run stopped before exercising those taps.
[Validate 49451155367](https://github.com/centerionware/Clockrove/actions/runs/49451155367)
on this revision completed after the earlier snapshot and was superseded by
the final passing head. No local builds or tests ran.

## Passing validation

[Validate 49501909615](https://github.com/centerionware/Clockrove/actions/runs/49501909615)
passed on the final head
[`67fc17bc`](https://github.com/centerionware/Clockrove/commit/67fc17bc876d5053cd616c697c3da27b904d15d4).
The run started at 08:53:38 UTC and finished at 09:09:29 UTC. All 22 executed
jobs succeeded; `bypass` was skipped.

- `android-build` passed in 5m24s and shared the debug and instrumentation
  APKs with the device matrix.
- `dart-checks` passed in 6m6s, including bounded ADB install policy checks,
  generated localization catalog parity, localization audit export, formatting,
  analysis, Flutter tests and locked Ruby release/version checks.
- `native-checks` passed in 6m14s, including release configuration and Java
  compilation, native unit tests, and export of native results and previews.
- All 18 device shards passed on API 24 and 35: the eight Flutter journey
  shards (`backup-crypto-benchmark`, `help-credits`, `combined-billing`,
  `task-photo-zoom`) and the ten shared-APK shards (`core`, `backup-picker`,
  `backup-memory-benchmark`, `financial`, `copies-media`). This includes the
  Combined widget host checks on both APIs and API 35 financial in 9m37s.
  Every shard retained its own evidence artifact.
- The final `android` gate passed in 7s after every dependency succeeded.

### Validation corrections

The migrated run on `2bc5d3c6` (`49496716801`) exposed two remaining failures
that were corrected in `67fc17bc`:

- `scripts/test-ci-android-suite-policy.sh` used `grep -Fc '^flutter 24 '`,
  treating the `^` anchor literally. Regex counting now verifies both grouped
  Flutter suite dispatches.
- Android 15 delivers `BOOT_COMPLETED` whenever an app leaves the stopped state
  after `pm clear`. `DepartureRuntime` now skips recovery when `clockrove.db`
  does not exist, preventing an empty database and production singleton from
  racing the financial test's legacy-schema seed. Native test
  `recoveryWithoutDatabaseDoesNotCreateOne` covers the guard.

### Android toolchain image

[Publisher run 49493726817](https://github.com/centerionware/Clockrove/actions/runs/49493726817)
succeeded on protected branch commit `dc1c5c24b54760568be919b6d1d0ec2015b584a2`
(`bootstrap/android-toolchain`): the publish job passed in 14m19s and the clean
`packages: read` pull verification passed in 2m28s. The verified image
`ghcr.io/centerionware/clockrove-android:latest` has digest
`sha256:5e19f1eac8e8366a3da1685726baa7a1dfaa8343278fe7c095527d3ee8aecb98`.
It contains Java 17.0.17+10, Flutter 3.50.1, Android SDK 36, build tools
36.0.0, NDK 28.2.13676358, platform tools 37.0.1, emulator 37.1.11 and Gradle
9.5.0 with warmed Pub, Gradle and Robolectric caches, without app source or
APKs. Validate consumes the published tag, reports its digest and fails if the
image is unavailable or stale; the publisher remains on its protected branch.

## Remaining evidence

The host assertions can succeed at the first matching frame. On the affected
launcher, configure Timer for job A and expanded Combined for job B. Use only
Timer for both clock actions. Keep Combined visible through the scheduled
refreshes at 750 ms, 3 s and 10 s after each action. Verify A and advancing
elapsed time while running, then B and no elapsed time after stopping. The
task filter should remain B. Repeat with an empty and a populated list.

The API 35 failure capture showed 00:10 at the end of a roughly 30 second wait.
API 24 showed 00:30. One frame cannot establish whether the clock kept ticking.
Launcher acceptance, including sustained state after the final refresh, is open.
