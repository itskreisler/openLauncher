package io.github.bonfiglioalessio.openlauncher.data.backup

import androidx.datastore.preferences.core.Preferences
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.FolderApp
import io.github.bonfiglioalessio.openlauncher.data.model.HomeFolder
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.model.decodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.decodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.model.encodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.encodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.model.normalizeFolderName
import io.github.bonfiglioalessio.openlauncher.data.model.parseQuickChips
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.util.AppIconOverride
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.ClockFontPreset
import io.github.bonfiglioalessio.openlauncher.util.HomeSwipeAction

/**
 * User serial numbers of this install's profiles. Android assigns them per device, so a backup
 * stores "personal" or "work" instead and they are mapped back here on import.
 */
data class ProfileSerials(
    val personal: Long,
    val work: Long?,
)

internal fun ProfileSerials.toPortable(packageName: String, userHandleString: String): PortableAppKey? {
    val serial = userHandleString.ifBlank { "0" }.toLongOrNull() ?: return null
    val profile = when (serial) {
        personal -> BackupProfile.PERSONAL
        work -> BackupProfile.WORK
        else -> return null
    }
    return if (isPlausiblePackageName(packageName)) PortableAppKey(packageName, profile) else null
}

internal fun ProfileSerials.toPortable(appKey: String): PortableAppKey? {
    val split = appKey.lastIndexOf('|')
    if (split <= 0) return null
    return toPortable(appKey.substring(0, split), appKey.substring(split + 1))
}

internal fun ProfileSerials.toAppKey(key: PortableAppKey): String? = when (key.profile) {
    BackupProfile.PERSONAL -> "${key.packageName}|$personal"
    BackupProfile.WORK -> work?.let { "${key.packageName}|$it" }
}

/** Keys a restore owns: it clears them all first, so a setting missing from the file goes back to its default. */
internal val RESTORED_PREF_KEYS: List<Preferences.Key<*>> = BackupSetting.all.map {
    when (it) {
        is BackupSetting.Flag -> it.key
        is BackupSetting.Number -> it.key
        is BackupSetting.Choice -> it.key
    }
} + listOf(
    PrefsRepository.SHOW_GEMINI_BAR,
    PrefsRepository.HIDDEN_APP_KEYS,
    PrefsRepository.CUSTOM_APP_LABELS,
    PrefsRepository.CUSTOM_APP_ICONS,
    PrefsRepository.QUICK_CHIPS_RAW,
    PrefsRepository.SWIPE_RIGHT_ACTION,
    PrefsRepository.SWIPE_LEFT_ACTION,
    PrefsRepository.MUTED_HUB_PACKAGES,
)

/** Reads the backed-up settings out of the DataStore [prefs], dropping Private Space and unknown profiles. */
internal fun exportSettings(prefs: Preferences, profiles: ProfileSerials): BackupSettingValues {
    val flags = HashMap<String, Boolean>()
    val numbers = HashMap<String, Int>()
    val choices = HashMap<String, String>()
    for (spec in BackupSetting.all) {
        when (spec) {
            is BackupSetting.Flag -> prefs[spec.key]?.let { flags[spec.name] = it }
            is BackupSetting.Number -> prefs[spec.key]?.let { numbers[spec.name] = it.coerceIn(spec.range) }
            is BackupSetting.Choice -> prefs[spec.key]?.let(spec.normalize)?.let { choices[spec.name] = it }
        }
    }
    // Installs older than the bottom bar picker only stored the Gemini flag.
    if (PrefsRepository.BOTTOM_BAR_MODE.name !in choices && prefs[PrefsRepository.SHOW_GEMINI_BAR] == true) {
        choices[PrefsRepository.BOTTOM_BAR_MODE.name] = BottomBarMode.GEMINI.id
    }

    val quickChips = prefs[PrefsRepository.QUICK_CHIPS_RAW]?.let { raw ->
        parseQuickChips(raw).mapNotNull { chip ->
            when (chip) {
                is QuickChip.Action -> chip.storageKey
                is QuickChip.App -> profiles.toPortable(chip.appKey)?.let { CHIP_APP_PREFIX + it.encode() }
            }
        }
    }

    return BackupSettingValues(
        flags = flags,
        numbers = numbers,
        choices = choices,
        hiddenApps = prefs[PrefsRepository.HIDDEN_APP_KEYS].orEmpty()
            .mapNotNull(profiles::toPortable)
            .distinct(),
        customLabels = decodeCustomAppLabels(prefs[PrefsRepository.CUSTOM_APP_LABELS].orEmpty())
            .mapNotNull { (appKey, label) -> profiles.toPortable(appKey)?.let { it to label } }
            .toMap(),
        customIcons = decodeAppKeyValues(prefs[PrefsRepository.CUSTOM_APP_ICONS].orEmpty())
            .filterValues { AppIconOverride.parse(it) != null }
            .mapNotNull { (appKey, id) -> profiles.toPortable(appKey)?.let { it to id } }
            .toMap(),
        quickChips = quickChips,
        swipeRight = exportSwipe(prefs[PrefsRepository.SWIPE_RIGHT_ACTION], profiles),
        swipeLeft = exportSwipe(prefs[PrefsRepository.SWIPE_LEFT_ACTION], profiles),
        mutedHubPackages = prefs[PrefsRepository.MUTED_HUB_PACKAGES].orEmpty().toList(),
    )
}

