# Job report and live location samples — November 30

## Problem

The owner reported that a job report showed **0 recorded samples** while they
were still clocked in, then showed all samples after clock-out. The samples were
already stored; the report read excluded every session without an end timestamp
before it read any points.

## Root cause

`ReportStore.read` treats an open session as `ACTIVE_OR_PROVISIONAL` and skips
the whole session body. That is correct for finalized totals, finalized work
intervals and exports, but it also skipped the session's `location_points`, so
the report map and its measured-sample count stayed empty until stop.

## Change

- `ReportStore.Report` now carries a separate `provisionalPoints` list. Points
  from a still-open session are read within the report range and kept apart from
  the finalized `points` list.
- The native report transport sends `provisionalPoints`; the Dart `WorkReport`
  decodes it and exposes `displayPoints` (finalized plus provisional).
- The report screen counts `displayPoints` and opens the map when only
  provisional points exist. The map keeps finalized markers and traces green
  (`#176b55`) and draws running-session markers, traces and the selected
  accuracy circle in yellow (`#ca8a04`).
- The GPS CSV still uses finalized `points` only, and totals/finalized intervals
  are unchanged.
- `ReportingTest` proves provisional points are visible, absent from the GPS
  CSV, and move into finalized points after stop. `business_report_test.dart`
  proves the report map opens with zero finalized points and one live sample.
  `report_map_live_test.dart` proves the yellow provisional marker and the green
  finalized marker render together.

## Validation

No local build, test, formatter, or analysis ran on this VM. The exact-head
GitHub Actions run for the pull request is the required source validation.
Owner-device confirmation that the report updates while clocked in remains
pending.
