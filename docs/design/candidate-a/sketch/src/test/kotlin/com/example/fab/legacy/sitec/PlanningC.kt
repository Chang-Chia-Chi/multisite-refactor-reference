package com.example.fab.legacy.sitec

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.LegacySite
import com.example.fab.legacy.common.legacyQuery
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site C's copy of planning. See legacy/common/Legacy.kt for the rules.
 * Smells: ThreadLocal site, concatenated values, the same JOIN as B (D4), REWORK added to the status
 * list (D3), no due window at all. Missing the deleted-orders fix (D1).
 * plan() is the same copied allocate loop as in PlanningA (not repeated in this sketch).
 */
class PlanningC(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val site = LegacySite.get()
        val sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o" +
            " JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.revoked_at IS NULL" +
            " WHERE o.site = '" + site + "' AND o.line_id = '" + line + "'" +
            " AND o.status IN ('RELEASED','WIP','REWORK')" +
            " ORDER BY o.id"
        return legacyQuery(ds, sql)
    }
}
