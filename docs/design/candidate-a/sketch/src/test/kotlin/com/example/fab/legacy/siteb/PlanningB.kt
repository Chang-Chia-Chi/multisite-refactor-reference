package com.example.fab.legacy.siteb

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.LegacySite
import com.example.fab.legacy.common.legacyQuery
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site B's copy of planning. See legacy/common/Legacy.kt for the rules.
 * Smells: ThreadLocal site, concatenated values, SYSDATE + 14 (D2), a JOIN that returns an order once
 * per qualified tool (D4). Missing the deleted-orders fix that A has (D1).
 * plan() is the same copied allocate loop as in PlanningA (not repeated in this sketch).
 */
class PlanningB(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val site = LegacySite.get()
        val sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o" +
            " JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.revoked_at IS NULL" +
            " WHERE o.site = '" + site + "' AND o.line_id = '" + line + "'" +
            " AND o.status IN ('RELEASED','WIP')" +
            " AND o.due_date <= SYSDATE + 14" +
            " ORDER BY o.id"
        return legacyQuery(ds, sql)
    }
}
