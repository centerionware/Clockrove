# Clockrove

Local-first Android timekeeping, location history and job boards. Implementation
is in milestone 2: manual timer controls, native persistence and location
integrations are being validated as a development prototype. Android launch
requires all milestones 1–8 in [app_plan.md](https://github.com/centerionware/Clockrove/blob/documentation/app_plan.md). Track individual tasks
and actual validation in [plan_status.md](https://github.com/centerionware/Clockrove/blob/documentation/plan_status.md).

## Rights and contribution

Clockrove's source is open under the [Clockrove Source-Available License](LICENSE):
reading, audit, personal noncommercial builds and contribution forks are
allowed. It is not a free license: the built app and forks may not be published,
redistributed, sold or used commercially, and competing distribution needs
written permission. Third-party components keep their own licenses. Read
[CONTRIBUTING.md](CONTRIBUTING.md).

The public legal documents live in the static site and are the pages linked from
the Play Store listing: [Privacy Policy](website/legal/privacy.html),
[Data Use Policy](website/legal/data-use.html), [Terms of Use](website/legal/terms.html)
and [Source-Available License](website/legal/license.html).

## Toolchain and setup

Pinned Flutter: **3.50.1**, bundled Dart **3.14.0**. Official downloads and checksums:
https://storage.googleapis.com/flutter_infra_release/releases/releases_linux.json

Builds and tests run exclusively through GitHub Actions; do not execute build,
analysis, formatting or test commands on this development VM. Edit and review
source locally, push a reviewed change, then inspect the Validate workflow run.
CI exports formatter corrections and continues independent checks in the same run;
a final required gate still fails validation when formatting differs.
The workflow installs pinned tools, resolves the lockfile, and runs checks on
GitHub-hosted ubuntu-24.04. Validated pull requests merged to main publish to
Play open testing (`beta`) through a separate protected workflow.

CI JDK: Eclipse Temurin **17.0.17+10** (exact setup-java-compatible pin). Android debug and signed bundle builds are verified in Actions.
Do not interpret analysis success as Android build or device validation. Generated
Gradle inputs select AGP 9.3.2 with built-in Kotlin and Gradle 9.5.0; minimum SDK **24**, compile/target SDK **36**, build tools **36.0.0** and NDK
**28.2.13676358** are pinned. API 24 follows the selected Flutter minimum;
recheck the target API against Play requirements before release.
The permanent upload key is stored in repository secrets. Main pushes build and
upload to open testing (`beta`). Version tags such as `v1.0.0` promote the latest
completed open testing bundle to production with the matching semantic version
name, without rebuilding or uploading another AAB; see
[Play delivery](https://github.com/centerionware/Clockrove/blob/documentation/docs/PLAY_DELIVERY.md).

Use the checked-in tool versions and workflows for validation. No host-specific
SDK/JDK path belongs in committed Gradle settings. Historical VM setup attempts
are documented in the status ledger and predate the Actions-only instruction.

## Protected workspace Git mount

This workspace's root `.git` is a read-only empty mount. Local metadata is kept
in ignored `.local/git`; use `scripts/git-local status` and other normal Git
subcommands through that wrapper. Initialize it in a fresh protected workspace:

```sh
mkdir -p .local
git init --bare --initial-branch=main .local/git
scripts/git-local status --short
```

Ordinary clones use normal `git`. No remote is configured by the wrapper. Review
staged paths and source terms before creating or pushing a public repository.
Never publish `.local-skills`, `.tools`, `.local`, real data, or credentials.

Architecture and dependency inventory are in the [documentation branch](https://github.com/centerionware/Clockrove/tree/documentation/docs). No private local skill is
required to contribute. Validation runs formatting, analysis, implemented tests,
UI previews, Android debug builds and native unit tasks without publishing secrets.
Signed uploads are confirmed on the internal and closed testing tracks; open
testing installation, physical tracking and live production availability remain unproven. See the [device checklist](https://github.com/centerionware/Clockrove/blob/documentation/docs/DEVICE_VALIDATION.md)
and [UI direction](https://github.com/centerionware/Clockrove/blob/documentation/docs/UI_DESIGN.md).
