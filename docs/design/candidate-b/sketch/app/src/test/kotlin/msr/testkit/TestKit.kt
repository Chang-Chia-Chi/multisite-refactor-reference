package msr.testkit

import io.quarkus.test.Mock
import io.quarkus.test.common.QuarkusTestResourceLifecycleManager
import jakarta.inject.Singleton
import msr.core.custom.CompiledProfiles
import msr.core.custom.OrderFilter
import msr.core.custom.OrderQuery
import msr.core.custom.Orders
import msr.core.custom.TimeSource
import org.jdbi.v3.core.result.RowView
import java.time.LocalDateTime

// Shared test kit of the app module. Every DB test class owns its rows by a distinct `area`
// (or probe site id) and deletes them first, so classes share one container without interfering.

/** Replaces DbTimeSource in every @QuarkusTest (@Mock = @Alternative @Priority(1)). Set `now` per test. */
@Mock
@Singleton
class FixedTimeSource : TimeSource {
    @Volatile var now: LocalDateTime = LocalDateTime.of(2026, 1, 15, 8, 0, 0)
    override fun now(): LocalDateTime = now
}

/**
 * One Oracle Free container for the whole test run, started here, never reused from elsewhere
 * (`gvenzl/oracle-free:23-slim-faststart`, Testcontainers OracleContainer, withReuse(false)).
 * Runs db/schema.sql (orders, order_lines, index on orders(site, area, due_date)) and, as SYSTEM,
 * `GRANT SELECT_CATALOG_ROLE TO <test user>` for the DBMS_XPLAN.DISPLAY_CURSOR index check.
 * Returns quarkus.datasource.jdbc.url / username / password. Dev Services stay disabled.
 * Registered once with @QuarkusTestResource(OracleResource::class, restrictToAnnotatedClass = false).
 */
class OracleResource : QuarkusTestResourceLifecycleManager {
    override fun start(): Map<String, String> = TODO("not implemented")
    override fun stop(): Unit = TODO("not implemented")
}

/**
 * Runs ONE filter alone on Oracle through the production composer: compiles a one-filter profile for a
 * probe site against [ProbeQuery], opens a SiteWork at [now], and selects through [Orders].
 * The per-filter tests and FilterContractTest use it; nothing here re-implements composition or binding.
 */
class FilterProbe(private val orders: Orders) {
    fun ids(filter: OrderFilter<*>, paramsYaml: String, now: LocalDateTime, site: String = "PROBE"): Set<Long> =
        TODO("not implemented")
    // val profiles = CompiledProfiles.compile(
    //     yaml = """
    //       sites:
    //         $site:
    //           orderFilters:
    //             probe:
    //               - use: ${filter.key}
    //                 params: $paramsYaml
    //     """, filters = listOf(filter), factories = emptyList(), queries = listOf(ProbeQuery))
    // return orders.select(profiles.open(site, { now }), ProbeQuery, Unit).toSet()
}

/** A base query with no module conditions, so a probe result is exactly what the filter selects. */
object ProbeQuery : OrderQuery<Unit, Long>(
    module = "probe",
    baseSql = "SELECT o.id FROM orders o WHERE o.site = :site",
) {
    override fun inputBinds(input: Unit): Map<String, Any> = emptyMap()
    override fun map(row: RowView): Long = row.getColumn("id", Long::class.javaObjectType)
}
