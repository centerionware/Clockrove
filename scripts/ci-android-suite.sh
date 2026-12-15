#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo 'This check runs only in GitHub Actions.' >&2; exit 2; }
: "${ANDROID_HOME:?}" "${RUNNER_TEMP:?}" "${GITHUB_WORKSPACE:?}"
api="${1:?Android API required}"
suite="${2:?Device suite required}"
app_apk="${3:?App APK required}"
test_apk="${4:?Instrumentation APK required}"
[[ "$api" == 24 || "$api" == 35 ]]
[[ -s "$app_apk" && -s "$test_apk" ]]

source "$GITHUB_WORKSPACE/scripts/ci-adb-install.sh"
source "$GITHUB_WORKSPACE/scripts/ci-android-emulator-tools.sh"
export ANDROID_AVD_HOME="$RUNNER_TEMP/clockrove-suite-avds"
mkdir -p "$ANDROID_AVD_HOME" "$GITHUB_WORKSPACE/build/device-test-results/api-$api"
results="$GITHUB_WORKSPACE/build/device-test-results/api-$api"

if [[ "$api" == 24 ]]; then
  archive=x86_64-24_r08.zip
  checksum=f6559e1949a5879f31a9662f4f0e50ad60181684
  revision=8
else
  archive=x86_64-35_r02.zip
  checksum=2d857d170c0d1b827149565da34b3383e5306f7f
  revision=2
fi
image="$ANDROID_HOME/system-images/android-$api/default"
mkdir -p "$image"
curl --fail --location --retry 3 "https://dl.google.com/android/repository/sys-img/android/$archive" -o "$RUNNER_TEMP/$archive"
echo "$checksum  $RUNNER_TEMP/$archive" | sha1sum --check
unzip -oq "$RUNNER_TEMP/$archive" -d "$image"
rm -f "$RUNNER_TEMP/$archive"
grep -E "^Pkg.Revision\\s*=\\s*$revision\\s*$" "$image/x86_64/source.properties"
echo no | timeout --kill-after=10s 120s "$avdmanager" create avd --force \
  --name clockrove-suite --package "system-images;android-$api;default;x86_64" --device pixel_2
sed -i '/^hw.keyboard=/d' "$ANDROID_AVD_HOME/clockrove-suite.avd/config.ini"
echo 'hw.keyboard=no' >> "$ANDROID_AVD_HOME/clockrove-suite.avd/config.ini"
"$ANDROID_HOME/emulator/emulator" -avd clockrove-suite -port 5554 -no-window -noaudio \
  -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores 2 \
  -feature -Vulkan > "$RUNNER_TEMP/clockrove-suite-emulator.log" 2>&1 &
