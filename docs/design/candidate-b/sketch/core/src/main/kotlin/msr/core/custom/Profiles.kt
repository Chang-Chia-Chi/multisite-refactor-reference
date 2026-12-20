package msr.core.custom

import com.fasterxml.jackson.databind.JsonNode
import org.jdbi.v3.core.statement.Query
import java.time.LocalDateTime

// =============================================================================================
// Public result of compiling site-profiles.yaml
// =============================================================================================

/**
 * Every declared site compiled against the registered variants and queries. Immutable after compile.
 *
 * Production code reaches it only through [Resolver] (ArchUnit: no main class outside msr.core.custom
 * uses CompiledProfiles). It is public for tests that compile a small profile of their own: the
 * compiler tests in core, and FilterProbe in app, which runs one filter alone on Oracle through the
 * same composer production uses.
 */
class CompiledProfiles internal constructor(private val bySite: Map<String, CompiledSite>) {

    val sites: Set<String> get() = bySite.keys

    /** Same contract as [Resolver.open], with the clock passed in. Throws [UnknownSite]. */
    fun open(siteId: String, time: TimeSource): SiteWork = TODO("not implemented")
    // val s = bySite[siteId] ?: throw UnknownSite(siteId)
    // SiteWork(SiteContext(siteId), QueryContext(time.now()), s)

    fun explain(siteId: String): EffectiveProfile = TODO("not implemented") // (bySite[siteId] ?: throw UnknownSite(siteId)).effective

    /** One line per site, e.g. `B planning: status-in(statuses=[RELEASED, WIP]) + due-within-days(days=14) + ...; priority-rule: earliest-due` */
    fun summary(): List<String> = TODO("not implemented")

    companion object {
        /**
         * Pure: no CDI, no database. Throws [ProfileProblems] listing every problem found, each with the
         * YAML path of the entry that caused it.
         */
        fun compile(
            yaml: String,
            filters: Collection<OrderFilter<*>>,
            factories: Collection<PolicyFactory<*, *>>,
            queries: Collection<OrderQuery<*, *>>,
        ): CompiledProfiles = TODO("not implemented")
        // Pseudocode. `problems` collects; nothing throws until the end, so the owner sees every mistake at once.
        //
        // 1. Registry (code, not config):
        //    - duplicate OrderFilter.key, duplicate OrderQuery.module, duplicate (point, key) among factories
        //    - every factory.point is the companion object of factory.point.type
        //      (point.type.companionObjectInstance === point); two points with one name
        //    - each baseSql: contains "o.site = :site"; no GROUP BY / ORDER BY / FETCH / FOR UPDATE;
        //      no ":f<digit>_" placeholder
        //
        // 2. Parse strictly (one private YAMLMapper, see YamlRules below) into RawProfile.
        //    A syntax error, unknown field or duplicate YAML key stops here with one problem.
        //
        // 3. Parse every entry WHERE IT IS WRITTEN, before any merge:
        //       default.orderFilters.<module>[i], default.policies.<point>,
        //       sites.<id>.orderFilters.<module>[i], sites.<id>.policies.<point>
        //    For each: module key registered? point name known? `use` exists (for a policy: among that
        //    point's factories)? params -> variant.paramType strictly (NoParams: params absent or {}),
        //    init-block failures reported with this entry's path. Duplicate `use` in one layer+module.
        //    `enabled: false` with params. A null site body (`B:` instead of `B: {}`).
        //    Variant keys whose dash tokens include a declared site id.
        //    => default entries are validated even if every site disables them, and an error always
        //       names the layer that wrote the entry (`default...` vs `sites.B...`).
        //
        // 4. Merge per declared site, per registered module:
        //       merged = LinkedHashMap(default entries of the module, keyed by `use`)
        //       for e in site entries of the module, in declared order:
        //           if (!e.enabled) merged.remove(e.key) ?: problem(e.path, "disables ${e.key}, which no earlier layer enables")
        //           else merged[e.key] = e      // existing key: params replaced, position kept; new key: appended
        //    Policies: site entry replaces the default entry of that point whole.
        //    Every known point must have an entry for every site -> else problem("sites.X: no policy for <point>; add it to default.policies").
        //
        // 5. Bind and compose per site:
        //    - policies: factory.bind(params); an exception is a problem at the entry's path
        //    - each module: for (i, use) in merged: sql_i = filter.where(params, FilterSql("f$i")), then guard sql_i
        //      (placeholders all produced by the builder and all used; no ', SYSDATE, SYSTIMESTAMP,
        //      CURRENT_DATE, CURRENT_TIMESTAMP, JOIN). FromContext slots are evaluated once with
        //      QueryContext(LocalDateTime.of(2000, 1, 1, 0, 0)) to surface exceptions now, not at 3 a.m.
        //      sql = baseSql + merged.map { " AND ($it)" }.join("") + (if (tailSql.isBlank()) "" else " $tailSql")
        //    - a module with no filters for a site is legal; summary() prints "0 filters" for it
        //
        // 6. problems.isEmpty() or throw ProfileProblems(problems); else CompiledProfiles(bySite)
    }
}

