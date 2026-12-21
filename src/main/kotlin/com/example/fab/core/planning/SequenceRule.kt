package com.example.fab.core.planning

import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.PolicyPoint
import jakarta.enterprise.context.ApplicationScoped

/**
 * Variation point "sequence-rule": the order in which candidate orders are offered capacity.
 *
 * Contract, for every factory of this point:
 * a total order (only equal ids compare equal), deterministic, independent of input order.
 * In practice: end every comparator on the order id.
 */
fun interface SequenceRule {
    fun comparator(): Comparator<PlanningOrder>

    companion object : PolicyPoint<SequenceRule>("sequence-rule", SequenceRule::class)
}

@ApplicationScoped
class FifoSequenceFactory : PolicyFactory<NoParams, SequenceRule> {
    override val key = "fifo"
    override val point = SequenceRule
    override val paramType = NoParams::class
    override fun bind(params: NoParams) = SequenceRule { compareBy<PlanningOrder>({ it.createdAt }, { it.id }) }
}
