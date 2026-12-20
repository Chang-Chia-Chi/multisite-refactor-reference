package com.example.fab.core.planning

import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import com.example.fab.core.TimeSource
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDateTime

/*
 * The planning module, end to end. Step order is code (hard rule 8): select, sequence, allocate.
 * Copy this file's shape for a new module: one OrderQuerySpec, one flow, shared steps as plain functions.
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
 * Planning's fixed order query. Classification rows (docs/migration/planning.md):
 * - `o.deleted_at IS NULL` was a bug fix in legacy site A only (D1); it is core now, for every site.
 * - `o.line_id = :line` was string-concatenated in every copy (D7); it is request input, so it lives
 *   here and not in an OrderFilter.
 * - ORDER BY o.id was in every copy. Kept as the tail: Kotlin's sort is stable, so equal sequence keys
 *   keep id order and allocation is deterministic (every SequenceRule also ends on id, by contract).
 */
@ApplicationScoped
class PlanningOrderQuery : OrderQuerySpec<PlanRequest, PlanningOrder> {
    override val module = "planning"
    override val baseSql = """
        SELECT o.id, o.order_no, o.product, o.priority, o.due_date, o.created_at, o.qty
          FROM orders o
         WHERE o.site = :site
           AND o.deleted_at IS NULL
           AND o.line_id = :line
    """.trimIndent()
    override val tailSql = "ORDER BY o.id"
    override val rowType = PlanningOrder::class
    override fun binds(input: PlanRequest) = mapOf("line" to input.line)
}

data class AllocationPlan(val allocated: List<Long>, val skipped: List<Long>)

/**
 * Entry of one planning unit of work. The caller (HTTP resource, job, batch loop) built [SiteContext]
 * once; this method creates the one QueryContext of the unit of work.
 */
@ApplicationScoped
class PlanningFlow(
    private val resolver: Resolver,
    private val time: TimeSource,
    private val orders: PlanningOrderQuery,
) {
    fun run(site: SiteContext, request: PlanRequest): AllocationPlan {
        // val ctx = QueryContext(time.now())                                      // once per unit of work
        // val candidates = resolver.select(site, ctx, orders, request)            // 1. select, filtered in Oracle
        // val rule = resolver.policy(site, SequenceRule::class)                   // 2. sequence: the only
        // val sequenced = candidates.sortedWith(rule.comparator())                //    site-specific decision
        // return allocate(sequenced, request.capacity)                            // 3. allocate: shared
        TODO("not implemented")
    }
}

/**
 * Shared step 3, the same for every site (legacy had three copies of this loop, D7).
 * Greedy in sequence order: take an order when its qty fits the remaining capacity, else skip it and
 * keep going (a later, smaller order may still fit). Pure; AllocateTest covers it.
 */
fun allocate(sequenced: List<PlanningOrder>, capacity: Int): AllocationPlan = TODO("not implemented")
