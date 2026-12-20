package com.example.fab.capability.filter

import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

/*
 * Example of: a TIME condition. The value is derived from ctx.now and bound; SQL never reads the
 * database clock (CORE 4). o.due_date is a DATE column (db/schema.sql), so the bind is CAST to DATE:
 * a LocalDateTime arrives as TIMESTAMP, and without the CAST Oracle would convert the column side and
 * skip the index. Check the column type before you copy this: a TIMESTAMP column compares directly.
 * Legacy D2: `o.due_date <= SYSDATE + 7` (A), `+ 14` (B). Same inclusive bound.
 * Tests: contract/OrderFilterContractTest (rows), capability/filter/DueWithinDaysTimeTest (boundary,
 * JVM zone, plan).
 */

data class DueWithinDaysParams(
    @field:Min(1) @field:Max(365) val days: Int,
)

@ApplicationScoped
class DueWithinDaysFilter : OrderFilter<DueWithinDaysParams> {
    override val key = "due-within-days"
    override val paramType = DueWithinDaysParams::class

    override fun toSql(params: DueWithinDaysParams, ctx: QueryContext, ns: String) = SqlFragment(
        sql = "o.due_date <= CAST(:${ns}_cutoff AS DATE)",
        binds = mapOf("${ns}_cutoff" to ctx.now.plusDays(params.days.toLong())),
    )
}
