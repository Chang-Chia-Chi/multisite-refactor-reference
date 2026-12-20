package com.example.fab.legacy.siteb

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.SiteHolder
import com.example.fab.legacy.common.legacyQuery
import com.example.fab.legacy.common.sortForSite
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site B's copy of planning. Rules: legacy/common/LegacyCommon.kt.
 * Smells: ThreadLocal site (D7), concatenated values (D7), SYSDATE + 14 (D2, D8), a JOIN that returns an
 * order once per active qualified tool (D4, D9). Missing the deleted-orders fix that A has (D1).
 */
class PlanningB(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o" +
            " JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.active = 'Y'" +
            " WHERE o.site = '" + SiteHolder.get() + "' AND o.line_id = '" + line + "'" +
            " AND o.status IN ('RELEASED','WIP')" +
            " AND o.due_date <= SYSDATE + 14" +
            " ORDER BY o.id"
        return legacyQuery(ds, sql)
    }

    // copied from site A, 2019
    fun plan(line: String, capacity: Int): List<Long> {
        val sorted = sortForSite(candidates(line))
        val result = ArrayList<Long>()
        var used = 0
        for (i in sorted.indices) {
            val r = sorted[i]
            if (used + r.qty > capacity) continue
            used = used + r.qty
            result.add(r.id)
        }
        return result
    }
}
