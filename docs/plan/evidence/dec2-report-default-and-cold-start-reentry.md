# December 2 report default range and cold-start re-entry

Product contract: [app_plan.md](../../../app_plan.md)

- Code PR: [#125](https://github.com/centerionware/Clockrove/pull/125), branch
  `fix-report-default-and-grace-departure`, based on `main` `16c10c1e` and
  merged as `7b48b842` at 2026-12-02T03:31Z. Two commits: `690518a6` starts work
  reports at the first unsettled item, and `3686aba2` keeps automatic departure
  through a known cold-start re-entry. Final head `3686aba2`.

## Report default range

- Work reports previously opened at the first day of the current month, hiding
  older work that had no invoice or an unpaid invoice. The initial range is now
  derived natively from invoice time/task claims and each invoice's latest
  payment balance.
- A finalized session with no claim contributes its remaining unclaimed start; an
  unbilled gap inside a partially claimed session contributes the gap start. Work
  on an unpaid or partially paid invoice keeps its claim in range. A fully paid
  invoice counts as coverage, so its session and task claims are skipped.
- A billable completed task contributes its completion date when it has no claim
  or its claim belongs to an unpaid/partially paid invoice. Voided invoices and
  released claims are ignored.
- The date is formatted in the report timezone, so the default is the device
  calendar day rather than a UTC date. When nothing is outstanding the screen
  keeps the current-month fallback.
- A job report scopes the default to that job's sessions, tasks, and invoices;
  the main Reports screen considers all jobs.
- Native `ReportStore.defaultFirstDate` backs the read-only
  `TimerReportDefaults.defaultReportFirstDate` and the `reportContext` response.
  Dart `ReportContext.defaultFirstDate` is nullable so older hosts still fall
  back to the current month.
- Focused synthetic coverage: `ReportingTest.defaultReportStartFollowsEarliestUninvoicedThenUnpaidWork`
  verifies the earliest unsettled date and that paying an invoice advances the
  default; `defaultReportStartUsesTheDeviceCalendarDay` verifies timezone day
  boundaries; `defaultReportStartCanBeScopedToTheReportJobs` verifies job scope.
  Flutter report tests assert the returned default and the fallback.

## Cold-start re-entry

- Root cause: `GeofenceRegistrationController.prepareRecovery()` ran on the first
  reconcile of every cold process. When the process had been started to deliver a
  callback and a departure candidate was persisted, it wrote
  `RECOVERY_UNCERTAIN` before the already-delivered re-entry could be processed.
  That created review state, suspended affected automation, and blocked the next
  exit from starting grace.
- The method and its `initial` flag are removed, and `GeofenceRuntime` no longer
  calls it. A new process is not uncertainty by itself: the persisted candidate
  keeps its deadline, a known timely re-entry cancels it, and a later exit starts
  normal grace. Boot and wall-clock-change recovery in
  `DepartureAlarmController.recover()` still hold affected departure work for
  review.
- Focused synthetic coverage:
  `GeofencePlatformAdapterTest.processRecoveryKeepsAPersistedDepartureSchedulableWithoutReview`
  verifies a cold process leaves the candidate schedulable with no review; and
  `coldStartedReentryCancelsThePersistedDepartureWithoutReview` verifies an entry
  whose measured time predates process start still cancels the candidate, and a
  following exit schedules grace and finalizes at the original deadline. The
  previous test asserting recovery review was replaced.

## Validation

Exact-head Validate run
[46797900117](https://github.com/centerionware/Clockrove/actions/runs/46797900117)
at final head `3686aba2` passed the required `android` check in 32m05s, including
Dart analysis, Flutter behavior tests, Android debug build, native unit tests,
and the Android document and device stages. The first commit's run `46796679656` was canceled at owner request,
so only the combined head was validated. No local build or test ran on the
owner's VM.

The Cloudflare `Workers Builds: clockrove` check on the PR failed; the same check
also failed on the base `main` head `16c10c1e`. It is unrelated website
infrastructure, not validation of this app change.

## Remaining gates

- Physical-device verification of the 45-minute automatic-departure flow across a
  cold process, a timely re-entry, and the next end-of-day departure. The native
  tests use synthetic membership facts and cannot prove Play Services delivery or
  process-death behavior.
- Owner acceptance of report defaults against older unpaid invoices, a partially
  paid invoice, and job-specific reports on real records. The tests use synthetic
  claims and balances.
