package io.github.bonfiglioalessio.openlauncher.data.backup

import android.os.Process
import androidx.datastore.preferences.core.mutablePreferencesOf
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.FolderApp
import io.github.bonfiglioalessio.openlauncher.data.model.HomeFolder
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.model.decodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.decodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.model.encodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.encodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.util.AppLocale
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.ClockFontPreset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Robolectric provides the real `org.json` the codec is built on. */
@RunWith(RobolectricTestRunner::class)
class LauncherBackupTest {

    private val oldPhone = ProfileSerials(personal = 0L, work = 10L)
    private val newPhone = ProfileSerials(personal = 0L, work = 13L)

    private fun app(pkg: String, serial: Long = 0L, isPrivate: Boolean = false) = AppInfo(
        appLabel = pkg.substringAfterLast('.').replaceFirstChar { it.uppercase() },
        packageName = pkg,
        activityClassName = "$pkg.Main",
        userHandle = Process.myUserHandle(),
        userSerialNumber = serial,
        isWorkProfile = serial == newPhone.work,
        isPrivateSpace = isPrivate,
    )

    private fun target(
        apps: List<AppInfo>,
        profiles: ProfileSerials = newPhone,
        iconPacks: Set<String> = emptySet(),
        hasCustomFont: Boolean = false,
    ) = RestoreTarget(
        profiles = profiles,
        installedApps = apps.associateBy { it.appKey },
        isIconPackAvailable = { it in iconPacks },
        hasCustomFont = hasCustomFont,
        availableLanguages = setOf(AppLocale.SYSTEM, "en", "it", "es"),
        folderFallbackName = "Folder",
    )

    private fun roundTrip(backup: LauncherBackup): LauncherBackup =
        (decodeLauncherBackup(encodeLauncherBackup(backup)) as BackupDecodeResult.Success).backup

    @Test
    fun `export then import keeps settings, Home order and app references across profiles`() {
        val prefs = mutablePreferencesOf(
            PrefsRepository.LEFT_HAND_MODE to true,
            PrefsRepository.TEXT_SIZE_SCALE to 115,
            PrefsRepository.CLOCK_STYLE to "classic",
            PrefsRepository.THEME_MODE to "light",
            PrefsRepository.HIDDEN_APP_KEYS to setOf("com.games.app|0", "com.secret.app|99"),
            PrefsRepository.CUSTOM_APP_LABELS to encodeCustomAppLabels(
                mapOf("com.mail.app|10" to "Work mail", "com.secret.app|99" to "Hidden"),
            ),
            PrefsRepository.CUSTOM_APP_ICONS to encodeAppKeyValues(
                mapOf(
                    "com.mail.app|10" to "original",
                    "com.games.app|0" to "pack:com.icons.pack:ic_game",
                    "com.chat.app|10" to "bogus",
                ),
            ),
            PrefsRepository.QUICK_CHIPS_RAW to "action:all_apps\napp:com.mail.app|10",
            PrefsRepository.SWIPE_RIGHT_ACTION to "app:com.mail.app|0",
            PrefsRepository.MUTED_HUB_PACKAGES to setOf("com.chat.app"),
        )
        val settings = exportSettings(prefs, oldPhone)
        val home = exportHome(
            favorites = listOf(
                FavoriteApp(position = 0, packageName = "com.mail.app", displayName = "Mail", userHandleString = "0"),
                FavoriteApp(position = 2, packageName = "com.secret.app", displayName = "Secret", userHandleString = "99"),
            ),
            folders = listOf(HomeFolder(id = 7, name = "Work", position = 1)),
            folderApps = listOf(
                FolderApp(folderId = 7, position = 1, packageName = "com.chat.app", displayName = "Chat", userHandleString = "10"),
                FolderApp(folderId = 7, position = 0, packageName = "com.mail.app", displayName = "Mail", userHandleString = "10"),
            ),
            profiles = oldPhone,
        )
        val backup = roundTrip(
            LauncherBackup(appVersion = "1.3.0", language = "it", settings = settings, home = home, todos = null),
        )

        // Private Space (serial 99) never leaves the device.
        assertEquals(listOf(PortableAppKey("com.games.app", BackupProfile.PERSONAL)), backup.settings.hiddenApps)
        assertEquals(1, backup.home.count { it is BackupHomeEntry.App })

        val installed = listOf(
            app("com.mail.app"),
            app("com.games.app"),
            app("com.mail.app", serial = 13L),
            app("com.chat.app", serial = 13L),
        )
        val plan = planRestore(backup, target(installed))

        assertEquals(true, plan.prefValues[PrefsRepository.LEFT_HAND_MODE])
        assertEquals(115, plan.prefValues[PrefsRepository.TEXT_SIZE_SCALE])
        assertEquals("classic", plan.prefValues[PrefsRepository.CLOCK_STYLE])
        assertEquals("light", plan.prefValues[PrefsRepository.THEME_MODE])
        assertEquals(setOf("com.games.app|0"), plan.prefValues[PrefsRepository.HIDDEN_APP_KEYS])
        @Suppress("UNCHECKED_CAST")
        val labels = decodeCustomAppLabels(plan.prefValues[PrefsRepository.CUSTOM_APP_LABELS] as Set<String>)
        assertEquals(mapOf("com.mail.app|13" to "Work mail"), labels)
        // The pack icon is dropped because the pack is not installed on the new phone.
        @Suppress("UNCHECKED_CAST")
        val icons = decodeAppKeyValues(plan.prefValues[PrefsRepository.CUSTOM_APP_ICONS] as Set<String>)
        assertEquals(mapOf("com.mail.app|13" to "original"), icons)
        assertEquals(2, backup.settings.customIcons.size)
        assertEquals("action:all_apps\napp:com.mail.app|13", plan.prefValues[PrefsRepository.QUICK_CHIPS_RAW])
        assertEquals("app:com.mail.app|0", plan.prefValues[PrefsRepository.SWIPE_RIGHT_ACTION])
        assertEquals(setOf("com.chat.app"), plan.prefValues[PrefsRepository.MUTED_HUB_PACKAGES])
        assertEquals("it", plan.language)

        assertEquals(listOf("com.mail.app|0"), plan.favorites.map { "${it.packageName}|${it.userHandleString}" })
        assertEquals(0, plan.favorites.single().position)
        val folder = plan.folders.single()
        assertEquals("Work", folder.name)
        assertEquals(1, folder.position)
        assertEquals(
            listOf("com.mail.app|13", "com.chat.app|13"),
            folder.apps.map { "${it.packageName}|${it.userHandleString}" },
        )
        assertEquals(0, plan.skippedApps)
        assertNull(plan.todos)
    }

