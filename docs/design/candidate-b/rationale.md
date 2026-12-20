# Candidate B: typed handles, SQL composed at startup, differences proved

## Problem

We are building a reference repository that coding agents copy when they turn a messy multi-site
codebase into the spec's shape. The reader is an agent that opens a few files, copies the nearest
example and takes the shortest path that compiles. So the design question is not only "what satisfies
CORE 1 to 9" but "what does the shortest compiling path look like, and is it correct". An agent
refactoring legacy code does four things: it finds a site branch, classifies it, moves it, and proves
the move. Each step has a tempting wrong shortcut: thread a bare site string (or keep the ThreadLocal),
build a `QueryContext` from `LocalDateTime.now()`, bind `:site` by hand or forget it, put a
`Collection` in a scalar bind, prefix bind names by hand, write `SYSDATE` back in, look up a policy by
`KClass` and cast, and, worst, make a red shadow test green by adding the failing order id to an allow
list. Constraints carried in: the spec's hard rules (all kept), Maven only, Quarkus 3.24.5 with real CDI
`Instance` collection, JDBI, Oracle Free via Testcontainers, three legacy copies that must compile and
run inside the same build but never leak into new code, and the prior candidate's flaws (never
compiled, no Oracle test, no shadow test, before/after mismatch, a contract "suite" that was a loop,
errors blaming the wrong layer, callers coordinating three calls).

The angle of this candidate: wherever a rule can be a type, a module edge or a construction
order, it is one; runtime checks remain only where config strings enter; tests remain only where
neither reaches (string literals, real Oracle behavior).

## Usage (caller's view)

### What the agent reads first (AGENTS.md, short form)

```text
Find the differences, classify them in docs/migration/<module>.md, move each one by copying the
nearest example, prove it with the module's shadow test, run ./mvnw verify.
Core flows take `work: SiteWork` first. Only resolver.open(siteId) makes one.
Order queries run only through orders.select(work, query, input).
Policies: work.policy(ThePoint). Filters: write SQL with FilterSql; you never see the clock or the site.
```

### Call site 1: where a unit of work starts (app)

```kotlin
@Path("/sites/{siteId}")
class SiteResource(private val resolver: Resolver, private val planning: PlanningFlow) {
    @POST @Path("/planning/runs")
    fun plan(@PathParam("siteId") siteId: String, req: PlanRequest): Plan =
        planning.run(resolver.open(siteId), PlanningInput(req.area), req.capacity)   // UnknownSite -> 404

    @GET @Path("/explain")
    fun explain(@PathParam("siteId") siteId: String): EffectiveProfile = resolver.explain(siteId)
}

// a job over every site: one unit of work each, no ambient state to leak between iterations
resolver.sites.forEach { id -> planning.run(resolver.open(id), input, capacity) }
```

### Call site 2: a core flow (core)

```kotlin
@Singleton
class PlanningFlow(private val orders: Orders, private val query: PlanningQuery) {
    fun run(work: SiteWork, input: PlanningInput, capacity: Int): Plan {
        val selected = orders.select(work, query, input)                          // filters run in Oracle
        val sorted = selected.sortedWith(work.policy(PriorityRule).comparator())  // the site's decision
        return allocate(sorted, capacity)                                         // shared
    }
}
```

No module string, no `:site` bind, no `now`, no KClass, no cast, no resolver. The grounding's
"candidate to beat" was one call taking site, ctx, module spec and a bind lambda; this one takes the
unit of work, a typed query handle and a typed input, and the request binds live in the query.

### Call site 3: moving a legacy condition into a filter (capability)

```kotlin
/** Legacy: `o.due_date <= SYSDATE + 7` (A), `+ 14` (B) (D2, D10). due_date is DATE. */
data class DueWithinDaysParams(val days: Int) { init { require(days >= 1) { "days must be at least 1" } } }

@Singleton
class DueWithinDaysFilter : OrderFilter<DueWithinDaysParams>("due-within-days", DueWithinDaysParams::class) {
    override fun where(params: DueWithinDaysParams, sql: FilterSql) =
        "o.due_date <= ${sql.dateFrom("cutoff") { it.now.plusDays(params.days.toLong()) }}"
}
```

