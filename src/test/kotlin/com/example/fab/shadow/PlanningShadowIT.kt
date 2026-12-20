package com.example.fab.shadow

import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import com.example.fab.core.planning.PlanRequest
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.core.planning.SequenceRule
import com.example.fab.core.profile.loadProfileDocument
import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.SiteHolder
import com.example.fab.legacy.common.sortForSite
import com.example.fab.legacy.sitea.PlanningA
import com.example.fab.legacy.siteb.PlanningB
import com.example.fab.legacy.sitec.PlanningC
import com.example.fab.shadow.MigrationChange.BoundNowReplacesSysdate
import com.example.fab.shadow.MigrationChange.BugFixMovedToCore
import com.example.fab.shadow.MigrationChange.JoinDuplicatesRemoved
import io.agroal.api.AgroalDataSource
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.TestInstance
import java.time.LocalDateTime

/**
 * O8 for planning: each legacy copy's select step and the new composed query, on the same Oracle rows,
 * compared with the pure shadow core (Shadow.kt). No allow list: every difference must be proved by a
 * MigrationChange declared for that site, and every declared change must prove something.
 *
 * Fixture: shadow/planning-fixture.sql, line LS, dates relative to SYSDATE at insert time.
 * Time: legacy SYSDATE is pinned by reading `SELECT SYSDATE FROM dual` before and after the legacy
 * call, retried until both agree (DATE has second resolution). The new side's now is that value
 * minus [SKEW]. The skew stands in for the real gap between "the unit of work read its time" and "the
 * legacy statement ran", stretched so the boundary rows (due = insert time + window - 1 h) fall in the
 * gap whatever the test speed. Holds while the class runs in under 1 h. Against real data the same
 * class runs with real time and the same proofs.
 */
@QuarkusTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlanningShadowIT {

    @Inject lateinit var jdbi: Jdbi
    @Inject lateinit var ds: AgroalDataSource
    @Inject lateinit var resolver: Resolver
    @Inject lateinit var spec: PlanningOrderQuery

    /** Legacy entry points: the one list of sites this test covers. */
    private val legacy: Map<String, (String) -> List<LegacyOrderRow>> by lazy {
        mapOf("A" to PlanningA(ds)::candidates, "B" to PlanningB(ds)::candidates, "C" to PlanningC(ds)::candidates)
    }

    /** What the migration changes on purpose, per site. Why: docs/migration/planning.md rows D1, D8, D9. */
    private val declared: Map<String, Set<MigrationChange>> = mapOf(
        "A" to setOf(BoundNowReplacesSysdate),
        "B" to setOf(DELETED_EXCLUDED, JoinDuplicatesRemoved, BoundNowReplacesSysdate),
        "C" to setOf(DELETED_EXCLUDED, JoinDuplicatesRemoved),
    )

    @BeforeAll fun fixture() {
        val text = javaClass.classLoader.getResource("shadow/planning-fixture.sql")!!.readText()
        val statements = text.lines().filterNot { it.trimStart().startsWith("--") }.joinToString("\n")
            .split(Regex(""";\s*\n""")).map { it.trim().removeSuffix(";") }.filter { it.isNotBlank() }
        jdbi.useHandle<Exception> { h -> statements.forEach { h.execute(it) } }
    }

    @Test fun legacySitesAreDeclared() {
        assertEquals(legacy.keys, declared.keys)
        assertTrue(loadProfileDocument().sites.keys.containsAll(legacy.keys))
    }

    @TestFactory fun shadowMatchesLegacy(): List<DynamicTest> = legacy.keys.map { site ->
        dynamicTest(site) {
            val (legacyRows, legacyNow) = pinned { asSite(site) { legacy.getValue(site)(LINE) } }
            val newIds = selectAt(site, legacyNow.minus(SKEW))
            val ev = Evidence(
                legacyNow = legacyNow,
                productionSql = resolver.explain(site).sql.getValue(spec.module),
                rerunAt = { now -> selectAt(site, now).toSet() },
                rowSatisfies = ::rowSatisfies,
            )
            val report = Shadow.compare(site, legacyRows.map { it.id }, newIds, declared.getValue(site), ev)
            println(report.render())
            report.assertClean()
        }
    }

    /**
     * Legacy D6: the `when (site)` sort versus the site's SequenceRule, no differences allowed.
     * Both sort the new rows (legacy's input arrives ORDER BY o.id, so do these).
     */
    @TestFactory fun sequenceMatchesLegacySort(): List<DynamicTest> = legacy.keys.map { site ->
        dynamicTest(site) {
            val rows = resolver.select(SiteContext(site), QueryContext(sysdate()), spec, PlanRequest(LINE, 0))
            assertTrue(rows.size >= 2, "site $site: too few rows to compare a sequence")
            val legacyOrder = asSite(site) { sortForSite(rows.map { LegacyOrderRow(it.id, it.priority, it.dueDate, it.createdAt, it.qty) }) }.map { it.id }
            val newOrder = rows.sortedWith(resolver.policy(SiteContext(site), SequenceRule).comparator()).map { it.id }
            assertEquals(legacyOrder, newOrder)
        }
    }

    private fun selectAt(site: String, now: LocalDateTime): List<Long> =
        resolver.select(SiteContext(site), QueryContext(now), spec, PlanRequest(LINE, 0)).map { it.id }

    private fun <T> asSite(site: String, block: () -> T): T {
        SiteHolder.set(site)
        try { return block() } finally { SiteHolder.clear() }
    }

    /** Runs [block] until SYSDATE reads the same before and after it: that value is what its statement saw. */
    private fun <T> pinned(block: () -> T): Pair<T, LocalDateTime> {
        repeat(5) {
            val before = sysdate()
            val result = block()
            if (sysdate() == before) return result to before
        }
        throw AssertionError("SYSDATE moved during every legacy call; cannot pin legacy time")
    }

    private fun sysdate(): LocalDateTime = jdbi.withHandle<LocalDateTime, Exception> { h ->
        h.createQuery("SELECT SYSDATE FROM dual").mapTo(LocalDateTime::class.java).one()
    }

    private fun rowSatisfies(id: Long, condition: String): Boolean = jdbi.withHandle<Boolean, Exception> { h ->
        h.createQuery("SELECT COUNT(*) FROM orders o WHERE o.id = :id AND ($condition)").bind("id", id).mapTo(Int::class.java).one() == 1
    }

    private companion object {
        const val LINE = "LS"
        val SKEW: java.time.Duration = java.time.Duration.ofHours(2)
        val DELETED_EXCLUDED = BugFixMovedToCore("o.is_deleted = 'N'")
    }
}
