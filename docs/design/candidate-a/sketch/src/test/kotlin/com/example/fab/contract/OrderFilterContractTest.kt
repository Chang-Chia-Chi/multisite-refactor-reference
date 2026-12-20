package com.example.fab.contract

import com.example.fab.capability.filter.DueWithinDaysParams
import com.example.fab.capability.filter.MinPriorityParams
import com.example.fab.capability.filter.StatusInParams
import com.example.fab.core.NoParams
import com.example.fab.core.QueryContext
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import java.time.LocalDateTime

/**
 * One case per registered filter key. Fail-closed both ways: a filter without a case, or a case
 * without a filter, fails [OrderFilterContractTest.everyFilterHasACase]. This map is the only list of
 * filters in the repo that is not derived; the test makes it impossible to forget.
 *
 * Rows: db/fixture.sql, site "T", line "LF" (a probe site that exists only in tests). Times are fixed
 * around [FIXED_NOW]. [passes] must all be selected, [rejects] must all be absent.
 */
data class FilterCase(val params: Any, val passes: Set<Long>, val rejects: Set<Long>)

val FIXED_NOW: LocalDateTime = LocalDateTime.of(2030, 1, 15, 8, 0, 0)

val FILTER_CASES: Map<String, FilterCase> = mapOf(
    "status-in" to FilterCase(StatusInParams(listOf("RELEASED", "WIP")), passes = setOf(101, 102), rejects = setOf(103)),
    "due-within-days" to FilterCase(DueWithinDaysParams(7), passes = setOf(111, 112), rejects = setOf(113)), // -1s, exact, +1s
    "min-priority" to FilterCase(MinPriorityParams(3), passes = setOf(121, 122), rejects = setOf(123)),     // 3, 9 pass; 2 rejected
    "qualified-tool-exists" to FilterCase(NoParams, passes = setOf(131), rejects = setOf(132, 133)),     // none, revoked
)

/**
 * Every OrderFilter registered in CDI (the production discovery) against the contract.
 * Spec Testing Decisions: "Filter tests" and "Stable SQL test".
 */
@QuarkusTest
class OrderFilterContractTest {

    // @Inject lateinit var filters: Instance<OrderFilter<*>>; @Inject lateinit var jdbi: Jdbi; @Inject lateinit var validator: Validator

    @Test
    fun everyFilterHasACase() {
        // assertEquals(filters.map { it.key }.toSet(), FILTER_CASES.keys)
        TODO("not implemented")
    }

    /** toSql twice, ctx years apart: same sql text; bind values may differ. */
    @TestFactory
    fun sqlTextIsStable(): List<DynamicTest> {
        // for each filter: a = toSql(p, QueryContext(FIXED_NOW), "f0"); b = toSql(p, QueryContext(FIXED_NOW.plusYears(3)), "f0")
        //   assertEquals(a.sql, b.sql)
        TODO("not implemented")
    }

    /** The same checkFragment() startup uses, applied to every filter, used by a profile or not. */
    @TestFactory
    fun fragmentsFollowTheRules(): List<DynamicTest> {
        // for each filter and ns in ("f0", "f7"): assertEquals(emptyList(), checkFragment(toSql(p, ctx, ns), ns))
        TODO("not implemented")
    }

    /**
     * Real Oracle, through the production path: build a one-site ProfileDocument
     *   default: {}, sites: { T: { orderFilters: { probe: [ { use: key, params: <case params as JsonNode> } ] } } }
     * compile it with Registry(all CDI filters, no factories, specs = [ProbeQuery]) and the real Validator
     * (so the case params are themselves validated), wrap it in Resolver(sites, jdbi), and
     * select(SiteContext("T"), QueryContext(FIXED_NOW), ProbeQuery, "LF").
     * ProbeQuery is a plain object here, not a CDI bean, so it never becomes a real module.
     * Covers scalar binds (min-priority, due-within-days) and list binds (status-in).
     */
    @TestFactory
    fun selectsTheRightRowsInOracle(): List<DynamicTest> = TODO("not implemented")
}
