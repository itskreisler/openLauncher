<p align="center">
  <img src="docs/icon.png" width="88" height="88" alt="OpenLauncher icon" />
</p>

<h1 align="center">OpenLauncher</h1>

<p align="center">
  Minimalist, fast Niagara-inspired Android launcher built with Kotlin and Jetpack Compose<br />
  <sub>Forked and heavily redesigned from <a href="https://github.com/ykatchou/ylauncher">yLauncher</a> · Immersive wallpaper-first home · Dynamic wave alphabet rail · Ranked fuzzy search · Bottom media dock</sub>
</p>

<p align="center">
  <a href="https://github.com/bonfiglioalessio/openLauncher/releases/latest"><img src="https://img.shields.io/github/v/release/bonfiglioalessio/openLauncher?include_prereleases&label=Release&color=111111" alt="Latest Release" /></a>
  <a href="https://github.com/bonfiglioalessio/openLauncher/actions/workflows/build-apk.yml"><img src="https://github.com/bonfiglioalessio/openLauncher/actions/workflows/build-apk.yml/badge.svg" alt="Build & Release APK" /></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-blue.svg" alt="License: GPL-3.0" /></a>
  <img src="https://img.shields.io/badge/Android-8.0%2B-3DDC84" alt="Android 8.0+" />
</p>

## Download

<p>
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22io.github.bonfiglioalessio.openlauncher%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fbonfiglioalessio%2FopenLauncher%22%2C%22author%22%3A%22bonfiglioalessio%22%2C%22name%22%3A%22OpenLauncher%22%7D"><img src="docs/badges/obtainium.svg" height="54" alt="Get it on Obtainium" /></a>&nbsp;
  <a href="https://bonfiglioalessio.github.io/openLauncher/"><img src="docs/badges/fdroid.svg" height="54" alt="Add repo on F-Droid" /></a>&nbsp;
  <a href="https://github.com/bonfiglioalessio/openLauncher/releases/latest"><img src="docs/badges/github.svg" height="54" alt="Direct APK on GitHub" /></a>
</p>

