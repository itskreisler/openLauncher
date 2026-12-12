package io.github.bonfiglioalessio.openlauncher.util

import android.content.ComponentCallbacks2
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.UserHandle
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.yield

/**
 * Process-wide byte-bounded LRU cache for rasterized app icon bitmaps (capped at 3 MB).
 * Keyed by "packageName|userSerialNumber|sizePx" so Personal and Work/Private profiles never collide.
 */
object AppIconCache {
    private const val MAX_SIZE_KB = 3072 // 3 MB

    @Volatile
    private var activeIconPack: LoadedIconPack? = null

    @Volatile
    private var builtInOutlineEnabled: Boolean = false

    @Volatile
    private var packGeneration: Int = 0

    private val cache = object : LruCache<String, ImageBitmap>(MAX_SIZE_KB) {
        override fun sizeOf(key: String, value: ImageBitmap): Int {
            return maxOf(1, (value.width * value.height * 4) / 1024)
        }
    }

    fun setActiveIconPack(pack: LoadedIconPack?) {
        if (builtInOutlineEnabled || activeIconPack?.packageName != pack?.packageName) {
            builtInOutlineEnabled = false
            activeIconPack = pack
            packGeneration++
            cache.evictAll()
        }
    }

    fun setBuiltInOutlineMode() {
        if (!builtInOutlineEnabled || activeIconPack != null) {
            builtInOutlineEnabled = true
            activeIconPack = null
            packGeneration++
            cache.evictAll()
        }
    }

    fun activeIconPackPackage(): String? =
        if (builtInOutlineEnabled) BUILTIN_OUTLINE_ICON_PACK else activeIconPack?.packageName

    /** A picked icon gets its own entry, so switching back to the default needs no eviction. */
    private fun key(packageName: String, userSerialNumber: Long, sizePx: Int, iconOverrideId: String? = null): String =
        if (iconOverrideId == null) {
            "$packageName|$userSerialNumber|$sizePx"
        } else {
            "$packageName|$userSerialNumber|$sizePx|$iconOverrideId"
        }

    fun getIfCached(
        packageName: String,
        userSerialNumber: Long,
        sizePx: Int,
        iconOverrideId: String? = null,
    ): ImageBitmap? = cache[key(packageName, userSerialNumber, sizePx, iconOverrideId)]

    /**
     * Renders the icon the user picked. Returns null when it cannot be drawn (pack uninstalled,
     * drawable renamed), so the caller falls back to the default icon.
     */
    private fun renderOverride(
        override: AppIconOverride,
        launcherApps: LauncherApps,
        packageName: String,
        activityClassName: String?,
        userHandle: UserHandle,
        sizePx: Int,
        densityDpi: Int,
        packageManager: PackageManager?,
    ): ImageBitmap? = runCatching {
        when (override) {
            is AppIconOverride.Outline ->
                renderOutlineGlyphBitmap(override.glyph, sizePx).asImageBitmap()
            is AppIconOverride.Pack -> {
                val pm = packageManager ?: return@runCatching null
                IconPackManager.loadPackDrawable(pm, override.packPackage, override.drawableName, densityDpi)
                    ?.toBitmap(width = sizePx, height = sizePx)
                    ?.asImageBitmap()
            }
            AppIconOverride.Original -> {
                val activities = launcherApps.getActivityList(packageName, userHandle)
                val target = activities.firstOrNull {
                    activityClassName == null || it.componentName.className == activityClassName
                } ?: activities.firstOrNull() ?: return@runCatching null
                // With an icon pack AppIcon overlays its own profile badge.
                val usesPackBadge = builtInOutlineEnabled || activeIconPack != null
                (if (usesPackBadge) target.getIcon(densityDpi) else target.getBadgedIcon(densityDpi))
                    .toBitmap(width = sizePx, height = sizePx)
                    .asImageBitmap()
            }
        }
    }.getOrNull()

