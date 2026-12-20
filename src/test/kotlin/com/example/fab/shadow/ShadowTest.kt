package com.example.fab.shadow

import com.example.fab.shadow.MigrationChange.BoundNowReplacesSysdate
import com.example.fab.shadow.MigrationChange.BugFixMovedToCore
import com.example.fab.shadow.MigrationChange.JoinDuplicatesRemoved
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

/** The shadow core without a database: each proof accepts its own case and refuses the others. */
class ShadowTest {

    private val legacyNow = LocalDateTime.of(2030, 1, 15, 8, 0)
    private val fix = BugFixMovedToCore("o.is_deleted = 'N'")

    /** Rows 3 and 4 fail the fix; at legacy now the new query returns 1, 2 and 5. */
    private fun evidence(sql: String = "SELECT ... WHERE o.site = :site AND o.is_deleted = 'N' AND (...)") = Evidence(
        legacyNow = legacyNow,
        productionSql = sql,
        rerunAt = { now -> if (now == legacyNow) setOf(1L, 2L, 5L) else setOf(1L, 2L) },
        rowSatisfies = { id, _ -> id !in setOf(3L, 4L) },
    )

    @Test fun identicalSidesAreClean() {
        val r = Shadow.compare("S", listOf(1, 2), listOf(1, 2), emptySet(), evidence())
        assertTrue(r.clean, r.render())
        assertEquals(2, r.matched)
    }

    @Test fun eachChangeProvesItsOwnCase() {
        // 3: deleted (only legacy). 2: legacy twice. 5: legacy saw it at its SYSDATE.
        val r = Shadow.compare("S", listOf(1, 2, 2, 3, 5), listOf(1, 2), setOf(fix, JoinDuplicatesRemoved, BoundNowReplacesSysdate), evidence())
        r.assertClean()
        val by = r.verdicts.associate { it.diff.orderId to (it as Verdict.Explained).by }
        assertEquals(mapOf(2L to JoinDuplicatesRemoved, 3L to fix, 5L to BoundNowReplacesSysdate), by)
    }

    @Test fun anUndeclaredDifferenceFailsWithTheRefusals() {
        val r = Shadow.compare("S", listOf(1, 2, 7), listOf(1, 2), setOf(fix, BoundNowReplacesSysdate), evidence())
        assertFalse(r.clean)
        val u = r.verdicts.single() as Verdict.Unexplained
        assertEquals(setOf(fix, BoundNowReplacesSysdate), u.refusals.keys)
        assertThrows<AssertionError> { r.assertClean() }
    }

    @Test fun aFixProductionDoesNotApplyExplainsNothing() {
        val r = Shadow.compare("S", listOf(1, 3), listOf(1), setOf(fix), evidence(sql = "SELECT ... WHERE o.site = :site"))
        assertFalse(r.clean)
        assertTrue("does not contain" in (r.verdicts.single() as Verdict.Unexplained).refusals.getValue(fix))
    }

    @Test fun aRowThatSatisfiesTheFixIsNotExplainedByIt() {
        val r = Shadow.compare("S", listOf(1, 7), listOf(1), setOf(fix), evidence())
        assertFalse(r.clean)
    }

    @Test fun anIdleDeclarationFails() {
        val r = Shadow.compare("S", listOf(1, 2), listOf(1, 2), setOf(JoinDuplicatesRemoved), evidence())
        assertEquals(setOf(JoinDuplicatesRemoved), r.idle)
        assertFalse(r.clean)
    }

    @Test fun newSideDuplicatesFail() {
        val r = Shadow.compare("S", listOf(1, 2, 2), listOf(1, 2, 2), setOf(JoinDuplicatesRemoved), evidence())
        assertEquals(setOf(2L), r.newDuplicates)
        assertFalse(r.clean)
    }

    @Test fun onlyNewRowsNeedTheTimeProof() {
        // 6 is new only; at legacy now the new query does not return it, so legacy and new agree there.
        val ev = Evidence(legacyNow, "", { setOf(1L) }, { _, _ -> true })
        Shadow.compare("S", listOf(1), listOf(1, 6), setOf(BoundNowReplacesSysdate), ev).assertClean()
        val ev2 = Evidence(legacyNow, "", { setOf(1L, 6L) }, { _, _ -> true })
        assertFalse(Shadow.compare("S", listOf(1), listOf(1, 6), setOf(BoundNowReplacesSysdate), ev2).clean)
    }
}
