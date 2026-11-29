# Restore apply failure diagnostics — November 29

## Problem

Restoring a backup created with no jobs failed on two devices with only:

```
Error code: native-APPLY_FAILED
Details: The backup could not be applied atomically
```

The same generic text came from eleven different checks, so neither the owner nor
support could tell which row or invariant failed.

## Root cause

The cross-device tests found a real defect behind the generic error. The apply
loop skips rows owned by a job this database has purged, detected by reading
`job_deletions`. It applied the backup's own fence before `entity_heads`, so a
restore of a backup whose jobs were deleted dropped the deleted job's head, and
the applied-state check then rejected the restored fence:

```
The backup could not be applied atomically (job-deletion-fence:0:1:<job>:head-missing)
```

A self-restore never showed this because every row already exists locally. The
purge ids are now captured before the import applies any row, so a restored fence
is not mistaken for a local decision and keeps its revision and head.

## Change

- Every `APPLY_FAILED` path now appends a bounded diagnostic to the existing
  native detail: the failing table and the SQLite constraint for a rejected
  insert, `foreign-key` with the child/parent table for a foreign key check, the
  invariant names for the job deletion fence, the location graph, the revision
  graph, and `state-version`.
- Diagnostics use identifiers and SQLite's constraint text only. They never
  contain row values, file paths, or personal data, and are bounded by the
  existing `safeDiagnostic` filter (single line, 240 characters).
- `BackupImportStoreCrossDeviceTest` restores a backup onto a freshly installed
  database, which the existing self-restore round-trip cannot cover because there
  every insert is skipped. It covers a job-less app and an app whose only job was
  deleted.

## Second failure shape: `location-graph:0:0:3:0:0`

The owner's retry reported three live `location` heads whose `location_points`
row no longer exists. The other four location counters were zero, so the applied
graph was rejected only by that check.

That state is not corruption and not an apply defect. The app prunes samples
past a session's finalized end without writing a deletion revision:
`TimerRepository.applyTimerRows` deletes `location_points` rows with
`measured_ms` after the new end, and `finalizeDepartureRows` does the same for a
finalized departure (`LocationPersistenceTest`
`clockRewindStopPrunesFuturePointsAndLateCallbacksCannotLeaveIdleTrail` relies on
that). The live head therefore outlives its coordinate row on the source device,
is exported as-is, and every restore faithful to that archive reproduces it.

The applied-state check now fails only when the head itself came from the backup
(`entity_heads` revision equals the staged `validation_heads` revision) **and**
the backup also staged a `location_points` row for that entity. That is the real
apply defect shape: the import dropped a sample it carried. Heads the backup
itself has without a point row, and heads a local revision kept, are accepted.
The failure detail now appends the first affected point id.

`BackupImportStoreCrossDeviceTest.restoresABackupWhoseSessionEndPrunedASample`
records a sample, stops before its measured time so the app prunes it, exports,
and restores onto a fresh install, asserting the head survives and the archive is
accepted.

## Validation status

- Local: catalog parity is unchanged (the wrapper "Details: {detail}" message is
  already in every catalog); no local build or test ran.
- CI: Validate run
  [46234812775](https://github.com/centerionware/Clockrove/actions/runs/46234812775)
  passed on exact head `e3420dc` — 321 Flutter tests, 800 native tests (including
  the three cross-device restores), all API 24/35 journeys, the document viewer
  and release tooling.
- Not reproduced: the owner's exact archive. If a retry still fails, the detail
  in `Details:` now names the failing table, constraint, or graph invariant; add
  that shape here and fix it next.
- PR #114 merged as `45ad79c`; PR #115 is based on that main. Validate run
  [46244942075](https://github.com/centerionware/Clockrove/actions/runs/46244942075)
  passed on code head `8db99b3`: formatting, localization audit and parity,
  Dart behavior tests, native unit tests (including
  `restoresABackupWhoseSessionEndPrunedASample`), API 24/35 journeys, the
  invoice viewer, and release tooling. The remaining commit changes these two
  documents only. No local build or test ran.
- Pre-existing and unrelated: the Cloudflare `Workers Builds: clockrove` check
  fails on `main` as well.
