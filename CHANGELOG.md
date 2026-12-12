# Changelog

All notable changes to **OpenLauncher** are documented in this file.

The format follows [Keep a Changelog](https://keepachangelog.com/en/1.1.0/) and the project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

---

## [Unreleased]

### Added

- **Change App Icons**: Long-press any app and pick **Change icon** to give it its own icon: one of the built-in Outline glyphs, any icon from the active icon pack (searchable, with the pack's own match first), or the app's original icon. **Default** goes back to following the icon pack. Private Space apps keep their default icon, since nothing about them is stored.
- **Backup & Restore**: `Settings → Backup` exports the launcher setup to a versioned JSON file and imports it back (#12), through Android's file picker: no storage permission, still no internet access. The file holds settings, theme and language, hidden apps, app names and icons, quick chips, gesture bindings, favorites and folders, plus the to-do list when **Include to-dos** is checked. App references store the profile as `personal`/`work` instead of the per-install user serial, so a restore on a new phone maps them to its own profiles. Import validates the file first (format, version, value ranges and ids), asks before replacing the current setup, skips apps that aren't installed and reports how many. Widgets, the imported clock font file, search history, notifications and Private Space apps are never exported.

---

## [1.3.0] - 2026-12-11

### Added
- **Rename Apps**: Long-press an app and pick **Rename** to give it a different name (#7), handy when two apps share the same label and icon. The new name is used in the A–Z list, favorites, folders, search and Settings, the app stays searchable by its original name, and **Use original name** restores it. Names are stored per app and profile (`custom_app_labels` in DataStore); Private Space apps cannot be renamed since their data is never persisted.
- **Theme Picker**: New `Settings → Appearance → Theme` option (**System default** / **Dark** / **Light**, EN/IT/ES) persisted in DataStore (`theme_mode`), overriding the system light/dark mode for Settings, menus and sheets.
- **Dark Home Text on Light Wallpapers**: Home clock, date, favorites, folders, widget-carousel indicator, alphabet rail, A–Z app list and the built-in Outline icons switch to dark ink with a soft light halo when the wallpaper supports dark text (`WallpaperColors.HINT_SUPPORTS_DARK_TEXT` on Android 12+, primary-color luminance on 8.1–11; live-updated on wallpaper change), with dark status/navigation bar icons. Stays white when the user's wallpaper dim is ≥ 30% and on Android 8.0; dark-glass cards and the Search, Timeline, Notification Hub and Recent installs overlays keep white text (Search uses a stronger scrim over light wallpapers).
- **Spanish Localization & In-App Language Picker**: Complete Spanish (`values-es`) translation and a Settings language picker that lists translated languages by autonym, wraps the app context with the saved locale, and needs no Kotlin change to add a language: a new `values-<tag>` folder appears in the picker once it sets `bool/language_supported` to `true`. `es` is registered in `androidResources.localeFilters` so Gradle keeps it in release APKs. Picking a language closes the sheet and starts a fresh activity instead of `recreate()`: MIUI's local relaunch throws `ClassCastException: BinderProxy cannot be cast to ClientTransaction`, leaves the window without focus and retries until Android reports an ANR.
- **Translation Guide**: Step-by-step [`translate-guide.md`](translate-guide.md) for humans and agents covering locale tags, string translation, `language_supported`, `localeFilters`, verification and docs.
- **Explicit Scheduling**: Tasks and events no longer guess dates from natural language. Write the title and pick an optional date and time from the shared Material 3 pickers; quick add in Search offers `No date`, `Today`, `Tomorrow`, a custom date and an optional time. The title is stored exactly as typed. Date badges and countdowns use compact string resources (`Tmrw`, `in 1h 59m`), so they follow the selected language.
- **Home Folders (Option A Interleaved Layout)**: Group Home favorite apps into folders (`home_folders` & `folder_apps`, Room v8 with `MIGRATION_7_8`) interleaved freely alongside single favorite apps, rendered with 2×2 mini-icon previews (`FolderPreviewIcon`), aggregated notification badges, a vertical Niagara-style `FolderPopupSheet`, 2-view `EditFolderSheet` (drag reorder, search-filter multi-select picker, ungroup to Home, delete), `AddToFolderSheet` with inline creation, Work Profile pause isolation + Private Space exclusion, and buffered `EditFavoritesSheet` support (`+ Folder` and drag-app-onto-folder merge).
- **Niagara-Style Home Widget Carousel**: Pin real Android AppWidgets in a horizontally swipeable carousel below the clock (merging `UP NEXT` / `TO-DO` Glance as Page 0 when active), featuring uniform height presets (`Compact` / `Medium` / `Large`), an optional OpenLauncher dark monochrome theme, a 2-step manager and app-grouped widget picker with large previews (`Settings → Widgets & Quick Bar → Widget carousel`, or long-press directly on any widget or the pill indicator), Work Profile pause isolation, Private Space exclusion, and gesture isolation.
- **Hide Favorite App Labels**: Optional **Show app names** toggle under `Settings → Favorites` to display icon-only favorites on Home while preserving notification badges, gestures, and TalkBack labels (#1).
- **Play Store Compliance & AAB Packaging**: Added an EN/IT **Accessibility Service Prominent Disclosure** dialog (`AccessibilityDisclosureDialog`) before opening Android Accessibility Settings from `Settings` or double-tap-to-lock on Home, linked the Privacy Policy in the Settings footer and GitHub Pages landing page, added Play Store `.aab` bundle builds + SHA-256 artifacts to CI (`build-apk.yml`) and `justfile` (`release-all`), and added `docs/play-store-checklist.md`.

### Changed
- **Light Theme for Sheets & Settings**: With the system light theme, every launcher-drawn bottom sheet (folders, app actions, favorites/folder/widget/quick-chip editors, to-do editor and quick-add date/time pickers, swipe-action, language and Settings pickers) now uses a light opaque surface with dark text via new theme-driven `SheetColors` (`LocalSheetColors`), the built-in Outline icon pack is inverted to dark strokes inside light sheets, clock-style previews follow the sheet colors, and Settings switches the status/navigation bar icons to dark so they stay visible. Dark theme and everything drawn over the wallpaper (Home, drawer, clock) are unchanged.
- **Localized Notification Previews**: Empty notification badge summaries now come from pluralized string resources instead of a hardcoded Italian message, so counts follow the selected language.
- **Empty Home Drawer Hint**: The empty Home screen now adds a short EN/IT hint under the favorites prompt explaining that the same edge (alphabet rail) also opens the app list, improving first-run gesture discovery.
- **Privacy Policy & GitHub Pages**: Updated `docs/privacy-policy.html` to document `ACCESS_HIDDEN_PROFILES`, `READ_CALENDAR`, in-RAM notification previews/Hub, no `INTERNET` permission, and the Accessibility prominent disclosure, and published `privacy-policy.html` in `fdroid-repo.yml`.
- **Official F-Droid & Reproducible Build Prep**: Plain `:app:assembleRelease` without `key.properties` now outputs `app-release-unsigned.apk` (pass `-PdebugSignRelease=true` for local debug-signed release builds) and disables `vcsInfo` metadata (`META-INF/version-control-info.textproto`) in release APKs; added official `fdroiddata` recipe template.

### Removed
- **Natural-Language Scheduling**: Quick add (`- <task>`) and the To-Do editor no longer read dates and times from the typed text (introduced in 1.2.0, e.g. `- dentist tomorrow 3pm`). The title is now kept exactly as typed; pick the date and time with the new chips and pickers instead.

### Fixed
- **All-Day Events in Google Calendar**: All-day events sent from the editor now end one full day after they start in every timezone, instead of following the local day boundary (23 hours in Italy, 5 hours in New York).

---

## [1.2.0] - 2026-12-07

### Added
- **Home Glance Widgets (UP NEXT & To-Do)**: Monochrome translucent `UP NEXT` banner and compact `TO-DO` list above favorites, merging read-only Google Calendar events (optional `READ_CALENDAR`) with local Room v7 tasks (`todo_tasks`), plus quick-add `- <task>` support in Search.
- **Daily Timeline Overlay**: Month/week calendar with day indicators and a 3-column vertical timeline spine with `NOW` divider, countdowns, and a unified Event / To-Do editor featuring Material 3 date/time pickers and Google Calendar insert handoff.
- **In-RAM Notification Hub**: Privacy-first monochrome notification center with swipe-to-dismiss and per-app mute, kept strictly in RAM with zero disk persistence.
- **Customizable Quick Chips Bar**: Off by default; scrollable action and app shortcut strip docked above the media player / bottom bar, configured from a single unified `Settings → Widgets & Quick Bar → Quick chips` entry (Private Space apps excluded).
- **Updated GitHub & Fastlane Screenshots**: Regenerated `home.png`, `settings.png`, and added `timeline.png` with original sample tasks/events alongside a balanced 3×2 screenshot gallery in `README.md`.

---

## [1.1.0] - 2026-12-04

### Added
- **Work Profile Isolation**: Dedicated **Work** / **Lavoro** section at the bottom of the A–Z drawer with a monochrome briefcase entry on the wave alphabet rail (auto-shown only while the Work Profile is active), live profile availability updates, and dimmed (`Work · Paused` / `Lavoro · In pausa`) results in fuzzy search when the profile is paused.
- **Private Space Isolation (Android 15+)**: OpenLauncher now sees the Private Space and isolates it in a dedicated **Private** / **Privato** section below Work (same typographic header style as Work, no filled surfaces), with a lock entry on the wave alphabet rail, a footer-style **Lock** row closing the section, tap-to-unlock (system biometric/PIN challenge) that scrolls straight to the revealed apps, and long-press for Private Space settings. While locked it collapses into a single "Private · Tap to unlock" row (or nothing, if "Hide private space when it's locked" is enabled); Private Space apps are searchable only while unlocked and are never stored in favorites, search history, recent installs or gesture bindings.
- **Hide Apps from Drawer**: Long-press any app → **Hide from drawer** / **Nascondi dal drawer** to keep it out of the A–Z list, the Work section, the rail letters, recent installs and search suggestions. Fuzzy search reveals a hidden app only when its full name is typed (e.g. `chrome`, not `chr`), tagged `Hidden` / `Nascosta`. Pinned favorites stay on Home, and hidden apps can be restored from the modal or from `Settings → Drawer → Hidden apps`. Stored per profile in DataStore; Private Space apps cannot be hidden (they are never persisted).
- **Configurable Home Horizontal Swipes**: Swipe left and right on Home can now be bound independently to **All apps**, any installed app (profile-isolated), or **Off** in `Settings → Gestures`.
- **Alphabet Rail Vertical Position**: Adjustable `0%–100%` resting height slider (`Settings → Appearance`) with smooth spring return-to-rest on Home for easier one-handed reach.
- **Self-Hosted F-Droid Repository & Obtainium Support**: Automated F-Droid repository on GitHub Pages with one-tap `fdroidrepos://` setup and QR code, plus direct Obtainium tracking.

### Improved
- **Profile Badges with Icon Packs**: Work and Private Space apps now show a crisp monochrome briefcase / lock badge on icon-pack and built-in Outline icons, replacing the system badge that was rendered mis-scaled in the top-left corner.
- **Alphabet Rail Accessibility & Font Scaling**: Full TalkBack slider/custom-action semantics on `NiagaraWaveRail` and dynamic rail sizing that prevents clipping under large system font scales.
- **README Download Section**: Pixel-aligned local SVG badges for Obtainium, F-Droid, and GitHub Releases with collapsible manual F-Droid details.

---

## [1.0.2] - 2026-12-03

Packaging and metadata release for IzzyOnDroid / F-Droid verification.

### Changed
- **APK Dependency Metadata Disabled**: Added `dependenciesInfo { includeInApk = false; includeInBundle = false }` in `app/build.gradle.kts` to omit AGP's encrypted `DEPENDENCY_INFO_BLOCK` (`0x504B4453`) from release artifacts.
- **Fastlane Metadata**: Added bilingual English (`en-US`) and Italian (`it-IT`) Fastlane store metadata (`title`, `short_description`, `full_description`, `changelogs/20.txt`), app icon (`512x512`), feature graphic (`1024x500`), and phone screenshots.

---

## [1.0.1] - 2026-12-03

Community feedback update focused on ergonomics, discoverability, and search.

### Added
- **Show Alphabet Bar on Home**: Optional toggle in `Settings → Appearance` (off by default) to keep the A–Z edge index visible on Home at subtle opacity for direct jumping while preserving Android's right-edge Back gesture when browsing.
- **Swipe Actions & Android App Shortcuts**: Swiping horizontally on any app row (right, or left in left-hand mode) now opens the app action sheet, which also loads dynamic/manifest Android **App Shortcuts** (`LauncherApps.getShortcuts`, Work Profile aware, zero extra permissions) when OpenLauncher is set as the default launcher.
- **In-App Web Search & Configurable Bottom Bar**:
  - Typing in `Search` now offers a clickable **Search web for "..."** row (and runs web search on keyboard Search/Enter when no app matches) using the browser without requiring `INTERNET` permission.
  - Added a **Web search engine** selector (**DuckDuckGo**, **Google**, **Startpage**, **Brave Search**, **Kagi**).
  - Replaced the single Gemini toggle with a **Bottom bar on Home** selector (**Off** / **Search bar** / **Ask Gemini**).
- **App List Refresh**: Added a manual **Refresh app list** action in `Settings → System` (reloading installed apps and clearing `AppIconCache`) alongside a throttled (`15s`) automatic refresh on `ON_RESUME`.

### Fixed
- **Gemini Intent Priority**: `Ask Gemini` now prefers launching the standalone Gemini app (`com.google.android.apps.bard`) before falling back to `ACTION_ASSIST`, avoiding landing on the Google feed on devices where Gemini is not the default assistant.
- **Recently Installed Top Safe Area**: Restored the status bar and applied `WindowInsets.statusBars.union(displayCutout)` padding in `RecentInstallsOverlay` so the header never overlaps the display cutout/punch-hole.

### Testing
- Expanded unit test coverage to 76 JVM unit tests across 19 suites (`PrefsRepositoryTest`, `ExtensionsTest`, `HomeViewModelTest`, `AppRowSwipeMathTest`).

---

## [1.0.0] - 2026-12-02

Initial public **OpenLauncher** release (forked and extensively redesigned from [yLauncher](https://github.com/ykatchou/ylauncher)).

### Added
- **Wallpaper-First Minimalist Home**:
  - Full-screen edge-to-edge layout over your system or live wallpaper with an adjustable `0%–70%` **Dim wallpaper** scrim for legibility.
  - Optional hidden status bar and navigation bar on Home (`Settings → Appearance`).
  - Live `BroadcastReceiver`-driven clock paired with a Pixel-style date & battery line (`Wed 2 dec · 100%`).
  - Simple home gestures: swipe down for the notification shade, swipe up for app search, swipe sideways for the A–Z drawer, and optional **Double-tap empty space to lock screen** (`ScreenLockAccessibilityService`, `canRetrieveWindowContent="false"`, Android 9+).
- **Customizable Clock Styles & Typography**:
  - 4 selectable clock styles: **Outline** (default, using Skia `Path.Op.UNION` contour simplification for crisp stroke joints with zero overlapping lines), **Classic**, **Minimal light**, and **Stacked**.
  - 5 built-in typography presets (**Josefin Bold**, **Josefin Light**, **Work Sans**, **Serif**, **Monospace**) plus custom `.ttf` / `.otf` font import with live previews.
- **Dynamic Wave Alphabet Rail & Zero-Jump A–Z Drawer**:
  - Invisible edge rail at rest on Home that blooms horizontally into a GPU-driven wave arc with a circular pop-out bubble and Pixel haptic ticks while scrubbing past `☆` (Home) and `°` (OpenLauncher footer).
  - Single persistent `LazyColumn` shared across scrubbing and browsing (zero layout jump on release), per-row edge fade (`graphicsLayer`), quick-search floating button, **Recently installed** list, and Android edge-back gesture compatibility.
- **Bottom-Docked Compact Media Player Widget**:
  - Symmetric dark-glass single-row media controller anchored cleanly at the bottom of Home (directly above the **Ask Gemini** bar when enabled, without shifting the clock or favorites).
  - Downscaled album art (`<=160px`) and thumb-sized **Previous / Play-Pause / Next** controls driven by active Android media sessions.
- **Optional "Ask Gemini" Quick Bar**:
  - Translucent bottom pill (toggleable in Settings) for one-tap access to Gemini text, voice, or the Gemini app.
- **Privacy-First Notification Count Badges**:
  - Optional numeric notification badge (`1`–`99`, `99+`) on favorite app icons on Home.
  - Zero message content reading, zero sender/title retention, and zero disk storage (`MediaNotificationListener` counts active notifications strictly in RAM while Home is visible).
- **Ranked Fuzzy & Initials Search**:
  - Instant diacritic-normalized app search with **`Last result`**, up to 5 **`Frequent searches`**, and ranking across exact prefix → word prefix → initials (e.g. `ft` → *Foody Tracker*, `wa` → *WhatsApp*) → substring → anchored subsequence, plus 2-step Back navigation.
- **Icon Packs & Work Profile / Private Space Support**:
  - Built-in minimalist white **Outline (built-in)** icon pack and support for external ADW/Nova/Apex icon packs (`appfilter.xml`).
  - Drag-and-drop favorites organizer (`Manage favorites`) and 3-action bottom sheet (`Add/Remove favorites`, `App info`, `Uninstall`) isolated per Android `UserHandle`.
  - Full EN/IT settings screen with an **Open-source (GPL-3.0) · Alessio Bonfiglio** footer and repository link.
- **Full Bilingual Localization & Open-Source Tooling**:
  - Complete **English** (`res/values/strings.xml`) and **Italian** (`res/values-it/strings.xml`) localization.
  - GitHub Actions CI (`PR Checks`) and automated tagged APK release workflow (`Build & Release APK`).

### Architecture & Performance
- Standalone application ID `io.github.bonfiglioalessio.openlauncher` (`OpenLauncherApp`, Room DB v6 `OpenLauncherDatabase`, DataStore `openlauncher_prefs`).
- ~1.8 MB R8-minified release APK, zero `Drawable`/`Bitmap` retention in `AppInfo`/`AppRepository`, 3 MB byte-bounded `AppIconCache` with single-IPC pre-warming, zero full-screen offscreen FBOs, and 70 JVM unit tests across 18 suites.

[1.1.0]: https://github.com/bonfiglioalessio/openLauncher/compare/v1.0.2...v1.1.0
[1.0.2]: https://github.com/bonfiglioalessio/openLauncher/compare/v1.0.1...v1.0.2
[1.0.1]: https://github.com/bonfiglioalessio/openLauncher/compare/v1.0.0...v1.0.1
[1.0.0]: https://github.com/bonfiglioalessio/openLauncher/releases/tag/v1.0.0
