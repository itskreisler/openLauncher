# AGENTS.md — OpenLauncher Engineering Guide

Canonical reference for AI coding agents working in this repository. Keep [`CLAUDE.md`](CLAUDE.md) and [`README.md`](README.md) aligned with this file.

---

## 1. Project Identity & Language

- **App Name**: `OpenLauncher` (`app/src/main/res/values/strings.xml`).
- **Application ID**: `applicationId = "io.github.bonfiglioalessio.openlauncher"` (`app/build.gradle.kts`). Keep it stable across releases so wireless/USB installs update in-place without resetting the device's default launcher or Notification Access grant.
- **UI Copy Language**: Strings live in `res/values/strings.xml` (English), `res/values-it/strings.xml` (Italian) and `res/values-es/strings.xml` (Spanish). The in-app language picker applies the choice to the application and activity contexts.
- **Adding a Language**: Create `res/values-<tag>/strings.xml` with the same keys, set `language_supported` to `true`, and add the locale to `localeFilters` in `app/build.gradle.kts`. No Kotlin change is needed: `AppLocale` lists marked locales. Scheduling is explicit today, so there are no date-parser arrays to translate. A future text-based parser may only suggest a date and never rewrite the title or schedule by itself; keep its vocabulary in string resources. Never add language booleans (`isItalian`) or hardcoded word lists in code. See [`translate-guide.md`](translate-guide.md).
- **Design Docs**: See `docs/superpowers/specs/2026-12-01-niagara-style-launcher-design.md` and `docs/superpowers/plans/2026-12-01-niagara-style-launcher.md` for architecture rationale.

---

## 2. Architecture Map

```text
app/src/main/java/io/github/bonfiglioalessio/openlauncher/
├── MainActivity.kt                      # Single Activity, edge-to-edge host, NavHost ("home", "settings"), homePressed bus
├── OpenLauncherApp.kt                   # Hilt Application + onTrimMemory hook -> AppIconCache.trimMemory
├── di/AppModule.kt                      # Hilt bindings for Room DB (v6), DAOs, DataStore PrefsRepository
├── data/
│   ├── backup/                          # Settings → Backup: versioned JSON (LauncherBackup codec, BackupSetting allow-list,
│   │                                    #   BackupMapping profile remap personal/work + RestorePlan, LauncherBackupRepository via SAF)
│   ├── db/
│   │   ├── OpenLauncherDatabase.kt      # Room DB v6 + MIGRATION_5_6
│   │   ├── FavoriteDao.kt               # Transactional replaceAll/delete/observe (profile-isolated)
│   │   └── SearchHistoryDao.kt          # recordLaunch upsert + observeAll sorted by searchCount/lastSearchedAt
│   ├── media/MediaPlaybackMonitor.kt    # Active MediaSession tracker (PlaybackState + resilient metadata + 160px artwork)
│   ├── notification/NotificationPreviewStore.kt # Ephemeral in-memory notification summaries (zero disk storage)
│   ├── model/
│   │   ├── AppInfo.kt                   # @Immutable metadata-only model + normalizeAppLabel / initials / fuzzy scorer
│   │   ├── AppIndex.kt                  # Pre-computed A-Z/'#' sections, railEntries, flatRows, recentInstalls
│   │   ├── FavoriteApp.kt               # Room entity ("favorite_apps", no FK)
│   │   └── SearchHistoryEntry.kt        # Room entity ("search_history")
│   └── repository/
│       ├── AppRepository.kt             # Synchronized LauncherApps query + PackageManager callback
│       └── PrefsRepository.kt           # Slim DataStore prefs (HomePrefs: hideStatusBar, hideNavBar, leftHandMode, showMediaWidget, iconPackPackage, clockFontPreset, showNotificationPreviews, textSizeScale)
├── service/MediaNotificationListener.kt # Ephemeral in-memory NotificationListenerService (media + Home previews, zero disk storage)
├── ui/
│   ├── home/
│   │   ├── HomeViewModel.kt             # HomeUiMode state machine (Home, AlphabetScrubbing, AlphabetBrowse, RecentInstalls, Search)
│   │   ├── HomeScreen.kt                # Wallpaper-first Home, gestures, icon pre-warm, coordinated AnimatedVisibility layers
│   │   ├── AlphabetOverlay.kt           # Single persistent LazyColumn, synchronous scrub scroll, zero-FBO edge fade, Search FAB
│   │   ├── SearchOverlay.kt             # Translucent Search pill, suggestions/fuzzy results, 2-step Back, keyboard FAB
│   │   ├── RecentInstallsOverlay.kt     # Recently installed user apps list
│   │   └── EditFavoritesSheet.kt        # Drag-and-drop favorites reorder modal
│   ├── components/
│   │   ├── NiagaraWaveRail.kt           # GPU wave rail (Y+X thumb tracking, circular pop-out bubble, Pixel haptics, Back-safe exclusion)
│   │   ├── AppRow.kt                    # Lazy AppIcon + remembered TextStyles/ripple
│   │   ├── AppActionModal.kt            # Niagara 3-action long-press modal (Preferiti, Info app, Disinstalla)
│   │   ├── ClockBatteryHeader.kt        # BroadcastReceiver-driven clock/date/battery (no polling loop)
│   │   ├── MediaPlayerWidget.kt         # Transparent Spotify/media widget
│   │   └── DragDropList.kt              # Lightweight drag-reorder list for EditFavoritesSheet
│   ├── settings/SettingsScreen.kt       # Minimal settings (favorites sheet, system bars, left-hand, media + notif previews, icon packs, clock fonts, text scale, default home)
│   └── theme/{Color,Theme,Type}.kt      # Monochrome dark-friendly palette & font scaling
└── util/
    ├── AppIconCache.kt                  # 3 MB byte-bounded LRU ImageBitmap cache + icon pack overlay + single-IPC prewarmAll + profile eviction
    ├── AppLauncher.kt                   # LauncherApps.startMainActivity (Work Profile aware)
    ├── ClockFontHelper.kt               # 5 built-in clock font presets + SAF .ttf/.otf import
    ├── Extensions.kt                    # expandNotificationDrawer, openAppInfo (Work Profile), uninstallApp (EXTRA_USER), openDefaultLauncherSettings
    ├── IconPackManager.kt               # ADW/Nova/Apex appfilter.xml parser & installed icon pack resolver
    └── SwipeThresholdTracker.kt         # Frame-by-frame delta accumulator for 120Hz vertical swipes
```

