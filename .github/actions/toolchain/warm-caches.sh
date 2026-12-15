#!/usr/bin/env bash
set -euo pipefail
: "${FLUTTER_ROOT:?}" "${ANDROID_HOME:?}" "${PUB_CACHE:?}" "${GRADLE_USER_HOME:?}"
source_root="${CLOCKROVE_TOOLCHAIN_SOURCE:-/source}"
project_root=/tmp/clockrove-warm-project

# Warm app dependency caches from manifests/build configuration only. No app
# source is copied into the image, and no application build or test is run.
rm -rf "$project_root"
mkdir -p "$project_root/android/gradle/wrapper" \
  "$project_root/android/app/src/main/java/io/flutter/plugins" \
  "$project_root/android/app/src/test/resources" \
  "$project_root/lib" "$GRADLE_USER_HOME/init.d"
cp "$source_root/pubspec.yaml" "$source_root/pubspec.lock" "$project_root/"
cp "$source_root/android/build.gradle.kts" "$source_root/android/settings.gradle.kts" \
  "$source_root/android/gradle.properties" "$source_root/android/gradlew" "$project_root/android/"
cp -a "$source_root/android/gradle/wrapper/." "$project_root/android/gradle/wrapper/"
cp "$source_root/android/app/build.gradle.kts" "$project_root/android/app/"
printf 'flutter.sdk=%s\nsdk.dir=%s\n' "$FLUTTER_ROOT" "$ANDROID_HOME" > "$project_root/android/local.properties"
cat > "$project_root/android/app/src/main/AndroidManifest.xml" <<'XML'
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
  <application>
    <meta-data android:name="flutterEmbedding" android:value="2"/>
  </application>
</manifest>
XML
cp "$source_root/.github/gradle/"*.init.gradle "$GRADLE_USER_HOME/init.d/"
cd "$project_root"
flutter config --no-analytics
flutter pub get --enforce-lockfile
cd "$project_root/android"
./gradlew --no-daemon \
  -Dorg.gradle.internal.repository.max.retries=5 \
  -Dorg.gradle.internal.repository.initial.backoff=1000 \
  --init-script "$source_root/.github/actions/toolchain/warm-dependencies.gradle" \
  :clockroveWarmDependencies
./gradlew --stop
cd /
rm -rf "$project_root" "$GRADLE_USER_HOME/daemon" "$GRADLE_USER_HOME/workers" \
  "$GRADLE_USER_HOME"/caches/build-cache-* /root/.config/flutter /tmp/kotlin-daemon*

# Robolectric fetches these Android framework jars outside Gradle when a test runs.
for version in \
  7.0.0_r1-robolectric-r1-i7 \
  9-robolectric-4913185-2-i7 \
  10-robolectric-5803371-i7 \
  13-robolectric-9030017-i7 \
  15-robolectric-13954326-i7 \
  16-robolectric-13921718-i7; do
  destination="$HOME/.m2/repository/org/robolectric/android-all-instrumented/$version"
  mkdir -p "$destination"
  jar="$destination/android-all-instrumented-$version.jar"
  curl --fail --location --retry 5 --retry-delay 5 --silent --show-error \
    "https://maven-central.storage-download.googleapis.com/maven2/org/robolectric/android-all-instrumented/$version/android-all-instrumented-$version.jar" \
    -o "$jar"
  test -s "$jar"
done
