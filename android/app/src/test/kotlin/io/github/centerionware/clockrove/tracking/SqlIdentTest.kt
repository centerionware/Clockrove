package io.github.centerionware.clockrove.tracking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class SqlIdentTest {
    @Test fun quotesOnlyAllowlistedIdentifiers() {
        val allowed = setOf("jobs", "name")
        assertEquals("\"jobs\"", SqlIdent.quote("jobs", allowed))
        assertThrows(IllegalArgumentException::class.java) {
            SqlIdent.quote("jobs; DROP TABLE jobs", allowed)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SqlIdent.quote("invoices", allowed)
        }
        assertThrows(IllegalArgumentException::class.java) {
            SqlIdent.quoteSchema("jobs\"; DROP TABLE jobs; --")
        }
    }

    @Test fun buildsQuotedColumnListsAndBoundPredicates() {
        val allowed = setOf("id", "job_id")
        assertEquals("\"id\",\"job_id\"", SqlIdent.columns(listOf("id", "job_id"), allowed))
        assertEquals("\"id\"=? AND \"job_id\"=?", SqlIdent.predicates(listOf("id", "job_id"), allowed))
        assertEquals("\"id\"=?,\"job_id\"=?", SqlIdent.assignments(listOf("id", "job_id"), allowed))
        assertEquals("?,?,?", SqlIdent.placeholders(3))
        assertThrows(IllegalArgumentException::class.java) { SqlIdent.placeholders(0) }
        assertEquals("jobs", SqlIdent.requireSelected("jobs", allowed + "jobs"))
        assertThrows(IllegalArgumentException::class.java) {
            SqlIdent.requireSelected("jobs; DROP TABLE jobs", setOf("jobs; DROP TABLE jobs"))
        }
        assertTrue(SqlIdent.isValid("settings_money"))
        assertFalse(SqlIdent.isValid("settings-money"))
    }
}
