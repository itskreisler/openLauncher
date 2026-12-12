package io.github.bonfiglioalessio.openlauncher.data.repository

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.IntentSender
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherUserInfo
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.Process
import android.os.SystemClock
import android.os.UserHandle
import android.os.UserManager
import androidx.core.content.ContextCompat
import io.github.bonfiglioalessio.openlauncher.data.backup.ProfileSerials
import io.github.bonfiglioalessio.openlauncher.data.db.FavoriteDao
import io.github.bonfiglioalessio.openlauncher.data.db.FolderDao
import io.github.bonfiglioalessio.openlauncher.data.db.SearchHistoryDao
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.PrivateSpaceState
import io.github.bonfiglioalessio.openlauncher.util.AppIconCache
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

internal enum class ProfileKind { PERSONAL, WORK, PRIVATE, OTHER }

private const val USER_TYPE_PROFILE_MANAGED = "android.os.usertype.profile.MANAGED"
private const val USER_TYPE_PROFILE_PRIVATE = "android.os.usertype.profile.PRIVATE"

/**
 * Classifies a [UserHandle]'s profile. On Android 15+ (API 35+), uses `LauncherUserInfo.userType`
 * so Private Space and Clone profiles stay distinct from Work Profiles; on API 26–34 (no userType)
 * any secondary profile is treated as Work.
 */
internal fun resolveProfileKind(
    isPrimaryProfile: Boolean,
    userType: String?,
): ProfileKind {
    if (isPrimaryProfile) return ProfileKind.PERSONAL
    return when (userType) {
        null, USER_TYPE_PROFILE_MANAGED -> ProfileKind.WORK
        USER_TYPE_PROFILE_PRIVATE -> ProfileKind.PRIVATE
        else -> ProfileKind.OTHER
    }
}

/**
 * Keeps primary and Work Profile apps loaded even while the Work Profile is paused
 * (so fuzzy search can still surface them dimmed), while hiding other paused secondary
 * profiles (such as a locked Private Space).
 */
internal fun shouldIncludeProfile(
    isPrimaryProfile: Boolean,
    isWorkProfile: Boolean,
    isQuietModeEnabled: Boolean,
): Boolean = isPrimaryProfile || isWorkProfile || !isQuietModeEnabled

