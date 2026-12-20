package com.example.fab.capability.filter

import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped
import jakarta.validation.constraints.Max
import jakarta.validation.constraints.Min

/*
 * Example of: a SCALAR parameter.
 * Legacy D5: site A dropped `priority < 3` in memory after the query. Only one site uses it today, but
 * it is a general capability (admission rule 2), so it lives here and not in an O4 island. It now
 * runs in Oracle (no in-memory filtering, out of scope in the spec).
 */

data class MinPriorityParams(
    @field:Min(0) @field:Max(10) val min: Int,
)

@ApplicationScoped
class MinPriorityFilter : OrderFilter<MinPriorityParams> {
    override val key = "min-priority"
    override val paramType = MinPriorityParams::class

    override fun toSql(params: MinPriorityParams, ctx: QueryContext, ns: String) = SqlFragment(
        sql = "o.priority >= :${ns}_min",
        binds = mapOf("${ns}_min" to params.min),
    )
}
