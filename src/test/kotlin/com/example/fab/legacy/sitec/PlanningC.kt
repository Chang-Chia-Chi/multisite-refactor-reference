package com.example.fab.legacy.sitec

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.SiteHolder
import com.example.fab.legacy.common.legacyQuery
import com.example.fab.legacy.common.sortForSite
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site C's copy of planning. Rules: legacy/common/LegacyCommon.kt.
 * Smells: ThreadLocal site (D7), concatenated values (D7), the same JOIN as B (D4, D9), REWORK added to
 * the status list (D3), no due window. Missing the deleted-orders fix (D1).
 */
class PlanningC(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val site = SiteHolder.get()
        var sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o"
        sql += " JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.active = 'Y'"
        sql += " WHERE o.site = '$site' AND o.line_id = '$line'"
        sql += " AND o.status IN ('RELEASED','WIP','REWORK')"
        sql += " ORDER BY o.id"
        return legacyQuery(ds, sql)
    }

    fun plan(line: String, capacity: Int): List<Long> {
        var cap = capacity
        return sortForSite(candidates(line)).filter { r ->
            if (r.qty <= cap) { cap -= r.qty; true } else false
        }.map { it.id }
    }
}
