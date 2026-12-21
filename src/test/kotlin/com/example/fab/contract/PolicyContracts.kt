package com.example.fab.contract

import com.example.fab.capability.policy.PriorityBandParams
import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.PolicyPoint
import com.example.fab.core.planning.PlanningOrder
import com.example.fab.core.planning.SequenceRule
import java.time.LocalDateTime
import kotlin.math.sign
import kotlin.random.Random
import kotlin.reflect.full.createInstance

sealed class PolicyContract<T : Any>(val point: PolicyPoint<T>) {
    /** Throws AssertionError when [policy] breaks the contract. */
    abstract fun check(policy: T)

    fun checkBound(policy: Any) = check(point.type.java.cast(policy))
}

class SequenceRuleContract : PolicyContract<SequenceRule>(SequenceRule) {
    private val t = LocalDateTime.of(2030, 1, 15, 8, 0)

    val ordersTiedOnEveryFieldExceptId = (1L..12L).map { i ->
        PlanningOrder(i, "N$i", "P1", listOf(2, 8, 9)[(i % 3).toInt()], t.plusDays(i % 2), t.minusDays((i % 4) / 2), 5)
    }

    override fun check(policy: SequenceRule) {
        val orders = ordersTiedOnEveryFieldExceptId
        val c = policy.comparator()
        for (a in orders) for (b in orders) {
            val ab = c.compare(a, b).sign
            if (a.id == b.id) assert(ab == 0) { "an order must compare equal to itself" }
            else {
                assert(ab != 0) { "orders ${a.id} and ${b.id} compare equal: end the comparator on id" }
                assert(ab == -c.compare(b, a).sign) { "not antisymmetric for ${a.id}, ${b.id}" }
            }
        }
        for (a in orders) for (b in orders) for (x in orders) {
            if (c.compare(a, b) < 0 && c.compare(b, x) < 0) assert(c.compare(a, x) < 0) { "not transitive: ${a.id} ${b.id} ${x.id}" }
        }
        val expected = orders.sortedWith(c).map { it.id }
        assert(expected.sorted() == orders.map { it.id }) { "the sequence is not a permutation of the input" }
        assert(orders.reversed().sortedWith(policy.comparator()).map { it.id } == expected) { "changes under input reversal" }
        repeat(20) { seed ->
            assert(orders.shuffled(Random(seed)).sortedWith(c).map { it.id } == expected) { "depends on input order (seed $seed)" }
        }
    }

    private fun assert(ok: Boolean, message: () -> String) {
        if (!ok) throw AssertionError("sequence-rule contract: " + message())
    }
}

object ParamExamples {
    val byKey: Map<String, Any> = mapOf(
        "priority-band" to PriorityBandParams(rushAt = 8),
    )
}

object PolicyContracts {
    val contracts: Map<String, PolicyContract<*>> =
        PolicyContract::class.sealedSubclasses.map { it.createInstance() }.associateBy { it.point.name }

    fun coverageProblems(factories: List<PolicyFactory<*, *>>, contracts: Map<String, PolicyContract<*>> = this.contracts): List<String> {
        val byPoint = factories.groupBy { it.point.name }
        val withParams = factories.filter { it.paramType != NoParams::class }.map { it.key }.toSet()
        return (byPoint.keys - contracts.keys).map { "point '$it' has factories but no PolicyContract subclass" } +
            (contracts.keys - byPoint.keys).map { "contract for '$it' has no factory: stale" } +
            byPoint.filterValues { fs -> fs.none { ".core." in it.javaClass.name } }.keys.map { "core ships no default factory for point '$it' (CORE 7)" } +
            (withParams - ParamExamples.byKey.keys).map { "add an example for factory '$it' to ParamExamples" } +
            (ParamExamples.byKey.keys - withParams).map { "ParamExamples names '$it', which is no factory with params" }
    }

    fun check(f: PolicyFactory<*, *>) {
        val params = if (f.paramType == NoParams::class) NoParams else ParamExamples.byKey.getValue(f.key)
        contracts.getValue(f.point.name).checkBound(bindWith(f, params))
    }

    private fun <P : Any, T : Any> bindWith(f: PolicyFactory<P, T>, params: Any): T = f.bind(f.paramType.java.cast(params))
}
