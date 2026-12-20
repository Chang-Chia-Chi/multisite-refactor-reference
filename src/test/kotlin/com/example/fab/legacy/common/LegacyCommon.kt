package com.example.fab.legacy.common

import java.time.LocalDateTime
import javax.sql.DataSource

/*
 * FROZEN LEGACY. A copy of the shared util jar the three site copies linked, as it was.
 * Do not edit, do not copy from it, do not import it outside shadow/ (ArchitectureTest.onlyShadowUsesLegacy).
 * It is the shadow test's oracle: editing it to agree with new code hides a regression (AGENTS.md S2).
 *
 * Smells shown here (rows in docs/migration/planning.md):
 * - D7: the site id lives in a ThreadLocal, set by the old servlet filter. Breaks when a job loops over
 *   sites or a coroutine hops threads. New code: SiteContext parameter.
 * - D6: one `when (site)` decides the sort for every copy. New code: policy point sequence-rule.
 * - rows are read with getTimestamp, which goes through the JVM zone (kept as an example of what not to copy).
 */

object SiteHolder {
    private val current = ThreadLocal<String>()
    fun set(siteId: String) = current.set(siteId)
    fun get(): String = current.get() ?: throw IllegalStateException("no site on this thread")
    fun clear() = current.remove()
}

data class LegacyOrderRow(val id: Long, val priority: Int, val dueDate: LocalDateTime, val createdAt: LocalDateTime, val qty: Int)

/** Statement + string SQL, no binds: the copies build their SQL by concatenation. */
fun legacyQuery(ds: DataSource, sql: String): List<LegacyOrderRow> {
    val out = ArrayList<LegacyOrderRow>()
    val c = ds.connection
    try {
        val rs = c.createStatement().executeQuery(sql)
        while (rs.next()) {
            out.add(LegacyOrderRow(rs.getLong("ID"), rs.getInt("PRIORITY"), rs.getTimestamp("DUE_DATE").toLocalDateTime(),
                rs.getTimestamp("CREATED_AT").toLocalDateTime(), rs.getInt("QTY")))
        }
    } finally {
        c.close()
    }
    return out
}

fun sortForSite(rows: List<LegacyOrderRow>): List<LegacyOrderRow> {
    val site = SiteHolder.get()
    return when (site) {
        "A" -> rows.sortedBy { it.createdAt }
        "B" -> rows.sortedWith(compareBy({ it.dueDate }, { -it.priority }))
        "C" -> rows.sortedWith(compareBy({ if (it.priority >= 8) 0 else 1 }, { it.dueDate }))
        else -> rows
    }
}
