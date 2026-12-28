package com.kaz.midnight

/**
 * Builds a SQLite LIKE pattern that matches [query] literally as a substring.
 *
 * The `%` and `_` wildcards (and the escape character itself) in user input are
 * escaped with a backslash, so the query must be used together with
 * `LIKE :pattern ESCAPE '\'`.
 */
internal fun likeContainsPattern(query: String): String {
    val escaped = query
        .replace("\\", "\\\\")
        .replace("%", "\\%")
        .replace("_", "\\_")
    return "%$escaped%"
}
