package com.example.fab.core.planning

import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import jakarta.enterprise.context.ApplicationScoped

/**
 * Variation point "sequence-rule": the order in which candidate orders are offered capacity.
 * Classification row D6: legacy chose the sort with `when (site)`. Three different orderings, one with
 * a threshold; a list of sort keys in config would be a small expression language (out of scope), so
 * this is a policy, not a parameter.
 *
 * Contract (contract/PolicyContract.kt, SequenceRuleContractTest), for every factory of this point:
 * - total order that ends on order id, so the result does not depend on input order;
 * - antisymmetric over the fixture;
 * - stateless: comparator() twice, or from 8 threads at once, gives the same sequence.
 */
fun interface SequenceRule {
    fun comparator(): Comparator<PlanningOrder>

    companion object {
        /** Every factory of this point uses this constant: one string, not one per file. */
        const val POINT = "sequence-rule"
    }
}

/** Core default (CORE 7: every policy interface ships one in core). Oldest order first. Legacy site A. */
@ApplicationScoped
class FifoSequenceFactory : PolicyFactory<NoParams, SequenceRule> {
    override val key = "fifo"
    override val point = SequenceRule.POINT
    override val paramType = NoParams::class
    override val policyType = SequenceRule::class
    override fun bind(params: NoParams): SequenceRule = TODO("SequenceRule { compareBy({ it.createdAt }, { it.id }) }")
}
