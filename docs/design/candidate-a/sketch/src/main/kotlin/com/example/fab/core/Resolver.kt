package com.example.fab.core

import com.example.fab.core.profile.CompiledSite
import org.jdbi.v3.core.Jdbi
import kotlin.reflect.KClass

/**
 * The single entry point between core code and customization (CORE 9).
 *
 * Module code calls two methods and nothing else:
 *   resolver.select(site, ctx, spec, input)    the module's order query with the site's filters, run in Oracle
 *   resolver.policy(site, SequenceRule::class)  the site's bound policy for a variation point
 * Support calls explain(siteId).
 *
 * Built once at startup by Beans.resolver from site-config/site-profiles.yaml and the CDI-registered
 * variants and module specs. Any config error stops startup with a ProfileException that lists every
 * error with its config path (`sites.C.orderFilters.planning[0] (status-in): statuses: size must be ...`).
 * Immutable after construction; safe to share across threads.
 *
 * A site id not declared under `sites` throws [UnknownSiteException]. There is no fallback to `default`.
 *
 * Deviation from the spec sketch: the spec's `orderFilters(site, module, ctx): List<SqlFragment>` is
 * replaced by [select]. Returning fragments made every module DAO compose, merge binds and bind in the
 * right order (three calls for one job, and a second way to build SQL). See rationale.md, D1.
 *
 * The internal constructor is for tests (probe and mutant resolvers built from a ProfileDocument).
 * Production code cannot reach it: its parameter type lives in core.profile (ArchitectureTest rule 2).
 */
class Resolver internal constructor(
    private val sites: Map<String, CompiledSite>,
    private val jdbi: Jdbi,
) {

    /**
     * Runs [spec]'s base query AND the site's filters for that module, in profile order, plus the tail.
     * Binds `:site`, the request binds from [OrderQuerySpec.binds], every filter's scalar and list binds.
     *
     * ponytail: returns a List; add a streaming variant when a module cannot hold its candidates in memory.
     */
    fun <I : Any, R : Any> select(site: SiteContext, ctx: QueryContext, spec: OrderQuerySpec<I, R>, input: I): List<R> {
        // val q = compiled(site).queries[spec.module]
        //     ?: throw IllegalArgumentException("no OrderQuerySpec registered for module '${spec.module}'")
        // val fragments = q.filters.map { it.fragment(ctx) }
        // val text = composeSql(spec, fragments)
        // check(text == q.sql) {                     // hard rule 7 at runtime; also catches a spec instance
        //     "SQL for ${site.siteId}/${spec.module} differs from the text composed at startup" }  // that is not the registered one
        // val request = spec.binds(input)
        // check(request.keys == q.requestBindNames) { "binds() returned ${request.keys}, SQL has ${q.requestBindNames}" }
        // return jdbi.withHandle<List<R>, Exception> { h ->
        //     val query = h.createQuery(text).bind("site", site.siteId).bindMap(request)
        //     fragments.forEach { f ->
        //         query.bindMap(f.binds)
        //         f.listBinds.forEach { (name, values) -> query.bindList(name, values.toList()) }
        //     }
        //     query.map(ConstructorMapper.of(spec.rowType.java)).list()
        // }
        TODO("not implemented")
    }

    /** The bound policy of [point] (the policy interface) for this site. Bound at startup, so no failure here but an unknown site. */
    fun <T : Any> policy(site: SiteContext, point: KClass<T>): T {
        // point.cast(compiled(site).policies[point]
        //     ?: throw IllegalArgumentException("no PolicyFactory registers policy type ${point.qualifiedName}"))
        TODO("not implemented")
    }

    /** Final filters and policies of a site, the layer each came from, and the composed SQL per module. */
    fun explain(siteId: String): EffectiveProfile {
        // compiled(SiteContext(siteId)).explain
        TODO("not implemented")
    }

    private fun compiled(site: SiteContext): CompiledSite =
        sites[site.siteId] ?: throw UnknownSiteException(site.siteId, sites.keys)
}

class UnknownSiteException(siteId: String, declared: Set<String>) : IllegalArgumentException(
    "site '$siteId' is not declared under `sites` in site-config/site-profiles.yaml (declared: $declared)",
)