`where` never receives the clock; the time is a deferred bind the builder evaluates per unit of work.
`dateFrom` returns `CAST(:f1_cutoff AS DATE)`; `timestampFrom` returns `:f1_cutoff`; the author must pick
one, which is the spec's "check the column type" step made unavoidable.

### Call site 4: replacing a `when (site)` with a policy (core point, capability variant)

```kotlin
fun interface PriorityRule {
    fun comparator(): Comparator<PlanningOrder>
    companion object : PolicyPoint<PriorityRule>("priority-rule", PriorityRule::class)
}

@Singleton
class HotFirst : PolicyFactory<HotFirstParams, PriorityRule>(PriorityRule, "hot-first", HotFirstParams::class) {
    override fun bind(params: HotFirstParams) = PriorityRule {
        compareByDescending<PlanningOrder> { (it.priority ?: 0) >= params.hotFrom }.thenBy { it.dueDate }.thenBy { it.id }
    }
}
```

Config is the spec's CORE 8 format unchanged (`sketch/app/src/main/resources/site-profiles.yaml`,
each line citing its row in `sketch/docs/migration/planning.md`).

### Call site 5: proving the move (shadow test)

```kotlin
private val declared: Map<String, Set<MigrationChange>> = mapOf(
    "A" to setOf(BugFixMovedToCore("o.is_deleted = 'N'"), BoundNowReplacesSysdate),
    "B" to setOf(BugFixMovedToCore("o.is_deleted = 'N'"), JoinDuplicatesRemoved, BoundNowReplacesSysdate),
    "C" to setOf(JoinDuplicatesRemoved),
)
// per site: Shadow.compare(site, legacyIds, newIds, declared[site], evidence).assertClean()
```

There is nowhere to write an order id. Each declared change must prove every difference it claims,
and each must claim at least one.

## Shape

### Data structures (core, `msr.core.custom`)

- `SiteWork(site: SiteContext, ctx: QueryContext, internal profile: CompiledSite)`, internal
  constructor. The unit of work as a capability token: holding one proves the site is declared, the
  clock was read once and the profile is resolved.
- `CompiledSite`: `queries: Map<module, CompiledQuery>`, `policies: Map<PolicyPoint<*>, Any>` (bound
  instances), `effective: EffectiveProfile`. Built once at startup, immutable, internal.
- `CompiledQuery(sql: String, slots: List<BindSlot>)` with sealed `BindSlot` = `Fixed` | `FixedList` |
  `FromContext((QueryContext) -> LocalDateTime)`. The SQL string is final; only `FromContext` values are
  computed per call.
- `OrderFilter<P>.where(params, FilterSql): String`, `PolicyPoint<T>(name, type)`,
  `PolicyFactory<P, T>(point, key, paramType).bind(P): T`, `OrderQuery<In, Row>(module, baseSql,
  tailSql).inputBinds(In) / map(RowView)`. `Variant<P>` is sealed over the two variant kinds.
- `EffectiveProfile` (public data): per module the filters with params and the YAML path that set each,
  plus the composed SQL; per point the choice and its path.
- Raw YAML model (internal): `use`, `params: JsonNode?`, `enabled`; no field can hold SQL or logic.

Dominant access patterns, traced: a planning run does `Map.get(module)` then binds a list of slots
(O(filters)); `work.policy(point)` is `Map.get(point)` plus one checked `KClass.cast` inside core;
`resolver.open` is `Map.get(siteId)` plus one `SELECT SYSDATE`; `explain` returns precomputed data.
Nothing is composed, parsed or looked up by string at runtime, so no cache will ever be needed.

### Data flow

```text
startup:  Instance<OrderFilter<*>>, Instance<PolicyFactory<*, *>>, Instance<OrderQuery<*, *>>, site-profiles.yaml
          -> CompiledProfiles.compile (pure): registry checks, strict parse, parse each entry where written,
             merge per site, bind policies, compose SQL per (site, module), guard SQL
          -> ProfileProblems (every problem, each with its YAML path)  or  Map<siteId, CompiledSite>
request:  siteId -> Resolver.open -> SiteWork -> flow -> Orders.select / work.policy -> rows, decisions
```

### The three load-bearing decisions

