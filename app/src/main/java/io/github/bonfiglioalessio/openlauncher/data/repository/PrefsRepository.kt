package io.github.bonfiglioalessio.openlauncher.data.repository

import android.content.Context
import androidx.compose.runtime.Immutable
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import io.github.bonfiglioalessio.openlauncher.data.model.DEFAULT_QUICK_CHIPS
import io.github.bonfiglioalessio.openlauncher.data.model.decodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.decodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.model.encodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.encodeCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.model.sanitizeCustomAppLabel
import io.github.bonfiglioalessio.openlauncher.data.model.MAX_HOME_WIDGETS
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.model.StoredHomeWidget
import io.github.bonfiglioalessio.openlauncher.data.model.WidgetCarouselHeight
import io.github.bonfiglioalessio.openlauncher.data.model.parseQuickChips
import io.github.bonfiglioalessio.openlauncher.data.model.parseStoredHomeWidgets
import io.github.bonfiglioalessio.openlauncher.data.model.serializeQuickChips
import io.github.bonfiglioalessio.openlauncher.data.model.serializeStoredHomeWidgets
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.ClockFontPreset
import io.github.bonfiglioalessio.openlauncher.util.ClockStyle
import io.github.bonfiglioalessio.openlauncher.util.HomeSwipeAction
import io.github.bonfiglioalessio.openlauncher.util.ThemeMode
import io.github.bonfiglioalessio.openlauncher.util.WebSearchEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Immutable
data class HomePrefs(
    val hideStatusBar: Boolean = true,
    val hideNavBar: Boolean = true,
    val leftHandMode: Boolean = false,
    val textSizeScale: Float = 1f,
    val showMediaWidget: Boolean = true,
    val iconPackPackage: String? = null,
    val clockFontPreset: String = ClockFontPreset.JOSEFIN_BOLD.id,
    val clockFontCustomName: String? = null,
    val showNotificationPreviews: Boolean = true,
    val wallpaperDimPercent: Int = 0,
    val clockStyle: String = ClockStyle.OUTLINE.id,
    val showGeminiBar: Boolean = false,
    val doubleTapToLock: Boolean = false,
    val showAlphabetOnHome: Boolean = false,
    val alphabetRailPositionPercent: Int = 50,
    val bottomBarMode: String = BottomBarMode.NONE.id,
    val webSearchEngine: String = WebSearchEngine.DUCKDUCKGO.id,
    val swipeRightAction: String? = null,
    val swipeLeftAction: String? = null,
    val showHomeWidgets: Boolean = true,
    val showQuickChips: Boolean = false,
    val quickChips: List<QuickChip> = DEFAULT_QUICK_CHIPS,
    val mutedHubPackages: Set<String> = emptySet(),
    val showFavoriteLabels: Boolean = true,
    val homeWidgets: List<StoredHomeWidget> = emptyList(),
    val widgetCarouselHeight: String = WidgetCarouselHeight.MEDIUM.id,
    val widgetMonochromeTheme: Boolean = true,
)

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "openlauncher_prefs")

