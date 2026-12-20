package com.example.fab.contract

import com.example.fab.capability.policy.PriorityBandFactory
import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.planning.FifoSequenceFactory
import com.example.fab.core.planning.SequenceRule
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

/**
 * Pure: proves the contract suite can fail. PolicyContractIT (Oracle tag, CDI) runs it over the
 * factories the application really registers.
 */
class PolicyContractSelfTest {

    private val contract = SequenceRuleContract()

    @Test fun aComparatorWithoutIdTieBreakFails() {
        assertThrows<AssertionError> { contract.check(SequenceRule { compareBy { it.priority } }) }
    }

    @Test fun aComparatorThatIsNotAntisymmetricFails() {
        assertThrows<AssertionError> { contract.check(SequenceRule { Comparator { _, _ -> 1 } }) }
    }

    @Test fun theCoreDefaultPasses() = contract.check(FifoSequenceFactory().bind(NoParams))

    @Test fun coverageRulesFail() {
        val capabilityOnly = object : PolicyFactory<NoParams, SequenceRule> {
            override val key = "x"; override val point = SequenceRule; override val paramType = NoParams::class
            override fun bind(params: NoParams) = FifoSequenceFactory().bind(params)
        }
        val problems = PolicyContracts.coverageProblems(listOf(capabilityOnly), emptyMap())
        assertEquals(
            listOf(
                "point 'sequence-rule' has factories but no PolicyContract subclass",
                "core ships no default factory for point 'sequence-rule' (CORE 7)",
                "ParamExamples names 'priority-band', which is no factory with params",
            ),
            problems,
        )
        assertEquals(emptyList<String>(), PolicyContracts.coverageProblems(listOf(FifoSequenceFactory(), PriorityBandFactory())))
    }
}