@Singleton
class AppRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val favoriteDao: FavoriteDao,
    private val folderDao: FolderDao,
    private val searchHistoryDao: SearchHistoryDao,
) {
    private val launcherApps = context.getSystemService(Context.LAUNCHER_APPS_SERVICE) as LauncherApps
    private val userManager = context.getSystemService(Context.USER_SERVICE) as UserManager
    private val repositoryScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val callbackThread = HandlerThread("AppRepositoryCallbacks").also { it.start() }
    private val callbackHandler = Handler(callbackThread.looper)
    private val listLock = Any()

    @Volatile
    private var isCallbackRegistered = false

    @Volatile
    private var lastRefreshElapsedMs: Long = 0L

    private val _appList = MutableStateFlow<List<AppInfo>>(emptyList())
    val appList: StateFlow<List<AppInfo>> = _appList.asStateFlow()

    private val _privateSpaceState = MutableStateFlow(PrivateSpaceState.Absent)
    val privateSpaceState: StateFlow<PrivateSpaceState> = _privateSpaceState.asStateFlow()

    @Volatile
    private var privateProfile: UserHandle? = null

    private fun isProfileQuiet(profile: UserHandle): Boolean {
        if (profile == Process.myUserHandle()) return false
        return runCatching { userManager.isQuietModeEnabled(profile) }.getOrDefault(false)
    }

    private fun profileKind(profile: UserHandle): ProfileKind {
        if (profile == Process.myUserHandle()) return ProfileKind.PERSONAL
        val userType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            runCatching { launcherApps.getLauncherUserInfo(profile)?.userType }.getOrNull()
        } else {
            null
        }
        return resolveProfileKind(isPrimaryProfile = false, userType = userType)
    }

    /** Honors the system "Hide private space when it's locked" toggle (API 36+). */
    private fun isPrivateEntryHidden(profile: UserHandle): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) return false
        return runCatching {
            launcherApps.getLauncherUserInfo(profile)
                ?.userConfig
                ?.getBoolean(LauncherUserInfo.PRIVATE_SPACE_ENTRYPOINT_HIDDEN, false)
        }.getOrNull() ?: false
    }

    /**
     * On API 35+ `LauncherApps.getProfiles()` is the only enumeration guaranteed to include
     * hidden profiles (Private Space) for the default launcher holding `ACCESS_HIDDEN_PROFILES`.
     */
    private fun currentProfiles(): List<UserHandle> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val profiles = runCatching { launcherApps.profiles }.getOrNull()
            if (!profiles.isNullOrEmpty()) return profiles
        }
        return userManager.userProfiles
    }

    private fun toAppInfo(
        activity: LauncherActivityInfo,
        profile: UserHandle,
        serial: Long,
        kind: ProfileKind,
        profilePaused: Boolean,
    ): AppInfo {
        val label = activity.label.toString()
        val isSystem = (activity.applicationInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0
        return AppInfo(
            appLabel = label,
            packageName = activity.applicationInfo.packageName,
            activityClassName = activity.componentName.className,
            userHandle = profile,
            userSerialNumber = serial,
            firstInstallTime = activity.firstInstallTime,
            isSystemApp = isSystem,
            isWorkProfile = kind == ProfileKind.WORK,
            isProfilePaused = profilePaused,
            isPrivateSpace = kind == ProfileKind.PRIVATE,
        )
    }

    private fun removePackageData(packageName: String, serial: Long) {
        if (serial < 0L) return
        repositoryScope.launch {
            cleanupRemovedPackageData(packageName, serial)
        }
    }

    internal suspend fun cleanupRemovedPackageData(packageName: String, serial: Long) {
        if (serial < 0L) return
        val serialStr = serial.toString()
        favoriteDao.deleteByPackageAndUser(packageName, serialStr)
        folderDao.deleteAppsByPackageAndUser(packageName, serialStr)
        searchHistoryDao.deleteByPackageAndUser(packageName, serialStr)
    }

    private fun removePackageFromMemory(packageName: String, serial: Long) {
        synchronized(listLock) {
            _appList.update { current ->
                current.filter { it.packageName != packageName || it.userSerialNumber != serial }
            }
        }
    }

    private fun upsertPackage(packageName: String, profile: UserHandle, removeIfEmpty: Boolean) {
        val serial = serialForUser(profile)
        if (serial < 0L) return
        val isPrimary = profile == Process.myUserHandle()
        val kind = profileKind(profile)
        val workProfile = kind == ProfileKind.WORK
        val isQuiet = isProfileQuiet(profile)
        if (!shouldIncludeProfile(isPrimary, workProfile, isQuiet)) {
            AppIconCache.evict(packageName, serial)
            removePackageFromMemory(packageName, serial)
            return
        }
        val profilePaused = workProfile && isQuiet
        val newEntries = launcherApps.getActivityList(packageName, profile)
            .map { toAppInfo(it, profile, serial, kind, profilePaused) }
            .distinctBy { it.appKey }

        if (newEntries.isEmpty() && !removeIfEmpty) return
        synchronized(listLock) {
            _appList.update { current ->
                val without = current.filter {
                    it.packageName != packageName || it.userSerialNumber != serial
                }
                if (newEntries.isEmpty()) without else (without + newEntries).sorted()
            }
        }
    }

    private val callback = object : LauncherApps.Callback() {
        override fun onPackageRemoved(packageName: String?, user: UserHandle?) {
            packageName ?: return
            val profile = user ?: Process.myUserHandle()
            val serial = serialForUser(profile)
            AppIconCache.evict(packageName, if (serial >= 0L) serial else null)
            removePackageFromMemory(packageName, serial)
            removePackageData(packageName, serial)
        }

        override fun onPackageAdded(packageName: String?, user: UserHandle?) {
            packageName ?: return
            val profile = user ?: Process.myUserHandle()
            upsertPackage(packageName, profile, removeIfEmpty = false)
        }

        override fun onPackageChanged(packageName: String?, user: UserHandle?) {
            packageName ?: return
            val profile = user ?: Process.myUserHandle()
            val serial = serialForUser(profile)
            AppIconCache.evict(packageName, if (serial >= 0L) serial else null)
            upsertPackage(packageName, profile, removeIfEmpty = true)
        }

        override fun onPackagesAvailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            val profile = user ?: Process.myUserHandle()
            val serial = serialForUser(profile)
            packageNames?.forEach {
                AppIconCache.evict(it, if (serial >= 0L) serial else null)
                upsertPackage(it, profile, removeIfEmpty = true)
            }
        }

        override fun onPackagesUnavailable(packageNames: Array<out String>?, user: UserHandle?, replacing: Boolean) {
            val profile = user ?: Process.myUserHandle()
            val serial = serialForUser(profile)
            if (profileKind(profile) == ProfileKind.WORK && isProfileQuiet(profile)) {
                val pkgSet = packageNames?.toSet().orEmpty()
                if (pkgSet.isNotEmpty() && serial >= 0L) {
                    synchronized(listLock) {
                        _appList.update { current ->
                            current.map { app ->
                                if (app.userSerialNumber == serial && app.packageName in pkgSet) {
                                    app.copy(isProfilePaused = true)
                                } else {
                                    app
                                }
                            }
                        }
                    }
                }
                return
            }
            packageNames?.forEach { pkg ->
                AppIconCache.evict(pkg, if (serial >= 0L) serial else null)
                removePackageFromMemory(pkg, serial)
            }
        }
    }

    private val profileReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            repositoryScope.launch {
                refreshApps()
            }
        }
    }

    fun registerCallback() {
        synchronized(listLock) {
            if (isCallbackRegistered) return
            isCallbackRegistered = true
        }
        launcherApps.registerCallback(callback, callbackHandler)
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MANAGED_PROFILE_ADDED)
            addAction(Intent.ACTION_MANAGED_PROFILE_REMOVED)
            addAction(Intent.ACTION_MANAGED_PROFILE_AVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNAVAILABLE)
            addAction(Intent.ACTION_MANAGED_PROFILE_UNLOCKED)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                addAction(Intent.ACTION_PROFILE_ADDED)
                addAction(Intent.ACTION_PROFILE_REMOVED)
                addAction(Intent.ACTION_PROFILE_AVAILABLE)
                addAction(Intent.ACTION_PROFILE_UNAVAILABLE)
                addAction(Intent.ACTION_PROFILE_ACCESSIBLE)
                addAction(Intent.ACTION_PROFILE_INACCESSIBLE)
            }
        }
        ContextCompat.registerReceiver(
            context,
            profileReceiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
    }

    fun unregisterCallback() {
        synchronized(listLock) {
            if (!isCallbackRegistered) return
            isCallbackRegistered = false
        }
        launcherApps.unregisterCallback(callback)
        runCatching { context.unregisterReceiver(profileReceiver) }
    }

    fun refreshApps() {
        val apps = mutableListOf<AppInfo>()
        var foundPrivateProfile: UserHandle? = null
        var privateState = PrivateSpaceState.Absent
        for (profile in currentProfiles()) {
            val isPrimary = profile == Process.myUserHandle()
            val kind = profileKind(profile)
            val workProfile = kind == ProfileKind.WORK
            val isQuiet = isProfileQuiet(profile)
            if (kind == ProfileKind.PRIVATE && foundPrivateProfile == null) {
                foundPrivateProfile = profile
                privateState = PrivateSpaceState(
                    isPresent = true,
                    isLocked = isQuiet,
                    isEntryHiddenWhenLocked = isPrivateEntryHidden(profile),
                )
            }
            if (!shouldIncludeProfile(isPrimary, workProfile, isQuiet)) continue
            val serial = serialForUser(profile)
            if (serial < 0L) continue
            val profilePaused = workProfile && isQuiet
            val activities = launcherApps.getActivityList(null, profile)
            for (activity in activities) {
                apps.add(toAppInfo(activity, profile, serial, kind, profilePaused))
            }
        }
        val sorted = apps.distinctBy { it.appKey }.sorted()
        val removedPrivateApps: List<AppInfo>
        synchronized(listLock) {
            val newKeys = sorted.mapTo(HashSet(sorted.size)) { it.appKey }
            removedPrivateApps = _appList.value.filter { it.isPrivateSpace && it.appKey !in newKeys }
            _appList.value = sorted
            privateProfile = foundPrivateProfile
            _privateSpaceState.value = privateState
            lastRefreshElapsedMs = SystemClock.elapsedRealtime()
        }
        // Drop decoded icons of a Private Space that just got locked.
        for (app in removedPrivateApps) {
            AppIconCache.evict(app.packageName, app.userSerialNumber)
        }
    }

    /**
     * Locks or unlocks the Private Space via quiet mode. Unlocking lets the system show its own
     * biometric/PIN challenge; the resulting profile broadcasts trigger [refreshApps].
     */
    fun setPrivateSpaceLocked(locked: Boolean): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return false
        val profile = privateProfile ?: return false
        return runCatching { userManager.requestQuietModeEnabled(locked, profile) }.getOrDefault(false)
    }

    /** System Private Space settings entry point (API 35+). */
    fun privateSpaceSettingsIntent(): IntentSender? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return null
        return runCatching { launcherApps.privateSpaceSettingsIntent }.getOrNull()
    }

    fun refreshAppsIfStale(minIntervalMs: Long = 15_000L): Boolean {
        val now = SystemClock.elapsedRealtime()
        val isStale = _appList.value.isEmpty() ||
            lastRefreshElapsedMs == 0L ||
            (now - lastRefreshElapsedMs) >= minIntervalMs
        if (!isStale) return false
        refreshApps()
        return true
    }

    suspend fun getAppList(): List<AppInfo> = withContext(Dispatchers.IO) {
        refreshApps()
        _appList.value
    }

    fun userHandleForSerial(serial: Long): UserHandle =
        userManager.getUserForSerialNumber(serial) ?: Process.myUserHandle()

    fun serialForUser(userHandle: UserHandle): Long =
        userManager.getSerialNumberForUser(userHandle)

    /** Serials of this user's personal profile and of its Work profile, if there is one. */
    fun profileSerials(): ProfileSerials = ProfileSerials(
        personal = serialForUser(Process.myUserHandle()),
        work = currentProfiles()
            .firstOrNull { it != Process.myUserHandle() && profileKind(it) == ProfileKind.WORK }
            ?.let(::serialForUser)
            ?.takeIf { it >= 0L },
    )

    fun pausedProfileSerials(): Set<Long> {
        val paused = HashSet<Long>()
        for (profile in currentProfiles()) {
            if (profile != Process.myUserHandle() && isProfileQuiet(profile)) {
                val serial = serialForUser(profile)
                if (serial >= 0L) paused.add(serial)
            }
        }
        return paused
    }

    fun privateProfileSerials(): Set<Long> {
        val priv = HashSet<Long>()
        for (profile in currentProfiles()) {
            if (profileKind(profile) == ProfileKind.PRIVATE) {
                val serial = serialForUser(profile)
                if (serial >= 0L) priv.add(serial)
            }
        }
        return priv
    }
}