class ProfileProblems(val problems: List<Problem>) :
    RuntimeException(problems.joinToString("\n", "site-profiles.yaml has ${problems.size} problem(s):\n") { "  ${it.path}: ${it.message}" })

/** path: exact YAML location, e.g. `sites.B.orderFilters.planning[1].params`. */
data class Problem(val path: String, val message: String)

// =============================================================================================
// explain(siteId): what support reads
// =============================================================================================

data class EffectiveProfile(val siteId: String, val modules: List<EffectiveModule>, val policies: List<EffectivePolicy>)

/** [sql]: the composed statement exactly as executed, placeholders included. */
data class EffectiveModule(val module: String, val filters: List<EffectiveUse>, val sql: String)

data class EffectivePolicy(val point: String, val use: EffectiveUse)

/** [from]: the YAML path that set this entry, e.g. `default.orderFilters.planning[0]` or `sites.C.orderFilters.planning[0]`. */
data class EffectiveUse(val use: String, val params: Any, val from: String)

// =============================================================================================
// Internal state (unreachable outside the core Maven module)
// =============================================================================================

internal class CompiledSite(
    val siteId: String,
    val queries: Map<String, CompiledQuery>,       // by OrderQuery.module
    val policies: Map<PolicyPoint<*>, Any>,         // by point object identity; value is point.type
    val effective: EffectiveProfile,
)

/** Composed once at startup. [sql] never changes; only [BindSlot.FromContext] values vary per unit of work. */
internal class CompiledQuery(val sql: String, private val slots: List<BindSlot>) {
    fun bindFilters(q: Query, ctx: QueryContext): Unit = TODO("not implemented")
    // slots.forEach { when (it) { is Fixed -> q.bind(it.name, it.value); is FixedList -> q.bindList(it.name, it.values);
    //                             is FromContext -> q.bind(it.name, it.f(ctx)) } }
}

internal sealed interface BindSlot {
    val name: String

    data class Fixed(override val name: String, val value: Any) : BindSlot
    data class FixedList(override val name: String, val values: List<String>) : BindSlot
    data class FromContext(override val name: String, val f: (QueryContext) -> LocalDateTime) : BindSlot
}

// ---- raw YAML model: keys and params only, nothing else can be expressed (hard rule 3) ----

internal data class RawProfile(val default: RawLayer = RawLayer(), val sites: Map<String, RawLayer?>)

internal data class RawLayer(
    val orderFilters: Map<String, List<RawFilterUse>> = emptyMap(),
    val policies: Map<String, RawPolicyUse> = emptyMap(),
)

internal data class RawFilterUse(val use: String, val params: JsonNode? = null, val enabled: Boolean = true)

internal data class RawPolicyUse(val use: String, val params: JsonNode? = null)

/**
 * The private YAML mapper (never Quarkus' shared ObjectMapper, which turns unknown-field failure off):
 *   YAMLMapper.builder()
 *     .addModule(kotlinModule { enable(KotlinFeature.StrictNullChecks) })   // `statuses: [null]` fails
 *     .enable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES)            // profile and params alike
 *     .enable(DeserializationFeature.FAIL_ON_NULL_FOR_PRIMITIVES)
 *     .enable(StreamReadFeature.STRICT_DUPLICATE_DETECTION)                 // two `planning:` keys fail, not merge
 *     .build()
 * Params: mapper.treeToValue(node ?: empty object, variant.paramType.java); the data class init block
 * runs inside Jackson, its message is reported with the entry's path.
 */
internal object YamlRules
