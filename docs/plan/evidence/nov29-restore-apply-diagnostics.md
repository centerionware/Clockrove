# Restore apply failure diagnostics — November 29

## Problem

Restoring a backup created with no jobs failed on two devices with only:

```
Error code: native-APPLY_FAILED
Details: The backup could not be applied atomically
```

The same generic text came from eleven different checks, so neither the owner nor
support could tell which row or invariant failed.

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

## Validation status

- Local: catalog parity is unchanged (the wrapper "Details: {detail}" message is
  already in every catalog); no local build or test ran.
- CI: exact-head GitHub Actions run pending. The new cross-device tests must pass,
  or their failure now names the exact table and constraint.
- Not yet reproduced: the owner's exact archive. If the named detail still points
  at a data shape these tests miss, record it here and fix that shape next.
