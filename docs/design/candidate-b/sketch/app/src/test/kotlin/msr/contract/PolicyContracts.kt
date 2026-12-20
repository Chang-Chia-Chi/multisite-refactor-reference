package msr.contract

import io.quarkus.test.junit.QuarkusTest
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import msr.capability.policy.HotFirstParams
import msr.core.custom.NoParams
import msr.core.custom.PolicyFactory
import msr.core.custom.PolicyPoint
import msr.core.planning.PriorityRule
import org.junit.jupiter.api.DynamicNode
import org.junit.jupiter.api.TestFactory

// Policy contract suite. Both sides are derived, nothing is hand-synced:
//  - factories: every PolicyFactory bean the application really registers (CDI Instance),
//  - contracts: every subclass of the sealed PolicyContract (Kotlin sealedSubclasses).
// A new factory is in the suite the moment it is a bean. A new point without a contract fails the suite.

/** Properties every variant at [point] must have. One subclass per point, in this file (sealed). */
sealed class PolicyContract<T : Any>(val point: PolicyPoint<T>) {
    /** Throws (AssertionError) when [policy] breaks the contract. */
    abstract fun check(policy: T)
}

class PriorityRuleContract : PolicyContract<PriorityRule>(PriorityRule) {
    override fun check(policy: PriorityRule): Unit = TODO("not implemented")
    // fixture: about 20 PlanningOrders with ties on every field except id, NULL priorities, equal dates
    // 1. deterministic: 20 seeded shuffles of the fixture all sort to the same list
    // 2. antisymmetric: sign(c(a, b)) == -sign(c(b, a)) for every pair
    // 3. total: c(a, b) == 0 only when a.id == b.id (so allocation never depends on fetch order, D7)
    // 4. transitive on every triple of the fixture
}

/**
 * Params to bind factories that take some. Keyed by params type; a factory whose params type is not
 * NoParams and has no example fails the suite with "add an example for <type> to ParamExamples".
 * (FilterContractTest uses the same list for filters.)
 */
object ParamExamples {
    val all: List<Any> = listOf(
        HotFirstParams(hotFrom = 8),
        // filter params: StatusInParams(listOf("RELEASED")), DueWithinDaysParams(7), ...
    )
}

@QuarkusTest
class PolicyContractTest {
    @Inject lateinit var factories: Instance<PolicyFactory<*, *>>

    @TestFactory
    fun `every policy factory passes the contract of its point`(): List<DynamicNode> = TODO("not implemented")
    // val contracts = PolicyContract::class.sealedSubclasses.map { it.createInstance() }.associateBy { it.point }
    // val points = factories.map { it.point }.toSet()
    // fail if (points - contracts.keys) is not empty: "point X has factories but no PolicyContract subclass"
    // fail if (contracts.keys - points) is not empty: "contract for X has no factory: stale"
    // fail if a point has no factory whose class sits in a `.core.` package: "core ships no default for X" (spec CORE 7)
    // return factories.map { f ->
    //     dynamicTest("${f.point.name} / ${f.key}") {
    //         val params = if (f.paramType == NoParams::class) NoParams
    //                      else ParamExamples.all.firstOrNull { f.paramType.isInstance(it) } ?: fail("add an example for ${f.paramType}")
    //         @Suppress("UNCHECKED_CAST")
    //         val policy = (f as PolicyFactory<Any, Any>).bind(params)
    //         (contracts.getValue(f.point) as PolicyContract<Any>).check(policy)
    //     }
    // }
}
