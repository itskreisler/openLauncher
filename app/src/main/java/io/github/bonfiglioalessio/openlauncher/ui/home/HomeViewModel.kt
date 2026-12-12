package io.github.bonfiglioalessio.openlauncher.ui.home

import android.appwidget.AppWidgetProviderInfo
import android.content.Context
import android.content.IntentSender
import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import io.github.bonfiglioalessio.openlauncher.data.calendar.CalendarEvent
import io.github.bonfiglioalessio.openlauncher.data.calendar.CalendarRepository
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.db.SearchHistoryDao
import io.github.bonfiglioalessio.openlauncher.data.db.TodoTaskDao
import io.github.bonfiglioalessio.openlauncher.data.media.MediaPlaybackMonitor
import io.github.bonfiglioalessio.openlauncher.data.media.MediaPlaybackState
import io.github.bonfiglioalessio.openlauncher.data.model.AppIndex
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.FolderApp
import io.github.bonfiglioalessio.openlauncher.data.model.HomeEntry
import io.github.bonfiglioalessio.openlauncher.data.model.HomeFolder
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.model.RailEntry
import io.github.bonfiglioalessio.openlauncher.data.model.StoredHomeWidget
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.model.buildAppIndex
import io.github.bonfiglioalessio.openlauncher.data.model.buildHomeEntries
import io.github.bonfiglioalessio.openlauncher.data.model.normalizeAppLabel
import io.github.bonfiglioalessio.openlauncher.data.model.reconcileStoredWidgets
import io.github.bonfiglioalessio.openlauncher.data.model.scoreAppSearchMatch
import io.github.bonfiglioalessio.openlauncher.data.notification.AppNotificationPreview
import io.github.bonfiglioalessio.openlauncher.data.notification.HubNotificationItem
import io.github.bonfiglioalessio.openlauncher.data.notification.NotificationPreviewStore
import io.github.bonfiglioalessio.openlauncher.data.repository.AppRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomeFolderRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomePrefs
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.data.model.applyCustomAppIcons
import io.github.bonfiglioalessio.openlauncher.data.model.applyCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.util.AppIconOverride
import io.github.bonfiglioalessio.openlauncher.data.model.sanitizeCustomAppLabel
import io.github.bonfiglioalessio.openlauncher.data.widget.HomeWidgetHostManager
import io.github.bonfiglioalessio.openlauncher.data.widget.WidgetProviderItem
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

sealed interface HomeUiMode {
    data object Home : HomeUiMode
    data class AlphabetScrubbing(val entry: RailEntry) : HomeUiMode
    data class AlphabetBrowse(
        val targetSection: Char? = null,
        val scrollToWorkSection: Boolean = false,
        val scrollToPrivateSection: Boolean = false,
        val scrollToLauncherFooter: Boolean = false,
    ) : HomeUiMode
    data object RecentInstalls : HomeUiMode
    data object Search : HomeUiMode
    data object Timeline : HomeUiMode
    data object NotificationHub : HomeUiMode
}

@Immutable
sealed interface ResolvedQuickChip {
    val chip: QuickChip

    @Immutable
    data class Action(override val chip: QuickChip.Action) : ResolvedQuickChip

    @Immutable
    data class App(override val chip: QuickChip.App, val app: AppInfo) : ResolvedQuickChip
}

@Immutable
data class SearchSuggestion(
    val app: AppInfo,
    val isLastResult: Boolean,
)

@Immutable
data class ResolvedHomeWidget(
    val stored: StoredHomeWidget,
    val info: AppWidgetProviderInfo,
    val isReconfigurable: Boolean,
)

