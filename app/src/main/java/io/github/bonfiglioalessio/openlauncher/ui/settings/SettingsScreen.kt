package io.github.bonfiglioalessio.openlauncher.ui.settings

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import io.github.bonfiglioalessio.openlauncher.LocalWidgetActionController
import io.github.bonfiglioalessio.openlauncher.MainActivity
import io.github.bonfiglioalessio.openlauncher.R
import io.github.bonfiglioalessio.openlauncher.data.model.applyCustomAppIcons
import io.github.bonfiglioalessio.openlauncher.data.model.applyCustomAppLabels
import io.github.bonfiglioalessio.openlauncher.data.backup.BackupReadResult
import io.github.bonfiglioalessio.openlauncher.data.backup.LauncherBackup
import io.github.bonfiglioalessio.openlauncher.data.backup.LauncherBackupRepository
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChipAction
import io.github.bonfiglioalessio.openlauncher.data.model.WidgetCarouselHeight
import io.github.bonfiglioalessio.openlauncher.data.repository.AppRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomeFolderRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomePrefs
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.data.widget.HomeWidgetHostManager
import io.github.bonfiglioalessio.openlauncher.data.widget.WidgetProviderItem
import io.github.bonfiglioalessio.openlauncher.service.MediaNotificationListener
import io.github.bonfiglioalessio.openlauncher.service.ScreenLockAccessibilityService
import io.github.bonfiglioalessio.openlauncher.ui.components.AccessibilityDisclosureDialog
import io.github.bonfiglioalessio.openlauncher.ui.components.AppIcon
import io.github.bonfiglioalessio.openlauncher.ui.components.ClockTimeText
import io.github.bonfiglioalessio.openlauncher.ui.components.LocalIconPackKey
import io.github.bonfiglioalessio.openlauncher.ui.components.NiagaraBottomSheet
import io.github.bonfiglioalessio.openlauncher.ui.home.EditFavoritesSheet
import io.github.bonfiglioalessio.openlauncher.ui.home.EditQuickChipsSheet
import io.github.bonfiglioalessio.openlauncher.ui.home.EditWidgetsSheet
import io.github.bonfiglioalessio.openlauncher.ui.home.widgetHeightLabelRes
import io.github.bonfiglioalessio.openlauncher.util.AppIconCache
import io.github.bonfiglioalessio.openlauncher.util.BUILTIN_OUTLINE_ICON_PACK
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.ClockFontPreset
import io.github.bonfiglioalessio.openlauncher.util.ClockStyle
import io.github.bonfiglioalessio.openlauncher.util.AppLocale
import io.github.bonfiglioalessio.openlauncher.util.HomeSwipeAction
import io.github.bonfiglioalessio.openlauncher.util.HorizontalSwipeDirection
import io.github.bonfiglioalessio.openlauncher.util.IconPackManager
import io.github.bonfiglioalessio.openlauncher.util.WebSearchEngine
import io.github.bonfiglioalessio.openlauncher.util.customFontFile
import io.github.bonfiglioalessio.openlauncher.util.importCustomFont
import io.github.bonfiglioalessio.openlauncher.util.openDefaultLauncherSettings
import io.github.bonfiglioalessio.openlauncher.util.resolveClockFontSpec
import io.github.bonfiglioalessio.openlauncher.util.resolveHomeSwipeAction
import io.github.bonfiglioalessio.openlauncher.util.showToast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale
import kotlin.math.roundToInt
import io.github.bonfiglioalessio.openlauncher.ui.theme.LocalHomeDarkText
import io.github.bonfiglioalessio.openlauncher.ui.theme.LocalSheetColors
import io.github.bonfiglioalessio.openlauncher.ui.theme.SheetInk
import io.github.bonfiglioalessio.openlauncher.util.ThemeMode

