package msr.legacy.sitea.planning

import msr.legacy.SiteHolder
import java.time.LocalDateTime
import javax.sql.DataSource

// LEGACY copy at site A. The ancestor of the other two; they were copied from it and drifted.
// Smells (rows of docs/migration/planning.md): D8 ThreadLocal site, D9 literals concatenated into SQL,
// D10 SYSDATE at execution, D4 in-memory filter after the query, D6 `when (site)` sort,
// D5 the deleted-orders bug (no is_deleted check; only C fixed it).

data class PlanOrder(val id: Long, val status: String, val dueDate: LocalDateTime, val priority: Int, val createdAt: LocalDateTime, val qty: Int)

class OrderPlanner(private val ds: DataSource) {

    fun selectOrders(area: String): List<PlanOrder> {
        val site = SiteHolder.get()
        val sql = "SELECT o.id, o.status, o.due_date, o.priority, o.created_at, o.qty FROM orders o " +
            "WHERE o.site = '" + site + "' AND o.area = '" + area + "' " +
            "AND o.status IN ('RELEASED','WIP') " +
            "AND o.due_date <= SYSDATE + 7"
        val rows = ds.connection.use { c -> c.createStatement().executeQuery(sql).toPlanOrders() } // getInt: NULL priority -> 0
        return rows.filter { it.priority >= 3 }
    }

    fun plan(area: String, capacity: Int): List<Long> {
        val orders = selectOrders(area)
        val sorted = when (SiteHolder.get()) {
            "B" -> orders.sortedBy { it.dueDate }
            "C" -> orders.sortedWith(compareByDescending<PlanOrder> { it.priority >= 8 }.thenBy { it.dueDate })
            else -> orders.sortedBy { it.createdAt }          // ties keep fetch order: no ORDER BY, so unstable
        }
        return allocate(sorted, capacity)                     // identical loop in all three copies
    }
    // toPlanOrders(), allocate(): elided
}
