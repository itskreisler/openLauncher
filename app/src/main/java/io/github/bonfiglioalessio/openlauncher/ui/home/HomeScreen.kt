package io.github.bonfiglioalessio.openlauncher.ui.home

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.LauncherApps
import android.provider.AlarmClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import kotlin.math.abs
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.bonfiglioalessio.openlauncher.LocalWidgetActionController
import io.github.bonfiglioalessio.openlauncher.MainActivity
import io.github.bonfiglioalessio.openlauncher.R
import io.github.bonfiglioalessio.openlauncher.data.calendar.UpcomingGlanceItem
import io.github.bonfiglioalessio.openlauncher.data.calendar.pickUpcomingGlanceItem
import io.github.bonfiglioalessio.openlauncher.data.media.MediaPlaybackState
import io.github.bonfiglioalessio.openlauncher.data.model.AlphabetListRow
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.HomeEntry
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChip
import io.github.bonfiglioalessio.openlauncher.data.model.QuickChipAction
import io.github.bonfiglioalessio.openlauncher.data.model.RailEntry
import io.github.bonfiglioalessio.openlauncher.data.model.TodoTask
import io.github.bonfiglioalessio.openlauncher.data.model.WidgetCarouselHeight
import io.github.bonfiglioalessio.openlauncher.data.model.aggregateFolderNotifications
import io.github.bonfiglioalessio.openlauncher.data.notification.NotificationPreviewStore
import io.github.bonfiglioalessio.openlauncher.data.widget.WidgetProviderItem
import io.github.bonfiglioalessio.openlauncher.service.ScreenLockAccessibilityService
import io.github.bonfiglioalessio.openlauncher.ui.components.AccessibilityDisclosureDialog
import io.github.bonfiglioalessio.openlauncher.ui.components.AppActionModal
import io.github.bonfiglioalessio.openlauncher.ui.components.ChangeIconSheet
import io.github.bonfiglioalessio.openlauncher.ui.components.RenameAppSheet
import io.github.bonfiglioalessio.openlauncher.ui.components.AppRow
import io.github.bonfiglioalessio.openlauncher.ui.components.ClockBatteryHeader
import io.github.bonfiglioalessio.openlauncher.ui.components.FolderRow
import io.github.bonfiglioalessio.openlauncher.ui.components.GeminiBar
import io.github.bonfiglioalessio.openlauncher.ui.components.HomeGlanceSection
import io.github.bonfiglioalessio.openlauncher.ui.components.HomeSearchBar
import io.github.bonfiglioalessio.openlauncher.ui.components.HomeWidgetCarousel
import io.github.bonfiglioalessio.openlauncher.ui.components.LocalIconPackKey
import io.github.bonfiglioalessio.openlauncher.ui.components.MediaPlayerWidget
import io.github.bonfiglioalessio.openlauncher.ui.components.NiagaraBottomSheet
import io.github.bonfiglioalessio.openlauncher.ui.components.NiagaraWaveRail
import io.github.bonfiglioalessio.openlauncher.ui.components.QuickChipsRow
import io.github.bonfiglioalessio.openlauncher.ui.theme.HomeTextColorDim
import io.github.bonfiglioalessio.openlauncher.ui.theme.LocalOverlayText
import io.github.bonfiglioalessio.openlauncher.ui.theme.WallpaperTextShadow
import io.github.bonfiglioalessio.openlauncher.util.AppIconCache
import io.github.bonfiglioalessio.openlauncher.util.AppLauncher
import io.github.bonfiglioalessio.openlauncher.util.BUILTIN_OUTLINE_ICON_PACK
import io.github.bonfiglioalessio.openlauncher.util.BottomBarMode
import io.github.bonfiglioalessio.openlauncher.util.HomeSwipeAction
import io.github.bonfiglioalessio.openlauncher.util.HorizontalSwipeDirection
import io.github.bonfiglioalessio.openlauncher.util.IconPackManager
import io.github.bonfiglioalessio.openlauncher.util.SwipeDirection
import io.github.bonfiglioalessio.openlauncher.util.SwipeThresholdTracker
import io.github.bonfiglioalessio.openlauncher.util.WebSearchEngine
import io.github.bonfiglioalessio.openlauncher.util.expandNotificationDrawer
import io.github.bonfiglioalessio.openlauncher.util.insertCalendarEvent
import io.github.bonfiglioalessio.openlauncher.util.openAppInfo
import io.github.bonfiglioalessio.openlauncher.util.openCalendarEvent
import io.github.bonfiglioalessio.openlauncher.util.openGeminiApp
import io.github.bonfiglioalessio.openlauncher.util.openGeminiText
import io.github.bonfiglioalessio.openlauncher.util.openGeminiVoice
import io.github.bonfiglioalessio.openlauncher.util.openSearch
import io.github.bonfiglioalessio.openlauncher.util.resolveHomeSwipeAction
import io.github.bonfiglioalessio.openlauncher.util.showToast
import io.github.bonfiglioalessio.openlauncher.util.startSystemIntentSender
import io.github.bonfiglioalessio.openlauncher.util.toggleTorch
import io.github.bonfiglioalessio.openlauncher.util.uninstallApp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import io.github.bonfiglioalessio.openlauncher.ui.theme.LocalHomeDarkText
import io.github.bonfiglioalessio.openlauncher.ui.theme.LightWallpaperOverlayText
import io.github.bonfiglioalessio.openlauncher.ui.theme.WallpaperOverlayText
import io.github.bonfiglioalessio.openlauncher.ui.components.LocalInvertOutlineIcons

