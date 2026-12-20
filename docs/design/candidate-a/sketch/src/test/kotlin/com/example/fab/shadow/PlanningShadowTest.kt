package com.example.fab.shadow

import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.legacy.common.LegacyOrderRow
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.time.Duration

/**
 * O8 shadow comparison for planning, legacy sites A, B, C. The four guards against hiding a
 * regression (rationale.md, "Shadow"):
 *   1. differences are explained by data predicates, never by ids        (ExpectedDifference)
 *   2. every allowed difference must fire on the fixture                   (shadowMatchesLegacy)
 *   3. dropping any filter from any site must be caught as unexplained     (droppingAnyFilterIsCaught)
 *   4. legacy sources cannot change silently                               (legacyIsFrozen)
 *
 * Fixture: shadow/planning-fixture.sql, inserted by this class before its tests run, on line "LS",
 * with dates relative to SYSDATE at insert time (legacy SQL reads the real SYSDATE, so absolute dates
 * cannot work). Per site it holds: rows both sides select, rows both sides reject (one per filter of
 * that site, so guard 3 has something to see), and one row per expected difference of that site.
 *
 * ctx.now = (SYSDATE read right after the insert) - [UNIT_OF_WORK_SKEW]. The skew stands in for the
 * real gap between "the unit of work read its time" and "the legacy statement ran" (milliseconds in
 * production), stretched to 2 h so the boundary rows (due = insert time + window - 1 h) land in the gap
 * whatever the test speed and DATE second rounding. Holds while the class runs in under 1 h.
 */
@QuarkusTest
class PlanningShadowTest {

    // @Inject lateinit var jdbi: Jdbi; @Inject lateinit var ds: AgroalDataSource
    // @Inject lateinit var resolver: Resolver; @Inject lateinit var spec: PlanningOrderQuery

    /** Legacy entry points. Site ids appear only here and in legacy/ (test code, outside the literal scan). */
    private val legacy: Map<String, (String) -> List<LegacyOrderRow>> = TODO(
        """mapOf("A" to PlanningA(ds)::candidates, "B" to PlanningB(ds)::candidates, "C" to PlanningC(ds)::candidates)""",
    )

    /** What each legacy site may differ by. Must match docs/migration/planning.md; each entry must fire. */
    private val allowed: Map<String, Set<ExpectedDifference>> = mapOf(
        "A" to setOf(ExpectedDifference.TIME_READ_ONCE),
        "B" to setOf(ExpectedDifference.DELETED_ORDERS_EXCLUDED, ExpectedDifference.JOIN_DUPLICATES_REMOVED, ExpectedDifference.TIME_READ_ONCE),
        "C" to setOf(ExpectedDifference.DELETED_ORDERS_EXCLUDED, ExpectedDifference.JOIN_DUPLICATES_REMOVED),
    )

    @Test
    fun legacySitesAreDeclared() {
        // legacy.keys == allowed.keys, and legacy.keys is a subset of loadProfileDocument().sites.keys
        TODO("not implemented")
    }

    /** Guards 1 and 2. One dynamic test per legacy site; prints the report either way. */
    @TestFactory
    fun shadowMatchesLegacy(): List<DynamicTest> {
        // for each site: report = ShadowComparison(jdbi, spec).run(resolver, SiteContext(id), ctx, PlanRequest("LS", 0), legacy[id], allowed[id])
        //   println(report.render())
        //   assert report.unexplained.isEmpty()
        //   assert report.explained.keys == allowed[id]          // every allowance fired, none stale
        TODO("not implemented")
    }

    /**
     * Guard 3, derived from the real profile (no hand list): for every legacy site, every module and
     * every filter in its effective list, build a mutated ProfileDocument without that filter
     *   - entry only in the site layer: remove it there
     *   - entry inherited from default (overridden or not): remove the site's entry for that key and
     *     append { use: key, enabled: false }
     * compile it into a mutant Resolver (internal constructor, same jdbi), run the comparison, and
     * assert report.unexplained is NOT empty. Fails when a predicate explains too much, or when the
     * fixture has no row that the filter rejects.
     */
    @TestFactory
    fun droppingAnyFilterIsCaught(): List<DynamicTest> = TODO("not implemented")

    /**
     * The `when (site)` sort versus the site's SequenceRule, no allowed differences.
     * For each legacy site: take the new rows, map them to LegacyOrderRow, sort with legacy
     * sortForSite under LegacySite.set(id), sort the new rows with resolver.policy(site, SequenceRule::class);
     * the id sequences must be equal.
     */
    @TestFactory
    fun sequenceMatchesLegacySort(): List<DynamicTest> = TODO("not implemented")

    /**
     * Guard 4. Editing legacy to agree with new code would hide a regression as well as an allowance
     * would. SHA-256 of every file under src/test/kotlin/com/example/fab/legacy (line endings
     * normalized to LF first, so a Windows checkout does not change the hash) must equal
     * src/test/resources/shadow/legacy.sha256. Updating that file is a deliberate, reviewed act
     * (AGENTS.md rule S2).
     */
    @Test
    fun legacyIsFrozen(): Unit = TODO("not implemented")

    companion object {
        val UNIT_OF_WORK_SKEW: Duration = Duration.ofHours(2)
    }
}
