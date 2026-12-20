package com.example.fab.core.profile

import com.example.fab.core.EffectiveEntry
import com.example.fab.core.EffectiveProfile
import com.example.fab.core.NoParams
import com.example.fab.core.OrderFilter
import com.example.fab.core.OrderQuerySpec
import com.example.fab.core.PolicyFactory
import com.example.fab.core.PolicyPoint
import com.example.fab.core.QueryContext
import com.example.fab.core.SqlFragment
import com.example.fab.core.Variant
import com.fasterxml.jackson.core.JsonProcessingException
import com.fasterxml.jackson.databind.JsonNode
import jakarta.validation.Validator
import java.time.LocalDateTime

/*
 * Pure startup machinery. INTERNAL: no Quarkus, no database. Unit-tested by ProfileCompilerTest with
 * YAML strings; the CDI producer (core/Beans.kt) is the only production caller.
 */

private val PLACEHOLDER = Regex("""(?<![:\w]):([A-Za-z_]\w*)""")
private val TEMPLATE = Regex("""<([A-Za-z_]\w*)>""")
private val FILTER_NAMESPACE = Regex("""f\d+_.*""")

/** Request placeholders of a spec: every ":name" in its SQL except "site". */
// ponytail: a regex, not JDBI's parser; it ignores quoting, so a ':MI' inside a quoted date format
// would read as a placeholder. The only use is the namespace check below, so a false hit is loud.
internal fun requestBindNames(spec: OrderQuerySpec<*, *>): Set<String> =
    PLACEHOLDER.findAll(spec.baseSql + " " + spec.tailSql).map { it.groupValues[1] }.toSet() - "site"

/** Everything CDI found, indexed. Construction never throws; problems go to [errors]. */
internal class Registry(
    filters: List<OrderFilter<*>>,
    factories: List<PolicyFactory<*, *>>,
    specs: List<OrderQuerySpec<*, *>>,
) {
    val errors = mutableListOf<String>()
    val filters: Map<String, OrderFilter<*>> = filters.associateBy { it.key }
    val specs: Map<String, OrderQuerySpec<*, *>> = specs.associateBy { it.module }
    /** point name to point; one-to-one with point types when [errors] is empty */
    val points: Map<String, PolicyPoint<*>> = factories.map { it.point }.distinct().associateBy { it.name }
    /** point name to (factory key to factory) */
    val factories: Map<String, Map<String, PolicyFactory<*, *>>> =
        factories.groupBy { it.point.name }.mapValues { (_, fs) -> fs.associateBy { it.key } }

    init {
        fun <T> dups(items: List<T>, key: (T) -> Any, what: String) =
            items.groupBy(key).filterValues { it.size > 1 }.forEach { (k, v) ->
                errors += "$what '$k' is registered ${v.size} times: ${v.joinToString { (it as Any).javaClass.simpleName }}"
            }
        dups(filters, { it.key }, "filter key")
        dups(specs, { it.module }, "OrderQuerySpec.module")
        dups(factories, { "${it.point.name}/${it.key}" }, "policy factory")
        val points = factories.map { it.point }.distinct()
        points.groupBy { it.name }.filterValues { it.size > 1 }.forEach { (name, ps) ->
            errors += "policy point name '$name' is used by ${ps.size} points: ${ps.joinToString { it.type.simpleName ?: "?" }}"
        }
        points.groupBy { it.type }.filterValues { it.size > 1 }.forEach { (type, ps) ->
            errors += "policy type ${type.simpleName} has ${ps.size} points: ${ps.joinToString { it.name }}"
        }
        for (s in specs) {
            val at = "OrderQuerySpec '${s.module}'"
            if (!Regex("""\bo\.site\s*=\s*:site\b""").containsMatchIn(s.baseSql)) errors += "$at: baseSql must contain o.site = :site"
            Regex("""\b(GROUP\s+BY|ORDER\s+BY|FETCH|FOR\s+UPDATE)\b""", RegexOption.IGNORE_CASE).find(s.baseSql)?.let {
                errors += "$at: baseSql must end inside its WHERE clause; move '${it.value}' to tailSql"
            }
            if (TEMPLATE.containsMatchIn(s.baseSql + s.tailSql)) errors += "$at: '<name>' is JDBI template syntax; only filters use it"
            requestBindNames(s).filter { FILTER_NAMESPACE.matches(it) }.forEach {
                errors += "$at: placeholder ':$it' is in the filter namespace f<n>_; rename it"
            }
        }
    }
}

/** A filter with its validated params and its namespace. P is captured here, so no cast at runtime. */
internal class BoundFilter<P : Any>(val filter: OrderFilter<P>, val params: P, val ns: String) {
    fun fragment(ctx: QueryContext): SqlFragment = filter.toSql(params, ctx, ns)
}

internal class CompiledQuery(val filters: List<BoundFilter<*>>, val sql: String)

