# December 1 geofence auto-handoff and widget grace state

Product contract: [app_plan.md](../../../app_plan.md)

- Code PR: [#123](https://github.com/centerionware/Clockrove/pull/123), branch
  `geofence-auto-handoff`, exact code head `3df1ac2`. The change is based on
  latest `main` after PR #122.
- Behavior: when a uniquely eligible job entry arrives while the running job has
  a pending automatic-departure candidate, the serialized geofence transaction
  finalizes the running session at its recorded exit and starts the arriving job
  at its observed entry. Travel between those boundaries is unassigned. The old
  job's grace remains a re-entry allowance for that job only and does not
  transfer to the new session.
- Safety boundaries: a pending departure is required. Ambiguous or multiple
  eligible arrivals, unresolved review, suppressed or unarmed jobs, and an entry
  observed before the recorded exit leave the session and candidate unchanged.
  Paid-travel/manual-departure mode does not create a candidate, so it does not
  hand off. Manual actions retain precedence.
- Widget/UI: the running Timer and Combined widgets expose a pending departure
  in the native widget snapshot and show the localized grace-end line. The line
  is hidden for idle, settled and review-held sessions. The main timer banner
  also shows the grace-end time. All 17 locale catalogs received the widget
  message and the revised automation safety copy; generated Flutter and Android
  resources were regenerated.
- Focused synthetic coverage:
  - `GeofencePolicyPersistenceTest.uniqueArrivalDuringDepartureGraceHandsOffAtRecordedBoundaries`
    verifies the old session ends at its exit, the new session starts at its
    observed entry, the travel gap is not assigned, and the widget snapshot
    exposes then clears the candidate.
  - `GeofencePolicyPersistenceTest.ambiguousArrivalsDuringGraceKeepThePendingDepartureUnswitched`
    verifies multiple eligible arrivals do not switch or consume the grace.
  - `GeofencePolicyPersistenceTest.arrivalBeforeTheRecordedDepartureCannotOverlapAFutureHandoff`
    verifies an entry observed before the old exit does not create overlap and a
    timely return to the old job still cancels its grace.
  - `CompactWidgetTest.pendingDepartureShowsTheGraceEndOnRunningWidgetsOnly`
    verifies the grace line is visible only for a running widget with a settled
    pending departure.

## Validation

Exact-head Validate run
[46581381784](https://github.com/centerionware/Clockrove/actions/runs/46581381784)
at 2026-12-01T05:34Z had passed the generated-localization check, formatting,
analysis, Flutter behavior tests, synthetic UI previews, Android build, release
Java compilation, instrumentation compilation and native unit tests. The real
API 24/35 PDF, actual-document viewer and device stages were still running. No
local build or test was run on the owner's VM. This is not a completed
validation result; the final run conclusion must replace this paragraph before
merge.

## Remaining gates

- Real Play Services ENTER/EXIT delivery, observed/received time differences and
  Android foreground-service startup under background restrictions.
- Process death, reboot, force-stop, inexact-alarm latency and clock-change
  recovery on a physical device.
- Physical launcher rendering of the grace line at compact sizes, large text,
  RTL languages and TalkBack.
- Owner acceptance of the travel-gap boundary with real location traces. This
  evidence uses synthetic membership facts only.
