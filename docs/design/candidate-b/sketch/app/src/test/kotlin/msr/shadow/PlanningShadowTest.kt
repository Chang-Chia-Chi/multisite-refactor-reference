package msr.shadow

import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import msr.core.custom.Orders
import msr.core.custom.Resolver
import msr.core.planning.PlanningInput
import msr.core.planning.PlanningQuery
import msr.legacy.SiteHolder
import msr.shadow.MigrationChange.BoundNowReplacesSysdate
import msr.shadow.MigrationChange.BugFixMovedToCore
import msr.shadow.MigrationChange.JoinDuplicatesRemoved
import msr.testkit.FixedTimeSource
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.BeforeAll
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import org.junit.jupiter.api.TestInstance
import javax.sql.DataSource

/**
 * O8 for planning: each legacy copy's select step and the new composed query, on the same Oracle rows.
 *
 * Fixture (ShadowFixture, area SHADOW, dates relative to T0 = DB SYSDATE at insert):
 *  - per site: rows every side selects; rows each filter rejects (status, family, priority incl. NULL,
 *    other area, other site); the witnesses each declared change must prove (deleted orders at A and B,
 *    orders with two matching lines at B and C, orders due 30 minutes past the legacy cutoff at A and B);
 *    and their controls (a deleted order at C, single-line orders, orders 30 minutes inside the cutoff).
 *  - setup deletes area SHADOW first, so it can run twice.
 * Timing: legacy runs at SYSDATE; the new side runs at legacy SYSDATE + 1 hour, as production will run
 * later than any legacy capture. Fixture margins are 30 minutes, so the run must take less than that.
 */
@QuarkusTest
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class PlanningShadowTest {
    @Inject lateinit var resolver: Resolver
    @Inject lateinit var orders: Orders
    @Inject lateinit var query: PlanningQuery
    @Inject lateinit var time: FixedTimeSource
    @Inject lateinit var jdbi: Jdbi
    @Inject lateinit var ds: DataSource

    /** The legacy copies under test. The one list of sites this test covers. */
    private val legacy: Map<String, (DataSource) -> List<Long>> = mapOf(
        "A" to { ds -> msr.legacy.sitea.planning.OrderPlanner(ds).selectOrders(AREA).map { it.id } },
        "B" to { ds -> msr.legacy.siteb.planning.OrderPlanner(ds).selectOrders(AREA).map { it.id } },
        "C" to { ds -> msr.legacy.sitec.planning.OrderPlanner(ds).selectOrders(AREA).map { it.id } },
    )

    /** What the migration changes on purpose, per site. Why: docs/migration/planning.md, rows D5, D10, D11. */
    private val declared: Map<String, Set<MigrationChange>> = mapOf(
        "A" to setOf(DELETED_EXCLUDED, BoundNowReplacesSysdate),
        "B" to setOf(DELETED_EXCLUDED, JoinDuplicatesRemoved, BoundNowReplacesSysdate),
        "C" to setOf(JoinDuplicatesRemoved),
    )

    @BeforeAll
    fun fixture(): Unit = TODO("not implemented") // ShadowFixture.insert(jdbi, area = AREA, t0 = dbSysdate())

    @Test
    fun `every legacy copy is declared and every declared site is a legacy copy`(): Unit = TODO("not implemented")
    // assertEquals(legacy.keys, declared.keys)

    @TestFactory
    fun `each site selects the same orders as its legacy copy, except for proven changes`(): List<DynamicTest> =
        legacy.keys.map { site -> DynamicTest.dynamicTest(site) { compareSite(site) } }

    private fun compareSite(site: String): Unit = TODO("not implemented")
    // val legacyNow = dbSysdate()                                   // read right before the legacy statement
    // val legacyIds = try { SiteHolder.set(site); legacy.getValue(site)(ds) } finally { SiteHolder.clear() }
    // val newIds = selectAt(site, legacyNow.plusHours(1))
    // val ev = Evidence(
    //     legacyNow = legacyNow,
    //     productionSql = resolver.explain(site).modules.single { it.module == query.module }.sql,
    //     rerunAt = { now -> selectAt(site, now).toSet() },
    //     jdbi = jdbi,
    // )
    // Shadow.compare(site, legacyIds, newIds, declared.getValue(site), ev).assertClean()

    /** The production path, with the test clock set first. */
    private fun selectAt(site: String, now: java.time.LocalDateTime): List<Long> = TODO("not implemented")
    // time.now = now; orders.select(resolver.open(site), query, PlanningInput(AREA)).map { it.id }

    private companion object {
        const val AREA = "SHADOW"
        val DELETED_EXCLUDED = BugFixMovedToCore("o.is_deleted = 'N'")
    }
}