/** A site's compiled state. Built once, never mutated. */
internal class CompiledSite(
    val siteId: String,
    /** every registered module, also those with zero filters for this site */
    val queries: Map<String, CompiledQuery>,
    /** point name to bound policy instance */
    val policies: Map<String, Any>,
    val explain: EffectiveProfile,
) {
    fun summaryLine(): String =
        "site=$siteId " + explain.orderFilters.entries.joinToString(" ") { (m, es) ->
            "$m=[" + es.joinToString(" ") { "${it.use}(${it.source})" } + "]"
        } + " " + explain.policies.entries.joinToString(" ") { (p, e) -> "$p=${e.use}(${e.source})" }
}

internal class ProfileException(val errors: List<String>) :
    RuntimeException("site profile invalid, ${errors.size} error(s):\n" + errors.joinToString("\n"))

/** Fixed dummy time for startup composition; allowed because SQL text may not depend on ctx. */
internal val STARTUP_CTX = QueryContext(LocalDateTime.of(2000, 1, 1, 0, 0))

/** Final SQL = baseSql + " AND (" + sql + ")" per fragment in order + " " + tailSql (if non-blank). */
internal fun composeSql(spec: OrderQuerySpec<*, *>, fragments: List<SqlFragment>): String =
    spec.baseSql + fragments.joinToString("") { " AND (${it.sql})" } +
        (if (spec.tailSql.isBlank()) "" else " " + spec.tailSql)

/**
 * The fragment rules of SqlFragment's KDoc, as error strings (empty list = fine). Shared by compile()
 * and OrderFilterContractTest so the rule lives once.
 */
internal fun checkFragment(f: SqlFragment, ns: String): List<String> {
    val e = mutableListOf<String>()
    val prefix = "${ns}_"
    (f.binds.keys + f.listBinds.keys).filterNot { it.startsWith(prefix) }.forEach { e += "bind '$it' must start with '$prefix'" }
    f.binds.filterValues { it is Collection<*> }.keys.forEach { e += "bind '$it' holds a Collection; put it in listBinds" }
    f.listBinds.filterValues { it.isEmpty() || it.size > 1000 }.keys.forEach { e += "list bind '$it' must hold 1 to 1000 values" }
    val scalars = PLACEHOLDER.findAll(f.sql).map { it.groupValues[1] }.toSet()
    val lists = TEMPLATE.findAll(f.sql).map { it.groupValues[1] }.toSet()
    if (scalars != f.binds.keys) e += "sql placeholders $scalars do not match binds ${f.binds.keys}"
    if (lists != f.listBinds.keys) e += "sql list placeholders $lists do not match listBinds ${f.listBinds.keys}"
    if ('\'' in f.sql) e += "sql holds a quoted literal; bind the value instead (hard rule 5)"
    if (Regex("""\bSYS(DATE|TIMESTAMP)\b""", RegexOption.IGNORE_CASE).containsMatchIn(f.sql)) {
        e += "sql reads the database clock; bind a value derived from ctx.now (CORE 4)"
    }
    if (Regex("""\bJOIN\b""", RegexOption.IGNORE_CASE).containsMatchIn(f.sql)) e += "sql holds JOIN; use EXISTS (hard rule 6)"
    if (Regex("""^\s*AND\b""", RegexOption.IGNORE_CASE).containsMatchIn(f.sql)) e += "sql starts with AND; the composer adds it"
    return e
}

private class ParsedUse(val key: String, val index: Int, val enabled: Boolean, val params: Any?)

private class Entry(val key: String, val params: Any, val source: String)

/**
 * Validate, merge, bind and compose. Returns site id to compiled state, or throws ProfileException.
 * Every error names the layer and path where the bad value is written. Config errors (phases 1 and 2)
 * are all reported together; binding and composing (phase 3) run only on a valid config.
 */
