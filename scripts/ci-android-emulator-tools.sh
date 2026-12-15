#!/usr/bin/env bash
# Sourced from Android device jobs inside the published toolchain image.
if [[ ! -f /opt/clockrove-toolchain ]]; then
  echo 'Clockrove Android toolchain marker /opt/clockrove-toolchain is missing.' >&2
  echo 'Validation must run inside the published GHCR toolchain image.' >&2
  return 2 2>/dev/null || exit 2
fi
sdkmanager="$ANDROID_HOME/cmdline-tools/24.0/bin/sdkmanager"
avdmanager="$ANDROID_HOME/cmdline-tools/24.0/bin/avdmanager"
export PATH="$ANDROID_HOME/platform-tools:$PATH"
"$ANDROID_HOME/emulator/emulator" -version | tee "$RUNNER_TEMP/clockrove-emulator-version.txt"
grep -F 'Android emulator version 37.1.11' "$RUNNER_TEMP/clockrove-emulator-version.txt"
test -x "$ANDROID_HOME/platform-tools/adb"
test -c /dev/kvm
test -w /dev/kvm
