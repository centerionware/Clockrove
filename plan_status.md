# Clockrove task status

Geofence candidate fix and pending acceptance are tracked in [November 13 regression evidence](docs/plan/evidence/geofence-nov13.md).
Updated 2026-12-15. Product contract: [app_plan.md](app_plan.md).
Statuses describe evidence, not intent.

## December 21 Play open testing and V1.0.0 production promotion

PR [#161](https://github.com/centerionware/Clockrove/pull/161) and follow-up PR
[#162](https://github.com/centerionware/Clockrove/pull/162) moved Play delivery
from closed testing `alpha` to open testing `beta`, removed the time-based
versionCode floor in favor of `1` for an empty Play history or
`max published + 1`, started the automated open testing versionName series at
`1.0.0`, and changed `vMAJOR.MINOR.PATCH` tag runs to promote the latest completed
open testing bundle to production without rebuilding or re-uploading an AAB.
Main push [run 50872109637 attempt 2](https://github.com/centerionware/Clockrove/actions/runs/50872109637)
accepted open testing versionCode `219512457` / versionName `1.0.0` at
2026-12-21 18:53:42 UTC. Tag `v1.0.0` on main commit `06419dda` ran
[Play delivery 50874350921](https://github.com/centerionware/Clockrove/actions/runs/50874350921),
which skipped the rebuild job and promoted that same open testing versionCode
`219512457` to production at 18:55:14 UTC. This proves upload and promotion
submission only; Play review approval, live production availability, tester
installation and physical-device behavior remain unverified.

Details: [December 21 Play release automation evidence](docs/plan/evidence/dec21-play-open-testing-v1.md).

## December 15 Combined widget refresh

[PR #159](https://github.com/centerionware/Clockrove/pull/159) changes how
expanded Combined reads the active timer and reorganizes Validate around a
published GHCR toolchain image plus 8 Flutter and 10 shared-APK device workers
on API 24 and 35. [The M4 evidence](docs/plan/evidence/dec15-combined-widget.md)
records the earlier Android host failures, correction `c409d68d`, the passing
[Validate run 49501909615](https://github.com/centerionware/Clockrove/actions/runs/49501909615)
on head `67fc17bc`, and the policy and Android 15 recovery corrections. [The
validation matrix evidence](docs/plan/evidence/dec15-android-validation-matrix.md)
documents the job layout, suite dispatch, emulator and install recovery,
per-shard artifacts, and the
[verified Android toolchain image](https://github.com/centerionware/Clockrove/actions/runs/49493726817)
(`sha256:5e19f1eac8e8366a3da1685726baa7a1dfaa8343278fe7c095527d3ee8aecb98`).
All 22 executed validation jobs succeeded, including all 18 API 24/35 device
shards. Physical launcher acceptance remains open.

## December 12 credit receipts, photos, navigation, widgets, Help and languages

[PR #148](https://github.com/centerionware/Clockrove/pull/148) and
[PR #149](https://github.com/centerionware/Clockrove/pull/149) reached main in
[`db7fd130`](https://github.com/centerionware/Clockrove/commit/db7fd13008fa81e7cedc5840386e73a23684f14e).
Both PR heads passed GitHub Actions Validate, including Android API 24 and 35.
The wider compatibility matrix was disabled. The separate Cloudflare Workers
builds failed.

- [Credit receipts, task photo zoom and job and quote navigation](docs/plan/evidence/dec12-credit-receipts-photos-navigation.md)
  passed [validation on `d18ba495`](https://github.com/centerionware/Clockrove/actions/runs/48908414544).
  Physical pinch and pan checks remain open.
- [Timer and Combined widget refresh, offline Help and 87 locale choices](docs/plan/evidence/dec12-widget-help-locales.md)
  passed [validation on `dd8e3dc3`](https://github.com/centerionware/Clockrove/actions/runs/49005637759).
  Physical launcher and lock-screen checks and human translation review remain open.

## December 9 job credit corrections

Code PR [#141](https://github.com/centerionware/Clockrove/pull/141) at exact head
`28bab3e` lets an owner tap a credit row to edit or delete it. Editing records a
replacement and voids the original instead of rewriting history; deletion
writes an immutable void. An entry already applied to a live invoice is locked
until that invoice is voided. Schema 20 adds `job_credit_voids`, with backup
export/import, 19 → 20 archive migration, conflict grouping and purge
retention. The invoice PDF balance due now sits right-aligned in the total's
amount column, directly below the total. Exact-head Validate run
[48199262173](https://github.com/centerionware/Clockrove/actions/runs/48199262173)
passed 424 Flutter tests, 870 native tests, all API 24/35 journeys including
`job-credits` (`edit=true delete=true`), 31 native instrumentation tests on each
API, actual-document checks and release tooling. The owner also confirmed that
voiding a credit-applied invoice releases the credit for the next invoice. The
code PR merged into `main` as `e88b60d` on 2026-12-09. Physical-device visual
review and owner translation review remain open.

Details: [December 9 credit correction evidence](docs/plan/evidence/dec9-job-credits-edit-delete.md).

## December 8 edge-to-edge and widget reliability

Code PR [#137](https://github.com/centerionware/Clockrove/pull/137) enables
edge-to-edge on API 24–34, fixes stale combined-widget timer rows, removes the
workspace navigation from widget setup, and makes widget surfaces transparent.
Exact-head Validate run 47995739527 on `a458460` passed, including 31 actual
Android tests on each API and the new cross-widget checks. Details:
[December 8 evidence](docs/plan/evidence/dec8-edge-to-edge-widgets.md).

## December 8 per-job credits

Code PR [#139](https://github.com/centerionware/Clockrove/pull/139) at exact head
`8d8a659` adds append-only per-job credits with a job navigation entry and a
credits screen, applies available credits after subtotal and tax on newly
prepared invoices, and carries the remainder forward. A $50.00 credit against a
$25.00 invoice leaves $25.00 available; the next $30.00 invoice uses $25.00 and
shows $5.00 due. Invoice PDFs and details show the applied credit, and report
outstanding uses the credit-adjusted balance. Schema 19 adds the credit ledger
and invoice applications with idempotent migration and backup/restore wiring.
Exact-head Validate run
[48127228541](https://github.com/centerionware/Clockrove/actions/runs/48127228541)
passed 421 Flutter tests, 862 native tests, all API 24/35 journeys including
`job-credits`, 31 native instrumentation tests on each API, actual-document
checks and release tooling. The PR remains open and unmerged. Physical-device
acceptance and owner translation review remain open.

Details: [December 8 credits evidence](docs/plan/evidence/dec8-job-credits.md).

## December 6 combined hourly and per-task billing

Code PR [#135](https://github.com/centerionware/Clockrove/pull/135) at final head
`4870df0` adds a combined mode for finalized time and completed task prices, a
main default inherited by new jobs, explicit per-job selection, and combined
quote scope and invoicing. Exact-head Validate run
[47695517689](https://github.com/centerionware/Clockrove/actions/runs/47695517689)
passed 419 Flutter tests, 848 native tests, all API 24/35 journeys (including
`combined-billing`, `quotes` and both backup journeys), the actual-document
viewer and release tooling. The API-24 quote-field flake was repaired with a real
key-event fallback rather than a rerun. The PR remains open and unmerged.
Cloudflare Workers Builds fails on this head and on base `49eecef`; it is
unrelated website infrastructure.

Details: [December 6 evidence](docs/plan/evidence/dec6-combined-billing.md).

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
copy are still pending. Translation instructions live with the source catalogs.

## November 23 localization source update

The historical source and CI record is preserved in [localization source update — November 23](docs/plan/status-history/localization-source-update-nov23.md).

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
