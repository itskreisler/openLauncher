package io.github.bonfiglioalessio.openlauncher.util

import android.util.Xml
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.StringReader

@RunWith(RobolectricTestRunner::class)
class IconPackParserTest {

    private fun parseXml(xml: String): IconPackMapping {
        val parser = Xml.newPullParser()
        parser.setInput(StringReader(xml))
        return parseAppFilterXml(parser)
    }

    @Test
    fun `parseAppFilterXml extracts full components, expands shorthand classes, and sets first package fallback`() {
        val xml = """
            <resources>
                <item component="ComponentInfo{com.whatsapp/com.whatsapp.HomeActivity}" drawable="whatsapp" />
                <item component="ComponentInfo{com.whatsapp/.AliasActivity}" drawable="whatsapp_alt" />
                <item component="ComponentInfo{com.spotify.music/.MainActivity}" drawable="spotify" />
                <item component="BadFormat" drawable="ignored" />
                <item component="ComponentInfo{com.empty/}" drawable="ignored" />
                <item component="ComponentInfo{com.nodrawable/.Main}" drawable="" />
            </resources>
        """.trimIndent()

        val mapping = parseXml(xml)

        assertEquals("whatsapp", mapping.byComponent["com.whatsapp/com.whatsapp.HomeActivity"])
        assertEquals("whatsapp_alt", mapping.byComponent["com.whatsapp/com.whatsapp.AliasActivity"])
        assertEquals("spotify", mapping.byComponent["com.spotify.music/com.spotify.music.MainActivity"])
        assertEquals("whatsapp", mapping.byPackage["com.whatsapp"])
        assertEquals("spotify", mapping.byPackage["com.spotify.music"])
        assertNull(mapping.byPackage["com.empty"])
        assertNull(mapping.byPackage["com.nodrawable"])
    }

    @Test
    fun `parseDrawableXml lists item drawables and skips categories and blanks`() {
        val parser = Xml.newPullParser()
        parser.setInput(
            StringReader(
                """
                <resources>
                    <category title="Apps" />
                    <item drawable="whatsapp" />
                    <item drawable=" spotify " />
                    <item drawable="" />
                </resources>
                """.trimIndent(),
            ),
        )
        assertEquals(listOf("whatsapp", "spotify"), parseDrawableXml(parser))
    }
}
