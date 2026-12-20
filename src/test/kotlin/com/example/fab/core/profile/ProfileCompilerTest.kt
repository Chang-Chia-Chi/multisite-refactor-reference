package com.example.fab.core.profile

import com.example.fab.capability.filter.DueWithinDaysFilter
import com.example.fab.capability.filter.MinPriorityFilter
import com.example.fab.capability.filter.QualifiedToolExistsFilter
import com.example.fab.capability.filter.StatusInFilter
import com.example.fab.capability.policy.DueDateFirstFactory
import com.example.fab.capability.policy.PriorityBandFactory
import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.PolicyFactory
import com.example.fab.core.PolicyPoint
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import com.example.fab.core.planning.FifoSequenceFactory
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.core.planning.SequenceRule
import jakarta.validation.Validation
import jakarta.validation.Validator
import org.hibernate.validator.messageinterpolation.ParameterMessageInterpolator
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/** A Bean Validation Validator without Quarkus (ParameterMessageInterpolator needs no EL). */
val testValidator: Validator = Validation.byDefaultProvider().configure()
    .messageInterpolator(ParameterMessageInterpolator()).buildValidatorFactory().validator

internal fun realRegistry(
    filters: List<OrderFilter<*>> = listOf(StatusInFilter(), DueWithinDaysFilter(), MinPriorityFilter(), QualifiedToolExistsFilter()),
    factories: List<PolicyFactory<*, *>> = listOf(FifoSequenceFactory(), DueDateFirstFactory(), PriorityBandFactory()),
    specs: List<OrderQuerySpec<*, *>> = listOf(PlanningOrderQuery()),
) = Registry(filters, factories, specs)

/** Test double: a filter whose fragment the test writes. */
class RawFilter(override val key: String, private val fragment: (String) -> SqlFragment) : OrderFilter<NoParams> {
    override val paramType = NoParams::class
    override fun toSql(params: NoParams, ctx: QueryContext, ns: String) = fragment(ns)
}

/** Test double: a module query. */
class SpecDouble(
    override val module: String,
    override val baseSql: String = "SELECT o.id FROM orders o WHERE o.site = :site",
    override val tailSql: String = "",
) : OrderQuerySpec<Unit, Any> {
    override val rowType = Any::class
    override fun binds(input: Unit) = emptyMap<String, Any?>()
}

interface OtherRule

/**
 * Startup validation and composer tests (spec Testing Decisions). Pure: YAML strings in, compile(),
 * assert on ProfileException errors or on the compiled sites. No Quarkus, no database.
 * Each error test checks that the message names the path where the bad value is written.
 */
class ProfileCompilerTest {

    private val policies = "  policies:\n    sequence-rule: { use: fifo }\n"

    private fun yaml(defaultFilters: String = "      - { use: status-in, params: { statuses: [RELEASED, WIP] } }", site: String = "{}") =
        "default:\n  orderFilters:\n    planning:\n$defaultFilters\n$policies" + "sites:\n  X: $site\n"

    private fun compileYaml(text: String, registry: Registry = realRegistry()) = compile(parseProfile(text), registry, testValidator)

    private fun errors(text: String, registry: Registry = realRegistry()): List<String> =
        assertThrows<ProfileException> { compileYaml(text, registry) }.errors

    private fun assertError(errors: List<String>, vararg parts: String) =
        assertTrue(errors.any { e -> parts.all { it in e } }, "no error containing ${parts.toList()} in:\n${errors.joinToString("\n")}")

    private fun siteFilters(filters: String) = "\n    orderFilters:\n      planning:\n$filters"

    // ---- spec list -------------------------------------------------------------------------------

    @Test fun unknownFilterKey() =
        assertError(errors(yaml(site = siteFilters("        - { use: no-such }"))), "sites.X.orderFilters.planning[0]", "unknown filter 'no-such'")

