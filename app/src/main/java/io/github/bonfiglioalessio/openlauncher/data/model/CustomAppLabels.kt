package io.github.bonfiglioalessio.openlauncher.data.model

/** Longest name the user can give an app, so rows and folder previews stay readable. */
const val MAX_CUSTOM_APP_LABEL_LENGTH = 40

/** Separates the app key from the label in a stored entry; it never appears in a label. */
private const val ENTRY_SEPARATOR = '\u001F'

private val CONTROL_CHARS_REGEX = Regex("\\p{Cntrl}+")

/** Cleans a typed name: no control characters or line breaks, trimmed, capped in length. */
fun sanitizeCustomAppLabel(raw: String): String =
    CONTROL_CHARS_REGEX.replace(raw, " ").trim().take(MAX_CUSTOM_APP_LABEL_LENGTH).trim()

/** Stores `appKey -> value` as a string set, the format DataStore keeps natively. */
fun encodeAppKeyValues(values: Map<String, String>): Set<String> =
    values.mapNotNullTo(HashSet(values.size)) { (key, value) ->
        if (key.isBlank() || value.isBlank()) null else "$key$ENTRY_SEPARATOR$value"
    }

fun decodeAppKeyValues(entries: Set<String>): Map<String, String> {
    if (entries.isEmpty()) return emptyMap()
    val result = HashMap<String, String>(entries.size)
    for (entry in entries) {
        val split = entry.indexOf(ENTRY_SEPARATOR)
        if (split <= 0) continue
        val value = entry.substring(split + 1)
        if (value.isNotBlank()) result[entry.substring(0, split)] = value
    }
    return result
}

/** Stores `appKey -> label`, cleaning each label first. */
fun encodeCustomAppLabels(labels: Map<String, String>): Set<String> =
    encodeAppKeyValues(labels.mapValues { (_, label) -> sanitizeCustomAppLabel(label) })

fun decodeCustomAppLabels(entries: Set<String>): Map<String, String> = decodeAppKeyValues(entries)

/** The same app shown under [label]: search, A–Z section and sorting all follow the new name. */
fun AppInfo.withCustomLabel(label: String): AppInfo = copy(
    appLabel = label,
    normalizedLabel = normalizeAppLabel(label),
    sectionChar = computeSectionChar(label),
    systemLabel = systemLabel,
)

/**
 * Applies the user's names to [apps] and re-sorts them by the visible label. Returns [apps]
 * itself when nothing changes. Private Space apps are never renamed: their names are not persisted.
 */
fun applyCustomAppLabels(apps: List<AppInfo>, labels: Map<String, String>): List<AppInfo> {
    if (labels.isEmpty() || apps.isEmpty()) return apps
    var changed = false
    val renamed = apps.map { app ->
        val label = labels[app.appKey]
        if (label == null || app.isPrivateSpace || label == app.appLabel) {
            app
        } else {
            changed = true
            app.withCustomLabel(label)
        }
    }
    return if (changed) renamed.sorted() else apps
}

/**
 * Attaches the icon the user picked to each app (`appKey -> AppIconOverride.id`). Order is
 * unchanged. Private Space apps keep the default icon: nothing about them is persisted.
 */
fun applyCustomAppIcons(apps: List<AppInfo>, icons: Map<String, String>): List<AppInfo> {
    if (icons.isEmpty() || apps.isEmpty()) return apps
    var changed = false
    val updated = apps.map { app ->
        val id = icons[app.appKey]
        if (id == null || app.isPrivateSpace || id == app.iconOverrideId) {
            app
        } else {
            changed = true
            app.copy(iconOverrideId = id)
        }
    }
    return if (changed) updated else apps
}
