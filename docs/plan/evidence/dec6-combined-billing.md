# December 6 combined hourly and per-task billing

Product contract: [app_plan.md](../../../app_plan.md)

- Code PR: [#135](https://github.com/centerionware/Clockrove/pull/135), branch
  `feat/combined-billing`, based on `main` `49eecef`. Final code head
  `4870df0`. The PR is open and has not been merged.
- Scope: add `COMBINED` as a third billing mode, select it as the default for
  new jobs, override it per job, and allow accepted quotes to plan and bill a
  combined job. Hourly remains the default.

## Behavior

### Settings and persistence

- Main Settings has a **Default billing mode** choice of hourly, per task, or
  hourly plus per task. New jobs copy the saved default into their own
  `billing_mode`; existing jobs keep their current mode.
- Job settings always show the three explicit modes. Changing a job's mode does
  not rewrite its hourly rate, tax, minimums, tasks, sessions, quotes or issued
  documents.
- Schema 18 adds `app_settings.default_billing_mode` with an hourly default and
  widens `jobs.billing_mode` to accept `COMBINED`. The jobs table is rebuilt to
  replace its check constraint while preserving `job_money`,
  `job_invoice_billing_policy`, `job_location_recording`, foreign keys and
  cascade children.
- Settings revision payloads and schema-16/17 backup settings rows receive the
  explicit `default_billing_mode` value during their staged migrations, so
  merge projections remain comparable.

### Reports and invoices

- An hourly job bills finalized selected time. A task job bills completed
  billable task quantities at their unit prices. A combined job bills both.
- The combined invoice amount is the hourly charge plus the task subtotal and
  the task minimum-fee adjustment, if any. The hourly charge uses the selected
  hourly policy (minimum hours then exact time, or round total time up to the
  next hour). The hourly minimum applies only when time was actually selected;
  a combined invoice with tasks but no time has no fabricated hourly minimum.
- The task minimum fee is computed against the selected task subtotal before
  the hourly share is added. It is shown as its own adjustment line. Tax still
  applies once to the invoice subtotal.
- Combined preview and issued documents show finalized-work lines and task
  lines together. Issued snapshots freeze the mode, hourly policy, minimums,
  billed hours, task minimum adjustment, exact duration, prices, tax and
  currency.
- Work reports return a combined total using the exact-duration hourly share
  plus completed task prices. The invoice preview applies the configured hourly
  and task minimum policies; reports continue to distinguish actual duration
  from billed hours.
- Invoice coverage reserves both the selected time segments and task IDs.
  Already claimed sessions, tasks, gaps and paid work are excluded by the same
  native coverage rules used by the other modes.

### Quotes

- Quote scope groups keep every line visible. A quote with exactly one agreed
  hourly rate plus fixed items offers a `COMBINED` group containing those lines.
  Multiple distinct hourly rates remain split into separate groups so a combined
  job never guesses which rate applies.
- Native scope application revalidates the accepted revision, price precision,
  line kinds, a single hourly rate, task identities, customer/tax/rate
  differences and existing mappings before committing. Creating a new job from
  a mixed scope stores `COMBINED`; an existing combined job may accept a
  compatible hourly-only or task-only mapping.
- Quote-to-invoice review reads the job's actual mode. A combined job bills the
  selected finalized time and completed mapped tasks together, using accepted
  or explicitly chosen current prices/tax, and records the same exclusive time
  and task claims as an ordinary combined invoice.
- Quote documents themselves remain unrounded estimates without invoice minimum
  adjustments. The invoice created from accepted actual work uses the current
  invoice policy, including hourly and task minimums, and displays those
  adjustments.

### Localization and accessibility

- The mode label, default-mode control, job help text, report labels and quote
  combined-mode guidance are in the Flutter catalogs across all 17 registered
  locales. Generated Flutter and Android catalogs pass their parity checks.
- The job mode control remains a labeled choice group under the existing
  `job-billing-mode` semantics identifier. The main default-mode control keeps
  its label, helper text and dropdown accessibility semantics.
- No user-entered job, customer, quote or task text is rewritten by the mode
  change.

## Automated coverage

- `CombinedBillingSchemaTest.schemaSeventeenUpgradeWidensModesAndKeepsCascadeChildren`
  verifies the schema-18 table rebuild and preserved child rows.
- `BusinessCommandsTest.defaultBillingModeAppliesToNewJobsAndCombinedJobsPersist`
  verifies default inheritance and per-job persistence.
- `InvoicePreviewTest.combinedBillingAddsFinalizedTimeAndTasksWithTheirOwnMinimumFee`
  verifies the combined subtotal and separate task minimum adjustment.
- `InvoicePreviewTest.combinedBillingOnlyAppliesTheHourlyMinimumWhenTimeWasWorked`
  verifies that tasks alone do not trigger an hourly minimum.
- `QuoteScopeTest.unacceptedAndUnconfirmedScopesRejectAndMixedAcceptedScopeCreatesCombinedWork`
  verifies native revalidation and a combined job created from mixed lines.
- `QuoteScopeTest.quoteInvoiceCombinedReviewBillsAcceptedTimeAndTaskPricesTogether`
  verifies combined quote invoicing with accepted prices.
- `ReportingTest.combinedModeReportsHourlyAndTaskComponentsTogether` verifies the
  report total.
- `BackupImportSchemaMigrationTest.schema17AddsDefaultBillingModeToSettingsAndRevisionPayloads`
  verifies schema-17 backup staging to 18.
- Flutter tests cover saving the main default, the per-job combined choice, and
  offering a combined quote group only when exactly one hourly rate is present.
- `integration_test/combined_billing_test.dart` saves combined as the new-job
  default through the native API, checks job inheritance and override, seeds one
  completed priced task and one finalized hour, then verifies the native report,
  invoice preview lines and subtotal, and the prepared invoice total.

## Validation

Exact-head Validate run
[47695517689](https://github.com/centerionware/Clockrove/actions/runs/47695517689)
at `4870df0` passed the required `android` check in 39m56s:

- formatting, analysis, generated Flutter/Android catalog checks and localization
  audit;
- 419 Flutter behavior tests passed with 14 skipped;
- Android debug and release-aware builds;
- 848 native unit tests with zero failures, errors or skips;
- every real Android journey on API 24 and API 35, including `combined-billing`,
  `quotes`, `backup-picker`, `backup-memory-benchmark`, `billing`, `copies`,
  `payments`, `task-media` and `help-navigation`;
- the actual-document viewer and locked release tooling.

The combined journey printed its marker on both APIs. No local build or test ran
on the owner's VM.

## Android 24 quote-field flake repair

The first complete head `328dec5` passed every journey except API 24 `quotes`,
which timed out because the focused unit-price field did not publish
`ACTION_SET_TEXT` after the IME opened. This was an instrumentation interaction,
not an app failure; API 35 passed the same journey and the native quote tests
passed.

At `4870df0`, `QuoteBillingDeviceTest.enter` waits eight seconds for the normal
`ACTION_SET_TEXT` path, then falls back to real key events: it clears the field,
types through `sendStringSync`, and verifies the resulting text before continuing.
This preserves real input coverage instead of rerunning until the accessibility
action appears. The rerun at the final head passed API 24 and API 35 `quotes`.

The earlier backup journey failures were caused by the Dart archive codec still
rejecting native schema 18. `2660dca` raised the codec's current schema to 18, and
`328dec5` made the future-schema rejection test use `latestSchemaVersion + 1`.
Both backup journeys then passed on both APIs.

## Remaining gates

- PR #135 remains open for owner review and merge. These results are CI evidence,
  not a merged-main or Play-delivery result.
- The combined quote path has native transaction coverage and Flutter grouping
  coverage. The real Android quote journey does not yet exercise the combined
  quote path; a dedicated real-device combined quote-to-job-to-invoice journey
  remains open. The direct combined settings-to-report-to-invoice journey
  does pass on API 24 and 35.
- Owner review of the three-mode control and combined quote/report screens on a
  physical device remains separate from emulator validation.
- The Cloudflare `Workers Builds: clockrove` check failed on this PR head and also
  on the base `main` head `49eecef`. It is unrelated website infrastructure and
  is not app validation.
