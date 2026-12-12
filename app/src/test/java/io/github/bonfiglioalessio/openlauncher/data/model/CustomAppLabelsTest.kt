package io.github.bonfiglioalessio.openlauncher.data.model

import android.os.Process
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class CustomAppLabelsTest {

    private val userHandle = Process.myUserHandle()

    private fun app(label: String, pkg: String, serial: Long = 0L, isPrivate: Boolean = false) = AppInfo(
        appLabel = label,
        packageName = pkg,
        activityClassName = "$pkg.Main",
        userHandle = userHandle,
        userSerialNumber = serial,
        isPrivateSpace = isPrivate,
    )

    @Test
    fun `labels survive an encode and decode round trip, blank ones are dropped`() {
        val labels = mapOf(
            "com.google.authenticator|0" to "Google Auth",
            "com.microsoft.authenticator|0" to "MS Auth | work",
            "com.blank|0" to "   ",
        )
        val decoded = decodeCustomAppLabels(encodeCustomAppLabels(labels))
        assertEquals(
            mapOf(
                "com.google.authenticator|0" to "Google Auth",
                "com.microsoft.authenticator|0" to "MS Auth | work",
            ),
            decoded,
        )
    }

    @Test
    fun `sanitize strips line breaks and caps the length`() {
        assertEquals("Bank work", sanitizeCustomAppLabel("  Bank\nwork \t"))
        assertEquals(MAX_CUSTOM_APP_LABEL_LENGTH, sanitizeCustomAppLabel("x".repeat(80)).length)
    }

    @Test
    fun `renamed apps move to their new section and keep the system label`() {
        val google = app("Authenticator", "com.google.authenticator")
        val microsoft = app("Authenticator", "com.microsoft.authenticator")
        val chrome = app("Chrome", "com.android.chrome")

        val result = applyCustomAppLabels(
            listOf(google, microsoft, chrome),
            mapOf("com.microsoft.authenticator|0" to "Microsoft Auth"),
        )

        assertEquals(listOf("Authenticator", "Chrome", "Microsoft Auth"), result.map { it.appLabel })
        val renamed = result.last()
        assertEquals('M', renamed.sectionChar)
        assertEquals("microsoftauth", renamed.normalizedLabel)
        assertEquals("Authenticator", renamed.systemLabel)
        assertTrue(renamed.hasCustomLabel)
        assertFalse(result.first().hasCustomLabel)
    }

    @Test
    fun `labels are scoped to the profile and never applied to private space`() {
        val personal = app("Bank", "com.bank", serial = 0L)
        val work = app("Bank", "com.bank", serial = 10L)
        val private = app("Bank", "com.bank", serial = 11L, isPrivate = true)

        val result = applyCustomAppLabels(
            listOf(personal, work, private),
            mapOf("com.bank|10" to "Work bank", "com.bank|11" to "Secret"),
        )

        assertEquals("Bank", result.first { it.userSerialNumber == 0L }.appLabel)
        assertEquals("Work bank", result.first { it.userSerialNumber == 10L }.appLabel)
        assertEquals("Bank", result.first { it.userSerialNumber == 11L }.appLabel)
    }

    @Test
    fun `no labels returns the same list instance`() {
        val apps = listOf(app("Chrome", "com.android.chrome"))
        assertSame(apps, applyCustomAppLabels(apps, emptyMap()))
        assertSame(apps, applyCustomAppLabels(apps, mapOf("com.other|0" to "Other")))
    }
}
