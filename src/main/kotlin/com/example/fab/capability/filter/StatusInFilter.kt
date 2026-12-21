package com.example.fab.capability.filter

import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped
import jakarta.validation.constraints.NotEmpty
import jakarta.validation.constraints.Size

data class StatusInParams(
    @field:NotEmpty @field:Size(max = 1000) val statuses: List<String>,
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
