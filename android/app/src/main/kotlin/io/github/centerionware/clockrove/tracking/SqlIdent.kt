package io.github.centerionware.clockrove.tracking

/**
 * Central safety boundary for the few SQLite statements that must name an
 * identifier or emit a placeholder list. SQLite cannot bind table, column,
 * PRAGMA, or trigger identifiers, so callers pass an explicit compiled
 * allowlist and every interpolated identifier is strictly validated and quoted.
 */
internal object SqlIdent {
    private val identifierPattern = Regex("[A-Za-z_][A-Za-z0-9_]*")

    fun quote(identifier: String, allowed: Collection<String>): String {
        require(identifier in allowed) { "INVALID_SQL_IDENTIFIER" }
        return quoteSchema(identifier)
    }

    /**
     * For identifiers read from SQLite's own schema metadata (PRAGMA/sqlite_master),
     * never from archive, widget, intent, or UI input. Strictly validated and quoted.
     */
    fun quoteSchema(identifier: String): String {
        require(identifierPattern.matches(identifier)) { "INVALID_SQL_IDENTIFIER" }
        return "\"" + identifier + "\""
    }

    fun columns(identifiers: Iterable<String>, allowed: Collection<String>): String =
        identifiers.joinToString(",") { quote(it, allowed) }

    fun columnsSchema(identifiers: Iterable<String>): String =
        identifiers.joinToString(",") { quoteSchema(it) }

    fun columnsWithLengths(columns: Iterable<String>, lengthColumns: Iterable<String>): String =
        columns.joinToString(",") { quoteSchema(it) } +
            lengthColumns.joinToString("") { ",length(" + quoteSchema(it) + ")" }

    fun assignments(identifiers: Iterable<String>, allowed: Collection<String>): String =
        identifiers.joinToString(",") { quote(it, allowed) + "=?" }

    fun predicates(identifiers: Iterable<String>, allowed: Collection<String>): String =
        identifiers.joinToString(" AND ") { quote(it, allowed) + "=?" }

    fun predicatesSchema(identifiers: Iterable<String>): String =
        identifiers.joinToString(" AND ") { quoteSchema(it) + "=?" }

    fun placeholders(count: Int): String {
        require(count > 0) { "INVALID_SQL_PLACEHOLDERS" }
        return List(count) { "?" }.joinToString(",")
    }

    fun requireSelected(identifier: String, allowed: Collection<String>): String {
        require(identifier in allowed && isValid(identifier)) { "INVALID_SQL_IDENTIFIER" }
        return identifier
    }

    fun isValid(identifier: String): Boolean = identifierPattern.matches(identifier)
}
