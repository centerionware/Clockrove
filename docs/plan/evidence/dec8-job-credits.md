# December 8 per-job credits

Product contract: [app_plan.md](../../../app_plan.md)

> **December 9 update:** credits can now be edited or deleted before they are
> applied, and the invoice PDF balance due is right-aligned with the total.
> Schema 20 adds the immutable `job_credit_voids` ledger. See the
> [December 9 correction evidence](dec9-job-credits-edit-delete.md).

- Code PR: [#139](https://github.com/centerionware/Clockrove/pull/139), branch
  `feature/job-credits`, exact code head `8d8a659`, based on `main` after the
  edge-to-edge and widget merge `1e0847c`.
- Scope: add per-job credits, a job-scoped credits screen, invoice application,
  report balance accounting, a schema migration, and backup support. No account,
  server, analytics or task-timer behavior changed.

## What a credit is

A credit is money a customer has already given a job before an invoice exists.
It is not a payment against an invoice and it is not a discount. Credits were
introduced as an append-only per-job ledger; the December 9 follow-up adds
editing and deletion through immutable void rows rather than rewriting entries.

Each entry records:

- an exact positive amount in the job currency;
- the actual received date and time, defaulting to now;
- the receiving time zone and UTC offset at that instant;
- one of `CASH`, `CHECK` or `ELECTRONIC`;
- optional notes, retained exactly as entered.

The credits screen is reached from the job's own navigation. It shows every
entry as recorded with its received date, payment type, amount, note, and the
current available total. A credit is never displayed as negative. A job with no
credits shows a zero available total and an empty list.

The native command accepts a note up to 4,000 characters for imported or future
surfaces, while the screen uses a 500-character limit.

## Ledger and database

Schema 19 adds two tables:

- `job_credits` stores the entry itself, with no foreign key to `jobs`, so
  purging a job cannot erase financial history. A unique credit ID and an
  `(job_id, received_ms, id)` index support listing.
- `invoice_credit_applications` stores one application per invoice, with the
  invoice ID, job ID, exact amount, currency and application time. The invoice
  reference is a foreign key; the application is created in the same transaction
  as the invoice.

Both tables reject updates and deletes through triggers. The install is
idempotent so old-schema test fixtures and real upgrades can run the 18 → 19
step without assuming an empty namespace.

Credits are available only in the job's current currency. Entries recorded in a
different currency remain visible in the job's credit history but are not
applied to an invoice in the current currency. Changing the job currency does not
convert or rewrite past entries.

## Invoice application

`InvoiceStore.prepareReviewed` applies credits while preparing a normal or quote
invoice. The sequence is:

1. compute subtotal and tax as before and freeze the gross invoice total;
2. select credits available for the job and currency;
3. apply at most the gross invoice total, never a negative amount;
4. store the applied amount on the invoice snapshot as `creditApplied`;
5. compute balance due as `total - payments - credits`.

This preserves the existing tax, revenue and invoice-total meaning. Tax is never
reduced by a credit. The invoice PDF shows a localized **Credit applied** row
after the total rows and a **Balance due** line when the invoice statement has a
balance. The invoice detail screen shows the same applied credit.

A $50.00 credit applied to a $25.00 invoice settles that invoice and leaves
$25.00 available. A later $30.00 invoice consumes the remaining $25.00 and has
$5.00 due. A third invoice then receives no credit. The remainder is carried
through the available-credit ledger, not by mutating the original entry.

Voided invoices release their credit because availability excludes applications
whose invoice is void. A replacement invoice transfers the predecessor's
applied credit, capped by the replacement amount, so splitting or correcting an
invoice does not consume the same credit twice.

## Reports and backups

The business financial report's outstanding amount is the sum of
credit-adjusted invoice balances, so the Reports section shows the lower amount
due after a credit. Invoiced sales and collected tax retain their existing gross
meaning.

Schema 19 is registered in the native snapshot exporter, the Dart backup codec,
the native import feature graph and the import revision mapping. Schema 18
archives migrate to 19 during staging. The new tables participate in revision
heads and conflict/revision identity handling for `job_credit` and
`invoice_credit_application`. Restoring a backup does not start a timer, apply a
credit, or enable a geofence.

## Localization

The credits screen, invoice labels, error messages, accessibility text and PDF
copy use catalog keys. Twenty-two Flutter messages were added to all 17 shipped
locales, and the Android PDF catalog carries the matching
`pdf_credit_applied` resource in every language. The catalog generator parity
check and the localization coverage audit passed on the exact head. Translator
review of the new wording remains part of the open localization acceptance
record; no new hard-coded user copy was introduced.

## Validation

Exact-head Validate run
[48127228541](https://github.com/centerionware/Clockrove/actions/runs/48127228541)
on `8d8a659` passed:

- Dart formatting, analysis and 421 Flutter behavior tests (14 skipped);
- 862 native unit tests with zero failures;
- Android debug and release Java builds, instrumentation APK assembly, and 31
  native instrumentation tests on each of API 24 and API 35;
- all Flutter API 24/35 journeys, including `job-credits`, `billing`,
  `combined-billing`, `payments`, `copies`, `quotes`, `task-media`,
  `backup-picker`, `backup-memory-benchmark` and `help-navigation`;
- actual Android invoice/quote document generation, viewer checks, artifact
  export, and release tooling/version policy checks.

The `job-credits` journey records $50.00, prepares a $25.00 invoice, checks the
$0.00 due and $25.00 remainder, prepares a $30.00 invoice with $25.00 applied and
$5.00 due, and confirms the final available total is zero.

Per the repository working agreement, no builds or tests were run on the local
VM; all results above come from GitHub Actions. The PR is not merged. Physical
device and owner translation review remain open, and are not claimed here.
Cloudflare Workers Builds remains unrelated website infrastructure and is not a
product validation gate.
