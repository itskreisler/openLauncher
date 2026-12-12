# OpenLauncher — development commands
# Requires: JDK 25 (e.g. Android Studio JBR), Android SDK, adb

export JAVA_HOME := env("JAVA_HOME", "/Applications/Android Studio.app/Contents/jbr/Contents/Home")
export ANDROID_HOME := env("ANDROID_HOME", env("HOME", "") + "/Library/Android/sdk")

gradlew := "./gradlew --no-daemon -q"

# List available recipes
default:
    @just --list

# Compile Kotlin sources (type-check without full APK build)
typecheck:
    {{ gradlew }} compileDebugKotlin

# Run Android lint
lint-fix:
    {{ gradlew }} lintDebug

# Build debug APK
build:
    {{ gradlew }} assembleDebug

# Build R8-minified & resource-shrunk release APK
build-release:
    {{ gradlew }} assembleRelease -PdebugSignRelease=true
    @echo "Release APK: app/build/outputs/apk/release/app-release.apk"

# Build unsigned R8-minified release APK (matches official F-Droid buildserver)
build-release-unsigned:
    {{ gradlew }} assembleRelease
    @echo "Unsigned release APK: app/build/outputs/apk/release/app-release-unsigned.apk"

# Install release APK on connected device (use `adb -s <serial> install -r` if multiple devices are attached)
deploy-release: build-release
    adb install -r app/build/outputs/apk/release/app-release.apk

# Install debug APK on connected device
deploy: build
    adb install -r app/build/outputs/apk/debug/app-debug.apk

# Connect to a device over WiFi (pass IP and pairing/connect port)
connect ip port="5555":
    adb connect {{ ip }}:{{ port }}

# Run all checks (typecheck + lint)
check: typecheck lint-fix

# Run JVM unit tests
test:
    {{ gradlew }} testDebugUnitTest

# Run instrumented tests (requires connected device/emulator)
test-device:
    {{ gradlew }} connectedDebugAndroidTest

# Run all tests
test-all: test test-device

# Clean build artifacts
clean:
    {{ gradlew }} clean

# Build signed release bundle (AAB) for Play Store (falls back to unsigned without key.properties)
release:
    {{ gradlew }} bundleRelease
    @echo "Release bundle: app/build/outputs/bundle/release/app-release.aab"

# Build debug-signed release bundle (AAB) locally without key.properties
bundle-release-debug:
    {{ gradlew }} bundleRelease -PdebugSignRelease=true
    @echo "Release bundle (debug-signed): app/build/outputs/bundle/release/app-release.aab"

# Build both release APK and Play Store AAB
release-all:
    {{ gradlew }} assembleRelease bundleRelease
    @echo "Release APK: app/build/outputs/apk/release/app-release.apk"
    @echo "Release AAB: app/build/outputs/bundle/release/app-release.aab"

# Print GitHub release notes for a tag (CHANGELOG section + Contributors from merged PRs)
# Usage: just release-notes v1.4.0
release-notes tag:
    scripts/release-notes.sh {{ tag }}

# Replace the notes of an existing GitHub release with the generated ones
# Usage: just release-notes-publish v1.4.0
release-notes-publish tag:
    scripts/release-notes.sh {{ tag }} | gh release edit {{ tag }} --notes-file -

# Bump versionName to the given value and auto-increment versionCode
# Usage: just bump 1.8.5
bump version:
    #!/usr/bin/env bash
    set -euo pipefail
    f="app/build.gradle.kts"
    current_code=$(grep -E '^\s+versionCode\s*=' "$f" | grep -oE '[0-9]+')
    new_code=$((current_code + 1))
    sed -i '' "s/versionCode = ${current_code}/versionCode = ${new_code}/" "$f"
    sed -i '' 's/versionName = "[^"]*"/versionName = "{{ version }}"/' "$f"
    echo "Bumped: versionName={{ version }}, versionCode=${new_code}"
