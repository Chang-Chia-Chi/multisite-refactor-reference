package msr.core.custom

import jakarta.inject.Singleton
import org.jdbi.v3.core.Jdbi
import org.jdbi.v3.core.result.RowView

/**
 * A module's fixed order query. Register one per module as a `@Singleton` bean; Resolver collects them
 * through `Instance<OrderQuery<*, *>>` (no list to keep). The module name is written once, here; config
 * refers to it under `orderFilters.<module>`. Flows inject the concrete class, so they hold a typed
 * handle and never write the module name.
 *
 * In:  the module's request input, what the caller asks for in this run (planning: the area).
 *      Conditions on it live in [baseSql], never in a filter (filters take config and QueryContext only).
 * Row: one mapped result row.
 *
 * Startup checks [baseSql]: contains `o.site = :site`; ends inside its WHERE (no GROUP BY, ORDER BY,
 * FETCH, FOR UPDATE: those go in [tailSql]); uses no bind name reserved for filters (`f<digit>_...`).
 */
abstract class OrderQuery<In : Any, Row : Any>(
    val module: String,
    val baseSql: String,
    val tailSql: String = "",
) {
    /**
     * Values for the request placeholders of [baseSql], written next to the SQL that names them.
     * JDBI rejects a missing or an unused name when the query runs, and the profile matrix runs every
     * site's query once in CI, so a mismatch cannot reach production.
     */
    abstract fun inputBinds(input: In): Map<String, Any>

    abstract fun map(row: RowView): Row
}

/**
 * The only way to run a module's order query (ArchUnit: nothing outside msr.core.custom and msr.app
 * touches Jdbi or Handle, so there is no side door that skips the filters).
 *
 * One call, nothing to coordinate, nothing to forget: the site and `now` come from [SiteWork], the
 * filters and their binds were composed at startup, the request binds come from the query itself.
 */
@Singleton
class Orders(private val jdbi: Jdbi) {

    fun <In : Any, Row : Any> select(work: SiteWork, query: OrderQuery<In, Row>, input: In): List<Row> =
        TODO("not implemented")
    // val q = work.profile.queries.getValue(query.module)   // base + " AND (f0)" + " AND (f1)" ... + " " + tail
    // jdbi.withHandle<List<Row>, Exception> { h ->
    //     h.createQuery(q.sql)
    //         .bind("site", work.site.siteId)                  // the composer binds :site, always
    //         .also { q.bindFilters(it, work.ctx) }            // Fixed -> bind, FixedList -> bindList,
    //                                                          // FromContext -> bind(f(work.ctx))
    //         .bindMap(query.inputBinds(input))
    //         .map(RowViewMapper { query.map(it) })
    //         .list()
    // }
    // Inside a @Transactional flow, Agroal hands JDBI the transaction's connection, so a select and a
    // later write in the same unit share one transaction.
}
