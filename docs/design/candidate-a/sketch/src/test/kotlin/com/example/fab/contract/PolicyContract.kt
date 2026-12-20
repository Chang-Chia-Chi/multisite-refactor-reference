package com.example.fab.contract

import com.example.fab.capability.policy.PriorityBandParams
import com.example.fab.core.NoParams
import com.example.fab.core.planning.SequenceRule
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory
import kotlin.reflect.KClass

/**
 * One shared suite per policy interface (spec Testing Decisions: "Policy contract tests").
 *
 * The factories under test come from CDI (`Instance<PolicyFactory<*, *>>` filtered by [policyType]),
 * the same discovery production uses, so a new factory is in the suite the moment it is a bean.
 * [cases] must name every factory of the point (fail-closed both ways), so a new factory cannot pass
 * without stating its params and its expected sequence on the shared fixture.
 */
abstract class PolicyContract<T : Any>(val policyType: KClass<T>) {

    // @Inject lateinit var factories: Instance<PolicyFactory<*, *>>

    /** factory key to (params, expected result on the suite's fixture) */
    abstract val cases: Map<String, PolicyCase>

    /** Properties every implementation of [policyType] must have. */
    abstract fun assertContract(policy: T)

    /** What this specific factory decides on the fixture. */
    abstract fun assertExpected(policy: T, expected: List<Long>)

    @Test
    fun casesNameEveryFactory() {
        // assertEquals(factoriesOf(policyType).map { it.key }.toSet(), cases.keys)
        TODO("not implemented")
    }

    @TestFactory
    fun everyFactoryHonorsTheContract(): List<DynamicTest> {
        // for each factory f of policyType: policy = bindChecked(f, cases[f.key].params)
        //   where fun <P : Any, R : Any> bindChecked(f: PolicyFactory<P, R>, p: Any) = f.bind(f.paramType.cast(p))
        //   assertContract(policy); assertExpected(policy, cases[f.key].expected)
        TODO("not implemented")
    }
}

data class PolicyCase(val params: Any, val expected: List<Long>)

@QuarkusTest
class SequenceRuleContractTest : PolicyContract<SequenceRule>(SequenceRule::class) {

    override val cases = mapOf(
        "fifo" to PolicyCase(NoParams, expected = listOf(/* ids of FIXTURE by created_at */)),
        "due-date-first" to PolicyCase(NoParams, expected = listOf(/* by due date, then priority desc */)),
        "priority-band" to PolicyCase(PriorityBandParams(rushAt = 8), expected = listOf(/* rush first */)),
    )

    override fun assertContract(policy: SequenceRule) {
        // FIXTURE: 8 PlanningOrder values in memory, with ties on every field except id.
        // 1. deterministic: 20 seeded shuffles of FIXTURE all sort to the same id list
        // 2. id is the last tie-break: two orders equal on every other field sort by id ascending
        // 3. antisymmetric: sign(c(a, b)) == -sign(c(b, a)) for all pairs
        // 4. stateless: comparator() called twice gives the same list; 8 threads sorting at once agree
        TODO("not implemented")
    }

    override fun assertExpected(policy: SequenceRule, expected: List<Long>) {
        // assertEquals(expected, FIXTURE.sortedWith(policy.comparator()).map { it.id })
        TODO("not implemented")
    }
}

/**
 * A new policy interface cannot skip its suite: every policyType among the CDI factories must have
 * exactly one concrete PolicyContract subclass on the test classpath (found with ArchUnit's
 * ClassFileImporter over test classes, instantiated to read policyType).
 */
@QuarkusTest
class PolicyContractCoverageTest {
    @Test
    fun everyPolicyTypeHasAContractSuite(): Unit = TODO("not implemented")
}
