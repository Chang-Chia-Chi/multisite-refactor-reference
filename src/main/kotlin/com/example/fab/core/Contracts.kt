package com.example.fab.core

import java.time.LocalDateTime
import kotlin.reflect.KClass

/**
 * The site one unit of work runs for. Built once at the entry (HTTP request, scheduled job, one
 * iteration of a multi-site batch loop) and passed down as a parameter.
 *
 * Never stored in a ThreadLocal or other ambient state (legacy did: docs/migration/planning.md D7).
 * Business code may use [siteId] as a value (bind `o.site = :site`, stamp an audit column) but never
 * branches on it. Only [Resolver] reads it to pick behavior. Enforced: ArchitectureTest.noSiteLiterals.
 */
data class SiteContext(val siteId: String)

/**
 * Time for one unit of work. [now] is wall-clock time in the business time zone, the zone the DATE
 * columns are stored in (what legacy SQL got from SYSDATE).
 *
 * Create it once at the entry from [TimeSource] and reuse it for every query in the unit of work.
 * Never an Instant: the JDBC driver would convert it with the JVM zone, and pods run in UTC.
 */
data class QueryContext(val now: LocalDateTime)

/**
 * Production: entry.DbTimeSource (SELECT SYSDATE FROM dual, once per unit of work; docs/adr/0006).
 * Tests: support.FixedTimeSource. core and capability never read a clock (ArchitectureTest.noAmbientClock).
 */
fun interface TimeSource {
    fun now(): LocalDateTime
}

/**
 * A named unit of behavior a site profile selects with `use:`.
 *
 * [key] names the capability ("status-in"), never a site (hard rule 9). Params are a Kotlin data class
 * with Bean Validation annotations on `@field:` targets; the profile's `params` block is deserialized
 * into [paramType] strictly (unknown field, wrong type, missing value: startup fails).
 * A variant without params uses [NoParams]; config that gives it a non-empty `params` fails startup.
 */
interface Variant<P : Any> {
    val key: String
    val paramType: KClass<P>
}

/** Param type of a variant that takes no params. The compiler supplies it; it is never deserialized. */
object NoParams

/**
 * One boolean SQL expression that the Resolver ANDs onto a module's base query.
 *
 * Checked at startup for every filter a profile uses (core.profile.checkFragment):
 * - every bind name starts with "<ns>_" and appears in [sql]: ":name" for [binds], "<name>" for [listBinds];
 * - [binds] never holds a Collection; [listBinds] values are non-empty and at most 1000 long;
 * - [sql] holds no quote (a quoted literal is an unbound value), no database clock, no JOIN keyword.
 * Not checkable at startup, so tested: [sql] is the same string for the same params whatever the
 * QueryContext holds (hard rule 7; OrderFilterContractTest.sqlTextIsStable).
 */
data class SqlFragment(
    val sql: String,
    val binds: Map<String, Any?> = emptyMap(),
    val listBinds: Map<String, Collection<Any>> = emptyMap(),
)

/**
 * A named condition on the order table, which is always alias `o`.
 *
 * - no leading AND; the Resolver adds " AND (" + sql + ")".
 * - another table only through EXISTS (SELECT 1 FROM x WHERE x.col = o.col AND ...); never a JOIN,
 *   so any combination of filters keeps one row per order.
 * - every value is a bind, including constant flags such as 'Y'. No quote may appear in [SqlFragment.sql].
 * - time: derive from ctx.now and bind. A DATE column compares with CAST(:x AS DATE).
 * - no "<identifier>" except list binds (JDBI template syntax).
 * - input comes from params and ctx only. Request input (a line, a search field) belongs in the
 *   module's base query, see [OrderQuerySpec].
 *
 * Register with @ApplicationScoped; the Resolver collects all filters through CDI.
 * To add one: copy the nearest example in capability/filter and add a FilterCase in
 * contract/OrderFilterContractTest.kt (everyFilterHasACase fails until you do).
 */
interface OrderFilter<P : Any> : Variant<P> {
    fun toSql(params: P, ctx: QueryContext, ns: String): SqlFragment
}

/**
 * A variation point: one narrow decision inside a step. Declare it as the companion object of the
 * runtime policy interface, so the interface name is the handle callers use:
 *
 *     fun interface SequenceRule {
 *         fun comparator(): Comparator<PlanningOrder>
 *         companion object : PolicyPoint<SequenceRule>("sequence-rule", SequenceRule::class)
 *     }
 *     val rule = resolver.policy(site, SequenceRule)
 *
 * [name] is the key under `policies:` in the site profile, written once, here. Point and type are
 * one-to-one by construction; startup still rejects two points sharing a name or a type.
 */
abstract class PolicyPoint<T : Any>(val name: String, val type: KClass<T>) {
    override fun toString() = name
}

/**
 * Config-time side of a policy. The Resolver calls [bind] once per site at startup and caches the
 * result per (site, [point]); callers get a `T` with no params and no casts.
 *
 * Core ships a default factory for every point, next to the point (PolicyContractTest fails a point
 * without one). Which factory a site uses, default included, is named in the profile only.
 * Factories and bound policies are stateless and thread-safe.
 */
interface PolicyFactory<P : Any, T : Any> : Variant<P> {
    val point: PolicyPoint<T>
    fun bind(params: P): T
}

/**
 * A module's fixed order query, its request input [I] and its row type [R].
 *
 * - [baseSql]: SELECT ... FROM orders o WHERE o.site = :site [AND module conditions]. Ends inside its
 *   WHERE clause: no GROUP BY, ORDER BY, FETCH or FOR UPDATE (those go in [tailSql]). Checked at startup.
 * - request-specific conditions are ":name" placeholders in [baseSql] or [tailSql]; [binds] returns
 *   their values. A name may not be "site" or start with "f<digit>_" (the filter namespace); checked at
 *   startup. JDBI rejects a placeholder without a value and a value without a placeholder.
 * - [rowType]: a data class with one constructor whose parameter names match the selected columns
 *   (order_no matches orderNo). Mapped with JDBI's ConstructorMapper.
 *
 * Register with @ApplicationScoped. Run it only through [Resolver.select]; there is no other way to
 * get the site's filters, so there is no second way to compose them.
 */
interface OrderQuerySpec<I : Any, R : Any> {
    val module: String
    val baseSql: String
    val tailSql: String
    val rowType: KClass<R>
    fun binds(input: I): Map<String, Any?>
}

/** What [Resolver.explain] returns: one site's merged profile, where each entry came from, and its SQL. */
data class EffectiveProfile(
    val siteId: String,
    /** module to entries, in SQL order */
    val orderFilters: Map<String, List<EffectiveEntry>>,
    /** policy point name to entry */
    val policies: Map<String, EffectiveEntry>,
    /** module to the composed SQL text, fixed for this site */
    val sql: Map<String, String>,
)

/** [source] is "default" or "sites.<id>": the layer whose entry won. [params] is canonical JSON. */
data class EffectiveEntry(val use: String, val params: String, val source: String) {
    override fun toString() = "$use $params from $source"
}
