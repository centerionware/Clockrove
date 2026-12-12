# December 12 credit receipts, task photos and navigation

[PR #148](https://github.com/centerionware/Clockrove/pull/148) introduced
these changes at [`d18ba495`](https://github.com/centerionware/Clockrove/commit/d18ba4955b5d0dda07a1b9cdc6f3192f0113648c).
They reached main with [PR #149](dec12-widget-help-locales.md) in
[merge commit `db7fd130`](https://github.com/centerionware/Clockrove/commit/db7fd13008fa81e7cedc5840386e73a23684f14e).

## Credit receipts

Select a credit from the job's credit list and open its receipt to preview the
PDF, save it, email it to the customer or share it through Android. The receipt uses
the company's invoice style, logo and contact details. It shows the job,
customer, currency, amount, payment method, optional note and time received
in the credit's recorded time zone. The app localizes the receipt and email
using the selected language.

The receipt is generated from the current credit. It does not consume an
invoice number or create another financial record. Editing a credit changes
future receipts. Removing it prevents generating another receipt. Previously
saved or shared PDFs remain independent copies.

## Task photos and workspace navigation

Pinch to zoom up to 5× during task photo review or in the full-screen viewer.
Drag to pan while zoomed. At normal scale a horizontal swipe moves between
photos. Returning to normal scale restores paging.

The workspace menu uses the innermost active job or quote to show relevant
destinations, including when a modal covers the job screen. Closing a nested
screen restores the previous section. Deferred cleanup checks that the
navigation provider is still mounted.

## Validation

[Validate run 48908414544](https://github.com/centerionware/Clockrove/actions/runs/48908414544)
passed on `d18ba495` on December 12. The [Android job](https://github.com/centerionware/Clockrove/actions/runs/48908414544/job/150417224435)
reported the following results.

- Flutter passed 426 tests and skipped 14. Passing cases covered opening and
  emailing a credit receipt, job menu destinations and swiping between photos.
- Native unit tests passed, including receipt generation from a live credit
  and rejection after removal on API 24 and 35.
- The main instrumentation suite passed 31 tests on each emulator. Both
  emulators also passed the job credit, quote billing and task media journeys.
  The separate invoice and quote preview step passed all 14 tests.
- Generated catalog parity passed. The audit reported 2,603 candidates and
  no missing Android catalog keys. Formatting and static analysis passed.

The additional Android compatibility matrix was disabled. The separate
Cloudflare Workers build reported failure. The swipe test does not establish
physical two-finger behavior. Check pinch, pan and paging on a physical
device. The email test covers opening the handoff. Delivery remains unverified.
