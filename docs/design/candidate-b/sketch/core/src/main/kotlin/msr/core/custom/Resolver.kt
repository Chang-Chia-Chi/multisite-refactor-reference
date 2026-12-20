package msr.core.custom

import io.quarkus.runtime.Startup
import jakarta.enterprise.inject.Instance
import jakarta.inject.Singleton

/**
 * The single entry point between the outside (HTTP requests, jobs) and customization.
 *
 * Built once at startup: collects every OrderFilter, PolicyFactory and OrderQuery bean through CDI
 * Instance (no registration lists), reads `site-profiles.yaml` from the classpath, compiles every
 * declared site, logs one INFO line per site (full SQL at DEBUG), and fails startup with every problem
 * at once if anything is wrong. A thin CDI shell over the pure [CompiledProfiles.compile].
 *
 * Core flows never inject this; they receive a [SiteWork]. Only entry points and support endpoints do.
 */
@Startup
@Singleton
class Resolver(
    filters: Instance<OrderFilter<*>>,
    factories: Instance<PolicyFactory<*, *>>,
    queries: Instance<OrderQuery<*, *>>,
    private val time: TimeSource,
) {
    private val profiles: CompiledProfiles = TODO("not implemented")
    // CompiledProfiles.compile(classpathText("site-profiles.yaml"), filters.toList(), factories.toList(), queries.toList())
    //     .also { p -> p.summary().forEach(log::info); if (log.isDebugEnabled) p.sites.forEach { log.debug(p.explain(it).sqlText()) } }

    /**
     * Starts a unit of work: the only place a site id from outside becomes a [SiteWork].
     * Throws [UnknownSite] for an id not declared under `sites:`; never falls back to `default`.
     * Reads the clock once ([TimeSource]).
     */
    fun open(siteId: String): SiteWork = TODO("not implemented") // profiles.open(siteId, time)

    /**
     * What a declared site actually runs: every filter and policy with its params and the YAML path that
     * set it, and the composed SQL per module. Throws [UnknownSite]. Served at GET /sites/{id}/explain.
     */
    fun explain(siteId: String): EffectiveProfile = TODO("not implemented")

    /**
     * Declared site ids. For jobs that run every site, one unit of work each:
     *
     *     resolver.sites.forEach { id -> planning.run(resolver.open(id), input, capacity) }
     */
    val sites: Set<String> get() = TODO("not implemented")
}

class UnknownSite(siteId: String) :
    RuntimeException("site '$siteId' is not declared under sites: in site-profiles.yaml (no fallback to default)")
