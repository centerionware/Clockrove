# December 9 job credit corrections

Product contract: [app_plan.md](../../../app_plan.md)

- Code PR: [#141](https://github.com/centerionware/Clockrove/pull/141), branch
  `feature/job-credits-ud`, exact code head `28bab3e`, based on `main` after the
  per-job credit merge `ee21eb4`.
- Scope: let an owner edit or delete a credit entry that has not been applied,
  lock applied entries, align the invoice PDF balance due with the total, and
  move credit metadata to schema 20. No timer, geofence, account, server,
  analytics or task-timer behavior changed.

## Editing and deleting

Tapping a credit row opens a bottom-sheet menu with **Edit credit** and
**Delete credit**. The row keeps the record-button affordance through a
trailing overflow icon, and the menu is reachable from the whole row.

- Edit opens the existing credit form prefilled with the amount, received time,
  method and note. Saving sends a replacement entry; the old row stays in the
  database as history rather than being overwritten.
- Delete asks for confirmation, then removes the entry from the visible ledger.
  The original row is still retained for audit and backup.
- An entry with any amount applied to a live invoice is locked. The sheet shows
  the localized explanation and both actions are disabled. The lock clears when
  the invoice that consumed the credit is voided.

The lock is per entry, not per job. Editing or deleting one unused credit does
not disturb another entry that is already applied. In the device journey, the
earlier $50.00 credit remains applied while a separate entry is edited from
$10.00 to $20.00 and then deleted.

## Ledger and database

Schema 20 adds `job_credit_voids`:

- `credit_id` is the primary key and references the retained `job_credits` row;
- `job_id`, `voided_ms` and the receiving `timezone` record the correction;
- `replacement_credit_id` names the edit replacement, or is the empty string for
  a plain delete. The empty marker keeps every declared column present in
  revision payloads.

Like the other credit tables, the voids table rejects `UPDATE` and `DELETE`
through triggers. The install is idempotent, so fixtures and real 19 → 20
upgrades can run it without an empty namespace.

`JobCreditStore.update` records the replacement and writes the void inside the
same serialized board command. `JobCreditStore.remove` writes only the void.
Conflict strings are `CREDIT_APPLIED` for a locked entry, `CREDIT_UNAVAILABLE`
when the entry is already void or missing, `CREDIT_ID_EXISTS` for a duplicate
replacement ID, and `INVALID_JOB_CREDIT` for malformed input. The Flutter
command maps these to localized messages instead of showing a raw code.

## Applied amounts and availability

Invoice applications remain stored per job and currency, not per entry.
Availability is live credit total minus applications on non-void invoices.
That total is allocated against live entries oldest first by received time,
record time and ID, and the result is exposed as each row's `appliedMinor`.

This projection is also what enforces the lock. A credit consumed entirely or
partly by a live invoice reports a non-zero applied amount and cannot be
rewritten, which prevents an issued document from silently changing its
meaning. Voiding the invoice removes its application from the total, releases
the affected entries, and makes the full remaining credit available to the
next invoice.

The owner verified the release path manually: a $50.00 credit was applied to a
$25.00 invoice, the invoice was voided, and the credit appeared as available and
was applied to the next invoice. That observation matches the automated void
and next-invoice assertions; it is not a substitute for the physical-device
check below.

## Invoice PDF balance due

The invoice PDF already printed a localized **Balance due** line when credits
reduced the total. It now renders in the total's amount column, right-aligned
to the same right edge and directly below the total box, in both the stacked and
multi-line total layouts. The label keeps its currency formatting and all
existing `pdf_balance_due` translations; only placement changed.

## Backup and schema

The backup exporter writes schema 20 and includes the `job_credit_voids`
dataset. The importer maps the table as immutable, registers its revision kind,
and stages 18 → 19 → 20 without changing older archive rows. Voids participate
in conflict grouping, revision identity and job-purge retention, and the Dart
archive codec reports latest version 20. Restoring a voided entry restores the
same retained original, void row and applied amount; it does not start a timer,
apply a credit or enable a geofence.

## Localization

Eight new messages cover the menu, edit title, save-changes label, delete
confirmation, locked explanation, applied subtitle and validation. They were
added to all 17 shipped Flutter catalogs through
`localizations/flutter/<tag>/credits_actions.yaml`; English also feeds the
generated `AppMessage` keys. The catalog generator parity check and the
localization coverage audit passed on the exact head. Owner translation review
remains open.

## Validation

Exact-head Validate run
[48199262173](https://github.com/centerionware/Clockrove/actions/runs/48199262173)
on `28bab3e` passed:

- Dart formatting, analysis and 424 Flutter behavior tests (14 skipped);
- 870 native unit tests with zero failures;
- Android debug and release Java builds, instrumentation APK assembly, and 31
  native instrumentation tests on each of API 24 and API 35;
- all Flutter API 24/35 journeys, including `job-credits`, `billing`,
  `combined-billing`, `payments`, `copies`, `quotes`, `task-media`,
  `backup-picker`, `backup-memory-benchmark` and `help-navigation`;
- actual Android invoice/quote document generation, 14 document and viewer
  preview tests, artifact export, and release tooling/version policy checks.

The `job-credits` journey on both API levels emitted
`credit=true invoice=true remainder=true edit=true delete=true`. It records the
original $50.00 credit, prepares the $25.00 invoice, edits a separate $10.00
entry to $20.00 with an electronic method and note, verifies the replacement and
absence of the superseded row, deletes the replacement, and confirms the
remaining available total is zero while the applied credit stays locked.

The first attempt on `b414f55` failed on Dart formatting, one widget subtitle
assertion and the journey's single-entry assumption. The formatter correction
was applied exactly, the widget assertion now matches the joined subtitle text,
and the journey selects entries by ID rather than assuming the ledger contains
only the new one.

Per the repository working agreement, no builds or tests were run on the local
VM; all results above come from GitHub Actions. Code PR #141 merged into `main`
as merge commit `e88b60d` on 2026-12-09. Physical-device visual review of the
action sheet and PDF balance-due alignment, plus owner translation review,
remain open and are not claimed here.
Cloudflare Workers Builds remains unrelated website infrastructure and is not a
product validation gate.
