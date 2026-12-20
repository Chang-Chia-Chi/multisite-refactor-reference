package msr.legacy.sitec.planning

import msr.legacy.SiteHolder
import javax.sql.DataSource

// LEGACY copy at site C. Copied from B, then: no due window (D2), only RELEASED (D1), LOGIC lines only (D3),
// an in-memory priority filter like A's but with 5 (D4), and the one bug fix only this copy has:
// `o.is_deleted = 'N'` (D5). Its `when (site)` still lists A and B branches, which never run here;
// in this copy the "B" branch had drifted to sortedBy { it.createdAt } (dead code, ignored).

class OrderPlanner(private val ds: DataSource) {

    fun selectOrders(area: String): List<PlanOrder> {
        val site = SiteHolder.get()
        val sql = "SELECT o.id, o.status, o.due_date, o.priority, o.created_at, o.qty FROM orders o " +
            "JOIN order_lines l ON l.order_id = o.id " +
            "WHERE o.site = '" + site + "' AND o.area = '" + area + "' " +
            "AND o.status = 'RELEASED' " +
            "AND l.product_family IN ('LOGIC') " +
            "AND o.is_deleted = 'N'"
        val rows = ds.connection.use { c -> c.createStatement().executeQuery(sql).toPlanOrders() }
        return rows.filter { it.priority >= 5 }
    }
    // plan(): `when (site)` with the live "C" branch: hot (priority >= 8) first, then due date; elided
}
