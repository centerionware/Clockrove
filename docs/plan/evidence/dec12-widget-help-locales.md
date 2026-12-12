# December 12 widget refresh, Help and language coverage

[Code PR #149](https://github.com/centerionware/Clockrove/pull/149) targeted
the branch of [#148](https://github.com/centerionware/Clockrove/pull/148).
The stack includes the quote display and credit receipt workflows. The merge
of the parent at `d18ba495` is recorded in `43eff7d4`.

## Passing validation

[Validate run 49005637759](https://github.com/centerionware/Clockrove/actions/runs/49005637759)
passed on [`dd8e3dc3`](https://github.com/centerionware/Clockrove/commit/dd8e3dc3b4ae16631b5a969d40d42863ac7053ef)
on December 12. The stack reached main in
[`db7fd130`](https://github.com/centerionware/Clockrove/commit/db7fd13008fa81e7cedc5840386e73a23684f14e).
The [companion record for #148](dec12-credit-receipts-photos-navigation.md)
documents the features and validation on the parent branch.

- The [Android job](https://github.com/centerionware/Clockrove/actions/runs/49005637759/job/150732447554)
  passed formatting, analysis, generated catalog parity and native unit tests.
  Flutter passed 570 tests and skipped 14. Passing tests included catalog
  keys and placeholders and selecting and saving all 87 locale choices.
- The audit artifact contained 2,609 candidates and no missing base Android
  resource keys. The audit includes technical literals. Human language review
  remains open.
- The main instrumentation suite passed all 31 tests on each of API 24 and
  35, including the widget host timer actions. Both emulators passed Help
  navigation and search, backup crypto, the document picker and backup memory
  checks. All 14 invoice and quote preview tests passed in the separate step.
- The compatibility matrix was disabled in the workflow. The separate
  Cloudflare Workers build reported failure.

The earlier failures below describe intermediate revisions. The passing run
includes the fixes for native resources, the picker and the Flutter runner.

## Combined widget

[Issue #144](https://github.com/centerionware/Clockrove/issues/144) reports
a stale running timer after clock-out and a missing departure notice on the
lock screen. The cause on the affected launcher remains unconfirmed.

Compact and expanded widgets use distinct layout IDs for idle, running and
pending departure states. Idle views stop the chronometer. Pending departure
takes priority over elapsed time. A widget stop refreshes all instances
immediately and reads committed state again after 750 ms. The second refresh
does not repeat the stop or replay a cached idle view.

The host regression starts a different job from the Combined widget's default
and stops it from Timer. It checks the elapsed view, action description and
default job after stopping. Physical launcher and lock-screen acceptance
remains open. Repeat the scenario on the affected launcher and check a
pending departure before and after unlocking.

## Offline Help and language selection

[Issue #143](https://github.com/centerionware/Clockrove/issues/143) includes
Help improvements and language coverage. Search matches words across each
translated title, navigation path and article. The new credit receipt article
shows how to reach the receipt and review its PDF.

Settings offers the device language and explicit overrides. Regional choices
inherit the full base catalog and can override selected wording. The Android
generator follows the regional Flutter overrides for shared messages and
accepts regional native copy for widgets, PDFs and email. Existing generic
Portuguese preferences remain selectable. The platform contract covers
Android home-screen widgets. There is no separate desktop application.

The new translations are AI drafts. Native-speaker review and visual checks
of line wrapping, fonts and bidirectional text on devices and printed documents
remain open. Catalog parity cannot establish language quality.

## Coverage and checks

The [Play Console list](https://support.google.com/googleplay/android-developer/answer/9844778?hl=en)
covers 86 language and regional choices. Keeping generic Portuguese brings
Settings to 87 choices plus the device default. There are 71 full language
and script catalogs and 16 regional variants. The catalogs cover 1,691
Flutter messages. Shared native copy references Flutter keys. Romansh uses
Swiss number formatting, numeric dates and translated Material and Widgets
controls. Some framework defaults, including Cupertino, can use fallback copy.

[Run 48939114292](https://github.com/centerionware/Clockrove/actions/runs/48939114292)
passed native unit tests on an earlier subset of languages. Flutter tests
exposed missing Romansh framework support and incorrect assumptions about
icon placement in Hebrew and Persian. The run was superseded before the
device suite finished.

[Run 48942929445](https://github.com/centerionware/Clockrove/actions/runs/48942929445)
on the first 87-choice revision produced 2,613 audit candidates, including
channel names, date patterns, locale identifiers, internal exceptions and
SQL. The audit reported no missing base Android resource keys. Review found
English defaults for new board columns and the shared task photo label.
The follow-up localizes new boards at creation, preserves existing column
names and uses the translated photo label in the Android share sheet.

## Native language lookup follow-up

[Run 48943725218](https://github.com/centerionware/Clockrove/actions/runs/48943725218)
at `78017471` passed Flutter catalog parity after the Lao invoice placeholder
correction. Flutter reported 570 passed and 14 skipped. The localization audit
reported 2,609 candidates, down four after the board and photo changes.

Two of 879 native unit tests failed. On API 24 and 35, the Hebrew widget
label resolved to English. The follow-up through `9d4b3f09` uses Android's
`iw` and `in` resource directories for Hebrew and Indonesian while preserving
the saved `he` and `id` language tags. The generator and audit use the same
mapping. The original assertions remain in place.

The follow-up also updates deprecated test calls, isolates unavoidable
legacy checks, points synthetic map fixtures at a reserved test host and
pins validation to Android command-line tools 24.0 for SDK XML v4.

## Android 35 backup picker follow-up

[Attempt 1](https://github.com/centerionware/Clockrove/actions/runs/48948566649/attempts/1)
and [attempt 2](https://github.com/centerionware/Clockrove/actions/runs/48948566649/attempts/2)
at `9d4b3f09` passed the native unit suite and the Android 24 picker. Both
reported 570 Flutter tests passed and 14 skipped. On Android 35, the fixture
export succeeded but Android rejected the validation APK with
`INSTALL_FAILED_UPDATE_INCOMPATIBLE`. The installed exporter used a different
signing certificate. The native suite stopped before collecting Android 35
preview images, leaving 14 viewer tests without their inputs.

Code commit `d8767879` removes the exporter on both emulator versions after
copying and checking the synthetic archive. Failed exports also trigger
cleanup. A synthetic CI regression covers the signer change and invalid
archive cleanup.

## Android 35 emulator startup

[Run 48956489710](https://github.com/centerionware/Clockrove/actions/runs/48956489710)
passed native unit tests, the synthetic picker regression and the Android 24
picker. On Android 35, Flutter failed to start the Dart Development Service
while loading the first benchmark. ADB then reported the device offline.
The Android 35 picker and PDF collection did not run. No emulator core dump
was available to establish why the connection dropped.

Commit `8122edf3` waits for stable package and activity services and connects
the crypto benchmark directly to the Dart VM. A recognized VM connection
failure during loading can trigger one emulator restart. Test progress or
benchmark output prevents this retry. The CI regression covers recovery,
repeated startup failure and failure after test execution begins.

## Flutter integration runner correction

[Run 48969145860](https://github.com/centerionware/Clockrove/actions/runs/48969145860)
passed native unit tests, both Android backup pickers and all 14 invoice
and quote preview tests. Both backup memory suites passed after Flutter
automatically replaced the previously installed APK during setup.

Disabling DDS in `8122edf3` introduced a loader failure on Android 24 and 35.
Both crypto benchmarks emitted their measurements, but Flutter could not
subscribe to `integration_test.VmServiceProxyGoldenFileComparator` and
returned exit code 1. The compatibility matrix was skipped.

Commit `dd8e3dc3` restores the default DDS connection and adds a CI check
for flags that disable it. The service readiness checks and single retry
for pre-test connection failures remain. The passing run above confirmed both benchmarks.