---

## 3. Toolchain & Build Commands

- **Toolchain**: Gradle `9.7.1`, AGP `9.3.2`, Kotlin `2.4.10`, Compose BOM `2026.08.00`, `compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`, Java/Kotlin target `21`.
- **Mandatory JDK 25**: System default Java (`17`) is too old and Homebrew `openjdk` (`26`/`27`) fails 19 MockK unit tests (`IllegalArgumentException at ClassReader.java:200` — ASM cannot parse class file v70+ and final-field reflection warns/fails). Always pin Android Studio's JBR 25:

```bash
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
ANDROID_HOME="$HOME/Library/Android/sdk" \
./gradlew --no-daemon <tasks>
```

- **Verification commands**:
  - Unit tests (56 tests across 16 suites): `:app:testDebugUnitTest`
  - R8 release APK (~1.7 MB): `:app:assembleRelease` (`app/build/outputs/apk/release/app-release.apk`)
  - Debug APK: `:app:assembleDebug` (`app/build/outputs/apk/debug/app-debug.apk`)
  - Play Store bundle: `:app:bundleRelease` (`app/build/outputs/bundle/release/app-release.aab`)
- **AGP 9 constraints**:
  - Never apply `org.jetbrains.kotlin.android` and never add a `kotlinOptions {}` block (`compileOptions` controls JVM target).
  - Keep `org.jetbrains.kotlin.plugin.compose` applied so KGP stays at the version catalog's `2.4.10`.
  - Keep `targetSdk = 36` unless deliberately testing Android 17 behavioral changes on-device.

---

## 4. Non-Negotiable Architecture & Performance Invariants

1. **Zero `Drawable`/`Bitmap` in `AppInfo` or `AppRepository`**: Store metadata only (`@Immutable`). Rasterize icons strictly at `sizePx` inside `AppIconCache` (capped at `3072 KB`). Keep single-IPC `AppIconCache.prewarmAll` in `HomeScreen` after favorites warm.
2. **Never add `material-icons-extended`**: All icons live as small XML vector drawables in `app/src/main/res/drawable/`.
3. **Zero Full-Screen Offscreen FBOs**: Never put `CompositingStrategy.Offscreen` + `BlendMode.DstIn` on full-screen `LazyColumn` layers (it balloons Vulkan `Graphics` memory from ~7.5 MB to >150 MB). Use per-row `computeRowEdgeAlpha` inside `graphicsLayer` instead.
4. **GPU-Phase Animations & Scrubbing**: Read `homeAlphaState`, `homeScaleState`, `homeOffsetYState`, `otherSectionsAlphaState`, `displayedScrubEntryState`, `railAlphaState`, and `waveProgressState` ONLY inside `graphicsLayer { }` lambdas so 120Hz transitions and wave scrubbing cause zero recompositions.
5. **No WindowManager IPC During Scrub**: Keep `HomeScreen`'s system-bars `DisposableEffect` keyed on `uiMode is HomeUiMode.Search` (never full `uiMode`), so scrubbing between letters never triggers synchronous `WindowInsetsControllerCompat` Binder calls.
6. **Zero-Jump, Zero-Blank A–Z Scrubbing**:
   - Keep `AlphabetOverlay` as one persistent `LazyColumn` for `AlphabetScrubbing` and `AlphabetBrowse`.
   - Keep `listState.requestScrollToItem(targetIndex)` inside synchronous `SideEffect` during scrubbing.
   - Keep `resolveDisplayedScrubEntry` ignoring negative-offset top-padding items (`offset >= 0` check + `firstVisibleItemIndex` fallback) and `snap()` when entering scrub mode so previous sections never leak at the top or leave blank frames.
