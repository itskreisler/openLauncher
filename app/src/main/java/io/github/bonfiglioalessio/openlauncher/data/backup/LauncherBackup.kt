package io.github.bonfiglioalessio.openlauncher.data.backup

import io.github.bonfiglioalessio.openlauncher.data.model.MAX_CUSTOM_APP_LABEL_LENGTH
import io.github.bonfiglioalessio.openlauncher.data.model.MAX_FOLDER_NAME_LENGTH
import io.github.bonfiglioalessio.openlauncher.data.model.sanitizeCustomAppLabel
import io.github.bonfiglioalessio.openlauncher.util.AppIconOverride
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Marks a file as an OpenLauncher backup, so another app's JSON is refused on import. */
const val BACKUP_FORMAT = "openlauncher-backup"

/** Bump when the file layout changes in a way older builds cannot read. */
const val BACKUP_VERSION = 1

/** Larger files are refused before parsing: a real backup is a few kilobytes. */
const val MAX_BACKUP_BYTES = 1_000_000

internal const val MAX_BACKUP_HOME_ENTRIES = 500
internal const val MAX_BACKUP_TODOS = 2_000
internal const val MAX_BACKUP_TODO_TEXT = 2_000

/**
 * An app reference that survives a reinstall or a new phone: the profile is stored as
 * [BackupProfile] instead of the user serial number, which Android assigns per install.
 */
data class PortableAppKey(
    val packageName: String,
    val profile: BackupProfile,
) {
    fun encode(): String = "$packageName|${profile.id}"

    companion object {
        fun decode(raw: String): PortableAppKey? {
            val split = raw.lastIndexOf('|')
            if (split <= 0) return null
            val pkg = raw.substring(0, split).trim()
            val profile = BackupProfile.fromId(raw.substring(split + 1).trim()) ?: return null
            return if (isPlausiblePackageName(pkg)) PortableAppKey(pkg, profile) else null
        }
    }
}

/** Private Space apps are never persisted, so a backup only knows these two profiles. */
enum class BackupProfile(val id: String) {
    PERSONAL("personal"),
    WORK("work");

    companion object {
        fun fromId(id: String?): BackupProfile? = entries.firstOrNull { it.id == id }
    }
}

data class BackupApp(
    val key: PortableAppKey,
    val activityClassName: String?,
    val name: String,
)

sealed interface BackupHomeEntry {
    data class App(val app: BackupApp) : BackupHomeEntry
    data class Folder(val name: String, val apps: List<BackupApp>) : BackupHomeEntry
}

data class BackupTodo(
    val text: String,
    val isDone: Boolean,
    val scheduledAt: Long?,
    val allDay: Boolean,
    val createdAt: Long,
)

/**
 * The launcher setup as it is written to disk. [settings] holds already-typed values keyed by
 * [BackupSetting.name]; app references inside them use [PortableAppKey] strings.
 * A null [todos] means the file has no to-do list, so import keeps the current one.
 */
data class LauncherBackup(
    val appVersion: String?,
    val language: String?,
    val settings: BackupSettingValues,
    val home: List<BackupHomeEntry>,
    val todos: List<BackupTodo>?,
)

/** Settings read from or written to a backup, already in their portable form. */
data class BackupSettingValues(
    val flags: Map<String, Boolean> = emptyMap(),
    val numbers: Map<String, Int> = emptyMap(),
    val choices: Map<String, String> = emptyMap(),
    val hiddenApps: List<PortableAppKey> = emptyList(),
    val customLabels: Map<PortableAppKey, String> = emptyMap(),
    /** `AppIconOverride.id`s picked for apps. */
    val customIcons: Map<PortableAppKey, String> = emptyMap(),
    /** Storage keys (`action:<id>` or `app:<portable key>`); null keeps the default chips. */
    val quickChips: List<String>? = null,
    val swipeRight: String? = null,
    val swipeLeft: String? = null,
    val mutedHubPackages: List<String> = emptyList(),
)

sealed interface BackupDecodeResult {
    data class Success(val backup: LauncherBackup) : BackupDecodeResult
    data object NotABackup : BackupDecodeResult
    data object NewerVersion : BackupDecodeResult
}

