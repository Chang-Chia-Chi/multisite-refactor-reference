package msr.legacy.siteb.planning

import msr.legacy.SiteHolder
import javax.sql.DataSource

// LEGACY copy at site B. Copied from A, then: window widened to 14 days (D2), a JOIN to order_lines
// added for product families (D3); an order with two matching lines comes back twice (D11).
// No in-memory filter. Still has the deleted-orders bug (D5). Same `when (site)` sort as A (D6).

class OrderPlanner(private val ds: DataSource) {

    fun selectOrders(area: String): List<PlanOrder> {
        val site = SiteHolder.get()
        val sql = "SELECT o.id, o.status, o.due_date, o.priority, o.created_at, o.qty FROM orders o " +
            "JOIN order_lines l ON l.order_id = o.id " +
            "WHERE o.site = '" + site + "' AND o.area = '" + area + "' " +
            "AND o.status IN ('RELEASED','WIP') " +
            "AND o.due_date <= SYSDATE + 14 " +
            "AND l.product_family IN ('MEM','LOGIC')"
        return ds.connection.use { c -> c.createStatement().executeQuery(sql).toPlanOrders() }
    }
    // plan(): same as A's; PlanOrder, toPlanOrders(), allocate(): own copies, elided
}