    @Test fun unknownModuleUnderOrderFilters() =
        assertError(errors(yaml(site = "\n    orderFilters:\n      shipping:\n        - { use: min-priority, params: { min: 1 } }")),
            "sites.X.orderFilters.shipping", "no module 'shipping'")

    @Test fun duplicateQuerySpecModule() =
        assertError(errors(yaml(), realRegistry(specs = listOf(PlanningOrderQuery(), SpecDouble("planning")))),
            "OrderQuerySpec.module 'planning' is registered 2 times")

    @Test fun unknownPolicyPoint() =
        assertError(errors(yaml(site = "\n    policies:\n      batch-rule: { use: fifo }")), "sites.X.policies.batch-rule", "unknown policy point")

    @Test fun onePolicyTypeUnderTwoPoints() {
        val second = object : PolicyPoint<SequenceRule>("sequence-rule-2", SequenceRule::class) {}
        val factory = object : PolicyFactory<NoParams, SequenceRule> {
            override val key = "fifo"; override val point = second; override val paramType = NoParams::class
            override fun bind(params: NoParams) = FifoSequenceFactory().bind(params)
        }
        val reg = realRegistry(factories = listOf(FifoSequenceFactory(), factory))
        assertError(errors(yaml(), reg), "policy type SequenceRule has 2 points")
    }

    @Test fun twoPolicyTypesShareAPoint() {
        val clash = object : PolicyPoint<OtherRule>("sequence-rule", OtherRule::class) {}
        val factory = object : PolicyFactory<NoParams, OtherRule> {
            override val key = "other"; override val point = clash; override val paramType = NoParams::class
            override fun bind(params: NoParams) = object : OtherRule {}
        }
        assertError(errors(yaml(), realRegistry(factories = listOf(FifoSequenceFactory(), factory))),
            "policy point name 'sequence-rule' is used by 2 points")
    }

    @Test fun unknownFieldInProfile() =
        assertError(errors("default:\n  orderFilterz: {}\nsites:\n  X: {}\n"), "site-profiles.yaml", "orderFilterz")

    @Test fun unknownFieldInParams() =
        assertError(errors(yaml("      - { use: status-in, params: { statuses: [WIP], extra: 1 } }")),
            "default.orderFilters.planning[0] (status-in)", "extra")

    @Test fun invalidParam() =
        assertError(errors(yaml(site = siteFilters("        - { use: due-within-days, params: { days: 0 } }"))),
            "sites.X.orderFilters.planning[0] (due-within-days)", "days must be greater than or equal to 1")

    @Test fun emptyListParam() =
        assertError(errors(yaml("      - { use: status-in, params: { statuses: [] } }")), "default.orderFilters.planning[0]", "statuses must not be empty")

    @Test fun oversizedListParam() {
        val many = (1..1001).joinToString(", ") { "S$it" }
        assertError(errors(yaml("      - { use: status-in, params: { statuses: [$many] } }")), "default.orderFilters.planning[0]", "statuses size must be between")
    }

    @Test fun paramsOnNoParamsVariant() =
        assertError(errors(yaml(site = siteFilters("        - { use: qualified-tool-exists, params: { strict: true } }"))),
            "sites.X.orderFilters.planning[0] (qualified-tool-exists)", "takes no params")

    @Test fun duplicateUseKeyInOneLayer() =
        assertError(errors(yaml(site = siteFilters("        - { use: min-priority, params: { min: 1 } }\n        - { use: min-priority, params: { min: 2 } }"))),
            "sites.X.orderFilters.planning", "'min-priority' appears twice")

    @Test fun duplicateVariantKey() {
        assertError(errors(yaml(), realRegistry(filters = listOf(StatusInFilter(), StatusInFilter()))), "filter key 'status-in' is registered 2 times")
        assertError(errors(yaml(), realRegistry(factories = listOf(FifoSequenceFactory(), FifoSequenceFactory()))), "policy factory 'sequence-rule/fifo' is registered 2 times")
    }

