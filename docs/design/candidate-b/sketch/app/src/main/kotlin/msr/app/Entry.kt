package msr.app

import jakarta.enterprise.inject.Produces
import jakarta.inject.Singleton
import jakarta.ws.rs.GET
import jakarta.ws.rs.POST
import jakarta.ws.rs.Path
import jakarta.ws.rs.PathParam
import jakarta.ws.rs.core.Response
import msr.core.custom.EffectiveProfile
import msr.core.custom.Resolver
import msr.core.custom.UnknownSite
import msr.core.planning.Plan
import msr.core.planning.PlanningFlow
import msr.core.planning.PlanningInput
import org.jboss.resteasy.reactive.server.ServerExceptionMapper
import org.jdbi.v3.core.Jdbi
import javax.sql.DataSource

/** One Jdbi over the Agroal datasource. Core's Orders and DbTimeSource inject it. */
@Singleton
class JdbiProducer {
    @Produces
    @Singleton
    fun jdbi(ds: DataSource): Jdbi = Jdbi.create(ds)
}

/**
 * Entry point. The site id enters here, once, from the path, and travels down as a SiteWork.
 * This is the only kind of class that calls resolver.open.
 */
@Path("/sites/{siteId}")
class SiteResource(private val resolver: Resolver, private val planning: PlanningFlow) {

    @POST
    @Path("/planning/runs")
    fun plan(@PathParam("siteId") siteId: String, req: PlanRequest): Plan =
        planning.run(resolver.open(siteId), PlanningInput(req.area), req.capacity)

    /** Support: effective config with the source of each value, and the composed SQL per module. */
    @GET
    @Path("/explain")
    fun explain(@PathParam("siteId") siteId: String): EffectiveProfile = resolver.explain(siteId)

    /** A typo in the URL is a 404, never a run with default config. */
    @ServerExceptionMapper
    fun unknownSite(e: UnknownSite): Response = Response.status(404).entity(e.message).build()
}

data class PlanRequest(val area: String, val capacity: Int)