@Composable
fun HomeScreen(
    onNavigateToSettings: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val uiMode by viewModel.uiMode.collectAsStateWithLifecycle()
    val appIndex by viewModel.appIndex.collectAsStateWithLifecycle()
    val homeEntries by viewModel.homeEntries.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val folderAppsByFolderId by viewModel.folderAppsByFolderId.collectAsStateWithLifecycle()
    val folderIdsByAppKey by viewModel.folderIdsByAppKey.collectAsStateWithLifecycle()
    val favoriteKeys by viewModel.favoriteKeys.collectAsStateWithLifecycle()
    val hiddenAppKeys by viewModel.hiddenAppKeys.collectAsStateWithLifecycle()
    val homePrefs by viewModel.homePrefs.collectAsStateWithLifecycle()
    val mediaState by viewModel.mediaState.collectAsStateWithLifecycle()
    val notificationPreviews by viewModel.notificationPreviews.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val searchSuggestions by viewModel.searchSuggestions.collectAsStateWithLifecycle()
    val filteredApps by viewModel.filteredApps.collectAsStateWithLifecycle()
    val allApps by viewModel.allApps.collectAsStateWithLifecycle()
    val todoTasks by viewModel.todoTasks.collectAsStateWithLifecycle()
    val calendarEvents by viewModel.calendarEvents.collectAsStateWithLifecycle()
    val hasCalendarPermission by viewModel.hasCalendarPermission.collectAsStateWithLifecycle()
    val hubNotifications by viewModel.hubNotifications.collectAsStateWithLifecycle()
    val resolvedQuickChips by viewModel.resolvedQuickChips.collectAsStateWithLifecycle()
    val resolvedHomeWidgets by viewModel.resolvedHomeWidgets.collectAsStateWithLifecycle()
    val widgetController = LocalWidgetActionController.current

    var modalApp by remember { mutableStateOf<AppInfo?>(null) }
    var modalFolderContextId by remember { mutableStateOf<Long?>(null) }
    var openFolderId by remember { mutableStateOf<Long?>(null) }
    var editingFolderId by remember { mutableStateOf<Long?>(null) }
    var addToFolderApp by remember { mutableStateOf<AppInfo?>(null) }
    var renameApp by remember { mutableStateOf<AppInfo?>(null) }
    var changeIconApp by remember { mutableStateOf<AppInfo?>(null) }
    var activeIconPackKey by remember { mutableStateOf(AppIconCache.activeIconPackPackage()) }
    var nowMillis by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var isTorchOn by remember { mutableStateOf(false) }
    var showTodoEditor by remember { mutableStateOf(false) }
    var editingTodoTask by remember { mutableStateOf<TodoTask?>(null) }
    var todoInitialDayMillis by remember { mutableStateOf<Long?>(null) }
    var todoEditorInitialKind by remember { mutableStateOf(EditorEntryKind.TODO) }
    var showEditQuickChips by remember { mutableStateOf(false) }
    var showEditWidgets by remember { mutableStateOf(false) }
    var widgetProviders by remember { mutableStateOf<List<WidgetProviderItem>>(emptyList()) }
    var isLoadingWidgetProviders by remember { mutableStateOf(false) }
    var carouselBounds by remember { mutableStateOf(Rect.Zero) }
    var showAccessibilityDisclosure by remember { mutableStateOf(false) }

    LaunchedEffect(showEditWidgets) {
        if (showEditWidgets) {
            isLoadingWidgetProviders = true
            widgetProviders = viewModel.loadWidgetProviders()
            isLoadingWidgetProviders = false
        }
    }

    LaunchedEffect(homePrefs.iconPackPackage) {
        val requested = homePrefs.iconPackPackage?.trim()?.takeIf { it.isNotEmpty() }
        if (requested == AppIconCache.activeIconPackPackage()) {
            activeIconPackKey = requested
            return@LaunchedEffect
        }
        if (requested == BUILTIN_OUTLINE_ICON_PACK) {
            AppIconCache.setBuiltInOutlineMode()
            activeIconPackKey = BUILTIN_OUTLINE_ICON_PACK
            return@LaunchedEffect
        }
        val loadedPack = IconPackManager.loadIconPack(context, requested)
        AppIconCache.setActiveIconPack(loadedPack)
        activeIconPackKey = loadedPack?.packageName
    }

    LaunchedEffect(homePrefs.showNotificationPreviews) {
        NotificationPreviewStore.setEnabled(homePrefs.showNotificationPreviews)
    }

    val needsHubSync = (homePrefs.showQuickChips && homePrefs.quickChips.any { it == QuickChip.Action(QuickChipAction.HUB) }) ||
        uiMode is HomeUiMode.NotificationHub
    LaunchedEffect(needsHubSync) {
        NotificationPreviewStore.setHubEnabled(needsHubSync)
    }

    DisposableEffect(context, lifecycleOwner) {
        val timeReceiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                nowMillis = System.currentTimeMillis()
            }
        }
        val timeFilter = IntentFilter().apply {
            addAction(Intent.ACTION_TIME_TICK)
            addAction(Intent.ACTION_TIME_CHANGED)
            addAction(Intent.ACTION_TIMEZONE_CHANGED)
        }
        var receiverRegistered = false
        fun startSignals() {
            if (!receiverRegistered) {
                context.registerReceiver(timeReceiver, timeFilter)
                receiverRegistered = true
            }
            nowMillis = System.currentTimeMillis()
            viewModel.startCalendarObserver()
        }
        fun stopSignals() {
            if (receiverRegistered) {
                runCatching { context.unregisterReceiver(timeReceiver) }
                receiverRegistered = false
            }
            viewModel.stopCalendarObserver()
        }

        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            startSignals()
        }
        NotificationPreviewStore.setHomeActive(
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        )
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    NotificationPreviewStore.setHomeActive(true)
                    startSignals()
                }
                Lifecycle.Event.ON_RESUME -> {
                    nowMillis = System.currentTimeMillis()
                    viewModel.refreshCalendar()
                }
                Lifecycle.Event.ON_STOP -> {
                    NotificationPreviewStore.setHomeActive(false)
                    stopSignals()
                }
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            NotificationPreviewStore.setHomeActive(false)
            stopSignals()
        }
    }

    // Manage immersive status & navigation bars cleanly without touching settings screens
    val showSystemStatusBar = uiMode is HomeUiMode.Search ||
        uiMode is HomeUiMode.RecentInstalls ||
        uiMode is HomeUiMode.Timeline ||
        uiMode is HomeUiMode.NotificationHub
    val darkSystemBarIcons = LocalHomeDarkText.current && !showSystemStatusBar
    DisposableEffect(showSystemStatusBar, homePrefs.hideStatusBar, homePrefs.hideNavBar, darkSystemBarIcons) {
        val window = (context as? Activity)?.window
        if (window != null) {
            val controller = WindowCompat.getInsetsController(window, view)
            // Dark icons over a light wallpaper; overlays add a dark scrim, so they keep light icons.
            controller.isAppearanceLightStatusBars = darkSystemBarIcons
            controller.isAppearanceLightNavigationBars = darkSystemBarIcons
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            val shouldHideStatus = homePrefs.hideStatusBar && !showSystemStatusBar
            val shouldHideNav = homePrefs.hideNavBar
            if (shouldHideStatus) {
                controller.hide(WindowInsetsCompat.Type.statusBars())
            } else {
                controller.show(WindowInsetsCompat.Type.statusBars())
            }
            if (shouldHideNav) {
                controller.hide(WindowInsetsCompat.Type.navigationBars())
            } else {
                controller.show(WindowInsetsCompat.Type.navigationBars())
            }
        }
        onDispose { }
    }

    LaunchedEffect(Unit) {
        MainActivity.homePressed.collect {
            modalApp = null
            modalFolderContextId = null
            openFolderId = null
            editingFolderId = null
            addToFolderApp = null
            showTodoEditor = false
            showEditQuickChips = false
            showEditWidgets = false
            keyboardController?.hide()
            viewModel.returnHome()
        }
    }

    DisposableEffect(lifecycleOwner, homePrefs.showMediaWidget) {
        if (homePrefs.showMediaWidget &&
            lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        ) {
            viewModel.startMediaMonitor()
        } else {
            viewModel.stopMediaMonitor()
        }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> if (homePrefs.showMediaWidget) viewModel.startMediaMonitor()
                Lifecycle.Event.ON_RESUME -> {
                    viewModel.refreshAppsOnResume()
                    viewModel.reconcileHomeWidgets()
                }
                Lifecycle.Event.ON_STOP -> viewModel.stopMediaMonitor()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopMediaMonitor()
        }
    }

    // Pre-warm Home app & top-4 folder preview icons immediately, then warm all drawer icons in one IO pass
    LaunchedEffect(homeEntries, appIndex, activeIconPackKey) {
        if (homeEntries.isEmpty() && appIndex.flatRows.isEmpty()) return@LaunchedEffect
        val sizePx = with(density) { 32.dp.roundToPx() }
        val densityDpi = context.resources.displayMetrics.densityDpi
        val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
        val packageManager = context.packageManager
        withContext(Dispatchers.IO) {
            val homeAppsToWarm = buildList {
                homeEntries.forEach { entry ->
                    when (entry) {
                        is HomeEntry.App -> add(entry.appInfo)
                        is HomeEntry.Folder -> addAll(entry.apps.take(4))
                    }
                }
            }.distinctBy { it.appKey }
            homeAppsToWarm.forEach { resolved ->
                AppIconCache.loadIcon(
                    launcherApps = launcherApps,
                    packageName = resolved.packageName,
                    activityClassName = resolved.activityClassName,
                    userHandle = resolved.userHandle,
                    userSerialNumber = resolved.userSerialNumber,
                    sizePx = sizePx,
                    densityDpi = densityDpi,
                    packageManager = packageManager,
                    appLabel = resolved.systemLabel,
                    iconOverrideId = resolved.iconOverrideId,
                )
            }
            delay(250)
            val allDrawerApps = appIndex.flatRows.mapNotNull {
                when (it) {
                    is AlphabetListRow.App -> it.app
                    is AlphabetListRow.WorkApp -> it.app
                    is AlphabetListRow.PrivateApp -> it.app
                    else -> null
                }
            }
            AppIconCache.prewarmAll(
                launcherApps = launcherApps,
                apps = allDrawerApps,
                sizePx = sizePx,
                densityDpi = densityDpi,
                packageManager = packageManager,
            )
        }
    }

    val launchApp: (AppInfo, Boolean) -> Unit = { app, fromSearch ->
        val ok = AppLauncher.launch(context, app.packageName, app.activityClassName, app.userHandle)
        if (ok) {
            if (fromSearch) viewModel.recordSearchLaunch(app)
            viewModel.returnHome()
        } else {
            context.showToast(context.getString(R.string.app_not_found))
        }
    }

    val showHomeContent = uiMode is HomeUiMode.Home ||
        (uiMode is HomeUiMode.AlphabetScrubbing && (uiMode as HomeUiMode.AlphabetScrubbing).entry == RailEntry.Favorites)
    val homeAlphaState = animateFloatAsState(
        targetValue = if (showHomeContent) 1f else 0f,
        animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        label = "homeAlpha",
    )
    val homeScaleState = animateFloatAsState(
        targetValue = if (showHomeContent) 1f else 0.94f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "homeScale",
    )
    val homeOffsetYPx = with(density) { (-16).dp.toPx() }
    val homeOffsetYState = animateFloatAsState(
        targetValue = if (uiMode is HomeUiMode.Search) homeOffsetYPx else 0f,
        animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing),
        label = "homeOffsetY",
    )

    val currentUiMode by rememberUpdatedState(uiMode)
    val currentOnHorizontalSwipe by rememberUpdatedState<(HorizontalSwipeDirection) -> Unit> { direction ->
        val raw = when (direction) {
            HorizontalSwipeDirection.RIGHT -> homePrefs.swipeRightAction
            HorizontalSwipeDirection.LEFT -> homePrefs.swipeLeftAction
        }
        val action = resolveHomeSwipeAction(
            direction = direction,
            configured = HomeSwipeAction.fromStorageValue(raw),
            leftHandMode = homePrefs.leftHandMode,
        )
        when (action) {
            HomeSwipeAction.AllApps -> viewModel.openAlphabetList()
            is HomeSwipeAction.LaunchApp -> {
                val target = viewModel.resolveAppByKey(action.appKey)
                if (target != null) {
                    launchApp(target, false)
                } else {
                    context.showToast(context.getString(R.string.app_not_found))
                }
            }
            HomeSwipeAction.None,
            HomeSwipeAction.Default -> Unit
        }
    }
    val swipeThresholdPx = with(density) { 40.dp.toPx() }
    val nestedSwipeTracker = remember(swipeThresholdPx) { SwipeThresholdTracker(swipeThresholdPx) }
    LaunchedEffect(uiMode) {
        if (uiMode is HomeUiMode.Home) {
            nestedSwipeTracker.reset()
        }
    }
    val homeNestedScroll = remember(nestedSwipeTracker) {
        object : NestedScrollConnection {
            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                if (currentUiMode is HomeUiMode.Home && source == NestedScrollSource.UserInput) {
                    when (nestedSwipeTracker.onDelta(available.y)) {
                        SwipeDirection.UP -> {
                            viewModel.openSearch()
                            return available
                        }
                        SwipeDirection.DOWN -> {
                            context.expandNotificationDrawer()
                            return available
                        }
                        null -> Unit
                    }
                }
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                nestedSwipeTracker.reset()
                return Velocity.Zero
            }
        }
    }

    val dimAlpha = (homePrefs.wallpaperDimPercent.coerceIn(0, 70)) / 100f
    val bottomBarMode = BottomBarMode.fromId(homePrefs.bottomBarMode)
    val webSearchEngine = WebSearchEngine.fromId(homePrefs.webSearchEngine)
    val homeDarkText = LocalHomeDarkText.current
    CompositionLocalProvider(
        LocalIconPackKey provides activeIconPackKey,
        LocalOverlayText provides if (homeDarkText) LightWallpaperOverlayText else WallpaperOverlayText,
        LocalInvertOutlineIcons provides homeDarkText,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .then(
                    if (dimAlpha > 0f) Modifier.background(Color.Black.copy(alpha = dimAlpha))
                    else Modifier
                ),
        ) {
        // 1. Immersive Wallpaper-First Home Layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = homeAlphaState.value
                    val s = homeScaleState.value
                    scaleX = s
                    scaleY = s
                    translationY = homeOffsetYState.value
                }
                .then(
                    if (!showHomeContent) {
                        Modifier.clearAndSetSemantics { hideFromAccessibility() }
                    } else {
                        Modifier
                    }
                )
                .pointerInput(showHomeContent) {
                    if (!showHomeContent) {
                        awaitPointerEventScope {
                            while (true) {
                                val event = awaitPointerEvent(PointerEventPass.Initial)
                                event.changes.forEach { it.consume() }
                            }
                        }
                    }
                }
                .pointerInput(swipeThresholdPx) {
                    var totalDx = 0f
                    var totalDy = 0f
                    var triggered = false
                    var startedInCarousel = false
                    detectDragGestures(
                        onDragStart = { startOffset ->
                            totalDx = 0f
                            totalDy = 0f
                            triggered = false
                            startedInCarousel = carouselBounds != Rect.Zero && carouselBounds.contains(startOffset)
                        },
                        onDrag = { change, dragAmount ->
                            if (triggered || startedInCarousel || change.isConsumed || currentUiMode !is HomeUiMode.Home) {
                                return@detectDragGestures
                            }
                            totalDx += dragAmount.x
                            totalDy += dragAmount.y
                            val absX = abs(totalDx)
                            val absY = abs(totalDy)
                            if (maxOf(absX, absY) >= swipeThresholdPx) {
                                triggered = true
                                change.consume()
                                if (absY >= absX) {
                                    if (totalDy > 0f) context.expandNotificationDrawer()
                                    else viewModel.openSearch()
                                } else {
                                    val direction = if (totalDx > 0f) {
                                        HorizontalSwipeDirection.RIGHT
                                    } else {
                                        HorizontalSwipeDirection.LEFT
                                    }
                                    currentOnHorizontalSwipe(direction)
                                }
                            }
                        },
                    )
                }
                .pointerInput(homePrefs.doubleTapToLock) {
                    if (homePrefs.doubleTapToLock) {
                        detectTapGestures(
                            onDoubleTap = { tapOffset ->
                                if (currentUiMode is HomeUiMode.Home &&
                                    (carouselBounds == Rect.Zero || !carouselBounds.contains(tapOffset))
                                ) {
                                    if (!ScreenLockAccessibilityService.lockScreen()) {
                                        showAccessibilityDisclosure = true
                                    }
                                }
                            },
                        )
                    }
                },
        ) {
            val showBottomBar = bottomBarMode != BottomBarMode.NONE
            val showMedia = homePrefs.showMediaWidget && mediaState != null
            val showChipsBar = homePrefs.showQuickChips && resolvedQuickChips.isNotEmpty()
            var lastMediaState by remember { mutableStateOf<MediaPlaybackState?>(null) }
            if (mediaState != null) {
                lastMediaState = mediaState
            }
            val bottomListPadding = 32.dp +
                (if (showMedia) 84.dp else 0.dp) +
                (if (showChipsBar) 48.dp else 0.dp) +
                (if (showBottomBar) 68.dp else 0.dp)

            val upcomingItem = remember(homePrefs.showHomeWidgets, todoTasks, calendarEvents, nowMillis) {
                if (homePrefs.showHomeWidgets) pickUpcomingGlanceItem(todoTasks, calendarEvents, nowMillis)
                else null
            }
            val hasUpcomingCard = upcomingItem != null
            val hasTodoCard = homePrefs.showHomeWidgets && if (upcomingItem is UpcomingGlanceItem.Task) {
                todoTasks.any { it.id != upcomingItem.task.id }
            } else {
                todoTasks.isNotEmpty()
            }
            val hasGlanceContent = hasUpcomingCard || hasTodoCard
            val carouselHeight = remember(homePrefs.widgetCarouselHeight) {
                WidgetCarouselHeight.fromId(homePrefs.widgetCarouselHeight)
            }
            val hostManager = viewModel.widgetHostManager
            val hasCarouselWidgets = resolvedHomeWidgets.isNotEmpty() && hostManager != null
            val topSpacerFraction = when {
                hasCarouselWidgets -> when (carouselHeight) {
                    WidgetCarouselHeight.COMPACT -> 0.17f
                    WidgetCarouselHeight.MEDIUM -> 0.13f
                    WidgetCarouselHeight.LARGE -> 0.09f
                }
                hasUpcomingCard && hasTodoCard -> 0.16f
                hasUpcomingCard || hasTodoCard -> 0.19f
                else -> 0.24f
            }

            val startPad = if (homePrefs.showAlphabetOnHome && homePrefs.leftHandMode) 40.dp else 24.dp
            val endPad = if (homePrefs.showAlphabetOnHome && !homePrefs.leftHandMode) 40.dp else 24.dp

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(start = startPad, end = endPad),
            ) {
                Spacer(modifier = Modifier.fillMaxHeight(topSpacerFraction))

                ClockBatteryHeader(
                    onClockClick = {
                        runCatching {
                            context.startActivity(
                                Intent(AlarmClock.ACTION_SHOW_ALARMS)
                                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            )
                        }
                    },
                    onDateClick = {
                        viewModel.openTimeline()
                    },
                    clockFontPreset = homePrefs.clockFontPreset,
                    clockFontCustomName = homePrefs.clockFontCustomName,
                    clockStyle = homePrefs.clockStyle,
                )

                if (hasCarouselWidgets) {
                    Spacer(modifier = Modifier.height(14.dp))
                    HomeWidgetCarousel(
                        hasGlanceContent = hasGlanceContent,
                        glanceContent = {
                            HomeGlanceSection(
                                upcomingItem = upcomingItem,
                                todoTasks = todoTasks,
                                nowMillis = nowMillis,
                                inCarousel = true,
                                onOpenTimeline = { viewModel.openTimeline() },
                                onOpenCalendarEvent = { item ->
                                    context.openCalendarEvent(
                                        eventId = item.event.eventId,
                                        startMillis = item.event.startMillis,
                                        endMillis = item.event.endMillis,
                                    )
                                },
                                onCompleteUpcomingTask = { task -> viewModel.toggleTodoTask(task) },
                                onToggleTask = { task -> viewModel.toggleTodoTask(task) },
                                onEditTask = { task ->
                                    editingTodoTask = task
                                    todoInitialDayMillis = null
                                    todoEditorInitialKind = EditorEntryKind.TODO
                                    showTodoEditor = true
                                },
                                onAddTask = {
                                    editingTodoTask = null
                                    todoInitialDayMillis = null
                                    todoEditorInitialKind = EditorEntryKind.TODO
                                    showTodoEditor = true
                                },
                                onClearDoneTasks = { viewModel.clearDoneTodoTasks() },
                            )
                        },
                        widgets = resolvedHomeWidgets,
                        hostManager = hostManager,
                        carouselHeight = carouselHeight,
                        monochromeTheme = homePrefs.widgetMonochromeTheme,
                        onOpenWidgetManager = { showEditWidgets = true },
                        onBoundsChanged = { carouselBounds = it },
                        dotsContentDescription = stringResource(R.string.edit_widgets_carousel_dots_cd),
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                } else if (hasGlanceContent) {
                    LaunchedEffect(Unit) { carouselBounds = Rect.Zero }
                    Spacer(modifier = Modifier.height(14.dp))
                    HomeGlanceSection(
                        upcomingItem = upcomingItem,
                        todoTasks = todoTasks,
                        nowMillis = nowMillis,
                        onOpenTimeline = { viewModel.openTimeline() },
                        onOpenCalendarEvent = { item ->
                            context.openCalendarEvent(
                                eventId = item.event.eventId,
                                startMillis = item.event.startMillis,
                                endMillis = item.event.endMillis,
                            )
                        },
                        onCompleteUpcomingTask = { task -> viewModel.toggleTodoTask(task) },
                        onToggleTask = { task -> viewModel.toggleTodoTask(task) },
                        onEditTask = { task ->
                            editingTodoTask = task
                            todoInitialDayMillis = null
                            todoEditorInitialKind = EditorEntryKind.TODO
                            showTodoEditor = true
                        },
                        onAddTask = {
                            editingTodoTask = null
                            todoInitialDayMillis = null
                            todoEditorInitialKind = EditorEntryKind.TODO
                            showTodoEditor = true
                        },
                        onClearDoneTasks = { viewModel.clearDoneTodoTasks() },
                    )
                    Spacer(modifier = Modifier.height(14.dp))
                } else {
                    LaunchedEffect(Unit) { carouselBounds = Rect.Zero }
                    Spacer(modifier = Modifier.height(24.dp))
                }

                if (homeEntries.isEmpty()) {
                    Text(
                        text = stringResource(R.string.home_empty_favorites),
                        style = MaterialTheme.typography.bodyMedium.copy(shadow = LocalOverlayText.current.shadow),
                        color = LocalOverlayText.current.textDim,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                    Text(
                        text = stringResource(R.string.home_empty_drawer_hint),
                        style = MaterialTheme.typography.bodySmall.copy(shadow = LocalOverlayText.current.shadow),
                        color = LocalOverlayText.current.textDim,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(bottom = bottomListPadding),
                        modifier = Modifier
                            .fillMaxWidth()
                            .nestedScroll(homeNestedScroll),
                    ) {
                        items(
                            items = homeEntries,
                            key = { it.stableKey },
                        ) { entry ->
                            when (entry) {
                                is HomeEntry.App -> {
                                    val resolved = entry.appInfo
                                    val notifCount = if (homePrefs.showNotificationPreviews) {
                                        notificationPreviews[resolved.appKey]?.count ?: 0
                                    } else {
                                        0
                                    }
                                    AppRow(
                                        app = resolved,
                                        notificationCount = notifCount,
                                        showLabel = homePrefs.showFavoriteLabels,
                                        onClick = { launchApp(resolved, false) },
                                        onLongClick = {
                                            modalFolderContextId = null
                                            modalApp = resolved
                                        },
                                        onSwipeAction = {
                                            modalFolderContextId = null
                                            modalApp = resolved
                                        },
                                        swipeDirection = if (homePrefs.leftHandMode) -1f else 1f,
                                    )
                                }

                                is HomeEntry.Folder -> {
                                    val folderNotifCount = aggregateFolderNotifications(
                                        folderApps = entry.apps,
                                        previews = notificationPreviews,
                                        showPreviews = homePrefs.showNotificationPreviews,
                                    )
                                    FolderRow(
                                        folder = entry,
                                        notificationCount = folderNotifCount,
                                        showLabel = homePrefs.showFavoriteLabels,
                                        onClick = { openFolderId = entry.id },
                                        onLongClick = { editingFolderId = entry.id },
                                        onSwipeAction = { editingFolderId = entry.id },
                                        swipeDirection = if (homePrefs.leftHandMode) -1f else 1f,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (homePrefs.showMediaWidget || showChipsBar || showBottomBar) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (showChipsBar) {
                        QuickChipsRow(
                            chips = resolvedQuickChips,
                            hubNotificationCount = hubNotifications.size,
                            isTorchOn = isTorchOn,
                            contentPadding = PaddingValues(horizontal = 24.dp),
                            onActionClick = { action ->
                                when (action) {
                                    QuickChipAction.ALL_APPS -> viewModel.openAlphabetList()
                                    QuickChipAction.TIMELINE -> viewModel.openTimeline()
                                    QuickChipAction.HUB -> viewModel.openNotificationHub()
                                    QuickChipAction.ADD_TODO -> {
                                        editingTodoTask = null
                                        todoInitialDayMillis = null
                                        todoEditorInitialKind = EditorEntryKind.TODO
                                        showTodoEditor = true
                                    }
                                    QuickChipAction.TORCH -> {
                                        val next = context.toggleTorch(!isTorchOn)
                                        if (next != null) {
                                            isTorchOn = next
                                        } else {
                                            context.showToast(context.getString(R.string.toast_no_torch))
                                        }
                                    }
                                    QuickChipAction.SEARCH -> viewModel.openSearch()
                                    QuickChipAction.SETTINGS -> {
                                        viewModel.returnHome()
                                        onNavigateToSettings()
                                    }
                                }
                            },
                            onAppClick = { app -> launchApp(app, false) },
                            onCustomizeChips = { showEditQuickChips = true },
                        )
                    }

                    AnimatedVisibility(
                        visible = showMedia,
                        enter = fadeIn(tween(180)) + slideInVertically(tween(200)) { it / 3 },
                        exit = fadeOut(tween(150)) + slideOutVertically(tween(180)) { it / 3 },
                        modifier = Modifier.padding(horizontal = 24.dp),
                    ) {
                        val activeMedia = mediaState ?: lastMediaState
                        if (activeMedia != null) {
                            MediaPlayerWidget(
                                state = activeMedia,
                                onPrevious = { viewModel.skipMediaPrevious() },
                                onTogglePlayPause = { viewModel.toggleMediaPlayPause() },
                                onNext = { viewModel.skipMediaNext() },
                                onOpenApp = { viewModel.openMediaApp(context) },
                            )
                        }
                    }

                    when (bottomBarMode) {
                        BottomBarMode.SEARCH -> HomeSearchBar(
                            onSearchClick = { viewModel.openSearch() },
                            onVoiceClick = { context.openGeminiVoice() },
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        BottomBarMode.GEMINI -> GeminiBar(
                            onAskClick = { context.openGeminiText() },
                            onVoiceClick = { context.openGeminiVoice() },
                            onLiveClick = { context.openGeminiApp() },
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                        BottomBarMode.NONE -> Unit
                    }
                }
            }
        }

        // 2. Alphabet Scrubbing & Scrollable A-Z List Overlay
        val isAlphabetActive = uiMode is HomeUiMode.AlphabetScrubbing || uiMode is HomeUiMode.AlphabetBrowse
        val isAlphabetVisible = uiMode is HomeUiMode.AlphabetBrowse ||
            (uiMode is HomeUiMode.AlphabetScrubbing && (uiMode as HomeUiMode.AlphabetScrubbing).entry != RailEntry.Favorites)
        var lastAlphabetMode by remember { mutableStateOf<HomeUiMode>(HomeUiMode.AlphabetBrowse()) }
        if (isAlphabetVisible) {
            lastAlphabetMode = uiMode
        }
        AnimatedVisibility(
            visible = isAlphabetVisible,
            enter = fadeIn(tween(180, easing = FastOutSlowInEasing)) +
                scaleIn(tween(210, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                scaleOut(tween(200, easing = FastOutSlowInEasing), targetScale = 0.96f),
        ) {
            AlphabetOverlay(
                mode = if (isAlphabetVisible) uiMode else lastAlphabetMode,
                isActive = isAlphabetActive,
                appIndex = appIndex,
                leftHandMode = homePrefs.leftHandMode,
                onAppClick = { launchApp(it, false) },
                onAppLongClick = { modalApp = it },
                onOpenRecentInstalls = { viewModel.openRecentInstalls() },
                onOpenSettings = {
                    viewModel.returnHome()
                    onNavigateToSettings()
                },
                onReturnHome = { viewModel.returnHome() },
                onOpenSearch = { viewModel.openSearch() },
                onSetPrivateSpaceLocked = { locked -> viewModel.setPrivateSpaceLocked(locked) },
                onOpenPrivateSpaceSettings = {
                    context.startSystemIntentSender(viewModel.privateSpaceSettingsIntent())
                },
            )
        }

        // 3. GPU-Driven Wave Alphabet Rail (optionally visible on Home, always touchable on edge)
        if (uiMode !is HomeUiMode.Search &&
            uiMode !is HomeUiMode.RecentInstalls &&
            uiMode !is HomeUiMode.Timeline &&
            uiMode !is HomeUiMode.NotificationHub
        ) {
            val isScrubbing = uiMode is HomeUiMode.AlphabetScrubbing
            val isAlphabetBrowse = uiMode is HomeUiMode.AlphabetBrowse
            val activeEntry = (uiMode as? HomeUiMode.AlphabetScrubbing)?.entry
            val isRailVisible = homePrefs.showAlphabetOnHome || isAlphabetBrowse || isScrubbing
            val currentRailEntry = when (val mode = uiMode) {
                HomeUiMode.Home -> RailEntry.Favorites
                is HomeUiMode.AlphabetScrubbing -> mode.entry
                is HomeUiMode.AlphabetBrowse -> when {
                    mode.scrollToLauncherFooter -> RailEntry.Launcher
                    mode.scrollToWorkSection && appIndex.workHeaderRowIndex != null -> RailEntry.Work
                    mode.scrollToPrivateSection && appIndex.privateHeaderRowIndex != null -> RailEntry.Private
                    mode.targetSection != null -> RailEntry.Letter(mode.targetSection)
                    else -> appIndex.railEntries.firstOrNull {
                        it is RailEntry.Letter || it is RailEntry.Work || it is RailEntry.Private
                    }
                        ?: RailEntry.Favorites
                }
                else -> null
            }

            NiagaraWaveRail(
                entries = appIndex.railEntries,
                isVisible = isRailVisible,
                isScrubbing = isScrubbing,
                activeEntry = activeEntry,
                leftHandMode = homePrefs.leftHandMode,
                onScrubStart = { viewModel.startScrubbing(it) },
                onScrubMove = { viewModel.updateScrubbing(it) },
                onScrubEnd = { viewModel.endScrubbing() },
                allowSystemBackGesture = isAlphabetBrowse,
                restingAlpha = if (!isAlphabetBrowse && !isScrubbing) 0.58f else 0.78f,
                isOnHome = uiMode is HomeUiMode.Home,
                restingPositionPercent = homePrefs.alphabetRailPositionPercent,
                currentEntry = currentRailEntry,
                onAccessibilitySelect = { viewModel.jumpToRailEntry(it) },
                modifier = Modifier
                    .align(if (homePrefs.leftHandMode) Alignment.CenterStart else Alignment.CenterEnd),
            )
        }

        // 4. Recent Installs Overlay
        AnimatedVisibility(
            visible = uiMode is HomeUiMode.RecentInstalls,
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                scaleOut(tween(180, easing = FastOutSlowInEasing), targetScale = 0.96f),
        ) {
            // Dark-scrim overlay: keep the white wallpaper text even on light wallpapers.
            CompositionLocalProvider(
                LocalOverlayText provides WallpaperOverlayText,
                LocalInvertOutlineIcons provides false,
            ) {
                RecentInstallsOverlay(
                    recentApps = appIndex.recentInstalls,
                    onAppClick = { launchApp(it, false) },
                    onAppLongClick = { modalApp = it },
                    onBack = { viewModel.closeRecentInstalls() },
                )
            }
        }

        // 5. Search Overlay
        AnimatedVisibility(
            visible = uiMode is HomeUiMode.Search,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInVertically(tween(240, easing = FastOutSlowInEasing)) { it / 12 } +
                scaleIn(tween(240, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                slideOutVertically(tween(200, easing = FastOutSlowInEasing)) { it / 14 } +
                scaleOut(tween(200, easing = FastOutSlowInEasing), targetScale = 0.96f),
        ) {
            // Dark-scrim overlay: keep the white wallpaper text even on light wallpapers.
            CompositionLocalProvider(
                LocalOverlayText provides WallpaperOverlayText,
                LocalInvertOutlineIcons provides false,
            ) {
                SearchOverlay(
                    query = searchQuery,
                    suggestions = searchSuggestions,
                    filteredApps = filteredApps,
                    hiddenAppKeys = hiddenAppKeys,
                    onQueryChange = { viewModel.updateSearchQuery(it) },
                    onAppClick = { launchApp(it, true) },
                    onAppLongClick = { modalApp = it },
                    onClose = { viewModel.closeSearch() },
                    webSearchEngineLabel = webSearchEngine.label,
                    onWebSearch = { q ->
                        context.openSearch(q, webSearchEngine)
                        viewModel.closeSearch()
                    },
                    onQuickAddTodo = { rawTodo, scheduledAt, allDay ->
                        viewModel.addTodoTask(rawTodo, scheduledAt, allDay)
                        viewModel.closeSearch()
                    },
                )
            }
        }

        // 5b. Timeline Overlay
        AnimatedVisibility(
            visible = uiMode is HomeUiMode.Timeline,
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                scaleOut(tween(180, easing = FastOutSlowInEasing), targetScale = 0.96f),
        ) {
            // Dark-scrim overlay: keep the white wallpaper text even on light wallpapers.
            CompositionLocalProvider(
                LocalOverlayText provides WallpaperOverlayText,
                LocalInvertOutlineIcons provides false,
            ) {
                TimelineOverlay(
                    todoTasks = todoTasks,
                    calendarEvents = calendarEvents,
                    hasCalendarPermission = hasCalendarPermission,
                    nowMillis = nowMillis,
                    onCalendarPermissionGranted = {
                        viewModel.startCalendarObserver()
                        viewModel.refreshCalendar()
                    },
                    onEnsureWindow = { start, end -> viewModel.ensureCalendarWindow(start, end) },
                    onAddTask = { dayMillis ->
                        editingTodoTask = null
                        todoInitialDayMillis = dayMillis
                        todoEditorInitialKind = EditorEntryKind.EVENT
                        showTodoEditor = true
                    },
                    onToggleTask = { task -> viewModel.toggleTodoTask(task) },
                    onEditTask = { task ->
                        editingTodoTask = task
                        todoInitialDayMillis = null
                        todoEditorInitialKind = EditorEntryKind.TODO
                        showTodoEditor = true
                    },
                    onOpenCalendarEvent = { event ->
                        context.openCalendarEvent(
                            eventId = event.eventId,
                            startMillis = event.startMillis,
                            endMillis = event.endMillis,
                        )
                    },
                    onClose = { viewModel.returnHome() },
                )
            }
        }

        // 5c. Notification Hub Overlay
        AnimatedVisibility(
            visible = uiMode is HomeUiMode.NotificationHub,
            enter = fadeIn(tween(200, easing = FastOutSlowInEasing)) +
                scaleIn(tween(220, easing = FastOutSlowInEasing), initialScale = 0.96f),
            exit = fadeOut(tween(160, easing = FastOutSlowInEasing)) +
                scaleOut(tween(180, easing = FastOutSlowInEasing), targetScale = 0.96f),
        ) {
            // Dark-scrim overlay: keep the white wallpaper text even on light wallpapers.
            CompositionLocalProvider(
                LocalOverlayText provides WallpaperOverlayText,
                LocalInvertOutlineIcons provides false,
            ) {
                NotificationHubOverlay(
                    notifications = hubNotifications,
                    mutedPackages = homePrefs.mutedHubPackages,
                    allApps = allApps,
                    onOpenNotificationApp = { item ->
                        val resolvedApp = viewModel.resolveAppByKey(item.appKey)
                        if (resolvedApp != null) {
                            launchApp(resolvedApp, false)
                        } else {
                            val fallbackIntent = context.packageManager
                                .getLaunchIntentForPackage(item.packageName)
                                ?.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            if (fallbackIntent != null) {
                                runCatching { context.startActivity(fallbackIntent) }
                                viewModel.returnHome()
                            } else {
                                context.showToast(context.getString(R.string.app_not_found))
                            }
                        }
                    },
                    onDismissNotification = { key -> viewModel.dismissHubNotification(key) },
                    onClearAll = { viewModel.dismissAllHubNotifications() },
                    onMutePackage = { pkg, appLabel ->
                        viewModel.setHubPackageMuted(pkg, muted = true)
                        context.showToast(context.getString(R.string.hub_mute_toast, appLabel))
                    },
                    onUnmutePackage = { pkg -> viewModel.setHubPackageMuted(pkg, muted = false) },
                    onClose = { viewModel.returnHome() },
                )
            }
        }

        // 6. Shared Niagara-Style 3-Action App Modal
        val activeModalApp = modalApp
        if (activeModalApp != null) {
            val activeContextFolderId = modalFolderContextId
            AppActionModal(
                app = activeModalApp,
                isFavorite = activeModalApp.appKey in favoriteKeys,
                onToggleFavorite = { viewModel.toggleFavorite(activeModalApp) },
                isHidden = activeModalApp.appKey in hiddenAppKeys,
                onToggleHidden = {
                    viewModel.setAppHidden(
                        app = activeModalApp,
                        hidden = activeModalApp.appKey !in hiddenAppKeys,
                    )
                },
                onAddToFolder = if (!activeModalApp.isPrivateSpace) {
                    { addToFolderApp = activeModalApp }
                } else {
                    null
                },
                onRename = if (!activeModalApp.isPrivateSpace) {
                    { renameApp = activeModalApp }
                } else {
                    null
                },
                onChangeIcon = if (!activeModalApp.isPrivateSpace) {
                    { changeIconApp = activeModalApp }
                } else {
                    null
                },
                onRemoveFromFolder = if (activeContextFolderId != null && !activeModalApp.isPrivateSpace) {
                    { viewModel.removeAppFromFolder(activeContextFolderId, activeModalApp) }
                } else {
                    null
                },
                onAppInfo = {
                    context.openAppInfo(
                        packageName = activeModalApp.packageName,
                        activityClassName = activeModalApp.activityClassName,
                        userHandle = activeModalApp.userHandle,
                    )
                },
                onUninstall = {
                    context.uninstallApp(
                        packageName = activeModalApp.packageName,
                        userHandle = activeModalApp.userHandle,
                    )
                },
                onDismiss = {
                    modalApp = null
                    modalFolderContextId = null
                },
            )
        }

        // 6b. Home Folder Popup Sheet
        val activePopupFolder = openFolderId?.let { id ->
            homeEntries.filterIsInstance<HomeEntry.Folder>().firstOrNull { it.id == id }
        }
        LaunchedEffect(openFolderId, activePopupFolder) {
            if (openFolderId != null && activePopupFolder == null) {
                openFolderId = null
            }
        }
        if (activePopupFolder != null) {
            NiagaraBottomSheet(onDismiss = { openFolderId = null }) {
                CompositionLocalProvider(LocalIconPackKey provides activeIconPackKey) {
                    FolderPopupSheet(
                        folder = activePopupFolder,
                        notificationPreviews = notificationPreviews,
                        showNotificationPreviews = homePrefs.showNotificationPreviews,
                        onAppClick = { app ->
                            openFolderId = null
                            launchApp(app, false)
                        },
                        onAppLongClick = { app ->
                            openFolderId = null
                            modalFolderContextId = activePopupFolder.id
                            modalApp = app
                        },
                        onEditFolder = {
                            openFolderId = null
                            editingFolderId = activePopupFolder.id
                        },
                        onDismiss = { openFolderId = null },
                    )
                }
            }
        }

        // 6c. Edit Folder Sheet
        val activeEditingFolder = editingFolderId?.let { id ->
            folders.firstOrNull { it.id == id }
        }
        LaunchedEffect(editingFolderId, activeEditingFolder) {
            if (editingFolderId != null && activeEditingFolder == null) {
                editingFolderId = null
            }
        }
        if (activeEditingFolder != null) {
            val folderFallbackName = stringResource(R.string.folder_default_name)
            val rawFolderApps = folderAppsByFolderId[activeEditingFolder.id].orEmpty()
            NiagaraBottomSheet(
                onDismiss = { editingFolderId = null },
                sheetGesturesEnabled = false,
            ) {
                CompositionLocalProvider(LocalIconPackKey provides activeIconPackKey) {
                    key(activeEditingFolder.id) {
                        EditFolderSheet(
                            isNewFolder = false,
                            initialName = activeEditingFolder.name,
                            initialApps = rawFolderApps,
                            allApps = allApps,
                            onSave = { name, apps ->
                                viewModel.updateFolder(
                                    folderId = activeEditingFolder.id,
                                    name = name,
                                    apps = apps,
                                    fallbackName = folderFallbackName,
                                )
                                editingFolderId = null
                            },
                            onUngroup = {
                                viewModel.ungroupFolder(activeEditingFolder.id)
                                editingFolderId = null
                            },
                            onDelete = {
                                viewModel.deleteFolder(activeEditingFolder.id)
                                editingFolderId = null
                            },
                            onDismiss = { editingFolderId = null },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }
        }

        // 6c'. Rename App Sheet
        val activeRenameApp = renameApp
        if (activeRenameApp != null) {
            RenameAppSheet(
                app = activeRenameApp,
                onSave = { label -> viewModel.setCustomAppLabel(activeRenameApp, label) },
                onDismiss = { renameApp = null },
            )
        }

        // 6c''. Change Icon Sheet
        val activeChangeIconApp = changeIconApp
        if (activeChangeIconApp != null) {
            ChangeIconSheet(
                app = activeChangeIconApp,
                iconPackKey = activeIconPackKey,
                onPick = { choice -> viewModel.setCustomAppIcon(activeChangeIconApp, choice) },
                onDismiss = { changeIconApp = null },
            )
        }

        // 6d. Add App to Folder Sheet
        val activeAddToFolderApp = addToFolderApp
        if (activeAddToFolderApp != null) {
            val folderFallbackName = stringResource(R.string.folder_default_name)
            val folderAppCounts = remember(folderAppsByFolderId) {
                folderAppsByFolderId.mapValues { it.value.size }
            }
            NiagaraBottomSheet(onDismiss = { addToFolderApp = null }) {
                CompositionLocalProvider(LocalIconPackKey provides activeIconPackKey) {
                    AddToFolderSheet(
                        app = activeAddToFolderApp,
                        folders = folders,
                        memberFolderIds = folderIdsByAppKey[activeAddToFolderApp.appKey].orEmpty(),
                        folderAppCounts = folderAppCounts,
                        onToggleFolder = { folderId ->
                            viewModel.toggleAppInFolder(activeAddToFolderApp, folderId)
                        },
                        onCreateFolderWithApp = { name ->
                            viewModel.createFolder(
                                name = name,
                                initialApps = listOf(activeAddToFolderApp),
                                fallbackName = folderFallbackName,
                            )
                            addToFolderApp = null
                        },
                        onDismiss = { addToFolderApp = null },
                    )
                }
            }
        }

        // 7. Event / To-Do Editor Bottom Sheet
        if (showTodoEditor) {
            NiagaraBottomSheet(onDismiss = { showTodoEditor = false }) {
                TodoEditorSheet(
                    existingTask = editingTodoTask,
                    initialDayMillis = todoInitialDayMillis,
                    initialKind = todoEditorInitialKind,
                    onSaveNew = { rawText, scheduledAt, allDay ->
                        viewModel.addTodoTask(
                            rawInput = rawText,
                            scheduledAt = scheduledAt,
                            allDay = allDay,
                        )
                    },
                    onUpdateExisting = { updated -> viewModel.updateTodoTask(updated) },
                    onDeleteExisting = { id -> viewModel.deleteTodoTask(id) },
                    onOpenGoogleCalendarInsert = { startMillis, endMillis, allDay, title ->
                        context.insertCalendarEvent(
                            startMillis = startMillis,
                            endMillis = endMillis,
                            allDay = allDay,
                            title = title,
                        )
                    },
                    onDismiss = { showTodoEditor = false },
                )
            }
        }

        // 8. Customize Quick Chips Bottom Sheet
        if (showEditQuickChips) {
            NiagaraBottomSheet(
                onDismiss = { showEditQuickChips = false },
                sheetGesturesEnabled = false,
            ) {
                CompositionLocalProvider(LocalIconPackKey provides activeIconPackKey) {
                    EditQuickChipsSheet(
                        currentChips = homePrefs.quickChips,
                        allApps = allApps,
                        onSave = { updated ->
                            viewModel.saveQuickChips(updated)
                            showEditQuickChips = false
                        },
                        onDismiss = { showEditQuickChips = false },
                    )
                }
            }
        }

        // 9. Customize Home Widget Carousel Bottom Sheet
        val hostMgr = viewModel.widgetHostManager
        if (showEditWidgets && hostMgr != null) {
            NiagaraBottomSheet(
                onDismiss = { showEditWidgets = false },
                sheetGesturesEnabled = false,
            ) {
                CompositionLocalProvider(LocalIconPackKey provides activeIconPackKey) {
                    EditWidgetsSheet(
                        activeWidgets = homePrefs.homeWidgets,
                        carouselHeight = WidgetCarouselHeight.fromId(homePrefs.widgetCarouselHeight),
                        monochromeTheme = homePrefs.widgetMonochromeTheme,
                        onMonochromeThemeChange = { viewModel.setWidgetMonochromeTheme(it) },
                        hostManager = hostMgr,
                        allApps = allApps,
                        providers = widgetProviders,
                        isLoadingProviders = isLoadingWidgetProviders,
                        privateProfileSerials = emptySet(),
                        onHeightChange = { preset -> viewModel.setWidgetCarouselHeight(preset.id) },
                        onReorder = { reordered -> viewModel.reorderHomeWidgets(reordered) },
                        onReconfigure = { id -> widgetController?.reconfigureWidget(id) },
                        onRemove = { id -> viewModel.removeHomeWidget(id) },
                        onAddWidget = { item -> widgetController?.addWidget(item) },
                        onDismiss = { showEditWidgets = false },
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }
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
    }
}
