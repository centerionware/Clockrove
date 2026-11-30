# Clockrove development instructions

Read the project documentation from the `documentation` branch before implementing or changing behavior. Fetch it with `git fetch origin documentation` and read [`app_plan.md`](https://github.com/centerionware/Clockrove/blob/documentation/app_plan.md); it is the product-contract index and ordered handoff to Luna, so follow its linked contract and milestone documents. Update `plan_status.md` and the evidence archive as work completes, in a documentation-only pull request targeting `documentation`; do not mark work complete based on scaffolding or mocked native behavior. `main` keeps code, tests, workflows, this file, the README, the contributor guide, the license, and the website.

## Working agreement

- Owner instruction: do not build or test on this VM. All builds and tests run through GitHub Actions. Local file editing and read-only review are allowed.

- Implement one milestone at a time, in dependency order. Continue through independent work when credentials or devices block another step.
- Inspect the actual environment, repository, and installed tools before assuming setup exists. Do not overwrite an existing remote or unrelated user work.
- Record concrete validation results and unresolved blockers in the plan. Never claim an Android build, device test, store upload, or publication passed without evidence.
- Put documentation-only changes in a separate pull request targeting the `documentation` branch. Plan status, the evidence archive, and other planning documentation do not live on `main`, and they must not be bundled with code changes because a mixed pull request forces another full validation run for text that cannot affect the build.
- The `documentation` branch contains only `app_plan.md`, `plan_status.md`, and `docs/`. Do not add code, tests, workflows, or website files there; those belong on `main`, where validation runs.
- Keep changes small enough to review. Avoid speculative server infrastructure and unrelated refactors.
- Keep maintained source, test, and documentation files at or below 1,000 lines. Split by cohesive feature or topic before adding to an oversized file; the existing audited exceptions and non-conflicting order are tracked in [the maintainability audit](https://github.com/centerionware/Clockrove/blob/documentation/docs/plan/maintainability-audit.md). Do not split files while an open PR is actively changing them.
- Pin toolchains and dependencies when selected, commit application lockfiles, and document setup commands. Do not use floating `latest` versions in CI.
- Add tests for time calculations, concurrent commands, migrations, geofence transitions, CSV safety, and backup merge integrity as these behaviors are implemented.

## Architecture and invariants

- Flutter/Dart UI and shared domain code; Riverpod presentation state; native Kotlin Android integrations; SQLite persistence. Future iOS adapters implement the same contracts.
- The native Android repository owns database writes. App, widgets, notification actions, and geofence events use the same serialized command boundary and committed state.
- At most one open session; reject overlapping finalized intervals. Clock changes and duplicate callbacks must not create negative or duplicate work.
- Manual actions win over automation. Geofences never silently switch the running job. Missing GPS does not prove departure.
- Store UTC timestamps, timezone context, actual location timestamps, and accuracy. Ten-minute sampling is a target, not a delivery guarantee.
- Record location history only during work. When a departure is finalized retrospectively, remove points beyond the resulting session end.
- Default maps work without credentials. Map failures never block manual timekeeping, boards, reports, or exports.
- No analytics, server, account system, task timers, or recurring billing at launch.
- Backup merge is previewed and transactional, resolves conflicts explicitly, and never starts timers or silently enables geofences.

## Localization

Every string Clockrove presents to users must come from the localization catalog. This includes labels, accessibility descriptions, tooltips, errors, empty states, Help, notifications, widgets, and app-generated document and email text. Use catalog keys for complete messages, with named placeholders and plural forms where needed. Keep user-entered text and stored identifiers intact.

- Flutter catalogs live at `localizations/<language-tag>.yaml`. Give each message a stable key and look it up through the localization API. If a locale catalog approaches 1,000 lines, put new messages in a focused file under `localizations/flutter/<language-tag>/`; the generator merges these overlays and rejects duplicate keys. Keep each maintained catalog file below 1,000 lines. Keep native resource keys and translations aligned for Android surfaces. Settings follows the phone language by default and honors a saved language override.
- When you add, change, or remove visible copy, please update the English catalog and every supported translation in the same change. Android entries can use `@flutter:messageKey` when the same message already exists in Flutter, keeping one translation source and matching placeholders. A short translator note helps when a label is ambiguous or space is limited. If you touch a screen with hard-coded copy, move the affected strings into the catalog as part of the change.
- Review the localization audit and catalog-parity results in GitHub Actions. Verify the messages on the changed surfaces, including accessibility and error states. Record any remaining migration work in the plan and keep full-coverage acceptance open until it is verified.

## Public repository and release boundaries

- Intended repository: `centerionware/Clockrove`, public. Intended application ID: `io.github.centerionware.clockrove`.
- Publish this file, the plan, tests, workflows, and contributor documentation. Keep local skills out of Git.
- Do not commit signing keys, store credentials, map credentials, real location data, personal backups, or private diagnostic logs. Use synthetic test fixtures.
- Do not weaken `.gitignore` or force-add ignored files to publish local configuration. Review the staged file list before a push.
- Untrusted pull-request code must never access signing/publishing secrets. Production tags must refer to tested main-branch commits.
- Store credentials and account/listing setup are supplied manually by the owner. Missing credentials block publication, not local development.
- The source-available licensing intent is documented in the plan. Do not substitute an open-source license or claim audit history is tamper-proof.

## Optional local skills

The original workspace includes ignored skills in `.local-skills/`:

- `clockrove-milestones/SKILL.md`: milestone implementation and evidence-based handoff.
- `clockrove-native-tracking/SKILL.md`: native location, widgets, and recovery validation.
- `clockrove-release/SKILL.md`: release readiness and publishing workflow.

These are local supplements, not build dependencies. If they are absent in a clone, use this file and `app_plan.md` from the `documentation` branch. To use them in this workspace, read the relevant `SKILL.md` explicitly; automatic discovery is not assumed. Do not require contributors to have private skills or a particular AI model.