    @Test
    fun `apps that are not installed or have no Work profile are skipped and counted`() {
        val backup = LauncherBackup(
            appVersion = null,
            language = null,
            settings = BackupSettingValues(
                hiddenApps = listOf(PortableAppKey("com.gone.app", BackupProfile.PERSONAL)),
                swipeLeft = "app:com.gone.app|personal",
            ),
            home = listOf(
                BackupHomeEntry.App(BackupApp(PortableAppKey("com.mail.app", BackupProfile.PERSONAL), null, "Mail")),
                BackupHomeEntry.App(BackupApp(PortableAppKey("com.mail.app", BackupProfile.PERSONAL), null, "Mail")),
                BackupHomeEntry.App(BackupApp(PortableAppKey("com.slack.app", BackupProfile.WORK), null, "Slack")),
                BackupHomeEntry.Folder("", listOf(BackupApp(PortableAppKey("com.gone.app", BackupProfile.PERSONAL), null, "Gone"))),
            ),
            todos = null,
        )
        val plan = planRestore(
            backup,
            target(listOf(app("com.mail.app")), profiles = ProfileSerials(personal = 0L, work = null)),
        )

        assertEquals(1, plan.favorites.size)
        assertEquals("Folder", plan.folders.single().name)
        assertTrue(plan.folders.single().apps.isEmpty())
        assertFalse(PrefsRepository.HIDDEN_APP_KEYS in plan.prefValues)
        assertFalse(PrefsRepository.SWIPE_LEFT_ACTION in plan.prefValues)
        assertEquals(2, plan.skippedApps)
    }

