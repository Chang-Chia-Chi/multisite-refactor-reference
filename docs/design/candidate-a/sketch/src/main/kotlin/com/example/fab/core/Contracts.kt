package com.example.fab.core

import java.time.LocalDateTime
import kotlin.reflect.KClass

/**
 * The site one unit of work runs for. Built once at the entry (HTTP request, scheduled job, one
 * iteration of a multi-site batch loop) and passed down as a parameter.
 *
 * Never stored in a ThreadLocal or other ambient state (legacy did; see legacy/common/Legacy.kt).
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
 * Production: DbTimeSource (reads SELECT SYSDATE FROM dual once per unit of work, ADR 0002).
 * Tests: support/FixedTimeSource. Nothing else calls now() except the flow entry.
 */
fun interface TimeSource {
    fun now(): LocalDateTime
}

/**
 * A named unit of behavior a site profile selects.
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
 * Invariants. Checked at startup for every filter a profile uses, and for every registered filter by
 * OrderFilterContractTest (same check function, core.profile.checkFragment):
 * - [sql] is the same string for the same params whatever QueryContext holds (hard rule 7). The Resolver
 *   composes the text once at startup and refuses to run a query whose text changed.
 * - every bind name starts with "<ns>_" and appears in [sql]: ":name" for [binds], "<name>" for [listBinds].
 * - [binds] never holds a Collection. [listBinds] values are non-empty and at most 1000 long
 *   (the params class carries @NotEmpty and @Size(max = 1000)).
 */
data class SqlFragment(
    val sql: String,
    val binds: Map<String, Any?> = emptyMap(),
    val listBinds: Map<String, Collection<Any>> = emptyMap(),
)

/**
 * A named condition on the order table, which is always alias `o`.
 *
 * Rules (hard rules 4 to 7 plus CORE 4 and 5):
 * - no leading AND; the Resolver adds " AND (" + sql + ")".
 * - another table only through EXISTS (SELECT 1 FROM x WHERE x.col = o.col AND ...); never a JOIN,
 *   so any combination of filters keeps one row per order.
 * - every value that comes from params or ctx is a bind. Constants of the filter's own logic are
 *   written as IS NULL / IS NOT NULL where possible, so no literal ever looks like a config value.
 * - no SYSDATE or SYSTIMESTAMP: derive from ctx.now. A DATE column compares with CAST(:x AS DATE).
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
 * Config-time side of a policy. The Resolver calls [bind] once per site at startup and caches the
 * result per (site, [policyType]); callers then get a [T] with no params and no casts.
 *
 * [point] is the key under `policies` in the profile. Every factory of one point declares the same
 * [point] and [policyType]: use the POINT constant on the policy interface, never a new string.
 * Factories and bound policies are stateless and thread-safe.
 * Each policy interface lives in core next to its default factory, and the profile's `default` layer
 * names that default (no code-level fallback: one source of truth for "the default").
 */
interface PolicyFactory<P : Any, T : Any> : Variant<P> {
    val point: String
    val policyType: KClass<T>
    fun bind(params: P): T
}

/**
 * A module's fixed order query, its request input [I] and its row type [R].
 *
 * - [baseSql]: SELECT ... FROM orders o WHERE o.site = :site [AND module conditions]. Ends inside its
 *   WHERE clause: no GROUP BY, ORDER BY, FETCH or FOR UPDATE (those go in [tailSql]). Checked at startup.
 * - request-specific conditions are ":name" placeholders in [baseSql] (or [tailSql]) and their values
 *   come from [binds]. A name may not be "site" and may not start with "f<digit>_" (the filter
 *   namespace); checked at startup. [binds] must return exactly the placeholder names; checked on
 *   every call, so a typo fails the first test that runs the module.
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
    /** policy point to entry */
    val policies: Map<String, EffectiveEntry>,
    /** module to the composed SQL text, fixed for this site */
    val sql: Map<String, String>,
)

/** [source] is "default" or "sites.<id>": the layer whose entry won. [params] is canonical JSON. */
data class EffectiveEntry(val use: String, val params: String, val source: String)
