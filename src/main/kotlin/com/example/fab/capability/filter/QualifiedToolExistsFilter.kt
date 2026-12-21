package com.example.fab.capability.filter

import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped

@ApplicationScoped
class QualifiedToolExistsFilter : OrderFilter<NoParams> {
    override val key = "qualified-tool-exists"
    override val paramType = NoParams::class

    override fun toSql(params: NoParams, ctx: QueryContext, ns: String) = SqlFragment(
        sql = "EXISTS (SELECT 1 FROM tool_quals q" +
            " WHERE q.product = o.product AND q.line_id = o.line_id AND q.active = :${ns}_active)",
        binds = mapOf("${ns}_active" to "Y"),
    )
}