7. **Right-Edge System Back Gesture Compatibility**:
   - Keep `BackHandler(enabled = isActive)` active in `AlphabetOverlay` regardless of temporary scrub states.
   - Only attach `Modifier.systemGestureExclusion` on `NiagaraWaveRail` when `!isVisible || isScrubbing` (detach during `AlphabetBrowse`), and wait for `6.dp` slop (or clean finger-up tap, NOT `ACTION_CANCEL`) when `isVisible == true` so Android's native right-edge Back gesture always works.
8. **Work Profile / Private Space Isolation**:
   - Key apps and favorites with `"$packageName|$userSerialNumber"`.
   - In `FavoriteDao` / `SearchHistoryDao`, match legacy `userHandleString = ''` ONLY when querying `'0'` (`(:userHandleString = '0' AND userHandleString = '')`).
   - Open App Info via `LauncherApps.startAppDetailsActivity` and uninstall via `Intent.EXTRA_USER` (`Extensions.kt`).
   - Classify profiles with `resolveProfileKind` (`AppRepository.kt`): Work and Private Space get dedicated drawer sections (letters → Work → Private → footer), never mixed into A–Z.
   - Private Space apps (`AppInfo.isPrivateSpace`) are **never persisted**: no favorites, `search_history`, recent installs or gesture bindings. While locked they are not loaded at all and their icons are evicted; honor `PRIVATE_SPACE_ENTRYPOINT_HIDDEN` (API 36+) by hiding the section entirely. Requires `ACCESS_HIDDEN_PROFILES` and enumerating profiles via `LauncherApps.getProfiles()`.
   - Hidden apps: `PrefsRepository.hiddenAppKeys` holds `AppInfo.appKey`s (`package|userSerial`, profile-scoped). `buildAppIndex(..., hiddenAppKeys)` drops them from A–Z, Work and recent installs; `HomeViewModel.searchSuggestions` drops them and `filteredApps` shows them only on an exact full-name match (`normalizedLabel == normalizedQuery`). Favorites still resolve them. Never add Private Space keys (`HomeViewModel.setAppHidden` guards it).
9. **Database (Room v6)**: `favorite_apps` has no foreign keys; `search_history` tracks `searchCount` and `lastSearchedAt`. Any schema change requires an explicit `Migration` + Robolectric migration test (pattern: `Migration5To6Test`).
10. **Security & Permissions**:
    - `MediaNotificationListener` and `NotificationPreviewStore` must store **zero** notifications on disk (no Room/DataStore/file persistence, no `Bitmap`/`PendingIntent` retention) — ephemeral single-line summaries in RAM only.
    - Backups (`data/backup/`) go through the system file picker only (no storage permission, no network). Never export search history, notifications, widget ids or Private Space apps; a new persisted setting must be added to `BackupSetting.all` (or the app-key settings in `BackupMapping`) or deliberately left out.
    - Never bypass Android permission checks or grant `enabled_notification_listeners` via `adb shell cmd notification allow_listener` or similar; users grant Notification Access in system Settings.
11. **Device Deployment**: Always check `adb devices -l`, pass `-s <serial>` explicitly, verify `ro.product.model`, and never run `adb uninstall` automatically on signature mismatch.
12. **No Proprietary Assets**: Never read, inspect, or copy code/assets from third-party APK dumps.

---

## 5. Release Process

- **Pragmatic SemVer**: Batch commits freely on `main` and cut tags when a cohesive set of changes is ready for users:
  - `1.X.0` (**minor**): new user-facing features / cohesive feature batches.
  - `1.X.Y` (**patch**): bug fixes or packaging/metadata updates.
  - `2.0.0` (**major**): breaking changes or major overhauls.
- **Keep `[Unreleased]` updated**: Maintain `## [Unreleased]` at the top of `CHANGELOG.md` as changes land on `main`.

Steps to cut a release:
1. Promote `## [Unreleased]` in `CHANGELOG.md` to `## [<versionName>] - YYYY-MM-DD` (leaving an empty `## [Unreleased]` header above), and add `fastlane/metadata/android/{en-US,it-IT}/changelogs/<code>.txt`.
2. Bump `versionCode` (+1) and `versionName` in `app/build.gradle.kts` (or `just bump <versionName>`).
3. Run `:app:testDebugUnitTest :app:bundleRelease` (or `:app:assembleRelease`) under JDK 25; release signing uses `key.properties` when present, or the local debug keystore otherwise.
4. Commit as `Bump version to <versionName> (versionCode <code>)`.
5. Push `main`, then create and push a lightweight `v`-prefixed tag: `git tag v<versionName> && git push origin v<versionName>`.
