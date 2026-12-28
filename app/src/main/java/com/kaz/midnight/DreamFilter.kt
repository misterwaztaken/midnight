package com.kaz.midnight

/**
 * Case-insensitive substring match used for dream search.
 *
 * Kotlin's contains(ignoreCase = true) handles Unicode case folding, unlike
 * SQLite's LIKE operator which is only case-insensitive for ASCII letters.
 */
internal fun matchesDreamQuery(content: String, query: String): Boolean =
    query.isEmpty() || content.contains(query, ignoreCase = true)
