FROM ubuntu:24.04@sha256:168a88cc61bdd95c8f871e3903d4e0a525e340c2b28a70dadd6d1503ecc7c391
LABEL org.opencontainers.image.source="https://github.com/centerionware/Clockrove"
SHELL ["/bin/bash", "-eo", "pipefail", "-c"]
RUN apt-get update -qq && DEBIAN_FRONTEND=noninteractive apt-get install -y --no-install-recommends \
    ca-certificates curl git unzip xz-utils zip python3 procps file diffutils \
    libpulse0 libgl1 libglu1-mesa libegl1 libnss3 libnspr4 libpng16-16t64 \
    libxkbfile1 libxss1 libx11-6 libxext6 libx11-xcb1 libxcomposite1 \
    libxcursor1 libxi6 libxrandr2 libxrender1 libxtst6 libasound2t64 \
    libfontconfig1 libexpat1 fonts-dejavu-core libice6 libsm6 libuuid1 zlib1g \
    libbsd0 libxdamage1 libxfixes3 libxkbcommon0 libxkbcommon-x11-0 \
    libxcb1 libxcb-cursor0 libxcb-icccm4 libxcb-image0 libxcb-keysyms1 \
    libxcb-randr0 libxcb-render-util0 libxcb-shape0 libxcb-xinerama0 \
    libxcb-xinput0 libxcb-xkb1 libdbus-1-3 libvulkan1 libatomic1 libc6-i386 \
    libstdc++6 libgbm1 libdrm2 && rm -rf /var/lib/apt/lists/*
# The publisher passes the installed JDK as the named "jdk" build context and
# the repository root as the main context:
#   docker buildx build --build-context jdk="$JAVA_HOME" --file ... .
COPY --from=jdk . /opt/java/
ENV JAVA_HOME=/opt/java FLUTTER_ROOT=/opt/flutter PUB_CACHE=/opt/pub GRADLE_USER_HOME=/opt/gradle \
    ANDROID_HOME=/opt/clockrove-android-sdk ANDROID_SDK_ROOT=/opt/clockrove-android-sdk \
    PATH=/opt/java/bin:/opt/flutter/bin:/opt/clockrove-android-sdk/platform-tools:${PATH} \
    CI=true GITHUB_ACTIONS=true FLUTTER_SUPPRESS_ANALYTICS=true LANG=C.UTF-8
COPY .github/actions/toolchain/install.sh /opt/clockrove-install.sh
COPY .github/actions/toolchain/emulator.sh /opt/clockrove-emulator.sh
RUN RUNNER_TEMP=/opt bash /opt/clockrove-install.sh
RUN --mount=type=bind,target=/source RUNNER_TEMP=/tmp bash /source/.github/actions/toolchain/emulator.sh && \
    emulator_version="$("$ANDROID_HOME/emulator/emulator" -version)" && \
    echo "Emulator: $emulator_version" && \
    grep -F 'Android emulator version 37.1.11' <<< "$emulator_version" && \
    test -x "$ANDROID_HOME/build-tools/36.0.0/aapt" && echo 'aapt verified' && \
    test -f "$ANDROID_HOME/ndk/28.2.13676358/source.properties" && echo 'NDK verified' && \
    test -d "$ANDROID_HOME/platforms/android-36" && echo 'Platform verified' && \
    test -x "$ANDROID_HOME/platform-tools/adb" && \
    "$ANDROID_HOME/platform-tools/adb" version > /tmp/adb-version.txt && \
    cat /tmp/adb-version.txt && grep -Fq '37.0.1' /tmp/adb-version.txt && rm /tmp/adb-version.txt && \
    emulator_lib_path="$ANDROID_HOME/emulator/lib64:$ANDROID_HOME/emulator/lib64/qt/lib" && \
    emulator_libs="$(LD_LIBRARY_PATH="$emulator_lib_path" ldd "$ANDROID_HOME/emulator/emulator")" && \
    qemu_libs="$(LD_LIBRARY_PATH="$emulator_lib_path" ldd "$ANDROID_HOME/emulator/qemu/linux-x86_64/qemu-system-x86_64")" && \
    if grep -q 'not found' <<< "$emulator_libs$qemu_libs"; then \
      grep 'not found' <<< "$emulator_libs$qemu_libs" >&2; exit 1; \
    fi && \
    echo 'Emulator shared libraries verified'
# This image contains toolchains and dependency caches only. Application source
# is mounted and built by validation (or by the publisher's pre-push validation
# step), never copied into the image or built during the image build.
RUN flutter config --no-analytics && flutter precache --android && \
    mkdir -p "$GRADLE_USER_HOME" "$PUB_CACHE" && \
    touch /opt/clockrove-toolchain && \
    test ! -e /root/.android/debug.keystore
# Preload the pinned Gradle 9.5.0 wrapper distribution for faster validation containers.
RUN gradle_dist="$GRADLE_USER_HOME/wrapper/dists/gradle-9.5.0-all/aca6g93cdtcf0oapcfka748qh" && \
    mkdir -p "$gradle_dist" && \
    curl --fail --location --retry 3 https://services.gradle.org/distributions/gradle-9.5.0-all.zip -o /tmp/gradle.zip && \
    echo "a3c4ba4aca8f0075688b9c5b18939fd28e8cb4357c227da5c1d9f38343791439  /tmp/gradle.zip" | sha256sum --check && \
    unzip -q /tmp/gradle.zip -d "$gradle_dist" && \
    rm /tmp/gradle.zip && \
    touch "$gradle_dist/gradle-9.5.0-all.zip.ok" && \
    test -x "$gradle_dist/gradle-9.5.0/bin/gradle"
# Warm Pub, Gradle and Robolectric dependency caches without adding app source.
RUN --mount=type=bind,target=/source bash /source/.github/actions/toolchain/warm-caches.sh && \
    test ! -e /root/.android/debug.keystore && test ! -d /tmp/clockrove-warm-project
