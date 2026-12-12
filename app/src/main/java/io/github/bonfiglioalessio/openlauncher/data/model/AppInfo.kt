package io.github.bonfiglioalessio.openlauncher.data.model

import android.os.UserHandle
import androidx.compose.runtime.Immutable
import java.text.Normalizer

private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
private val NON_ALNUM_REGEX = Regex("[^\\p{Alnum}]")

/**
 * Normalizes an app label for diacritic-insensitive search: decomposes Unicode accents,
 * removes punctuation/whitespace, and lowercases.
 */
fun normalizeAppLabel(text: String): String {
    if (text.isBlank()) return ""
    val decomposed = Normalizer.normalize(text, Normalizer.Form.NFD)
    return DIACRITICS_REGEX.replace(decomposed, "")
        .let { NON_ALNUM_REGEX.replace(it, "") }
        .lowercase()
}

/**
 * Computes the A-Z or '#' section header character for an app label after stripping accents.
 */
fun computeSectionChar(label: String): Char {
    val trimmed = label.trimStart()
    if (trimmed.isEmpty()) return '#'
    val decomposed = Normalizer.normalize(trimmed.substring(0, 1), Normalizer.Form.NFD)
    val stripped = DIACRITICS_REGEX.replace(decomposed, "")
    val ch = stripped.firstOrNull()?.uppercaseChar() ?: return '#'
    return if (ch in 'A'..'Z') ch else '#'
}

private val WORD_SPLIT_REGEX = Regex("[^\\p{Alnum}]+")

/**
 * Extracts lowercase initials from word starts and uppercase transitions
 * (e.g. "Foody Tracker" -> "ft", "WhatsApp" -> "wa", "YT Music" -> "ytm").
 */
fun extractAppInitials(label: String): String {
    if (label.isBlank()) return ""
    val stripped = DIACRITICS_REGEX.replace(Normalizer.normalize(label, Normalizer.Form.NFD), "")
    val sb = StringBuilder(8)
    var prevWasSeparator = true
    for (ch in stripped) {
        if (!ch.isLetterOrDigit()) {
            prevWasSeparator = true
        } else {
            if (prevWasSeparator || ch.isUpperCase()) {
                sb.append(ch.lowercaseChar())
            }
            prevWasSeparator = false
        }
    }
    return sb.toString()
}

private fun isOrderedSubsequence(query: String, target: String): Boolean {
    var qi = 0
    for (ch in target) {
        if (ch == query[qi]) {
            qi++
            if (qi == query.length) return true
        }
    }
    return false
}

/**
 * Scores how well an app matches a user search query (higher = better, 0 = no match).
 */
fun scoreAppSearchMatch(
    appLabel: String,
    normalizedLabel: String,
    rawQuery: String,
    normalizedQuery: String,
): Int {
    val trimmed = rawQuery.trim()
    if (trimmed.isEmpty()) return 0

    if (appLabel.startsWith(trimmed, ignoreCase = true) ||
        (normalizedQuery.isNotEmpty() && normalizedLabel.startsWith(normalizedQuery))
    ) {
        return 100
    }

    val strippedWords = DIACRITICS_REGEX
        .replace(Normalizer.normalize(appLabel, Normalizer.Form.NFD), "")
        .split(WORD_SPLIT_REGEX)
    val matchesWordPrefix = strippedWords.any { word ->
        word.isNotEmpty() && (
            word.startsWith(trimmed, ignoreCase = true) ||
                (normalizedQuery.isNotEmpty() && word.lowercase().startsWith(normalizedQuery))
            )
    }
    if (matchesWordPrefix) return 80

    if (normalizedQuery.isNotEmpty() && extractAppInitials(appLabel).startsWith(normalizedQuery)) {
        return 60
    }

    if (appLabel.contains(trimmed, ignoreCase = true) ||
        (normalizedQuery.isNotEmpty() && normalizedLabel.contains(normalizedQuery))
    ) {
        return 40
    }

    if (normalizedQuery.length >= 2 &&
        normalizedLabel.isNotEmpty() &&
        normalizedLabel[0] == normalizedQuery[0] &&
        isOrderedSubsequence(normalizedQuery, normalizedLabel)
    ) {
        return 20
    }

    return 0
}

@Immutable
data class AppInfo(
    val appLabel: String,
    val packageName: String,
    val activityClassName: String?,
    val userHandle: UserHandle,
    val userSerialNumber: Long = 0L,
    /** Pre-computed NFD-normalized, punctuation-stripped lowercase label for fast search. */
    val normalizedLabel: String = normalizeAppLabel(appLabel),
    /** Pre-computed section bucket ('A'..'Z' or '#'). */
    val sectionChar: Char = computeSectionChar(appLabel),
    val firstInstallTime: Long = 0L,
    val isSystemApp: Boolean = false,
    val isWorkProfile: Boolean = false,
    val isProfilePaused: Boolean = false,
    /** Belongs to the Android 15+ Private Space: never persisted (favorites, search history, recents). */
    val isPrivateSpace: Boolean = false,
    /** Label reported by the system; differs from [appLabel] when the user renamed the app. */
    val systemLabel: String = appLabel,
    /** Icon the user picked (`AppIconOverride.id`), or null for the icon pack default. */
    val iconOverrideId: String? = null,
) : Comparable<AppInfo> {
    val hasCustomLabel: Boolean get() = appLabel != systemLabel

    val appKey: String get() = "$packageName|$userSerialNumber"

    override fun compareTo(other: AppInfo): Int =
        appLabel.compareTo(other.appLabel, ignoreCase = true)
}
