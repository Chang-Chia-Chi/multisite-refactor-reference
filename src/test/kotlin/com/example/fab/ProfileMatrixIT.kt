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

@QuarkusTest
class ProfileMatrixIT {

    @Inject lateinit var resolver: Resolver
    @Inject lateinit var specs: Instance<OrderQuerySpec<*, *>>
    @Inject lateinit var planningQuery: PlanningOrderQuery
    @Inject lateinit var planning: PlanningEntry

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

    @TestFactory fun everySiteEveryModule(): List<DynamicTest> = loadProfileDocument().sites.keys.flatMap { site ->
        modules.map { (module, case) ->
            dynamicTest("$site / $module") {
                assertTrue(resolver.explain(site).sql.getValue(module).isNotBlank())
                val ids = case.select(SiteContext(site))
                assertTrue(ids.isNotEmpty(), "site $site selects nothing in $module: add fixture rows")
                assertEquals(ids.sorted(), ids, "tail test: site $site $module rows are not in tail ORDER BY o.id order after the filters")
                case.flow(site)
            }
        }
    }
}
