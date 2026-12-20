package com.example.fab.capability.filter

import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

/*
 * Example of: a LIST parameter (JDBI bindList, "<ns_name>" syntax).
 * Siblings: DueWithinDaysFilter (time on a DATE column), MinPriorityFilter (scalar bind),
 * QualifiedToolExistsFilter (another table via EXISTS, NoParams). Copy the closest one.
 * Legacy D3: `o.status IN ('RELEASED','WIP')` in A and B, plus 'REWORK' in C.
 */

data class StatusInParams(
    @field:NotEmpty @field:Size(max = 1000) val statuses: List<@NotBlank String>,
)

@ApplicationScoped
class StatusInFilter : OrderFilter<StatusInParams> {
    override val key = "status-in"
    override val paramType = StatusInParams::class

    override fun toSql(params: StatusInParams, ctx: QueryContext, ns: String) = SqlFragment(
        sql = "o.status IN (<${ns}_statuses>)",
        listBinds = mapOf("${ns}_statuses" to params.statuses),
    )
}
