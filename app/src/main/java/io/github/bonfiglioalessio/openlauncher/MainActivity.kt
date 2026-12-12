package io.github.bonfiglioalessio.openlauncher

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.lifecycle.lifecycleScope
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import io.github.bonfiglioalessio.openlauncher.data.backup.LauncherBackupRepository
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.model.StoredHomeWidget
import io.github.bonfiglioalessio.openlauncher.data.repository.AppRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.HomeFolderRepository
import io.github.bonfiglioalessio.openlauncher.data.repository.PrefsRepository
import io.github.bonfiglioalessio.openlauncher.data.widget.HomeWidgetHostManager
import io.github.bonfiglioalessio.openlauncher.data.widget.PendingWidgetOp
import io.github.bonfiglioalessio.openlauncher.data.widget.REQUEST_CONFIGURE_WIDGET
import io.github.bonfiglioalessio.openlauncher.data.widget.WidgetProviderItem
import io.github.bonfiglioalessio.openlauncher.data.widget.canStartAddWidget
import io.github.bonfiglioalessio.openlauncher.ui.components.LocalAppLocale
import io.github.bonfiglioalessio.openlauncher.ui.home.HomeScreen
import io.github.bonfiglioalessio.openlauncher.ui.settings.SettingsScreen
import io.github.bonfiglioalessio.openlauncher.ui.theme.OpenLauncherTheme
import io.github.bonfiglioalessio.openlauncher.util.AppLocale
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import androidx.compose.foundation.isSystemInDarkTheme
import io.github.bonfiglioalessio.openlauncher.util.ThemeMode
import io.github.bonfiglioalessio.openlauncher.ui.theme.LocalHomeDarkText
import io.github.bonfiglioalessio.openlauncher.util.rememberWallpaperSupportsDarkText
import io.github.bonfiglioalessio.openlauncher.util.shouldUseDarkHomeText
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

interface WidgetActionController {
    fun addWidget(item: WidgetProviderItem)
    fun reconfigureWidget(appWidgetId: Int)
}