1. **`SiteWork` is the only door, and core is its own Maven module so the door is real** (ADR 0001,
   0005). `Resolver.open(siteId)` is the one place a site id from outside becomes behavior; flows take
   `SiteWork`; `Orders.select(work, query, input)` is the one way to run an order query. Kotlin
   `internal` only binds at a compilation-unit boundary, so core is a separate Maven module; without
   that, every "only X can do Y" here degrades to an ArchUnit rule (per encode-lessons-in-structure).
2. **Filter SQL is written without the clock and composed once at startup** (ADR 0004). `where(params,
   sql)` has no `QueryContext` parameter, so hard rule 7 holds by construction; context values are
   deferred binds. Consequences that fall out for free: the composed SQL per site and module is a
   startup constant (cursor reuse, `explain`, DBA review), namespacing is done by the builder (no
   collisions, nobody types a prefix), the Oracle IN limit lives in one method, and the value types are
   restricted to ones Oracle binds without a zone conversion (no `Instant` overload exists).
3. **Shadow differences are proofs, not an allow list** (ADR 0006). `MigrationChange` is a closed
   sealed set; each kind proves each difference mechanically against things an agent cannot fake
   without shipping it: the production SQL (`BugFixMovedToCore` requires its conjunct verbatim in the
   composed statement and the row to fail it in the database), the primary key (`JoinDuplicatesRemoved`
   only explains an id present on both sides and repeated in legacy), and the production code path
   itself (`BoundNowReplacesSysdate` re-runs the production query at the legacy statement's SYSDATE and
   requires membership to match). A declared change that proves nothing fails the test (no stale or
   untested declarations), and duplicates on the new side fail before diffing.

