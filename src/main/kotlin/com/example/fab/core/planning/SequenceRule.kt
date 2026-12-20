package com.example.fab.core.planning

import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.PolicyPoint
import jakarta.enterprise.context.ApplicationScoped

/**
 * Variation point "sequence-rule": the order in which candidate orders are offered capacity.
 * Classification row D6: legacy chose the sort with `when (site)`. Three different orderings, one with
 * a threshold; a list of sort keys in config would be a small expression language (out of scope), so
 * this is a policy, not a parameter.
 *
 * Contract (contract/PolicyContracts.kt, SequenceRuleContract), for every factory of this point:
 * a total order (only equal ids compare equal), deterministic, independent of input order.
 * In practice: end every comparator on the order id.
 */
fun interface SequenceRule {
    fun comparator(): Comparator<PlanningOrder>

    companion object : PolicyPoint<SequenceRule>("sequence-rule", SequenceRule::class)
}

/** Core default (CORE 7: every point ships one in core). Oldest order first. Legacy site A. */
@ApplicationScoped
class FifoSequenceFactory : PolicyFactory<NoParams, SequenceRule> {
    override val key = "fifo"
    override val point = SequenceRule
    override val paramType = NoParams::class
    override fun bind(params: NoParams) = SequenceRule { compareBy<PlanningOrder>({ it.createdAt }, { it.id }) }
}
