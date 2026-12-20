package com.example.fab

import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import com.example.fab.core.planning.PlanRequest
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.core.profile.loadProfileDocument
import com.example.fab.entry.PlanningEntry
import com.example.fab.support.FIXED_NOW
import io.quarkus.test.junit.QuarkusTest
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/**
 * Spec Testing Decisions "Profile matrix" and "Tail test". Real profiles, not permutations.
 * Sites come from the one profile loader; modules come from CDI. Only [modules] is a hand list, and
 * [everyModuleHasACase] makes it fail closed.
 * Rows: db/fixture.sql line LM. Every declared site must select at least one row per module, so a new
 * site in the YAML fails here until it has fixture rows: an empty result proves nothing.
 */
@QuarkusTest
class ProfileMatrixIT {

    @Inject lateinit var resolver: Resolver
    @Inject lateinit var specs: Instance<OrderQuerySpec<*, *>>
    @Inject lateinit var planningQuery: PlanningOrderQuery
    @Inject lateinit var planning: PlanningEntry

    /** One case per registered module: its select (ids) and its main flow. */
    class ModuleCase(val select: (SiteContext) -> List<Long>, val flow: (String) -> Unit)

    private val modules: Map<String, ModuleCase> by lazy {
        val request = PlanRequest("LM", 100)
        mapOf(
            "planning" to ModuleCase(
                select = { s -> resolver.select(s, QueryContext(FIXED_NOW), planningQuery, request).map { it.id } },
                flow = { s -> planning.plan(s, request) },
            ),
        )
    }

    @Test fun everyModuleHasACase() = assertEquals(specs.map { it.module }.toSet(), modules.keys)

    /**
     * For every declared site and module: (a) explain has its SQL, (b) select runs in Oracle and returns
     * at least one row in ascending id order (planning's tail ORDER BY o.id after the filters: the tail
     * test), (c) the module's flow runs.
     */
    @TestFactory fun everySiteEveryModule(): List<DynamicTest> = loadProfileDocument().sites.keys.flatMap { site ->
        modules.map { (module, case) ->
            dynamicTest("$site / $module") {
                assertTrue(resolver.explain(site).sql.getValue(module).isNotBlank())
                val ids = case.select(SiteContext(site))
                assertTrue(ids.isNotEmpty(), "site $site selects nothing in $module: add fixture rows")
                assertEquals(ids.sorted(), ids)
                case.flow(site)
            }
        }
    }
}
