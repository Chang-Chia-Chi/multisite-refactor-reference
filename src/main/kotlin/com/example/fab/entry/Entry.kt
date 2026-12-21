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

@ApplicationScoped
class PlanningEntry(private val time: TimeSource, private val flow: PlanningFlow) {
    fun plan(siteId: String, request: PlanRequest): AllocationPlan {
        val site = SiteContext(siteId)
        val ctx = QueryContext(time.now())
        return flow.run(site, ctx, request)
    }
}

@Singleton
@DefaultBean
class DbTimeSource(private val jdbi: Jdbi) : TimeSource {
    override fun now(): LocalDateTime = jdbi.withHandle<LocalDateTime, Exception> { h ->
        h.createQuery("SELECT SYSDATE FROM dual").mapTo(LocalDateTime::class.java).one()
    }
}
