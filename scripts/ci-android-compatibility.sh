#!/usr/bin/env bash
set -euo pipefail
[[ "${GITHUB_ACTIONS:-}" == true ]] || { echo 'This check runs only in GitHub Actions.' >&2; exit 2; }
: "${RUNNER_TEMP:?}" "${GITHUB_WORKSPACE:?}"
api="${1:?Android API required}"
# Archive names and SHA-1 values from Google's Android system-image repository.
case "$api" in
  24) archive=x86_64-24_r08.zip; checksum=f6559e1949a5879f31a9662f4f0e50ad60181684 ;;
  29) archive=x86_64-29_r08-linux.zip; checksum=e4b798d6fcddff90d528d74ef22ce3dd4a2ca798 ;;
  30) archive=x86_64-30_r11.zip; checksum=5e4de3946d46f88856c35efcc4d797b381456347 ;;
  31) archive=x86_64-31_r05.zip; checksum=58bff3cb182c79bbfe3980fe77b87b51b9f7ad71 ;;
  33) archive=x86_64-33_r02.zip; checksum=d4698590184a21fe1e8754284130ad3006b5fc79 ;;
  34) archive=x86_64-34_r04.zip; checksum=5f6a249f9bc3b1b4c459b13ce2eb646c9680bed1 ;;
  36) archive=x86_64-36_r02.zip; checksum=829c076e8ff448a336097ae25a355b495ba36e2c ;;
  *) echo "Unsupported compatibility API $api" >&2; exit 2 ;;
esac
results="$GITHUB_WORKSPACE/build/android-compatibility"
mkdir -p "$results"
export ANDROID_HOME="$RUNNER_TEMP/clockrove-compatibility-sdk"
export ANDROID_SDK_ROOT="$ANDROID_HOME"
export ANDROID_AVD_HOME="$RUNNER_TEMP/clockrove-compatibility-avds"
mkdir -p "$ANDROID_HOME/cmdline-tools" "$ANDROID_AVD_HOME"
curl --fail --location --retry 3 https://dl.google.com/android/repository/commandlinetools-linux-13114758_latest.zip -o "$RUNNER_TEMP/android-tools.zip"
echo "7ec965280a073311c339e571cd5de778b9975026cfcbe79f2b1cdcb1e15317ee  $RUNNER_TEMP/android-tools.zip" | sha256sum --check
unzip -q "$RUNNER_TEMP/android-tools.zip" -d "$ANDROID_HOME/cmdline-tools"
mv "$ANDROID_HOME/cmdline-tools/cmdline-tools" "$ANDROID_HOME/cmdline-tools/19.0"
source "$GITHUB_WORKSPACE/scripts/ci-android-emulator-tools.sh"
image_dir="$ANDROID_HOME/system-images/android-$api/default"
mkdir -p "$image_dir"
curl --fail --location --retry 3 "https://dl.google.com/android/repository/sys-img/android/$archive" -o "$RUNNER_TEMP/$archive"
echo "$checksum  $RUNNER_TEMP/$archive" | sha1sum --check
unzip -oq "$RUNNER_TEMP/$archive" -d "$image_dir"
# The archive checksum pins its revision. Some images use dotted package revisions.
cp "$image_dir/x86_64/source.properties" "$results/system-image.properties"
grep -Eq "^AndroidVersion.ApiLevel[[:space:]]*=[[:space:]]*${api}[[:space:]]*$" "$results/system-image.properties"
echo no | timeout 120 "$avdmanager" create avd --name clockrove-compatibility --package "system-images;android-$api;default;x86_64" --device pixel_2
sed -i '/^hw.keyboard=/d' "$ANDROID_AVD_HOME/clockrove-compatibility.avd/config.ini"
echo 'hw.keyboard=no' >> "$ANDROID_AVD_HOME/clockrove-compatibility.avd/config.ini"
"$ANDROID_HOME/emulator/emulator" -avd clockrove-compatibility -port 5554 -no-window -noaudio -no-boot-anim -no-snapshot -gpu swiftshader_indirect -memory 2048 -cores 2 -feature -Vulkan > "$results/emulator.log" 2>&1 &
emulator_pid=$!
device() { timeout --kill-after=5s 20s adb -s emulator-5554 "$@"; }
cleanup() {
  device logcat -d -t 4000 > "$results/logcat.txt" || true
  device pull "/sdcard/Android/data/$app/files/compatibility" "$results" || true
  device emu kill || true
  kill "$emulator_pid" 2>/dev/null || true
}
app=io.github.centerionware.clockrove
trap cleanup EXIT
timeout 180 adb -s emulator-5554 wait-for-device
boot_deadline=$((SECONDS + 240))
until [[ "$(device shell getprop sys.boot_completed | tr -d '\r')" == 1 ]]; do
  kill -0 "$emulator_pid"
  (( SECONDS < boot_deadline ))
  sleep 2
