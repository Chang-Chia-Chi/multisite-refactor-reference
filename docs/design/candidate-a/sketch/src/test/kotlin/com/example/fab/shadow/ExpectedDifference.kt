package com.example.fab.shadow

/**
 * CLOSED LIST of behavior changes the planning refactor makes on purpose (O8).
 *
 * Read before you touch this file. It exists to stop one move: making a red shadow test green by
 * allowing the difference.
 * - An entry explains one differing order only when [explains] proves it from that order's data.
 *   There is no way to allow an order id, a count, or "anything for site X".
 * - Each entry cites its row in docs/migration/planning.md. A new entry needs a new classification
 *   row there and owner review (AGENTS.md rule S1).
 * - PlanningShadowTest checks that every entry allowed for a site fires at least once on the fixture
 *   (no stale allowance), and that removing any filter from any site's profile is reported as
 *   unexplained (an entry that explains too much fails that mutation check).
 *
 * Predicates are pure functions of [IdDiff] and [ShadowProbe], so ShadowComparison can be unit-tested
 * without a database.
 */
enum class ExpectedDifference(val decision: String) {

    /** Legacy B and C plan soft-deleted orders; only A had the fix. Now in the core base query. */
    DELETED_ORDERS_EXCLUDED("docs/migration/planning.md D1: bug fixed in A only, merged into core") {
        override fun explains(d: IdDiff, probe: ShadowProbe) =
            d.legacyCount > 0 && d.newCount == 0 && d.id in probe.deletedIds
    },

    /** Legacy B and C JOIN tool_quals: one row per qualified tool. EXISTS returns the order once. */
    JOIN_DUPLICATES_REMOVED("docs/migration/planning.md D4: JOIN replaced by EXISTS, hard rule 6") {
        override fun explains(d: IdDiff, probe: ShadowProbe) =
            d.legacyCount > 1 && d.newCount == 1
    },

    /**
     * Legacy reads SYSDATE when its statement runs; new code binds ctx.now, read once per unit of work.
     * Proof by counterfactual: the order's presence differs now, and agrees once the new query is re-run
     * with ctx.now set to the exact SYSDATE the legacy statement saw. Nothing else can satisfy that.
     */
    TIME_READ_ONCE("docs/migration/planning.md D2: SYSDATE replaced by QueryContext.now, CORE 4") {
        override fun explains(d: IdDiff, probe: ShadowProbe) =
            (d.legacyCount > 0) != (d.newCount > 0) &&
                (d.legacyCount > 0) == ((probe.newCountAtLegacyNow[d.id] ?: 0) > 0)
    };

    abstract fun explains(d: IdDiff, probe: ShadowProbe): Boolean
}

/** One order id whose row count differs between legacy and new. */
data class IdDiff(val id: Long, val legacyCount: Int, val newCount: Int)

/**
 * Facts the predicates may consult, gathered by ShadowComparison before classification.
 * [deletedIds]: ids among the diffs whose order row has deleted_at set.
 * [newCountAtLegacyNow]: row count per id of the new query re-run at legacy's SYSDATE.
 */
data class ShadowProbe(val deletedIds: Set<Long>, val newCountAtLegacyNow: Map<Long, Int>)
