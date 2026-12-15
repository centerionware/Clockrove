#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]] || exit 2
: "${GITHUB_WORKSPACE:?}" "${RUNNER_TEMP:?}"
source "$GITHUB_WORKSPACE/scripts/ci-adb-install.sh"
api="${1:?Android API required}"
[[ "$api" == 24 || "$api" == 35 ]]
app_apk="${2:?Validation APK required}"
test_apk="${3:?Instrumentation APK required}"
package=io.github.centerionware.clockrove
# Use the Downloads root, which remains available in recent Android DocumentsUI versions.
shared_directory=/sdcard/Download/Clockrove-CI-Backup
shared_fixture="$shared_directory/clockrove-picker-fixture.clockrove"
results="$GITHUB_WORKSPACE/build/device-test-results/api-$api"
mkdir -p "$results"
fixture_log="$results/backup-picker-fixture.txt"
fixture_file="$(mktemp "$RUNNER_TEMP/clockrove-picker.XXXXXX")"
legacy_source=
legacy_tools=
fixture_active=false
clear_fixture_app() {
  local result
  if ! result="$(timeout 30 adb -s emulator-5554 shell pm clear "$package" 2>&1)" ||
    [[ "${result//$'\r'/}" != Success ]]; then
    printf 'Could not clear %s on API %s: %s\n' "$package" "$api" "$result" >&2
    return 1
  fi
}
cleanup_picker() {
  local status=$?
  trap - EXIT
  timeout 30 adb -s emulator-5554 shell am force-stop com.android.documentsui >/dev/null 2>&1 || true
  timeout 30 adb -s emulator-5554 shell am force-stop com.google.android.documentsui >/dev/null 2>&1 || true
  if [[ "$fixture_active" == true ]]; then
    # A failed export must not block subsequent native suites with a stale signer.
    timeout 30 adb -s emulator-5554 uninstall "$package" >/dev/null 2>&1 || true
  else
    timeout 30 adb -s emulator-5554 shell pm clear "$package" >/dev/null 2>&1 || true
  fi
  timeout 30 adb -s emulator-5554 shell rm -f "$shared_fixture" >/dev/null 2>&1 || true
  timeout 30 adb -s emulator-5554 shell rmdir "$shared_directory" >/dev/null 2>&1 || true
  rm -f "$fixture_file"
  if [[ -n "$legacy_source" ]]; then rm -rf "$legacy_source"; fi
  if [[ -n "$legacy_tools" ]]; then rm -rf "$legacy_tools"; fi
  exit "$status"
}
trap cleanup_picker EXIT

fixture_source="$GITHUB_WORKSPACE"
if [[ "$api" == 24 ]]; then
  legacy_commit=7a70658a5e3edb16cf13e5bee3549fd195f379a0
  legacy_source="$(mktemp -d "$RUNNER_TEMP/clockrove-picker-source.XXXXXX")"
  if ! git -C "$GITHUB_WORKSPACE" cat-file -e "$legacy_commit^{commit}" 2>/dev/null; then
    git -C "$GITHUB_WORKSPACE" fetch --no-tags --depth=1 origin "$legacy_commit"
  fi
  git -C "$GITHUB_WORKSPACE" archive "$legacy_commit" | tar -x -C "$legacy_source"
  mkdir -p "$legacy_source/integration_test"
  cp "$GITHUB_WORKSPACE/integration_test/backup_document_fixture_seed.dart" "$legacy_source/integration_test/"
  cp "$GITHUB_WORKSPACE/integration_test/fixtures/backup_document_legacy_export.dart.in" \
    "$legacy_source/integration_test/backup_document_fixture_test.dart"
  # Generate the old backup with the exporter and dependency lock it shipped with.
  legacy_tools="$(mktemp -d "$RUNNER_TEMP/clockrove-picker-sdk.XXXXXX")"
  curl --fail --location --retry 3 \
    https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.47.9-stable.tar.xz \
    -o "$legacy_tools/sdk.tar.xz"
  echo "25ed8c3c29d51a7353f2a944310b478af8214920639524b19c50a19e6c044c5a  $legacy_tools/sdk.tar.xz" | sha256sum --check
  tar --no-same-owner -xf "$legacy_tools/sdk.tar.xz" -C "$legacy_tools"
  rm -f "$legacy_tools/sdk.tar.xz"
  fixture_source="$legacy_source"
