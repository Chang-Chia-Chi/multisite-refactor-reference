package com.example.fab.shadow

import java.time.LocalDateTime

sealed interface RowDiff {
    val orderId: Long

    data class OnlyLegacy(override val orderId: Long, val legacyCount: Int) : RowDiff

    data class OnlyNew(override val orderId: Long) : RowDiff

    data class Duplicated(override val orderId: Long, val legacyCount: Int) : RowDiff
}

sealed interface MigrationChange {
    val classification: String

    fun prove(d: RowDiff, ev: Evidence): String?

    data class BugFixMovedToCore(val conjunct: String) : MigrationChange {
        override val classification = "D1: bug fix present in some sites, merged into core for all sites"
        override fun prove(d: RowDiff, ev: Evidence): String? = when {
            d !is RowDiff.OnlyLegacy -> "not a row only legacy returns"
            conjunct !in ev.productionSql -> "production SQL does not contain `$conjunct`"
            ev.rowSatisfies(d.orderId, conjunct) -> "the row satisfies `$conjunct`, so the fix does not drop it"
            else -> null
        }
    }

    data object JoinDuplicatesRemoved : MigrationChange {
        override val classification = "D9: migration artifact, JOIN row multiplication removed"
        override fun prove(d: RowDiff, ev: Evidence): String? =
            if (d is RowDiff.Duplicated) null else "not a row both sides return with legacy repeating it"
    }

    data object BoundNowReplacesSysdate : MigrationChange {
        override val classification = "D8: migration artifact, SYSDATE at execution replaced by one bound now"
        override fun prove(d: RowDiff, ev: Evidence): String? {
            if (d is RowDiff.Duplicated) return "membership agrees; not a time difference"
            val inLegacy = d is RowDiff.OnlyLegacy
            val inNewAtLegacyNow = d.orderId in ev.newIdsAt(ev.legacyNow)
            return if (inNewAtLegacyNow == inLegacy) null else "still differs with now = legacy SYSDATE ${ev.legacyNow}"
        }
    }
}

class Evidence(
    val legacyNow: LocalDateTime,
    val productionSql: String,
    private val rerunAt: (LocalDateTime) -> Set<Long>,
    val rowSatisfies: (orderId: Long, condition: String) -> Boolean,
) {
    private val reruns = HashMap<LocalDateTime, Set<Long>>()

    fun newIdsAt(now: LocalDateTime): Set<Long> = reruns.getOrPut(now) { rerunAt(now) }
}

sealed interface Verdict {
    val diff: RowDiff

    data class Explained(override val diff: RowDiff, val by: MigrationChange) : Verdict

    data class Unexplained(override val diff: RowDiff, val refusals: Map<MigrationChange, String>) : Verdict
}

class ShadowReport(
    val site: String,
    val matched: Int,
    val verdicts: List<Verdict>,
    val idle: Set<MigrationChange>,
    val newDuplicates: Set<Long>,
) {
    val clean get() = newDuplicates.isEmpty() && idle.isEmpty() && verdicts.all { it is Verdict.Explained }

    fun render(): String = buildString {
        appendLine("shadow site=$site matched=$matched")
        if (newDuplicates.isNotEmpty()) appendLine("  NEW SIDE DUPLICATES (a filter joins): $newDuplicates")
        verdicts.forEach { v ->
            when (v) {
                is Verdict.Explained -> appendLine("  explained ${v.diff} by ${v.by} [${v.by.classification}]")
                is Verdict.Unexplained -> {
                    appendLine("  UNEXPLAINED ${v.diff}")
                    v.refusals.forEach { (c, why) -> appendLine("    $c: $why") }
                }
            }
        }
        idle.forEach { appendLine("  IDLE declared change $it: proved nothing on this data") }
    }

    fun assertClean() {
        if (!clean) throw AssertionError(render())
    }
}

object Shadow {
    fun compare(site: String, legacy: List<Long>, new: List<Long>, declared: Set<MigrationChange>, ev: Evidence): ShadowReport {
        val l = legacy.groupingBy { it }.eachCount()
        val n = new.groupingBy { it }.eachCount()
        val newDuplicates = n.filterValues { it > 1 }.keys
        val diffs = (l.keys - n.keys).map { RowDiff.OnlyLegacy(it, l.getValue(it)) } +
            (n.keys - l.keys).map { RowDiff.OnlyNew(it) } +
            l.filter { (id, c) -> c > 1 && id in n }.map { (id, c) -> RowDiff.Duplicated(id, c) }
        val verdicts = diffs.sortedBy { it.orderId }.map { d ->
            val tries = declared.associateWith { it.prove(d, ev) }
            tries.entries.firstOrNull { it.value == null }?.let { Verdict.Explained(d, it.key) }
                ?: Verdict.Unexplained(d, tries.mapValues { it.value!! })
        }
        val idle = declared - verdicts.filterIsInstance<Verdict.Explained>().map { it.by }.toSet()
        val matched = (l.keys intersect n.keys).count { l[it] == 1 }
        return ShadowReport(site, matched, verdicts, idle, newDuplicates)
    }
}
