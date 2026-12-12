# CLAUDE.md — OpenLauncher

This file provides quick-reference instructions for Claude Code and other agents. **Read [`AGENTS.md`](AGENTS.md) first** — it is the canonical engineering guide covering the full architecture map, performance/UX invariants, Work Profile isolation rules, and Room v6 database rules.

## Critical Build Rules (Do Not Skip)

- **Toolchain**: Gradle `9.7.1`, AGP `9.3.2`, Kotlin `2.4.10`, JDK 25, `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`, Java/Kotlin language level `21`.
- **Always pin JDK 25** for every Gradle invocation:

  ```bash
  JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
  ANDROID_HOME="$HOME/Library/Android/sdk" \
  ./gradlew --no-daemon <tasks>
  ```

  Do not use JDK 17 (too old) or JDK 26/27 (breaks 19 MockK unit tests at `ClassReader.java:200` and final-field reflection).
- **AGP 9**: Do **not** apply `org.jetbrains.kotlin.android` and do **not** add `kotlinOptions {}` (`compileOptions` drives the Kotlin JVM target). Keep `org.jetbrains.kotlin.plugin.compose` applied. Keep `targetSdk` at `36` unless specifically testing Android 17 changes on-device.
- **Localization**: Keep `values/`, `values-it/` and `values-es/` in sync. Adding a language needs a new `values-<tag>/strings.xml` with `language_supported` set to `true` plus its locale in `localeFilters` (`app/build.gradle.kts`): the picker lists marked locales. Scheduling is explicit by default: the user writes the title and picks the date and time. A future text-based parser may only suggest a date (for example a tappable "Tomorrow 15:00?" chip) and must never rewrite the title or schedule by itself. Keep any date vocabulary in string resources and never add language booleans in Kotlin. Follow [`translate-guide.md`](translate-guide.md).

## Key Commands

- Unit tests (56 tests across 16 suites): `:app:testDebugUnitTest`
- R8 release APK (~1.7 MB, auto-uses `key.properties` or local debug keystore): `:app:assembleRelease`
- Debug APK: `:app:assembleDebug`
- Signed Play Store bundle: `:app:bundleRelease` (`app/build/outputs/bundle/release/app-release.aab`; mapping & baseline profile are embedded)

## Releases

Uses pragmatic SemVer (`1.X.0` for feature batches, `1.X.Y` for fixes/packaging, `2.0.0` for breaking/major overhauls) and an `## [Unreleased]` section at the top of `CHANGELOG.md`. Every public release gets a lightweight `v`-prefixed git tag (`v<versionName>`):

1. Promote `CHANGELOG.md` `## [Unreleased]` to `## [<versionName>] - YYYY-MM-DD` and add `fastlane/metadata/android/{en-US,it-IT}/changelogs/<code>.txt`.
2. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts` (or `just bump <versionName>`).
3. Run `:app:testDebugUnitTest :app:bundleRelease` with JDK 25 before `clean` wipes `app/build/`.
4. Commit as `Bump version to <versionName> (versionCode <code>)`.
5. Push `main`, then `git tag v<versionName> && git push origin v<versionName>`.
6. Release notes come from `scripts/release-notes.sh <tag>`: the `## [<versionName>]` CHANGELOG section plus a Contributors list (maintainer included) built from the PRs merged since the previous tag. Fix a published release with `just release-notes-publish v<versionName>`.

## Database & Permissions Notes

- Room DB is at **v6** (`favorite_apps` with no foreign keys + `search_history`, migrated via `MIGRATION_5_6`). Always scope profile queries/deletes by `(packageName, userHandleString)` without cross-profile collisions, and add a Robolectric migration test for any future schema bump.
- Never grant `NotificationListenerService` access or bypass OS checks via ADB; `MediaNotificationListener` and `NotificationPreviewStore` keep all notification data strictly in-memory with zero disk storage.
