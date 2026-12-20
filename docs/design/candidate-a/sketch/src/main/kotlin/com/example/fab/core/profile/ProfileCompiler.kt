package com.example.fab.core.profile

import com.example.fab.core.EffectiveProfile
import com.example.fab.core.OrderFilter
import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.PolicyFactory
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import jakarta.validation.Validator
import java.time.LocalDateTime
import kotlin.reflect.KClass

/*
 * Pure startup machinery. INTERNAL: no Quarkus, no database. Unit-tested by ProfileCompilerTest with
 * YAML strings; the CDI producer (core/Beans.kt) is the only production caller.
 */

/** Everything CDI found, indexed. Construction never throws; problems go to [errors]. */
internal class Registry(
    filters: List<OrderFilter<*>>,
    factories: List<PolicyFactory<*, *>>,
    specs: List<OrderQuerySpec<*, *>>,
) {
    val filters: Map<String, OrderFilter<*>> = TODO()
    /** point to (factory key to factory) */
    val factories: Map<String, Map<String, PolicyFactory<*, *>>> = TODO()
    /** point to policy type; one-to-one both ways when [errors] is empty */
    val pointTypes: Map<String, KClass<*>> = TODO()
    /** module to spec */
    val specs: Map<String, OrderQuerySpec<*, *>> = TODO()
    /** module to the request placeholder names of its baseSql + tailSql (all names but "site") */
    val requestBindNames: Map<String, Set<String>> = TODO()

    // errors, all collected:
    // - duplicate filter key; duplicate OrderQuerySpec.module; duplicate factory key within one point
    // - one policyType under two points; two policyTypes under one point
    // - spec SQL shape: baseSql lacks ":site"; baseSql contains GROUP BY / ORDER BY / FETCH / FOR UPDATE;
    //   "<identifier>" in baseSql or tailSql; a request placeholder named "f<digit>_..." (filter namespace)
    //   Placeholders are read with JDBI's own SqlParser (ColonPrefixSqlParser), not a home-made regex.
    val errors: List<String> = TODO()
}

/** A site's compiled state. Built once, never mutated. */
internal class CompiledSite(
    val siteId: String,
    /** every registered module, also those with zero filters for this site */
    val queries: Map<String, CompiledQuery>,
    /** policy type to bound policy instance */
    val policies: Map<KClass<*>, Any>,
    val explain: EffectiveProfile,
) {
    fun summaryLine(): String = TODO("site=A planning=[status-in(default) ...] sequence-rule=fifo(default)")
}

internal class CompiledQuery(
    val filters: List<BoundFilter<*>>,
    val requestBindNames: Set<String>,
    /** composed once at startup with STARTUP_CTX; the runtime text must equal it */
    val sql: String,
)

/** A filter with its validated params and its namespace. P is captured here, so no cast at runtime. */
internal class BoundFilter<P : Any>(val filter: OrderFilter<P>, val params: P, val ns: String) {
    fun fragment(ctx: QueryContext): SqlFragment = filter.toSql(params, ctx, ns)
}

internal class ProfileException(val errors: List<String>) :
    RuntimeException("site profile invalid, ${errors.size} error(s):\n" + errors.joinToString("\n"))

/** Fixed dummy time for startup composition; allowed because SQL text may not depend on ctx. */
internal val STARTUP_CTX = QueryContext(LocalDateTime.of(2000, 1, 1, 0, 0))

/** Final SQL = baseSql + " AND (" + sql + ")" per fragment in order + " " + tailSql (if non-blank). */
internal fun composeSql(spec: OrderQuerySpec<*, *>, fragments: List<SqlFragment>): String = TODO()

/**
 * The fragment rules of SqlFragment's KDoc, as error strings (empty list = fine). Shared by compile()
 * and OrderFilterContractTest so the rule lives once:
 * names start with "${ns}_"; each scalar name appears as ":name" and each list name as "<name>";
 * no Collection value in binds; no list empty or over 1000; sql contains no SYSDATE, SYSTIMESTAMP
 * or JOIN keyword (cheap textual guard; review still owns "alias o only").
 */
