package com.example.fab.shadow

import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import com.example.fab.core.planning.PlanRequest
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.legacy.common.LegacyOrderRow
import com.example.fab.legacy.common.LegacySite
import org.jdbi.v3.core.Jdbi

/**
 * O8 for planning: run a legacy site's query and the new composed query on the same rows and explain
 * every difference, or report it.
 *
 * [resolver] is a parameter so the mutation check can pass a resolver compiled from a mutated profile.
 * In a real migration the same class runs against a copy of production data: point the datasource at
 * it and pass the real line; nothing here depends on the fixture.
 */
class ShadowComparison(private val jdbi: Jdbi, private val spec: PlanningOrderQuery) {

    fun run(
        resolver: Resolver,
        site: SiteContext,
        ctx: QueryContext,
        request: PlanRequest,
        legacy: (line: String) -> List<LegacyOrderRow>,
        allowed: Set<ExpectedDifference>,
    ): ShadowReport {
        // 1. Legacy, with its own ambient site, bracketed by two `SELECT SYSDATE FROM dual` reads.
        //    Retry up to 3 times until both reads are equal, so legacyNow is exactly the SYSDATE the
        //    legacy statement saw (DATE has one-second precision). Fail if they never agree.
        //      LegacySite.set(site.siteId); try { rows = legacy(request.line) } finally { LegacySite.clear() }
        // 2. New, at ctx.now and again at legacyNow (the TIME_READ_ONCE counterfactual):
        //      newRows = resolver.select(site, ctx, spec, request)
        //      atLegacyNow = resolver.select(site, QueryContext(legacyNow), spec, request)
        // 3. Multiset diff by id: counts per id on both sides; ids with equal counts are matched.
        //    Any id with newCount > 1 goes straight to unexplained (EXISTS-only filters can never
        //    duplicate; a duplicate means a JOIN crept back in).
        // 4. Probe: deletedIds = SELECT id FROM orders WHERE id IN (<diff ids>) AND deleted_at IS NOT NULL
        // 5. Attribute each diff to the FIRST entry of ExpectedDifference.entries (declaration order)
        //    that is in [allowed] and explains it; none -> unexplained.
        TODO("not implemented")
    }
}

data class ShadowReport(
    val siteId: String,
    val matchedIds: Int,
    val explained: Map<ExpectedDifference, List<Long>>,
    val unexplained: List<IdDiff>,
) {
    /** Human-readable table for the migration engineer, printed by the test on every run. */
    fun render(): String = TODO("not implemented")
}
