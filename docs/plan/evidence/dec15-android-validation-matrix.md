# December 15 multi-matrix Android validation

## Summary

[PR #159](https://github.com/centerionware/Clockrove/pull/159) reorganizes the
Validate workflow into a shared toolchain container, one APK build and two
parallel Android matrices on API 24 and 35. Eight Flutter journey jobs start
immediately. Ten shared-APK device jobs join once `android-build` shares the
debug and instrumentation APKs. Dart, localization, formatting, Flutter tests,
release tooling and native unit checks run alongside them. A final `android`
job requires every dependency to succeed.

The owner requires all builds and tests to run in GitHub Actions, never on the
development VM. The published GHCR image contains toolchains and dependency
caches only; application source is mounted and compiled per checkout, never
copied into the image or built during the image build. The wider compatibility
matrix remains disabled.

The matrices are capped at 8 and 10 workers, 18 total, to fit GitHub Free's 20
standard concurrent jobs while the build and check jobs run. All existing
gates remain: API 24 and 35 coverage, localization source parity and audit,
formatting, analysis, Flutter tests, release tooling and version checks, native
release configuration and Java compilation, native unit tests, widget-host
acceptance, financial and document journeys, and distinct evidence artifacts.

## Workflow layout

`.github/workflows/validate.yml` runs on `pull_request` and `workflow_dispatch`.
It has repository-wide `contents: read` and `packages: read` permissions, one
concurrency group per ref with `cancel-in-progress: false`, and pinned action
commits. Build, check and matrix jobs run on `ubuntu-24.04` with a 35 minute
timeout; the final `android` job has a 5 minute timeout.

| Job | Parallelism | Responsibility |
| --- | --- | --- |
| `android-build` | 1 | Pulls the toolchain image, resolves locked dependencies, builds the debug APK and assembles the instrumentation APK. Uploads `android-validation-apks` only when both builds succeed. |
| `dart-checks` | 1 | Host ADB install-policy and suite-policy tests, generated Flutter/Android catalog parity, localization audit export, formatting and formatter patch annotation, analysis, Flutter tests, synthetic UI previews, locked Ruby release tooling and version checks. |
| `native-checks` | 1 | Release plugin registration without artifacts, unsigned release Java compilation, native unit tests, and native test result/`hs_err`/preview export. |
| `flutter-device-journeys` | 4 suites × 2 APIs = 8, `max-parallel: 8` | Flutter integration journey shards with no dependency on `android-build`; each compiles its own entry point and debug signer. |
| `android-device-journeys` | 5 suites × 2 APIs = 10, `max-parallel: 10` | Shared-APK device shards with `needs: [android-build]`. |
| `bypass` | 1 | Runs only for the `skip_android` dispatch input or the `skip-android-validation` PR label and confirms the bypass. |
| `android` | 1 final gate | Requires every matrix and check dependency to report `success` and publishes the delivery status summary. It is the required Protect Main check. |

Evidence-collecting steps in `android-build`, `dart-checks` and `native-checks`
use `continue-on-error: true` so one failure still exports diagnostics, but
each job ends with a `Require all checks` step that exits nonzero if any step
failed. `success()` is never inferred from a continued step. Matrix jobs use
`fail-fast: false` and distinct names such as `API 24 · financial`.

`workflow_dispatch` also accepts an owner-only `prepare_dependencies` input
that resolves a proposed lockfile and exports `proposed-pubspec-lock`, plus
`strict_localization` for the audit. Normal runs use
`flutter pub get --enforce-lockfile`. Dependency resolution is skipped where a
shard only runs prebuilt APKs or shell scripts; API 35 `core` and
`copies-media` resolve dependencies for their Flutter preview steps.

## Matrix suites

Both matrices share the anchored device steps: check out source, start the
toolchain container with KVM access, resolve dependencies when needed, download
the APK artifact only for `android-device-journeys`, run the suite on a fresh
emulator, run the API 35 preview checks beside their producer, and upload the
shard artifact even on failure.

### `flutter-device-journeys`

These shards do not install the shared validation APKs. They uninstall the app
package before each Flutter invocation so Flutter's own debug signer and entry
point cannot conflict, and verify both process exit status and an explicit
result marker:

- `backup-crypto-benchmark`: runs
  `integration_test/backup_crypto_benchmark_test.dart` and requires the
  `BACKUP_CRYPTO_BENCHMARK` and streaming envelope benchmark markers. A
  recognized VM/DDS connection failure during loading may use the single
  pre-test emulator restart; test progress or benchmark output forbids retry.
- `help-credits`: runs `help-navigation` and `job-credits` sequentially with
  the `CLOCKROVE_HELP_NAVIGATION` and `CLOCKROVE_JOB_CREDITS` markers. Both
  invocations are recorded and failure of one still preserves the other's log.
- `combined-billing`: runs `integration_test/combined_billing_test.dart` and
  requires the `CLOCKROVE_COMBINED_BILLING` marker.
- `task-photo-zoom`: runs `integration_test/task_photo_zoom_test.dart` and
  requires the `CLOCKROVE_TASK_PHOTO_ZOOM` marker.

### `android-device-journeys`

All ten shards download the single immutable APK artifact to
`$RUNNER_TEMP/clockrove/validation-apks` with the common `flutter-apk/` and
`apk/androidTest/debug/` layout preserved. `scripts/ci-android-suite.sh`
dispatches non-core suites:

- `core`: installs the shared APKs, grants test-only AppWidgetHost binding
  permission, streams logcat, runs the package-filtered instrumentation suite,
  pulls widget/settings/GPS/invoice artifacts and validates the expected JUnit
  classes and counts. On API 35 it then runs
  `test/invoice_document_preview_test.dart` with
  `CLOCKROVE_DEVICE_PREVIEW=true` against the device-generated invoices.
- `backup-picker` and `backup-memory-benchmark`: delegate to
  `scripts/ci-android-backup-picker.sh` and
  `scripts/ci-android-backup-memory-benchmark.sh`. The API 24 picker preserves
  the legacy checkout and Flutter 3.47.9 exporter fixture.
- `financial`: installs the shared APKs once, then runs `billing`, `payments`
  and `quotes` in order. Each sub-script clears app data, starts logcat, runs
  its instrumentation class, pulls captures and validates its own XML. The
  fresh-data assertion relies on recovery not creating a database when none
  exists; see the [Combined widget evidence](dec15-combined-widget.md).
- `copies-media`: installs the shared APKs once, then runs `copies` and
  `task-media`. On API 35 it then runs
  `test/quote_document_preview_test.dart` with
  `CLOCKROVE_DEVICE_PREVIEW=true` against the device-generated quotes.

## Emulator lifecycle and install recovery

`scripts/ci-android-pdf.sh` owns emulator boot and core-suite execution. It
requires `GITHUB_ACTIONS=true`, validates the API as 24 or 35 and disables core
dumps. It stops stale QEMU processes, requires at least 3 GiB of free runner
temp space, downloads and checksum-verifies the fixed system image
(`x86_64-24_r08.zip` SHA-1 `f6559e1949a5879f31a9662f4f0e50ad60181684`,
revision 8; `x86_64-35_r02.zip` SHA-1
`2d857d170c0d1b827149565da34b3383e5306f7f`, revision 2), registers it with
the pinned SDK manager and creates a Pixel 2 AVD with `hw.keyboard=no` so the
software IME is observable.

The emulator runs headless with `-no-window -noaudio -no-boot-anim -no-snapshot
-gpu swiftshader_indirect -memory 2048 -cores 2 -feature -Vulkan`. Readiness
requires `sys.boot_completed=1`, package and activity services, the expected
API and three consecutive stable checks. Animations are disabled and the IME
setting matches the task-comment journey. The exit trap captures bounded crash
metadata and the emulator log, stops the device, and deletes that API's system
image, AVD and archive so the runner keeps disk headroom.

`scripts/ci-adb-install.sh` provides bounded install recovery without
trusting a timed-out Binder call:

- APK package and version identity is read with the pinned `aapt` tool before
  recovery. Normal installs receive one bounded retry. Flutter's SDK-internal
  adb invocations are wrapped temporarily to add `--no-streaming`.
- After an ambiguous install timeout, PackageManager must confirm the exact
  package/version is installed or confirm absence in three consecutive probes
  before a retry. The emulator is rebooted only for a known wedged install and
  recovery requires a changed kernel boot ID, the expected API and boot
  completion.
- Flutter integration tests default to a 600 second process timeout and at
  most two attempts. Retry is limited to a timeout before any test progress and
  requires the install-timeout signature; the crypto suite may request one
  emulator restart for a pre-test VM connection failure. A marker is checked
  separately from the process exit code.

`scripts/test-ci-adb-install.sh` and
`scripts/test-ci-android-suite-policy.sh` run as host-only policy checks in
`dart-checks` using `shell: bash`. The suite-policy script parses
`validate.yml` to assert both APIs, the exact 4-suite and 5-suite lists,
`max-parallel` values 8 and 10, 18 total workers and the
`android-device-journeys -> android-build` dependency, then verifies suite
dispatch, markers, failure propagation and locking of the 8+10 matrix shape.
`scripts/test-ci-android-suite-policy.sh` runs from
`scripts/test-ci-adb-install.sh`.

## Published toolchain image and container boundary

`.github/actions/toolchain/action.yml` is the consumer:

- It logs in to GHCR with the read-only workflow token, removes unused hosted
  runner SDK/dotnet/GHC/Boost directories, and requires
  `ghcr.io/centerionware/clockrove-android:latest`. Pull failure is a hard
  error naming the protected publisher branch; it never falls back to hosted
  toolchain installs.
- It records the pulled image digest in the step summary and output and fails
  clearly if the image is stale: embedded `/opt/clockrove-install.sh` and
  `/opt/clockrove-emulator.sh` must byte-match the checked-out action scripts.
- It starts one persistent `clockrove` container per job, mounts the workspace
  and runner temp directory, passes only the GitHub environment needed by
  nested steps, adds `--device=/dev/kvm` only for emulator jobs, configures Git
  `safe.directory`, and copies the checked-out Gradle init scripts into the
  container Gradle home.

Every normal step uses the default shell `bash scripts/ci-exec.sh {0}`.
`scripts/ci-exec.sh` refuses to run unless the container started, forwards the
selected step environment and GitHub command files to `docker exec`, and
restores workspace and temp ownership after each step so the runner can upload
and clean root-created outputs. Steps declaring `shell: bash` intentionally run
on the host: the synthetic ADB policy checks, Ruby release tooling after
`ruby/setup-ruby`, and the bypass/failure/final summary steps.

The image is built only from the protected `bootstrap/android-toolchain`
branch's `.github/workflows/android-toolchain.yml` and toolchain action files.
That publisher:

- builds from a pinned Ubuntu 24.04 base with a named JDK build context for
  Temurin 17.0.17+10, pinned Flutter 3.50.1, Android command-line tools 24.0,
  platform 36, build tools 36.0.0, NDK 28.2.13676358, emulator 37.1.11,
  platform tools 37.0.1 and Gradle 9.5.0 with checksum checks;
- warms Pub, Gradle and Robolectric caches through a manifest-only temporary
  project, never copies application source into the image, never builds the
  application or its tests during image build, and verifies no debug keystore,
  Docker credentials or warm project remains;
- checks out `main` separately and validates the built image before pushing
  with offline locked dependencies, release config, unsigned release Java
  compilation, debug APK and instrumentation APK assembly;
- pushes only after validation, records the registry digest, then runs a
  separate `verify-pull` job with only `packages: read` to pull and check the
  published tag. Its trigger is a manual dispatch or path-filtered push on the
  protected branch and its jobs require the exact repository, protected ref
  and owner actor.

At this evidence update the publisher run
[49493726817](https://github.com/centerionware/Clockrove/actions/runs/49493726817)
passed on `bootstrap/android-toolchain` commit
`dc1c5c24b54760568be919b6d1d0ec2015b584a2`: publish 14m19s and clean pull
verification 2m28s. The verified `latest` digest is
`sha256:5e19f1eac8e8366a3da1685726baa7a1dfaa8343278fe7c095527d3ee8aecb98`.
The image contains Java 17.0.17+10, Flutter 3.50.1, Android SDK 36/build tools
36.0.0/NDK 28.2.13676358, platform tools 37.0.1, emulator 37.1.11, Gradle
9.5.0 and warmed Pub/Gradle/Robolectric caches without app source or APKs.

## Evidence and current passing run

Each matrix shard uploads a distinct one-day artifact named
`android-suite-${suite}-api-${api}` containing
`build/device-test-results/api-${api}`, `build/native-ui-preview/pdf-api-${api}`
and `build/invoice-viewer-preview`, even on failure. Other artifacts preserve
the localization audit, formatter patch, synthetic UI previews, native test
results/`hs_err` logs and proposed lockfile. Failures are recorded with
annotations and a step-summary list of missing files or failed suites while the
original failure still exits nonzero.

On final head
[`67fc17bc`](https://github.com/centerionware/Clockrove/commit/67fc17bc876d5053cd616c697c3da27b904d15d4),
[Validate run 49501909615](https://github.com/centerionware/Clockrove/actions/runs/49501909615)
completed successfully on December 15 from 08:53:38 UTC to 09:09:29 UTC. All
22 executed jobs succeeded; `bypass` was skipped. About 3 seconds were queue
time, `android-build` took 5m24s, the device phase ran from 08:59:07 to
09:09:15 UTC (10m08s), and end-to-end elapsed time was 15m51s. The roughly
10-minute target is not yet met; measure queue, build, device and end-to-end
separately rather than summing overlapping parallel jobs.

All 18 device shards passed, including the eight Flutter journeys, ten
shared-APK suites, both API 35 preview checks, API 35 financial in 9m37s, and
the final `android` gate in 7s. The earlier migrated run `49496716801` exposed
the literal-anchor `grep -Fc '^flutter 24 '` bug in the suite-policy test; regex
counting and the Android 15 fresh-data recovery guard were corrected in
`67fc17bc`. The separate Cloudflare Workers build check continues to fail
independently of Validate. Physical affected-launcher acceptance remains open;
see the [Combined widget evidence](dec15-combined-widget.md).

## Maintaining the system

Keep matrix changes coordinated across `validate.yml`, suite dispatch in
`scripts/ci-android-suite.sh`, orchestration in `scripts/ci-android-pdf.sh`,
the per-suite scripts and the policy checks. Preserve the 8+10 job shape unless
updating the policy test and explaining the concurrency budget. Keep toolchain
images free of application source and builds. Toolchain script changes require
republishing from the protected publisher branch before validation passes its
stale-image check. Keep PR validation read-only: only the protected publisher
may request `packages: write`.