    @Test fun missingPolicyForASite() =
        assertError(errors("default:\n  orderFilters:\n    planning:\n      - { use: min-priority, params: { min: 1 } }\nsites:\n  X: {}\n"),
            "sites.X.policies", "no factory chosen for point 'sequence-rule'")

    @Test fun factoryBindFailure() {
        val failing = object : PolicyFactory<NoParams, SequenceRule> {
            override val key = "broken"; override val point = SequenceRule; override val paramType = NoParams::class
            override fun bind(params: NoParams): SequenceRule = error("no comparator today")
        }
        val reg = realRegistry(factories = listOf(FifoSequenceFactory(), failing))
        assertError(errors(yaml(site = "\n    policies:\n      sequence-rule: { use: broken }"), reg),
            "sites.X.policies.sequence-rule (broken)", "bind failed: no comparator today")
    }

    @Test fun bindNameCollisionOrMissingNamespace() {
        val noNs = RawFilter("no-ns") { SqlFragment("o.qty > :qty", binds = mapOf("qty" to 1)) }
        assertError(errors(yaml(site = siteFilters("        - { use: no-ns }")), realRegistry(filters = listOf(StatusInFilter(), noNs))),
            "sites.X planning no-ns", "bind 'qty' must start with 'f1_'")
        val clash = SpecDouble("planning", "SELECT o.id FROM orders o WHERE o.site = :site AND o.qty > :f0_qty")
        assertError(errors(yaml(), realRegistry(specs = listOf(clash))), "placeholder ':f0_qty' is in the filter namespace")
    }

    @Test fun filterSqlGuards() {
        val quoted = RawFilter("quoted") { SqlFragment("o.status = 'WIP'") }
        val clock = RawFilter("clock") { SqlFragment("o.due_date <= sysdate") }
        val joined = RawFilter("joined") { SqlFragment("o.id IN (SELECT q.id FROM a q JOIN b r ON r.id = q.id)") }
        val reg = realRegistry(filters = listOf(StatusInFilter(), quoted, clock, joined))
        val e = errors(yaml(site = siteFilters("        - { use: quoted }\n        - { use: clock }\n        - { use: joined }")), reg)
        assertError(e, "quoted", "quoted literal")
        assertError(e, "clock", "database clock")
        assertError(e, "joined", "JOIN")
    }

    // ---- added by this design ----------------------------------------------------------------------

    @Test fun disableInDefaultLayer() =
        assertError(errors(yaml("      - { use: status-in, enabled: false }")), "default.orderFilters.planning[0] (status-in)", "nothing to remove")

    @Test fun disableOfKeyNotInherited() =
        assertError(errors(yaml(site = siteFilters("        - { use: min-priority, enabled: false }"))),
            "sites.X.orderFilters.planning[0]", "'min-priority' is not inherited")

    @Test fun disableWithParams() =
        assertError(errors(yaml(site = siteFilters("        - { use: status-in, enabled: false, params: { statuses: [WIP] } }"))),
            "sites.X.orderFilters.planning[0] (status-in)", "takes no params")

    @Test fun invalidDefaultParamsFailEvenWhenEverySiteDisablesThem() =
        assertError(errors(yaml("      - { use: status-in, params: { statuses: [] } }", siteFilters("        - { use: status-in, enabled: false }"))),
            "default.orderFilters.planning[0]", "statuses must not be empty")

    @Test fun allErrorsReportedAtOnce() {
        val e = errors(yaml("      - { use: status-in, params: { statuses: [] } }", siteFilters("        - { use: due-within-days, params: { days: 900 } }\n        - { use: nope }")))
        assertError(e, "default.orderFilters.planning[0]")
        assertError(e, "sites.X.orderFilters.planning[0] (due-within-days)", "days")
        assertError(e, "sites.X.orderFilters.planning[1]", "unknown filter 'nope'")
    }

    @Test fun duplicateSiteKeyInYaml() =
        assertError(errors("default:\n$policies" + "sites:\n  X: {}\n  X: {}\n"), "site-profiles.yaml", "Duplicate field 'X'")