emulator_pid=$!
device() { timeout --kill-after=5s 30s adb -s emulator-5554 "$@"; }
clockrove_restart_suite_device() {
  [[ "$1" == "$api" ]] || return 1
  device emu kill || true
  kill "$emulator_pid" 2>/dev/null || true
  wait "$emulator_pid" 2>/dev/null || true
  "$ANDROID_HOME/emulator/emulator" -avd clockrove-suite -port 5554 -no-window -noaudio \
    -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores 2 \
    -feature -Vulkan >> "$RUNNER_TEMP/clockrove-suite-emulator.log" 2>&1 &
  emulator_pid=$!
  timeout --kill-after=10s 180s adb -s emulator-5554 wait-for-device || return 1
  local deadline=$((SECONDS + 300))
  until [[ "$(device shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do
    kill -0 "$emulator_pid" || return 1
    (( SECONDS < deadline )) || return 1
    sleep 2
  done
  [[ "$(device shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
}
cleanup() {
  status=$?
  device logcat -d -t 3000 > "$results/$suite-logcat.txt" || true
  device emu kill || true
  kill "$emulator_pid" 2>/dev/null || true
  rm -rf "$image" "$ANDROID_AVD_HOME/clockrove-suite.avd" "$ANDROID_AVD_HOME/clockrove-suite.ini"
  exit "$status"
}
trap cleanup EXIT
timeout --kill-after=10s 180s adb -s emulator-5554 wait-for-device
deadline=$((SECONDS + 300))
until [[ "$(device shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do
  kill -0 "$emulator_pid"
  (( SECONDS < deadline ))
  sleep 2
done
[[ "$(device shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
device shell input keyevent KEYCODE_WAKEUP
device shell input keyevent KEYCODE_MENU
device shell settings put secure show_ime_with_hard_keyboard 1
device shell settings put global window_animation_scale 0
device shell settings put global transition_animation_scale 0
device shell settings put global animator_duration_scale 0
case "$suite" in
  backup-picker)
    bash "$GITHUB_WORKSPACE/scripts/ci-android-backup-picker.sh" "$api" "$app_apk" "$test_apk"
    ;;
  backup-memory-benchmark)
    bash "$GITHUB_WORKSPACE/scripts/ci-android-backup-memory-benchmark.sh" "$api" "$app_apk" "$test_apk"
    ;;
  billing|copies|payments|quotes|task-media)
    clockrove_install_apk "$api" app "$app_apk"
    clockrove_install_apk "$api" instrumentation "$test_apk"
    bash "$GITHUB_WORKSPACE/scripts/ci-android-$suite.sh" "$api"
    ;;
  backup-crypto-benchmark|help-navigation|combined-billing|job-credits|task-photo-zoom)
    clockrove_install_apk "$api" app "$app_apk"
    clockrove_install_apk "$api" instrumentation "$test_apk"
    case "$suite" in
      backup-crypto-benchmark)
        pattern='BACKUP_CRYPTO_BENCHMARK encrypt_ms=[0-9]+ decrypt_ms=[0-9]+ envelope_bytes=[0-9]+'
        flutter_test=integration_test/backup_crypto_benchmark_test.dart ;;
      help-navigation)
        pattern='CLOCKROVE_HELP_NAVIGATION version_and_search=true'
        flutter_test=integration_test/help_navigation_test.dart ;;
      combined-billing)
        pattern='CLOCKROVE_COMBINED_BILLING settings=true job=true invoice=true'
        flutter_test=integration_test/combined_billing_test.dart ;;
      job-credits)
        pattern='CLOCKROVE_JOB_CREDITS credit=true invoice=true remainder=true'
        flutter_test=integration_test/job_credits_test.dart ;;
      task-photo-zoom)
        pattern='CLOCKROVE_TASK_PHOTO_ZOOM page_held=true swipe_cancelled=true scale_zoomed=true'
        flutter_test=integration_test/task_photo_zoom_test.dart ;;
    esac
    if [[ "$suite" == backup-crypto-benchmark ]]; then
      clockrove_run_flutter_integration_test "$api" "$suite" "$pattern" \
        --startup-recovery clockrove_restart_suite_device -- \
        flutter test --no-uninstall --no-pub "$flutter_test" -d emulator-5554 --reporter expanded
      grep -Eq 'BACKUP_STREAMING_ENVELOPE_BENCHMARK encrypt_ms=[0-9]+ decrypt_ms=[0-9]+ archive_bytes=67108864 envelope_bytes=67134609 baseline_rss_kib=[0-9]+ peak_rss_kib=[0-9]+ peak_delta_rss_kib=[0-9]+' \
        "$results/install-diagnostics/$suite-flutter-attempt-1.log" \
        "$results/install-diagnostics/$suite-flutter-attempt-2.log"
    else
      clockrove_run_flutter_integration_test "$api" "$suite" "$pattern" -- \
      flutter test --no-uninstall --no-pub "$flutter_test" -d emulator-5554 --reporter expanded
    fi
    ;;
  *)
    echo "Unknown device suite: $suite" >&2
    exit 2
    ;;
esac