private val PACKAGE_NAME_REGEX = Regex("^[A-Za-z0-9_]+(\\.[A-Za-z0-9_]+)+$")

internal fun isPlausiblePackageName(value: String): Boolean =
    value.length <= 255 && PACKAGE_NAME_REGEX.matches(value)

private const val FIELD_FORMAT = "format"
private const val FIELD_VERSION = "version"
private const val FIELD_APP_VERSION = "appVersion"
private const val FIELD_LANGUAGE = "language"
private const val FIELD_SETTINGS = "settings"
private const val FIELD_HOME = "home"
private const val FIELD_TODOS = "todos"

private const val SETTING_HIDDEN_APPS = "hidden_apps"
private const val SETTING_CUSTOM_LABELS = "custom_app_labels"
private const val SETTING_CUSTOM_ICONS = "custom_app_icons"
private const val SETTING_QUICK_CHIPS = "quick_chips"
private const val SETTING_SWIPE_RIGHT = "swipe_right_action"
private const val SETTING_SWIPE_LEFT = "swipe_left_action"
private const val SETTING_MUTED_HUB = "muted_hub_packages"

fun encodeLauncherBackup(backup: LauncherBackup): String {
    val root = JSONObject()
    root.put(FIELD_FORMAT, BACKUP_FORMAT)
    root.put(FIELD_VERSION, BACKUP_VERSION)
    backup.appVersion?.let { root.put(FIELD_APP_VERSION, it) }
    backup.language?.let { root.put(FIELD_LANGUAGE, it) }

    val s = backup.settings
    val settings = JSONObject()
    s.flags.toSortedMap().forEach { (name, value) -> settings.put(name, value) }
    s.numbers.toSortedMap().forEach { (name, value) -> settings.put(name, value) }
    s.choices.toSortedMap().forEach { (name, value) -> settings.put(name, value) }
    if (s.hiddenApps.isNotEmpty()) {
        settings.put(SETTING_HIDDEN_APPS, JSONArray(s.hiddenApps.map { it.encode() }.sorted()))
    }
    if (s.customLabels.isNotEmpty()) {
        val labels = JSONObject()
        s.customLabels.entries
            .sortedBy { it.key.encode() }
            .forEach { (key, label) -> labels.put(key.encode(), label) }
        settings.put(SETTING_CUSTOM_LABELS, labels)
    }
    if (s.customIcons.isNotEmpty()) {
        val icons = JSONObject()
        s.customIcons.entries
            .sortedBy { it.key.encode() }
            .forEach { (key, id) -> icons.put(key.encode(), id) }
        settings.put(SETTING_CUSTOM_ICONS, icons)
    }
    s.quickChips?.let { settings.put(SETTING_QUICK_CHIPS, JSONArray(it)) }
    s.swipeRight?.let { settings.put(SETTING_SWIPE_RIGHT, it) }
    s.swipeLeft?.let { settings.put(SETTING_SWIPE_LEFT, it) }
    if (s.mutedHubPackages.isNotEmpty()) {
        settings.put(SETTING_MUTED_HUB, JSONArray(s.mutedHubPackages.sorted()))
    }
    root.put(FIELD_SETTINGS, settings)

    val home = JSONArray()
    for (entry in backup.home) {
        when (entry) {
            is BackupHomeEntry.App -> home.put(appToJson(entry.app, type = "app"))
            is BackupHomeEntry.Folder -> home.put(
                JSONObject()
                    .put("type", "folder")
                    .put("name", entry.name)
                    .put("apps", JSONArray(entry.apps.map { appToJson(it) })),
            )
        }
    }
    root.put(FIELD_HOME, home)

    backup.todos?.let { todos ->
        val array = JSONArray()
        for (todo in todos) {
            val item = JSONObject()
                .put("text", todo.text)
                .put("done", todo.isDone)
                .put("allDay", todo.allDay)
                .put("createdAt", todo.createdAt)
            todo.scheduledAt?.let { item.put("scheduledAt", it) }
            array.put(item)
        }
        root.put(FIELD_TODOS, array)
    }
    return root.toString(2)
}

