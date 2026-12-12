package io.github.bonfiglioalessio.openlauncher.util

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Resources
import android.graphics.drawable.Drawable
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

@Immutable
data class IconPackInfo(
    val packageName: String,
    val label: String,
)

data class IconPackMapping(
    val byComponent: Map<String, String>,
    val byPackage: Map<String, String>,
)

class LoadedIconPack(
    val packageName: String,
    private val resources: Resources,
    private val mapping: IconPackMapping,
) {
    /** Every drawable the pack maps to an app, used when it ships no `drawable.xml`. */
    fun drawableNames(): Collection<String> = mapping.byComponent.values + mapping.byPackage.values

    /** Drawable the pack assigns to [appPackageName], if any; shown first in the icon picker. */
    fun drawableNameFor(appPackageName: String, activityClassName: String?): String? =
        activityClassName?.let { mapping.byComponent["$appPackageName/$it"] }
            ?: mapping.byPackage[appPackageName]

    @Suppress("DEPRECATION")
    fun resolveDrawable(
        appPackageName: String,
        activityClassName: String?,
        densityDpi: Int,
    ): Drawable? {
        val drawableName = activityClassName?.let { mapping.byComponent["$appPackageName/$it"] }
            ?: mapping.byPackage[appPackageName]
            ?: return null
        val resId = runCatching {
            resources.getIdentifier(drawableName, "drawable", packageName)
        }.getOrDefault(0)
        if (resId == 0) return null
        return runCatching {
            resources.getDrawableForDensity(resId, densityDpi, null)
        }.getOrNull()
    }
}

/** Reads `<item drawable="name"/>` entries from an icon pack's `drawable.xml`. */
fun parseDrawableXml(parser: XmlPullParser): List<String> {
    val names = ArrayList<String>()
    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
        if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
            parser.getAttributeValue(null, "drawable")?.trim()?.takeIf { it.isNotEmpty() }?.let(names::add)
        }
        eventType = parser.next()
    }
    return names
}

fun parseAppFilterXml(parser: XmlPullParser): IconPackMapping {
    val byComponent = HashMap<String, String>()
    val byPackage = HashMap<String, String>()

    var eventType = parser.eventType
    while (eventType != XmlPullParser.END_DOCUMENT) {
        if (eventType == XmlPullParser.START_TAG && parser.name == "item") {
            val componentAttr = parser.getAttributeValue(null, "component")?.trim()
            val drawableAttr = parser.getAttributeValue(null, "drawable")?.trim()
            if (!componentAttr.isNullOrEmpty() && !drawableAttr.isNullOrEmpty()) {
                parseComponentInfo(componentAttr)?.let { (pkg, fullClass) ->
                    byComponent["$pkg/$fullClass"] = drawableAttr
                    byPackage.putIfAbsent(pkg, drawableAttr)
                }
            }
        }
        eventType = parser.next()
    }

    return IconPackMapping(byComponent = byComponent, byPackage = byPackage)
}

private fun parseComponentInfo(raw: String): Pair<String, String>? {
    if (!raw.startsWith("ComponentInfo{") || !raw.endsWith("}")) return null
    val inner = raw.substring("ComponentInfo{".length, raw.length - 1)
    val slashIdx = inner.indexOf('/')
    if (slashIdx <= 0 || slashIdx >= inner.length - 1) return null
    val pkg = inner.substring(0, slashIdx).trim()
    val rawClass = inner.substring(slashIdx + 1).trim()
    if (pkg.isEmpty() || rawClass.isEmpty()) return null
    val fullClass = if (rawClass.startsWith(".")) "$pkg$rawClass" else rawClass
    return pkg to fullClass
}

object IconPackManager {
    private val ICON_PACK_ACTIONS = listOf(
        "org.adw.launcher.THEMES",
        "com.novalauncher.THEME",
        "com.gau.go.launcherex.theme",
        "com.anddoes.launcher.THEME",
    )

