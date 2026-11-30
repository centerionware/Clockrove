# Automatic Play delivery

The owner reports the initial versionCode 1 bundle uploaded manually and authorizes
closed testing from main. `SERVICE_ACCOUNT_JSON` and all four `UPLOAD_*` secrets
are configured. The same upload keystore is used for closed testing and production.
The closed testing `alpha` track and its testers must exist in Play Console before
the first automatic submission; an upload does not create or invite testers.

## Main pushes

Pull requests into main run the Validate workflow, and the Protect Main ruleset
requires the `android` check before a pull request can merge, so the merged main
commit is not validated again. The Play delivery workflow listens to the main
push and builds that exact commit; a push that never passed the pull-request
gate cannot publish. PR runs have no publishing secrets and never trigger
delivery. Queues retain up to GitHub's supported 100 pending runs instead of
cancelling earlier pushes. One publishing queue covers both tracks, from version
allocation through store submission.

Closed testing versionName is the automated `0.2.N` series beginning at `0.2.1`.
N is one greater than the highest `0.2.N` name already published on Play, so no
manual version increment is required. A failed attempt that never committed to
Play reuses the same name; a retry after a committed upload advances it. The publisher opens a temporary Play
edit, enumerates AAB/APK codes and every track's releases, and chooses the greater
of `max published + 1` and seconds since 2020. The edit is then aborted. Invalid
history or Android's code limit stops the workflow. A retry re-reads Play history;
previously published versionCodes are never intentionally reused. Upload races
with a separate manual console operation fail rather than claiming success.

The workflow builds/signs an AAB with the committed lockfiles and saved key,
verifies the signature, and uses locked Fastlane to submit to the closed testing
`alpha` track. Each submission writes en-US Play release notes from the first
lines of commit subjects since the previous published build (tag deliveries use
the previous `v*` tag), capped at Play's 500-character limit. Commit subjects are
store metadata, not app UI copy, so the application catalogs do not apply.
No binary artifacts or keys are uploaded publicly by regular delivery. Temporary
credential files are cleaned even on failure. Setup/API permission failures are
reported as failures, never deployment successes. No SERVICE_ACCOUNT_JSON value
is committed or printed.

## Version tags

Push `vMAJOR.MINOR.PATCH` on a validated main-branch commit. This selects production
versionName exactly (for example v1.2.3 builds 1.2.3); no pubspec edit is needed.
The pipeline checks that the tag commit is on main; that commit must already have
passed the required pull-request validation before it reached main. Malformed tags
and untested/fork commits cannot publish.

Production is enabled once with repository variable `PRODUCTION_READY=true`, only
after the full app/readiness/device gates and Play testing/production eligibility
are satisfied. It is currently disabled. This is not a per-build approval or
manual version bump. Thereafter eligible tags automatically build/sign and submit
production with automatic release intent, subject to Google's review/account
rules. Do not use tags to publish the unfinished prototype as the paid product.

Closed testing and production success messages distinguish upload/submission
from approval and actual availability. Source: `.github/workflows/play-delivery.yml`.
Ruby 3.3.6, Bundler 2.5.23 and Fastlane 2.228.0 are pinned; Gemfile.lock was resolved
on Actions, not on the development VM. No local builds/tests are permitted.
