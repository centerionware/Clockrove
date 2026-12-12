# December 12 widget refresh, Help and language coverage

[Code PR #149](https://github.com/centerionware/Clockrove/pull/149) targets
the branch of [#148](https://github.com/centerionware/Clockrove/pull/148).
The stack includes the quote display and credit receipt workflows. The merge
of the parent at `d18ba495` is recorded in `43eff7d4`.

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
Validation of these changes is pending.
