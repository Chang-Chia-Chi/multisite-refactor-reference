package com.example.fab.core

import com.example.fab.core.profile.Registry
import com.example.fab.core.profile.compile
import com.example.fab.core.profile.loadProfileDocument
import io.agroal.api.AgroalDataSource
import io.quarkus.runtime.Startup
import jakarta.enterprise.context.ApplicationScoped
import jakarta.enterprise.inject.Instance
import jakarta.enterprise.inject.Produces
import jakarta.inject.Singleton
import jakarta.validation.Validator
import org.jboss.logging.Logger
import org.jdbi.v3.core.Jdbi

/**
 * CDI wiring for core. The only place that collects variants from CDI (CORE 9 registration: no manual
 * registration lists anywhere).
 */
@ApplicationScoped
class Beans {

    @Produces
    @Singleton
    fun jdbi(ds: AgroalDataSource): Jdbi = Jdbi.create(ds)

    /**
     * Startup (fail fast): load the profile, index the CDI-registered variants and specs, compile.
     * compile() throws ProfileException listing every error; the service does not start.
     * Logs one INFO line per site and the full SQL per site and module at DEBUG.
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
        val sites = compile(loadProfileDocument(), Registry(filters.toList(), factories.toList(), specs.toList()), validator)
        sites.values.forEach { s ->
            log.info(s.summaryLine())
            s.explain.sql.forEach { (module, sql) -> log.debugf("site=%s module=%s sql=%s", s.siteId, module, sql) }
        }
        return Resolver(sites, jdbi)
    }

    private companion object {
        val log: Logger = Logger.getLogger(Beans::class.java)
    }
}
