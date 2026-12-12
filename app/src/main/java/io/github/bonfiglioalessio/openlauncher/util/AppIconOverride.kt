package io.github.bonfiglioalessio.openlauncher.util

/**
 * Icon the user picked for one app, stored as a short id next to its `appKey`:
 * - `original`: the app's own icon, ignoring the active icon pack;
 * - `outline:<GLYPH>`: one of the built-in [OutlineGlyph]s;
 * - `pack:<package>:<drawable>`: a drawable from an installed icon pack.
 */
sealed interface AppIconOverride {
    val id: String

    /** Colored icons must not be inverted inside light sheets; outline glyphs are white strokes. */
    val isMonochromeOutline: Boolean get() = this is Outline

    data object Original : AppIconOverride {
        override val id: String = ORIGINAL_ID
    }

    data class Outline(val glyph: OutlineGlyph) : AppIconOverride {
        override val id: String = "$OUTLINE_PREFIX${glyph.name}"
    }

    data class Pack(val packPackage: String, val drawableName: String) : AppIconOverride {
        override val id: String = "$PACK_PREFIX$packPackage:$drawableName"
    }

    companion object {
        private const val ORIGINAL_ID = "original"
        private const val OUTLINE_PREFIX = "outline:"
        private const val PACK_PREFIX = "pack:"

        /** Returns null for ids from an older or unknown format, so the default icon is used. */
        fun parse(id: String?): AppIconOverride? {
            if (id.isNullOrBlank()) return null
            return when {
                id == ORIGINAL_ID -> Original
                id.startsWith(OUTLINE_PREFIX) ->
                    OutlineGlyph.entries.firstOrNull { it.name == id.removePrefix(OUTLINE_PREFIX) }
                        ?.let(::Outline)
                id.startsWith(PACK_PREFIX) -> {
                    val rest = id.removePrefix(PACK_PREFIX)
                    val split = rest.indexOf(':')
                    if (split <= 0 || split == rest.length - 1) {
                        null
                    } else {
                        Pack(rest.substring(0, split), rest.substring(split + 1))
                    }
                }
                else -> null
            }
        }
    }
}
