# System bar insets — November 29

## Problem

On phones that show a back/home/menu bar at the bottom of the screen, parts of
Clockrove rendered underneath it, so controls at the very bottom of a screen
were hard to reach or partly hidden.

## Cause

Clockrove targets API 36, so Android 15 and newer draw the app edge to edge. The
Flutter view reports the system bar insets through `MediaQuery.padding`, but only
13 of 95 screens used `SafeArea`, and `Scaffold` does not reserve the bottom
inset on its own. Every other screen placed its last control under the
navigation bar.

## Change

- `SystemBarSafeArea` wraps the app's navigator through `MaterialApp.builder`, so
  every route, dialog, and sheet reserves the bottom and side system bar insets.
  The top inset stays with each screen's app bar, which already draws behind the
  status bar, so existing edge-to-edge top styling is unchanged.
- Screens that already use `SafeArea` keep working: the root boundary removes
  the padding first, so their inner `SafeArea` adds nothing.
- `invoice_detail_screen` now uses `paddingOf` instead of `viewPaddingOf` for its
  list footer, because the app root already reserves the bar; `viewPadding` is
  not consumed by `SafeArea` and would have produced a double gap.
- `test/system_bar_insets_test.dart` pins the behavior: bottom controls end above
  the navigation bar, side insets stay clear of the display edge, and the status
  bar inset remains available to app bars.

## Validation status

- Local: catalog generation and parity are unchanged (no new user-facing copy);
  no local build or test ran.
- CI: exact-head GitHub Actions run pending. The new widget tests and the
  API 24/35 device journeys must pass before this is called verified.
- Not verified: a physical phone with a three-button navigation bar, and
  landscape navigation placed on the side. Emulator journeys reserve insets but
  do not reproduce an OEM overlay bar.
