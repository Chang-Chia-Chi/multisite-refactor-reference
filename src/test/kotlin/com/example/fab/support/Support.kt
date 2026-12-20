package com.example.fab.support

import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.QueryContext
import com.example.fab.core.Resolver
import com.example.fab.core.SiteContext
import com.example.fab.core.TimeSource
import com.example.fab.core.profile.FilterUse
import com.example.fab.core.profile.Layer
import com.example.fab.core.profile.ProfileDocument
import com.example.fab.core.profile.Registry
import com.example.fab.core.profile.compile
import com.example.fab.core.profile.jsonMapper
import jakarta.inject.Singleton
import jakarta.validation.Validator
import org.jdbi.v3.core.Jdbi
import java.time.LocalDateTime

/** The fixed time of db/fixture.sql. */
val FIXED_NOW: LocalDateTime = LocalDateTime.of(2030, 1, 15, 8, 0, 0)

/** The TimeSource bean in every Quarkus test: entry.DbTimeSource is @DefaultBean, so this one wins. */
@Singleton
class FixedTimeSource : TimeSource {
    override fun now(): LocalDateTime = FIXED_NOW
}

data class ProbeRow(val id: Long)

/** A module query that exists only in tests: every row of one line of the probe site T. */
object ProbeQuery : OrderQuerySpec<String, ProbeRow> {
    override val module = "probe"
    override val baseSql = "SELECT o.id FROM orders o WHERE o.site = :site AND o.line_id = :line"
    override val tailSql = "ORDER BY o.id"
    override val rowType = ProbeRow::class
    override fun binds(input: String) = mapOf("line" to input)
}

/**
 * Runs ONE filter through the production path (compile + Resolver.select) against Oracle: a one-site
 * profile `sites: { T: { orderFilters: { probe: [ { use: key, params } ] } } }`, compiled with the real
 * Validator, so the params are themselves validated. Returns the selected ids of line [line].
 */
fun probeSelect(filters: List<OrderFilter<*>>, validator: Validator, jdbi: Jdbi, key: String, params: Any, now: LocalDateTime, line: String = "LF"): List<Long> {
    val use = FilterUse(key, if (params === NoParams) null else jsonMapper.valueToTree(params))
    val doc = ProfileDocument(sites = mapOf("T" to Layer(orderFilters = mapOf("probe" to listOf(use)))))
    val resolver = Resolver(compile(doc, Registry(filters, emptyList(), listOf(ProbeQuery)), validator), jdbi)
    return resolver.select(SiteContext("T"), QueryContext(now), ProbeQuery, line).map { it.id }
}
