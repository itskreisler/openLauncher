package io.github.bonfiglioalessio.openlauncher.data.backup

import androidx.datastore.preferences.core.Preferences
import io.github.bonfiglioalessio.openlauncher.data.model.WidgetCarouselHeight
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.util.BUILTIN_OUTLINE_ICON_PACK
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.ClockFontPreset
import io.github.bonfiglioalessio.openlauncher.util.ClockStyle
import io.github.bonfiglioalessio.openlauncher.util.ThemeMode
import io.github.bonfiglioalessio.openlauncher.util.WebSearchEngine

/**
 * Plain settings a backup carries, named after their DataStore keys. Settings that point at
 * apps (hidden apps, names, quick chips, gestures) are handled apart because their app keys
 * must be remapped. Widgets, the imported font file and search history are never included.
 */
sealed class BackupSetting(val name: String) {
    class Flag(val key: Preferences.Key<Boolean>) : BackupSetting(key.name)

    class Number(val key: Preferences.Key<Int>, val range: IntRange) : BackupSetting(key.name)

    /** [normalize] returns the stored id, or null for a value this build does not know. */
    class Choice(
        val key: Preferences.Key<String>,
        val normalize: (String) -> String?,
    ) : BackupSetting(key.name)

    companion object {
        val all: List<BackupSetting> = listOf(
            Flag(PrefsRepository.HIDE_STATUS_BAR),
            Flag(PrefsRepository.HIDE_NAV_BAR),
            Flag(PrefsRepository.LEFT_HAND_MODE),
            Flag(PrefsRepository.SHOW_MEDIA_WIDGET),
            Flag(PrefsRepository.SHOW_NOTIFICATION_PREVIEWS),
            Flag(PrefsRepository.DOUBLE_TAP_TO_LOCK),
            Flag(PrefsRepository.SHOW_ALPHABET_ON_HOME),
            Flag(PrefsRepository.SHOW_HOME_WIDGETS),
            Flag(PrefsRepository.SHOW_QUICK_CHIPS),
            Flag(PrefsRepository.SHOW_FAVORITE_LABELS),
            Flag(PrefsRepository.WIDGET_MONOCHROME_THEME),
            Number(PrefsRepository.TEXT_SIZE_SCALE, 85..130),
            Number(PrefsRepository.WALLPAPER_DIM_PERCENT, 0..70),
            Number(PrefsRepository.ALPHABET_RAIL_POSITION_PERCENT, 0..100),
            Choice(PrefsRepository.THEME_MODE) { id -> ThemeMode.entries.idOrNull(id) { it.id } },
            Choice(PrefsRepository.CLOCK_STYLE) { id -> ClockStyle.entries.idOrNull(id) { it.id } },
            Choice(PrefsRepository.CLOCK_FONT_PRESET) { id -> ClockFontPreset.entries.idOrNull(id) { it.id } },
            Choice(PrefsRepository.BOTTOM_BAR_MODE) { id -> BottomBarMode.entries.idOrNull(id) { it.id } },
            Choice(PrefsRepository.WEB_SEARCH_ENGINE) { id -> WebSearchEngine.entries.idOrNull(id) { it.id } },
            Choice(PrefsRepository.WIDGET_CAROUSEL_HEIGHT) { id ->
                WidgetCarouselHeight.entries.idOrNull(id) { it.id }
            },
            Choice(PrefsRepository.ICON_PACK_PACKAGE) { id ->
                id.trim().takeIf { it == BUILTIN_OUTLINE_ICON_PACK || isPlausiblePackageName(it) }
            },
        )
    }
}

private inline fun <T> List<T>.idOrNull(value: String, id: (T) -> String): String? =
    firstOrNull { id(it) == value }?.let(id)