private fun appToJson(app: BackupApp, type: String? = null): JSONObject {
    val json = JSONObject()
    type?.let { json.put("type", it) }
    json.put("package", app.key.packageName)
        .put("profile", app.key.profile.id)
        .put("name", app.name)
    app.activityClassName?.let { json.put("activity", it) }
    return json
}

/**
 * Parses a backup file. Values of the wrong type, unknown settings and broken entries are
 * dropped one by one, so a hand-edited file restores whatever is still valid in it.
 */
fun decodeLauncherBackup(text: String): BackupDecodeResult {
    val root = try {
        JSONObject(text)
    } catch (_: JSONException) {
        return BackupDecodeResult.NotABackup
    }
    if (root.optString(FIELD_FORMAT) != BACKUP_FORMAT) return BackupDecodeResult.NotABackup
    val version = root.optInt(FIELD_VERSION, -1)
    if (version < 1) return BackupDecodeResult.NotABackup
    if (version > BACKUP_VERSION) return BackupDecodeResult.NewerVersion

    val settingsJson = root.optJSONObject(FIELD_SETTINGS) ?: JSONObject()
    return BackupDecodeResult.Success(
        LauncherBackup(
            appVersion = root.optStringOrNull(FIELD_APP_VERSION),
            language = root.optStringOrNull(FIELD_LANGUAGE),
            settings = decodeSettings(settingsJson),
            home = decodeHome(root.optJSONArray(FIELD_HOME)),
            todos = root.optJSONArray(FIELD_TODOS)?.let(::decodeTodos),
        ),
    )
}

private fun decodeSettings(json: JSONObject): BackupSettingValues {
    val flags = HashMap<String, Boolean>()
    val numbers = HashMap<String, Int>()
    val choices = HashMap<String, String>()
    for (spec in BackupSetting.all) {
        if (!json.has(spec.name)) continue
        when (spec) {
            is BackupSetting.Flag -> (json.opt(spec.name) as? Boolean)?.let { flags[spec.name] = it }
            is BackupSetting.Number -> (json.opt(spec.name) as? Number)?.let {
                numbers[spec.name] = it.toInt().coerceIn(spec.range)
            }
            is BackupSetting.Choice -> (json.opt(spec.name) as? String)
                ?.let(spec.normalize)
                ?.let { choices[spec.name] = it }
        }
    }

    val hidden = json.optJSONArray(SETTING_HIDDEN_APPS)
        ?.strings()
        ?.mapNotNull(PortableAppKey::decode)
        ?.distinct()
        .orEmpty()

    val labels = HashMap<PortableAppKey, String>()
    json.optJSONObject(SETTING_CUSTOM_LABELS)?.let { obj ->
        for (rawKey in obj.keys()) {
            val key = PortableAppKey.decode(rawKey) ?: continue
            val label = (obj.opt(rawKey) as? String)
                ?.take(MAX_CUSTOM_APP_LABEL_LENGTH * 4)
                ?.let(::sanitizeCustomAppLabel)
                .orEmpty()
            if (label.isNotEmpty()) labels[key] = label
        }
    }

    val icons = HashMap<PortableAppKey, String>()
    json.optJSONObject(SETTING_CUSTOM_ICONS)?.let { obj ->
        for (rawKey in obj.keys()) {
            val key = PortableAppKey.decode(rawKey) ?: continue
            val id = (obj.opt(rawKey) as? String)?.takeIf { it.length <= 512 } ?: continue
            if (AppIconOverride.parse(id) != null) icons[key] = id
        }
    }

    val chips = json.optJSONArray(SETTING_QUICK_CHIPS)?.strings()?.filter(::isValidChipKey)

    return BackupSettingValues(
        flags = flags,
        numbers = numbers,
        choices = choices,
        hiddenApps = hidden,
        customLabels = labels,
        customIcons = icons,
        quickChips = chips,
        swipeRight = json.optStringOrNull(SETTING_SWIPE_RIGHT)?.takeIf(::isValidSwipeValue),
        swipeLeft = json.optStringOrNull(SETTING_SWIPE_LEFT)?.takeIf(::isValidSwipeValue),
        mutedHubPackages = json.optJSONArray(SETTING_MUTED_HUB)
            ?.strings()
            ?.filter(::isPlausiblePackageName)
            ?.distinct()
            .orEmpty(),
    )
}