internal fun checkFragment(fragment: SqlFragment, ns: String): List<String> = TODO()

/**
 * Validate, merge, bind and compose. Returns site id to compiled state, or throws ProfileException
 * with ALL errors. Every error names the layer and path where the bad value is written.
 */
internal fun compile(doc: ProfileDocument, registry: Registry, validator: Validator): Map<String, CompiledSite> {
    // val errors = registry.errors.toMutableList()
    //
    // 1. Per layer, on its own (so default params are validated even when every site disables them,
    //    and errors blame the layer that wrote the value). For layer L in [default] + sites.<id>:
    //    for (module, entries) in L.orderFilters:
    //      module not in registry.specs                 -> "L.orderFilters.<module>: no module '<module>' (known: ...)"
    //      a `use` key twice in entries                 -> "L.orderFilters.<module>: 'status-in' appears twice"
    //      for (i, e) in entries:
    //        e.use not in registry.filters              -> "L.orderFilters.<module>[i]: unknown filter 'x' (known: ...)"
    //        !e.enabled and L is default                -> "default...[i]: enabled: false has nothing to remove"
    //        !e.enabled and e.params != null            -> "...[i]: a disabling entry takes no params"
    //        e.enabled                                  -> parsed[L, module, e.use] = parseParams(filter, e.params, path)
    //    for (point, p) in L.policies:
    //      point not in registry.factories              -> "L.policies.<point>: unknown point (known: ...)"
    //      p.use not in registry.factories[point]       -> "L.policies.<point>: unknown factory 'x' for this point"
    //      else                                         -> parsedPolicy[L, point] = parseParams(factory, p.params, path)
    //
    //    parseParams(variant, node, path):
    //      paramType == NoParams::class: node null or {} -> NoParams, else "path: takes no params"
    //      else: node null -> "path: params required"; strictMapper.treeToValue(node, paramType.java)
    //            (Jackson errors become "path: <message>"); validator.validate(p) violations become
    //            "path: <property> <message>"
    //
    // 2. Merge per declared site (empty `sites` -> "no sites declared"). For every registered module,
    //    also modules the site never mentions:
    //      merged = LinkedHashMap<String, Entry>()             // Entry = (key, params, source)
    //      default entries in order        -> merged[key] = Entry(..., "default")
    //      site entries in order:
    //        disabling entry, key in merged    -> merged.remove(key)
    //        disabling entry, key not in merged -> "sites.<id>...: enabled: false but '<key>' is not inherited"
    //        else                               -> merged[key] = Entry(..., "sites.<id>")
    //                                              (LinkedHashMap.put on an existing key keeps its position:
    //                                               override in place; a new key is appended)
    //    policies: default map overlaid by site map (a site entry replaces the default entry whole);
    //      every point in registry.pointTypes must be present -> else "sites.<id>.policies: missing '<point>'"
    //
    // 3. Bind. Filters: BoundFilter(filter, params, ns = "f$index") via a generic helper
    //      fun <P : Any> bound(f: OrderFilter<P>, params: Any, ns: String) = BoundFilter(f, f.paramType.cast(params), ns)
    //    Policies: factory.bind(params) inside try; exception -> "sites.<id>.policies.<point> (<key>): bind failed: <msg>"
    //      stored by registry.pointTypes[point]
    //
    // 4. Compose every (site, module) once with STARTUP_CTX:
    //      fragments = bound.map { it.fragment(STARTUP_CTX) }
    //      errors += checkFragment(f, ns) for each, prefixed with site, module, key
    //      all bind names (filters' binds + listBinds + "site" + request names) unique -> else collision error
    //      sql = composeSql(spec, fragments)
    //    explain = EffectiveProfile(site, entries with source, policies with source, sql per module)
    //
    // 5. errors.isEmpty() or throw ProfileException(errors)
    TODO("not implemented")
}
