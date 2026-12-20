package com.example.fab.entry

import com.example.fab.core.QueryContext
import com.example.fab.core.SiteContext
import com.example.fab.core.TimeSource
import com.example.fab.core.planning.AllocationPlan
import com.example.fab.core.planning.PlanRequest
import com.example.fab.core.planning.PlanningFlow
import io.quarkus.arc.DefaultBean
import jakarta.enterprise.context.ApplicationScoped
import jakarta.inject.Singleton
import org.jdbi.v3.core.Jdbi
import java.time.LocalDateTime

/*
 * Entry points: where a unit of work starts. Outside core and capability on purpose: this is the one
 * place that resolves the site id and reads the time, once each (CORE 2, CORE 4). An HTTP resource or
 * a scheduled job looks like PlanningEntry. A job that loops over sites builds a new SiteContext and
 * QueryContext per iteration.
 */

@ApplicationScoped
class PlanningEntry(private val time: TimeSource, private val flow: PlanningFlow) {
    fun plan(siteId: String, request: PlanRequest): AllocationPlan {
        val site = SiteContext(siteId)          // resolved once, passed down
        val ctx = QueryContext(time.now())      // read once, reused by every query of this unit of work
        return flow.run(site, ctx, request)
    }
}

/**
 * Production TimeSource (docs/adr/0006, the spec's preferred default): database time, read once per
 * unit of work. Keeps legacy SYSDATE semantics and has no app/DB clock skew. A DATE carries no zone,
 * so no JVM-zone conversion happens on the way in.
 * Tests replace it with support.FixedTimeSource (this bean is @DefaultBean, so any other TimeSource wins).
 */
@Singleton
@DefaultBean
class DbTimeSource(private val jdbi: Jdbi) : TimeSource {
    override fun now(): LocalDateTime = jdbi.withHandle<LocalDateTime, Exception> { h ->
        h.createQuery("SELECT SYSDATE FROM dual").mapTo(LocalDateTime::class.java).one()
    }
}