internal const val CHIP_ACTION_PREFIX = "action:"
internal const val CHIP_APP_PREFIX = "app:"
internal const val SWIPE_NONE = "none"
internal const val SWIPE_ALL_APPS = "all_apps"
internal const val SWIPE_APP_PREFIX = "app:"

private fun isValidChipKey(value: String): Boolean = when {
    value.startsWith(CHIP_ACTION_PREFIX) -> value.length > CHIP_ACTION_PREFIX.length
    value.startsWith(CHIP_APP_PREFIX) -> PortableAppKey.decode(value.removePrefix(CHIP_APP_PREFIX)) != null
    else -> false
}

private fun isValidSwipeValue(value: String): Boolean = when {
    value == SWIPE_NONE || value == SWIPE_ALL_APPS -> true
    value.startsWith(SWIPE_APP_PREFIX) -> PortableAppKey.decode(value.removePrefix(SWIPE_APP_PREFIX)) != null
    else -> false
}

private fun decodeHome(array: JSONArray?): List<BackupHomeEntry> {
    if (array == null) return emptyList()
    val result = ArrayList<BackupHomeEntry>()
    for (i in 0 until minOf(array.length(), MAX_BACKUP_HOME_ENTRIES)) {
        val item = array.optJSONObject(i) ?: continue
        when (item.optString("type")) {
            "app" -> decodeApp(item)?.let { result.add(BackupHomeEntry.App(it)) }
            "folder" -> {
                val name = item.optStringOrNull("name")?.take(MAX_FOLDER_NAME_LENGTH * 4).orEmpty()
                val apps = item.optJSONArray("apps")?.let { appsJson ->
                    (0 until minOf(appsJson.length(), MAX_BACKUP_HOME_ENTRIES))
                        .mapNotNull { idx -> appsJson.optJSONObject(idx)?.let(::decodeApp) }
                }.orEmpty()
                result.add(BackupHomeEntry.Folder(name = name, apps = apps))
            }
        }
    }
    return result
}

private fun decodeApp(json: JSONObject): BackupApp? {
    val pkg = json.optStringOrNull("package")?.trim() ?: return null
    if (!isPlausiblePackageName(pkg)) return null
    val profile = BackupProfile.fromId(json.optStringOrNull("profile") ?: BackupProfile.PERSONAL.id)
        ?: return null
    return BackupApp(
        key = PortableAppKey(pkg, profile),
        activityClassName = json.optStringOrNull("activity")?.trim()?.takeIf { it.isNotEmpty() && it.length <= 255 },
        name = json.optStringOrNull("name")?.take(200).orEmpty(),
    )
}

private fun decodeTodos(array: JSONArray): List<BackupTodo> {
    val result = ArrayList<BackupTodo>()
    for (i in 0 until minOf(array.length(), MAX_BACKUP_TODOS)) {
        val item = array.optJSONObject(i) ?: continue
        val text = item.optStringOrNull("text")?.trim()?.take(MAX_BACKUP_TODO_TEXT).orEmpty()
        if (text.isEmpty()) continue
        result.add(
            BackupTodo(
                text = text,
                isDone = item.opt("done") as? Boolean ?: false,
                scheduledAt = (item.opt("scheduledAt") as? Number)?.toLong()?.takeIf { it > 0L },
                allDay = item.opt("allDay") as? Boolean ?: false,
                createdAt = (item.opt("createdAt") as? Number)?.toLong()?.takeIf { it > 0L } ?: 0L,
            ),
        )
    }
    return result
}

private fun JSONObject.optStringOrNull(name: String): String? = opt(name) as? String

private fun JSONArray.strings(): List<String> =
    (0 until length()).mapNotNull { opt(it) as? String }