internal fun compile(doc: ProfileDocument, registry: Registry, validator: Validator): Map<String, CompiledSite> {
    val errors = registry.errors.toMutableList()
    if (doc.sites.isEmpty()) errors += "sites: no site declared"

    // 1. Each layer on its own, so default params are validated even when every site disables them,
    //    and an error blames the layer that wrote the value.
    fun parseLayer(name: String, layer: Layer): Pair<Map<String, List<ParsedUse>>, Map<String, ParsedUse>> {
        val filters = layer.orderFilters.mapValues { (module, uses) ->
            val at = "$name.orderFilters.$module"
            if (module !in registry.specs) errors += "$at: no module '$module' (known: ${registry.specs.keys})"
            uses.groupBy { it.use }.filterValues { it.size > 1 }.keys.forEach { errors += "$at: '$it' appears twice in one layer" }
            uses.mapIndexedNotNull { i, u ->
                val path = "$at[$i] (${u.use})"
                val filter = registry.filters[u.use]
                when {
                    filter == null -> { errors += "$at[$i]: unknown filter '${u.use}' (known: ${registry.filters.keys})"; null }
                    !u.enabled && name == "default" -> { errors += "$path: enabled: false in default has nothing to remove"; null }
                    !u.enabled && u.params != null -> { errors += "$path: a disabling entry takes no params"; null }
                    !u.enabled -> ParsedUse(u.use, i, false, null)
                    else -> ParsedUse(u.use, i, true, parseParams(filter, u.params, path, validator, errors))
                }
            }
        }
        val policies = layer.policies.mapNotNull { (point, p) ->
            val at = "$name.policies.$point"
            val factory = registry.factories[point]?.get(p.use)
            when {
                point !in registry.points -> { errors += "$at: unknown policy point (known: ${registry.points.keys})"; null }
                factory == null -> { errors += "$at: unknown factory '${p.use}' (known: ${registry.factories[point]?.keys})"; null }
                else -> point to ParsedUse(p.use, 0, true, parseParams(factory, p.params, "$at (${p.use})", validator, errors))
            }
        }.toMap()
        return filters to policies
    }

    val (defaultFilters, defaultPolicies) = parseLayer("default", doc.default)
    val siteLayers = doc.sites.mapValues { (id, layer) -> parseLayer("sites.$id", layer) }

    // 2. Merge per site. LinkedHashMap.put on an existing key keeps its position: override in place.
    val merged = siteLayers.mapValues { (id, layer) ->
        val src = "sites.$id"
        val filters = registry.specs.keys.associateWith { module ->
            val m = LinkedHashMap<String, Entry>()
            defaultFilters[module].orEmpty().forEach { m[it.key] = Entry(it.key, it.params ?: Unit, "default") }
            layer.first[module].orEmpty().forEach { u ->
                if (!u.enabled) {
                    if (m.remove(u.key) == null) errors += "$src.orderFilters.$module[${u.index}]: enabled: false but '${u.key}' is not inherited"
                } else {
                    m[u.key] = Entry(u.key, u.params ?: Unit, src)
                }
            }
            m.values.toList()
        }
        val policies = LinkedHashMap<String, Entry>()
        defaultPolicies.forEach { (point, u) -> policies[point] = Entry(u.key, u.params ?: Unit, "default") }
        layer.second.forEach { (point, u) -> policies[point] = Entry(u.key, u.params ?: Unit, src) }
        (registry.points.keys - policies.keys).forEach { errors += "$src.policies: no factory chosen for point '$it' (name one in default or here)" }
        filters to policies
    }
    if (errors.isNotEmpty()) throw ProfileException(errors)

    // 3. Bind policies and compose every (site, module) once with STARTUP_CTX.
    val compiled = merged.mapValues { (id, m) ->
        val (filters, policies) = m
        val bound = policies.mapValues { (point, e) ->
            val factory = registry.factories.getValue(point).getValue(e.key)
            try {
                bindPolicy(factory, e.params)
            } catch (ex: Exception) {
                errors += "sites.$id.policies.$point (${e.key}): bind failed: ${ex.message}"
                Unit
            }
        }
        val queries = filters.mapValues { (module, entries) ->
            val spec = registry.specs.getValue(module)
            val boundFilters = entries.mapIndexed { i, e -> bindFilter(registry.filters.getValue(e.key), e.params, "f$i") }
            val fragments = boundFilters.map { it.fragment(STARTUP_CTX) }
            fragments.forEachIndexed { i, f ->
                checkFragment(f, boundFilters[i].ns).forEach { errors += "sites.$id $module ${entries[i].key}: $it" }
            }
            val names = fragments.flatMap { it.binds.keys + it.listBinds.keys } + requestBindNames(spec) + "site"
            names.groupBy { it }.filterValues { it.size > 1 }.keys.forEach { errors += "sites.$id $module: bind name '$it' collides" }
            CompiledQuery(boundFilters, composeSql(spec, fragments))
        }
        val explain = EffectiveProfile(
            siteId = id,
            orderFilters = filters.mapValues { (_, es) -> es.map { EffectiveEntry(it.key, paramsJson(it.params), it.source) } },
            policies = policies.mapValues { (_, e) -> EffectiveEntry(e.key, paramsJson(e.params), e.source) },
            sql = queries.mapValues { it.value.sql },
        )
        CompiledSite(id, queries, bound, explain)
    }
    if (errors.isNotEmpty()) throw ProfileException(errors)
    return compiled
}

private fun parseParams(v: Variant<*>, node: JsonNode?, path: String, validator: Validator, errors: MutableList<String>): Any? {
    if (v.paramType == NoParams::class) {
        if (node == null || node.isNull || (node.isObject && node.isEmpty)) return NoParams
        errors += "$path: '${v.key}' takes no params"
        return null
    }
    if (node == null || node.isNull) {
        errors += "$path: params required"
        return null
    }
    val p = try {
        strictMapper.treeToValue(node, v.paramType.java)
    } catch (e: Exception) {
        errors += "$path: " + ((e as? JsonProcessingException)?.originalMessage ?: e.message)
        return null
    }
    val violations = validator.validate(p)
    violations.map { "$path: ${it.propertyPath} ${it.message}" }.sorted().forEach { errors += it }
    return if (violations.isEmpty()) p else null
}

private fun <P : Any> bindFilter(f: OrderFilter<P>, params: Any, ns: String) = BoundFilter(f, f.paramType.java.cast(params), ns)

private fun <P : Any, T : Any> bindPolicy(f: PolicyFactory<P, T>, params: Any): T = f.bind(f.paramType.java.cast(params))

private fun paramsJson(params: Any): String = if (params === NoParams) "{}" else jsonMapper.writeValueAsString(params)
