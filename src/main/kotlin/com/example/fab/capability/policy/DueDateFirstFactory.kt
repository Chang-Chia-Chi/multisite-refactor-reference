package com.example.fab.capability.policy

import com.example.fab.core.NoParams
import com.example.fab.core.PolicyFactory
import com.example.fab.core.planning.PlanningOrder
import com.example.fab.core.planning.SequenceRule
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class DueDateFirstFactory : PolicyFactory<NoParams, SequenceRule> {
    override val key = "due-date-first"
    override val point = SequenceRule
    override val paramType = NoParams::class

    override fun bind(params: NoParams) = SequenceRule {
        compareBy<PlanningOrder> { it.dueDate }.thenByDescending { it.priority }.thenBy { it.id }
    }
}
