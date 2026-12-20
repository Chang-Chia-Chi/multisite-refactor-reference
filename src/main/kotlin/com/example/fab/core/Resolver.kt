package com.example.fab.core

import com.example.fab.core.profile.CompiledSite
import org.jdbi.v3.core.Jdbi
import org.jdbi.v3.core.mapper.reflect.ConstructorMapper

/**
 * The single entry point between core code and customization (CORE 9; docs/adr/0002).
 *
 * Module code calls two methods and nothing else:
 *   resolver.select(site, ctx, spec, input)   the module's order query with the site's filters, run in Oracle
 *   resolver.policy(site, SequenceRule)        the site's bound policy for a variation point
 * Support calls explain(siteId).
 *
 * Built once at startup by Beans.resolver from site-config/site-profiles.yaml and the CDI-registered
 * variants and module specs. Any config error stops startup with a ProfileException that lists every
 * error with its config path. Immutable after construction; safe to share across threads.
 *
 * A site id not declared under `sites` throws [UnknownSiteException]. There is no fallback to `default`.
 *
 * Deviation from the spec sketch: the spec's `orderFilters(site, module, ctx): List<SqlFragment>` is
 * replaced by [select], and `policy(site, KClass)` by `policy(site, PolicyPoint)` (docs/adr/0003).
 *
 * The internal constructor is for tests (probe resolvers built from a ProfileDocument). Production code
 * cannot reach it: its parameter type lives in core.profile (ArchitectureTest.profileInternalsStayInsideCore).
 */
class Resolver internal constructor(
    private val sites: Map<String, CompiledSite>,
    private val jdbi: Jdbi,
) {

    /**
     * Runs [spec]'s base query AND the site's filters for that module, in profile order, plus the tail.
     * The SQL text was composed at startup; here only the values are bound: `:site`, the request binds
     * from [OrderQuerySpec.binds], and every filter's scalar and list binds for [ctx].
     *
     * ponytail: returns a List; add a streaming variant when a module cannot hold its candidates in memory.
     */
    fun <I : Any, R : Any> select(site: SiteContext, ctx: QueryContext, spec: OrderQuerySpec<I, R>, input: I): List<R> {
        val q = compiled(site).queries[spec.module]
            ?: throw IllegalArgumentException("no OrderQuerySpec registered for module '${spec.module}'")
        val fragments = q.filters.map { it.fragment(ctx) }
        return jdbi.withHandle<List<R>, Exception> { h ->
            val query = h.createQuery(q.sql).bind("site", site.siteId).bindMap(spec.binds(input))
            fragments.forEach { f ->
                query.bindMap(f.binds)
                f.listBinds.forEach { (name, values) -> query.bindList(name, values.toList()) }
            }
            query.map(ConstructorMapper.of(spec.rowType.java)).list()
        }
    }

    /** The bound policy of [point] for this site. Bound at startup, so the only failure here is an unknown site. */
    fun <T : Any> policy(site: SiteContext, point: PolicyPoint<T>): T =
        point.type.java.cast(
            compiled(site).policies[point.name]
                ?: throw IllegalArgumentException("no PolicyFactory registers point '${point.name}'"),
        )

    /** Final filters and policies of a site, the layer each came from, and the composed SQL per module. */
    fun explain(siteId: String): EffectiveProfile = compiled(SiteContext(siteId)).explain

    private fun compiled(site: SiteContext): CompiledSite =
        sites[site.siteId] ?: throw UnknownSiteException(site.siteId, sites.keys)
}

class UnknownSiteException(siteId: String, declared: Set<String>) : IllegalArgumentException(
    "site '$siteId' is not declared under `sites` in site-config/site-profiles.yaml (declared: $declared)",
)
