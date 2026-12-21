package com.example.fab.contract

import com.example.fab.capability.filter.DueWithinDaysParams
import com.example.fab.capability.filter.MinPriorityParams
import com.example.fab.capability.filter.StatusInParams
import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.profile.checkFragment
import com.example.fab.support.FIXED_NOW
import com.example.fab.support.probeSelect
import io.quarkus.test.junit.QuarkusTest
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import jakarta.validation.Validator
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

data class FilterCase(val params: Any, val passes: Set<Long>, val rejects: Set<Long>)

val FILTER_CASES: Map<String, FilterCase> = mapOf(
    "status-in" to FilterCase(StatusInParams(listOf("RELEASED", "WIP")), passes = setOf(101, 102), rejects = setOf(103)),
    "due-within-days" to FilterCase(DueWithinDaysParams(7), passes = setOf(111, 112), rejects = setOf(113)),
    "min-priority" to FilterCase(MinPriorityParams(3), passes = setOf(121, 122), rejects = setOf(123)),
    "qualified-tool-exists" to FilterCase(NoParams, passes = setOf(131), rejects = setOf(132, 133)),
)

@QuarkusTest
class OrderFilterContractIT {

    @Inject lateinit var filters: Instance<OrderFilter<*>>
    @Inject lateinit var jdbi: Jdbi
    @Inject lateinit var validator: Validator

    private fun eachFilter(body: (OrderFilter<*>, FilterCase) -> Unit): List<DynamicTest> =
        filters.map { f -> dynamicTest(f.key) { body(f, FILTER_CASES.getValue(f.key)) } }

    @Test fun everyFilterHasACase() = assertEquals(FILTER_CASES.keys, filters.map { it.key }.toSet())

    @TestFactory fun sqlTextIsStable() = eachFilter { f, c ->
        assertEquals(toSql(f, c.params, FIXED_NOW).sql, toSql(f, c.params, FIXED_NOW.plusYears(3).plusSeconds(7)).sql)
    }

    @TestFactory fun fragmentsFollowTheRules() = eachFilter { f, c ->
        for (ns in listOf("f0", "f7")) assertEquals(emptyList<String>(), checkFragment(toSql(f, c.params, FIXED_NOW, ns), ns))
    }

    @TestFactory fun selectsTheRightRowsInOracle() = eachFilter { f, c ->
        val ids = probeSelect(filters.toList(), validator, jdbi, f.key, c.params, FIXED_NOW).toSet()
        assertTrue(ids.containsAll(c.passes), "${f.key}: expected ${c.passes} in $ids")
        assertTrue(ids.intersect(c.rejects).isEmpty(), "${f.key}: expected none of ${c.rejects} in $ids")
    }

    private fun toSql(f: OrderFilter<*>, params: Any, now: java.time.LocalDateTime, ns: String = "f0") = typed(f, params, QueryContext(now), ns)

    private fun <P : Any> typed(f: OrderFilter<P>, params: Any, ctx: QueryContext, ns: String) = f.toSql(f.paramType.java.cast(params), ctx, ns)
}