    private fun loadFromIconPack(
        packageName: String,
        activityClassName: String?,
        sizePx: Int,
        densityDpi: Int,
    ): ImageBitmap? {
        val pack = activeIconPack ?: return null
        val rawDrawable = pack.resolveDrawable(packageName, activityClassName, densityDpi) ?: return null
        // Profile badges are overlaid by AppIcon so every icon pack gets the same monochrome badge.
        return runCatching {
            rawDrawable.toBitmap(width = sizePx, height = sizePx).asImageBitmap()
        }.getOrNull()
    }

    suspend fun loadIcon(
        launcherApps: LauncherApps,
        packageName: String,
        activityClassName: String?,
        userHandle: UserHandle,
        userSerialNumber: Long,
        sizePx: Int,
        densityDpi: Int,
        packageManager: PackageManager? = null,
        appLabel: String? = null,
        iconOverrideId: String? = null,
    ): ImageBitmap? {
        val override = AppIconOverride.parse(iconOverrideId)
        if (override != null) {
            val overrideKey = key(packageName, userSerialNumber, sizePx, override.id)
            cache[overrideKey]?.let { return it }
            val startGen = packGeneration
            val rendered = withContext(Dispatchers.IO) {
                renderOverride(
                    override = override,
                    launcherApps = launcherApps,
                    packageName = packageName,
                    activityClassName = activityClassName,
                    userHandle = userHandle,
                    sizePx = sizePx,
                    densityDpi = densityDpi,
                    packageManager = packageManager,
                )
            }
            if (rendered != null) {
                if (packGeneration == startGen) cache.put(overrideKey, rendered)
                return rendered
            }
        }

        val cacheKey = key(packageName, userSerialNumber, sizePx)
        cache[cacheKey]?.let { return it }

        val startGen = packGeneration
        val useOutline = builtInOutlineEnabled
        val bitmap = withContext(Dispatchers.IO) {
            if (useOutline) {
                renderBuiltInOutlineIcon(
                    packageName = packageName,
                    appLabel = appLabel,
                    fallbackDrawableProvider = {
                        try {
                            val activities = launcherApps.getActivityList(packageName, userHandle)
                            val target = activities.firstOrNull {
                                activityClassName == null || it.componentName.className == activityClassName
                            } ?: activities.firstOrNull()
                            target?.getIcon(densityDpi)
                        } catch (_: Exception) {
                            null
                        }
                    },
                    sizePx = sizePx,
                )
            } else {
                loadFromIconPack(
                    packageName = packageName,
                    activityClassName = activityClassName,
                    sizePx = sizePx,
                    densityDpi = densityDpi,
                ) ?: try {
                    val activities = launcherApps.getActivityList(packageName, userHandle)
                    val target = activities.firstOrNull {
                        activityClassName == null || it.componentName.className == activityClassName
                    } ?: activities.firstOrNull() ?: return@withContext null
                    (if (activeIconPack != null) target.getIcon(densityDpi) else target.getBadgedIcon(densityDpi))
                        .toBitmap(width = sizePx, height = sizePx)
                        .asImageBitmap()
                } catch (_: Exception) {
                    null
                }
            }
        } ?: return null

        if (packGeneration == startGen) {
            cache.put(cacheKey, bitmap)
        }
        return bitmap
    }

