#!/usr/bin/env bash
# Each Actions step gets a new shell, but Gradle and its caches stay in the same container.
set -euo pipefail
if [[ "${CLOCKROVE_CONTAINER:-}" != true ]]; then
  echo 'Clockrove toolchain container was not started; refusing to run outside the GHCR image.' >&2
  exit 2
fi
# Forward per-step environment (including GitHub file commands) into the container.
status=0
docker exec \
  -e PREPARE -e STRICT_LOCALIZATION \
  -e GITHUB_STEP_SUMMARY -e GITHUB_ENV -e GITHUB_OUTPUT -e GITHUB_PATH \
  clockrove bash -eo pipefail -c "$(cat "$1")" || status=$?
# Root-owned outputs in the bind mount would otherwise block the runner user's
# upload and cleanup steps. Restore ownership after every container step.
docker exec clockrove chown -R "$(id -u):$(id -g)" "$GITHUB_WORKSPACE" "$RUNNER_TEMP/clockrove" \
  >/dev/null 2>&1 || true
exit "$status"
