package com.example.fab.core.planning

import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import jakarta.enterprise.context.ApplicationScoped
import java.time.LocalDateTime

data class PlanRequest(val line: String, val capacity: Int)

data class PlanningOrder(
    val id: Long,
    val orderNo: String,
    val product: String,
    val priority: Int,
    val dueDate: LocalDateTime,
    val createdAt: LocalDateTime,
    val qty: Int,
)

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

@ApplicationScoped
class PlanningFlow(
    private val resolver: Resolver,
    private val orders: PlanningOrderQuery,
) {
    fun run(site: SiteContext, ctx: QueryContext, request: PlanRequest): AllocationPlan {
        val candidates = resolver.select(site, ctx, orders, request)
        val sequenced = candidates.sortedWith(resolver.policy(site, SequenceRule).comparator())
        return allocate(sequenced, request.capacity)
    }
}

fun allocate(sequenced: List<PlanningOrder>, capacity: Int): AllocationPlan {
    var left = capacity
    val allocated = mutableListOf<Long>()
    val skipped = mutableListOf<Long>()
    for (order in sequenced) {
        if (order.qty > left) {
            skipped += order.id
            continue
        }
        allocated += order.id
        left -= order.qty
    }
    return AllocationPlan(allocated, skipped)
}
