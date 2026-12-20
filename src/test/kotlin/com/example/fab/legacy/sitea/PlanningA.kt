package com.example.fab.legacy.sitea

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.SiteHolder
import com.example.fab.legacy.common.legacyQuery
import com.example.fab.legacy.common.sortForSite
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site A's copy of planning. Rules: legacy/common/LegacyCommon.kt.
 * Smells: ThreadLocal site (D7), site, line and statuses concatenated into the SQL (D7, D3), SYSDATE at
 * execution (D2, D8), an in-memory filter after the query (D5), its own copy of the allocate loop (D7).
 * The only copy with the deleted-orders fix (D1).
 */
class PlanningA(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val site = SiteHolder.get()
        val sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o" +
            " WHERE o.site = '" + site + "' AND o.line_id = '" + line + "'" +
            " AND o.is_deleted = 'N'" +
            " AND o.status IN ('RELEASED','WIP')" +
            " AND o.due_date <= SYSDATE + 7" +
            " ORDER BY o.id"
        val rows = legacyQuery(ds, sql)
        // low priority orders clog the line, drop them (ticket 4411)
        return rows.filter { it.priority >= MIN_PRIORITY }
    }

    fun plan(line: String, capacity: Int): List<Long> {
        var left = capacity
        val out = mutableListOf<Long>()
        for (r in sortForSite(candidates(line))) {
            if (r.qty <= left) {
                out += r.id
                left -= r.qty
            }
        }
        return out
    }

    companion object {
        const val MIN_PRIORITY = 3
    }
}
