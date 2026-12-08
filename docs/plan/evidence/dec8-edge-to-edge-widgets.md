# December 8 edge-to-edge and widget reliability

Product contract: [app_plan.md](../../../app_plan.md)

- Code PR: [#137](https://github.com/centerionware/Clockrove/pull/137), branch
  `fix/edge-to-edge`, exact code head `6716f09`, based on `main` after the
  combined-billing merge `d5ef6bf`.
- Scope: address Play's **Edge-to-edge may not display for all users** warning
  and the home-widget failures found in device testing. No database, command,
  backup, billing or report behavior changed.

## Edge-to-edge finding

Clockrove targets API 36, so Android 15+ already applies edge-to-edge and the
Flutter screens handle the resulting insets. The Play warning is a real
backward-compatibility gap: API 24–34 still used fitted windows because
`MainActivity` never enabled edge-to-edge. Flutter's own tracking issue
(flutter/flutter#192921) also recommends a native call.

The fix calls `WindowCompat.enableEdgeToEdge(window)` in `onCreate` and again in
`onPostResume`. The second call is required because `FlutterActivity.onPostResume`
restores the engine's default system-UI flags, which removed the legacy
navigation-bar layout flag on API 24. The pinned `androidx.core:core:1.17.0`
provides `WindowCompat.enableEdgeToEdge(Window)`; the core version bundled by
Flutter predates it.

## Widget findings

The combined widget nested a complete timer `RemoteViews` tree inside the task
layout. On real launchers, a reapply could keep the nested tree's old job label
or running action, even though the committed timer state had changed. Single
timer widgets were not affected because their layout is bound directly.

The combined and task layouts now contain the timer row directly and both are
bound by one `bindTimer` path. This removes the stale nested remote view while
preserving the compact timer widget, the combined timer-plus-task layout, the
task-only layout, large-text behavior and collection scrolling.

Related fixes:

- widget setup is a launcher-owned modal flow and no longer shows the workspace
  bottom navigation; its list reserves the bottom system inset itself;
- all widget surfaces use a transparent fill with a restrained border and text
  shadows instead of the opaque green-grey card;
- device coverage now uses one combined and two single widgets and checks
  clock-in from a single widget, clock-out from the combined widget, clock-in
  from the combined widget, clock-out from a single widget, and two consecutive
  job renames. Every widget must show the same committed timer and new labels.

## Focused coverage

- `EdgeToEdgeDeviceTest.mainActivityUsesTheEdgeToEdgeWindowOnEverySupportedApi`
  verifies transparent status and navigation bars, navigation-bar contrast,
  cutout mode, legacy layout flags and the navigation inset on API 24 and 35,
  and writes `edge-to-edge.png`.
- `WidgetHostDeviceTest.actualTimerActionsWorkWithoutFlutterOrLocationPermission`
  now verifies the three-widget clock-in/out matrix, repeated cross-widget
  refreshes and job-label updates without Flutter or location permission.
- `CompactWidgetTest.everyWidgetSurfaceKeepsTheWallpaperVisibleAndDrawsABorder`
  checks the transparent surface for compact and combined layouts.
- `widget_configuration_test.dart` checks the full app's widget-setup route does
  not contain `WorkspaceNavigation`.

## Validation

GitHub Actions only; no build, test, formatter or analysis was run on the
owner's VM.

- Edge-to-edge commit `be978ac` passed full Validate run
  [47710632715](https://github.com/centerionware/Clockrove/actions/runs/47710632715)
  on API 24 and 35. That run included `EdgeToEdgeDeviceTest` passing on both
  APIs; its first attempt had failed on API 24 because Flutter cleared the
  legacy navigation flag, which led to the `onPostResume` reapplication.
- Widget and navigation changes are at `6716f09`. Exact-head Validate run
  [47983439661](https://github.com/centerionware/Clockrove/actions/runs/47983439661)
  is in progress. This section must be updated with its final result before
  merge.

## Remaining gates

- Physical launcher rendering of transparent Timer, Tasks and Combined widgets
  at compact, expanded, large-text and RTL sizes against light and dark
  wallpapers, including TalkBack.
- Owner-device clock-in/out with one combined and two single widgets, including
  process death and launcher restart.
- Play Console confirmation that the edge-to-edge warning clears after a new
  bundle is uploaded and reviewed. Source and emulator validation do not prove
  a store warning is cleared.