fi
# The Flutter fixture and the preserved validation APK can have different
# debug signers even when built from the same revision. Start the exporter
# on a clean emulator package slot on both APIs. It may already be absent.
timeout 30 adb -s emulator-5554 uninstall "$package" >/dev/null 2>&1 || true
fixture_active=true
(
  cd "$fixture_source" || exit 1
  if [[ "$api" == 24 ]]; then
    export FLUTTER_ROOT="$legacy_tools/flutter"
    export PATH="$FLUTTER_ROOT/bin:$PATH"
    flutter pub get --enforce-lockfile || exit 1
  fi
  clockrove_run_flutter_integration_test "$api" backup-picker-fixture \
    'CLOCKROVE_DOCUMENT_FIXTURE path=/[^[:space:]]+/clockrove-picker-fixture\.clockrove' \
    --before-retry-hook clear_fixture_app \
    -- flutter test --no-uninstall --no-pub integration_test/backup_document_fixture_test.dart \
      -d emulator-5554 --reporter expanded
) > "$fixture_log" 2>&1 || { cat "$fixture_log"; exit 1; }
cat "$fixture_log"
fixture_marker="$(grep -Eo 'CLOCKROVE_DOCUMENT_FIXTURE path=/data/(user/0|data)/io\.github\.centerionware\.clockrove/(cache|code_cache)/clockrove-picker-fixture\.clockrove' "$fixture_log" | tail -n 1)"
fixture_path="${fixture_marker#CLOCKROVE_DOCUMENT_FIXTURE path=}"
[[ -n "$fixture_path" ]]
timeout 30 adb -s emulator-5554 exec-out run-as "$package" cat "$fixture_path" > "$fixture_file"
[[ -s "$fixture_file" && "$(wc -c < "$fixture_file")" -le 1048576 ]]
if [[ "$api" == 24 ]]; then
  grep -q 'schema=16 format=1 envelope=CLKROVE1' "$fixture_log"
  [[ "$(head -c 8 "$fixture_file")" == CLKROVE1 ]]
else
  [[ "$(head -c 8 "$fixture_file")" == CLKARCH1 ]]
fi
# Only the validated host copy should cross into the independent restore.
# Clearing app data alone leaves the fixture signature registered.
timeout 30 adb -s emulator-5554 uninstall "$package"
fixture_active=false
for picker in com.android.documentsui com.google.android.documentsui; do
  timeout 30 adb -s emulator-5554 shell pm enable --user 0 "$picker" >/dev/null 2>&1 || true
done

clockrove_install_apk "$api" app "$app_apk"
clockrove_install_apk "$api" instrumentation "$test_apk"
clear_fixture_app
if [[ "$api" == 24 ]]; then
  timeout 30 adb -s emulator-5554 shell mkdir -p "$shared_directory"
  timeout 30 adb -s emulator-5554 push "$fixture_file" "$shared_fixture"
else
  app_fixture_directory="/sdcard/Android/data/$package/files"
  timeout 30 adb -s emulator-5554 shell mkdir -p "$app_fixture_directory"
  timeout 30 adb -s emulator-5554 push "$fixture_file" \
    "$app_fixture_directory/clockrove-picker-fixture.clockrove"
fi
timeout 180 adb -s emulator-5554 shell am instrument -w -r \
  -e class io.github.centerionware.backuptest.BackupPickerDeviceTest \
  -e listener io.github.centerionware.clockrove.CiXmlListener \
  "$package.test/androidx.test.runner.AndroidJUnitRunner" | tee "$results/backup-picker-instrumentation.txt"
timeout 30 adb -s emulator-5554 pull \
  "/sdcard/Android/data/$package/files/backup-picker-failure.png" "$results/backup-picker-failure.png" 2>/dev/null || true
timeout 30 adb -s emulator-5554 pull \
  "/sdcard/Android/data/$package/files/backup-picker-accessibility.txt" \
  "$results/backup-picker-accessibility.txt" 2>/dev/null || true
timeout 30 adb -s emulator-5554 pull \
  "/sdcard/Android/data/$package/files/clockrove-test-results.xml" "$results/TEST-backup-picker.xml"
python3 - "$results/TEST-backup-picker.xml" <<'PY_DEVICE'
import sys
import xml.etree.ElementTree as E

result = E.parse(sys.argv[1]).getroot()
assert int(result.attrib["tests"]) == 1, result.attrib
assert all(int(result.attrib[key]) == 0 for key in ("failures", "errors", "skipped")), result.attrib
case = result.find("testcase")
assert case.attrib["name"] == "documentPickerRestoresIntoAnIndependentDatabase", case.attrib
PY_DEVICE
# Leave a fresh app database and remove only the synthetic shared file.
clear_fixture_app
timeout 30 adb -s emulator-5554 shell rm -f "$shared_fixture"
timeout 30 adb -s emulator-5554 shell rmdir "$shared_directory"
