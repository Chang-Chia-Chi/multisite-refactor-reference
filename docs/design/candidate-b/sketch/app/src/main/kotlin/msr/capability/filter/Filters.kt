package msr.capability.filter

import jakarta.inject.Singleton
import msr.core.custom.FilterSql
import msr.core.custom.OrderFilter

// Shared order filters. In the real repo: one file per filter, each next to its Oracle test.
// Every one is derived from a row of docs/migration/planning.md; the `Legacy:` line says which.
// List size limits (1..1000) are enforced by FilterSql.inList, so list params carry no annotation.

/** Orders whose status is one of [statuses]. Legacy: `o.status IN ('RELEASED','WIP')` in A and B, `= 'RELEASED'` in C (D1). */
data class StatusInParams(val statuses: List<String>)

@Singleton
class StatusInFilter : OrderFilter<StatusInParams>("status-in", StatusInParams::class) {
    override fun where(params: StatusInParams, sql: FilterSql) =
        "o.status IN (${sql.inList("statuses", params.statuses)})"
}

/** Orders due within [days] of now. Legacy: `o.due_date <= SYSDATE + 7` (A), `+ 14` (B) (D2, D10). due_date is DATE. */
data class DueWithinDaysParams(val days: Int) {
    init { require(days >= 1) { "days must be at least 1" } }
}

@Singleton
class DueWithinDaysFilter : OrderFilter<DueWithinDaysParams>("due-within-days", DueWithinDaysParams::class) {
    override fun where(params: DueWithinDaysParams, sql: FilterSql) =
        "o.due_date <= ${sql.dateFrom("cutoff") { it.now.plusDays(params.days.toLong()) }}"
}

/**
 * Orders with at least one line in [families]. Legacy: `JOIN order_lines l ... AND l.product_family IN (...)`
 * in B and C, which returned an order once per matching line (D3, D11). EXISTS returns it once.
 */
data class LineFamilyParams(val families: List<String>)

@Singleton
class HasLineInFamilyFilter : OrderFilter<LineFamilyParams>("has-line-in-family", LineFamilyParams::class) {
    override fun where(params: LineFamilyParams, sql: FilterSql) =
        "EXISTS (SELECT 1 FROM order_lines l WHERE l.order_id = o.id" +
            " AND l.product_family IN (${sql.inList("families", params.families)}))"
}

/**
 * Orders at or above priority [min]. Legacy: `.filter { it.priority >= 3 }` (A) and `>= 5` (C) in memory,
 * after the query (D4). NULL priority is rejected, as legacy did (getInt read NULL as 0, and min >= 1).
 */
data class MinPriorityParams(val min: Int) {
    init { require(min in 1..9) { "min must be within the priority scale 1..9" } }
}

@Singleton
class MinPriorityFilter : OrderFilter<MinPriorityParams>("min-priority", MinPriorityParams::class) {
    override fun where(params: MinPriorityParams, sql: FilterSql) =
        "o.priority >= ${sql.value("min", params.min)}"
}
