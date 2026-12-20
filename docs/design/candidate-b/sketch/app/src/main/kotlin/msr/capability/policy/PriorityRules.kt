package msr.capability.policy

import jakarta.inject.Singleton
import msr.core.custom.NoParams
import msr.core.custom.PolicyFactory
import msr.core.planning.PlanningOrder
import msr.core.planning.PriorityRule

// Shared PriorityRule variants. The core default (oldest-first) lives next to the point in msr.core.planning.
// Every rule ends with `thenBy { it.id }`: PriorityRuleContract demands a total order (D7, legacy ties
// followed the unordered fetch order).

// Comments here never quote a site id: the hard-rule-1 scan reads comments too, on purpose.

/** Earliest due date first. Legacy: the B branch of `when (SiteHolder.get())` (D6). */
@Singleton
class EarliestDue : PolicyFactory<NoParams, PriorityRule>(PriorityRule, "earliest-due", NoParams::class) {
    override fun bind(params: NoParams): PriorityRule =
        PriorityRule { compareBy<PlanningOrder> { it.dueDate }.thenBy { it.id } }
}

/** Hot orders (priority >= hotFrom) first, then earliest due. Legacy: the C branch, with 8 hard-coded (D6). */
data class HotFirstParams(val hotFrom: Int) {
    init { require(hotFrom in 1..9) { "hotFrom must be within the priority scale 1..9" } }
}

@Singleton
class HotFirst : PolicyFactory<HotFirstParams, PriorityRule>(PriorityRule, "hot-first", HotFirstParams::class) {
    override fun bind(params: HotFirstParams): PriorityRule = PriorityRule {
        compareByDescending<PlanningOrder> { (it.priority ?: 0) >= params.hotFrom }
            .thenBy { it.dueDate }
            .thenBy { it.id }
    }
}