@Singleton
class PrefsRepository internal constructor(
    private val dataStore: DataStore<Preferences>,
) {
    @Inject
    constructor(@ApplicationContext context: Context) : this(context.dataStore)

    companion object Keys {
        val HIDE_STATUS_BAR = booleanPreferencesKey("hide_status_bar")
        val HIDE_NAV_BAR = booleanPreferencesKey("hide_nav_bar")
        val LEFT_HAND_MODE = booleanPreferencesKey("left_hand_mode")
        val TEXT_SIZE_SCALE = intPreferencesKey("text_size_scale")
        val SHOW_MEDIA_WIDGET = booleanPreferencesKey("show_media_widget")
        val ICON_PACK_PACKAGE = stringPreferencesKey("icon_pack_package")
        val CLOCK_FONT_PRESET = stringPreferencesKey("clock_font_preset")
        val CLOCK_FONT_CUSTOM_NAME = stringPreferencesKey("clock_font_custom_name")
        val SHOW_NOTIFICATION_PREVIEWS = booleanPreferencesKey("show_notification_previews")
        val WALLPAPER_DIM_PERCENT = intPreferencesKey("wallpaper_dim_percent")
        val CLOCK_STYLE = stringPreferencesKey("clock_style")
        val SHOW_GEMINI_BAR = booleanPreferencesKey("show_gemini_bar")
        val DOUBLE_TAP_TO_LOCK = booleanPreferencesKey("double_tap_to_lock")
        val SHOW_ALPHABET_ON_HOME = booleanPreferencesKey("show_alphabet_on_home")
        val ALPHABET_RAIL_POSITION_PERCENT = intPreferencesKey("alphabet_rail_position_percent")
        val BOTTOM_BAR_MODE = stringPreferencesKey("bottom_bar_mode")
        val WEB_SEARCH_ENGINE = stringPreferencesKey("web_search_engine")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SWIPE_RIGHT_ACTION = stringPreferencesKey("swipe_right_action")
        val SWIPE_LEFT_ACTION = stringPreferencesKey("swipe_left_action")
        /** `AppInfo.appKey`s (`package|userSerial`) the user hid from the drawer. */
        val HIDDEN_APP_KEYS = stringSetPreferencesKey("hidden_app_keys")
        /** Names the user gave apps, as `appKey` + separator + label entries. */
        val CUSTOM_APP_LABELS = stringSetPreferencesKey("custom_app_labels")
        /** Icons the user picked, as `appKey` + separator + `AppIconOverride.id` entries. */
        val CUSTOM_APP_ICONS = stringSetPreferencesKey("custom_app_icons")
        val SHOW_HOME_WIDGETS = booleanPreferencesKey("show_home_widgets")
        val SHOW_QUICK_CHIPS = booleanPreferencesKey("show_quick_chips")
        val QUICK_CHIPS_RAW = stringPreferencesKey("quick_chips_raw")
        val MUTED_HUB_PACKAGES = stringSetPreferencesKey("muted_hub_packages")
        val SHOW_FAVORITE_LABELS = booleanPreferencesKey("show_favorite_labels")
        val HOME_WIDGETS_RAW = stringPreferencesKey("home_widgets_raw")
        val WIDGET_CAROUSEL_HEIGHT = stringPreferencesKey("widget_carousel_height")
        val WIDGET_MONOCHROME_THEME = booleanPreferencesKey("widget_monochrome_theme")
    }

    /** Apps hidden from the drawer (A–Z, Work, recent installs); search shows them only on an exact full-name match. */
    val hiddenAppKeys: Flow<Set<String>> = dataStore.data
        .map { it[HIDDEN_APP_KEYS] ?: emptySet() }
        .distinctUntilChanged()

    /** `appKey -> name` for apps the user renamed. */
    val customAppLabels: Flow<Map<String, String>> = dataStore.data
        .map { decodeCustomAppLabels(it[CUSTOM_APP_LABELS] ?: emptySet()) }
        .distinctUntilChanged()

    /** `appKey -> AppIconOverride.id` for apps with a picked icon. */
    val customAppIcons: Flow<Map<String, String>> = dataStore.data
        .map { decodeAppKeyValues(it[CUSTOM_APP_ICONS] ?: emptySet()) }
        .distinctUntilChanged()

    val themeMode: Flow<ThemeMode> = dataStore.data
        .map { ThemeMode.fromId(it[THEME_MODE]) }
        .distinctUntilChanged()

    suspend fun setThemeMode(mode: ThemeMode) {
        dataStore.edit { it[THEME_MODE] = mode.id }
    }

    val textSizeScale: Flow<Float> = dataStore.data.map { prefs ->
        ((prefs[TEXT_SIZE_SCALE] ?: 100).coerceIn(85, 130)) / 100f
    }.distinctUntilChanged()

    val homePrefs: Flow<HomePrefs> = dataStore.data.map { p ->
        val resolvedBottomBarMode = p[BOTTOM_BAR_MODE]?.let { BottomBarMode.fromId(it).id }
            ?: if (p[SHOW_GEMINI_BAR] == true) BottomBarMode.GEMINI.id else BottomBarMode.NONE.id
        HomePrefs(
            hideStatusBar = p[HIDE_STATUS_BAR] ?: true,
            hideNavBar = p[HIDE_NAV_BAR] ?: true,
            leftHandMode = p[LEFT_HAND_MODE] ?: false,
            textSizeScale = ((p[TEXT_SIZE_SCALE] ?: 100).coerceIn(85, 130)) / 100f,
            showMediaWidget = p[SHOW_MEDIA_WIDGET] ?: true,
            iconPackPackage = p[ICON_PACK_PACKAGE]?.takeIf { it.isNotBlank() },
            clockFontPreset = p[CLOCK_FONT_PRESET] ?: ClockFontPreset.JOSEFIN_BOLD.id,
            clockFontCustomName = p[CLOCK_FONT_CUSTOM_NAME]?.takeIf { it.isNotBlank() },
            showNotificationPreviews = p[SHOW_NOTIFICATION_PREVIEWS] ?: true,
            wallpaperDimPercent = (p[WALLPAPER_DIM_PERCENT] ?: 0).coerceIn(0, 70),
            clockStyle = p[CLOCK_STYLE] ?: ClockStyle.OUTLINE.id,
            showGeminiBar = resolvedBottomBarMode == BottomBarMode.GEMINI.id,
            doubleTapToLock = p[DOUBLE_TAP_TO_LOCK] ?: false,
            showAlphabetOnHome = p[SHOW_ALPHABET_ON_HOME] ?: false,
            alphabetRailPositionPercent = (p[ALPHABET_RAIL_POSITION_PERCENT] ?: 50).coerceIn(0, 100),
            bottomBarMode = resolvedBottomBarMode,
            webSearchEngine = WebSearchEngine.fromId(p[WEB_SEARCH_ENGINE]).id,
            swipeRightAction = HomeSwipeAction.fromStorageValue(p[SWIPE_RIGHT_ACTION]).toStorageValue(),
            swipeLeftAction = HomeSwipeAction.fromStorageValue(p[SWIPE_LEFT_ACTION]).toStorageValue(),
            showHomeWidgets = p[SHOW_HOME_WIDGETS] ?: true,
            showQuickChips = p[SHOW_QUICK_CHIPS] ?: false,
            quickChips = parseQuickChips(p[QUICK_CHIPS_RAW]),
            mutedHubPackages = p[MUTED_HUB_PACKAGES] ?: emptySet(),
            showFavoriteLabels = p[SHOW_FAVORITE_LABELS] ?: true,
            homeWidgets = parseStoredHomeWidgets(p[HOME_WIDGETS_RAW]),
            widgetCarouselHeight = WidgetCarouselHeight.fromId(p[WIDGET_CAROUSEL_HEIGHT]).id,
            widgetMonochromeTheme = p[WIDGET_MONOCHROME_THEME] ?: true,
        )
    }.distinctUntilChanged()

    suspend fun setHideStatusBar(hide: Boolean) {
        dataStore.edit { it[HIDE_STATUS_BAR] = hide }
    }

    suspend fun setHideNavBar(hide: Boolean) {
        dataStore.edit { it[HIDE_NAV_BAR] = hide }
    }

    suspend fun setLeftHandMode(enabled: Boolean) {
        dataStore.edit { it[LEFT_HAND_MODE] = enabled }
    }

    suspend fun setTextSizeScale(scalePercent: Int) {
        dataStore.edit { it[TEXT_SIZE_SCALE] = scalePercent.coerceIn(85, 130) }
    }

    suspend fun setShowMediaWidget(show: Boolean) {
        dataStore.edit { it[SHOW_MEDIA_WIDGET] = show }
    }

    suspend fun setIconPackPackage(packageName: String?) {
        dataStore.edit { prefs ->
            val trimmed = packageName?.trim().orEmpty()
            if (trimmed.isEmpty()) {
                prefs.remove(ICON_PACK_PACKAGE)
            } else {
                prefs[ICON_PACK_PACKAGE] = trimmed
            }
        }
    }

    suspend fun setClockFont(presetId: String, customName: String? = null) {
        dataStore.edit { prefs ->
            prefs[CLOCK_FONT_PRESET] = presetId
            val trimmedCustom = customName?.trim().orEmpty()
            if (trimmedCustom.isNotEmpty()) {
                prefs[CLOCK_FONT_CUSTOM_NAME] = trimmedCustom
            } else if (presetId != ClockFontPreset.CUSTOM.id) {
                // Preserve existing custom font display name unless switching away only leaves it untouched
            }
        }
    }

    suspend fun setShowNotificationPreviews(show: Boolean) {
        dataStore.edit { it[SHOW_NOTIFICATION_PREVIEWS] = show }
    }

    suspend fun setWallpaperDimPercent(percent: Int) {
        dataStore.edit { it[WALLPAPER_DIM_PERCENT] = percent.coerceIn(0, 70) }
    }

    suspend fun setClockStyle(styleId: String) {
        dataStore.edit { it[CLOCK_STYLE] = ClockStyle.fromId(styleId).id }
    }

    suspend fun setShowGeminiBar(show: Boolean) {
        dataStore.edit {
            it[SHOW_GEMINI_BAR] = show
            it[BOTTOM_BAR_MODE] = if (show) BottomBarMode.GEMINI.id else BottomBarMode.NONE.id
        }
    }

    suspend fun setDoubleTapToLock(enabled: Boolean) {
        dataStore.edit { it[DOUBLE_TAP_TO_LOCK] = enabled }
    }

    suspend fun setShowAlphabetOnHome(show: Boolean) {
        dataStore.edit { it[SHOW_ALPHABET_ON_HOME] = show }
    }

    suspend fun setAlphabetRailPositionPercent(percent: Int) {
        dataStore.edit { it[ALPHABET_RAIL_POSITION_PERCENT] = percent.coerceIn(0, 100) }
    }

    suspend fun setBottomBarMode(modeId: String) {
        val resolved = BottomBarMode.fromId(modeId)
        dataStore.edit {
            it[BOTTOM_BAR_MODE] = resolved.id
            it[SHOW_GEMINI_BAR] = resolved == BottomBarMode.GEMINI
        }
    }

    suspend fun setWebSearchEngine(engineId: String) {
        dataStore.edit { it[WEB_SEARCH_ENGINE] = WebSearchEngine.fromId(engineId).id }
    }

    suspend fun setSwipeRightAction(action: HomeSwipeAction) {
        setSwipeAction(SWIPE_RIGHT_ACTION, action)
    }

    suspend fun setSwipeLeftAction(action: HomeSwipeAction) {
        setSwipeAction(SWIPE_LEFT_ACTION, action)
    }

    private suspend fun setSwipeAction(
        key: Preferences.Key<String>,
        action: HomeSwipeAction,
    ) {
        dataStore.edit { prefs ->
            val value = action.toStorageValue()
            if (value == null) {
                prefs.remove(key)
            } else {
                prefs[key] = value
            }
        }
    }

    suspend fun setAppHidden(appKey: String, hidden: Boolean) {
        if (appKey.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[HIDDEN_APP_KEYS] ?: emptySet()
            val updated = if (hidden) current + appKey else current - appKey
            if (updated.isEmpty()) {
                prefs.remove(HIDDEN_APP_KEYS)
            } else {
                prefs[HIDDEN_APP_KEYS] = updated
            }
        }
    }

    /** Saves [label] as the name of [appKey]; a blank label restores the system name. */
    suspend fun setCustomAppLabel(appKey: String, label: String?) {
        if (appKey.isBlank()) return
        val clean = label?.let(::sanitizeCustomAppLabel).orEmpty()
        dataStore.edit { prefs ->
            val current = decodeCustomAppLabels(prefs[CUSTOM_APP_LABELS] ?: emptySet())
            val updated = if (clean.isEmpty()) current - appKey else current + (appKey to clean)
            if (updated.isEmpty()) {
                prefs.remove(CUSTOM_APP_LABELS)
            } else {
                prefs[CUSTOM_APP_LABELS] = encodeCustomAppLabels(updated)
            }
        }
    }

    /** Saves the icon picked for [appKey]; null goes back to the icon pack default. */
    suspend fun setCustomAppIcon(appKey: String, overrideId: String?) {
        if (appKey.isBlank()) return
        dataStore.edit { prefs ->
            val current = decodeAppKeyValues(prefs[CUSTOM_APP_ICONS] ?: emptySet())
            val updated = if (overrideId.isNullOrBlank()) current - appKey else current + (appKey to overrideId)
            if (updated.isEmpty()) {
                prefs.remove(CUSTOM_APP_ICONS)
            } else {
                prefs[CUSTOM_APP_ICONS] = encodeAppKeyValues(updated)
            }
        }
    }

    suspend fun setShowHomeWidgets(show: Boolean) {
        dataStore.edit { it[SHOW_HOME_WIDGETS] = show }
    }

    suspend fun setShowQuickChips(show: Boolean) {
        dataStore.edit { it[SHOW_QUICK_CHIPS] = show }
    }

    suspend fun setQuickChips(chips: List<QuickChip>) {
        dataStore.edit { it[QUICK_CHIPS_RAW] = serializeQuickChips(chips) }
    }

    suspend fun setHubPackageMuted(packageName: String, muted: Boolean) {
        if (packageName.isBlank()) return
        dataStore.edit { prefs ->
            val current = prefs[MUTED_HUB_PACKAGES] ?: emptySet()
            val updated = if (muted) current + packageName else current - packageName
            if (updated.isEmpty()) {
                prefs.remove(MUTED_HUB_PACKAGES)
            } else {
                prefs[MUTED_HUB_PACKAGES] = updated
            }
        }
    }

    suspend fun setShowFavoriteLabels(show: Boolean) {
        dataStore.edit { it[SHOW_FAVORITE_LABELS] = show }
    }

    suspend fun setHomeWidgets(widgets: List<StoredHomeWidget>) {
        dataStore.edit { prefs ->
            val serialized = serializeStoredHomeWidgets(widgets)
            if (serialized.isEmpty()) {
                prefs.remove(HOME_WIDGETS_RAW)
            } else {
                prefs[HOME_WIDGETS_RAW] = serialized
            }
        }
    }

    suspend fun addHomeWidget(widget: StoredHomeWidget) {
        if (widget.appWidgetId <= 0 || widget.packageName.isBlank()) return
        dataStore.edit { prefs ->
            val current = parseStoredHomeWidgets(prefs[HOME_WIDGETS_RAW])
            if (current.any { it.appWidgetId == widget.appWidgetId } || current.size >= MAX_HOME_WIDGETS) {
                return@edit
            }
            prefs[HOME_WIDGETS_RAW] = serializeStoredHomeWidgets(current + widget)
        }
    }

    suspend fun removeHomeWidget(appWidgetId: Int) {
        dataStore.edit { prefs ->
            val updated = parseStoredHomeWidgets(prefs[HOME_WIDGETS_RAW])
                .filterNot { it.appWidgetId == appWidgetId }
            val serialized = serializeStoredHomeWidgets(updated)
            if (serialized.isEmpty()) {
                prefs.remove(HOME_WIDGETS_RAW)
            } else {
                prefs[HOME_WIDGETS_RAW] = serialized
            }
        }
    }

    suspend fun setWidgetCarouselHeight(heightId: String) {
        dataStore.edit { it[WIDGET_CAROUSEL_HEIGHT] = WidgetCarouselHeight.fromId(heightId).id }
    }

    suspend fun setWidgetMonochromeTheme(enabled: Boolean) {
        dataStore.edit { it[WIDGET_MONOCHROME_THEME] = enabled }
    }

    /** The stored values as they are now, for a backup. */
    suspend fun snapshot(): Preferences = dataStore.data.first()

    /**
     * Restores a backup in one edit: every key in [ownedKeys] is cleared, then [values] are written,
     * so settings the backup does not set go back to their defaults.
     */
    suspend fun replaceValues(
        ownedKeys: Collection<Preferences.Key<*>>,
        values: Map<Preferences.Key<*>, Any>,
    ) {
        dataStore.edit { prefs ->
            ownedKeys.forEach { prefs -= it }
            values.forEach { (key, value) ->
                @Suppress("UNCHECKED_CAST")
                prefs[key as Preferences.Key<Any>] = value
            }
        }
    }
}