private fun exportSwipe(raw: String?, profiles: ProfileSerials): String? =
    when (val action = HomeSwipeAction.fromStorageValue(raw)) {
        HomeSwipeAction.Default -> null
        HomeSwipeAction.None -> SWIPE_NONE
        HomeSwipeAction.AllApps -> SWIPE_ALL_APPS
        is HomeSwipeAction.LaunchApp -> profiles.toPortable(action.appKey)?.let { SWIPE_APP_PREFIX + it.encode() }
    }

/** Favorites and folders in Home order; apps of other profiles (Private Space) are left out. */
internal fun exportHome(
    favorites: List<FavoriteApp>,
    folders: List<HomeFolder>,
    folderApps: List<FolderApp>,
    profiles: ProfileSerials,
): List<BackupHomeEntry> {
    val appsByFolder = folderApps.sortedBy { it.position }.groupBy { it.folderId }
    val ordered = favorites.map { Triple(it.position, 0, it as Any) } +
        folders.map { Triple(it.position, 1, it as Any) }
    return ordered
        .sortedWith(compareBy<Triple<Int, Int, Any>> { it.first }.thenBy { it.second })
        .mapNotNull { (_, _, item) ->
            when (item) {
                is FavoriteApp -> profiles.toPortable(item.packageName, item.userHandleString)?.let { key ->
                    BackupHomeEntry.App(BackupApp(key, item.activityClassName, item.displayName))
                }
                is HomeFolder -> BackupHomeEntry.Folder(
                    name = item.name,
                    apps = appsByFolder[item.id].orEmpty().mapNotNull { app ->
                        profiles.toPortable(app.packageName, app.userHandleString)?.let { key ->
                            BackupApp(key, app.activityClassName, app.displayName)
                        }
                    },
                )
                else -> null
            }
        }
}

internal fun exportTodos(todos: List<TodoTask>): List<BackupTodo> =
    todos.sortedBy { it.createdAt }.map {
        BackupTodo(
            text = it.text,
            isDone = it.isDone,
            scheduledAt = it.scheduledAt,
            allDay = it.allDay,
            createdAt = it.createdAt,
        )
    }

/** What this install looks like, so a restore only keeps what can work here. */
data class RestoreTarget(
    val profiles: ProfileSerials,
    /** Installed apps by `appKey`, Private Space excluded. */
    val installedApps: Map<String, AppInfo>,
    val isIconPackAvailable: (String) -> Boolean,
    val hasCustomFont: Boolean,
    val availableLanguages: Set<String>,
    val folderFallbackName: String,
)

data class RestoredFolder(
    val name: String,
    val position: Int,
    val apps: List<FolderApp>,
)

/** A validated restore, ready to be written. Nothing is written while it is being built. */
data class RestorePlan(
    val prefValues: Map<Preferences.Key<*>, Any>,
    val favorites: List<FavoriteApp>,
    val folders: List<RestoredFolder>,
    /** Null keeps the current to-do list (the file has none). */
    val todos: List<TodoTask>?,
    /** A language tag this build ships, or [io.github.bonfiglioalessio.openlauncher.util.AppLocale.SYSTEM]. */
    val language: String?,
    /** Distinct apps of the backup that are not installed here (or have no Work profile to go to). */
    val skippedApps: Int,
)

