package msr.shadow

import org.jdbi.v3.core.Jdbi
import java.time.LocalDateTime

// O8 shadow comparison, the pure part. Reused by every module's shadow test.
//
// THE RULE (ADR 0006): there is no allow list. A difference between legacy and new passes only when a
// MigrationChange declared for that site PROVES it, against the database and the production code.
// No order id, row count or site-specific condition is ever written down as "expected".

/** One order-level difference for one site. New results are sets (orders.id is the PK, filters use EXISTS). */
sealed interface RowDiff {
    val orderId: Long

    /** Legacy returned it (legacyCount times), new does not. */
    data class OnlyLegacy(override val orderId: Long, val legacyCount: Int) : RowDiff

    /** New returns it, legacy did not. */
    data class OnlyNew(override val orderId: Long) : RowDiff

    /** Both return it; legacy returned it legacyCount > 1 times. */
    data class Duplicated(override val orderId: Long, val legacyCount: Int) : RowDiff
}

/** What the migration changes on purpose. Closed set: a new kind needs an ADR the owner approved. */
sealed interface MigrationChange {
    /** The spec's classification this change belongs to, printed in the report. */
    val classification: String

    /** null when this change provably causes [d]; otherwise the reason the proof failed (shown on failure). */
    fun prove(d: RowDiff, ev: Evidence): String?

    /**
     * A bug fixed in some legacy copies now lives in core for every site as [conjunct] of the base query.
     * Proof: d is OnlyLegacy; [conjunct] occurs verbatim in this site's production SQL (resolver.explain);
     * and the row fails it in the database (`SELECT COUNT(*) FROM orders o WHERE o.id = :id AND NOT (conjunct)` = 1).
     * A row cannot be explained away by a condition production does not apply. To "explain" a regressed
     * order with `o.id <> 1042`, you would have to ship `o.id <> 1042` in core: visible, and absurd.
     */
    data class BugFixMovedToCore(val conjunct: String) : MigrationChange {
        override val classification = "bug fix present in some sites: merged into core for all sites"
        override fun prove(d: RowDiff, ev: Evidence): String? = TODO("not implemented")
    }

    /**
     * Legacy JOINed another table and repeated an order once per matching row; the EXISTS filter returns it once.
     * Proof: d is Duplicated. orders.id is the primary key and the new SQL has no JOIN (startup guard),
     * so a repeated id can only come from the legacy JOIN. Membership itself must agree, or it is not this.
     */
    data object JoinDuplicatesRemoved : MigrationChange {
        override val classification = "migration artifact: JOIN row multiplication removed"
        override fun prove(d: RowDiff, ev: Evidence): String? = TODO("not implemented")
    }

    /**
     * Legacy read SYSDATE when its statement ran; core binds the unit of work's now. Near a cutoff they differ.
     * Proof: run the PRODUCTION query for this site again with now = the legacy statement's SYSDATE; the
     * order's membership must then match legacy. Production code proves it, not this test.
     */
    data object BoundNowReplacesSysdate : MigrationChange {
        override val classification = "migration artifact: SYSDATE at execution replaced by one bound now per unit of work"
        override fun prove(d: RowDiff, ev: Evidence): String? = TODO("not implemented")
        // val inNewAtLegacyNow = d.orderId in ev.newIdsAt(ev.legacyNow)
        // val inLegacy = d !is RowDiff.OnlyNew
        // if (inNewAtLegacyNow == inLegacy) null else "still differs with now = legacy SYSDATE ${ev.legacyNow}"
    }
}

/** Facts a proof may use. Everything here comes from the database or the production code path. */
class Evidence(
    val legacyNow: LocalDateTime,
    /** This site's composed SQL for the module, from resolver.explain (the statement production runs). */
    val productionSql: String,
    /** Runs the production path (Orders.select) for this site with a different now. */
    private val rerunAt: (LocalDateTime) -> Set<Long>,
    private val jdbi: Jdbi,
) {
    fun newIdsAt(now: LocalDateTime): Set<Long> = TODO("not implemented") // memoized per now

    /** `SELECT COUNT(*) FROM orders o WHERE o.id = :id AND (condition)` = 1. */
    fun rowSatisfies(orderId: Long, condition: String): Boolean = TODO("not implemented")
}

sealed interface Verdict {
    val diff: RowDiff

    data class Explained(override val diff: RowDiff, val by: MigrationChange) : Verdict

    /** [refusals]: every declared change and why its proof failed, so the reader sees what was tried. */
    data class Unexplained(override val diff: RowDiff, val refusals: Map<MigrationChange, String>) : Verdict
}

class ShadowReport(
    val site: String,
    val verdicts: List<Verdict>,
    /** Declared changes that proved nothing: stale or untested. Fails the run like an unexplained diff. */
    val idle: Set<MigrationChange>,
    /** Ids the new side returned more than once: a filter joined. Fails the run before any diffing. */
    val newDuplicates: Set<Long>,
) {
    /** Fails with one table: each Unexplained diff with its refusals, each idle change, each new duplicate. */
    fun assertClean(): Unit = TODO("not implemented")
}

object Shadow {
    fun compare(site: String, legacy: List<Long>, new: List<Long>, declared: Set<MigrationChange>, ev: Evidence): ShadowReport =
        TODO("not implemented")
    // val l = legacy.groupingBy { it }.eachCount()
    // val n = new.groupingBy { it }.eachCount()
    // val newDuplicates = n.filterValues { it > 1 }.keys
    // val diffs = (l.keys - n.keys).map { OnlyLegacy(it, l.getValue(it)) } +
    //             (n.keys - l.keys).map { OnlyNew(it) } +
    //             l.filter { (id, c) -> c > 1 && id in n }.map { (id, c) -> Duplicated(id, c) }
    // val verdicts = diffs.map { d ->
    //     val tries = declared.associateWith { it.prove(d, ev) }
    //     tries.entries.firstOrNull { it.value == null }?.let { Explained(d, it.key) }
    //         ?: Unexplained(d, tries.mapValues { it.value!! })
    // }
    // val idle = declared - verdicts.filterIsInstance<Explained>().map { it.by }.toSet()
    // ShadowReport(site, verdicts, idle, newDuplicates)
}