    @Test fun scalarCoercionRejected() =
        assertError(errors(yaml(site = siteFilters("        - { use: due-within-days, params: { days: \"7\" } }"))),
            "sites.X.orderFilters.planning[0] (due-within-days)")

    @Test fun baseSqlWithOrderByRejected() =
        assertError(errors(yaml(), realRegistry(specs = listOf(SpecDouble("planning", "SELECT o.id FROM orders o WHERE o.site = :site ORDER BY o.id")))),
            "OrderQuerySpec 'planning'", "move 'ORDER BY' to tailSql")

    @Test fun noSitesDeclared() = assertError(errors("default:\n$policies" + "sites: {}\n"), "no site declared")

    // ---- composer -------------------------------------------------------------------------------

    private val everyFilter = siteFilters(
        "        - { use: due-within-days, params: { days: 7 } }\n" +
            "        - { use: min-priority, params: { min: 3 } }\n" +
            "        - { use: qualified-tool-exists }",
    )

    @Test fun filtersCombineWithoutBindCollisionsAcrossBindsAndListBinds() {
        val q = compileYaml(yaml(site = everyFilter)).getValue("X").queries.getValue("planning")
        val fragments = q.filters.map { it.fragment(STARTUP_CTX) }
        val names = fragments.flatMap { it.binds.keys + it.listBinds.keys }
        assertEquals(listOf("f0_statuses", "f1_cutoff", "f2_min", "f3_active"), names)
        names.forEach { assertTrue(":$it" in q.sql || "<$it>" in q.sql, it) }
        assertTrue(q.sql.endsWith(" ORDER BY o.id"), "tail goes last: ${q.sql}")
    }

    @Test fun sameProfileGivesIdenticalSql() =
        assertEquals(
            compileYaml(yaml(site = everyFilter)).getValue("X").explain.sql,
            compileYaml(yaml(site = everyFilter)).getValue("X").explain.sql,
        )

    @Test fun sameKeyOverrideKeepsOriginalPosition() {
        val default = "      - { use: status-in, params: { statuses: [WIP] } }\n      - { use: min-priority, params: { min: 1 } }"
        val site = siteFilters("        - { use: due-within-days, params: { days: 3 } }\n        - { use: status-in, params: { statuses: [REWORK] } }")
        val entries = compileYaml(yaml(default, site)).getValue("X").explain.orderFilters.getValue("planning")
        assertEquals(listOf("status-in", "min-priority", "due-within-days"), entries.map { it.use })
        assertEquals("""{"statuses":["REWORK"]}""", entries[0].params)
        assertEquals("sites.X", entries[0].source)
    }

    @Test fun enabledFalseRemovesInheritedFilter() {
        val entries = compileYaml(yaml(site = siteFilters("        - { use: status-in, enabled: false }")))
            .getValue("X").explain.orderFilters.getValue("planning")
        assertEquals(emptyList<Any>(), entries)
    }

    @Test fun explainNamesTheWinningLayer() {
        val explain = compileYaml(yaml(site = everyFilter + "\n    policies:\n      sequence-rule: { use: priority-band, params: { rushAt: 8 } }"))
            .getValue("X").explain
        assertEquals(listOf("default", "sites.X", "sites.X", "sites.X"), explain.orderFilters.getValue("planning").map { it.source })
        assertEquals("priority-band {\"rushAt\":8} from sites.X", explain.policies.getValue("sequence-rule").toString())
    }

    /** The shipped profile compiles against the shipped variants (the Oracle tests rely on it). */
    @Test fun shippedProfileCompiles() {
        val sites = compile(loadProfileDocument(), realRegistry(), testValidator)
        assertEquals(setOf("A", "B", "C"), sites.keys)
        assertEquals(listOf("status-in", "qualified-tool-exists"), sites.getValue("C").explain.orderFilters.getValue("planning").map { it.use })
    }
}
