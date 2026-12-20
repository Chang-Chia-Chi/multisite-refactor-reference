package com.example.fab.core

import io.agroal.api.AgroalDataSource
import io.quarkus.arc.DefaultBean
import io.quarkus.runtime.Startup
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Instance
import jakarta.enterprise.inject.Produces
import jakarta.inject.Singleton
import jakarta.validation.Validator
import org.jdbi.v3.core.Jdbi
import java.time.LocalDateTime

/**
 * CDI wiring for core. The only place that touches CDI collections of variants (CORE 9 registration:
 * no manual registration lists anywhere).
 */
@ApplicationScoped
class Beans {

    /** JDBI over the Agroal datasource. No quarkiverse extension: five lines do it. */
    @Produces
    @Singleton
    fun jdbi(ds: AgroalDataSource): Jdbi = TODO("Jdbi.create(ds)")

    /**
     * Startup (fail fast): load the profile, index the CDI-registered variants and specs, compile.
     * compile() throws ProfileException listing every error; the service does not start.
     * Logs one INFO line per site ("site=A planning=[status-in(default) due-within-days(sites.A) ...]
     * sequence-rule=fifo(default)") and the full SQL per site and module at DEBUG.
     *
     * RISK (first build step proves it): Kotlin `Instance<OrderFilter<*>>` must reach ArC as
     * `Instance<OrderFilter<?>>`. If ArC does not resolve wildcard-typed lookups, fall back to
     * `@All List<OrderFilter<*>>` (io.quarkus.arc.All), same semantics.
     */
    @Produces
    @Singleton
    @Startup
    fun resolver(
        filters: Instance<OrderFilter<*>>,
        factories: Instance<PolicyFactory<*, *>>,
        specs: Instance<OrderQuerySpec<*, *>>,
        validator: Validator,
        jdbi: Jdbi,
    ): Resolver {
        // val registry = Registry(filters.toList(), factories.toList(), specs.toList())
        // val sites = compile(loadProfileDocument(), registry, validator)
        // sites.values.forEach { log.info(it.summaryLine()); log.debug(it.explain.sql.toString()) }
        // return Resolver(sites, jdbi)
        TODO("not implemented")
    }
}

/**
 * Production TimeSource (ADR 0002, the spec's preferred default): database time, read once per unit of
 * work. Keeps legacy SYSDATE semantics and has no app/DB clock skew.
 * Tests replace it with support/FixedTimeSource (this bean is @DefaultBean, so any other TimeSource wins).
 */
@Singleton
@DefaultBean
class DbTimeSource(private val jdbi: Jdbi) : TimeSource {
    // SELECT SYSDATE FROM dual, read with rs.getObject(1, LocalDateTime::class.java).
    // A DATE carries no zone, so no JVM-zone conversion happens on the way in.
    override fun now(): LocalDateTime = TODO("not implemented")
}
