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

class ShadowTest {

    private val legacyNow = LocalDateTime.of(2030, 1, 15, 8, 0)
    private val fix = BugFixMovedToCore("o.is_deleted = 'N'")

    private val legacyRepeated = 2L
    private val deleted = 3L
    private val dueAtLegacyNowOnly = 5L
    private val newOnly = 6L

    private fun evidence(
        sql: String = "SELECT ... WHERE o.site = :site AND o.is_deleted = 'N' AND (...)",
        orderRowsWithId: (Long) -> Int = { 1 },
    ) = Evidence(
        legacyNow = legacyNow,
        productionSql = sql,
        rerunAt = { now -> if (now == legacyNow) setOf(1L, legacyRepeated, dueAtLegacyNowOnly) else setOf(1L, legacyRepeated) },
        rowSatisfies = { id, _ -> id != deleted },
        orderRowsWithId = orderRowsWithId,
    )

    @Test fun identicalSidesAreClean() {
        val r = Shadow.compare("S", listOf(1, 2), listOf(1, 2), emptySet(), evidence())
        assertTrue(r.clean, r.render())
        assertEquals(2, r.matched)
    }

    @Test fun eachChangeProvesItsOwnCase() {
        val legacy = listOf(1L, legacyRepeated, legacyRepeated, deleted, dueAtLegacyNowOnly)
        val r = Shadow.compare("S", legacy, listOf(1L, legacyRepeated), setOf(fix, JoinDuplicatesRemoved, BoundNowReplacesSysdate), evidence())
        r.assertClean()
        val by = r.verdicts.associate { it.diff.orderId to (it as Verdict.Explained).by }
        assertEquals(mapOf(legacyRepeated to JoinDuplicatesRemoved, deleted to fix, dueAtLegacyNowOnly to BoundNowReplacesSysdate), by)
    }

    @Test fun aRepeatedIdWithTwoOrderRowsIsNotAJoinArtifact() {
        val ev = evidence(orderRowsWithId = { 2 })
        val r = Shadow.compare("S", listOf(1L, legacyRepeated, legacyRepeated), listOf(1L, legacyRepeated), setOf(JoinDuplicatesRemoved), ev)
        assertFalse(r.clean)
        assertTrue("2 rows" in (r.verdicts.single() as Verdict.Unexplained).refusals.getValue(JoinDuplicatesRemoved), r.render())
    }

    @Test fun anUndeclaredDifferenceFailsWithTheRefusals() {
        val r = Shadow.compare("S", listOf(1, 2, 7), listOf(1, 2), setOf(fix, BoundNowReplacesSysdate), evidence())
        assertFalse(r.clean)
        val u = r.verdicts.single() as Verdict.Unexplained
        assertEquals(setOf(fix, BoundNowReplacesSysdate), u.refusals.keys)
        assertThrows<AssertionError> { r.assertClean() }
    }

    @Test fun aFixProductionDoesNotApplyExplainsNothing() {
        val r = Shadow.compare("S", listOf(1L, deleted), listOf(1), setOf(fix), evidence(sql = "SELECT ... WHERE o.site = :site"))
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
        val notSelectedAtLegacyNow = Evidence(legacyNow, "", { setOf(1L) }, { _, _ -> true }, { 1 })
        Shadow.compare("S", listOf(1), listOf(1L, newOnly), setOf(BoundNowReplacesSysdate), notSelectedAtLegacyNow).assertClean()
        val selectedAtLegacyNow = Evidence(legacyNow, "", { setOf(1L, newOnly) }, { _, _ -> true }, { 1 })
        assertFalse(Shadow.compare("S", listOf(1), listOf(1L, newOnly), setOf(BoundNowReplacesSysdate), selectedAtLegacyNow).clean)
    }
}
