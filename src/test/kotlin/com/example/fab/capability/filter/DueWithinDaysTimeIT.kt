package com.example.fab.capability.filter

import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.support.FIXED_NOW
import com.example.fab.support.probeSelect
import io.quarkus.test.junit.QuarkusTest
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.validation.Validator
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.util.TimeZone

@QuarkusTest
class DueWithinDaysTimeIT {

    @Inject lateinit var filters: Instance<OrderFilter<*>>
    @Inject lateinit var jdbi: Jdbi
    @Inject lateinit var validator: Validator

    private fun boundaryIds() =
        probeSelect(filters.toList(), validator, jdbi, "due-within-days", DueWithinDaysParams(7), FIXED_NOW).toSet() intersect
            setOf(SECOND_BEFORE_CUTOFF, AT_CUTOFF, SECOND_AFTER_CUTOFF)

    @Test fun boundaryRows() = assertEquals(setOf(SECOND_BEFORE_CUTOFF, AT_CUTOFF), boundaryIds())

    @Test fun resultDoesNotShiftWithJvmZone() {
        val original = TimeZone.getDefault()
        try {
            for (zone in listOf("UTC", "Asia/Taipei")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                assertEquals(setOf(SECOND_BEFORE_CUTOFF, AT_CUTOFF), boundaryIds(), "JVM zone $zone")
            }
        } finally {
            TimeZone.setDefault(original)
        }
    }

    @Test fun dateColumnIsNotConverted() {
        val sql = DueWithinDaysFilter().toSql(DueWithinDaysParams(7), QueryContext(FIXED_NOW), "f0").sql
        // EXPLAIN PLAN types binds as VARCHAR2, so a TIMESTAMP literal stands for the LocalDateTime bind
        // (which reaches Oracle as TIMESTAMP).
        val ts = "TIMESTAMP '2030-01-22 08:00:00'"
        val good = plan("good", "SELECT o.id FROM orders o WHERE " + sql.replace(":f0_cutoff", ts))
        val bad = plan("bad", "SELECT o.id FROM orders o WHERE o.due_date <= $ts")
        val converted = Regex("""INTERNAL_FUNCTION\("O"\."DUE_DATE"\)""")
        assertTrue("\"O\".\"DUE_DATE\"" in good, good)
        assertFalse(converted.containsMatchIn(good), good)
        assertTrue(converted.containsMatchIn(bad), "negative control did not show a conversion:\n$bad")
    }

    private fun plan(id: String, sql: String): String = jdbi.withHandle<String, Exception> { h ->
        h.execute("EXPLAIN PLAN SET STATEMENT_ID = '$id' FOR $sql")
        h.createQuery("SELECT plan_table_output FROM TABLE(DBMS_XPLAN.DISPLAY('PLAN_TABLE', '$id', 'BASIC +PREDICATE'))")
            .mapTo(String::class.java).list().joinToString("\n")
    }

    private companion object {
        const val SECOND_BEFORE_CUTOFF = 111L
        const val AT_CUTOFF = 112L
        const val SECOND_AFTER_CUTOFF = 113L
    }
}
