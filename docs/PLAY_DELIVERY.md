# Automatic Play delivery

The owner approved production release on 2026-12-21. `SERVICE_ACCOUNT_JSON` and
all four `UPLOAD_*` secrets are configured, and the same permanent upload key is
used for every release. `PRODUCTION_READY=true` is set on the repository.
The open testing `beta` track and its testers must exist in Play Console; an
upload does not create or invite testers.

## Main pushes

Pull requests into main run the Validate workflow, and the Protect Main ruleset
requires the `android` check before a pull request can merge. The Play delivery
workflow listens to the main push and builds that exact commit; a push that never
passed the pull-request gate cannot publish. PR runs have no publishing secrets
and never trigger delivery. Queues retain up to GitHub's supported 100 pending
runs instead of cancelling earlier pushes. One publishing queue covers both open
testing uploads and production promotions, from version allocation through store
submission.

Open testing versionName is the automated `1.0.N` series beginning at `1.0.0`.
N is one greater than the highest `1.0.N` name already published on Play, so no
manual version increment is required. A failed attempt that never committed to
Play reuses the same name; a retry after a committed upload advances it. The
publisher opens a temporary Play edit, enumerates AAB/APK codes and every track's
releases, and chooses `1` for an empty Play history or `max published + 1`
otherwise. The edit is then aborted. Invalid history or Android's code limit
stops the workflow. A retry re-reads Play history; previously published
versionCodes are never intentionally reused. Upload races with a separate manual
console operation fail rather than claiming success.

The workflow builds/signs an AAB with the committed lockfiles and saved key,
verifies the signature, and uses locked Fastlane to submit to the open testing
`beta` track. Each submission writes en-US Play release notes from the first
lines of commit subjects since the previous published build, capped at Play's
500-character limit. Commit subjects are store metadata, not app UI copy, so the
application catalogs do not apply. No binary artifacts or keys are uploaded
publicly by regular delivery. Temporary credential files are cleaned even on
failure. Setup/API permission failures are reported as failures, never deployment
successes. No SERVICE_ACCOUNT_JSON value is committed or printed.

## Version tags

Push `vMAJOR.MINOR.PATCH` on a main-branch commit. The workflow promotes the
latest completed open testing release to the `production` track using the bundle
already uploaded to Play; it does not rebuild or upload another AAB and does not
allocate another versionCode. The production release name must match the tag
version (for example `v1.0.0` promotes a `1.0.0` open testing release). The
pipeline checks that the tag commit is on main and that `PRODUCTION_READY=true`;
malformed tags and untested/fork commits cannot publish. Promotion uses the Play
edit API with automatic review submission (`release_status=completed`), so store
review approval and live availability remain separate outcomes from a successful
promotion.

Open testing and production success messages distinguish upload/submission and
promotion from approval and actual availability. Source:
`.github/workflows/play-delivery.yml`. Ruby 3.3.6, Bundler 2.5.23 and Fastlane
2.228.0 are pinned; Gemfile.lock was resolved on Actions, not on the development
VM. No local builds/tests are permitted.
