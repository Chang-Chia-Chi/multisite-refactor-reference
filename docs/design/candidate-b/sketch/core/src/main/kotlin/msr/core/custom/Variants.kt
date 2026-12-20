package msr.core.custom

import java.math.BigDecimal
import java.time.LocalDateTime
import kotlin.reflect.KClass

/**
 * Anything a site profile can name with `use:`. Exactly two kinds exist, so the interface is sealed:
 * [OrderFilter] and [PolicyFactory].
 *
 * key: names the capability, never a site (hard rule 9). Startup rejects a key whose dash-separated
 *      tokens include a declared site id, case-insensitive.
 * paramType: the params data class. Params check themselves in `init { require(...) }` (ADR 0003,
 *      "parse, don't validate"): an invalid params value cannot be constructed, from YAML or in a test.
 */
sealed interface Variant<P : Any> {
    val key: String
    val paramType: KClass<P>
}

/** Params of a variant that takes none. Config must omit `params` (or write `{}`); anything else fails startup. */
object NoParams

// ---------------------------------------------------------------------------------------------
// Order filters
// ---------------------------------------------------------------------------------------------

/**
 * A named SQL condition over the order table (alias `o`), ANDed onto a module's base query.
 *
 * [where] receives no QueryContext. Its text therefore cannot depend on the unit of work: the SQL of
 * every site and module is composed once at startup and never changes at runtime (hard rule 7 by
 * construction, ADR 0004). Values reach the SQL only through [FilterSql] (hard rule 5), which also
 * namespaces every bind name. Another table: `EXISTS (SELECT 1 FROM x WHERE x.order_id = o.id AND ...)`,
 * never a JOIN (hard rule 6; startup rejects the JOIN keyword).
 *
 * Copy from (msr.capability.filter): MinPriorityFilter (scalar), StatusInFilter (list),
 * DueWithinDaysFilter (time from QueryContext), HasLineInFamilyFilter (other table).
 * Write a `Legacy:` line in the KDoc naming the difference row it replaces (docs/migration/<module>.md).
 */
abstract class OrderFilter<P : Any>(
    final override val key: String,
    final override val paramType: KClass<P>,
) : Variant<P> {
    /** One boolean SQL expression, no leading AND. Called once per (site, module) at startup. */
    abstract fun where(params: P, sql: FilterSql): String
}

/**
 * The only way a filter gets a value into SQL. Each method records one bind and returns its placeholder,
 * already prefixed with this filter's namespace (`f0_`, `f1_` ... by position in the site's resolved list),
 * so two filters can never collide and nobody writes a prefix by hand.
 *
 * Value types are the ones Oracle binds without a zone conversion. There is deliberately no Instant and no
 * java.util.Date overload: the driver converts those with the JVM default zone.
 *
 * After [OrderFilter.where] returns, the compiler checks the text (pseudocode in ProfileCompiler):
 * every `:name` and `<name>` in it was produced here, none is unused, and it contains no `'` (a quoted
 * literal is an unbound value), no SYSDATE / SYSTIMESTAMP / CURRENT_DATE / CURRENT_TIMESTAMP, no JOIN.
 * ponytail: regex guard, not a SQL parser. A numeric literal (`o.priority >= 3`) still slips through;
 * review and the per-filter Oracle tests catch it. Add a parser only if that ever ships.
 */
class FilterSql internal constructor(private val ns: String) {
    fun value(name: String, v: String): String = TODO("not implemented") // ":${ns}_$name"
    fun value(name: String, v: Int): String = TODO("not implemented")
    fun value(name: String, v: Long): String = TODO("not implemented")
    fun value(name: String, v: BigDecimal): String = TODO("not implemented")

    /** Turns the commonest mistake (a list into a scalar bind) into a compile error with directions. */
    @Deprecated("A list is not a scalar bind: use inList(), JDBI expands it with bindList", level = DeprecationLevel.ERROR)
    fun value(name: String, v: Collection<*>): String = TODO("not implemented")

    /**
     * For `IN (...)`. Returns `<ns_name>` (JDBI list template). Rejects an empty list (JDBI cannot bind it)
     * and more than 1000 items (Oracle IN limit) at startup: one place for that rule instead of an
     * annotation on every list param.
     */
    fun inList(name: String, values: List<String>): String = TODO("not implemented")

    /**
     * A time computed from the unit of work on every call, compared with a DATE column.
     * Returns `CAST(:ns_name AS DATE)` so Oracle converts the bind, not the column, and the index is used.
     * The column type decides which of these two you call: check it first (spec CORE 4).
     */
    fun dateFrom(name: String, f: (QueryContext) -> LocalDateTime): String = TODO("not implemented")

    /** Same for a TIMESTAMP column, compared directly. Returns `:ns_name`. */
    fun timestampFrom(name: String, f: (QueryContext) -> LocalDateTime): String = TODO("not implemented")

    internal fun slots(): List<BindSlot> = TODO("not implemented")
}

// ---------------------------------------------------------------------------------------------
// Policies
// ---------------------------------------------------------------------------------------------

/**
 * A variation point: one narrow decision inside a step. Declare it as the companion object of the
 * runtime policy interface, so the interface name itself is the handle:
 *
 *     fun interface PriorityRule {
 *         fun comparator(): Comparator<PlanningOrder>
 *         companion object : PolicyPoint<PriorityRule>("priority-rule", PriorityRule::class)
 *     }
 *     val rule = work.policy(PriorityRule)
 *
 * [name] is the key under `policies:` in the site profile, written once, here.
 * Startup checks that each point found on a factory is the companion object of its own [type], so one
 * type cannot have two names; a duplicate name across types fails too. The spec's point/type one-to-one
 * checks collapse into that.
 */
abstract class PolicyPoint<T : Any>(val name: String, val type: KClass<T>)

/**
 * Config-time side of a policy. [bind] turns validated params into the runtime policy once per site at
 * startup; the result is cached per (site, point). Factories and the policies they return are stateless.
 *
 * Callers never see a factory or a params type: they ask `work.policy(Point)`.
 * Core ships the default factory of every point next to the point (planning: OldestFirst);
 * PolicyContractTest fails a point that has no factory in a core package (a test, not core code, so no
 * package name is hard-coded where agents copy from).
 */
abstract class PolicyFactory<P : Any, T : Any>(
    val point: PolicyPoint<T>,
    final override val key: String,
    final override val paramType: KClass<P>,
) : Variant<P> {
    abstract fun bind(params: P): T
}
