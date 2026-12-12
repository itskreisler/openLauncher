package io.github.bonfiglioalessio.openlauncher.util

import android.os.Process
import io.github.bonfiglioalessio.openlauncher.data.model.AppInfo
import io.github.bonfiglioalessio.openlauncher.data.model.applyCustomAppIcons
import io.github.bonfiglioalessio.openlauncher.data.model.decodeAppKeyValues
import io.github.bonfiglioalessio.openlauncher.data.model.encodeAppKeyValues
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class AppIconOverrideTest {

    private fun app(pkg: String, isPrivate: Boolean = false) = AppInfo(
        appLabel = pkg,
        packageName = pkg,
        activityClassName = "$pkg.Main",
        userHandle = Process.myUserHandle(),
        userSerialNumber = 0L,
        isPrivateSpace = isPrivate,
    )

    @Test
    fun `every kind of override survives an id round trip`() {
        listOf(
            AppIconOverride.Original,
            AppIconOverride.Outline(OutlineGlyph.MAPS_PIN),
            AppIconOverride.Pack("com.example.pack", "google_maps"),
        ).forEach { assertEquals(it, AppIconOverride.parse(it.id)) }
    }

    @Test
    fun `unknown or broken ids fall back to the default icon`() {
        listOf(null, "", "outline:NOT_A_GLYPH", "pack:", "pack:com.example", "pack::x", "pack:com.example:", "emoji:x")
            .forEach { assertNull(it, AppIconOverride.parse(it)) }
    }

    @Test
    fun `only outline glyphs are inverted in light sheets`() {
        assertTrue(AppIconOverride.Outline(OutlineGlyph.PHONE).isMonochromeOutline)
        assertFalse(AppIconOverride.Original.isMonochromeOutline)
        assertFalse(AppIconOverride.Pack("p", "d").isMonochromeOutline)
    }

    @Test
    fun `picked icons are stored by app key and survive a round trip`() {
        val icons = mapOf("com.a|0" to "outline:PHONE", "com.b|10" to "pack:com.example.pack:b")
        assertEquals(icons, decodeAppKeyValues(encodeAppKeyValues(icons)))
    }

    @Test
    fun `applyCustomAppIcons sets the picked id, skips private space and keeps the list when nothing changes`() {
        val apps = listOf(app("com.a"), app("com.private", isPrivate = true))
        assertSame(apps, applyCustomAppIcons(apps, emptyMap()))
        assertSame(apps, applyCustomAppIcons(apps, mapOf("com.other|0" to "original")))

        val result = applyCustomAppIcons(apps, mapOf("com.a|0" to "original", "com.private|0" to "original"))
        assertEquals(listOf("original", null), result.map { it.iconOverrideId })
    }
}