internal fun planRestore(backup: LauncherBackup, target: RestoreTarget): RestorePlan {
    val missing = HashSet<PortableAppKey>()
    fun resolve(key: PortableAppKey): AppInfo? {
        val app = target.profiles.toAppKey(key)?.let(target.installedApps::get)
        if (app == null) missing.add(key)
        return app
    }

    val s = backup.settings
    val values = LinkedHashMap<Preferences.Key<*>, Any>()
    for (spec in BackupSetting.all) {
        when (spec) {
            is BackupSetting.Flag -> s.flags[spec.name]?.let { values[spec.key] = it }
            is BackupSetting.Number -> s.numbers[spec.name]?.let { values[spec.key] = it.coerceIn(spec.range) }
            is BackupSetting.Choice -> s.choices[spec.name]?.let(spec.normalize)?.let { values[spec.key] = it }
        }
    }
    // The imported font file stays on the old install: without one here, keep the default font.
    if (values[PrefsRepository.CLOCK_FONT_PRESET] == ClockFontPreset.CUSTOM.id && !target.hasCustomFont) {
        values.remove(PrefsRepository.CLOCK_FONT_PRESET)
    }
    (values[PrefsRepository.ICON_PACK_PACKAGE] as? String)?.let { pack ->
        if (!target.isIconPackAvailable(pack)) values.remove(PrefsRepository.ICON_PACK_PACKAGE)
    }
    values[PrefsRepository.SHOW_GEMINI_BAR] =
        values[PrefsRepository.BOTTOM_BAR_MODE] == BottomBarMode.GEMINI.id

    val hidden = s.hiddenApps.mapNotNullTo(HashSet()) { key -> resolve(key)?.appKey }
    if (hidden.isNotEmpty()) values[PrefsRepository.HIDDEN_APP_KEYS] = hidden

    val labels = s.customLabels.mapNotNull { (key, label) -> resolve(key)?.let { it.appKey to label } }.toMap()
    if (labels.isNotEmpty()) values[PrefsRepository.CUSTOM_APP_LABELS] = encodeCustomAppLabels(labels)

    // An icon from a pack that is not installed here would only fall back to the default.
    val icons = s.customIcons
        .filterValues { id ->
            val override = AppIconOverride.parse(id)
            override != null && (override !is AppIconOverride.Pack || target.isIconPackAvailable(override.packPackage))
        }
        .mapNotNull { (key, id) -> resolve(key)?.let { it.appKey to id } }
        .toMap()
    if (icons.isNotEmpty()) values[PrefsRepository.CUSTOM_APP_ICONS] = encodeAppKeyValues(icons)

    s.quickChips?.let { chips ->
        val restored = chips.mapNotNull { chip ->
            if (chip.startsWith(CHIP_APP_PREFIX)) {
                PortableAppKey.decode(chip.removePrefix(CHIP_APP_PREFIX))
                    ?.let(::resolve)
                    ?.let { QuickChip.App(it.appKey).storageKey }
            } else {
                chip
            }
        }
        // Re-parse so unknown actions are dropped the same way the launcher drops them.
        values[PrefsRepository.QUICK_CHIPS_RAW] = parseQuickChips(restored.joinToString("\n"))
            .joinToString("\n") { it.storageKey }
    }

    fun restoreSwipe(raw: String?): String? = when {
        raw == null -> null
        raw.startsWith(SWIPE_APP_PREFIX) -> PortableAppKey.decode(raw.removePrefix(SWIPE_APP_PREFIX))
            ?.let(::resolve)
            ?.let { HomeSwipeAction.LaunchApp(it.appKey).toStorageValue() }
        else -> HomeSwipeAction.fromStorageValue(raw).toStorageValue()
    }
    restoreSwipe(s.swipeRight)?.let { values[PrefsRepository.SWIPE_RIGHT_ACTION] = it }
    restoreSwipe(s.swipeLeft)?.let { values[PrefsRepository.SWIPE_LEFT_ACTION] = it }

    if (s.mutedHubPackages.isNotEmpty()) {
        values[PrefsRepository.MUTED_HUB_PACKAGES] = s.mutedHubPackages.toSet()
    }

    // Home: one app appears once, in the first place the backup lists it.
    val seen = HashSet<String>()
    val favorites = ArrayList<FavoriteApp>()
    val folders = ArrayList<RestoredFolder>()
    var position = 0
    for (entry in backup.home) {
        when (entry) {
            is BackupHomeEntry.App -> {
                val app = resolve(entry.app.key) ?: continue
                if (!seen.add(app.appKey)) continue
                favorites.add(
                    FavoriteApp(
                        position = position++,
                        packageName = app.packageName,
                        activityClassName = app.activityClassName,
                        displayName = app.appLabel,
                        userHandleString = app.userSerialNumber.toString(),
                    ),
                )
            }
            is BackupHomeEntry.Folder -> {
                val apps = entry.apps.mapNotNull { backupApp ->
                    resolve(backupApp.key)?.takeIf { seen.add(it.appKey) }
                }
                folders.add(
                    RestoredFolder(
                        name = normalizeFolderName(entry.name, target.folderFallbackName),
                        position = position++,
                        apps = apps.mapIndexed { index, app ->
                            FolderApp(
                                folderId = 0L,
                                position = index,
                                packageName = app.packageName,
                                activityClassName = app.activityClassName,
                                displayName = app.appLabel,
                                userHandleString = app.userSerialNumber.toString(),
                            )
                        },
                    ),
                )
            }
        }
    }

    val todos = backup.todos?.map {
        TodoTask(
            text = it.text,
            isDone = it.isDone,
            scheduledAt = it.scheduledAt,
            allDay = it.allDay,
            createdAt = it.createdAt.takeIf { time -> time > 0L } ?: System.currentTimeMillis(),
        )
    }

    return RestorePlan(
        prefValues = values,
        favorites = favorites,
        folders = folders,
        todos = todos,
        language = backup.language?.takeIf { it in target.availableLanguages },
        skippedApps = missing.size,
    )
}
