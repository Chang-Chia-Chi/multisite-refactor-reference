package msr.core.planning

import jakarta.inject.Singleton
import msr.core.custom.NoParams
import msr.core.custom.OrderQuery
import msr.core.custom.Orders
import msr.core.custom.PolicyFactory
import msr.core.custom.PolicyPoint
import msr.core.custom.SiteWork
import org.jdbi.v3.core.result.RowView
import java.time.LocalDateTime

// The planning module end to end: select, sort, allocate. One file on purpose: an agent opening it sees
// the whole module, the only site-specific decision in it, and where each legacy difference went.

/** What the caller asks for: plan one production area. Request input, so it lives in the base query. */
data class PlanningInput(val area: String)

data class PlanningOrder(
    val id: Long,
    val status: String,
    val dueDate: LocalDateTime,      // DATE column
    val priority: Int?,              // 1..9, NULL allowed
    val createdAt: LocalDateTime,    // DATE column
    val qty: Int,
)

/**
 * The fixed base query of planning. Site conditions come from filters (site-profiles.yaml); the request
 * condition (area) and the bug fix every site now gets (D5: deleted orders) are written here.
 * tailSql orders by id so the fetch order is deterministic (and exercises the spec's tail rule).
 */
@Singleton
class PlanningQuery : OrderQuery<PlanningInput, PlanningOrder>(
    module = "planning",
    baseSql = """
        SELECT o.id, o.status, o.due_date, o.priority, o.created_at, o.qty
        FROM orders o
        WHERE o.site = :site AND o.area = :area AND o.is_deleted = 'N'
    """.trimIndent(),
    tailSql = "ORDER BY o.id",
) {
    override fun inputBinds(input: PlanningInput): Map<String, Any> = mapOf("area" to input.area)

    override fun map(row: RowView): PlanningOrder = TODO("not implemented")
    // PlanningOrder(row.getColumn("id", Long::class.javaObjectType), ..., row.getColumn("priority", Int::class.javaObjectType), ...)
}

/**
 * The one site-specific decision in planning: the order in which selected orders get capacity (D6).
 * Contract (PriorityRuleContract, every factory must pass): a total, deterministic order, ending with id.
 */
fun interface PriorityRule {
    fun comparator(): Comparator<PlanningOrder>

    companion object : PolicyPoint<PriorityRule>("priority-rule", PriorityRule::class)
}

/** Core default: oldest order first. Legacy: the `else` branch of `when (site)` in every copy (D6). */
@Singleton
class OldestFirst : PolicyFactory<NoParams, PriorityRule>(PriorityRule, "oldest-first", NoParams::class) {
    override fun bind(params: NoParams): PriorityRule =
        PriorityRule { compareBy<PlanningOrder> { it.createdAt }.thenBy { it.id } }
}

data class Allocation(val orderId: Long, val qty: Int)

data class Plan(val allocations: List<Allocation>, val unplanned: List<Long>)

/**
 * Step order is fixed here, in code (hard rule 8). No site check anywhere: the site lives inside `work`.
 * The flow injects the typed query handle and Orders; it never sees the module name, SQL, binds or YAML.
 */
@Singleton
class PlanningFlow(private val orders: Orders, private val query: PlanningQuery) {

    fun run(work: SiteWork, input: PlanningInput, capacity: Int): Plan {
        val selected = orders.select(work, query, input)                          // 1. select: filters run in Oracle
        val sorted = selected.sortedWith(work.policy(PriorityRule).comparator())  // 2. sort: the site's decision
        return allocate(sorted, capacity)                                         // 3. allocate: shared by all sites
    }
}

/**
 * Shared by every site (identical in all three legacy copies): walk in priority order and give each
 * order its whole qty while capacity lasts; an order that does not fit is skipped, later ones may fit.
 * Pure, so it is unit tested without a database.
 */
internal fun allocate(sorted: List<PlanningOrder>, capacity: Int): Plan = TODO("not implemented")
