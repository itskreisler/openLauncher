package io.github.bonfiglioalessio.openlauncher.ui.home

import io.github.bonfiglioalessio.openlauncher.util.OutlineGlyph
import io.github.bonfiglioalessio.openlauncher.util.AppIconOverride
import android.os.Process
import io.github.bonfiglioalessio.openlauncher.data.calendar.CalendarEvent
import io.github.bonfiglioalessio.openlauncher.data.calendar.CalendarRepository
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.SearchHistoryDao
import io.github.bonfiglioalessio.openlauncher.data.db.TodoTaskDao
import io.github.bonfiglioalessio.openlauncher.data.media.MediaPlaybackMonitor
import io.github.bonfiglioalessio.openlauncher.data.media.MediaPlaybackState
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.FavoriteApp
import io.github.bonfiglioalessio.openlauncher.data.model.PrivateSpaceState
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChipAction
import io.github.bonfiglioalessio.openlauncher.data.model.RailEntry
import io.github.bonfiglioalessio.openlauncher.data.model.SearchHistoryEntry
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.repository.AppRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomePrefs
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.util.MainDispatcherRule
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import io.mockk.verify
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class HomeViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private val userHandle = Process.myUserHandle()
    private lateinit var appListFlow: MutableStateFlow<List<AppInfo>>
    private lateinit var favoritesFlow: MutableStateFlow<List<FavoriteApp>>
    private lateinit var historyFlow: MutableStateFlow<List<SearchHistoryEntry>>
    private lateinit var homePrefsFlow: MutableStateFlow<HomePrefs>
    private lateinit var hiddenKeysFlow: MutableStateFlow<Set<String>>
    private lateinit var customLabelsFlow: MutableStateFlow<Map<String, String>>
    private lateinit var customIconsFlow: MutableStateFlow<Map<String, String>>

    private lateinit var appRepository: AppRepository
    private lateinit var favoriteDao: FavoriteDao
    private lateinit var searchHistoryDao: SearchHistoryDao
    private lateinit var todoTaskDao: TodoTaskDao
    private lateinit var calendarRepository: CalendarRepository
    private lateinit var prefsRepository: PrefsRepository
    private lateinit var viewModel: HomeViewModel

    private fun app(
        label: String,
        pkg: String = "com.${label.lowercase().replace(" ", "")}",
        serial: Long = if (pkg.contains("work")) 10L else 0L,
        isWork: Boolean = false,
        isPaused: Boolean = false,
        isPrivate: Boolean = false,
    ) = AppInfo(
        appLabel = label,
        packageName = pkg,
        activityClassName = "$pkg.MainActivity",
        userHandle = userHandle,
        userSerialNumber = serial,
        isWorkProfile = isWork,
        isProfilePaused = isPaused,
        isPrivateSpace = isPrivate,
    )

    @Before
    fun setUp() {
        appListFlow = MutableStateFlow(
            listOf(
                app("WhatsApp", "com.whatsapp"),
                app("Spotify", "com.spotify"),
                app("Deliveroo", "com.deliveroo"),
                app("Èlive", "com.elive"),
                app("Gmail", "com.gmail"),
                app("Chrome", "com.chrome"),
                app("Instagram", "com.instagram"),
                app("Reddit", "com.reddit"),
            ).sorted()
        )
        favoritesFlow = MutableStateFlow(emptyList())
        historyFlow = MutableStateFlow(emptyList())
        homePrefsFlow = MutableStateFlow(HomePrefs())
        hiddenKeysFlow = MutableStateFlow(emptySet())
        customLabelsFlow = MutableStateFlow(emptyMap())
        customIconsFlow = MutableStateFlow(emptyMap())

        appRepository = mockk(relaxed = true) {
            every { appList } returns appListFlow
            every { privateSpaceState } returns MutableStateFlow(PrivateSpaceState.Absent)
        }
        favoriteDao = mockk(relaxed = true) {
            every { getAllFavorites() } returns favoritesFlow
            coEvery { getAllFavoritesOnce() } answers { favoritesFlow.value }
            coEvery { replaceAll(any()) } answers {
                favoritesFlow.value = firstArg<List<FavoriteApp>>().mapIndexed { i, f -> f.copy(position = i) }
            }
        }
        searchHistoryDao = mockk(relaxed = true) {
            every { observeAll() } returns historyFlow
        }
        todoTaskDao = mockk(relaxed = true) {
            every { observeAll() } returns MutableStateFlow(emptyList<TodoTask>())
        }
        calendarRepository = mockk(relaxed = true) {
            every { events } returns MutableStateFlow(emptyList<CalendarEvent>())
            every { hasPermission } returns MutableStateFlow(false)
        }
        prefsRepository = mockk(relaxed = true) {
            every { homePrefs } returns homePrefsFlow
            every { hiddenAppKeys } returns hiddenKeysFlow
            every { customAppLabels } returns customLabelsFlow
            every { customAppIcons } returns customIconsFlow
            coEvery { setCustomAppIcon(any(), any()) } answers {
                val key = firstArg<String>()
                val id = secondArg<String?>()
                customIconsFlow.value = if (id == null) customIconsFlow.value - key else customIconsFlow.value + (key to id)
            }
            coEvery { setCustomAppLabel(any(), any()) } answers {
                val key = firstArg<String>()
                val label = secondArg<String?>()
                customLabelsFlow.value = if (label == null) customLabelsFlow.value - key else customLabelsFlow.value + (key to label)
            }
            coEvery { setAppHidden(any(), any()) } answers {
                val key = firstArg<String>()
                hiddenKeysFlow.value = if (secondArg<Boolean>()) hiddenKeysFlow.value + key else hiddenKeysFlow.value - key
            }
        }
        val mediaPlaybackMonitor = mockk<MediaPlaybackMonitor>(relaxed = true) {
            every { playbackState } returns MutableStateFlow<MediaPlaybackState?>(null)
        }

        viewModel = HomeViewModel(
            appRepository = appRepository,
            favoriteDao = favoriteDao,
            searchHistoryDao = searchHistoryDao,
            todoTaskDao = todoTaskDao,
            calendarRepository = calendarRepository,
            prefsRepository = prefsRepository,
            mediaPlaybackMonitor = mediaPlaybackMonitor,
            ioDispatcher = mainDispatcherRule.testDispatcher,
            defaultDispatcher = mainDispatcherRule.testDispatcher,
        )
    }

    @Test
    fun `scrubbing to Letter D and releasing transitions to AlphabetBrowse at D`() {
        viewModel.startScrubbing(RailEntry.Favorites)
        viewModel.updateScrubbing(RailEntry.Letter('D'))
        assertEquals(HomeUiMode.AlphabetScrubbing(RailEntry.Letter('D')), viewModel.uiMode.value)

        viewModel.endScrubbing()
        assertEquals(HomeUiMode.AlphabetBrowse(targetSection = 'D'), viewModel.uiMode.value)
    }

    @Test
    fun `scrubbing to Favorites returns Home and Launcher opens AlphabetBrowse at footer`() {
        viewModel.startScrubbing(RailEntry.Letter('A'))
        viewModel.updateScrubbing(RailEntry.Favorites)
        viewModel.endScrubbing()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)

        viewModel.startScrubbing(RailEntry.Work)
        viewModel.endScrubbing()
        assertEquals(
            HomeUiMode.AlphabetBrowse(targetSection = null, scrollToWorkSection = true),
            viewModel.uiMode.value,
        )

        viewModel.jumpToRailEntry(RailEntry.Work)
        assertEquals(
            HomeUiMode.AlphabetBrowse(targetSection = null, scrollToWorkSection = true),
            viewModel.uiMode.value,
        )

        viewModel.startScrubbing(RailEntry.Launcher)
        viewModel.endScrubbing()
        assertEquals(
            HomeUiMode.AlphabetBrowse(targetSection = null, scrollToLauncherFooter = true),
            viewModel.uiMode.value,
        )
    }

    @Test
    fun `openAlphabetList transitions from Home to AlphabetBrowse and returnHome resets cleanly`() {
        viewModel.openAlphabetList()
        assertEquals(HomeUiMode.AlphabetBrowse(targetSection = null, scrollToLauncherFooter = false), viewModel.uiMode.value)

        viewModel.returnHome()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)
    }

    @Test
    fun `openRecentInstalls and closeRecentInstalls return to AlphabetBrowse launcher footer`() {
        viewModel.openRecentInstalls()
        assertEquals(HomeUiMode.RecentInstalls, viewModel.uiMode.value)

        viewModel.closeRecentInstalls()
        assertEquals(
            HomeUiMode.AlphabetBrowse(targetSection = null, scrollToLauncherFooter = true),
            viewModel.uiMode.value,
        )
    }

    @Test
    fun `returnHome resets mode to Home and clears searchQuery`() {
        viewModel.openSearch()
        viewModel.updateSearchQuery("spo")
        assertEquals(HomeUiMode.Search, viewModel.uiMode.value)

        viewModel.returnHome()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)
        assertEquals("", viewModel.searchQuery.value)

        viewModel.openRecentInstalls()
        viewModel.returnHome()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)
    }

    @Test
    fun `toggleFavorite adds absent app and removes + reindexes existing app`() = runTest {
        val whatsapp = app("WhatsApp", "com.whatsapp")
        val spotify = app("Spotify", "com.spotify")
        favoritesFlow.value = listOf(
            FavoriteApp(0, whatsapp.packageName, whatsapp.activityClassName, whatsapp.appLabel, "0"),
        )

        viewModel.toggleFavorite(spotify)
        coVerify {
            favoriteDao.replaceAll(
                match { list ->
                    list.size == 2 &&
                        list[0].packageName == "com.whatsapp" &&
                        list[1].packageName == "com.spotify"
                }
            )
        }

        viewModel.toggleFavorite(whatsapp)
        assertEquals(listOf("com.spotify"), favoritesFlow.value.map { it.packageName })
        assertEquals(listOf(0), favoritesFlow.value.map { it.position })
    }

    @Test
    fun `searchSuggestions returns empty list when search_history is empty`() = runTest {
        historyFlow.value = emptyList()
        assertEquals(emptyList<SearchSuggestion>(), viewModel.searchSuggestions.value)
    }

    @Test
    fun `searchSuggestions shows last result first, then up to 5 frequents without duplicates or uninstalled apps`() = runTest {
        historyFlow.value = listOf(
            SearchHistoryEntry("com.spotify|0", "com.spotify", null, "0", searchCount = 20, lastSearchedAt = 5000L),
            SearchHistoryEntry("com.uninstalled|0", "com.uninstalled", null, "0", searchCount = 99, lastSearchedAt = 4000L),
            SearchHistoryEntry("com.chrome|0", "com.chrome", null, "0", searchCount = 15, lastSearchedAt = 3000L),
            SearchHistoryEntry("com.gmail|0", "com.gmail", null, "0", searchCount = 12, lastSearchedAt = 2000L),
            SearchHistoryEntry("com.whatsapp|0", "com.whatsapp", null, "0", searchCount = 10, lastSearchedAt = 1500L),
            SearchHistoryEntry("com.instagram|0", "com.instagram", null, "0", searchCount = 8, lastSearchedAt = 1200L),
            SearchHistoryEntry("com.reddit|0", "com.reddit", null, "0", searchCount = 6, lastSearchedAt = 1100L),
            SearchHistoryEntry("com.deliveroo|0", "com.deliveroo", null, "0", searchCount = 2, lastSearchedAt = 1000L),
        )

        val suggestions = viewModel.searchSuggestions.first { it.isNotEmpty() }

        assertEquals(6, suggestions.size)
        assertEquals("com.spotify", suggestions[0].app.packageName)
        assertTrue(suggestions[0].isLastResult)
        assertEquals(
            listOf("com.chrome", "com.gmail", "com.whatsapp", "com.instagram", "com.reddit"),
            suggestions.drop(1).map { it.app.packageName },
        )
        assertTrue(suggestions.drop(1).none { it.isLastResult })
        assertTrue(suggestions.none { it.app.packageName == "com.uninstalled" })
    }

    @Test
    fun `filteredApps matches diacritic-normalized queries and ranks prefix above substring`() = runTest {
        viewModel.updateSearchQuery("elive")
        val results = viewModel.filteredApps.first { it.isNotEmpty() }
        assertEquals(listOf("Èlive", "Deliveroo"), results.map { it.appLabel })
    }

    @Test
    fun `resolveApp matches legacy empty userHandleString to personal profile`() {
        val legacyFav = FavoriteApp(0, "com.whatsapp", null, "WhatsApp", userHandleString = "")
        val resolved = viewModel.resolveApp(legacyFav)
        assertEquals("com.whatsapp", resolved?.packageName)
        assertNull(viewModel.resolveApp(FavoriteApp(0, "com.missing", null, "Missing", "")))
    }

    @Test
    fun `resolvedFavorites updates reactively when appList loads after favorites`() = runTest {
        appListFlow.value = emptyList()
        favoritesFlow.value = listOf(
            FavoriteApp(0, "com.whatsapp", null, "WhatsApp", userHandleString = ""),
            FavoriteApp(1, "com.spotify", null, "Spotify", userHandleString = "0"),
        )
        assertTrue(viewModel.resolvedFavorites.value.isEmpty())

        appListFlow.value = listOf(
            app("WhatsApp", "com.whatsapp"),
            app("Spotify", "com.spotify"),
        )
        assertEquals(
            listOf("com.whatsapp", "com.spotify"),
            viewModel.resolvedFavorites.value.map { it.packageName },
        )
    }

    @Test
    fun `refreshAppsOnResume delegates to refreshAppsIfStale`() {
        viewModel.refreshAppsOnResume(12_345L)
        verify { appRepository.refreshAppsIfStale(12_345L) }
    }

    @Test
    fun `resolveAppByKey resolves personal, work-profile, and legacy keys with profile isolation`() {
        val personalGmail = app("Gmail", "com.google.android.gm", serial = 0L)
        val workGmail = app("Gmail", "com.google.android.gm", serial = 10L)
        val workOnlyApp = app("Work Slack", "com.slack", serial = 10L)
        appListFlow.value = listOf(personalGmail, workGmail, workOnlyApp)

        assertEquals(personalGmail, viewModel.resolveAppByKey("com.google.android.gm|0"))
        assertEquals(workGmail, viewModel.resolveAppByKey("com.google.android.gm|10"))
        assertEquals(personalGmail, viewModel.resolveAppByKey("com.google.android.gm"))
        assertEquals(workOnlyApp, viewModel.resolveAppByKey("com.slack|10"))

        assertNull(viewModel.resolveAppByKey("com.slack|0"))
        assertNull(viewModel.resolveAppByKey("com.slack"))
        assertNull(viewModel.resolveAppByKey(""))
    }

    @Test
    fun `filteredApps includes paused work apps after active matches of equal score`() = runTest {
        val pausedWorkMail = app("Mail", "com.work.mail", serial = 10L, isWork = true, isPaused = true)
        val personalMail = app("Mail", "com.personal.mail", serial = 0L, isWork = false, isPaused = false)
        appListFlow.value = listOf(pausedWorkMail, personalMail)

        viewModel.updateSearchQuery("mail")
        val results = viewModel.filteredApps.first { it.size == 2 }

        assertEquals(listOf(personalMail, pausedWorkMail), results)
    }

    @Test
    fun `resolvedFavorites hides paused work favorites and restores them when active again`() = runTest {
        val personalSpotify = app("Spotify", "com.spotify", serial = 0L)
        val pausedWorkSlack = app("Slack", "com.slack", serial = 10L, isWork = true, isPaused = true)
        appListFlow.value = listOf(personalSpotify, pausedWorkSlack)
        favoritesFlow.value = listOf(
            FavoriteApp(0, "com.spotify", null, "Spotify", userHandleString = "0"),
            FavoriteApp(1, "com.slack", null, "Slack", userHandleString = "10"),
        )

        assertEquals(listOf("com.spotify"), viewModel.resolvedFavorites.value.map { it.packageName })

        appListFlow.value = listOf(personalSpotify, pausedWorkSlack.copy(isProfilePaused = false))
        assertEquals(listOf("com.spotify", "com.slack"), viewModel.resolvedFavorites.value.map { it.packageName })
    }

    @Test
    fun `private space apps are never persisted to favorites or search history`() = runTest {
        val privateBank = app("Bank", "com.bank", serial = 11L, isPrivate = true)

        viewModel.toggleFavorite(privateBank)
        viewModel.recordSearchLaunch(privateBank)

        coVerify(exactly = 0) { favoriteDao.replaceAll(any()) }
        coVerify(exactly = 0) { searchHistoryDao.recordLaunch(any(), any(), any(), any(), any()) }
    }

    @Test
    fun `resolvedFavorites and searchSuggestions drop private space apps but search still finds them`() = runTest {
        val personalSpotify = app("Spotify", "com.spotify", serial = 0L)
        val privateBank = app("Bank", "com.bank", serial = 11L, isPrivate = true)
        appListFlow.value = listOf(privateBank, personalSpotify)
        favoritesFlow.value = listOf(
            FavoriteApp(0, "com.bank", null, "Bank", userHandleString = "11"),
            FavoriteApp(1, "com.spotify", null, "Spotify", userHandleString = "0"),
        )
        historyFlow.value = listOf(
            SearchHistoryEntry("com.bank|11", "com.bank", null, "11", searchCount = 50, lastSearchedAt = 9000L),
            SearchHistoryEntry("com.spotify|0", "com.spotify", null, "0", searchCount = 1, lastSearchedAt = 100L),
        )

        assertEquals(listOf("com.spotify"), viewModel.resolvedFavorites.value.map { it.packageName })
        val suggestions = viewModel.searchSuggestions.first { it.isNotEmpty() }
        assertEquals(listOf("com.spotify"), suggestions.map { it.app.packageName })

        viewModel.updateSearchQuery("bank")
        assertEquals(listOf(privateBank), viewModel.filteredApps.first { it.isNotEmpty() })
    }

    @Test
    fun `releasing scrub on Private rail entry browses to private section`() {
        viewModel.startScrubbing(RailEntry.Private)
        viewModel.endScrubbing()
        assertEquals(HomeUiMode.AlphabetBrowse(scrollToPrivateSection = true), viewModel.uiMode.value)
    }

    @Test
    fun `hidden apps leave the drawer and suggestions, surface only on full-name search, favorites keep them`() = runTest {
        val spotify = app("Spotify", "com.spotify", serial = 0L)
        val gmail = app("Gmail", "com.gmail", serial = 0L)
        appListFlow.value = listOf(gmail, spotify)
        favoritesFlow.value = listOf(FavoriteApp(0, "com.spotify", null, "Spotify", userHandleString = "0"))

        viewModel.setAppHidden(spotify, hidden = true)

        assertEquals(setOf("com.spotify|0"), viewModel.hiddenAppKeys.value)
        assertEquals(null, viewModel.appIndex.value.appsBySection['S'])
        assertEquals(listOf("com.spotify"), viewModel.resolvedFavorites.value.map { it.packageName })
        historyFlow.value = listOf(
            SearchHistoryEntry("com.spotify|0", "com.spotify", null, "0", searchCount = 9, lastSearchedAt = 9000L),
            SearchHistoryEntry("com.gmail|0", "com.gmail", null, "0", searchCount = 1, lastSearchedAt = 100L),
        )
        assertEquals(listOf("com.gmail"), viewModel.searchSuggestions.first { it.isNotEmpty() }.map { it.app.packageName })
        // "i" matches both Gmail and Spotify by substring; only Gmail may surface.
        viewModel.updateSearchQuery("i")
        assertEquals(listOf(gmail), viewModel.filteredApps.first { it.isNotEmpty() })
        viewModel.updateSearchQuery("spot")
        assertTrue(viewModel.filteredApps.first { it.isEmpty() }.isEmpty())
        viewModel.updateSearchQuery(" Spotify ")
        assertEquals(listOf(spotify), viewModel.filteredApps.first { it.isNotEmpty() })
        viewModel.updateSearchQuery("i")

        viewModel.setAppHidden(spotify, hidden = false)
        assertEquals(listOf(spotify), viewModel.appIndex.value.appsBySection['S'])
        assertEquals(listOf(gmail, spotify), viewModel.filteredApps.first { it.size == 2 })
    }

    @Test
    fun `renamed apps follow the new name in the drawer, favorites and search, and keep the old one searchable`() = runTest {
        val google = app("Authenticator", "com.google.authenticator", serial = 0L)
        val microsoft = app("Authenticator", "com.microsoft.authenticator", serial = 0L)
        appListFlow.value = listOf(google, microsoft)
        favoritesFlow.value = listOf(FavoriteApp(0, "com.microsoft.authenticator", null, "Authenticator", userHandleString = "0"))

        viewModel.setCustomAppLabel(microsoft, "  Microsoft Auth ")

        assertEquals(mapOf("com.microsoft.authenticator|0" to "Microsoft Auth"), viewModel.customAppLabels.value)
        assertEquals(listOf("com.microsoft.authenticator"), viewModel.appIndex.value.appsBySection['M']?.map { it.packageName })
        assertEquals(listOf("Microsoft Auth"), viewModel.resolvedFavorites.value.map { it.appLabel })
        assertEquals("Microsoft Auth", viewModel.resolveAppByKey("com.microsoft.authenticator|0")?.appLabel)

        viewModel.updateSearchQuery("micro")
        assertEquals(listOf("com.microsoft.authenticator"), viewModel.filteredApps.first { it.isNotEmpty() }.map { it.packageName })
        viewModel.updateSearchQuery("authenticator")
        assertEquals(2, viewModel.filteredApps.first { it.size == 2 }.size)

        // Saving the system name back clears the override.
        viewModel.setCustomAppLabel(viewModel.resolveAppByKey("com.microsoft.authenticator|0")!!, "Authenticator")
        assertTrue(viewModel.customAppLabels.value.isEmpty())
    }

    @Test
    fun `a picked icon reaches the drawer and favorites and can be reset`() = runTest {
        val maps = app("Maps", "com.google.android.apps.maps", serial = 0L)
        appListFlow.value = listOf(maps)
        favoritesFlow.value = listOf(FavoriteApp(0, "com.google.android.apps.maps", null, "Maps", userHandleString = "0"))

        viewModel.setCustomAppIcon(maps, AppIconOverride.Outline(OutlineGlyph.MAPS_PIN))

        assertEquals("outline:MAPS_PIN", viewModel.resolveAppByKey("com.google.android.apps.maps|0")?.iconOverrideId)
        assertEquals(listOf("outline:MAPS_PIN"), viewModel.resolvedFavorites.value.map { it.iconOverrideId })

        viewModel.setCustomAppIcon(maps, null)
        assertNull(viewModel.resolveAppByKey("com.google.android.apps.maps|0")?.iconOverrideId)
        assertTrue(viewModel.customAppIcons.value.isEmpty())
    }

    @Test
    fun `private space apps keep the default icon since picks are persisted`() = runTest {
        viewModel.setCustomAppIcon(app("Bank", "com.bank", serial = 11L, isPrivate = true), AppIconOverride.Original)
        coVerify(exactly = 0) { prefsRepository.setCustomAppIcon(any(), any()) }
    }

    @Test
    fun `private space apps cannot be renamed since names are persisted`() = runTest {
        viewModel.setCustomAppLabel(app("Bank", "com.bank", serial = 11L, isPrivate = true), "Secret")
        coVerify(exactly = 0) { prefsRepository.setCustomAppLabel(any(), any()) }
    }

    @Test
    fun `private space apps cannot be hidden since hidden keys are persisted`() = runTest {
        val privateBank = app("Bank", "com.bank", serial = 11L, isPrivate = true)

        viewModel.setAppHidden(privateBank, hidden = true)

        coVerify(exactly = 0) { prefsRepository.setAppHidden(any(), any()) }
    }

    @Test
    fun `openTimeline and openNotificationHub transition uiMode and returnHome resets`() {
        viewModel.openTimeline()
        assertEquals(HomeUiMode.Timeline, viewModel.uiMode.value)
        viewModel.returnHome()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)

        viewModel.openNotificationHub()
        assertEquals(HomeUiMode.NotificationHub, viewModel.uiMode.value)
        viewModel.returnHome()
        assertEquals(HomeUiMode.Home, viewModel.uiMode.value)
    }

    @Test
    fun `saveQuickChips strips private space apps before persisting`() = runTest {
        val privateBank = app("Bank", "com.bank", serial = 11L, isPrivate = true)
        val spotify = app("Spotify", "com.spotify", serial = 0L)
        appListFlow.value = listOf(privateBank, spotify)

        viewModel.saveQuickChips(
            listOf(
                QuickChip.Action(QuickChipAction.ALL_APPS),
                QuickChip.App(privateBank.appKey),
                QuickChip.App(spotify.appKey),
            )
        )

        coVerify {
            prefsRepository.setQuickChips(
                listOf(
                    QuickChip.Action(QuickChipAction.ALL_APPS),
                    QuickChip.App(spotify.appKey),
                )
            )
        }
    }

    @Test
    fun `addTodoTask stores the explicit schedule and inserts into todoTaskDao`() = runTest {
        val scheduledAt = 1_800_000_000_000L
        viewModel.addTodoTask("Submit audit report", scheduledAt, allDay = false)

        coVerify {
            todoTaskDao.insert(
                match { it.text == "Submit audit report" && it.scheduledAt == scheduledAt && !it.allDay }
            )
        }
    }
}
