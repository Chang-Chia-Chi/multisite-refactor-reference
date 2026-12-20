package com.example.fab.capability.policy

import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.planning.PlanningOrder
import com.example.fab.core.planning.SequenceRule
import jakarta.enterprise.context.ApplicationScoped

/*
 * Example of: a policy factory WITHOUT params. Sibling with params: PriorityBandFactory.
 * Legacy D6, site B branch of `when (site)`: earliest due date first, higher priority on equal dates.
 * The id tie-break is new but changes nothing on legacy input (it arrives ORDER BY o.id and the sort
 * is stable); PlanningShadowTest.sequenceMatchesLegacySort proves that.
 */

@ApplicationScoped
class DueDateFirstFactory : PolicyFactory<NoParams, SequenceRule> {
    override val key = "due-date-first"
    override val point = SequenceRule
    override val paramType = NoParams::class

    override fun bind(params: NoParams) = SequenceRule {
        compareBy<PlanningOrder> { it.dueDate }.thenByDescending { it.priority }.thenBy { it.id }
    }
}