@HiltViewModel
class HomeViewModel internal constructor(
    private val appRepository: AppRepository,
    private val favoriteDao: FavoriteDao,
    private val searchHistoryDao: SearchHistoryDao,
    private val todoTaskDao: TodoTaskDao,
    private val calendarRepository: CalendarRepository,
    private val prefsRepository: PrefsRepository,
    private val mediaPlaybackMonitor: MediaPlaybackMonitor,
    private val ioDispatcher: CoroutineDispatcher,
    defaultDispatcher: CoroutineDispatcher,
    val widgetHostManager: HomeWidgetHostManager? = null,
    private val folderRepository: HomeFolderRepository? = null,
    private val folderDao: FolderDao? = null,
) : ViewModel() {

    @Inject
    constructor(
        appRepository: AppRepository,
        favoriteDao: FavoriteDao,
        searchHistoryDao: SearchHistoryDao,
        todoTaskDao: TodoTaskDao,
        calendarRepository: CalendarRepository,
        prefsRepository: PrefsRepository,
        mediaPlaybackMonitor: MediaPlaybackMonitor,
        widgetHostManager: HomeWidgetHostManager,
        folderRepository: HomeFolderRepository,
        folderDao: FolderDao,
    ) : this(
        appRepository = appRepository,
        favoriteDao = favoriteDao,
        searchHistoryDao = searchHistoryDao,
        todoTaskDao = todoTaskDao,
        calendarRepository = calendarRepository,
        prefsRepository = prefsRepository,
        mediaPlaybackMonitor = mediaPlaybackMonitor,
        ioDispatcher = Dispatchers.IO,
        defaultDispatcher = Dispatchers.Default,
        widgetHostManager = widgetHostManager,
        folderRepository = folderRepository,
        folderDao = folderDao,
    )

    private val _uiMode = MutableStateFlow<HomeUiMode>(HomeUiMode.Home)
    val uiMode: StateFlow<HomeUiMode> = _uiMode.asStateFlow()

    private val _searchQuery = MutableStateFlow("")
    val searchQuery: StateFlow<String> = _searchQuery.asStateFlow()

    /**
     * App keys hidden by the user (Private Space apps are never included): out of the drawer and
     * search suggestions, and searchable only by their exact full name.
     */
    val hiddenAppKeys: StateFlow<Set<String>> = prefsRepository.hiddenAppKeys
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    /** Names the user gave apps (`appKey -> label`). */
    val customAppLabels: StateFlow<Map<String, String>> = prefsRepository.customAppLabels
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /** Icons the user picked (`appKey -> AppIconOverride.id`). */
    val customAppIcons: StateFlow<Map<String, String>> = prefsRepository.customAppIcons
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    /**
     * Installed apps under the names and icons the user picked. Everything shown on Home (A–Z,
     * favorites, folders, search, quick chips) reads this instead of [AppRepository.appList].
     */
    private val labeledApps: StateFlow<List<AppInfo>> = combine(
        appRepository.appList,
        customAppLabels,
        customAppIcons,
    ) { apps, labels, icons -> applyCustomAppIcons(applyCustomAppLabels(apps, labels), icons) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Synchronous view of [labeledApps], always in step with the repository. */
    private fun currentApps(): List<AppInfo> = applyCustomAppIcons(
        applyCustomAppLabels(appRepository.appList.value, customAppLabels.value),
        customAppIcons.value,
    )

    val appIndex: StateFlow<AppIndex> = combine(
        labeledApps,
        appRepository.privateSpaceState,
        hiddenAppKeys,
    ) { apps, privateSpace, hidden -> buildAppIndex(apps, privateSpace, hidden) }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppIndex())

    val favorites: StateFlow<List<FavoriteApp>> = favoriteDao.getAllFavorites()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val resolvedFavorites: StateFlow<List<AppInfo>> = combine(
        favorites,
        labeledApps,
    ) { favs, apps ->
        if (favs.isEmpty() || apps.isEmpty()) return@combine emptyList()
        val appsByKey = apps.associateBy { it.appKey }
        favs.mapNotNull { fav ->
            val favKey = normalizedFavoriteKey(fav)
            appsByKey[favKey]
                ?: if (fav.userHandleString.isBlank() || fav.userHandleString == "0") {
                    apps.firstOrNull { it.packageName == fav.packageName && it.userSerialNumber == 0L }
                } else {
                    null
                }
        }.filterNot { it.isProfilePaused || it.isPrivateSpace }
            .distinctBy { it.appKey }
    }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val favoriteKeys: StateFlow<Set<String>> = favorites
        .map { list -> list.map { normalizedFavoriteKey(it) }.toSet() }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val folders: StateFlow<List<HomeFolder>> = (folderDao?.observeAllFolders() ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val allFolderApps: StateFlow<List<FolderApp>> = (folderDao?.observeAllFolderApps() ?: flowOf(emptyList()))
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val folderAppsByFolderId: StateFlow<Map<Long, List<FolderApp>>> = allFolderApps
        .map { rows -> rows.sortedBy { it.position }.groupBy { it.folderId } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val folderIdsByAppKey: StateFlow<Map<String, Set<Long>>> = allFolderApps
        .map { rows ->
            val map = HashMap<String, MutableSet<Long>>()
            for (row in rows) {
                map.getOrPut(row.appKey) { HashSet() }.add(row.folderId)
            }
            map
        }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val homeEntries: StateFlow<List<HomeEntry>> = combine(
        favorites,
        folders,
        allFolderApps,
        labeledApps,
    ) { favs, folderList, fApps, apps ->
        if (apps.isEmpty() && folderList.isEmpty()) emptyList()
        else buildHomeEntries(favs, folderList, fApps, apps)
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val homePrefs: StateFlow<HomePrefs> = prefsRepository.homePrefs
        .stateIn(viewModelScope, SharingStarted.Eagerly, HomePrefs())

    private val _widgetRefreshTick = MutableStateFlow(0)

    val resolvedHomeWidgets: StateFlow<List<ResolvedHomeWidget>> = combine(
        homePrefs,
        labeledApps,
        _widgetRefreshTick,
    ) { prefs, _, _ ->
        val host = widgetHostManager ?: return@combine emptyList()
        if (prefs.homeWidgets.isEmpty()) return@combine emptyList()
        val paused = appRepository.pausedProfileSerials()
        val priv = appRepository.privateProfileSerials()
        prefs.homeWidgets.mapNotNull { stored ->
            if (stored.userSerialNumber in paused || stored.userSerialNumber in priv) {
                return@mapNotNull null
            }
            val info = host.getAppWidgetInfo(stored.appWidgetId) ?: return@mapNotNull null
            ResolvedHomeWidget(
                stored = stored,
                info = info,
                isReconfigurable = host.isReconfigurable(info),
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val allApps: StateFlow<List<AppInfo>> = labeledApps

    val mediaState: StateFlow<MediaPlaybackState?> = mediaPlaybackMonitor.playbackState

    val notificationPreviews: StateFlow<Map<String, AppNotificationPreview>> =
        NotificationPreviewStore.previews

    val todoTasks: StateFlow<List<TodoTask>> = todoTaskDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val calendarEvents: StateFlow<List<CalendarEvent>> = calendarRepository.events

    val hasCalendarPermission: StateFlow<Boolean> = calendarRepository.hasPermission

    val hubNotifications: StateFlow<List<HubNotificationItem>> = combine(
        NotificationPreviewStore.hubItems,
        homePrefs,
    ) { items, prefs ->
        if (prefs.mutedHubPackages.isEmpty()) items
        else items.filterNot { it.packageName in prefs.mutedHubPackages }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val resolvedQuickChips: StateFlow<List<ResolvedQuickChip>> = combine(
        homePrefs,
        labeledApps,
    ) { prefs, apps ->
        val appsByKey = if (apps.isEmpty()) emptyMap() else apps.associateBy { it.appKey }
        prefs.quickChips.mapNotNull { chip ->
            when (chip) {
                is QuickChip.Action -> ResolvedQuickChip.Action(chip)
                is QuickChip.App -> {
                    val app = appsByKey[chip.appKey] ?: return@mapNotNull null
                    if (app.isPrivateSpace || app.isProfilePaused) null
                    else ResolvedQuickChip.App(chip = chip, app = app)
                }
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val searchSuggestions: StateFlow<List<SearchSuggestion>> = combine(
        searchHistoryDao.observeAll(),
        labeledApps,
        hiddenAppKeys,
    ) { history, apps, hidden ->
        if (history.isEmpty() || apps.isEmpty()) return@combine emptyList()
        val appsByKey = apps.associateBy { it.appKey }
        val resolved = history.mapNotNull { entry ->
            val key = "${entry.packageName}|${entry.userHandleString.ifBlank { "0" }}"
            val app = appsByKey[key] ?: return@mapNotNull null
            if (app.isPrivateSpace || app.appKey in hidden) return@mapNotNull null
            entry to app
        }
        if (resolved.isEmpty()) return@combine emptyList()

        val lastEntry = resolved.maxBy { it.first.lastSearchedAt }
        val result = ArrayList<SearchSuggestion>(6)
        result.add(SearchSuggestion(app = lastEntry.second, isLastResult = true))

        resolved
            .asSequence()
            .filter { it.second.appKey != lastEntry.second.appKey }
            .sortedWith(
                compareByDescending<Pair<io.github.bonfiglioalessio.openlauncher.data.model.SearchHistoryEntry, AppInfo>> {
                    it.first.searchCount
                }.thenByDescending { it.first.lastSearchedAt }
            )
            .take(5)
            .forEach { (_, app) ->
                result.add(SearchSuggestion(app = app, isLastResult = false))
            }
        result
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val filteredApps: StateFlow<List<AppInfo>> = combine(
        _searchQuery,
        labeledApps,
        hiddenAppKeys,
    ) { query, apps, hidden ->
        val trimmed = query.trim()
        if (trimmed.isEmpty()) return@combine emptyList()
        val normalized = normalizeAppLabel(trimmed)
        apps.mapNotNull { app ->
            // A renamed app is still found by its original name.
            val systemNormalized = if (app.hasCustomLabel) normalizeAppLabel(app.systemLabel) else null
            // Hidden apps only surface on an exact full-name match ("chrome", not "chr").
            if (app.appKey in hidden && app.normalizedLabel != normalized && systemNormalized != normalized) {
                return@mapNotNull null
            }
            val score = maxOf(
                scoreAppSearchMatch(
                    appLabel = app.appLabel,
                    normalizedLabel = app.normalizedLabel,
                    rawQuery = trimmed,
                    normalizedQuery = normalized,
                ),
                if (systemNormalized == null) {
                    0
                } else {
                    scoreAppSearchMatch(
                        appLabel = app.systemLabel,
                        normalizedLabel = systemNormalized,
                        rawQuery = trimmed,
                        normalizedQuery = normalized,
                    )
                },
            )
            if (score > 0) score to app else null
        }
            .sortedWith(
                compareByDescending<Pair<Int, AppInfo>> { it.first }
                    .thenBy { it.second.isProfilePaused }
                    .thenBy { it.second }
            )
            .map { it.second }
    }
        .flowOn(defaultDispatcher)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch(ioDispatcher) {
            appRepository.refreshApps()
        }
        appRepository.registerCallback()
    }

    override fun onCleared() {
        super.onCleared()
        appRepository.unregisterCallback()
        mediaPlaybackMonitor.stop()
    }

    fun startMediaMonitor() = mediaPlaybackMonitor.start()

    fun stopMediaMonitor() = mediaPlaybackMonitor.stop()

    fun toggleMediaPlayPause() = mediaPlaybackMonitor.togglePlayPause()

    fun skipMediaNext() = mediaPlaybackMonitor.skipToNext()

    fun skipMediaPrevious() = mediaPlaybackMonitor.skipToPrevious()

    fun openMediaApp(context: Context) = mediaPlaybackMonitor.openMediaApp(context)

    fun startScrubbing(entry: RailEntry) {
        _uiMode.value = HomeUiMode.AlphabetScrubbing(entry)
    }

    fun updateScrubbing(entry: RailEntry) {
        if (_uiMode.value != HomeUiMode.AlphabetScrubbing(entry)) {
            _uiMode.value = HomeUiMode.AlphabetScrubbing(entry)
        }
    }

    fun endScrubbing() {
        val current = _uiMode.value as? HomeUiMode.AlphabetScrubbing ?: return
        _uiMode.value = when (val entry = current.entry) {
            RailEntry.Favorites -> HomeUiMode.Home
            is RailEntry.Letter -> HomeUiMode.AlphabetBrowse(targetSection = entry.char)
            RailEntry.Work -> HomeUiMode.AlphabetBrowse(scrollToWorkSection = true)
            RailEntry.Private -> HomeUiMode.AlphabetBrowse(scrollToPrivateSection = true)
            RailEntry.Launcher -> HomeUiMode.AlphabetBrowse(scrollToLauncherFooter = true)
        }
    }

    fun jumpToRailEntry(entry: RailEntry) {
        _uiMode.value = when (entry) {
            RailEntry.Favorites -> HomeUiMode.Home
            is RailEntry.Letter -> HomeUiMode.AlphabetBrowse(targetSection = entry.char)
            RailEntry.Work -> HomeUiMode.AlphabetBrowse(scrollToWorkSection = true)
            RailEntry.Private -> HomeUiMode.AlphabetBrowse(scrollToPrivateSection = true)
            RailEntry.Launcher -> HomeUiMode.AlphabetBrowse(scrollToLauncherFooter = true)
        }
    }

    fun setPrivateSpaceLocked(locked: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            appRepository.setPrivateSpaceLocked(locked)
        }
    }

    fun privateSpaceSettingsIntent(): IntentSender? = appRepository.privateSpaceSettingsIntent()

    fun openRecentInstalls() {
        _uiMode.value = HomeUiMode.RecentInstalls
    }

    fun openAlphabetList() {
        _uiMode.value = HomeUiMode.AlphabetBrowse(
            targetSection = null,
            scrollToLauncherFooter = false,
        )
    }

    fun closeRecentInstalls() {
        _uiMode.value = HomeUiMode.AlphabetBrowse(scrollToLauncherFooter = true)
    }

    fun openSearch() {
        _searchQuery.value = ""
        _uiMode.value = HomeUiMode.Search
    }

    fun openTimeline() {
        _uiMode.value = HomeUiMode.Timeline
    }

    fun openNotificationHub() {
        _uiMode.value = HomeUiMode.NotificationHub
    }

    fun updateSearchQuery(query: String) {
        _searchQuery.value = query
    }

    fun closeSearch() {
        _searchQuery.value = ""
        _uiMode.value = HomeUiMode.Home
    }

    fun returnHome() {
        _searchQuery.value = ""
        _uiMode.value = HomeUiMode.Home
    }

    fun toggleFavorite(app: AppInfo) {
        // Private Space apps are never persisted to disk.
        if (app.isPrivateSpace) return
        val repo = folderRepository
        if (repo != null) {
            viewModelScope.launch(ioDispatcher) {
                repo.toggleTopLevelFavorite(app)
            }
            return
        }
        viewModelScope.launch(ioDispatcher) {
            val current = favoriteDao.getAllFavoritesOnce()
            val targetKey = app.appKey
            val exists = current.any { normalizedFavoriteKey(it) == targetKey }
            val updated = if (exists) {
                current
                    .filterNot { normalizedFavoriteKey(it) == targetKey }
                    .mapIndexed { index, fav -> fav.copy(position = index) }
            } else {
                val newEntry = FavoriteApp(
                    position = current.size,
                    packageName = app.packageName,
                    activityClassName = app.activityClassName,
                    displayName = app.appLabel,
                    userHandleString = app.userSerialNumber.toString(),
                )
                current + newEntry
            }
            favoriteDao.replaceAll(updated)
        }
    }

    fun createFolder(name: String, initialApps: List<AppInfo>, fallbackName: String) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.createFolder(name, initialApps, fallbackName)
        }
    }

    fun moveAppToFolder(app: AppInfo, folderId: Long) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.moveAppToFolder(app, folderId)
        }
    }

    fun toggleAppInFolder(app: AppInfo, folderId: Long) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.toggleAppInFolder(app, folderId)
        }
    }

    fun removeAppFromFolder(folderId: Long, app: AppInfo) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.removeAppFromFolder(folderId, app.packageName, app.userSerialNumber)
        }
    }

    fun updateFolder(folderId: Long, name: String, apps: List<FolderApp>, fallbackName: String) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.updateFolder(
                folderId = folderId,
                name = name,
                apps = apps,
                fallbackName = fallbackName,
                privateKeys = currentPrivateAppKeys(),
            )
        }
    }

    fun deleteFolder(folderId: Long) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.deleteFolder(folderId)
        }
    }

    fun ungroupFolder(folderId: Long) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.ungroupFolder(folderId, privateKeys = currentPrivateAppKeys())
        }
    }

    fun saveHomeLayout(draft: HomeEditDraft, folderFallbackName: String) {
        val repo = folderRepository ?: return
        viewModelScope.launch(ioDispatcher) {
            repo.saveHomeLayout(draft, folderFallbackName, privateKeys = currentPrivateAppKeys())
        }
    }

    private fun currentPrivateAppKeys(): Set<String> =
        appRepository.appList.value
            .asSequence()
            .filter { it.isPrivateSpace }
            .mapTo(HashSet()) { it.appKey }

    /** Sets the icon shown for [app]; null restores the icon pack default. */
    fun setCustomAppIcon(app: AppInfo, override: AppIconOverride?) {
        // Private Space apps are never persisted to disk.
        if (app.isPrivateSpace) return
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setCustomAppIcon(app.appKey, override?.id)
        }
    }

    /** Renames [app]; a blank name, or the system one, restores the original label. */
    fun setCustomAppLabel(app: AppInfo, label: String) {
        // Private Space apps are never persisted to disk.
        if (app.isPrivateSpace) return
        val clean = sanitizeCustomAppLabel(label)
        val stored = clean.takeIf { it.isNotEmpty() && it != app.systemLabel }
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setCustomAppLabel(app.appKey, stored)
        }
    }

    fun setAppHidden(app: AppInfo, hidden: Boolean) {
        // Private Space apps are never persisted to disk (and have their own lockable section).
        if (app.isPrivateSpace) return
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setAppHidden(app.appKey, hidden)
        }
    }

    fun reorderFavorites(reordered: List<FavoriteApp>) {
        viewModelScope.launch(ioDispatcher) {
            favoriteDao.replaceAll(reordered.mapIndexed { index, fav -> fav.copy(position = index) })
        }
    }

    fun recordSearchLaunch(app: AppInfo) {
        // Private Space apps are never persisted to disk.
        if (app.isPrivateSpace) return
        viewModelScope.launch(ioDispatcher) {
            searchHistoryDao.recordLaunch(
                appKey = app.appKey,
                packageName = app.packageName,
                activityClassName = app.activityClassName,
                userHandleString = app.userSerialNumber.toString(),
                timestamp = System.currentTimeMillis(),
            )
        }
    }

    fun resolveApp(favorite: FavoriteApp): AppInfo? {
        val apps = currentApps()
        val favKey = normalizedFavoriteKey(favorite)
        return apps.firstOrNull { it.appKey == favKey }
            ?: if (favorite.userHandleString.isBlank() || favorite.userHandleString == "0") {
                apps.firstOrNull { it.packageName == favorite.packageName && it.userSerialNumber == 0L }
            } else {
                null
            }
    }

    fun resolveAppByKey(appKey: String): AppInfo? {
        if (appKey.isBlank()) return null
        val apps = currentApps()
        apps.firstOrNull { it.appKey == appKey }?.let { return it }
        val parts = appKey.split('|', limit = 2)
        val pkg = parts.firstOrNull().orEmpty()
        val serialStr = parts.getOrNull(1).orEmpty()
        if (pkg.isNotBlank() && (serialStr.isBlank() || serialStr == "0")) {
            return apps.firstOrNull { it.packageName == pkg && it.userSerialNumber == 0L }
        }
        return null
    }

    fun refreshAppsIfEmpty() {
        if (appRepository.appList.value.isEmpty()) {
            viewModelScope.launch(ioDispatcher) {
                appRepository.refreshApps()
            }
        }
    }

    fun refreshAppsOnResume(minIntervalMs: Long = 15_000L) {
        viewModelScope.launch(ioDispatcher) {
            appRepository.refreshAppsIfStale(minIntervalMs)
        }
    }

    fun addTodoTask(
        rawInput: String,
        scheduledAt: Long? = null,
        allDay: Boolean = false,
    ) {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) return
        val task = TodoTask(
            text = trimmed,
            scheduledAt = scheduledAt,
            allDay = scheduledAt != null && allDay,
        )
        viewModelScope.launch(ioDispatcher) {
            todoTaskDao.insert(task)
        }
    }

    fun updateTodoTask(task: TodoTask) {
        if (task.text.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            todoTaskDao.update(task.copy(text = task.text.trim()))
        }
    }

    fun toggleTodoTask(task: TodoTask) {
        viewModelScope.launch(ioDispatcher) {
            todoTaskDao.setDone(task.id, !task.isDone)
        }
    }

    fun deleteTodoTask(id: Long) {
        viewModelScope.launch(ioDispatcher) {
            todoTaskDao.deleteById(id)
        }
    }

    fun clearDoneTodoTasks() {
        viewModelScope.launch(ioDispatcher) {
            todoTaskDao.deleteAllDone()
        }
    }

    fun refreshCalendar() {
        viewModelScope.launch(ioDispatcher) {
            calendarRepository.refresh()
        }
    }

    fun startCalendarObserver() {
        calendarRepository.startObserving()
    }

    fun stopCalendarObserver() {
        calendarRepository.stopObserving()
    }

    fun ensureCalendarWindow(startMillis: Long, endMillis: Long) {
        viewModelScope.launch(ioDispatcher) {
            calendarRepository.ensureWindowCovers(startMillis, endMillis)
        }
    }

    fun dismissHubNotification(key: String) {
        NotificationPreviewStore.dismissNotification(key)
    }

    fun dismissAllHubNotifications() {
        NotificationPreviewStore.dismissAll(hubNotifications.value.map { it.key })
    }

    fun setHubPackageMuted(packageName: String, muted: Boolean) {
        if (packageName.isBlank()) return
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setHubPackageMuted(packageName, muted)
        }
    }

    fun saveQuickChips(chips: List<QuickChip>) {
        // Private Space apps must never be persisted to quick chips.
        val privateKeys = appRepository.appList.value
            .asSequence()
            .filter { it.isPrivateSpace }
            .map { it.appKey }
            .toSet()
        val sanitized = chips.filterNot { it is QuickChip.App && it.appKey in privateKeys }
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setQuickChips(sanitized)
        }
    }

    fun reconcileHomeWidgets() {
        val host = widgetHostManager ?: return
        if (host.pendingOp != null || host.hasPersistingOps()) return
        viewModelScope.launch(ioDispatcher) {
            if (host.pendingOp != null || host.hasPersistingOps()) return@launch
            val current = prefsRepository.homePrefs.first().homeWidgets
            if (host.pendingOp != null || host.hasPersistingOps()) return@launch
            val result = reconcileStoredWidgets(
                stored = current,
                pausedProfileSerials = appRepository.pausedProfileSerials(),
                privateProfileSerials = appRepository.privateProfileSerials(),
                isBound = { id -> host.getAppWidgetInfo(id) != null },
            )
            if (result.keptStored != current) {
                prefsRepository.setHomeWidgets(result.keptStored)
            }
            result.prunedIds.forEach { host.deleteAppWidgetId(it) }
            host.deleteOrphanedHostIds(result.keptStored.map { it.appWidgetId }.toSet())
            _widgetRefreshTick.value += 1
        }
    }

    fun reorderHomeWidgets(reordered: List<StoredHomeWidget>) {
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setHomeWidgets(reordered)
        }
    }

    fun removeHomeWidget(appWidgetId: Int) {
        widgetHostManager?.deleteAppWidgetId(appWidgetId)
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.removeHomeWidget(appWidgetId)
        }
    }

    fun setWidgetCarouselHeight(heightId: String) {
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setWidgetCarouselHeight(heightId)
        }
    }

    fun setWidgetMonochromeTheme(enabled: Boolean) {
        viewModelScope.launch(ioDispatcher) {
            prefsRepository.setWidgetMonochromeTheme(enabled)
        }
    }

    suspend fun loadWidgetProviders(): List<WidgetProviderItem> {
        val host = widgetHostManager ?: return emptyList()
        return host.loadInstalledProviders(
            privateProfileSerials = appRepository.privateProfileSerials(),
            pausedProfileSerials = appRepository.pausedProfileSerials(),
        )
    }

    private fun normalizedFavoriteKey(favorite: FavoriteApp): String =
        "${favorite.packageName}|${favorite.userHandleString.ifBlank { "0" }}"
}