done
[[ "$(device shell getprop ro.build.version.sdk | tr -d '\r')" == "$api" ]]
device shell input keyevent KEYCODE_WAKEUP
device shell input keyevent KEYCODE_MENU
device shell settings put secure show_ime_with_hard_keyboard 1
apks="$RUNNER_TEMP/compatibility-apks"
timeout 120 adb -s emulator-5554 install --no-streaming -t "$apks/flutter-apk/app-debug.apk"
timeout 120 adb -s emulator-5554 install --no-streaming -t "$apks/apk/androidTest/debug/app-debug-androidTest.apk"

run_scenario() {
  local scenario="$1"
  local test="$2"
  shift 2
  printf 'API %s | %s\n' "$api" "$scenario" | tee "$results/$scenario.txt"
  timeout --kill-after=10s 180s adb -s emulator-5554 shell am instrument -w -r \
    -e class "io.github.centerionware.compatibility.AndroidCompatibilityDeviceTest#$test" \
    -e scenario "$scenario" "$@" "$app.test/androidx.test.runner.AndroidJUnitRunner" | tee -a "$results/$scenario.txt"
  grep -Fq 'OK (1 test)' "$results/$scenario.txt"
  grep -Fq "CLOCKROVE_COMPATIBILITY api=$api scenario=$scenario" "$results/$scenario.txt"
}

case "$api" in
  24)
    device shell pm grant "$app" android.permission.ACCESS_COARSE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_FINE_LOCATION
    run_scenario foreground-only-and-system-back legacyCompatibility
    ;;
  29|30)
    device shell pm grant "$app" android.permission.ACCESS_COARSE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_FINE_LOCATION
    run_scenario permission-dialog-or-settings automationGrant
    ;;
  31)
    device shell pm grant "$app" android.permission.ACCESS_COARSE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_FINE_LOCATION
    run_scenario precise-before-process-death seedRunning
    device shell am start -W -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n "$app/.MainActivity"
    device shell pidof "$app" > "$results/precise-pid.txt"
    device shell pm revoke "$app" android.permission.ACCESS_FINE_LOCATION
    kill_deadline=$((SECONDS + 20))
    while [[ "$(device shell pidof "$app" || true)" == "$(cat "$results/precise-pid.txt")" ]]; do
      if (( SECONDS >= kill_deadline )); then
        echo "The precise-to-approximate downgrade did not kill the original process." >&2
        exit 1
      fi
      sleep 1
    done
    run_scenario approximate-after-restart verifyRunning -e permission approximate
    ;;
  33)
    device shell pm revoke "$app" android.permission.POST_NOTIFICATIONS
    run_scenario app-notifications-denied notificationAccess -e allowed false
    device shell pm grant "$app" android.permission.POST_NOTIFICATIONS
    run_scenario app-notifications-granted notificationAccess -e allowed true
    run_scenario work-channel-blocked notificationAccess -e allowed false -e blockChannel true
    ;;
  34)
    device shell appwidget grantbind --package "$app" --user 0
    device shell pm grant "$app" android.permission.ACCESS_COARSE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_FINE_LOCATION
    run_scenario foreground-service-entry foregroundService
    device shell pm clear "$app"
    device shell appwidget grantbind --package "$app" --user 0
    device shell pm grant "$app" android.permission.ACCESS_COARSE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_FINE_LOCATION
    device shell pm grant "$app" android.permission.ACCESS_BACKGROUND_LOCATION
    run_scenario background-grant-service-entry foregroundService
    ;;
  36)
    device shell appwidget grantbind --package "$app" --user 0
    device shell wm size 1080x1920
    device shell wm density 480
    for mode in gestural threebutton; do
      device shell cmd overlay enable-exclusive --category "com.android.internal.systemui.navbar.$mode"
      device shell cmd overlay list | tee "$results/overlays-$mode.txt"
      grep -Fq "[x] com.android.internal.systemui.navbar.$mode" "$results/overlays-$mode.txt"
      run_scenario "insets-$mode" insets
    done
    run_scenario before-force-stop seedRunning
    device shell am force-stop "$app"
    device shell dumpsys package "$app" > "$results/force-stopped-package.txt"
    grep -Fq "stopped=true" "$results/force-stopped-package.txt"
    device shell monkey -p "$app" -c android.intent.category.LAUNCHER 1
    device shell dumpsys package "$app" > "$results/reopened-package.txt"
    grep -Fq "stopped=false" "$results/reopened-package.txt"
    device exec-out screencap -p > "$results/launcher-reopened.png"
    run_scenario after-launcher-reopen verifyRunning -e permission denied
    ;;
esac