@Composable
fun SettingsScreen(
    prefsRepository: PrefsRepository,
    favoriteDao: FavoriteDao,
    folderDao: FolderDao,
    homeFolderRepository: HomeFolderRepository,
    appRepository: AppRepository,
    widgetHostManager: HomeWidgetHostManager,
    backupRepository: LauncherBackupRepository,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val scope = rememberCoroutineScope()
    val widgetController = LocalWidgetActionController.current

    val homePrefs by prefsRepository.homePrefs.collectAsState(initial = HomePrefs())
    val favorites by favoriteDao.getAllFavorites().collectAsState(initial = emptyList())
    val folders by folderDao.observeAllFolders().collectAsState(initial = emptyList())
    val folderAppsList by folderDao.observeAllFolderApps().collectAsState(initial = emptyList())
    val folderAppsByFolderId = remember(folderAppsList) {
        folderAppsList.groupBy { it.folderId }
    }
    val rawAppList by appRepository.appList.collectAsState()
    val customAppLabels by prefsRepository.customAppLabels.collectAsState(initial = emptyMap())
    val customAppIcons by prefsRepository.customAppIcons.collectAsState(initial = emptyMap())
    // Same names and icons as on Home, so pickers and the hidden-apps list match.
    val appList = remember(rawAppList, customAppLabels, customAppIcons) {
        applyCustomAppIcons(applyCustomAppLabels(rawAppList, customAppLabels), customAppIcons)
    }
    val hiddenAppKeys by prefsRepository.hiddenAppKeys.collectAsState(initial = emptySet())
    // Only keys that still resolve to an installed app (uninstalled ones stay dormant in prefs).
    val hiddenApps = remember(appList, hiddenAppKeys) {
        if (hiddenAppKeys.isEmpty()) {
            emptyList()
        } else {
            appList.filter { !it.isPrivateSpace && it.appKey in hiddenAppKeys }.sorted()
        }
    }
    val lifecycleOwner = LocalLifecycleOwner.current

    var showEditFavorites by remember { mutableStateOf(false) }
    var showEditQuickChips by remember { mutableStateOf(false) }
    var showEditWidgets by remember { mutableStateOf(false) }
    var widgetProviders by remember { mutableStateOf<List<WidgetProviderItem>>(emptyList()) }
    var isLoadingWidgetProviders by remember { mutableStateOf(false) }
    var showHiddenApps by remember { mutableStateOf(false) }
    var showIconPackDialog by remember { mutableStateOf(false) }
    var showClockStyleDialog by remember { mutableStateOf(false) }
    var showClockFontDialog by remember { mutableStateOf(false) }
    var showBottomBarDialog by remember { mutableStateOf(false) }
    var showSearchEngineDialog by remember { mutableStateOf(false) }
    var showThemeDialog by remember { mutableStateOf(false) }
    val themeMode by prefsRepository.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
    var showLanguageDialog by remember { mutableStateOf(false) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }
    var editingSwipeDirection by remember { mutableStateOf<HorizontalSwipeDirection?>(null) }
    var textScaleSlider by remember(homePrefs.textSizeScale) {
        mutableFloatStateOf(homePrefs.textSizeScale)
    }
    var alphabetPosSlider by remember(homePrefs.alphabetRailPositionPercent) {
        mutableFloatStateOf(homePrefs.alphabetRailPositionPercent.toFloat())
    }
    var wallpaperDimSlider by remember(homePrefs.wallpaperDimPercent) {
        mutableFloatStateOf(homePrefs.wallpaperDimPercent.toFloat())
    }
    var isNotifAccessEnabled by remember {
        mutableStateOf(MediaNotificationListener.isEnabled(context))
    }
    var isCalendarGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.READ_CALENDAR) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var isAccessibilityEnabled by remember {
        mutableStateOf(ScreenLockAccessibilityService.isEnabled(context))
    }
    val calendarPermLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { granted ->
        isCalendarGranted = granted
    }
    val installedIconPacks = remember(showIconPackDialog, homePrefs.iconPackPackage) {
        IconPackManager.queryInstalledIconPacks(context.packageManager)
    }
    val systemDefaultLabel = stringResource(R.string.icon_pack_system_default)
    val builtInOutlineLabel = stringResource(R.string.icon_pack_builtin_outline)
    val selectedPackLabel = remember(
        homePrefs.iconPackPackage,
        installedIconPacks,
        systemDefaultLabel,
        builtInOutlineLabel,
    ) {
        when (val pkg = homePrefs.iconPackPackage) {
            null -> systemDefaultLabel
            BUILTIN_OUTLINE_ICON_PACK -> builtInOutlineLabel
            else -> installedIconPacks.firstOrNull { it.packageName == pkg }?.label ?: pkg
        }
    }
    val selectedClockStyle = remember(homePrefs.clockStyle) {
        ClockStyle.fromId(homePrefs.clockStyle)
    }
    val currentClockFontSpec = remember(homePrefs.clockFontPreset, homePrefs.clockFontCustomName) {
        resolveClockFontSpec(context, homePrefs.clockFontPreset)
    }
    val customClockFontLabel = stringResource(R.string.clock_font_custom)
    val selectedClockFontLabel = remember(
        homePrefs.clockFontPreset,
        homePrefs.clockFontCustomName,
        customClockFontLabel,
    ) {
        val preset = ClockFontPreset.fromId(homePrefs.clockFontPreset)
        if (preset == ClockFontPreset.CUSTOM) {
            homePrefs.clockFontCustomName ?: customClockFontLabel
        } else {
            preset.label
        }
    }
    val selectedBottomBarMode = remember(homePrefs.bottomBarMode) {
        BottomBarMode.fromId(homePrefs.bottomBarMode)
    }
    val selectedWebSearchEngine = remember(homePrefs.webSearchEngine) {
        WebSearchEngine.fromId(homePrefs.webSearchEngine)
    }
    val appLanguageTag = remember { AppLocale.selectedTag(context) }
    val languageSystemLabel = stringResource(R.string.settings_language_system)
    val languageTags = remember(context) { AppLocale.availableTags(context) }
    val selectedLanguageLabel = if (appLanguageTag == AppLocale.SYSTEM) {
        languageSystemLabel
    } else {
        AppLocale.languageName(appLanguageTag)
    }
    val applyLanguage: (String) -> Unit = { tag ->
        showLanguageDialog = false
        if (tag != appLanguageTag) {
            AppLocale.select(context, tag)
            // `Activity.recreate()` fails on MIUI: `handleRelaunchActivityLocally`
            // throws a ClassCastException in onResume, the window is left without
            // focus and the system retries the relaunch until it reports an ANR.
            // An explicit start applies the language without that code path.
            (context as? Activity)?.let { activity ->
                activity.startActivity(
                    Intent(activity, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
                        putExtra(MainActivity.EXTRA_OPEN_SETTINGS, true)
                    },
                )
            }
        }
    }
    val resolvedSwipeRight = remember(homePrefs.swipeRightAction, homePrefs.leftHandMode) {
        resolveHomeSwipeAction(
            direction = HorizontalSwipeDirection.RIGHT,
            configured = HomeSwipeAction.fromStorageValue(homePrefs.swipeRightAction),
            leftHandMode = homePrefs.leftHandMode,
        )
    }
    val resolvedSwipeLeft = remember(homePrefs.swipeLeftAction, homePrefs.leftHandMode) {
        resolveHomeSwipeAction(
            direction = HorizontalSwipeDirection.LEFT,
            configured = HomeSwipeAction.fromStorageValue(homePrefs.swipeLeftAction),
            leftHandMode = homePrefs.leftHandMode,
        )
    }
    val swipeOffLabel = stringResource(R.string.settings_off)
    val swipeAllAppsLabel = stringResource(R.string.swipe_action_all_apps)
    val formatSwipeSubtitle: (HomeSwipeAction) -> String = { action ->
        when (action) {
            HomeSwipeAction.None,
            HomeSwipeAction.Default -> swipeOffLabel
            HomeSwipeAction.AllApps -> swipeAllAppsLabel
            is HomeSwipeAction.LaunchApp -> {
                appList.firstOrNull { it.appKey == action.appKey }?.appLabel
                    ?: action.appKey.substringBefore('|')
            }
        }
    }
    val fontPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val res = importCustomFont(context, uri)
                res.onSuccess { fileName ->
                    prefsRepository.setClockFont(ClockFontPreset.CUSTOM.id, fileName)
                    context.showToast(context.getString(R.string.clock_font_applied, fileName))
                    showClockFontDialog = false
                }.onFailure { err ->
                    context.showToast(err.message ?: context.getString(R.string.clock_font_invalid))
                }
            }
        }
    }

    var showExportBackup by remember { mutableStateOf(false) }
    var exportIncludeTodos by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<LauncherBackup?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json"),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val saved = backupRepository.export(uri, includeTodos = exportIncludeTodos)
                context.showToast(
                    context.getString(if (saved) R.string.backup_export_done else R.string.backup_export_failed),
                )
            }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            scope.launch {
                when (val result = backupRepository.read(uri)) {
                    is BackupReadResult.Valid -> pendingRestore = result.backup
                    BackupReadResult.NotABackup ->
                        context.showToast(context.getString(R.string.backup_import_invalid))
                    BackupReadResult.NewerVersion ->
                        context.showToast(context.getString(R.string.backup_import_newer))
                    BackupReadResult.ReadFailed ->
                        context.showToast(context.getString(R.string.backup_import_read_failed))
                }
            }
        }
    }

    LaunchedEffect(showEditWidgets) {
        if (showEditWidgets) {
            isLoadingWidgetProviders = true
            widgetProviders = widgetHostManager.loadInstalledProviders(
                privateProfileSerials = appRepository.privateProfileSerials(),
                pausedProfileSerials = appRepository.pausedProfileSerials(),
            )
            isLoadingWidgetProviders = false
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                isNotifAccessEnabled = MediaNotificationListener.isEnabled(context)
                isCalendarGranted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_CALENDAR,
                ) == PackageManager.PERMISSION_GRANTED
                isAccessibilityEnabled = ScreenLockAccessibilityService.isEnabled(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // Restore system bars while inside Settings, with icons that contrast with its themed
    // background; on leave, hand back Home's wallpaper-driven icon color.
    val lightSettingsBackground = LocalSheetColors.current.isLight
    val homeDarkText = LocalHomeDarkText.current
    DisposableEffect(lightSettingsBackground, homeDarkText) {
        val window = (context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        controller?.show(WindowInsetsCompat.Type.systemBars())
        controller?.isAppearanceLightStatusBars = lightSettingsBackground
        controller?.isAppearanceLightNavigationBars = lightSettingsBackground
        onDispose {
            controller?.isAppearanceLightStatusBars = homeDarkText
            controller?.isAppearanceLightNavigationBars = homeDarkText
        }
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth(),
            ) {
                IconButton(onClick = onBack) {
                    Icon(
                        painter = painterResource(R.drawable.ic_arrow_back),
                        contentDescription = stringResource(R.string.action_back),
                        modifier = Modifier.size(22.dp),
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = stringResource(R.string.settings),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            }

            Spacer(modifier = Modifier.height(16.dp))
            SectionHeader(stringResource(R.string.settings_section_favorites))
            val homeItemsCount = favorites.size + folders.size
            SettingsAction(
                title = stringResource(R.string.settings_manage_favorites),
                subtitle = pluralStringResource(
                    R.plurals.settings_favorites_count,
                    homeItemsCount,
                    homeItemsCount,
                ),
                onClick = { showEditFavorites = true },
            )
            SettingsToggle(
                title = stringResource(R.string.settings_show_favorite_labels),
                subtitle = stringResource(R.string.settings_show_favorite_labels_desc),
                checked = homePrefs.showFavoriteLabels,
                onCheckedChange = { scope.launch { prefsRepository.setShowFavoriteLabels(it) } },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_drawer))
            SettingsAction(
                title = stringResource(R.string.settings_hidden_apps),
                subtitle = if (hiddenApps.isEmpty()) {
                    stringResource(R.string.settings_hidden_apps_none)
                } else {
                    pluralStringResource(
                        R.plurals.settings_hidden_apps_count,
                        hiddenApps.size,
                        hiddenApps.size,
                    )
                },
                onClick = { showHiddenApps = true },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_appearance))

            SettingsAction(
                title = stringResource(R.string.settings_theme),
                subtitle = themeModeLabel(themeMode),
                onClick = { showThemeDialog = true },
            )

            SettingsToggle(
                title = stringResource(R.string.settings_hide_status_bar),
                subtitle = stringResource(R.string.settings_hide_status_bar_desc),
                checked = homePrefs.hideStatusBar,
                onCheckedChange = { scope.launch { prefsRepository.setHideStatusBar(it) } },
            )
            SettingsToggle(
                title = stringResource(R.string.settings_hide_nav_bar),
                subtitle = stringResource(R.string.settings_hide_nav_bar_desc),
                checked = homePrefs.hideNavBar,
                onCheckedChange = { scope.launch { prefsRepository.setHideNavBar(it) } },
            )
            SettingsToggle(
                title = stringResource(R.string.settings_left_hand_mode),
                subtitle = stringResource(R.string.settings_left_hand_mode_desc),
                checked = homePrefs.leftHandMode,
                onCheckedChange = { scope.launch { prefsRepository.setLeftHandMode(it) } },
            )
            SettingsToggle(
                title = stringResource(R.string.settings_show_alphabet_home),
                subtitle = stringResource(R.string.settings_show_alphabet_home_desc),
                checked = homePrefs.showAlphabetOnHome,
                onCheckedChange = { scope.launch { prefsRepository.setShowAlphabetOnHome(it) } },
            )
            Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                val posRounded = alphabetPosSlider.roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_alphabet_position),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "$posRounded%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_alphabet_position_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = alphabetPosSlider,
                    onValueChange = { alphabetPosSlider = it },
                    onValueChangeFinished = {
                        scope.launch {
                            prefsRepository.setAlphabetRailPositionPercent(alphabetPosSlider.roundToInt())
                        }
                    },
                    valueRange = 0f..100f,
                    steps = 19,
                )
            }
            SettingsToggle(
                title = stringResource(R.string.settings_media_widget),
                subtitle = stringResource(R.string.settings_media_widget_desc),
                checked = homePrefs.showMediaWidget,
                onCheckedChange = { scope.launch { prefsRepository.setShowMediaWidget(it) } },
            )
            SettingsToggle(
                title = stringResource(R.string.settings_notif_badges),
                subtitle = stringResource(R.string.settings_notif_badges_desc),
                checked = homePrefs.showNotificationPreviews,
                onCheckedChange = { scope.launch { prefsRepository.setShowNotificationPreviews(it) } },
            )
            SettingsAction(
                title = stringResource(R.string.settings_bottom_bar),
                subtitle = when (selectedBottomBarMode) {
                    BottomBarMode.NONE -> stringResource(R.string.bottom_bar_off)
                    BottomBarMode.SEARCH -> stringResource(R.string.bottom_bar_search)
                    BottomBarMode.GEMINI -> stringResource(R.string.bottom_bar_gemini)
                },
                onClick = { showBottomBarDialog = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_web_search_engine),
                subtitle = selectedWebSearchEngine.label,
                onClick = { showSearchEngineDialog = true },
            )
            val hasHubChip = homePrefs.showQuickChips &&
                homePrefs.quickChips.any { it == QuickChip.Action(QuickChipAction.HUB) }
            if ((homePrefs.showMediaWidget || homePrefs.showNotificationPreviews || hasHubChip) && !isNotifAccessEnabled) {
                SettingsAction(
                    title = stringResource(R.string.settings_enable_notif_access),
                    subtitle = stringResource(R.string.settings_enable_notif_access_hub_desc),
                    onClick = { MediaNotificationListener.openSettings(context) },
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_home_widgets))
            SettingsToggle(
                title = stringResource(R.string.settings_show_home_widgets),
                subtitle = stringResource(R.string.settings_show_home_widgets_desc),
                checked = homePrefs.showHomeWidgets,
                onCheckedChange = { scope.launch { prefsRepository.setShowHomeWidgets(it) } },
            )
            val carouselHeightPreset = WidgetCarouselHeight.fromId(homePrefs.widgetCarouselHeight)
            val carouselHeightLabel = stringResource(widgetHeightLabelRes(carouselHeightPreset))
            SettingsAction(
                title = stringResource(R.string.settings_widget_carousel),
                subtitle = if (homePrefs.homeWidgets.isEmpty()) {
                    stringResource(R.string.settings_widget_carousel_empty)
                } else {
                    pluralStringResource(
                        R.plurals.settings_widget_carousel_summary,
                        homePrefs.homeWidgets.size,
                        homePrefs.homeWidgets.size,
                        carouselHeightLabel,
                    )
                },
                onClick = { showEditWidgets = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_quick_chips_title),
                subtitle = if (!homePrefs.showQuickChips) {
                    stringResource(R.string.settings_off)
                } else {
                    pluralStringResource(
                        R.plurals.settings_quick_chips_on_summary,
                        homePrefs.quickChips.size,
                        homePrefs.quickChips.size,
                    )
                },
                onClick = { showEditQuickChips = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_calendar_access),
                subtitle = stringResource(
                    if (isCalendarGranted) R.string.settings_calendar_granted else R.string.settings_calendar_not_granted
                ),
                onClick = {
                    if (!isCalendarGranted) {
                        calendarPermLauncher.launch(Manifest.permission.READ_CALENDAR)
                    }
                },
            )
            SettingsAction(
                title = stringResource(R.string.settings_icon_pack),
                subtitle = selectedPackLabel,
                onClick = { showIconPackDialog = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_clock_style),
                subtitle = stringResource(selectedClockStyle.labelRes),
                onClick = { showClockStyleDialog = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_clock_font),
                subtitle = selectedClockFontLabel,
                onClick = { showClockFontDialog = true },
            )

            Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_text_size),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = "${(textScaleSlider * 100).roundToInt()}%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Slider(
                    value = textScaleSlider,
                    onValueChange = { textScaleSlider = it },
                    onValueChangeFinished = {
                        scope.launch {
                            prefsRepository.setTextSizeScale((textScaleSlider * 100).roundToInt())
                        }
                    },
                    valueRange = 0.85f..1.30f,
                    steps = 8,
                )
            }

            Column(modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp)) {
                val dimRounded = wallpaperDimSlider.roundToInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = stringResource(R.string.settings_wallpaper_dim),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    Text(
                        text = if (dimRounded == 0) stringResource(R.string.settings_off) else "$dimRounded%",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = stringResource(R.string.settings_wallpaper_dim_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Slider(
                    value = wallpaperDimSlider,
                    onValueChange = { wallpaperDimSlider = it },
                    onValueChangeFinished = {
                        scope.launch {
                            prefsRepository.setWallpaperDimPercent(wallpaperDimSlider.roundToInt())
                        }
                    },
                    valueRange = 0f..70f,
                    steps = 13,
                )
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_gestures))
            SettingsAction(
                title = stringResource(R.string.settings_swipe_right),
                subtitle = formatSwipeSubtitle(resolvedSwipeRight),
                onClick = { editingSwipeDirection = HorizontalSwipeDirection.RIGHT },
            )
            SettingsAction(
                title = stringResource(R.string.settings_swipe_left),
                subtitle = formatSwipeSubtitle(resolvedSwipeLeft),
                onClick = { editingSwipeDirection = HorizontalSwipeDirection.LEFT },
            )
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                SettingsToggle(
                    title = stringResource(R.string.settings_double_tap_lock),
                    subtitle = stringResource(R.string.settings_double_tap_lock_desc),
                    checked = homePrefs.doubleTapToLock,
                    onCheckedChange = { enabled ->
                        scope.launch { prefsRepository.setDoubleTapToLock(enabled) }
                        if (enabled && !isAccessibilityEnabled) {
                            showAccessibilityDisclosure = true
                        }
                    },
                )
                if (homePrefs.doubleTapToLock && !isAccessibilityEnabled) {
                    SettingsAction(
                        title = stringResource(R.string.settings_enable_accessibility),
                        subtitle = stringResource(R.string.settings_enable_accessibility_desc),
                        onClick = { showAccessibilityDisclosure = true },
                    )
                }
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_backup))
            SettingsAction(
                title = stringResource(R.string.settings_backup_export),
                subtitle = stringResource(R.string.settings_backup_export_desc),
                onClick = { showExportBackup = true },
            )
            SettingsAction(
                title = stringResource(R.string.settings_backup_import),
                subtitle = stringResource(R.string.settings_backup_import_desc),
                // Some file managers label .json files as plain text or binary.
                onClick = {
                    importLauncher.launch(
                        arrayOf("application/json", "text/plain", "application/octet-stream"),
                    )
                },
            )

            HorizontalDivider(modifier = Modifier.padding(vertical = 12.dp))
            SectionHeader(stringResource(R.string.settings_section_system))
            SettingsAction(
                title = stringResource(R.string.settings_refresh_apps),
                subtitle = stringResource(R.string.settings_refresh_apps_desc),
                onClick = {
                    scope.launch {
                        val count = withContext(Dispatchers.IO) {
                            AppIconCache.clear()
                            appRepository.refreshApps()
                            appRepository.appList.value.size
                        }
                        context.showToast(context.getString(R.string.toast_apps_refreshed, count))
                    }
                },
            )
            SettingsAction(
                title = stringResource(R.string.settings_default_launcher),
                subtitle = stringResource(R.string.settings_default_launcher_desc),
                onClick = { context.openDefaultLauncherSettings() },
            )
            SettingsAction(
                title = stringResource(R.string.settings_language),
                subtitle = selectedLanguageLabel,
                onClick = { showLanguageDialog = true },
            )

            val appVersion = remember(context) {
                runCatching {
                    context.packageManager.getPackageInfo(context.packageName, 0).versionName
                }.getOrNull().orEmpty().ifBlank { "1.0.0" }
            }
            Spacer(modifier = Modifier.height(28.dp))
            HorizontalDivider(
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
            )
            Spacer(modifier = Modifier.height(20.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = stringResource(
                        R.string.settings_footer_version,
                        stringResource(R.string.app_name),
                        appVersion,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.settings_footer_license),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.85f),
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.settings_footer_repo),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://github.com/bonfiglioalessio/openLauncher"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
                Text(
                    text = stringResource(R.string.settings_footer_privacy),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .clickable {
                            runCatching {
                                context.startActivity(
                                    Intent(
                                        Intent.ACTION_VIEW,
                                        Uri.parse("https://bonfiglioalessio.github.io/openLauncher/privacy-policy.html"),
                                    ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                )
                            }
                        }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                )
            }
        }
    }

    if (showEditFavorites) {
        val folderFallbackName = stringResource(R.string.folder_default_name)
        val privateKeys = remember(appList) {
            appList.filter { it.isPrivateSpace }.mapTo(HashSet()) { it.appKey }
        }
        NiagaraBottomSheet(
            onDismiss = { showEditFavorites = false },
            sheetGesturesEnabled = false,
        ) {
            CompositionLocalProvider(LocalIconPackKey provides homePrefs.iconPackPackage) {
                EditFavoritesSheet(
                    favorites = favorites,
                    folders = folders,
                    folderAppsByFolderId = folderAppsByFolderId,
                    allApps = appList,
                    resolveApp = { fav ->
                        val serial = fav.userHandleString.toLongOrNull() ?: 0L
                        appList.firstOrNull {
                            it.packageName == fav.packageName && it.userSerialNumber == serial
                        } ?: appList.firstOrNull { it.packageName == fav.packageName }
                    },
                    onSave = { draft ->
                        scope.launch(Dispatchers.IO) {
                            homeFolderRepository.saveHomeLayout(
                                draft = draft,
                                folderFallbackName = folderFallbackName,
                                privateKeys = privateKeys,
                            )
                        }
                        showEditFavorites = false
                    },
                    onDismiss = { showEditFavorites = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showEditQuickChips) {
        NiagaraBottomSheet(
            onDismiss = { showEditQuickChips = false },
            sheetGesturesEnabled = false,
        ) {
            CompositionLocalProvider(LocalIconPackKey provides homePrefs.iconPackPackage) {
                EditQuickChipsSheet(
                    currentChips = homePrefs.quickChips,
                    allApps = appList,
                    showQuickChips = homePrefs.showQuickChips,
                    onToggleShowQuickChips = { enabled ->
                        scope.launch { prefsRepository.setShowQuickChips(enabled) }
                    },
                    onSave = { updated ->
                        val privateKeys = appList.asSequence()
                            .filter { it.isPrivateSpace }
                            .map { it.appKey }
                            .toSet()
                        val sanitized = updated.filterNot { it is QuickChip.App && it.appKey in privateKeys }
                        scope.launch { prefsRepository.setQuickChips(sanitized) }
                        showEditQuickChips = false
                    },
                    onDismiss = { showEditQuickChips = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showEditWidgets) {
        NiagaraBottomSheet(
            onDismiss = { showEditWidgets = false },
            sheetGesturesEnabled = false,
        ) {
            CompositionLocalProvider(LocalIconPackKey provides homePrefs.iconPackPackage) {
                EditWidgetsSheet(
                    activeWidgets = homePrefs.homeWidgets,
                    carouselHeight = WidgetCarouselHeight.fromId(homePrefs.widgetCarouselHeight),
                    monochromeTheme = homePrefs.widgetMonochromeTheme,
                    onMonochromeThemeChange = { enabled ->
                        scope.launch { prefsRepository.setWidgetMonochromeTheme(enabled) }
                    },
                    hostManager = widgetHostManager,
                    allApps = appList,
                    providers = widgetProviders,
                    isLoadingProviders = isLoadingWidgetProviders,
                    privateProfileSerials = appRepository.privateProfileSerials(),
                    onHeightChange = { preset ->
                        scope.launch { prefsRepository.setWidgetCarouselHeight(preset.id) }
                    },
                    onReorder = { reordered ->
                        scope.launch(Dispatchers.IO) {
                            prefsRepository.setHomeWidgets(reordered)
                        }
                    },
                    onReconfigure = { id -> widgetController?.reconfigureWidget(id) },
                    onRemove = { id ->
                        widgetHostManager.deleteAppWidgetId(id)
                        scope.launch(Dispatchers.IO) {
                            prefsRepository.removeHomeWidget(id)
                        }
                    },
                    onAddWidget = { item -> widgetController?.addWidget(item) },
                    onDismiss = { showEditWidgets = false },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }

    if (showHiddenApps) {
        NiagaraBottomSheet(onDismiss = { showHiddenApps = false }) {
            CompositionLocalProvider(LocalIconPackKey provides homePrefs.iconPackPackage) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 22.dp, vertical = 6.dp)
                        .verticalScroll(rememberScrollState()),
                ) {
                    Text(
                        text = stringResource(R.string.settings_hidden_apps),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                        color = SheetInk,
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = stringResource(R.string.settings_hidden_apps_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SheetInk.copy(alpha = 0.62f),
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    if (hiddenApps.isEmpty()) {
                        Text(
                            text = stringResource(R.string.settings_hidden_apps_none),
                            style = MaterialTheme.typography.bodyLarge,
                            color = SheetInk.copy(alpha = 0.62f),
                            modifier = Modifier.padding(vertical = 12.dp, horizontal = 4.dp),
                        )
                    }
                    hiddenApps.forEach { app ->
                        HiddenAppRow(
                            app = app,
                            onShow = { scope.launch { prefsRepository.setAppHidden(app.appKey, false) } },
                        )
                    }
                }
            }
        }
    }

    if (showIconPackDialog) {
        NiagaraBottomSheet(onDismiss = { showIconPackDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_icon_pack),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                PickerOptionRow(
                    title = stringResource(R.string.icon_pack_system_default),
                    selected = homePrefs.iconPackPackage == null,
                    onClick = {
                        scope.launch { prefsRepository.setIconPackPackage(null) }
                        showIconPackDialog = false
                    },
                )
                PickerOptionRow(
                    title = stringResource(R.string.icon_pack_builtin_outline),
                    subtitle = stringResource(R.string.icon_pack_builtin_outline_desc),
                    selected = homePrefs.iconPackPackage == BUILTIN_OUTLINE_ICON_PACK,
                    onClick = {
                        scope.launch { prefsRepository.setIconPackPackage(BUILTIN_OUTLINE_ICON_PACK) }
                        showIconPackDialog = false
                    },
                )
                if (installedIconPacks.isEmpty()) {
                    Text(
                        text = stringResource(R.string.icon_pack_external_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = SheetInk.copy(alpha = 0.62f),
                        modifier = Modifier.padding(vertical = 10.dp),
                    )
                } else {
                    installedIconPacks.forEach { pack ->
                        PickerOptionRow(
                            title = pack.label,
                            selected = homePrefs.iconPackPackage == pack.packageName,
                            onClick = {
                                scope.launch { prefsRepository.setIconPackPackage(pack.packageName) }
                                showIconPackDialog = false
                            },
                        )
                    }
                }
            }
        }
    }

    if (showClockStyleDialog) {
        NiagaraBottomSheet(onDismiss = { showClockStyleDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_clock_style),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                ClockStyle.entries.forEach { style ->
                    PickerOptionRow(
                        title = stringResource(style.labelRes),
                        subtitle = stringResource(style.subtitleRes),
                        selected = homePrefs.clockStyle == style.id,
                        trailingContent = {
                            ClockTimeText(
                                hours = "12",
                                minutes = "39",
                                fontSpec = currentClockFontSpec,
                                style = style,
                                scale = 0.36f,
                                clockFontPreset = homePrefs.clockFontPreset,
                                clockFontCustomName = homePrefs.clockFontCustomName,
                            )
                        },
                        onClick = {
                            scope.launch { prefsRepository.setClockStyle(style.id) }
                            showClockStyleDialog = false
                        },
                    )
                }
            }
        }
    }

    if (showClockFontDialog) {
        val hasImportedCustom = remember(showClockFontDialog, homePrefs.clockFontCustomName) {
            customFontFile(context).isFile
        }
        NiagaraBottomSheet(onDismiss = { showClockFontDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_clock_font),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                ClockFontPreset.entries
                    .filterNot { it == ClockFontPreset.CUSTOM }
                    .forEach { preset ->
                        val previewSpec = remember(preset) {
                            resolveClockFontSpec(context, preset.id)
                        }
                        PickerOptionRow(
                            title = preset.label,
                            selected = homePrefs.clockFontPreset == preset.id,
                            trailingContent = {
                                ClockTimeText(
                                    hours = "12",
                                    minutes = "39",
                                    fontSpec = previewSpec,
                                    style = selectedClockStyle,
                                    scale = 0.36f,
                                    clockFontPreset = preset.id,
                                )
                            },
                            onClick = {
                                scope.launch { prefsRepository.setClockFont(preset.id) }
                                showClockFontDialog = false
                            },
                        )
                    }
                if (hasImportedCustom) {
                    val customPreviewSpec = remember(homePrefs.clockFontCustomName) {
                        resolveClockFontSpec(context, ClockFontPreset.CUSTOM.id)
                    }
                    PickerOptionRow(
                        title = stringResource(
                            R.string.clock_font_custom_named,
                            homePrefs.clockFontCustomName ?: "font.ttf",
                        ),
                        selected = homePrefs.clockFontPreset == ClockFontPreset.CUSTOM.id,
                        trailingContent = {
                            ClockTimeText(
                                hours = "12",
                                minutes = "39",
                                fontSpec = customPreviewSpec,
                                style = selectedClockStyle,
                                scale = 0.36f,
                                clockFontPreset = ClockFontPreset.CUSTOM.id,
                                clockFontCustomName = homePrefs.clockFontCustomName,
                            )
                        },
                        onClick = {
                            scope.launch {
                                prefsRepository.setClockFont(
                                    ClockFontPreset.CUSTOM.id,
                                    homePrefs.clockFontCustomName,
                                )
                            }
                            showClockFontDialog = false
                        },
                    )
                }
                HorizontalDivider(
                    color = SheetInk.copy(alpha = 0.10f),
                    modifier = Modifier.padding(vertical = 8.dp),
                )
                Text(
                    text = stringResource(R.string.clock_font_import),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = SheetInk,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            fontPickerLauncher.launch(
                                arrayOf("font/*", "application/octet-stream", "*/*"),
                            )
                        }
                        .padding(vertical = 12.dp, horizontal = 4.dp),
                )
            }
        }
    }

    if (showBottomBarDialog) {
        NiagaraBottomSheet(onDismiss = { showBottomBarDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_bottom_bar),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                PickerOptionRow(
                    title = stringResource(R.string.bottom_bar_off),
                    selected = selectedBottomBarMode == BottomBarMode.NONE,
                    onClick = {
                        scope.launch { prefsRepository.setBottomBarMode(BottomBarMode.NONE.id) }
                        showBottomBarDialog = false
                    },
                )
                PickerOptionRow(
                    title = stringResource(R.string.bottom_bar_search),
                    subtitle = stringResource(R.string.bottom_bar_search_desc),
                    selected = selectedBottomBarMode == BottomBarMode.SEARCH,
                    onClick = {
                        scope.launch { prefsRepository.setBottomBarMode(BottomBarMode.SEARCH.id) }
                        showBottomBarDialog = false
                    },
                )
                PickerOptionRow(
                    title = stringResource(R.string.bottom_bar_gemini),
                    subtitle = stringResource(R.string.bottom_bar_gemini_desc),
                    selected = selectedBottomBarMode == BottomBarMode.GEMINI,
                    onClick = {
                        scope.launch { prefsRepository.setBottomBarMode(BottomBarMode.GEMINI.id) }
                        showBottomBarDialog = false
                    },
                )
            }
        }
    }

    if (showThemeDialog) {
        NiagaraBottomSheet(onDismiss = { showThemeDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp),
            ) {
                Text(
                    text = stringResource(R.string.settings_theme),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                ThemeMode.entries.forEach { mode ->
                    PickerOptionRow(
                        title = themeModeLabel(mode),
                        selected = themeMode == mode,
                        onClick = {
                            scope.launch { prefsRepository.setThemeMode(mode) }
                            showThemeDialog = false
                        },
                    )
                }
                Text(
                    text = stringResource(R.string.settings_theme_desc),
                    style = MaterialTheme.typography.bodySmall,
                    color = SheetInk.copy(alpha = 0.62f),
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
        }
    }

    if (showSearchEngineDialog) {
        NiagaraBottomSheet(onDismiss = { showSearchEngineDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_web_search_engine),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                WebSearchEngine.entries.forEach { engine ->
                    PickerOptionRow(
                        title = engine.label,
                        selected = selectedWebSearchEngine == engine,
                        onClick = {
                            scope.launch { prefsRepository.setWebSearchEngine(engine.id) }
                            showSearchEngineDialog = false
                        },
                    )
                }
            }
        }
    }

    val activeSwipeDirection = editingSwipeDirection
    if (activeSwipeDirection != null) {
        val sheetTitle = when (activeSwipeDirection) {
            HorizontalSwipeDirection.RIGHT -> stringResource(R.string.settings_swipe_right)
            HorizontalSwipeDirection.LEFT -> stringResource(R.string.settings_swipe_left)
        }
        val currentSelection = when (activeSwipeDirection) {
            HorizontalSwipeDirection.RIGHT -> resolvedSwipeRight
            HorizontalSwipeDirection.LEFT -> resolvedSwipeLeft
        }
        NiagaraBottomSheet(onDismiss = { editingSwipeDirection = null }) {
            CompositionLocalProvider(LocalIconPackKey provides homePrefs.iconPackPackage) {
                SwipeActionPickerSheet(
                    title = sheetTitle,
                    selectedAction = currentSelection,
                    // Private Space apps are never persisted (gesture bindings live in prefs).
                    apps = appList.filterNot { it.isPrivateSpace },
                    onSelect = { chosen ->
                        scope.launch {
                            when (activeSwipeDirection) {
                                HorizontalSwipeDirection.RIGHT -> prefsRepository.setSwipeRightAction(chosen)
                                HorizontalSwipeDirection.LEFT -> prefsRepository.setSwipeLeftAction(chosen)
                            }
                        }
                        editingSwipeDirection = null
                    },
                )
            }
        }
    }

    if (showLanguageDialog) {
        NiagaraBottomSheet(onDismiss = { showLanguageDialog = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 22.dp, vertical = 6.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                Text(
                    text = stringResource(R.string.settings_language),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = SheetInk,
                )
                Spacer(modifier = Modifier.height(10.dp))
                PickerOptionRow(
                    title = languageSystemLabel,
                    subtitle = stringResource(R.string.settings_language_system_desc),
                    selected = appLanguageTag == AppLocale.SYSTEM,
                    onClick = { applyLanguage(AppLocale.SYSTEM) },
                )
                languageTags.forEach { tag ->
                    PickerOptionRow(
                        title = AppLocale.languageName(tag),
                        selected = appLanguageTag == tag,
                        onClick = { applyLanguage(tag) },
                    )
                }
            }
        }
    }

    if (showExportBackup) {
        ExportBackupDialog(
            includeTodos = exportIncludeTodos,
            onIncludeTodosChange = { exportIncludeTodos = it },
            onConfirm = {
                showExportBackup = false
                exportLauncher.launch("openlauncher-backup-${LocalDate.now()}.json")
            },
            onDismiss = { showExportBackup = false },
        )
    }

    pendingRestore?.let { backup ->
        val folderFallbackName = stringResource(R.string.folder_default_name)
        RestoreBackupDialog(
            replacesTodos = backup.todos != null,
            onConfirm = {
                pendingRestore = null
                scope.launch {
                    val plan = runCatching { backupRepository.restore(backup, folderFallbackName) }
                        .getOrElse {
                            context.showToast(context.getString(R.string.backup_restore_failed))
                            return@launch
                        }
                    context.showToast(
                        if (plan.skippedApps > 0) {
                            context.resources.getQuantityString(
                                R.plurals.backup_restore_done_skipped,
                                plan.skippedApps,
                                plan.skippedApps,
                            )
                        } else {
                            context.getString(R.string.backup_restore_done)
                        },
                    )
                    plan.language?.let(applyLanguage)
                }
            },
            onDismiss = { pendingRestore = null },
        )
    }

    if (showAccessibilityDisclosure) {
        AccessibilityDisclosureDialog(
            onConfirm = {
                showAccessibilityDisclosure = false
                ScreenLockAccessibilityService.openSettings(context)
            },
            onDismiss = { showAccessibilityDisclosure = false },
        )
    }
}

@Composable
private fun PickerOptionRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    subtitle: String? = null,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                color = SheetInk,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = SheetInk.copy(alpha = 0.62f),
                )
            }
        }
        if (trailingContent != null) {
            trailingContent()
            Spacer(modifier = Modifier.width(12.dp))
        }
        Text(
            text = if (selected) "✓" else "",
            style = MaterialTheme.typography.bodyLarge,
            color = SheetInk,
        )
    }
}

@Composable
private fun HiddenAppRow(
    app: AppInfo,
    onShow: () -> Unit,
) {
    val showLabel = stringResource(R.string.show_in_drawer)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClickLabel = showLabel, onClick = onShow)
            .padding(vertical = 10.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppIcon(app = app, size = 32.dp)
        Spacer(modifier = Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = app.appLabel,
                style = MaterialTheme.typography.bodyLarge,
                color = SheetInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (app.isWorkProfile) {
                Text(
                    text = stringResource(R.string.work_section_title),
                    style = MaterialTheme.typography.bodySmall,
                    color = SheetInk.copy(alpha = 0.62f),
                )
            }
        }
        Icon(
            painter = painterResource(R.drawable.ic_visibility),
            contentDescription = null,
            tint = SheetInk.copy(alpha = 0.8f),
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
    )
}

@Composable
private fun SettingsToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 12.dp, horizontal = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 16.dp)) {
            Text(text = title, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun SettingsAction(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
    ) {
        Text(text = title, style = MaterialTheme.typography.bodyLarge)
        Text(
            text = subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun themeModeLabel(mode: ThemeMode): String = when (mode) {
    ThemeMode.SYSTEM -> stringResource(R.string.theme_system)
    ThemeMode.DARK -> stringResource(R.string.theme_dark)
    ThemeMode.LIGHT -> stringResource(R.string.theme_light)
}