Supporting decisions: typed policy points as companion objects (the spec's two point/type startup
checks collapse into "each point is its type's companion" plus a name check); `OrderQuery<In, Row>` beans
as module handles, owning their request binds and row mapping (per boundary-discipline: JDBI types stay
behind `Orders`, except `RowView` for mapping); params that validate themselves in `init` (an invalid
params value cannot exist, per parse-don't-validate); every profile entry parsed where it is written,
before merging (errors name the layer that wrote them; defaults are validated even when every site
disables them).

### Where each hard rule is enforced

| Hard rule | Type / build | Startup | Test |
|---|---|---|---|
| 1 no site branching in core, capability | variants never receive a site; only `SiteWork` carries it | variant key must not name a declared site | source scan, `"A"` and `'A'`, by package directory |
| 2 core not on capability or ext | reactor: capability lives in `app`, which depends on core | | ArchUnit (also catches a `msr.core` class placed in `app`) |
| 3 config holds keys and params only | raw model has no field for anything else; unknown fields fail | strict parse, duplicate keys fail | `ProfileProblemsTest` |
| 4 AND only | config has no operator; one composer | | `CompositionTest` |
| 5 values bound | `FilterSql` is the only source of placeholders; list into scalar is a compile error | no `'`, every placeholder produced by the builder | per-filter Oracle tests |
| 6 alias `o`, other tables via EXISTS | | `JOIN` keyword rejected | per-filter Oracle tests, new-side duplicate check in shadow |
| 7 SQL text independent of runtime values | `where` has no context; SQL composed once | | `StableSqlTest` (kept as the spec's check) |
| 8 step order in code | `PlanningFlow.run`; config has no steps | | |
| 9 keys name capabilities | | key token equal to a site id fails | |

### Why the shortest path is the correct one

| Agent's shortcut | What happens |
|---|---|
| `QueryContext(LocalDateTime.now())` passed to a flow | flows take `SiteWork`, which it cannot construct; source scan also forbids ambient clocks |
| query the orders table directly in a module | ArchUnit: only `msr.core.custom` and `msr.app` touch Jdbi |
| forget `:site` or `now` | not possible: `Orders.select` binds both from `SiteWork` |
| `binds = mapOf("s" to listOf(...))` | `sql.value(name, list)` is a compile error that says "use inList()" |
| hand-typed `:cutoff` or `<statuses>` in filter SQL | startup: placeholder not produced by the builder |
| `SYSDATE` or `'RELEASED'` in a filter | startup: forbidden token / quoted literal |
| `resolver.policy(site, X::class) as X` | no such method; `work.policy(X)` is typed |
| a second point name for an existing policy type | startup: a point must be its type's companion |
| add failing order 1042 to the shadow test | no place takes an id; a proof must hold in the database and production SQL |
| keep a stale expected difference | idle declaration fails the test |
| `import msr.legacy...` in main code | does not compile (test scope) |

### Interface depth

Public surface a module author uses: `SiteWork` (2 properties, `policy`), `Orders.select`, `OrderQuery`
(2 abstract methods), `OrderFilter.where`, `FilterSql` (`value` overloads, `inList`, `dateFrom`,
`timestampFrom`), `PolicyPoint`, `PolicyFactory.bind`.
Entry points add `Resolver` (`open`, `explain`, `sites`). Hidden behind it: YAML parsing with strict
params, two-layer merge with source paths, roughly thirty startup checks, namespacing, composition,
SQL guards, deferred binds, policy binding and caching, site validation, clock reading. `FilterSql` is
the widest piece; its width is overloads of one idea (record a value, return its placeholder).
`CompiledProfiles` is public only for tests that compile a small profile; ArchUnit keeps main code off it.

### What it deliberately does not do

No runtime reload (O10), no group layer (O1), no islands (O4), no diagnostic API (O2, though
`FilterProbe` in the test kit is its seed), no SQL parser (regex guards with a `ponytail:` ceiling), no
detekt (not configured), no in-memory filtering anywhere, no transaction management of its own (JTA
via Agroal covers a flow that selects and writes).

## Deviations from the spec

Every hard rule is kept. These are the named departures from CORE sketches and defaults:

1. **CORE 1 / O11:** three Maven modules (core, app, legacy) instead of one, capability and site
   config inside `app`. Why: `internal` and dependency direction become build errors; legacy is
   test-scope only. Needs owner approval (O11 is OPTIONAL).
2. **CORE 2:** core receives `SiteWork` (site, ctx, resolved profile) instead of `SiteContext` alone;
   still explicit parameters, no ambient state. `SiteContext` keeps its spec shape inside it.
3. **CORE 3:** `Variant` is sealed; params validate themselves in `init` instead of Bean Validation; list
   limits (`@NotEmpty`, `@Size(max = 1000)`) move into `FilterSql.inList`, enforced once for all filters.
4. **CORE 5:** `toSql(params, ctx, ns): SqlFragment` becomes `where(params, sql: FilterSql): String`
   with deferred context binds; `SqlFragment` and `ns` are not public.
5. **CORE 6:** `OrderQuerySpec` becomes `OrderQuery<In, Row>` with `inputBinds` and `map`; the
   composer (`Orders.select`) also applies the request binds the query declares, so no caller holds a
   half-bound query (spec: the DAO binds them). SQL is composed once at startup for real, not with a
   dummy `QueryContext`.
6. **CORE 7:** `policy(site, KClass)` becomes `work.policy(Point)`; `PolicyFactory.point` is a typed
   object, `policyType` is the point's `type`. Point and type are one-to-one by construction.
7. **CORE 9:** `Resolver` exposes `open`, `explain`, `sites`; `orderFilters(site, module, ctx)` and
   `policy` are gone from its surface (their work happens at startup and through `SiteWork`).
8. **Registration:** `@Singleton` instead of `@ApplicationScoped` (stateless beans, no client proxy, final
   Kotlin classes need no all-open). Still collected through `Instance`, no lists.
9. **CORE 8 additions:** disabling a filter no earlier layer enabled, `params` on a disabled entry, a
   duplicate YAML key, and a site key with no body all fail startup.
10. **Testing:** the site-literal scan also matches SQL literals (`'A'`) and selects files by package
    directory across modules; the index check uses `DBMS_XPLAN.DISPLAY_CURSOR`, not EXPLAIN PLAN (which
    types binds as VARCHAR2 and hides the column-side conversion); a filter contract test and an
    ambient-clock scan are added.

Optional items: O8 adopted (owner decision); O11 adopted in part (above, needs approval); all others
skipped, reasons in `sketch/docs/migration/planning.md`. TimeSource choice: database time (ADR 0002).

## Synthesis decision

n/a (runner)

## Tradeoffs accepted

- We accept three poms, a Jandex plugin and a spec deviation (O11) in exchange for internals and
  dependency direction that fail the build instead of a test.
- We accept a builder API in filters (`sql.value(...)` inside a string template) in exchange for
  namespacing, list limits, bind typing and stable SQL that no filter author can get wrong. It looks
  less like the spec's `SqlFragment` examples, so agents reading both need the ADR.
- We accept `init { require }` over Bean Validation in exchange for params that cannot be invalid even
  when built in a test; we lose "all violations of one params object at once" (the compiler still
  reports all entries at once) and the familiar annotations.
- We accept `SiteWork` as a small bundle (site, now, resolved profile) in exchange for one parameter
  that cannot be half-filled; it is a value, holds no connection, and can cross threads.
- We accept regex guards on filter SQL (a numeric literal can slip through; `ponytail:` comment in
  `FilterSql`) in exchange for not owning a SQL parser.
- We accept that a new `MigrationChange` kind can still be written with a weak proof; the set is closed,
  each kind needs an ADR, and AGENTS.md forbids it. That residual risk is reviewed, not prevented.
- We accept that `CompiledProfiles` is public (for test kits) and guard production use with ArchUnit.

## Alternatives considered

- **The spec's literal shape** (`Resolver.orderFilters(site, module, ctx): List<SqlFragment>`, a composer,
  DAO binds request params). Callers coordinate three calls in a fixed order; stable SQL, collisions and
  list-in-scalar binds stay runtime checks or review items. Less hidden behind a wider caller-side
  protocol; this is the prior candidate's flaw #7.
- **Everything on `SiteWork`** (`work.select(query, input)`, `SiteWork` holding Jdbi). One object less in
  flows, but a value would hold a resource, pure tests would need a database handle, and `SiteWork` would
  become the place every new capability lands. Lost narrowly; `Orders` keeps the value a value.
- **One Maven module with ArchUnit for the "only X may" rules** (constructor-call and package rules).
  Spec default, fewer poms. Every guarantee becomes a test an agent can edit, and `internal` means nothing.
  This is the fallback if O11 is refused; the decisions above still hold, enforcement moves to tests.
- **Shadow test with an allow list of (site, order id, reason)** plus review. Smallest code; exactly the
  shortcut the grounding warns about: a regression becomes one more line.
- **Quarkus `@ConfigMapping` for profiles.** The existing mechanism, but per-variant typed params are
  unknown to the mapping, lists become indexed properties, strict unknown-field rejection inside params and
  per-value YAML paths for `explain` would be rebuilt by hand.

## Open questions and risks

1. Do you approve O11 in part (core / app / legacy as Maven modules)? If not, the fallback is one module
   with the ArchUnit rules named in Alternatives.
2. Is `init { require }` instead of Bean Validation acceptable for a reference other agents copy into
   codebases that may already standardize on Bean Validation?
3. Which Kotlin version does quarkus-bom 3.24.5 manage, and does Testcontainers 2.0.5 coexist with the
   Testcontainers line Quarkus 3.24.5 uses? (MAVEN.md, unknowns 1 and 2; to settle in the first build.)
4. Does ArC resolve `Instance<OrderFilter<*>>` from Kotlin? Fallback `@All List<OrderFilter<*>>`.
5. Should the shadow test also compare the sorted sequence and the allocation, not only selection?
   Legacy ties follow an unordered fetch, so it would need a tie-tolerant comparison; today D7 is covered
   by the contract suite instead.
6. The business time zone of a real deployment is UNKNOWN by nature; this repo uses database time, and
   runs the suite under Asia/Taipei and the time tests again under UTC. Is Asia/Taipei the right second
   zone to model?
7. The index check needs `SELECT_CATALOG_ROLE` granted to the test user inside the container. Acceptable?
8. The quote guard means a filter can never contain a string constant, even a harmless one
   (`l.kind = 'X'`): it must bind it via `sql.value`. Acceptable as the price of hard rule 5?

## Next implementation step

Build the reactor (parent, core, app, legacy) with `SiteWork`, `FilterSql`, `OrderQuery`, `Orders`,
`Resolver`, `CompiledProfiles` and `DueWithinDaysFilter` only, and make `./mvnw verify` run one
`FilterProbe` test on Testcontainers Oracle under both time zones, which settles unknowns 3 and 4 and
the LocalDateTime-to-DATE bind before anything else is written.

Reading order: this file, `sketch/MODULE-MAP.md`, `sketch/core/.../custom/` (five files),
`sketch/core/.../planning/Planning.kt`, `sketch/app/src/test/kotlin/msr/shadow/`, then the rest.
