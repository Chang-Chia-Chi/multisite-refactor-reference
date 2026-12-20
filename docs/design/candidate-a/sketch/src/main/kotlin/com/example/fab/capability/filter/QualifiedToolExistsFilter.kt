package com.example.fab.capability.filter

import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.enterprise.context.ApplicationScoped

/*
 * Example of: ANOTHER TABLE through EXISTS, and a variant with NoParams.
 * Legacy D4: B and C wrote `JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id
 * AND q.revoked_at IS NULL`. An order whose product has two qualified tools came back twice and was
 * allocated twice. EXISTS returns it once; the shadow test classifies that as JOIN_DUPLICATES_REMOVED.
 * "Active" is `revoked_at IS NULL`, so there is no literal for anyone to mistake for a config value.
 */

@ApplicationScoped
class QualifiedToolExistsFilter : OrderFilter<NoParams> {
    override val key = "qualified-tool-exists"
    override val paramType = NoParams::class

    override fun toSql(params: NoParams, ctx: QueryContext, ns: String) = SqlFragment(
        sql = "EXISTS (SELECT 1 FROM tool_quals q" +
            " WHERE q.product = o.product AND q.line_id = o.line_id AND q.revoked_at IS NULL)",
    )
}
