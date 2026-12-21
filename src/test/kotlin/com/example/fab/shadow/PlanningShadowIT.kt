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
import java.time.Duration
import java.time.LocalDateTime

@QuarkusTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlanningShadowIT {

    @Inject lateinit var jdbi: Jdbi
    @Inject lateinit var ds: AgroalDataSource
    @Inject lateinit var resolver: Resolver
    @Inject lateinit var spec: PlanningOrderQuery

    private val legacy: Map<String, (String) -> List<LegacyOrderRow>> by lazy {
        mapOf("A" to PlanningA(ds)::candidates, "B" to PlanningB(ds)::candidates, "C" to PlanningC(ds)::candidates)
    }

    private val declared: Map<String, Set<MigrationChange>> = mapOf(
        "A" to setOf(BoundNowReplacesSysdate),
        "B" to setOf(DELETED_EXCLUDED, JoinDuplicatesRemoved, BoundNowReplacesSysdate),
        "C" to setOf(DELETED_EXCLUDED, JoinDuplicatesRemoved),
    )

    private lateinit var fixtureInsertedAt: LocalDateTime

    @BeforeAll fun fixture() {
        val text = javaClass.classLoader.getResource("shadow/planning-fixture.sql")!!.readText()
        val boundaryRows = text.lines().zipWithNext().filter { (row, _) -> "X BoundNowReplacesSysdate" in row }.map { it.second }
        val margin = "- ${BOUNDARY_ROW_MARGIN.toHours()}/24,"
        assertTrue(boundaryRows.isNotEmpty() && boundaryRows.all { margin in it }, "boundary rows must set due = SYSDATE + window $margin")
        fixtureInsertedAt = sysdate()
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
            val (legacyRows, legacyNow) = atStableSysdate { asSite(site) { legacy.getValue(site)(LINE) } }
            assertTrue(Duration.between(fixtureInsertedAt, legacyNow) < MAX_TIME_SINCE_FIXTURE, "ran too long after the fixture; SKEW no longer holds")
            val newIds = selectAt(site, legacyNow.minus(SKEW))
            val ev = Evidence(
                legacyNow = legacyNow,
                productionSql = resolver.explain(site).sql.getValue(spec.module),
                rerunAt = { now -> selectAt(site, now).toSet() },
                rowSatisfies = ::rowSatisfies,
                orderRowsWithId = ::orderRowsWithId,
            )
            val report = Shadow.compare(site, legacyRows.map { it.id }, newIds, declared.getValue(site), ev)
            println(report.render())
            report.assertClean()
        }
    }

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

    private fun <T> atStableSysdate(block: () -> T): Pair<T, LocalDateTime> {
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

    private fun orderRowsWithId(id: Long): Int = jdbi.withHandle<Int, Exception> { h ->
        h.createQuery("SELECT COUNT(*) FROM orders o WHERE o.id = :id").bind("id", id).mapTo(Int::class.java).one()
    }

    private companion object {
        const val LINE = "LS"
        val BOUNDARY_ROW_MARGIN: Duration = Duration.ofHours(1)
        val MAX_TIME_SINCE_FIXTURE: Duration = Duration.ofHours(1)
        val SKEW: Duration = BOUNDARY_ROW_MARGIN + MAX_TIME_SINCE_FIXTURE
        val DELETED_EXCLUDED = BugFixMovedToCore("o.is_deleted = 'N'")
    }
}
