package com.example.fab

import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.SiteContext
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/**
 * Spec Testing Decisions "Profile matrix" and "Tail test". Real profiles, not permutations.
 * Sites come from loadProfileDocument(); modules come from CDI. Only [modules] is a hand list, and
 * [everyModuleHasACase] makes it fail-closed.
 *
 * Rows: db/fixture.sql, line "LM", absolute dates around FIXED_NOW (support/FixedTimeSource is the
 * TimeSource bean in tests). Every declared site must select at least one row per module, so a new
 * site in the YAML fails here until it has fixture rows: an empty result proves nothing.
 */
@QuarkusTest
class ProfileMatrixTest {

    // @Inject lateinit var resolver: Resolver; @Inject lateinit var specs: Instance<OrderQuerySpec<*, *>>
    // @Inject lateinit var planningQuery: PlanningOrderQuery; @Inject lateinit var planning: PlanningFlow

    /** One case per registered module: a typed sample input and the module's main flow. */
    class ModuleCase<I : Any>(val spec: OrderQuerySpec<I, *>, val input: I, val flow: (SiteContext) -> Unit)

    private val modules: Map<String, ModuleCase<*>> = TODO(
        """mapOf("planning" to ModuleCase(planningQuery, PlanRequest("LM", 100)) { s -> planning.run(s, PlanRequest("LM", 100)) })""",
    )

    @Test
    fun everyModuleHasACase(): Unit = TODO("specs.map { it.module }.toSet() == modules.keys")

    /**
     * For every declared site:
     *   (a) explain(site) returns SQL for every module (the profile resolves)
     *   (b) select once per module against Oracle: at least one row, ids ascending (planning's tail
     *       ORDER BY o.id still applies after the filters: the tail test)
     *   (c) run the module's flow once without error
     */
    @TestFactory
    fun everySiteEveryModule(): List<DynamicTest> = TODO("not implemented")
}
