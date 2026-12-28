package com.kaz.midnight

import android.graphics.Color

/**
 * Parses a tag color, returning null instead of throwing for invalid input.
 */
internal fun parseTagColor(hex: String): Int? = try {
    Color.parseColor(hex.trim())
} catch (_: Exception) {
    null
}

/**
 * Returns a canonical "#RRGGBB" color string, or null if [hex] is invalid.
 */
internal fun normalizeTagColor(hex: String): String? =
    parseTagColor(hex)?.let { String.format("#%06X", 0xFFFFFF and it) }