    @Suppress("DEPRECATION")
    fun queryInstalledIconPacks(packageManager: PackageManager): List<IconPackInfo> {
        val byPackage = LinkedHashMap<String, IconPackInfo>()
        for (action in ICON_PACK_ACTIONS) {
            val resolveList = runCatching {
                packageManager.queryIntentActivities(Intent(action), 0)
            }.getOrNull().orEmpty()
            for (info in resolveList) {
                val pkg = info.activityInfo?.packageName ?: continue
                if (!byPackage.containsKey(pkg)) {
                    val label = info.loadLabel(packageManager).toString().trim()
                        .ifEmpty { pkg }
                    byPackage[pkg] = IconPackInfo(packageName = pkg, label = label)
                }
            }
        }
        return byPackage.values.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.label })
    }

    /** One drawable of an installed icon pack, by name; null if the pack or the drawable is gone. */
    @Suppress("DEPRECATION")
    fun loadPackDrawable(
        packageManager: PackageManager,
        packPackage: String,
        drawableName: String,
        densityDpi: Int,
    ): Drawable? {
        val res = runCatching { packageManager.getResourcesForApplication(packPackage) }.getOrNull()
            ?: return null
        val resId = res.getIdentifier(drawableName, "drawable", packPackage)
        if (resId == 0) return null
        return runCatching { res.getDrawableForDensity(resId, densityDpi, null) }.getOrNull()
    }

    /**
     * Drawable names an icon pack offers, for the icon picker: the pack's `drawable.xml`
     * (`<item drawable="..."/>`) when present, otherwise every drawable named in `appfilter.xml`.
     * Sorted and de-duplicated.
     */
    suspend fun listPackDrawables(context: Context, packPackage: String): List<String> =
        withContext(Dispatchers.IO) {
            val res = runCatching { context.packageManager.getResourcesForApplication(packPackage) }
                .getOrNull() ?: return@withContext emptyList()
            val names = runCatching { readDrawableXml(res, packPackage) }.getOrNull().orEmpty()
                .ifEmpty {
                    loadIconPack(context, packPackage)?.drawableNames().orEmpty()
                }
            names.filter { it.isNotBlank() }.distinct().sorted()
        }

    @Suppress("DiscouragedApi")
    private fun readDrawableXml(res: Resources, packPackage: String): List<String> {
        val xmlResId = res.getIdentifier("drawable", "xml", packPackage)
        val parser: XmlPullParser = if (xmlResId != 0) {
            res.getXml(xmlResId)
        } else {
            val input = runCatching { res.assets.open("drawable.xml") }.getOrNull() ?: return emptyList()
            XmlPullParserFactory.newInstance().newPullParser().apply { setInput(input, "UTF-8") }
        }
        return parseDrawableXml(parser)
    }

    @Suppress("DEPRECATION")
    suspend fun loadIconPack(context: Context, packageName: String?): LoadedIconPack? =
        withContext(Dispatchers.IO) {
            val pkg = packageName?.trim()?.takeIf { it.isNotEmpty() } ?: return@withContext null
            val pm = context.packageManager
            val packRes = runCatching { pm.getResourcesForApplication(pkg) }.getOrNull()
                ?: return@withContext null

            val mapping = runCatching {
                val xmlResId = packRes.getIdentifier("appfilter", "xml", pkg)
                if (xmlResId != 0) {
                    packRes.getXml(xmlResId).use { xmlParser ->
                        parseAppFilterXml(xmlParser)
                    }
                } else {
                    packRes.assets.open("appfilter.xml").use { input ->
                        val factory = XmlPullParserFactory.newInstance()
                        val parser = factory.newPullParser().apply {
                            setInput(input, "UTF-8")
                        }
                        parseAppFilterXml(parser)
                    }
                }
            }.getOrNull() ?: return@withContext null

            LoadedIconPack(
                packageName = pkg,
                resources = packRes,
                mapping = mapping,
            )
        }
}
