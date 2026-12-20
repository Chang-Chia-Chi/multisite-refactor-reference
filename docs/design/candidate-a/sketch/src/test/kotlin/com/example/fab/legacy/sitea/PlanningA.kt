package com.example.fab.legacy.sitea

import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.LegacySite
import com.example.fab.legacy.common.legacyQuery
import com.example.fab.legacy.common.sortForSite
import javax.sql.DataSource

/*
 * FROZEN LEGACY: site A's copy of planning. See legacy/common/Legacy.kt for the rules.
 * Smells: ThreadLocal site, values concatenated into SQL (site, line, statuses), SYSDATE (D2),
 * an in-memory filter after the query (D5), its own copy of the allocate loop (D7).
 * The only copy with the deleted-orders fix (D1).
 */
class PlanningA(private val ds: DataSource) {

    fun candidates(line: String): List<LegacyOrderRow> {
        val site = LegacySite.get()
        val sql = "SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o" +
            " WHERE o.site = '" + site + "' AND o.line_id = '" + line + "'" +
            " AND o.deleted_at IS NULL" +
            " AND o.status IN ('RELEASED','WIP')" +
            " AND o.due_date <= SYSDATE + 7" +
            " ORDER BY o.id"
        return legacyQuery(ds, sql).filter { it.priority >= MIN_PRIORITY }
    }

    fun plan(line: String, capacity: Int): List<Long> {
        // var left = capacity; val out = mutableListOf<Long>()
        // for (r in sortForSite(candidates(line))) { if (r.qty <= left) { out += r.id; left -= r.qty } }
        // return out
        TODO("copied allocate loop, identical in A, B, C")
    }

    companion object { const val MIN_PRIORITY = 3 }
}