    suspend fun prewarmAll(
        launcherApps: LauncherApps,
        apps: List<AppInfo>,
        sizePx: Int,
        densityDpi: Int,
        packageManager: PackageManager? = null,
    ) = withContext(Dispatchers.IO) {
        if (apps.isEmpty() || sizePx <= 0) return@withContext
        val startGen = packGeneration
        val useOutline = builtInOutlineEnabled
        // Apps with a picked icon are drawn on demand by AppIcon.
        val uncachedByUser = apps
            .filter { it.iconOverrideId == null && getIfCached(it.packageName, it.userSerialNumber, sizePx) == null }
            .groupBy { it.userHandle }

        for ((userHandle, userApps) in uncachedByUser) {
            if (packGeneration != startGen || cache.size() >= MAX_SIZE_KB - 64) break
            var exactMap: HashMap<Pair<String, String>, LauncherActivityInfo>? = null
            var pkgFallbackMap: HashMap<String, LauncherActivityInfo>? = null
            var ipcLoaded = false

            for (app in userApps) {
                if (packGeneration != startGen || cache.size() >= MAX_SIZE_KB - 64) break
                val cacheKey = key(app.packageName, app.userSerialNumber, sizePx)
                if (cache[cacheKey] != null) continue

                if (useOutline) {
                    val directGlyph = resolveOutlineGlyph(app.packageName, app.systemLabel)
                    if (directGlyph != null) {
                        val rendered = renderBuiltInOutlineIcon(
                            packageName = app.packageName,
                            appLabel = app.systemLabel,
                            fallbackDrawableProvider = { null },
                            sizePx = sizePx,
                        )
                        if (rendered != null && packGeneration == startGen) {
                            cache.put(cacheKey, rendered)
                        }
                        yield()
                        continue
                    }
                } else {
                    val themed = loadFromIconPack(
                        packageName = app.packageName,
                        activityClassName = app.activityClassName,
                        sizePx = sizePx,
                        densityDpi = densityDpi,
                    )
                    if (themed != null) {
                        if (packGeneration == startGen) cache.put(cacheKey, themed)
                        yield()
                        continue
                    }
                }

                if (!ipcLoaded) {
                    ipcLoaded = true
                    val activities = try {
                        launcherApps.getActivityList(null, userHandle)
                    } catch (_: Exception) {
                        emptyList()
                    }
                    exactMap = HashMap(activities.size)
                    pkgFallbackMap = HashMap(activities.size)
                    for (activity in activities) {
                        val pkg = activity.componentName.packageName
                        exactMap[pkg to activity.componentName.className] = activity
                        pkgFallbackMap.putIfAbsent(pkg, activity)
                    }
                }

                val target = app.activityClassName?.let { exactMap?.get(app.packageName to it) }
                    ?: pkgFallbackMap?.get(app.packageName)
                    ?: continue
                try {
                    val bitmap = if (useOutline) {
                        renderBuiltInOutlineIcon(
                            packageName = app.packageName,
                            appLabel = app.systemLabel,
                            fallbackDrawableProvider = { target.getIcon(densityDpi) },
                            sizePx = sizePx,
                        )
                    } else {
                        (if (activeIconPack != null) target.getIcon(densityDpi) else target.getBadgedIcon(densityDpi))
                            .toBitmap(width = sizePx, height = sizePx)
                            .asImageBitmap()
                    }
                    if (bitmap != null && packGeneration == startGen) {
                        cache.put(cacheKey, bitmap)
                    }
                } catch (_: Exception) {
                    // Skip broken icon
                }
                yield()
            }
        }
    }

    internal fun putForTest(
        packageName: String,
        userSerialNumber: Long,
        sizePx: Int,
        bitmap: ImageBitmap,
    ) {
        cache.put(key(packageName, userSerialNumber, sizePx), bitmap)
    }

    fun evict(packageName: String, userSerialNumber: Long? = null) {
        val prefix = if (userSerialNumber != null) {
            "$packageName|$userSerialNumber|"
        } else {
            "$packageName|"
        }
        cache.snapshot().keys
            .filter { it.startsWith(prefix) }
            .forEach { cache.remove(it) }
    }

    @Suppress("DEPRECATION")
    fun trimMemory(level: Int) {
        when {
            level >= ComponentCallbacks2.TRIM_MEMORY_MODERATE -> cache.evictAll()
            level >= ComponentCallbacks2.TRIM_MEMORY_RUNNING_LOW -> cache.trimToSize(0)
            else -> cache.trimToSize(MAX_SIZE_KB / 2)
        }
    }

    fun clear() {
        cache.evictAll()
    }

    fun sizeKb(): Int = cache.size()
}
