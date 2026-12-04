# Clockrove task status

Geofence candidate fix and pending acceptance are tracked in [November 13 regression evidence](docs/plan/evidence/geofence-nov13.md).
Updated 2026-12-02. Product contract: [app_plan.md](app_plan.md).
Statuses describe evidence, not intent.

## December 2 UI overhaul localization

PR #127 includes the six localization repairs through `b60f2ac`. The source changes and outstanding acceptance checks are recorded in the [localization audit](docs/fix_localization.md). Final validation and human translation review remain open.

## December 2 report default range and cold-start re-entry

Code PR [#125](https://github.com/centerionware/Clockrove/pull/125), merged as
`7b48b842`, starts work reports at the earliest work date not settled by a fully
paid invoice instead of the first of the current month, scoped to the selected
job when opened from a job. It also stops treating a cold process as recovery
uncertainty, so a persisted automatic-departure candidate survives a known timely
re-entry and the next exit starts grace; boot and clock-change recovery still
hold affected work for review. Exact-head Validate run
[46797900117](https://github.com/centerionware/Clockrove/actions/runs/46797900117)
passed every stage of the required `android` check. Physical
grace/re-entry/end-of-day evidence and owner checks of older unpaid-invoice report
defaults remain open.

Details: [December 2 evidence](docs/plan/evidence/dec2-report-default-and-cold-start-reentry.md).

## December 1 geofence auto-handoff and widget grace state

Code PR [#123](https://github.com/centerionware/Clockrove/pull/123) implements a
serialized handoff when a uniquely eligible job entry arrives while the running
job has pending automatic-departure grace. The old session ends at its recorded
exit, the new session starts at its observed entry, and the travel gap stays
unassigned. Ambiguous arrivals, review holds, unarmed/suppressed jobs, paid
travel and entries before the recorded exit do not switch. Running widgets now
show the localized grace-end line, and the main timer banner shows the same
time. Exact-head Validate run
[46581381784](https://github.com/centerionware/Clockrove/actions/runs/46581381784)
had passed formatting, analysis, Flutter behavior, Android build, release Java,
instrumentation compilation and native unit tests by 2026-12-01T05:34Z; the API
24/35 device stages were still running, so the run is not yet a completed pass.
Physical Play Services delivery, launcher rendering, process-death/recovery and
owner travel-boundary acceptance remain open.

Details: [December 1 geofence evidence](docs/plan/evidence/geofence-dec1-handoff.md).

## November 30 closed testing delivery and commit release notes

PR #117 now delivers validated main pushes to Play's closed testing `alpha`
track instead of internal testing. Closed testing versionNames use the automated
`0.2.N` series beginning at `0.2.1`, and each submission publishes en-US release
notes from commit subjects since the previous published build. Exact-head Validate
run [46374636823](https://github.com/centerionware/Clockrove/actions/runs/46374636823)
passed with 0 formatting changes, analysis, behavior tests, native tests, API 24/35
journeys, the actual-document viewer, and the release-version and release-note
policy tests. The prior run failed only on Dart formatting.

This proves source validation, not delivery. No `alpha` upload has been submitted,
and the Play closed testing track and testers must exist before the first post-merge
delivery. Review approval and tester availability remain separate evidence. The
Cloudflare Workers build check on the PR is unrelated website infrastructure and
is not addressed here.

## November 26 worksite address lookup

PR #103 exact code head `e00f1a5` / Validate run
[45894307235](https://github.com/centerionware/Clockrove/actions/runs/45894307235)
passed 321 Flutter tests, 786 native tests, all API 24/35 journeys, the
actual-document viewer and release tooling. The site-centre picker now searches
addresses only on explicit submit through keyless OpenStreetMap Nominatim for
both default OSM and custom HTTPS tile providers; selecting a result does not
save the site. New copy is translated in all 17 catalogs. Owner-device search
acceptance remains open.

Details: [November 26 evidence](docs/plan/evidence/nov26-site-address-search.md).

## November 25 invoice localization, rounding and backup repair

PR #100 exact head `a676a30` / Validate run
[45680167213](https://github.com/centerionware/Clockrove/actions/runs/45680167213)
passed 312 Flutter tests, 783 native tests, all API 24/35 journeys, and the
actual-document viewer. It localizes invoice/quote documents, rounds the
rounding mode to the nearest hour, deduplicates already-invoiced review rows,
and repairs stale revision heads before a fresh backup is restored.

Details: [November 25 evidence](docs/plan/evidence/nov25-invoice-localization.md).

## November 23 geofence departure follow-up

PR #83 merged as `e126bf1c`; exact-head and merged-main validation passed,
and internal Play delivery submitted the bundle. Owner-device callback
acceptance remains pending.

Details: [November 23 geofence evidence](docs/plan/evidence/geofence-nov23.md).

## November 22 release readiness update

- Geofence regression: [PR #77](https://github.com/centerionware/Clockrove/pull/77)
  merged as `abe6f5f`; its native and merged-main validation passed. The
  subsequent in-place setup UI, Help and test changes are in
  [PR #83](https://github.com/centerionware/Clockrove/pull/83), now merged as
  `e126bf1`. Earlier failed formatting, lint and widget-test runs were corrected
  on the way to the passing exact-head, main and internal-delivery runs recorded
  above. Android's 100–150 m guidance informs the 150 m default; smaller saved
  radii remain supported and may miss transitions.
- Backup and restore: [PR #74](https://github.com/centerionware/Clockrove/pull/74)
  and native deletion follow-up [PR #75](https://github.com/centerionware/Clockrove/pull/75)
  are merged. [PR #79](https://github.com/centerionware/Clockrove/pull/79)
  passed full exact-head validation on `04fb070`, including the Android system
  Documents picker journey that authenticated and transactionally restored a
  synthetic backup on API 24 and 35. The test verified imported sessions and
  site, a stopped timer, and disabled imported automation with no site
  registration. PR #79 merged as `4be7b83`; merged-main validation
  [45084756566](https://github.com/centerionware/Clockrove/actions/runs/45084756566)
  passed. Owner-device restore acceptance, full M7.3 conflict coverage, and
  M7.6 remain separate gates.
- Documentation: [PR #78](https://github.com/centerionware/Clockrove/pull/78)
  contains offline Help, the static website and draft policy and store copy.
  [Website source validation](https://github.com/centerionware/Clockrove/actions/runs/45023185584)
  passed. Android Help journey results, policy approval and publication,
  the whole-app UI and device coverage gate, and closed testing remain open.

**App localization is in progress.** The first slice adds offline YAML catalogs
for 17 locales and a device-default or explicit language choice in Settings.
The catalogs cover 36 messages across language selection, selected Settings
labels, the timekeeping dashboard and its navigation. Tests check placeholder
parity for messages containing dynamic values.
Catalog parity, locale preference tests, and a Flutter/Android source audit are
prepared for GitHub Actions. The audit reports remaining candidates during
migration, with strict mode available for a full-coverage check. Initial
[Actions validation](https://github.com/centerionware/Clockrove/actions/runs/45065644235)
completed the audit and stopped at the formatting gate before behavior tests.
The exported formatter corrections were reviewed and incorporated where they
apply to the current source.
The Android widget runtime now uses 13 generated catalog entries for its job
and task labels, error messages, and accessibility descriptions across the
same 17 locales. GitHub Actions verification is pending. Widget picker metadata and the existing
tracking and geofence notification resource strings are now also generated
from the Android catalogs. Other native copy still needs migration.
[Actions run 45066471967](https://github.com/centerionware/Clockrove/actions/runs/45066471967)
reported 294 Flutter tests passed, 2 failed, and 14 skipped. The two Settings
tests now scroll to the hourly rate field before using it, since adding the
language picker moved the field below the initial viewport.
Native widget contents and newly rendered notifications now also use the
saved language override. A native regression checks Spanish format arguments
and resetting the override on API 24 and 35. Validation is pending.
The recorded-location map and location sample labels now use 14 additional
Flutter messages, including translated date, time, and accuracy templates.
The existing catalog parity check covers their named placeholders.
The work-location permission dialog, action labels, and tracking statuses
now resolve from the Flutter catalogs. The dialog scrolls to accommodate
long translations, and displayed status notices follow locale changes.
Backup export and restore now resolve password fields, picker actions, and
the reviewed-merge confirmation controls from every shipped Flutter catalog.
Restore progress, picker cancellation, and stale-preview messages also use
catalog keys.
Restore conflict choices now use the same catalogs and preserve their
native choice codes. Unknown codes get a translated display label. Restore
confirmation, conflict pagination, and review instructions also use the
catalogs. The restore preview totals use translated labels, locale-formatted
record counts, and a translated media-size template. Conflict titles,
comparison headings, and boolean values also use the catalogs. Native record
field labels and remaining review copy and error paths are still open.
Restore password validation, staging instructions, timer and stale-preview
warnings, and the deletion-count explanation now use the catalogs.
The restore screen now maps cancellation, unlock failure, cleanup failure,
and other errors to catalog keys. Low-level format errors use a general
localized message, while an unlock failure still prompts users to check the
password and file.
Export phase labels, cancellation controls, and encrypted-byte progress now
use the 17 Flutter catalogs. Save outcomes and file-picker errors also use
catalog keys. Export instructions, password validation, and dynamic summary
text also use the catalogs. Backup restore review and other surfaces remain
open. Further localization commits are being kept local for a single final
GitHub Actions validation, per owner instruction.
Shared dialog actions, screen titles, map retry text, and zoom tooltips now
reuse existing catalogs at 25 points across 14 Flutter screens.
The in-app Help title, search, empty state, version label, tooltips, and all
eight topic titles are translated. The timekeeping, backup and location
history articles now have translations across all current catalogs and Help
search uses their localized bodies. Job board, reporting, and billing Help
articles now also use the catalogs. The automation and Android widget
articles complete the eight-topic Help catalog migration for the current 17
locales. Device verification is deferred to the final Actions run.
The Flutter widget configuration screen now uses translated picker labels,
instructions, save actions and recovery text across all current locales.
Shared business-command retry, unknown outcome, stale state, missing widget,
and other common failures are now catalog-backed. Feature-specific conflict
messages and validation errors still need migration.
Sixteen additional shared action, report, review, and archive labels are
translated across the 17 current catalogs and used in 15 Flutter files.
Work and business reports now use catalog entries for their titles,
refresh actions, job and customer filters, and business export actions.
Financial totals and the work report's finalized-time and billable-task
sections now use translated labels and empty states. Remaining dynamic
report messages still need migration. Margin and cost-count summaries,
financial activity headings, map sample totals, and exclusion statuses
now use translated templates.
Work report task prices, hourly rate breakdowns, rounding guidance, and
billed quantities also use catalog entries and placeholders.
Work and financial report export success, cancellation, and save failures
now resolve through the 17 current catalogs.
Job archive, restore, and permanent deletion now use catalog-backed labels
and warnings. The deletion dialogs share the detailed retention notice.
Settings and Job settings now use translated company and customer fields,
currency and tax labels, hourly billing labels, and invoice style controls.
Billing defaults, hourly policy choices, inherited tax and minimums, and
currency-labelled job overrides now also use the catalogs. Additional
descriptions and fields remain open. Tax, minimum hours, minimum task fee,
and receivables email validation now show translated feedback in Settings
and job preferences where applicable. Quote tax validation shares the same
messages.
Global and per-job location recording now use the catalogs for options,
privacy explanations, and map provider and worksite navigation labels.
Map provider selection, field labels, save controls, and reset dialog
actions now use the catalogs. Credential guidance, privacy notices, and
general save/reset failures are translated. The URL guidance preserves its
three literal tile tokens. The map provider input validator now returns
catalog keys for its specific URL, attribution, and credential errors.
The Google Maps SDK note, report map location history, timezone, accuracy,
privacy and unavailable-map notices now use the Flutter catalogs.
Quote and invoice document screens now localize their save, share, email and
page navigation controls, along with invoice copy titles and quote image
accessibility labels. Their save and cancel outcomes, email draft prompts,
and handoff failures now also use the catalogs. Quote scope planning, remaining
document copy, generated PDFs, and app-generated email text remain in
localization scope.
Quote draft line types, currency, optional links and line-add actions are
catalog-backed. Actual-work invoice preparation now localizes its title,
review actions, current-tax and current-price override labels, validation and
load failures, task summaries, revision heading, and elapsed-time units across
the registered catalogs. The invoice source-audit test now includes this form.
Native quote and invoice historical notices, historical email subject
prefixes, attachment labels, and share chooser titles now use localized
Android resources. Stored PDFs and saved email template expansions are
preserved. New quote and invoice PDFs and the Settings sample use localized
document titles, party labels, issue dates and page footers. Already cached
PDF bytes are reused. For a document whose PDF has yet to be cached, the
first render uses the device's current effective app language. Document
preview, save, email and share calls now carry the language the screen is
showing, and quote documents rebuild their payload copy in that language,
so a document is never rendered in a language different from the one on
screen at the moment it is generated. A new instrumented check renders an
invoice and the Settings sample in German and French and asserts the
extracted labels; it awaits GitHub Actions. Line-item
headings, amount fallbacks, subtotal, tax, total, payment state, balances,
credit labels, and cancellation notices use translated Android resources.
The PDF renderer reserves width for translated total labels before drawing
exact amounts. New quote revisions use the effective app language for
default email subjects and bodies, quote references, and the estimate notice
added to custom emails. Existing issued revisions keep their saved email
text. New ordinary, quote-linked, and replacement invoice snapshots use
localized default email templates. Replacement emails also translate the
credit and balance notice. The stored default values still identify default
templates, and custom templates use their saved text. Catalog generation
checks named email placeholders across Android locales and matches the
Flutter editor templates against the native defaults. Settings displays the
localized default templates and their field labels. Unedited defaults are
saved in the existing storage format. Template instructions and local field
validation now use catalog messages, including the literal template tokens.
Native email template and Settings rejections and the unavailable-invoice
message use catalog strings. Invoice details and history resolve payment
statuses and balance labels from the Flutter catalogs. Invoice history also
localizes its navigation, empty states, and record labels. Invoice details
also localize payment, correction, and document actions and section titles,
plus cancellation, accounting copy, deleted-job, and refresh notices.
Payment history and saved copies localize empty states, reversal and
receipt labels, and balance and collected-tax summaries. The payment
editor uses localized titles, amount, method and reference labels, date
controls, confirmation actions, and timezone and internal-note guidance.
The editor also localizes the balance summary, receipt confirmation, and
guidance for recording or reversing payments. Stale balances and failed
refresh notices come from the catalogs. Payment submit validation localizes
positive amounts, balance limits, date confirmation and correction reasons.
The payment editor also localizes currency precision, timezone resolution
errors, and the reversal amount. The invoice correction editor localizes
its title, retry and refresh controls, reason label, review action, and
final void and replacement buttons. The review dialog localizes its
confirmation titles and permanent-action notice. Review and correction
reason validation use catalog messages. The confirmation summary localizes
replacement totals, credits, remaining balance, reservation counts and
reservation transfer, and unpaid invoice cancellation. The editor’s
on-screen financial labels and controls for added work and reservation
review also use the catalogs, including the replacement tax field and
historical tax and work reservation guidance. Replacement invoice line
fields and the no-separate-charge note use catalog strings, as do stale
balance, unavailable correction, and retained invoice details notices.
Added-work previews use localized preparation errors and exclusion notices.
The quote-linked invoice list localizes navigation, revision provenance,
empty states and loading errors. Quote to invoice setup and validation errors
now use catalog messages for all registered locales. Job, date, timezone, refresh, and confirmation controls in the form also use
localized messages. Scope, actual work, customer carryover, historical review,
and private note guidance now use the catalogs too. Customer carryover,
removed-job, price and tax comparisons are also localized.
The quote list now localizes its filters, status labels, empty and error states,
revision and validity labels, and status date. The source-audit test covers this
screen as well.
Quote issue and acceptance review, quote revision details and history, and
calculation validation now use localized catalog messages. Invoice style names
shown in quote previews are translated with the registered locale catalogs.
Quote draft editing now localizes task-template search and selection, pricing,
currency and job guidance, field validation, refresh review, and save feedback.
The correction editor also localizes voiding and reason-privacy guidance,
replacement-line validation and edited line basis prefixes. The Flutter
source audit test checks for new hardcoded copy in invoice detail, invoice
history, payment, correction, quote-to-invoice, quote-list, quote-detail, and
quote-draft screens. Native-provided
labels and other
Flutter screens still need coverage. The new test awaits GitHub Actions.
Other command
rejections, payment event
descriptions stored in snapshots, and rendered PDF locale and right-to-left
verification remain open.
Flutter and Android now take the set of registered locales from the same YAML
registry. Generation checks for missing or extra catalogs on both platforms
and supports language, script and region tags.
Flutter message keys and English fallback copy are now generated from the
English YAML catalog. GitHub Actions is configured to reject stale generated
sources and continues to check catalog keys and placeholders.
Remaining Flutter screens, Help, notifications, and generated document
copy are still pending. See [translation instructions](localizations/README.md).

## 2026-11-23 localization source update

The source-coverage test now walks Flutter screen, dialog, and control files
plus the shared presentation surfaces. It also checks Android PDF, invoice,
quote, widget, notification, and XML presentation copy. The catalog test checks
every Flutter message and named placeholder in all 17 locales. Android resource
generation checks locale keys and placeholders and resolves
`@flutter:<messageKey>` aliases into native resources. Work and GPS CSV headers,
business CSV labels and record values, actual-cost categories, and the business
report PDF now use these catalogs. Business-format and quote error fallbacks use
localized text instead of exposing raw error strings.

The branch was rebased onto current main through `e126bf1`. The in-place worksite
clock-in prompt, small-radius warning, and updated Help details from PR #83 now
have translations. The restore preview and quote scope form were split into
focused files so the edited maintained Dart sources stay below 1,000 lines.
Catalog generators and whitespace review completed locally; no build or test
ran here per owner instruction. Exact-head Actions run
[45100595509](https://github.com/centerionware/Clockrove/actions/runs/45100595509)
passed generated-source checks, then the localization audit found a malformed
multiline switch expression in `history_time_format.dart`. The source is
corrected. Follow-up run
[45101221601](https://github.com/centerionware/Clockrove/actions/runs/45101221601)
passed catalog generation and the localization audit, then stopped at the
clean-formatting gate. Applied the exact formatter patch exported by that
workflow. The formatted quote-to-invoice screen and its review dialog were
split into focused files to remain below 1,000 lines. Run
[45101858207](https://github.com/centerionware/Clockrove/actions/runs/45101858207)
passed catalog generation and the localization audit but found one final wrap
in the extracted invoice review dialog. Applied its exact formatter patch.
Run
[45102205997](https://github.com/centerionware/Clockrove/actions/runs/45102205997)
passed catalog generation, audit and formatting, then Analyze found localized
values inside const widgets, duplicate audit-test entries, and an import lost
during the quote scope split. Corrected those source issues. Full-coverage
acceptance stays open for exact-head CI and owner review of the results. Run
[45102757199](https://github.com/centerionware/Clockrove/actions/runs/45102757199)
passed catalog generation and the localization audit but found one final
formatting adjustment in the legacy invoice review. Applied that exact
workflow patch. Run
[45103063045](https://github.com/centerionware/Clockrove/actions/runs/45103063045)
passed catalog generation, the localization audit, formatting and analysis,
then failed the behavior gate with 267 tests passed, 38 failed and 14 skipped.
The test log showed that Flutter did not bundle nested locale overlay files
from the parent asset directory, and existing widget checks still searched for
pre-catalog labels and formatting. Added the 17 locale overlay directories to
`pubspec.yaml` and updated those checks to read the current English catalog
messages, including quote and invoice totals. Corrected three audit false
positives for internal invoice placeholder-map keys, the currency-format
sentinel and the native PDF typeface constant. The behavior suite must pass on
a fresh exact head before this localization source work can be marked complete.
Run
[45106126881](https://github.com/centerionware/Clockrove/actions/runs/45106126881)
on `c359e84` passed catalog generation and the localization audit, then stopped
at the clean-formatting gate. Applied the exact four-file formatter patch
exported by that run. Analyze and behavior tests did not run. No build, test,
formatter or analysis ran locally, per owner instruction. Follow-up run
[45106534384](https://github.com/centerionware/Clockrove/actions/runs/45106534384)
on `957999d` passed catalog generation and localization audit but found one
remaining formatter wrap in the board test. Applied that exact CI correction;
Analyze and behavior tests again did not run.

Actions run [45106822457](https://github.com/centerionware/Clockrove/actions/runs/45106822457)
on `2a9336f` passed catalog generation, the localization audit, formatting and
analysis, then reported 283 passing tests, 22 failures and 14 skips. The
failures exposed a scroll-test finder that threw before lazy content appeared,
several assertions still using pre-catalog copy, a record test comparing maps
by identity, and stale file/API entries in the audit fixture. Those are
corrected. The full native Settings invoice sample, including its example
company, customer, line descriptions, email copy and locale-formatted dates,
now comes from translated Android resources in all 17 locale catalogs. The
audit ignores only file MIME, URI authority and temporary filename constants;
sample document copy remains audited. The app now passes the platform default
route by default and accepts an explicit route for widget-entry tests. Android
resources were regenerated from the catalogs. No build, test, formatter or
analysis ran locally.

Exact-head validation [45109023541](https://github.com/centerionware/Clockrove/actions/runs/45109023541)
on `eb65676` passed catalog generation, localization audit, formatting and
analysis, then reported 288 passing tests, 17 failures and 14 skips. The
remaining failures showed that indexed finders still throw before lazy list
children exist, the audit fixture treated a Help method-channel name and the
`.pdf` extension as visible prose, and the shared validation formatter replaced
already-localized catalog messages with a generic fallback. The settings test
now scrolls until a text element is actually built; validation preserves a
message only when it matches a catalog entry (including its placeholders);
the audit recognizes those machine identifiers; and the widget route test
passes its entry path explicitly. These fixes need another exact-head Actions
run before full localization coverage can be marked complete.

The report below preserves earlier evidence and milestone history.

**M6.5 source and CI are complete.** Exact head `c9d20cc` / Actions run
[43610282595](https://github.com/centerionware/Clockrove/actions/runs/43610282595)
passed 35 actual Android tests on each of API 24 and 35, including task media,
GPS settings and the 49-sample map route. PR #45's later exact head `942659a` /
run [43626467570](https://github.com/centerionware/Clockrove/actions/runs/43626467570)
also passed the full API 24/35 suite and was merged as `69e1dab`. Quote customer
management and the report-map fix are included. Physical owner-device map, GPS
and camera acceptance remains pending.

**M6.6 source and CI are complete.** PR #49 exact-head run
[43665273986](https://github.com/centerionware/Clockrove/actions/runs/43665273986)
and merged-main run
[43667760290](https://github.com/centerionware/Clockrove/actions/runs/43667760290)
passed the full matrix. The requested billing, costs, reports and provider
settings are implemented; physical owner-device acceptance remains pending.
The earlier PR #45 native-test failure
[43590405687](https://github.com/centerionware/Clockrove/actions/runs/43590405687)
and API-24 journey failure
[43595000940](https://github.com/centerionware/Clockrove/actions/runs/43595000940),
and PR #70's first attempt
[43798809470](https://github.com/centerionware/Clockrove/actions/runs/43798809470/attempts/1),
are superseded by the later passing exact-head evidence below. PR #45's
merged-main invoice failure
[43628166015](https://github.com/centerionware/Clockrove/actions/runs/43628166015)
explains its skipped Play delivery
[43630004858](https://github.com/centerionware/Clockrove/actions/runs/43630004858);
PR #70 fixed the PDF action, followed by the successful merged-main validation
and internal submission below. Their detailed history is retained.

M7 encrypted backup and safe merge are incomplete. M7.6's route inventory is
preparation only; its whole-app UI overhaul and exhaustive E2E/screenshots have
not started. Per the milestone order, finish M7 before starting M7.6, and pass
M7.6 before moving from internal to closed testing. Owner-device and upgrade
checks remain separate launch-readiness work under M8.2. iOS and future service
remain deferred.

M7.3's Settings restore route and screen passed exact-head validation.
Rebased head `e8dcf8f` / Validate run
[44027991208](https://github.com/centerionware/Clockrove/actions/runs/44027991208)
passed formatting, Analyze, Flutter behavior (285 passed, 14 skipped), Android
and release builds, 823 native tests with zero failures, and 38 actual Android
tests on each of API 24 and 35 with zero failures. PR #79 later passed a
data-changing Android Documents picker journey on API 24 and 35, including
authentication, conflict resolution and committed-state assertions. Itemized
add/change/deletion review, a close-time choice for imported open sessions,
full deletion-choice coverage, and owner-device acceptance remain open.
Details: [restore UI evidence](docs/plan/evidence/m73-restore-ui.md).

PR #70 fixed the invoice PDF action visibility failure. Exact head
`58ca416dfe8c3b82fff8d58898db9ca7acc86a26` passed Validate run
[43798809470, attempt 2](https://github.com/centerionware/Clockrove/actions/runs/43798809470/attempts/2),
including 38 actual Android tests each on API 24 and 35 with zero failures,
errors or skips. On exact main SHA `025cc10f5aac80ce6f56005f694e448ee4473761`,
merged-main Validate run
[43804094163](https://github.com/centerionware/Clockrove/actions/runs/43804094163)
passed. Play delivery run
[43806883748](https://github.com/centerionware/Clockrove/actions/runs/43806883748)
then accepted internal submission of `0.1.0-internal.53.1` / version code
`216968203` on that SHA. This confirms upload/submission, not review approval,
tester availability or closed-track readiness. Details: [invoice PDF action
evidence](docs/plan/INVOICE_PDF_ACTION_VISIBILITY.md).

Current M7 priority: PR #52 merged to `main` as `cc6870931920016e7ee9bc4f5fc4be6e96b26523`. Its exact PR head `defb4e6` / Actions run [43697591557](https://github.com/centerionware/Clockrove/actions/runs/43697591557) passed formatting, analysis, Flutter behavior tests, Android/instrumentation builds, 635 native tests, invoice-viewer and release-tooling checks, and 38 actual Android tests on each of API 24 and 35 with zero failures/errors/skips. The 1 MiB benchmark reported encrypt/decrypt 755/301 ms on API 24 and 869/273 ms on API 35; envelope size was 1,048,648 bytes on both. PR #59's 64 MiB crypto-only benchmark [43700311041](https://github.com/centerionware/Clockrove/actions/runs/43700311041), head `02931e5`, measured peak VmHWM of 823,572 KiB on API 24 and 951,840 KiB on API 35; the full Dart export path retains more copies. Keep Settings export withheld pending streaming or a materially lower memory bound. PR #60 run [43702626041](https://github.com/centerionware/Clockrove/actions/runs/43702626041) passed formatting and analysis but failed Flutter behavior (223 passed, 5 failed, 14 skipped). Follow-up run [43705585212](https://github.com/centerionware/Clockrove/actions/runs/43705585212) passed formatting and analysis, then had 224 passed, 4 failed, 14 skipped; all remaining failures were `scrollUntilVisible` using a non-unique `Scrollable` finder. The PlatformException assertion and +0 retry-policy synthetic passed. The finder now scopes scrolling to the export ListView. Exact head `a6ba266` / run [43706188558](https://github.com/centerionware/Clockrove/actions/runs/43706188558) passed formatting, analysis, Flutter behavior, Android build, instrumentation assembly and bounded install-recovery synthetics, then failed 16/675 native tests. JUnit shows all 16 were `BackupImportStoreTest` preview failures: the active local time-claim overlap query referenced a local-only table on the staging SQLite connection, and the generic exception was surfaced as `INVALID_REVISION_GRAPH`. Rebased commit `f9b223f` moves each incoming-claim probe to the local database and adds an empty-preview regression; the existing real local-overlap test covers the overlap case. PR #60 rebased head `ead1a8518fda0f3f4d65da0ab7f7ed4ce1f3b158` / Actions run [43708093424](https://github.com/centerionware/Clockrove/actions/runs/43708093424) passed formatting, analysis, Flutter behavior (228 passed, 14 skipped), Android build, release Java compilation, instrumentation assembly, install-recovery synthetics, and the complete API 24/35 workflow. Native JUnit totaled 676 tests with zero failures, errors or skips, including two `NativeVisualPreviewTest` cases. The earlier run [43706188558](https://github.com/centerionware/Clockrove/actions/runs/43706188558) also included those two cases in its 675-test JUnit total; the new aggregate is not a count that excludes them. API 24 and API 35 each passed 38 Android tests with zero failures, errors or skips. The 1 MiB crypto benchmark measured encrypt/decrypt 878/280 ms on API 24 and 877/287 ms on API 35; each envelope was 1,048,648 bytes. Invoice viewer, artifact export, and locked release tooling passed. Commit `9dc1542` makes expiry rescheduling fail closed: it detaches the active snapshot, wipes the key, attempts artifact deletion and retries failed deletions on the next store interaction. Regression coverage injects a later scheduler failure and a deferred deletion failure. Exact-head run [43710812843](https://github.com/centerionware/Clockrove/actions/runs/43710812843) passed on SHA `9dc154288111af1219166d5eaeeea8661dfee1aa`: formatting, analysis, Flutter behavior, Android build/release compile, instrumentation assembly, bounded install-recovery synthetic, 677 native tests (zero failures/errors/skips, including two `NativeVisualPreviewTest` cases), 38 actual Android tests each on API 24 and 35 (zero failures/errors/skips), invoice-viewer validation, artifact exports and locked release tooling. API 24 benchmark attempt 1 timed out before test start during APK install; recovery confirmed a changed emulator boot ID and boot completion, then the single retry passed. The 1 MiB benchmark measured encrypt/decrypt 742/273 ms on API 24 and 951/292 ms on API 35; both envelopes were 1,048,648 bytes. PR #58 exact head `a51fcd7` passed run [43703761294](https://github.com/centerionware/Clockrove/actions/runs/43703761294) and merged as `fefdcdf`. Validate run [43706417644](https://github.com/centerionware/Clockrove/actions/runs/43706417644) passed on main SHA `fefdcdf9f0bcfbdf451ab3fad9eaeaf7f4bccf24`. JUnit reports 38 actual Android tests on each API 24 and 35 with zero failures, errors or skips. The 1 MiB crypto benchmark measured encrypt/decrypt at 884/363 ms on API 24 and 1,105/343 ms on API 35; each envelope was 1,048,648 bytes. Guarded Play delivery run [43708670483](https://github.com/centerionware/Clockrove/actions/runs/43708670483) completed successfully on exact main SHA `fefdcdf9f0bcfbdf451ab3fad9eaeaf7f4bccf24`; the internal AAB upload/submission was accepted at 11:30:34 UTC. This proves upload/submission only, not review approval or tester availability. No VM build, test, formatter or analyzer ran.

Current Play-release regression: main Play run
`43701872698` on source `cc687093` failed at
`:app:compileReleaseJavaWithJavac` because the release-generated
`GeneratedPluginRegistrant.java` referenced dev-only `integration_test`, which
is not on the release classpath. The AAB build failed before upload; the Play
submission step was skipped, so this run did not upload internally. PR #58 exact
head `a51fcd7` / Actions run
[43703761294](https://github.com/centerionware/Clockrove/actions/runs/43703761294)
passed the release-aware configuration and non-secret release Java compile
check, then passed the full device suite; it merged to main as `fefdcdf`.
Validate run [43706417644](https://github.com/centerionware/Clockrove/actions/runs/43706417644)
passed on `fefdcdf` with 38 actual Android tests per API 24/35 and zero
failures/errors/skips. Guarded Play delivery run
[43708670483](https://github.com/centerionware/Clockrove/actions/runs/43708670483)
completed successfully for exact SHA `fefdcdf9f0bcfbdf451ab3fad9eaeaf7f4bccf24`; internal AAB upload/submission was accepted at 11:30:34 UTC. This does not prove review approval or tester availability. Keep M8.2 pending for owner-device and upgrade evidence. Config-only and
Java compilation do not prove a complete release bundle or Play delivery.

PR #58's prior exact head `004c6de` / Actions run `43700127667` is terminal
failure at the API-24/35 real Android PDF/device stage. Formatting, analysis,
Flutter behavior tests, Android build and native unit tests passed; the device
journey failed at `locationRecordingDefaultCanBeTurnedOffAndBackOnInActualSettings`.
That head predates the release-config changes above, so a fresh exact-head run
must validate both the new release Java check and the existing device suite.

PR #45 exact code head `c9d20cc` / Actions run `43610282595` passed formatting,
analysis, all Flutter behavior tests, Android debug build, 614 native tests,
and full API-24/API-35 PDF, device and invoice-viewer stages. Downloaded XML
reports 35 actual Android tests on each API with zero failures, errors or skips;
the 49-sample map journey passed on both APIs. The quote billing journey verifies
that an Unclassified task prompts for Labor or Supplies, then saves the selected
classification, edited quantity and price. Later map-provider source at exact
head `040961a` passed formatting and analysis but failed Flutter behavior tests
(174 passed, 19 failed, 14 skipped); Android build, native and device stages did
not run. The quote Manage customers test passed in that run. Its map tests lacked
a deterministic provider-settings fake, and provider-form tests searched lazy
list children before scrolling; source-only fixture corrections are pending an
exact-head rerun. Google Maps is deferred beyond launch by the owner decision dated 2026-11-15; OSM/custom HTTPS owner-device acceptance remains open, and M6.6 is not complete. No VM build, test or formatter ran.

| Task | Status | Evidence / next action |
| --- | --- | --- |
| M1.1 Verify GitHub identity and remote | Verified | Escalated network check: user 1000 (`agent`) authenticates as `centerionware`; verified public centerionware/Clockrove after owner publication instruction |
| M1.2 Resolve writable Git metadata | Implemented locally | `scripts/git-local` uses ignored `.local/git`; status and ignore checks succeed without modifying protected root `.git` |
| M1.3 Preserve handoff | Preserved | AGENTS.md, app_plan.md and ignore rules retained |
| M1.4 Draft source/contribution rights | Drafted; owner review required | docs/SOURCE_TERMS_DRAFT.md, CONTRIBUTING.md; repository public by owner instruction; no effective license adopted |
| M1.5 README, architecture, dependency inventory | Drafted | docs/ARCHITECTURE.md and docs/DEPENDENCIES.md written; setup and architecture documented; Actions debug/AAB and native tests verified |
| M1.6 Install/pin compatible tools | Pinned tools verified in Actions | Flutter 3.47.9/Dart 3.13.7, JDK 17.0.17+10, SDK 36, Ruby 3.3.6/Bundler 2.5.23/Fastlane 2.228.0 and lockfiles; successful Actions setup/build/tests |
| M1.7 Android Flutter scaffold and lockfiles | Build verified in Actions | Agreed application ID; Actions locked resolution, formatting and analysis pass; debug APK built in run 42980838050 |
| M1.8 Nonprivileged validation CI | Verified foundation run | .github/workflows/validate.yml; pinned actions/tools; no publishing secrets; source-only diagnostic/lockfile artifacts |
| M1.9 Create public repository | Public, owner-authorized | https://github.com/centerionware/Clockrove; verified PUBLIC after explicit owner instruction; source terms remain draft |
| M1 acceptance | Technical foundation verified; rights draft pending | debug/AAB/native validation succeeded; public by owner authorization; effective source rights still require adoption |
| M2.1 SQLite/manual timer/widget/notification prototype | Native source and CI checks verified; device proof pending | Serialized commands, typed bridge, manual controls, widget and independent notification stop are on main; full physical journey remains unproven |
| M2.2 Location/geofences/departure/recovery prototype | Native feasibility in progress | Sample storage, FGS/permission adapter, measured status, departure persistence and qualified membership passed Actions and merged; policy, alarms and Android registration/callbacks merged in PRs #12–14; 86 native tests passed; control UI validation and device evidence remain |
| M2.3 OSM map feasibility | OSM source/synthetic CI verified; owner-device proof pending | Actions 43006507700 passed; PR #10 merged bb2a9eb with six reviewed previews. Physical owner-device acceptance of OSM/custom HTTPS behavior remains unproven; Google Maps is deferred beyond launch by owner decision dated 2026-11-15 |
| M2.4 Physical screen-off/battery validation | Pending owner device results | Owner identified Pixel 7 / Android 17 and verified main Settings saves after updating; screen-off/GPS/battery journeys remain unverified; docs/DEVICE_VALIDATION.md records the required checks |
| M3.1 Schema, migrations and typed contracts | Business/history/job contracts verified; full contracts in progress | Schema 5 plus PRs #19–28/#30/#31 merged; history Actions 43105996492 and job-command Actions 43115650224 pass; final business integration passed #29; provider settings and backup contracts remain |
| M3.2 IDs/revisions/tombstones/serialized commands | Business/history/job foundation verified; full merge integrity pending | Native serialized writer, ancestry, opaque receipts, deleted-ID fences and versioned job creation checked in migrations/board/lifecycle/history/invoice/creation tests; backup merge integrity remains |
| M3.3 Jobs/sites/boards/session corrections/queries | Native corrections/queries and history UI verified; broader contracts remain | PRs #16/#19–28/#30 on main; fourteen storage and eight bridge history cases plus six actual framework calendar cases passed; manual correction forms/history navigation remain |
| M4.1 Manual tracker UI and history | Manual history UI merged and Actions verified; full M4 acceptance pending | Native start/stop/switch, board/settings/customer/report/archive/invoice views on main; history #32 exact-head Actions 43123810250 passed: 242 native plus 28 actual Android cases; eight final captures match reviewed views; launcher/configuration and physical manual journey remain |
| M4.2 Widgets/configuration/notification actions | Responsive providers/setup/native actions merged, main verified and internal upload accepted | #33 final head 6cadef0 passed full 43158333007 and merged 8c2f3fd; main 43159664866 has 274 native and 20 actual tests per API (24/35), zero failures/errors/skips; final captures reviewed; delivery 43160879953 accepted internal.22.1 / 216624221; physical launcher/recovery acceptance remains |
| M5.1 Permissions/site editor/capacity/entry/departure | Native implementation and CI verified; physical acceptance pending | PRs #12–16 cover policy, capacity, qualification, permission controls, maps and precise current-location setup; actual device journeys remain |
| M5.2 Grace/re-entry/late events/pruning/health/recovery | Native transition/recovery checks verified; unique cross-job handoff, widget grace state and cold-start re-entry correction merged; physical proof pending | Departure/alarm/geofence tests on main; #17 recovery passed 43101725472 and merged. PR #123 adds unique cross-job handoff with unassigned travel, review/ambiguity guards and widget/banner grace display. PR #125 merged as `7b48b84` removes cold-start recovery uncertainty so a known re-entry cancels a persisted departure; exact-head run 46797900117 passed. Screen-off/OEM/reboot/GPS and physical launcher/TalkBack evidence remain |
| M6.1 Boards and accessible moves | Implemented, integrated and Actions verified | PRs #20/#23 native card/column CRUD/reorder/completion and templates, drag plus accessible moves, reviewed light/dark previews; #29 refreshed move-dialog regression passed 43117726325 |
| M6.2 Date/list/totals/map/timezones | Implemented, integrated and calendar checks verified | PRs #22/#28 selected date/range/list/map/totals and exact billing on main; six report/map previews reviewed; #29 ICU midnight overlap/gap/skipped-date checks passed 43117726325 |
| M6.3 Provider settings/secure credentials/tile policy | Custom HTTPS raster provider and keyless OSM fallback integrated; API-24/35 emulator evidence passes; physical owner-device acceptance remains open | OSM fallback, encrypted Android Keystore storage, validated attribution/HTTPS/header settings, redirect blocking and URL-redacted transport errors are implemented. The early runs [43616875394](https://github.com/centerionware/Clockrove/actions/runs/43616875394), [43617956145](https://github.com/centerionware/Clockrove/actions/runs/43617956145) and [43619088354](https://github.com/centerionware/Clockrove/actions/runs/43619088354) exposed map-test fixture timing issues; those failures are historical and are not the current status. Later main validation [43673229775](https://github.com/centerionware/Clockrove/actions/runs/43673229775) passed the complete API-24/35 suite, including provider-settings and report-map journeys; screenshots show loaded OpenStreetMap tiles. Exact rerun [43687899077](https://github.com/centerionware/Clockrove/actions/runs/43687899077) and PR #51 run [43688694748](https://github.com/centerionware/Clockrove/actions/runs/43688694748) also passed. These are emulator/CI results. Owner decision dated 2026-11-15 defers Google Maps beyond launch; its SDK runtime-key setup and restricted-key/billing verification are not launch gates. Physical owner-device acceptance of OSM/custom HTTPS behavior remains open; emulator results do not prove owner-device operation. |
| M6.4 CSV and document sharing | Implemented and combined document checks passed | PRs #22/#26–28 safe work/GPS CSV, immutable PDF snapshots/styles, private URI grants and email/save/share UI; final logo/pagination/decoded-viewer checks passed 43117726325 |
| Business iteration: pricing and customers | Implemented and merged | PRs #21/#24 global hourly default/currency, job hourly/task override and customer management; exact native calculations and customer reference tests pass |
| Business iteration: archive/restore/delete | Implemented and integrated settings checks passed | PRs #25/#28 enforce continuous 30-day native retention, stopped timer guard, restore qualification and retained templates/customers; #29 adds eligible deletion directly in job settings |
| Business iteration: invoices and email | Renderer/handoff checks passed; priority template-crash fix delivered internally; physical email/device checks remain | PRs #26–28 real PDF styles/numbered immutable snapshots, report action and private default-email/save/share handoff; actual email-app device compatibility remains unproven |
| Business iteration: logo and final document previews | Merged #29; Actions and actual-document visuals verified | Private bounded PNG/JPEG/WebP import, metadata removal, immutable logo retention, three-style viewer and all-style multipage real-device gates; all three multipage styles and six decoded theme/style views reviewed |
| Invoice foundation: source integrity, tax, quantity and navigation | Merged #35 and #38; main validated and internal upload accepted | #35 passed 383 native / 44 actual Android. #38 c1595c7 / 43195277559 passed 385 native / 44 actual, zero failures/errors/skips; three resize cycles/live edit/exact row/board checks and reviewed captures. Merged 1c358bc; main 43197481528 passed 385 native / 44 actual; delivery 43199258376 accepted internal.25.1 / 216642056 at 10:25:48 UTC; tester/physical availability separate |
| Exact money | Validated and merged #35 | decimal 3.2.6 Actions lock; native BigInteger/BigDecimal and canonical TEXT; migration/receipt/rollback/purge, wide totals and all-style 1000-digit actual PDFs verified. Main 43197481528 / delivery 43199258376 accepted internal.25.1 |
| Payments, receipts, CC and void/replacement | Merged and main validated; internal upload accepted; physical email/upgrade pending | #37 plus maintenance #40/#41 on main 93673fb; full 43254952365 has 479 native / 50 actual Android, zero failures/errors/skips. Play 43257957626 accepted internal.28.1 / 216663874 at 16:29:35 UTC; installation/availability and physical email are separate |
| Follow-on: quotes and invoice detail | Merged #39; main validation passed and internal delivery accepted | PR exact-head run 43381832106 and main run 43384059350 passed the actual quote journey and 30 API-24/35 device tests each with zero failures/errors/skips. Keyboard-closed assertion passed before recording the customer decision. Play run 43385810795 accepted internal.29.1 / version code 216718138; physical install and tester availability remain separate. |
| Owner additions: invoice/quote PDF hierarchy and Settings preview | Merged #39; exact-head and main validation passed; generated visuals reviewed | Customer details left and company details/date right, each wrapped/paginated within 47% width; subtotal/tax rows right aligned and only amount digits bold. Preview invoice sits directly below invoice style in Settings, uses selected style/currency and logo with synthetic data in the native viewer, and creates/sends/reserves nothing. PR run 43379382717 passed and its Modern/Minimal/Classic invoices, party columns, and preview pages/screens on API 24/35 were reviewed. The evidence-doc head run 43381832106 and main run 43384059350 also passed; all five PDF-copy checks passed on each API. |
| PR #42 merged-main follow-up | Merged, main validated and internal upload accepted | Main Validate run 43389226159 passed 563 native and 30 API-24/35 actual Android cases, zero failures/errors/skips; downloaded XML inspected. Play run 43391432210 accepted `0.1.0-internal.30.1` / version code `216720875` at 08:19:21 UTC. Review approval, tester availability and physical installation remain separate. |
| M6.5 quote usability, task comments/images, map and GPS controls | Quote customer add/save/select passed Flutter CI; full API-24/35 device suite and 49-sample map journey passed; owner-device checks pending | Core exact head `81d227f` / Actions run [43489413018](https://github.com/centerionware/Clockrove/actions/runs/43489413018) passed 32 Android tests per API and reviewed camera/task/comment image captures. Internal run [43500590080](https://github.com/centerionware/Clockrove/actions/runs/43500590080) accepted `0.1.0-internal.31.1` / `216764535`. PR #45 adds 50 MB/250 MP source imports, 5 MB normalized photos, multi-select review/atomic attach, ordered swipe viewing, quote customer management and the report-map repair. The refreshed customer-selector test passed at head `3ce3e29` / run [43590405687](https://github.com/centerionware/Clockrove/actions/runs/43590405687). At head `372c15a` and rerun `0a06901`, the full shared Customers screen add/save/return/select test passed and confirmed the quote draft captures the customer ID. Run [43595000940](https://github.com/centerionware/Clockrove/actions/runs/43595000940) passed formatting, analysis, Flutter behavior, Android build, all 594 native tests and the first 25 real Android PDF tests; then the API-24 billing journey could not return to **Billing basis** after invalid tax input. Later device journeys and API 35 did not run. The 49-point map journey passed API 24 in run [43581546961](https://github.com/centerionware/Clockrove/actions/runs/43581546961). API-35 map and physical map/GPS/camera behavior remain unproven. No VM build, test or formatter ran. Exact code head `c9d20cc` / Actions run [43610282595](https://github.com/centerionware/Clockrove/actions/runs/43610282595) passed 35 real Android tests each on API 24 and 35 with zero failures/errors/skips, including task media, GPS settings and the 49-sample map route; captures from both APIs were reviewed. The quote Manage customers button is directly below the selector and uses the shared Customers screen; the Flutter behavior test verifies add/save/return/select and the quote draft customer ID. Physical owner-device acceptance remains pending. |
| M6.6 remaining requested business features | Complete on exact head and merged main; physical owner-device acceptance pending | Hourly minimum/rounding, task minimum fee, Labor/Supplies classification, exact-money cost ledger, tax-preparation reports and secure map-provider settings are implemented. The history below records earlier exact-head failures and fixes. PR #49 merged as `aca488f`; exact-head run [43665273986](https://github.com/centerionware/Clockrove/actions/runs/43665273986) and merged-main run [43667760290](https://github.com/centerionware/Clockrove/actions/runs/43667760290) passed the full matrix. Main reports 614 native tests and 37 actual Android tests per API 24/35, zero failures/errors/skips. No VM build, test, formatter or analyzer ran. |
| Follow-on: invoice-only hourly billing modes/minimum hours and task-rate minimum fee | Merged #44; PR exact-head passed; main validation unresolved | Global defaults with independent per-job inherit/override: minimum hours then exact time, or round total time up to a full hour; task-rate minimum fee. Exact source times and reports remain unchanged. PR head `1a1a183` / Actions run [43571526697](https://github.com/centerionware/Clockrove/actions/runs/43571526697) passed all 32 actual Android tests on each API 24 and 35 and all 587 native tests. This run passes the location toggle off/on/save/reopen journey; API-24/35 switch-state captures were reviewed. Main run [43574603359](https://github.com/centerionware/Clockrove/actions/runs/43574603359) later failed at the invalid-tax-field scroll assertion, and Play delivery [43575491279](https://github.com/centerionware/Clockrove/actions/runs/43575491279) was skipped. The updated return-to-top gesture requires a new Actions result. No VM build/test/formatter. See app_plan.md §3.5a and docs/INVOICE_LIFECYCLE_PLAN.md. |
| Owner direction: first-use usability and widget appearance | Added to product contract; implementation/review pending | app_plan.md §3.0 and §3.2 plus docs/UI_DESIGN.md set the bar that common tasks need no training or guesswork, and every widget uses a transparent outer background with a visible border. Full-release review covers first-use journeys and Actions-rendered captures of all widget types/sizes against contrasting wallpapers. |
| Follow-on: task comments, supplies and costs | Comments/images merged #43; classification and cost ledger pass Actions source checks; actual Android journey pending | M6.5 implements private task/comment conversations and image attachments. M6.6 adds Labor/Supplies classification with legacy values retained as Unclassified, plus a native actual-cost ledger and UI for exact-money entries. Run [43599388270](https://github.com/centerionware/Clockrove/actions/runs/43599388270) passed all 602 native tests plus Flutter behavior and Android build checks. Supplies task labels never auto-book costs. Actual cost CRUD, migration, exact-money and paging cases passed; device coverage did not run because the earlier billing journey failed. Templates do not copy comments, attachments or costs. |
| Follow-on: company/tax-preparation reports | Source and tests underway; first exact-head run stopped in analysis | Main-menu Reports entry now opens a tax/financial screen with date/timezone, job/customer filters, separate currency summaries, issue/void sales, payment/correction cash, tax billed/collected, as-of outstanding, Labor/Supplies/Unclassified values, recorded direct/overhead costs, estimated profits/margins/cash surplus, historical drilldowns and CSV/PDF export. New-cost customer snapshots migrate without guessing historical attribution. CSV amounts are exact minor-unit integers as text; PDF has bounded page generation. Native reconciliation/date/currency/CSV-safety, Flutter filter/export, and on-device PDF rendering tests are added. Run [43604844157](https://github.com/centerionware/Clockrove/actions/runs/43604844157) passed formatting then Analyze found a missing-braces lint, so behavior/native/device tests did not run. The fix requires a new exact-head Actions pass. |
| M7.1 Crypto/KDF selection and device benchmark | 1 MiB benchmark and full-device PR #52 validation passed; maximum-size crypto-only peak memory is too high for enablement | PR #52 merged to `main` as `cc6870931920016e7ee9bc4f5fc4be6e96b26523`. Exact-head run [43697591557](https://github.com/centerionware/Clockrove/actions/runs/43697591557) on `defb4e6` passed formatting, analysis, Flutter behavior tests, Android/instrumentation builds, 635 native tests, device tests, invoice-viewer checks and locked release tooling; JUnit reports 38 actual Android tests on each API 24 and 35 with zero failures/errors/skips. The 1 MiB benchmark measured 755/301 ms encrypt/decrypt on API 24 and 869/273 ms on API 35; envelopes were 1,048,648 bytes. PR #59 head `02931e5` / run [43700311041](https://github.com/centerionware/Clockrove/actions/runs/43700311041) exercised the 67,108,936-byte envelope: API 24 measured encrypt/decrypt 12,593/12,134 ms, baseline/peak VmHWM 274,336/823,572 KiB; API 35 measured 13,746/12,211 ms, baseline/peak 409,484/951,840 KiB. This is crypto-only memory, before the full exporter copies. Keep user-facing export withheld pending streaming or materially lower memory. |
| M7.2 Encrypted archive/schema/preview and user-directed export | Encrypted archive, schema boundary, codec, SAF bridge, Settings export and user-facing streamed restore are integrated; Settings export remains withheld pending full-path memory evidence; M7.3 conflict coverage and M7.6 remain incomplete | PR #71 exact head `def60fad` passed Validate run [43885189418, attempt 2](https://github.com/centerionware/Clockrove/actions/runs/43885189418/attempts/2): 732 native tests and 29 actual Android tests on each of API 24 and 35, all with zero failures/errors/skips. PR #74 added Settings restore/export and passed its exact-head source/device matrix. PR #79 exact head `04fb070` / [run 45081595207](https://github.com/centerionware/Clockrove/actions/runs/45081595207) passed the real system-picker data-changing restore on both APIs, as well as near-limit replay; merged as `4be7b83`. Merged-main validation [45084756566](https://github.com/centerionware/Clockrove/actions/runs/45084756566) passed. The maximum-size crypto-only RSS still blocks enabling Settings export. Full evidence: `docs/plan/status-history/validation-history-06.md`, `docs/plan/evidence/app-plan-evidence-04.md`, and [restore UI evidence](docs/plan/evidence/m73-restore-ui.md). |
| M7.3 Conflict/ancestry/tombstone/transactional merge | Incomplete; Settings/SAF route and Dart apply coordinator are integrated; a synthetic data-changing Android restore passed on API 24 and 35; deletion choices and review coverage remain incomplete | PR #75 adds causal local-preservation choices for eligible deletion conflicts and passed Actions run [44012769802](https://github.com/centerionware/Clockrove/actions/runs/44012769802), with 741 native tests. Opposite-side delete/restore adapters remain absent for job, site, column, card, session, template, automation, tax/money/cost, billing/location policy, quote draft, and logo kinds; one generic destructive adapter is unsafe across foreign-key/cascade, media, timer, and immutable-trigger behavior. PR #74 exact-head run [44027991208](https://github.com/centerionware/Clockrove/actions/runs/44027991208) passed its Settings restore route tests. PR #79 exact-head run [45081595207](https://github.com/centerionware/Clockrove/actions/runs/45081595207), on merged PRs #74/#75, passed an authenticated Documents picker restore with explicit conflict resolution and committed-state checks on API 24 and 35. Preview still cannot itemize all additions/changes/deletions, and imported open sessions lack an explicit close-time choice. Owner-device acceptance and M7.6 remain open. Evidence: [M7.3 native deletion-resolution follow-up](docs/plan/evidence/m73-native-deletion-resolution.md) and [restore UI evidence](docs/plan/evidence/m73-restore-ui.md). |
| M7 backup and safe merge | Integrated and data-changing restore is Actions-validated; milestone remains incomplete before closed-testing gate | PRs #71/#74/#75/#79 integrate the encrypted archive, Settings export/restore UI, native transactional merge, and device picker journey. The synthetic fixture test confirms authentication, conflict resolution, committed session/site state, stopped timer, and automation disabled after import on API 24 and 35. Remaining contract work includes itemized preview and open-session resolution, table-specific deletion choices, owner-device acceptance, and M7.6 whole-app UI/E2E coverage. Settings export remains withheld pending the full-path memory gate. |
| M7.6 full UI overhaul and exhaustive E2E/screenshots | Required after M6.5/M6.6/M7; inventory prepared, implementation not started | `docs/M7_6_UI_INVENTORY.md` records the current route/screen/option/state surface as preparation only. After remaining launch features are complete, overhaul first-use UX across the entire app and add actual-app journeys that assert native persistence/side effects and reviewed screenshots for every inventory item on API 24 and the current Play-supported stable API, including fresh install/upgrade, themes, large text, cancellation/retry and failure paths. This remains the mandatory gate before moving from internal to closed testing. Cloudflare Pages documentation remains a full public-release deliverable. |
| M8.1 Accessibility/privacy/support/store assets | Pending | Complete launch features first |
| M8.2 Device/dependency/release/upgrade validation | PR #58 release validation and PR #61 current-main validation/internal delivery passed; owner-device install, upgrade and full launch matrix remain pending | PR #58 exact head `a51fcd7` passed [43703761294](https://github.com/centerionware/Clockrove/actions/runs/43703761294), including release-aware configuration and no-signing release Java compilation; it merged to main as `fefdcdf`. Merged-main Validate [43706417644](https://github.com/centerionware/Clockrove/actions/runs/43706417644) passed with 38 actual Android tests on each API 24/35 and zero failures/errors/skips. Main Play run [43701872698](https://github.com/centerionware/Clockrove/actions/runs/43701872698) failed release Java compilation because the generated registrant included dev-only `integration_test`; it did not produce or upload an AAB. Guarded Play delivery run [43708670483](https://github.com/centerionware/Clockrove/actions/runs/43708670483) accepted the internal AAB submission for `fefdcdf` at 11:30:34 UTC; tester installation, owner physical installation, upgrade and full launch-feature matrix remain unproven |
| Initial Play setup AAB (owner request) | Delivered | Signed artifact 13839295891 / successful run 42984008259; expires 2026-11-12 08:08 UTC; permanent signing secrets saved |
| M8.3 Protected workflows/Fastlane/internal delivery | PR #61 exact-main guarded internal upload/submission passed; review approval, tester availability and production remain pending | Main 93673fb / 43254952365 passed; Play 43257957626 accepted internal.28.1 / 216663874 at 16:29:35 UTC. On 2026-11-15, unchanged-head main run 43687899077 attempt 2 passed on a22fe28. Play run 43691044331 accepted internal.40.1 / versionCode 216891797 from a22fe28 after main had advanced to 8a0e340. Full current-main validation 43690672187 passed at 08:01:45 UTC; API 24 and 35 artifacts each report 29 base instrumentation plus 9 other device cases, zero failures/errors/skips. Play run 43692578396 then submitted exact main SHA 8a0e340 as internal.41.1 / versionCode 216893018, accepted at 08:07:56 UTC. Main Play run [43701872698](https://github.com/centerionware/Clockrove/actions/runs/43701872698) later failed before AAB upload at release Java compilation due to dev-only `integration_test` registration; no internal upload occurred. PR #58 exact head `a51fcd7` / run [43703761294](https://github.com/centerionware/Clockrove/actions/runs/43703761294) passed and merged as `fefdcdf`; merged-main Validate run [43706417644](https://github.com/centerionware/Clockrove/actions/runs/43706417644) passed with 38 actual Android tests per API 24/35 and zero failures/errors/skips. Guarded Play delivery run [43708670483](https://github.com/centerionware/Clockrove/actions/runs/43708670483) completed successfully on exact main SHA `fefdcdf9f0bcfbdf451ab3fad9eaeaf7f4bccf24`; the internal AAB upload/submission was accepted at 11:30:34 UTC. This proves upload/submission only, not review approval or tester availability. Owner installation/availability and production remain separate |
| M8.4 Closed testing/production eligibility/paid release | Pending owner setup and M7.6 gate | Do not move from internal to closed testing until all launch features and M7.6 pass. Upload/submission/approval/live evidence remains separate. |
| M9 iOS | Deferred | After Android launch |
| Future service | Deferred | Not a launch task |

### 2026-11-15 — M7.1 first Actions static-check feedback

Branch `m7-encrypted-backup` / head `3af11b6` was pushed only to run the
repository's validation workflow; no publishing workflow or store secrets were
invoked. Actions run [43664789329](https://github.com/centerionware/Clockrove/actions/runs/43664789329)
resolved the pinned dependencies and exported the proposed `pubspec.lock` and
formatter patch. Formatting identified line wrapping in the crypto source and
tests; that exact CI patch is applied. Analyze then found two compile-time
issues: the Android benchmark used `SizedBox` without importing Flutter widgets,
and the decrypt worker passed a `List<int>` where `TransferableTypedData` needs
`TypedData`. Both are corrected. Since Analyze and the required clean-format
gate failed, no behavior tests, Android build, native tests, device journeys or
API 24/35 crypto benchmarks ran. Commit the generated lock and corrections,
then rerun the full workflow with enforced lockfile resolution. No build, test,
formatter or analyzer ran on the VM.

The locked rerun at head `8587722`, Actions run
[43665136368](https://github.com/centerionware/Clockrove/actions/runs/43665136368),
passed locked dependency resolution and formatting. Analyze stopped the run on
one informational lint treated as an error: the benchmark's `dart:typed_data`
import was unnecessary because `flutter/foundation.dart` already exported
`Uint8List`. The import is removed. No Flutter tests, Android build, native
tests, actual-device journeys or crypto timing benchmark ran. The shared local
branch also contains the separate API-35 device-input helper commit
`6fc1efe`; it is not part of remote PR #49 validation and must not be mistaken
for M7.1 validation. The next action is a locked Actions rerun from the updated
M7 branch. No build, test, formatter or analyzer ran on the VM.

### 2026-11-15 — M7.1 instrumentation dependency conflict

Locked Actions run [43665431324](https://github.com/centerionware/Clockrove/actions/runs/43665431324)
on `4886b48` passed locked dependencies, formatting, analysis, Flutter behavior
tests, Android debug build and native unit tests. It failed in
`:app:mergeDebugAndroidTestAssets`: the Android test graph requested
`androidx.test:runner:1.7.0` while Gradle consistent resolution constrained it
to 1.3.0 from the `integration_test` debug runtime graph. The API-24/35 device
journeys and crypto integration benchmark did not run. The source now aligns
the debug graph to runner 1.7.0 and adds `:app:assembleDebugAndroidTest` before
emulator setup so this boundary is checked earlier. Commit `f3596aa` is pushed
to `m7-encrypted-backup`; locked Actions run
[43667170760](https://github.com/centerionware/Clockrove/actions/runs/43667170760)
completed. It passed the dependency, clean-format, analyze, Flutter behavior,
Android build, native unit-test and `assembleDebugAndroidTest` gates. API 24
passed 28 actual Android tests and the 1 MiB crypto benchmark (878 ms encrypt,
284 ms decrypt). API 35's 28-case actual-app suite recorded five failures and
one error: MainActivity captured as a blank white screen during Settings, map
and widget journeys. Its logcat shows Flutter engine startup and viewport
metrics but no Dart exception or fatal crash; the API-35 crypto benchmark did
not run. Downloaded device artifacts and XML were inspected. M7.1 is partially
verified, not complete. No build, test, formatter or analyzer ran on the VM.

### 2026-11-15 — M7.1 API-35 device failure and M7.2 codec source

The API-24 suite and benchmark passed, but integration_test rebuilt the shared
`app-debug.apk` with its benchmark entrypoint. The API-35 loop then installed
that APK, explaining its blank Flutter screen and missing app assertions. The
CI script now copies the real debug and native instrumentation APKs to immutable
`RUNNER_TEMP` paths before either emulator starts, and installs those copies on
each API. This cause is diagnosed; the fix still needs a full Actions rerun.
The API-24 benchmark passed, while API 35 must rerun before M7.1 acceptance.

Started the deterministic binary M7.2 codec in
`lib/backup/backup_archive.dart` with typed SQLite scalars, raw media bytes,
SHA-256 media descriptors, exact 64 MiB final-plaintext accounting, preflight
size limits, canonical row/field/blob ordering, duplicate-key checks,
schema-versioned table allowlist and iterative revision-DAG validation. The
native snapshot currently reports schema 15; range tombstones are allowed only
for schema 16. Native blob IDs are HMAC-derived from snapshot ID and global row
ordinal, so they are unique across rows/tables. Non-null BLOB columns are
separate descriptors; null BLOB columns remain scalar nulls. Added adversarial
codec tests for round-trip/determinism, exact bounds, malformed versions,
duplicate fields/rows/media, corruption/truncation, revision cycles and deep
ancestry. Tests have not run yet.

Moved the existing clean-formatting failure gate in
`.github/workflows/validate.yml` to immediately after formatter correction
export/annotation and before Analyze/build/emulator work. Failing formatting
still exports the patch; clean heads still run the full required suite. This
workflow change has not run in Actions yet. The owner VM remains limited to
source editing and read-only review; no build, test, format or analysis ran
there.

## Active quote milestone task breakdown

| Task | Current evidence / status | Remaining gate |
| --- | --- | --- |
| Q1 Draft editor, exact inputs, Q-1000 sequence | Fresh head 5a71a9c full Actions passed; decimal inputs, quantity, tax, invalid draft and Q-1000 actual issue journey | None for this task |
| Q2 Immutable issue/revision/date/filter/history | Fresh native/Flutter/API checks and actual issue/history journey passed | None for this task |
| Q3 Explicit local acceptance/decline | Fresh native/Flutter and API-24/35 actual acceptance journey passed | None for this task |
| Q4 Three quote PDF styles, revisions, wide amounts, email/URI/preview | Verified on API 24/35; three-style party hierarchy visually reviewed | Run 43373569280 passed all five real PDF/copy cases on each API; reviewed the generated three-style party-layout and sample-preview pages, including wrapped long contacts and right-aligned financial totals. |
| Q5 Reviewed fixed/hourly mixed scope and durable task reuse | Fresh native and actual API-24/35 planning/task completion journey passed without creating work before completion | None for this task |
| Q6 Actual-work selection and accepted/current prices/tax/party | Fresh native and actual API-24/35 invoice journey passed; accepted/current values and customer/tax selection covered | None for this task |
| Q7 Exclusive claims, replay, paid exclusion, rollback | Fresh native race/claim checks and actual duplicate-exclusion journey passed on API 24/35 | None for this task |
| Q8 Retained quote/line provenance through replacement and purge | Fresh native replacement/purge/late-write checks, actual related-invoice navigation and source quote retention passed | None for this task |
| Q9 Released v8 → unreleased v9 migration | Frozen v8 fixture and late-install rollback passed in the 563-test native Actions gate 43379382717 | Freeze v9 before subsequent schema work after release |
| Q10 Real issue/accept/plan/complete/invoice UI journey | Merged #39; PR and main Actions runs passed 1/1 on API 24/35 | Runs 43381832106 and 43384059350 passed the full journey and post-review keyboard assertion |
| Q11 Actual accepted-price invoice PDFs/text/To/CC/bytes in three styles | Merged #39; actual-copy checks and generated pages passed on API 24/35 | Runs 43379382717, 43381832106 and 43384059350 passed PDF-copy and quote invoice checks; all three styles visually reviewed |
| Q12 Phone accessibility and responsive review | Artifact 13997334053 reviewed at 390×844 / 1.8 scale in light/dark; invoice previews and pages visually reviewed on API 24/35 | Actions visual gate passed; physical owner acceptance remains separate |
| Q13 Merge/main/internal delivery | PR #39 merged as 8da7113; main run 43384059350 passed; Play internal upload accepted | Delivery run 43385810795 submitted `0.1.0-internal.29.1` / code `216718138`; review approval, tester availability and physical installation remain separate |

## Current owner-reported bugs and final-release plan additions

| Item | Status | Evidence / next action |
| --- | --- | --- |
| Email invoice handoff always reports failure | Source fix implemented; full Android/device acceptance pending | Email used `ACTION_SEND` with an `ACTION_SENDTO` selector while attaching a PDF; changed it to attachment-capable `ACTION_SEND`. The validated source head f088d0e passed formatting, analysis, Flutter behavior, Android build and native test steps; the complete device stage has not passed. Owner device acceptance remains required. |
| Report map is blank with 49 recorded samples | Root cause reproduced in API-24 Actions; source fix and API-24/35 rerun pending | Run 43579662428 captured the actual red-screen exception: `Unsupported operation: Cannot modify unmodifiable map`. `NetworkTileProvider` receives a `const` headers map, then flutter_map mutates it to inject the package User-Agent. The provider now creates a fresh mutable headers map. The same run added a real job → report → map journey with 49 synthetic persisted samples and deterministic failed-tile widget coverage, but the new device journey stopped at the reproduced exception. A later WidgetHost assertion also failed; its relationship is unconfirmed. The map journey now closes its activities and removes its synthetic job/session in `finally`. Need exact-head Actions on API 24/35 and inspect captured maps before claiming repair. |
| Job report shows 0 samples while clocked in | Source fix implemented; exact-head Actions and owner-device acceptance pending | Samples were already recorded; `ReportStore.read` skipped the open session before reading its points. The report now returns the running session's samples as separate `provisionalPoints`, and the report screen counts and maps finalized plus provisional samples. The map opens with only provisional samples and draws them, their traces and the selected accuracy circle in yellow while finalized markers stay green. Finalized totals, work intervals, the five-minute sampling floor, and the GPS CSV remain finalized-only. Native reporting and Flutter report/map coverage were added. No local build/test ran; exact-head Actions and owner-device confirmation remain pending. See [evidence](docs/plan/evidence/nov30-job-report-live-samples.md). |
| Small worksite radius | Source/schema change implemented; owner-device transition acceptance pending | Radius supports 1.8–10,000 m, new sites default to 150 m, and the v9 migration rebuilds old site constraints without changing site records. Android geofences under 100–150 m remain best-effort. The owner's 150 m home test eventually auto-started; their manual stop while still inside did not test departure. |
| Task and task-comment images | Moved into M6.5; increased-limit and multi-photo source/UI/device coverage pending Actions | Existing-image selection supports up to 10 items per batch; the complete batch is reviewed and committed atomically after explicit **Attach photos** acceptance. Source limit is 50 MB/250 MP; each normalized private PNG is at most 5 MB, with 30 MB per selection, 20 per task and 100 MB per job. Camera photos retain review/retake/cancel. Full-screen viewing starts at the chosen image and swipes chronologically across task and comment photos. Migration, count/size, batch atomicity, metadata stripping, removal and parent cleanup require exact-head Actions evidence. |
| Full app UI/E2E screenshots and Cloudflare Pages documentation | Split into M7.6 and final public-release docs stage | The complete end-to-end inventory and reviewed per-screen/option screenshots now gate closed testing. Static user guides on Cloudflare Pages remain part of the full public release. |

Actions run 43341316880 stopped in Analyze: formatting emitted a patch for three
files, and analysis found the unsupported `BaseRequest.abort()` call in the tile
timeout handler. Applied those CI-reported formatting changes and removed the
unsupported call. Follow-up run 43342043446 passed formatting and analysis, then
reported 155 Flutter tests passed, 3 failed and 14 skipped. Two failures were
site-radius assertions still expecting the old 150 m minimum/default; updated to
the new 1.8 m minimum and 30 m default. The third synthetic map-outage test did
not force its fake image through Flutter's decoder before asserting the tile
failure callback; added the deterministic decode step already used by the other
map-outage test. Android build, native and real-device steps did not run. A fresh
exact-head Actions run is required. No local build/test/formatter was run, per
owner instruction. Run 43343448664 then stopped at analyzer because the added
`dart:typed_data` import was redundant with `flutter/services.dart`; removed it.
Run 43343863070 passed formatting and analysis, then reported 156 Flutter tests
passed, 2 failed and 14 skipped. The invalid-radius fixture still entered 149 m,
which is now valid, so it now enters 1.79 m. The site-map outage test did not
accept the new explained current-location prompt before trying to locate the
map; it now explicitly confirms the prompt before inducing a tile decode error.
Android build/native/device steps did not run. Quote run 43337896079 passed at
d03992c before these fixes were added and therefore does not validate the current
worktree. Run 43344356175 then passed formatting, analysis, Flutter behavior and
the Android debug build, but native tests reported 563 completed with one failure:
the new `TimerHostApiTest` fake messenger inherited Flutter's unsupported default
background-task-queue method, and teardown then hit an uninitialized host. Added
an inline test task queue and null-safe cleanup. API-24/35/device and later gates
did not run. A new exact-head Actions run is required; no build/test/formatter ran
on this VM.

The full quoted milestone remains incomplete until its integration gates pass.
Physical owner GPS/widget/upgrade/email and launch/legal/store gates remain tracked
above; emulator and native fixtures do not establish them.

## Archived validation history

The chronological validation record is preserved in the following files, split at entry boundaries so each remains within the maintained-file limit.

- [Continuation — JDK and CI foundation through OSM prototype merged with complete code validation](docs/plan/status-history/validation-history-01.md)
- [Durable geofence policy and native event transaction source through Versioned job creation and strict timer transport — source prepared](docs/plan/status-history/validation-history-02.md)
- [Combined iteration exact-head acceptance and main merge through Preview checks pass; Classic pagination correction and native legacy review prepared](docs/plan/status-history/validation-history-03.md)
- [Native legacy reconciliation and tax PDFs pass; full review UI source prepared through Main settings-field reveal recovery — source awaiting Actions](docs/plan/status-history/validation-history-04.md)
- [Invoice navigation follow-up through 2026-11-14 — exact-head PR #45 validation passes](docs/plan/status-history/validation-history-05.md)
- [2026-11-14 — second settings visit and PR #45 merge through 2026-11-15 — owner decision: Google Maps deferred beyond launch](docs/plan/status-history/validation-history-06.md)

See [maintainability-audit.md](docs/plan/maintainability-audit.md) for oversized source/test files and their safe split sequence.

Exact-head run [45110440339](https://github.com/centerionware/Clockrove/actions/runs/45110440339)
on `7bf6d44` passed catalog generation and the localization audit, then stopped
at the clean-formatting gate. The CI formatter identified two Dart formatting
corrections in the widget configuration test and localization audit CLI; those
exact changes are applied. Analyze, behavior tests, Android build, native tests,
and API 24/35 document rendering were skipped after the formatting failure. No
build, test, formatter or analysis ran locally. A fresh exact-head Actions run is
required to close the localization source and CI milestone.

After main advanced to `d88595b`, the localization branch was rebased and pushed
as `42dd406`. Exact-head run
[45111136795](https://github.com/centerionware/Clockrove/actions/runs/45111136795)
passed catalog generation, the full localization audit, formatting and analysis.
The behavior gate found four failures: two audit false positives for a quote
field identifier and localized Android report amount lookups inside a Kotlin
interpolation; the widget route launch test did not resolve its configured
route; and the zero-decimal quote test expected the generic field message while
the command path reports the precision-specific catalog message. These are
corrected in the pending source update. Android build, native unit tests, and
API 24/35 PDF rendering did not run. No build, test, formatter or analysis ran
locally. Full coverage still needs a green exact-head Actions run.

The next exact-head run, [45112466600](https://github.com/centerionware/Clockrove/actions/runs/45112466600)
on `c9253da`, again passed catalog generation and the full localization audit,
then stopped at formatting. The formatter's exact two test-file corrections are
applied. The behavior suite and all Android build/device gates were skipped; a
fresh exact-head Actions run is needed.

Exact-head run [45112812265](https://github.com/centerionware/Clockrove/actions/runs/45112812265)
on `d18cce5` passed generated catalog checks, both localization audits,
formatting and analysis. The behavior gate again reported 303 passed, 4 failed
and 14 skipped. The remaining failures were the mounted-widget assertion for
platform route setup, two audit false positives for Android channel/MIME/
protocol values and main's channel/version keys, and a quote test looking for
validation feedback while its lazy field was offscreen. The route test now checks
the app's platform route and generated route builder directly; the audit filters
machine protocol values while retaining a prose assertion; and the quote test
checks the catalog-backed validator output before submission, then confirms no
command is sent and the pasted input remains. Android build/native/PDF gates did
not run. No local build, test, formatter or analysis ran. A fresh exact-head
Actions run is required.

Exact-head run [45113784426](https://github.com/centerionware/Clockrove/actions/runs/45113784426)
on `e3dd5bd` passed catalog generation, both localization audit commands,
formatting and analysis. The behavior suite reached 306 passing tests, 2 audit
failures and 14 skips. Remaining findings were Android protocol/file identifiers
and the root method-channel keys, plus the actual task-photo chooser label and
pending attachment messages. The eight attachment/document handoff messages are
now translated in all 17 Android catalogs and loaded through native resources;
the audit recognizes only the documented machine-value forms. Android catalogs
were regenerated. The next exact-head Actions run must pass before localization
coverage can be marked complete. No local build, test, formatter or analysis ran.

Exact-head run [45114817097](https://github.com/centerionware/Clockrove/actions/runs/45114817097)
on `c7c278b` passed catalog generation, both localization audit commands,
formatting and analysis, then reported 306 passing tests, 2 audit failures and
14 skips. The last findings were a literal UTC suffix assembled in the
automation time display and the fully qualified CI-only camera fixture class.
The UTC suffix now comes from the time-format overlay in all 17 Flutter
catalogs, and the audit treats fully qualified `io.github` class names as
machine identifiers. The next exact-head Actions run must pass before this
localization milestone can be marked complete. No local build, test, formatter
or analysis ran.

Exact-head run [45115331773](https://github.com/centerionware/Clockrove/actions/runs/45115331773)
on `a2f29f5` passed generated catalog checks, both localization audits,
formatting and analysis, then reported 306 passing tests, 2 failures and 14
skips. Both remaining failures were audit false positives: URI host/fragment
and Android package-name arguments in the site map picker, and invoice ID
regular-expression patterns in the Android document provider. The audit now
recognizes those syntax contexts as machine values, with regression fixtures
that retain checks for visible prose. Android build, native tests and API 24/35
PDF rendering were skipped after the behavior failures. No local build, test,
formatter or analysis ran; another exact-head Actions run is required.

Exact-head run [45116071563](https://github.com/centerionware/Clockrove/actions/runs/45116071563)
on `c6e0fa4` passed generated catalog checks but stopped compiling the audit:
the pinned Analyzer 13 AST no longer exposes `NamedExpression`. No behavior or
Android validation ran. The detector now checks source context around AST
literal offsets for URI hosts/fragments and `userAgentPackageName`, avoiding
that removed type; regression fixtures continue to assert real visible prose.
No local build, test, formatter or analysis ran. A fresh exact-head Actions run
is required.

Exact-head run [45116524069](https://github.com/centerionware/Clockrove/actions/runs/45116524069)
on `eefbb6d` passed generated catalog checks and compiled/completed the
localization audit. The clean-formatting gate exported one line-wrap correction
in `tool/localization_audit.dart`; that exact correction is applied. Analysis,
behavior tests, Android build/native tests, and API 24/35 PDF rendering were
skipped. No local build, test, formatter or analysis ran; another exact-head
Actions run is required.

Exact-head run [45116893608](https://github.com/centerionware/Clockrove/actions/runs/45116893608)
on `fc9576e` passed catalog checks, localization audits, formatting and
analysis. The behavior suite reported 308 passing tests, 2 failures and 14
skips. Both failures were audit false positives for a camelCase parameter key
inside a catalog-format map and the native `clockrove-work-location`
notification channel ID. The audit now recognizes those contexts/IDs, with
fixtures that keep visible prose covered. Android build, native tests and API
24/35 PDF rendering were skipped. No local build, test, formatter or analysis
ran; another exact-head Actions run is required.

Exact-head run [45117654345](https://github.com/centerionware/Clockrove/actions/runs/45117654345)
on `31af1ef` passed generated catalogs, both localization audits, formatting
and analysis. The behavior suite reported 309 passing tests, 2 audit failures
and 14 skips. Findings were the Flutter widget method-channel name and its
native configuration field keys, plus the native `widget-stop` idempotency key.
The audit now treats channel names, bridge fields and that command key as
machine values; fixtures continue to require visible prose to be found.
Android build, native tests and API 24/35 PDF rendering were skipped. No local
build, test, formatter or analysis ran; another exact-head run is required.

Exact-head run [45118304505](https://github.com/centerionware/Clockrove/actions/runs/45118304505)
on `99cbe98` passed generated catalog checks and both localization audits,
then the clean-formatting gate found one wrap in the protocol-channel pattern.
That exact correction is applied. Analyze, behavior tests, Android build,
native tests and API 24/35 PDF rendering were skipped. The Flutter and Android
surface tests now aggregate findings across all scanned files, so the next
exact-head run reports the remaining failures together. No local build, test,
formatter or analysis ran; a fresh Actions run is required.

Exact-head run [45118887120](https://github.com/centerionware/Clockrove/actions/runs/45118887120)
on `69f625c` passed generated catalog checks and both localization audits,
then stopped at clean formatting. The formatter exported three wrapping
corrections in the aggregated Android surface scan; those exact changes are
applied. Analyze, behavior tests and all Android build/device/PDF gates were
skipped. No local build, test, formatter or analysis ran; a fresh exact-head
Actions run is required.

Exact-head run [45119264452](https://github.com/centerionware/Clockrove/actions/runs/45119264452)
on `5d90912` passed generated catalogs, both localization audits, formatting
and analysis. The aggregated behavior checks reported 309 passing tests, 2
audit failures and 14 skips. The report enumerated machine-only Flutter
business IDs, MethodChannel method names, widget configuration keys, Dart
export directives, and Android widget routes/log calls/CSV escaping. The audit
now recognizes those source contexts, with fixtures that still require visible
copy to be detected. Android build, native tests and API 24/35 PDF rendering
were skipped. No local build, test, formatter or analysis ran; another
exact-head run is required.

Exact-head run [45120470875](https://github.com/centerionware/Clockrove/actions/runs/45120470875)
on `bc71a61` passed generated catalog checks and both localization audits,
then stopped at clean formatting. The formatter exported two wrapped test
calls, the channel-method set layout, and one ternary wrap; those exact changes
are applied. Analyze, behavior tests and all Android build/device/PDF gates
were skipped. No local build, test, formatter or analysis ran; another fresh
exact-head Actions run is required.

Exact-head run [45120815685](https://github.com/centerionware/Clockrove/actions/runs/45120815685)
on `5899060` passed generated catalogs, both localization audits, formatting
and analysis. The behavior suite reported 311 passing tests, 1 audit failure
and 14 skips. The aggregated Flutter scan isolated the last finding to the
multiline `widgetChannel.invokeMapMethod` `jobId` key: the prior 160-character
context missed the call site. The bounded source context is widened and the
fixture now matches the production call layout. Android build, native tests and
API 24/35 PDF rendering were skipped. No local build, test, formatter or
analysis ran; another exact-head run is required.

Exact-head run [45121426265](https://github.com/centerionware/Clockrove/actions/runs/45121426265)
on `a959b86` passed catalog generation, both localization audits,
formatting, analysis, and the 311-test behavior suite. Android compilation
failed because the new cost-category map referenced three `R.string.actual_cost_*`
names that are not generated. The map now uses the existing localized
`report_pdf_cost_*` resources from all Android catalogs. Native tests and API
24/35 PDF rendering were skipped after compilation failed. No local build,
test, formatter or analysis ran; another exact-head run is required.

Exact-head run [45122220513](https://github.com/centerionware/Clockrove/actions/runs/45122220513)
on `ae0ac93` passed catalog generation, both localization audits,
formatting, analysis, and the 311-test behavior suite. Android compilation
then found a missing app-resource import in `InvoiceStore.kt` and three report
payment resource IDs that were absent from Android catalogs. `InvoiceStore.kt`
now imports `R`, and the CSV activity labels use existing localized report
payment-title resources. Native tests and API 24/35 PDF rendering were skipped
after compilation failed. No local build, test, formatter or analysis ran; a
fresh exact-head run is required.

Exact-head run [45123098879](https://github.com/centerionware/Clockrove/actions/runs/45123098879)
on `55a32e1` passed catalog generation, both localization audits, formatting,
analysis, all 311 behavior tests, and the Android app build. Instrumentation APK
assembly then found that `InvoiceBlobStorageDeviceTest` still called
`InvoiceCopyStore.read` without its required Android context. The device test
now passes its instrumentation target context. Native tests and API 24/35 PDF
rendering were skipped after test APK compilation failed. No local build, test,
formatter or analysis ran; a fresh exact-head run is required.

Exact-head run [45124237399](https://github.com/centerionware/Clockrove/actions/runs/45124237399)
on `24212c2` passed catalogs, both localization audits, formatting, analysis,
all 311 behavior tests, Android app compilation, release Java compilation, and
instrumentation APK assembly. Native unit-test compilation found two tests
using the old one-argument localized filename API and one obsolete generic type
argument on `RuntimeEnvironment.getApplication`. Those call sites now pass the
Android context or use the updated API. Native execution and API 24/35 PDF
rendering were skipped after test compilation failed. No local build, test,
formatter or analysis ran; a fresh exact-head run is required.

Exact-head run [45125375290](https://github.com/centerionware/Clockrove/actions/runs/45125375290)
on `c29b1a1` passed catalogs, both localization audits, formatting, analysis,
all 311 behavior tests, Android and release compilation, and instrumentation
APK assembly. Native JUnit completed 759 tests with 8 failures: invoice and
quote tests still assumed English-only copy, and quote filenames exposed a
missing third format placeholder in every Android locale. The tests now read
localized expectations and assert locale-independent filename structure; all
Android catalog templates include the quote revision value, and generated
resources have been refreshed. API 24/35 PDF rendering was skipped after the
native failures. No local build, test, formatter or analysis ran; a fresh
exact-head run is required.

Exact-head run [45127419079](https://github.com/centerionware/Clockrove/actions/runs/45127419079)
on `3d5a5bb` passed generated catalogs, both localization audits, formatting,
analysis and all 311 behavior tests. The Android app build retried but could
not download `org.jetbrains:annotations:13.0` because Maven Central returned
HTTP 429. Android compilation, native tests and API 24/35 PDF rendering were
skipped. No local build, test, formatter or analysis ran; the Android and
document-validation gates need a fresh exact-head run after dependency
resolution is available.

Exact-head run [45128133481](https://github.com/centerionware/Clockrove/actions/runs/45128133481)
on `0d1ea6e` cleared catalogs, localization audits, formatting, analysis,
all 311 behavior tests, Android and release compilation, instrumentation APK
assembly, and all 759 native unit tests. API 24 document/device instrumentation
reported three failures: the business-report PDF left a page open when an
earlier exception occurred, and two history/map tests still searched for the
old `Job report` tab label instead of the current `Work report`. PDF cleanup
now finishes an active page, and those tests target the visible tab label.
The invoice billing device flow used the same obsolete label and now targets
`Work report` as well.
API 35 rendering and invoice-viewer validation did not run after the API 24
failures. No local build, test, formatter or analysis ran; another exact-head
Actions run is required.

Exact-head run [45130659210](https://github.com/centerionware/Clockrove/actions/runs/45130659210)
on `8ab3e16` passed catalog checks, localization audits, formatting, analysis,
all 311 behavior tests, Android and release compilation, instrumentation APK
assembly, and all 759 native unit tests. API 24 PDF/device instrumentation
still found an unescaped literal percent in the localized report-margin format
and one GPS test waiting for `CSV export` instead of the visible `Export CSV`.
The Android catalog generator now escapes literal percent signs in formatted
Flutter aliases across locales, and the device test follows the visible label.
API 35 rendering and invoice-viewer validation were skipped after API 24
failed; the exact-head PR check records validation of these follow-up fixes.
No local build, test, formatter or analysis ran.

Exact-head run [45132754657](https://github.com/centerionware/Clockrove/actions/runs/45132754657)
on `98a7d3e` passed the localization/resource checks, formatting, analysis,
all 311 behavior tests, Android/release compilation, instrumentation APK
assembly and all 759 native unit tests. The API 24 suite passed the PDF format
case and the earlier CSV label assertion, leaving one GPS device failure: the
map button is below the report scroll viewport, and that test waited without
revealing it. The GPS test now uses the same accessibility scroll and swipe
reveal as the passing report-map device test. API 35 and invoice-viewer checks
were skipped after the API 24 failure; the exact-head PR check validates this
last test adjustment. No local build, test, formatter or analysis ran.

Exact-head run [45134781152](https://github.com/centerionware/Clockrove/actions/runs/45134781152)
on `04207c1` passed catalogs, localization audits, formatting, analysis, all
311 behavior tests, Android/release compilation, APK assembly, all 759 native
unit tests, and all 30 API 24 report/PDF device tests, including the GPS map
reveal and literal-percent PDF fix. The invoice-billing device flow then found
its task editor button is `Save`, not `Save task`. Its later report/review
assertions also used superseded copy; they now follow `Export PDF` and `No
eligible work in this selection.` API 35 and invoice-viewer validation did not
run after the API 24 invoice-billing failure; the exact-head PR check validates
these invoice-flow label corrections. No local build, test, formatter or
analysis ran.

Exact-head run [45137008771](https://github.com/centerionware/Clockrove/actions/runs/45137008771)
on `439e332` passed catalogs, localization audits, formatting, analysis, all
311 behavior tests, Android/release compilation, APK assembly, and all 759
native unit tests. Real Android invoice payment instrumentation found one more
stale English assertion: invalid precision is now exposed as the catalog-backed
`Enter an amount with up to 2 decimal places.` API 35 rendering and invoice-viewer
checks were skipped after this API 24 failure. The test now expects the current
message; a fresh exact-head Actions run is required. No local build, test,
formatter or analysis ran.

Exact-head run [45139224460](https://github.com/centerionware/Clockrove/actions/runs/45139224460)
on `c4a5103` passed catalog checks, both localization audits, formatting,
analysis, all 311 behavior tests, Android/release compilation, instrumentation
APK assembly, and all 759 native unit tests. API 24 report/PDF and invoice
payment instrumentation advanced past the corrected precision assertion; the
quote billing device flow then found two stale `Save task` labels. The save
actions now use `Save`. API 35 and invoice-viewer checks were skipped after the
API 24 quote-flow failure. A fresh exact-head Actions run is required. No local
build, test, formatter or analysis ran.

Exact-head run [45141596331](https://github.com/centerionware/Clockrove/actions/runs/45141596331)
(`0a6c070`) passed catalogs, localization audits, formatting, analysis, 311
Dart tests, Android/release compilation, instrumentation assembly, and 759
native tests. API 24 quote flow found a stale `Save task` label; API 35 and
viewer checks were skipped. No local validation ran.

Exact-head run [45144258534](https://github.com/centerionware/Clockrove/actions/runs/45144258534)
(`91fe25b`) passed catalogs, localization audits, formatting, analysis, 311
Dart tests, Android/release compilation, instrumentation assembly, and 759
native tests. API 24 quote flow found a missing catalog colon in its expected
`Invoice total: USD 403.13` label; API 35 and viewer checks were skipped. No
local validation ran.

Exact-head run [45146903159](https://github.com/centerionware/Clockrove/actions/runs/45146903159)
(`2cf8af7`) passed static, Dart, build, and native checks plus API 24 report,
invoice, and quote flows. Task-photo flow found a stale `Task notes and photos`
assertion, corrected to `Task notes & photos`; API 35 was skipped. No local
validation ran.

Run [45241249815](https://github.com/centerionware/Clockrove/actions/runs/45241249815)
on `867878e` passed localization checks, formatting, analysis, 311 behavior
tests, Android/release builds, instrumentation assembly, 759 native tests, and
release tooling. Help navigation failed to find `TimerScreen` on both APIs.
API 35 quote-PDF extraction left page footers inside a long total, stopping
preview generation; dependent quote/task-media checks and five viewer cases
then lacked quote preview files. Help now starts from its Help button with
English catalogs; PDF assertions remove the full quote footer; CI includes
failed-suite diagnostics in the final summary. Exact-head validation is pending; no local builds or tests ran, and localization acceptance stays open.

Run [45265770690](https://github.com/centerionware/Clockrove/actions/runs/45265770690) (`bacad38`) passed static, Dart, build,
native, and release checks; it failed formatting, API 24/35 picker setup, settings accessibility, and quote PDF text. Five
viewer misses followed preview generation stopping. See [PR #82 evidence](docs/plan/evidence/pr82-validation-recovery.md).

Exact PR-head [45275793641](https://github.com/centerionware/Clockrove/actions/runs/45275793641) (`ce58783`) passed.
Merged-main [45283121562](https://github.com/centerionware/Clockrove/actions/runs/45283121562) (`e2a0d18`) failed only API 24
picker: the helper selected Downloads, which cannot see the fixture under `/sdcard/Download`. The fix retries revealing and
requires internal storage before opening the fixture directory. Exact-main Actions pending; no local build/test; localization stays open.
M7.7 automatic backups and large archives: WorkManager plus a headless Flutter worker, SAF folder + optional encryption, daily/weekly/monthly/yearly retention, plaintext restore, 64-bit archive lengths, and no configured record/media-count cap. Exact-head run [46102928746](https://github.com/centerionware/Clockrove/actions/runs/46102928746) passed all Android API 24/35 journeys; WorkManager/Drive/4 GiB owner checks remain open. See [evidence](docs/plan/evidence/nov27-auto-backup.md).

M7.8 quick share (PR #105): task photos and comments/comment photos open an Android chooser; text-only comments share as text. Run [45939607641](https://github.com/centerionware/Clockrove/actions/runs/45939607641) and stacked run [46102928746](https://github.com/centerionware/Clockrove/actions/runs/46102928746) passed; receiving-app behavior remains unverified.
M7.10 edge-to-edge system bars: the app targets API 36, so Android 15+ draws it under the status and navigation bars; only 13 of 95 screens reserved those insets, so bottom controls sat under the back/home/menu bar. A `SystemBarSafeArea` now wraps the navigator through `MaterialApp.builder` and reserves the bottom and side insets for every route, dialog, and sheet, while app bars keep the top inset. Exact-head CI validation pending; a physical three-button-navigation phone and landscape side navigation remain unverified. See [evidence](docs/plan/evidence/nov29-system-bar-insets.md).
M7.9 Zillow site link (PR #108, open): exact-head run [46119471270](https://github.com/centerionware/Clockrove/actions/runs/46119471270) passed. Open Zillow reverse-geocodes valid site coordinates to a house-level address and falls back to the job customer's address only when no house number is found. Live browser resolution and address accuracy remain unverified on a device.
M7.11 restore apply diagnostics: restoring a job-less backup failed on two devices with only `native-APPLY_FAILED` / "The backup could not be applied atomically", which eleven different checks produced. Each path now appends a bounded identifier-only detail (failing table plus SQLite constraint, `foreign-key`, `job-deletion-fence`, `location-graph`, `revision-graph`, `state-version`), and a cross-device test restores a job-less backup and a backup whose only job was deleted onto a freshly installed database. The cross-device test also exposed the actual defect: the purge-skip check read `job_deletions` after the import inserted the backup's own fence, so the deleted job's head was dropped and the fence rejected. Purge ids are now captured before applying rows. Validate run [46234812775](https://github.com/centerionware/Clockrove/actions/runs/46234812775) passed on head `e3420dc`; the owner's archive is not yet reproduced. A retry then reported `location-graph:0:0:3:0:0`: three live location heads whose sample row no longer exists, which the post-apply check treated as corruption. The app itself deletes samples past a finalized session end (earlier stop, corrected end, finalized departure) without writing a revision, so those heads are legitimate portable state; the check now fails only when the import restored a head whose backup also carried the point row and then left the sample out. Validate run [46244942075](https://github.com/centerionware/Clockrove/actions/runs/46244942075) passed on code head `8db99b3` for PR #115, based on `45ad79c`; the owner's archive is still not reproduced. See [evidence](docs/plan/evidence/nov29-restore-apply-diagnostics.md).
