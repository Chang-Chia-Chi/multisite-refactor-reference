package com.example.fab.shadow

import java.time.LocalDateTime

/*
 * O8 shadow comparison, the pure part. Reused by every module's shadow test.
 *
 * THE RULE (docs/adr/0005): there is no allow list. A difference between legacy and new passes only
 * when a MigrationChange declared for that site PROVES it, against the database and the production
 * code. No order id, row count or site-specific condition is ever written down as "expected".
 * Declared changes that prove nothing fail the run too (idle), so nothing is declared "just in case".
 */

/** One order-level difference for one site. */
sealed interface RowDiff {
    val orderId: Long

    /** Legacy returned it (legacyCount times), new does not. */
    data class OnlyLegacy(override val orderId: Long, val legacyCount: Int) : RowDiff

    /** New returns it, legacy did not. */
    data class OnlyNew(override val orderId: Long) : RowDiff

    /** Both return it; legacy returned it legacyCount > 1 times. */
    data class Duplicated(override val orderId: Long, val legacyCount: Int) : RowDiff
}

/**
 * CLOSED LIST of what a migration changes on purpose. A new kind needs a classification row in
 * docs/migration/<module>.md and the owner's review (AGENTS.md, rule S1). Each kind cites its row.
 */
sealed interface MigrationChange {
    /** The spec's classification and the row in docs/migration/planning.md, printed in the report. */
    val classification: String

    /** null when this change provably causes [d]; otherwise the reason the proof failed. */
    fun prove(d: RowDiff, ev: Evidence): String?

    /**
     * A bug fixed in some legacy copies now lives in core for every site as [conjunct] of the base query.
     * Proof: d is OnlyLegacy; [conjunct] occurs verbatim in this site's production SQL (resolver.explain);
     * and the row fails it in the database. To "explain" a regressed order with `o.id <> 1042`, you would
     * have to ship `o.id <> 1042` in core: visible, and absurd.
     */
    data class BugFixMovedToCore(val conjunct: String) : MigrationChange {
        override val classification = "D1: bug fix present in some sites, merged into core for all sites"
        override fun prove(d: RowDiff, ev: Evidence): String? = when {
            d !is RowDiff.OnlyLegacy -> "not a row only legacy returns"
            conjunct !in ev.productionSql -> "production SQL does not contain `$conjunct`"
            ev.rowSatisfies(d.orderId, conjunct) -> "the row satisfies `$conjunct`, so the fix does not drop it"
            else -> null
        }
    }

    /**
     * Legacy JOINed another table and repeated an order once per matching row; EXISTS returns it once.
     * Proof: d is Duplicated (both sides return it). Orders.id is the primary key and filter SQL holds no
     * JOIN (startup guard), so a repeated id can only come from the legacy JOIN.
     */
    data object JoinDuplicatesRemoved : MigrationChange {
        override val classification = "D9: migration artifact, JOIN row multiplication removed"
        override fun prove(d: RowDiff, ev: Evidence): String? =
            if (d is RowDiff.Duplicated) null else "not a row both sides return with legacy repeating it"
    }

    /**
     * Legacy read SYSDATE when its statement ran; the new code binds one now per unit of work.
     * Proof: run the PRODUCTION query for this site again with now = the legacy statement's SYSDATE;
     * the order's membership must then match legacy.
     */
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

/** Facts a proof may use. Everything here comes from the database or the production code path. */
class Evidence(
    /** The SYSDATE the legacy statement saw. */
    val legacyNow: LocalDateTime,
    /** This site's composed SQL for the module, from resolver.explain (the statement production runs). */
    val productionSql: String,
    /** Runs the production path (Resolver.select) for this site with a different now. */
    private val rerunAt: (LocalDateTime) -> Set<Long>,
    /** `SELECT COUNT(*) FROM orders o WHERE o.id = :id AND (condition)` = 1. */
    val rowSatisfies: (orderId: Long, condition: String) -> Boolean,
) {
    private val reruns = HashMap<LocalDateTime, Set<Long>>()

    fun newIdsAt(now: LocalDateTime): Set<Long> = reruns.getOrPut(now) { rerunAt(now) }
}

sealed interface Verdict {
    val diff: RowDiff

    data class Explained(override val diff: RowDiff, val by: MigrationChange) : Verdict

    /** [refusals]: every declared change and why its proof failed, so the reader sees what was tried. */
    data class Unexplained(override val diff: RowDiff, val refusals: Map<MigrationChange, String>) : Verdict
}

class ShadowReport(
    val site: String,
    val matched: Int,
    val verdicts: List<Verdict>,
    /** Declared changes that proved nothing: stale or untested. Fails the run like an unexplained diff. */
    val idle: Set<MigrationChange>,
    /** Ids the new side returned more than once: a filter joined. Fails the run before any diffing. */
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
