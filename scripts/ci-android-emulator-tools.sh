#!/usr/bin/env bash
# Source from Android device jobs after setting ANDROID_HOME and RUNNER_TEMP.
# Ubuntu runner prerequisite linked by the pinned emulator, even with no audio.
sudo apt-get update -qq
sudo apt-get install -y --no-install-recommends libpulse0
sdkmanager="$ANDROID_HOME/cmdline-tools/19.0/bin/sdkmanager"
avdmanager="$ANDROID_HOME/cmdline-tools/19.0/bin/avdmanager"
# Emulator 37.1.11 is pinned per Chromium's CI rollback for the 37.2.13 Linux
# host crash. URL and published SHA-256 are from Google's Android Emulator
# Archive: https://developer.android.com/studio/emulator_archive (retrieved
# 2026-11-16).
curl --fail --location --retry 3 https://redirector.gvt1.com/edgedl/android/repository/emulator-linux_x64-15917651.zip -o "$RUNNER_TEMP/clockrove-emulator.zip"
echo "95771e0ae431897b2a4bd2d97fa095f29a8b0624a7b216baf529f9306161c266  $RUNNER_TEMP/clockrove-emulator.zip" | sha256sum --check
unzip -oq "$RUNNER_TEMP/clockrove-emulator.zip" -d "$ANDROID_HOME"
# Fixed platform-tools and system-image archives use vendor-published
# checksums recorded from the official repository metadata on 2026-11-11.
curl --fail --location --retry 3 https://dl.google.com/android/repository/platform-tools_r37.0.1-linux.zip -o "$RUNNER_TEMP/clockrove-platform-tools.zip"
echo "477254aa5f903c15cf51001717bdf347fb6b53e0  $RUNNER_TEMP/clockrove-platform-tools.zip" | sha1sum --check
unzip -oq "$RUNNER_TEMP/clockrove-platform-tools.zip" -d "$ANDROID_HOME"
# Archive extraction does not install the SDK package descriptor used by
# avdmanager. Declare the exact verified emulator revision without resolving a
# floating package through sdkmanager.
cat > "$ANDROID_HOME/emulator/package.xml" <<'XML'
<?xml version="1.0" encoding="UTF-8"?>
<ns2:repository xmlns:ns2="http://schemas.android.com/repository/android/common/02" xmlns:ns3="http://schemas.android.com/repository/android/generic/02" xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance">
  <localPackage path="emulator" obsolete="false">
    <type-details xsi:type="ns3:genericDetailsType"/>
    <revision><major>37</major><minor>1</minor><micro>11</micro></revision>
    <display-name>Android Emulator</display-name>
  </localPackage>
</ns2:repository>
XML
export PATH="$ANDROID_HOME/platform-tools:$PATH"
"$ANDROID_HOME/emulator/emulator" -version | tee "$RUNNER_TEMP/clockrove-emulator-version.txt"
grep -F 'Android emulator version 37.1.11' "$RUNNER_TEMP/clockrove-emulator-version.txt"
test -c /dev/kvm
sudo chmod a+rw /dev/kvm
