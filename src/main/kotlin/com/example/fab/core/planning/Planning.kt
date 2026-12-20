package com.example.fab.core.planning

import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDateTime

/*
 * The planning module, end to end. Step order is code (hard rule 8): select, sequence, allocate.
 * Copy this file's shape for a new module: one OrderQuerySpec, one flow, shared steps as plain functions.
 * Legacy rows cited below: docs/migration/planning.md.
 */

/** Request input: plan line [line] for [capacity] units. Not a site difference, so not config. */
data class PlanRequest(val line: String, val capacity: Int)

/** One candidate order. Constructor names match the selected columns (ConstructorMapper). */
data class PlanningOrder(
    val id: Long,
    val orderNo: String,
    val product: String,
    val priority: Int,
    val dueDate: LocalDateTime,   // DATE column
    val createdAt: LocalDateTime, // DATE column
    val qty: Int,
)

/**
 * Planning's fixed order query.
 * - `o.is_deleted = 'N'` was a bug fix in legacy site A only (D1); it is core now, for every site.
 *   A literal is fine here: this is the module's own fixed SQL, not a filter value from config.
 * - `o.line_id = :line` was string-concatenated in every copy (D7); it is request input, so it lives
 *   here and not in an OrderFilter.
 * - ORDER BY o.id was in every copy. Kept as the tail.
 */
@ApplicationScoped
class PlanningOrderQuery : OrderQuerySpec<PlanRequest, PlanningOrder> {
    override val module = "planning"
    override val baseSql = "SELECT o.id, o.order_no, o.product, o.priority, o.due_date, o.created_at, o.qty" +
        " FROM orders o" +
        " WHERE o.site = :site" +
        " AND o.is_deleted = 'N'" +
        " AND o.line_id = :line"
    override val tailSql = "ORDER BY o.id"
    override val rowType = PlanningOrder::class
    override fun binds(input: PlanRequest) = mapOf("line" to input.line)
}

data class AllocationPlan(val allocated: List<Long>, val skipped: List<Long>)

/**
 * One planning unit of work. The entry (entry.PlanningEntry, a job, a batch loop) built [SiteContext]
 * and [QueryContext] once; this flow reuses both for every query and policy it needs.
 */
@ApplicationScoped
class PlanningFlow(
    private val resolver: Resolver,
    private val orders: PlanningOrderQuery,
) {
    fun run(site: SiteContext, ctx: QueryContext, request: PlanRequest): AllocationPlan {
        val candidates = resolver.select(site, ctx, orders, request)                       // 1. select, in Oracle
        val sequenced = candidates.sortedWith(resolver.policy(site, SequenceRule).comparator()) // 2. the site's decision
        return allocate(sequenced, request.capacity)                                         // 3. shared
    }
}

/**
 * Shared step 3, the same for every site (legacy had three copies of this loop, D7).
 * Greedy in sequence order: take an order when its qty fits the remaining capacity, else skip it and
 * keep going (a later, smaller order may still fit).
 */
fun allocate(sequenced: List<PlanningOrder>, capacity: Int): AllocationPlan {
    var left = capacity
    val (taken, skipped) = sequenced.partition { o -> (o.qty <= left).also { if (it) left -= o.qty } }
    return AllocationPlan(taken.map { it.id }, skipped.map { it.id })
}