Install via **Obtainium**, the **F-Droid / Droid-ify / Neo Store** repository (one-tap setup & QR code on the [download page](https://bonfiglioalessio.github.io/openLauncher/)), or grab the ~1.8 MB signed APK & SHA-256 checksum from [GitHub Releases](https://github.com/bonfiglioalessio/openLauncher/releases/latest) ([`CHANGELOG.md`](CHANGELOG.md)).

<details>
<summary>Manual F-Droid repository setup (URL &amp; SHA-256 fingerprint)</summary>

**Repository URL**
```text
https://bonfiglioalessio.github.io/openLauncher/fdroid/repo?fingerprint=6A0D9E829EC012DA03BB9F218E2DB2AEA42386047DD10FE6808BF165500D8AA6
```

**SHA-256 Fingerprint**
```text
6A0D 9E82 9EC0 12DA 03BB 9F21 8E2D B2AE A423 8604 7DD1 0FE6 808B F165 500D 8AA6
```

</details>

### Google Play Closed Beta

Help bring OpenLauncher to the Google Play Store (Google requires 12 opted-in testers for 14 consecutive days before public release):

1. **Join the testers Google Group**: [groups.google.com/g/openlauncher-testers](https://groups.google.com/g/openlauncher-testers)
2. **Opt in on Google Play**: [play.google.com/apps/testing/io.github.bonfiglioalessio.openlauncher](https://play.google.com/apps/testing/io.github.bonfiglioalessio.openlauncher)
3. **Install from Google Play**: [OpenLauncher on Play Store](https://play.google.com/store/apps/details?id=io.github.bonfiglioalessio.openlauncher)

Play Store builds use the same signing certificate as GitHub Releases and F-Droid, so you can update in-place without losing your setup. Please report feedback or bugs in [GitHub Issues](https://github.com/bonfiglioalessio/openLauncher/issues).

> [!NOTE]
> Notification Access is optional and only required for the bottom media player widget and privacy-first in-memory notification count badges (no analytics, no network permission, zero disk persistence).

## Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/screenshots/home.png" width="180" alt="Home screen" /><br /><sub><b>Home</b></sub></td>
    <td align="center"><img src="docs/screenshots/timeline.png" width="180" alt="Daily timeline & calendar view" /><br /><sub><b>Timeline</b></sub></td>
    <td align="center"><img src="docs/screenshots/drawer.png" width="180" alt="A–Z drawer and alphabet rail" /><br /><sub><b>A–Z Drawer</b></sub></td>
  </tr>
  <tr>
    <td align="center"><img src="docs/screenshots/profiles.png" width="180" alt="Work and Private Space sections in the drawer" /><br /><sub><b>Work &amp; Private</b></sub></td>
    <td align="center"><img src="docs/screenshots/search.png" width="180" alt="Ranked fuzzy search" /><br /><sub><b>Fuzzy Search</b></sub></td>
    <td align="center"><img src="docs/screenshots/settings.png" width="180" alt="Settings" /><br /><sub><b>Settings</b></sub></td>
  </tr>
</table>

---

## Features

- **Wallpaper-First Home Screen**: Full-screen transparent layout over the system/live wallpaper (with an adjustable `0%–70%` **Dim wallpaper** / **Oscura sfondo** scrim for legibility), optional hidden status bar and navigation bar, live `BroadcastReceiver`-driven clock (`HH:mm`) with clean simplified-contour Outline typography, Pixel-style date & battery (`Wed 2 dec · 100%`), plus vertically arranged favorite apps.
- **Dynamic Wave Alphabet Rail & Zero-Jump A–Z Drawer**:
  - Invisible at rest on Home (or optionally visible at subtle opacity via `Show alphabet bar on Home`); touching the edge spawns or focuses the rail under the thumb and slides smoothly past `☆` (Home) and `°` (Launcher footer).
  - Pulls horizontally into a GPU-driven arc with a dark circular pop-out bubble (`☆`, active letter, settings gear) and Pixel haptic ticks.
  - Uses one single persistent `LazyColumn` across scrubbing and browsing (zero layout jump on release), with zero-FBO per-row soft top/bottom edge fades, circular quick-search button (`🔍`), full right-edge Android Back gesture support, and **Recently installed** / **Settings** footer (plus manual **Refresh app list**).
  - Adjustable **Alphabet bar position** (`0%–100%` resting height in `Settings → Appearance`) with a smooth spring return-to-rest on Home for one-handed reach, plus full TalkBack slider semantics and dynamic sizing that never clips under large system font scales.
- **Work Profile & Private Space Sections**:
  - **Work** apps live in a dedicated section at the bottom of the A–Z drawer with a monochrome briefcase entry on the alphabet rail (shown only while the Work Profile exists), live availability updates, and dimmed `Work · Paused` results in search when the profile is paused.
  - **Private Space** (Android 15+) gets its own **Private** section below Work with a lock entry on the rail: tap to unlock (system biometric/PIN) and jump straight to the revealed apps, **Lock** to close it, long-press for Private Space settings. While locked it collapses to a single `Private · Tap to unlock` row (or disappears if Android's "Hide private space when it's locked" is on). Private apps are searchable only while unlocked and are never stored in favorites, search history, recent installs, or gesture bindings.
  - Crisp monochrome briefcase / lock badges on icon-pack and built-in Outline icons, replacing the mis-scaled system badge.
- **Hide Apps from the Drawer**: Long-press any app → **Hide from drawer** to remove it from the A–Z list, the Work section, rail letters, recent installs, and search suggestions. Search still reveals it when you type its **full name** (`chrome`, not `chr`), tagged `Hidden`. Pinned favorites stay on Home, and hidden apps can be restored from `Settings → Drawer → Hidden apps`.
- **Backup & Restore**: `Settings → Backup` saves settings, Home favorites and folders (and optionally to-dos) to a JSON file you pick, and restores them after a reinstall or on a new phone. Work-profile apps are remapped to the new profile, missing apps are skipped, and widgets, search history and Private Space apps are never included. No storage permission, no network.
- **Bottom-Docked Compact Media Player Widget**: Symmetric single-row dark-glass media bar docked cleanly at the bottom of Home (directly above the optional bottom bar when enabled, without shifting the clock or favorites) whenever Spotify or any active Android media session is playing or paused (`STATE_PLAYING`, `STATE_BUFFERING`, `STATE_PAUSED`), featuring rounded album art (`<=160px` downscaled) and crisp previous / play-pause / next controls backed by a zero-storage `NotificationListenerService`.
- **Ranked Fuzzy Search & Web Search**: Swipe up anywhere on Home (or tap `🔍` in the A–Z drawer, or enable the bottom **Search bar**) for instant diacritic-normalized app search with **`Last result`**, up to 5 **`Frequent searches`**, and clickable **Search web** handoff to your browser (DuckDuckGo, Google, Startpage, Brave Search, or Kagi — zero `INTERNET` permission). Matches rank exact prefix → word prefix → initials (`ft` → *Foody Tracker*, `wa` → *WhatsApp*, `ndk` → *Note di Keep*) → substring → anchored subsequence (`ig` → *Instagram*). Includes 2-step Back (dismiss keyboard first, showing a floating keyboard reopen button) and swipe-down to close.
- **App Action Modal & Android App Shortcuts**: Long-press or swipe horizontally on any app row to open a native Material 3 bottom sheet with **Add/Remove favorites**, **App info**, **Uninstall**, and Android **App Shortcuts** (when set as default launcher), with full Android Work Profile / Private Space (`UserHandle`) isolation.
- **Privacy-First Notification Badges**: Optional minimalist numeric count badge (`1`–`99`, `99+`) displayed cleanly on favorite app icons on Home without reading or exposing message content or sender names (counted in-memory only via `NotificationListenerService`, zero disk persistence).
- **Configurable Bottom Pill & Full EN/IT/ES Localization**: Choose between **Off**, **Search bar**, or **Ask Gemini** (text, voice, or Live) in Settings, with complete **English** (`values/strings.xml`), **Italian** (`values-it/strings.xml`) and **Spanish** (`values-es/strings.xml`) UI support plus an in-app language picker that discovers new `values-*` folders automatically.
- **Built-in Outline Pack, External Icon Packs & Customizable Clock**: Includes the built-in minimalist white **Outline (built-in)** icon pack, supports standard Android icon packs (`appfilter.xml` from ADW/Nova/Go/Apex packs), and offers 4 selectable clock styles (**Outline** default with Skia `Path.Op.UNION` contour simplification, **Classic**, **Minimal light**, **Stacked**) paired with 5 built-in typography presets plus `.ttf`/`.otf` font import and live picker previews.
- **Gestures**: Swipe down anywhere on Home → native Android notification shade / status bar; swipe up → Search; swipe left (or right in left-hand mode) → A–Z drawer by default, with each horizontal direction independently bindable in `Settings → Gestures` to **All apps**, any installed app, or **Off**; optional **Double-tap empty space on Home to lock screen** (Android 9+, powered by a zero-content-reading Accessibility Service).
- **Low RAM & Release Optimization**: ~1.7 MB R8-minified release APK, zero `Drawable` retention in `AppInfo`/`AppRepository`, 3 MB byte-bounded `AppIconCache` with single-IPC background pre-warming, and zero full-screen offscreen FBOs (~7.5 MB Graphics RAM on Pixel 11 Pro).

---

## Building & Testing

Requires **JDK 25** (e.g. Android Studio's bundled JBR) and the **Android SDK** (`compileSdk = 37`, `targetSdk = 36`, `minSdk = 26`).

```bash
git clone git@github.com:bonfiglioalessio/openLauncher.git
cd openLauncher

# Run all 76 unit tests across 19 suites
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
ANDROID_HOME="$HOME/Library/Android/sdk" \
./gradlew --no-daemon :app:testDebugUnitTest

# Build R8-minified & resource-shrunk release APK (~1.7 MB)
# Uses key.properties if present, otherwise signs with local debug keystore for in-place updates
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
./gradlew --no-daemon :app:assembleRelease

# Build debug APK
JAVA_HOME="/Applications/Android Studio.app/Contents/jbr/Contents/Home" \
./gradlew --no-daemon :app:assembleDebug
```

If you have [`just`](https://github.com/casey/just) installed:

```bash
just test            # JVM unit tests
just build-release   # R8 release APK
just deploy-release  # Build release APK & adb install -r
```

---

## Tech Stack

| Layer | Technology |
|---|---|
| UI | Jetpack Compose (`composeBom 2026.08.00`) · Material 3 · GPU `graphicsLayer` animations |
| Architecture | Single-Activity MVVM · `StateFlow` · `HomeViewModel` state machine |
| Persistence | Room `2.8.4` (v6: `favorite_apps`, `search_history`) · DataStore Preferences `1.2.1` |
| DI | Hilt `2.60.1` · KSP `2.3.11` |
| Navigation | Navigation Compose `2.9.8` (`home`, `settings`) |
| Toolchain | Kotlin `2.4.10` · AGP `9.3.2` · Gradle `9.7.1` · JDK 25 (JVM target 21) |
| Testing | JUnit 4 · MockK · Robolectric · Coroutines Test · Room Testing (76 tests / 19 suites) |

---

## Contributing

Contributions are welcome — bug reports, feature ideas, new translations, built-in Outline icon mappings, and performance improvements! See [`CONTRIBUTING.md`](CONTRIBUTING.md) for local setup instructions (JDK 25), architecture invariants, and the pull request workflow.

All pull requests run automated CI checks ([`PR Checks`](.github/workflows/pr-check.yml)) and require maintainer approval before merging into `main`.

---

## License & Credits

Licensed under the [GNU General Public License v3.0](LICENSE).

Forked from [yLauncher](https://github.com/ykatchou/ylauncher) by Yoann Katchourine and inspired by [Niagara Launcher](https://play.google.com/store/apps/details?id=bitpit.launcher).
