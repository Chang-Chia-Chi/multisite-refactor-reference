package com.example.fab.capability.policy

import com.example.fab.core.PolicyFactory
import com.example.fab.core.planning.PlanningOrder
import com.example.fab.core.planning.SequenceRule
import jakarta.enterprise.context.ApplicationScoped
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

/*
 * Example of: a policy factory WITH params, validated at startup and bound once.
 * Legacy D6, site C branch of `when (site)`: rush orders (priority >= 8) first, then earliest due date.
 * The 8 was a literal in legacy; it is the `rushAt` parameter now.
 */

data class PriorityBandParams(
    @field:Min(1) @field:Max(10) val rushAt: Int,
)

@ApplicationScoped
class PriorityBandFactory : PolicyFactory<PriorityBandParams, SequenceRule> {
    override val key = "priority-band"
    override val point = SequenceRule.POINT
    override val paramType = PriorityBandParams::class
    override val policyType = SequenceRule::class

    override fun bind(params: PriorityBandParams): SequenceRule = SequenceRule {
        compareBy<PlanningOrder>({ if (it.priority >= params.rushAt) 0 else 1 }, { it.dueDate }, { it.id })
    }
}
