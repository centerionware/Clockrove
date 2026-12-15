#!/usr/bin/env bash
set -euo pipefail
mkdir -p "$RUNNER_TEMP"
curl --fail --location --retry 3 https://storage.googleapis.com/flutter_infra_release/releases/stable/linux/flutter_linux_3.50.1-stable.tar.xz -o "$RUNNER_TEMP/flutter.tar.xz"
echo "4ad17fc8462fbcef2ba19ff4a78c0a16b7147fde1add8578e267ea62cdb92678  $RUNNER_TEMP/flutter.tar.xz" | sha256sum --check
tar --no-same-owner -xf "$RUNNER_TEMP/flutter.tar.xz" -C "$RUNNER_TEMP"
rm "$RUNNER_TEMP/flutter.tar.xz"
sdk_root="$RUNNER_TEMP/clockrove-android-sdk"
curl --fail --location --retry 3 https://dl.google.com/android/repository/commandlinetools-linux-17093898_latest.zip -o "$RUNNER_TEMP/android-tools.zip"
echo "c71a5ad028f8cd0ed744b0876beb0007f93d082a7ba3e215685bb2b6420da9d3  $RUNNER_TEMP/android-tools.zip" | sha256sum --check
mkdir -p "$sdk_root/cmdline-tools"
unzip -q "$RUNNER_TEMP/android-tools.zip" -d "$sdk_root/cmdline-tools"
mv "$sdk_root/cmdline-tools/cmdline-tools" "$sdk_root/cmdline-tools/24.0"
sdkmanager="$sdk_root/cmdline-tools/24.0/bin/sdkmanager"
# yes may receive SIGPIPE after sdkmanager finishes reading licenses.
set +o pipefail
yes | "$sdkmanager" --sdk_root="$sdk_root" --licenses > /dev/null
license_result=${PIPESTATUS[1]}
set -o pipefail
test "$license_result" -eq 0
"$sdkmanager" --sdk_root="$sdk_root" 'platforms;android-36' 'build-tools;36.0.0' 'ndk;28.2.13676358'
rm "$RUNNER_TEMP/android-tools.zip"