val LocalWidgetActionController = staticCompositionLocalOf<WidgetActionController?> { null }

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject lateinit var appRepository: AppRepository
    @Inject lateinit var prefsRepository: PrefsRepository
    @Inject lateinit var favoriteDao: FavoriteDao
    @Inject lateinit var folderDao: FolderDao
    @Inject lateinit var homeFolderRepository: HomeFolderRepository
    @Inject lateinit var widgetHostManager: HomeWidgetHostManager
    @Inject lateinit var backupRepository: LauncherBackupRepository

    companion object {
        const val EXTRA_OPEN_SETTINGS = "open_settings"

        private val _homePressed = MutableSharedFlow<Unit>(extraBufferCapacity = 1)
        val homePressed = _homePressed.asSharedFlow()
    }

    @Volatile
    private var currentWidgetCount: Int = 0

    private val bindWidgetLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { result ->
        val pending = widgetHostManager.pendingOp as? PendingWidgetOp.AddBind ?: return@registerForActivityResult
        if (result.resultCode == RESULT_OK) {
            val boundId = result.data
                ?.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, pending.appWidgetId)
                ?: pending.appWidgetId
            proceedAfterBind(
                appWidgetId = boundId,
                pkg = pending.info.provider.packageName,
                userSerial = pending.userSerialNumber,
            )
            if (widgetHostManager.pendingOp is PendingWidgetOp.AddBind) {
                widgetHostManager.consumePendingOp()
            }
        } else {
            widgetHostManager.consumePendingOp()
            widgetHostManager.deleteAppWidgetId(pending.appWidgetId)
        }
    }

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(AppLocale.wrap(base))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        lifecycleScope.launch {
            prefsRepository.homePrefs.collect { prefs ->
                currentWidgetCount = prefs.homeWidgets.size
            }
        }
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        setContent {
            val fontScale by prefsRepository.textSizeScale.collectAsState(initial = 1f)
            val themeMode by prefsRepository.themeMode.collectAsState(initial = ThemeMode.SYSTEM)
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.DARK -> true
                ThemeMode.LIGHT -> false
            }
            val wallpaperDimFlow = remember {
                prefsRepository.homePrefs.map { it.wallpaperDimPercent }.distinctUntilChanged()
            }
            val wallpaperDimPercent by wallpaperDimFlow.collectAsState(initial = 0)
            val homeDarkText = shouldUseDarkHomeText(
                wallpaperSupportsDarkText = rememberWallpaperSupportsDarkText(),
                wallpaperDimPercent = wallpaperDimPercent,
            )
            val widgetController = remember(this) {
                object : WidgetActionController {
                    override fun addWidget(item: WidgetProviderItem) {
                        startAddWidgetFlow(item)
                    }

                    override fun reconfigureWidget(appWidgetId: Int) {
                        startReconfigureWidgetFlow(appWidgetId)
                    }
                }
            }
            val appLocale = remember { AppLocale.uiLocale(this) }
            OpenLauncherTheme(darkTheme = darkTheme, fontScale = fontScale) {
                CompositionLocalProvider(
                    LocalWidgetActionController provides widgetController,
                    LocalHomeDarkText provides homeDarkText,
                    LocalAppLocale provides appLocale,
                ) {
                    val navController = rememberNavController()

                    LaunchedEffect(Unit) {
                        if (intent.getBooleanExtra(EXTRA_OPEN_SETTINGS, false)) {
                            intent.removeExtra(EXTRA_OPEN_SETTINGS)
                            navController.navigate("settings")
                        }
                        homePressed.collect {
                            if (navController.currentDestination?.route != "home") {
                                navController.popBackStack("home", inclusive = false)
                            }
                        }
                    }

                    NavHost(
                        navController = navController,
                        startDestination = "home",
                    ) {
                        composable("home") {
                            BackHandler { }
                            HomeScreen(
                                onNavigateToSettings = { navController.navigate("settings") },
                            )
                        }
                        composable("settings") {
                            SettingsScreen(
                                prefsRepository = prefsRepository,
                                favoriteDao = favoriteDao,
                                folderDao = folderDao,
                                homeFolderRepository = homeFolderRepository,
                                appRepository = appRepository,
                                widgetHostManager = widgetHostManager,
                                backupRepository = backupRepository,
                                onBack = { navController.popBackStack() },
                            )
                        }
                    }
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        widgetHostManager.startListening()
    }

    override fun onStop() {
        widgetHostManager.stopListening()
        super.onStop()
    }

    @Deprecated("Deprecated in Java")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != REQUEST_CONFIGURE_WIDGET) return
        val pending = widgetHostManager.pendingOp ?: return
        when (pending) {
            is PendingWidgetOp.AddConfigure -> {
                if (resultCode == RESULT_OK) {
                    persistBoundWidget(
                        appWidgetId = pending.appWidgetId,
                        pkg = pending.info.provider.packageName,
                        userSerial = pending.userSerialNumber,
                    )
                    widgetHostManager.consumePendingOp()
                } else {
                    widgetHostManager.consumePendingOp()
                    widgetHostManager.deleteAppWidgetId(pending.appWidgetId)
                }
            }
            is PendingWidgetOp.Reconfigure -> {
                widgetHostManager.consumePendingOp()
            }
            is PendingWidgetOp.AddBind -> {
                widgetHostManager.consumePendingOp()
                widgetHostManager.deleteAppWidgetId(pending.appWidgetId)
            }
        }
    }

    private fun startAddWidgetFlow(item: WidgetProviderItem) {
        if (!canStartAddWidget(widgetHostManager.pendingOp != null, currentWidgetCount)) return
        val id = widgetHostManager.allocateAppWidgetId()
        val info = item.providerInfo
        if (widgetHostManager.bindAppWidgetIdIfAllowed(id, info)) {
            proceedAfterBind(
                appWidgetId = id,
                pkg = item.provider.packageName,
                userSerial = item.userSerialNumber,
            )
        } else {
            widgetHostManager.setPendingOp(
                PendingWidgetOp.AddBind(
                    appWidgetId = id,
                    info = info,
                    userSerialNumber = item.userSerialNumber,
                )
            )
            runCatching {
                bindWidgetLauncher.launch(widgetHostManager.createBindIntent(id, info))
            }.onFailure {
                widgetHostManager.consumePendingOp()
                widgetHostManager.deleteAppWidgetId(id)
            }
        }
    }

    private fun proceedAfterBind(
        appWidgetId: Int,
        pkg: String,
        userSerial: Long,
    ) {
        val boundInfo = widgetHostManager.getAppWidgetInfo(appWidgetId)
        if (boundInfo == null) {
            widgetHostManager.consumePendingOp()
            widgetHostManager.deleteAppWidgetId(appWidgetId)
            return
        }
        if (widgetHostManager.needsConfiguration(boundInfo)) {
            widgetHostManager.setPendingOp(
                PendingWidgetOp.AddConfigure(
                    appWidgetId = appWidgetId,
                    info = boundInfo,
                    userSerialNumber = userSerial,
                )
            )
            val launched = widgetHostManager.startConfigureActivity(this, appWidgetId)
            if (!launched) {
                widgetHostManager.consumePendingOp()
                widgetHostManager.deleteAppWidgetId(appWidgetId)
            }
        } else {
            persistBoundWidget(appWidgetId = appWidgetId, pkg = pkg, userSerial = userSerial)
        }
    }

    private fun startReconfigureWidgetFlow(appWidgetId: Int) {
        if (widgetHostManager.pendingOp != null) return
        val info = widgetHostManager.getAppWidgetInfo(appWidgetId) ?: return
        if (!widgetHostManager.isReconfigurable(info)) return
        widgetHostManager.setPendingOp(PendingWidgetOp.Reconfigure(appWidgetId))
        val launched = widgetHostManager.startConfigureActivity(this, appWidgetId)
        if (!launched) {
            widgetHostManager.consumePendingOp()
        }
    }

    private fun persistBoundWidget(
        appWidgetId: Int,
        pkg: String,
        userSerial: Long,
    ) {
        widgetHostManager.markPersisting(appWidgetId)
        lifecycleScope.launch(Dispatchers.IO) {
            try {
                prefsRepository.addHomeWidget(
                    StoredHomeWidget(
                        appWidgetId = appWidgetId,
                        packageName = pkg,
                        userSerialNumber = userSerial,
                    )
                )
            } finally {
                withContext(NonCancellable) {
                    widgetHostManager.clearPersisting(appWidgetId)
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        _homePressed.tryEmit(Unit)
    }
}