    @Test
    fun `missing font file, missing icon pack and Gemini bar are resolved for this install`() {
        val backup = LauncherBackup(
            appVersion = null,
            language = "xx",
            settings = BackupSettingValues(
                choices = mapOf(
                    PrefsRepository.CLOCK_FONT_PRESET.name to ClockFontPreset.CUSTOM.id,
                    PrefsRepository.ICON_PACK_PACKAGE.name to "com.icons.pack",
                    PrefsRepository.BOTTOM_BAR_MODE.name to BottomBarMode.GEMINI.id,
                ),
            ),
            home = emptyList(),
            todos = null,
        )

        val plan = planRestore(backup, target(emptyList()))
        assertFalse(PrefsRepository.CLOCK_FONT_PRESET in plan.prefValues)
        assertFalse(PrefsRepository.ICON_PACK_PACKAGE in plan.prefValues)
        assertEquals(true, plan.prefValues[PrefsRepository.SHOW_GEMINI_BAR])
        assertNull(plan.language)

        val withAssets = planRestore(backup, target(emptyList(), iconPacks = setOf("com.icons.pack"), hasCustomFont = true))
        assertEquals(ClockFontPreset.CUSTOM.id, withAssets.prefValues[PrefsRepository.CLOCK_FONT_PRESET])
        assertEquals("com.icons.pack", withAssets.prefValues[PrefsRepository.ICON_PACK_PACKAGE])
    }

    @Test
    fun `to-dos travel only when exported`() {
        val todos = exportTodos(
            listOf(
                TodoTask(id = 4, text = "Call Anna", scheduledAt = 1_800_000_000_000, createdAt = 2L),
                TodoTask(id = 9, text = "Buy milk", isDone = true, createdAt = 1L),
            ),
        )
        val backup = roundTrip(
            LauncherBackup(null, null, BackupSettingValues(), emptyList(), todos),
        )
        val restored = planRestore(backup, target(emptyList())).todos!!
        assertEquals(listOf("Buy milk", "Call Anna"), restored.map { it.text })
        assertTrue(restored.first().isDone)
        assertEquals(1_800_000_000_000, restored.last().scheduledAt)

        val withoutTodos = roundTrip(LauncherBackup(null, null, BackupSettingValues(), emptyList(), null))
        assertNull(withoutTodos.todos)
    }

    @Test
    fun `other files and newer backups are refused`() {
        assertEquals(BackupDecodeResult.NotABackup, decodeLauncherBackup("not json"))
        assertEquals(BackupDecodeResult.NotABackup, decodeLauncherBackup("""{"theme":"dark"}"""))
        assertEquals(
            BackupDecodeResult.NewerVersion,
            decodeLauncherBackup("""{"format":"$BACKUP_FORMAT","version":${BACKUP_VERSION + 1}}"""),
        )
    }

    @Test
    fun `hand-edited values are clamped or dropped one by one`() {
        val json = """
            {
              "format": "$BACKUP_FORMAT",
              "version": 1,
              "settings": {
                "text_size_scale": 400,
                "wallpaper_dim_percent": "dark",
                "left_hand_mode": "yes",
                "hide_nav_bar": false,
                "clock_style": "comic_sans",
                "web_search_engine": "kagi",
                "hidden_apps": ["com.ok.app|personal", "../etc|personal", "com.ok.app|private", 42],
                "custom_app_labels": {"com.ok.app|personal": "  Mail\napp  ", "com.ok.app|work": ""},
                "quick_chips": ["action:hub", "app:bad", "launch:rockets"],
                "swipe_left_action": "explode"
              },
              "home": [
                {"type": "app", "package": "com.ok.app"},
                {"type": "widget", "id": 3},
                {"type": "app", "package": "not a package"}
              ]
            }
        """.trimIndent()
        val backup = (decodeLauncherBackup(json) as BackupDecodeResult.Success).backup
        val s = backup.settings

        assertEquals(130, s.numbers[PrefsRepository.TEXT_SIZE_SCALE.name])
        assertFalse(PrefsRepository.WALLPAPER_DIM_PERCENT.name in s.numbers)
        assertFalse(PrefsRepository.LEFT_HAND_MODE.name in s.flags)
        assertEquals(false, s.flags[PrefsRepository.HIDE_NAV_BAR.name])
        assertFalse(PrefsRepository.CLOCK_STYLE.name in s.choices)
        assertEquals("kagi", s.choices[PrefsRepository.WEB_SEARCH_ENGINE.name])
        assertEquals(listOf(PortableAppKey("com.ok.app", BackupProfile.PERSONAL)), s.hiddenApps)
        assertEquals(mapOf(PortableAppKey("com.ok.app", BackupProfile.PERSONAL) to "Mail app"), s.customLabels)
        assertEquals(listOf("action:hub"), s.quickChips)
        assertNull(s.swipeLeft)
        assertEquals(1, backup.home.size)
        assertNull(backup.todos)
    }
}
