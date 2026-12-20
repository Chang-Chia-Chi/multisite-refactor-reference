package com.example.fab.legacy.common

import java.time.LocalDateTime
import javax.sql.DataSource

/*
 * FROZEN LEGACY. A faithful copy of the shared util jar the three site copies used, as of 2026-12.
 * Do not edit, do not copy from it, do not import it outside shadow/ (ArchitectureTest rule 3).
 * Edits fail shadow/PlanningShadowTest.legacyIsFrozen. Lives in src/test: main code cannot see it.
 *
 * Smells shown here (each is a row in docs/migration/planning.md):
 * - site id in a ThreadLocal, set by the legacy HTTP filter (D7): breaks when a job loops over sites
 *   or a coroutine hops threads. New code: SiteContext parameter.
 * - a `when (site)` sort shared by all copies (D6). New code: policy point sequence-rule.
 * - rows read with getTimestamp, which goes through the JVM zone. Harmless for the shadow (it compares
 *   ids) and kept on purpose as an example of what not to copy.
 */

object LegacySite {
    private val current = ThreadLocal<String>()
    fun set(siteId: String) = current.set(siteId)
    fun get(): String = current.get() ?: error("no site on this thread")
    fun clear() = current.remove()
}

data class LegacyOrderRow(val id: Long, val priority: Int, val dueDate: LocalDateTime, val createdAt: LocalDateTime, val qty: Int)

/** Shared reader: Statement + string SQL, no binds (the copies build the SQL by concatenation). */
fun legacyQuery(ds: DataSource, sql: String): List<LegacyOrderRow> =
    TODO("ds.connection.use { it.createStatement().executeQuery(sql) ... getTimestamp(...).toLocalDateTime() }")

fun sortForSite(rows: List<LegacyOrderRow>): List<LegacyOrderRow> = when (LegacySite.get()) {
    "A" -> rows.sortedBy { it.createdAt }
    "B" -> rows.sortedWith(compareBy({ it.dueDate }, { -it.priority }))
    "C" -> rows.sortedWith(compareBy({ if (it.priority >= 8) 0 else 1 }, { it.dueDate }))
    else -> rows
}
