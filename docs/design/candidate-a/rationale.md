# Candidate A: one door for module queries, a frozen legacy oracle, a shadow test you cannot bargain with

## Problem

We are building a runnable reference repository that coding agents copy from when they refactor a
messy multi-site codebase into the shape of `docs/spec.md`. It has three parts: a deliberately messy
legacy part (three per-site copies of order planning), the refactored part (CORE 1 to 9), and an O8
shadow comparison that proves the refactor. The reader is an agent that opens a few files, copies the
nearest example and takes the shortest path that compiles. So every shortcut that compiles must also be
correct, and every rule must fail a test when broken. Constraints from grounding: Maven only, Quarkus
3.24.5, Kotlin, JDBI, Oracle Free via Testcontainers, real CDI `Instance<...>` discovery. The prior
candidate's flaws set the bar: the DAO coordinated three calls, errors blamed the wrong layer, the
policy "contract" was a loop over two instances, no test touched Oracle, and nothing compared legacy
with new.

## Usage (caller's view)

README quickstart, as the module author reads it:

```kotlin
// 1. Declare the module's fixed order query once (base SQL, request binds, row type).
@ApplicationScoped
class PlanningOrderQuery : OrderQuerySpec<PlanRequest, PlanningOrder> {
    override val module = "planning"
    override val baseSql = "SELECT o.id, ... FROM orders o WHERE o.site = :site AND o.deleted_at IS NULL AND o.line_id = :line"
    override val tailSql = "ORDER BY o.id"
    override val rowType = PlanningOrder::class
    override fun binds(input: PlanRequest) = mapOf("line" to input.line)
}

// 2. Run it in the flow. Two Resolver calls are the whole customization surface.
fun run(site: SiteContext, request: PlanRequest): AllocationPlan {
    val ctx = QueryContext(time.now())                                   // once per unit of work
    val candidates = resolver.select(site, ctx, orders, request)         // site's filters, in Oracle
    val sequenced = candidates.sortedWith(resolver.policy(site, SequenceRule::class).comparator())
    return allocate(sequenced, request.capacity)                          // shared step
}
```

Call site: onboarding site D whose needs match existing variants. YAML only, plus fixture rows that
ProfileMatrixTest demands:

```yaml
sites:
  D:
    orderFilters:
      planning:
        - use: due-within-days
          params: { days: 10 }
```

Call site: a support engineer asks why site C behaves as it does.

```kotlin
resolver.explain("C")
// orderFilters.planning = [status-in {"statuses":["RELEASED","WIP","REWORK"]} from sites.C,
//                          qualified-tool-exists {} from sites.C]
// policies.sequence-rule = priority-band {"rushAt":8} from sites.C
// sql.planning = "SELECT ... AND (o.status IN (<f0_statuses>)) AND (EXISTS (...)) ORDER BY o.id"
```

Call site: the migration engineer switching site B.

```kotlin
ShadowComparison(jdbi, spec).run(resolver, SiteContext("B"), ctx, PlanRequest("LS", 0), PlanningB(ds)::candidates,
    allowed = setOf(DELETED_ORDERS_EXCLUDED, JOIN_DUPLICATES_REMOVED, TIME_READ_ONCE))
// site B: 1 matched; DELETED_ORDERS_EXCLUDED [2003]; JOIN_DUPLICATES_REMOVED [2002]; TIME_READ_ONCE [2004]; unexplained []
```

## Shape

Files: `sketch/module-map.txt` (package tree, dependency arrows, reading order), `sketch/src/**`,
`sketch/test-map.txt`, `sketch/pom.xml`, `sketch/docs/*`.

### Data structures

```
site-profiles.yaml --parse (strict)--> ProfileDocument { default: Layer, sites: LinkedHashMap<id, Layer> }
  --per layer: parse params into paramType, Bean Validation, errors carry the layer path-->
  --merge per site x every registered module: LinkedHashMap<key, Entry(params, source)>-->
  --bind (BoundFilter<P>, policy instances) and compose once with a dummy ctx-->
Map<siteId, CompiledSite { queries: module -> CompiledQuery(filters, requestBindNames, sql),
                           policies: KClass -> bound instance, explain: EffectiveProfile }>
```

Access patterns traced through it: `select` is a map lookup, n `toSql` calls, one string compose and
compare, one JDBI query. `policy` and `explain` are map lookups. Nothing is computed lazily and
nothing is cached later: the compiled map is the whole runtime state, built once, immutable.

### Load-bearing decisions

1. **`Resolver.select` is the only door to a module's order query** (deviation D1, D2). The spec's
   `orderFilters(): List<SqlFragment>` made every DAO compose, merge namespaces and bind in order; that
   is three calls for one job and a second way to build SQL. Here `OrderQuerySpec<I, R>` carries what
   only the module knows (base SQL, request binds, row type) and the Resolver does the rest. Module
   code touches `SiteContext`, `QueryContext`, `TimeSource`, one interface to implement and two
   methods. Behind them: YAML parsing, strict typed params, layer merge, validation, namespacing,
   composition, scalar and list binding, execution, mapping. Per interface depth, this is the
   smallest surface that still lets the module own its SQL.
2. **Legacy is a frozen oracle in `src/test`, and differences are explained by data, not lists.**
   Main code cannot import test code, so the legacy part can never leak into production paths, and the
   hard-rule scans (which read `src/main` core and capability) never see its `"A"` literals. The
   shadow test classifies every differing order id with predicates over that order's data; see below.
3. **Profile compiled at startup by a pure compiler; the SQL text is fixed at startup and checked at
   runtime.** Validation runs per layer before the merge, so an error names the layer that wrote the
   value and default params are validated even when every site disables them (prior flaw 6). All
   errors are reported at once. `select` recomposes the text and refuses to run if it differs from the
   startup text, which turns hard rule 7 into a runtime guard and also catches a spec instance that is
   not the registered one.

### Invariants: where each lives

- In types: no casts at call sites (`BoundFilter<P>` captures P at startup; `policy()` uses
  `KClass.cast`); `SiteContext` is a parameter, never ambient; request input is typed `I`.
- In the build: `src/main` cannot see `legacy/`; ArchUnit rules 1 to 4 (core/capability,
  core.profile internals, legacy fence both ways); site-literal scan fed by the one profile loader.
- At startup (fail fast): every spec list item, plus fragment rules (`checkFragment`: namespace prefix,
  every bind referenced, no Collection in binds, no SYSDATE/SYSTIMESTAMP/JOIN text), spec SQL shape,
  request placeholders vs filter namespace, policy present per site and point.
- At call time: SQL text equals the startup text; `binds(input)` keys equal the SQL placeholders.
- Prose only (review): "alias o only", "no in-memory filtering", "QueryContext only at the entry".
  AGENTS.md labels these "review only" so nobody mistakes them for enforced.

### Legacy part and classification

Three copies (`sketch/src/test/kotlin/com/example/fab/legacy/`) plus a shared util with the ThreadLocal
site and the `when (site)` sort. The differences, and where each lands:

| Row | Legacy | Sites | Spec class (Further Notes 3) | New home | Shadow |
|---|---|---|---|---|---|
| D1 | `o.deleted_at IS NULL` | A only | bug fix in some sites | core base query, all sites | DELETED_ORDERS_EXCLUDED (B, C) |
| D2 | `o.due_date <= SYSDATE + n` | A 7, B 14 | overlapping customization + CORE 4 | `due-within-days` {days} | TIME_READ_ONCE (A, B) |
| D3 | status list literals | A, B; C adds REWORK | overlapping, a parameter | `status-in` in default; C overrides in place | none |
| D4 | `JOIN tool_quals` | B, C | overlapping; JOIN forbidden | `qualified-tool-exists` (EXISTS) | JOIN_DUPLICATES_REMOVED (B, C) |
| D5 | in-memory `priority >= 3` | A | single site, general capability | `min-priority` {min}, in SQL | none |
| D6 | `when (site)` sort | A, B, C | in-step decision | point `sequence-rule`: fifo (core default), due-date-first, priority-band {rushAt} | sequence check, none allowed |
| D7 | ThreadLocal site, concatenated line, three allocate loops | all | not a site difference | SiteContext param, `:line` bind, one `allocate` | none |

### Shadow: why an agent cannot hide a regression

1. **Predicates, not ids.** `ExpectedDifference` is a closed enum; each entry proves its case from data:
   deleted rows by `deleted_at`, duplicates by count shape (legacy > 1, new == 1), time by
   counterfactual (re-run the new query at the exact SYSDATE the legacy statement saw; legacy SYSDATE is
   pinned by bracketing it with two reads until they agree). There is nothing to add an id to.
2. **Must fire.** Each site's allowed set must equal the set of entries that actually fired on the
   fixture. A stale or "just in case" allowance fails.
3. **Mutation canary, derived.** For every legacy site and every filter in its effective profile, a
   mutated profile without that filter must produce unexplained differences. A predicate that
   explains too much, or a fixture that does not exercise a filter, fails.
4. **Legacy frozen.** Hashes of `legacy/` sources must match a recorded file; editing legacy to agree
   with new code is the other way to hide a regression.
5. Any id the new query returns twice is unexplained by construction (EXISTS-only filters cannot
   duplicate).

The only simulated part: the new side's time is read 2 h before the legacy statement runs, to make the
boundary rows fire deterministically (documented in PlanningShadowTest). Against real data the same
class runs with real time and the same predicates.

### Agent-facing docs

`AGENTS.md` is one screen and an index of enforced checks: six recipes, each naming the file to copy
and the test that fails until the step is done; a "never" list where every rule names its test or says
"review only". Guidance also sits where agents already are: each capability file opens with "Example
of: ... Siblings: ...", contracts carry their rules in KDoc, legacy files open with "FROZEN LEGACY",
`ExpectedDifference.kt` opens with "CLOSED LIST". GLOSSARY.md holds domain words only; five ADRs hold
the hard-to-reverse choices. Layout: `sketch/docs/layout.txt`.

### What it deliberately does not do

No HTTP entry, no runtime reload, no group layer, no islands, no diagnostic API, no streaming
`select`, no detekt. No hooks or flow slots. See optional items.

## Deviations from the spec

- **D1** `Resolver.orderFilters(site, module, ctx): List<SqlFragment>` is replaced by
  `Resolver.select(site, ctx, spec, input): List<R>`. Why: one call per query, no second way to compose.
- **D2** `OrderQuerySpec` gains `<I, R>`, `rowType` and `binds(input)`; there is no module DAO for the
  order query (spec: "bound by the module's own DAO"). Why: base SQL, its placeholders and their values
  have one owner, and the Resolver can check them against each other.
- **D3** `Resolver` is a final class built by a CDI producer, not an interface. One implementation;
  tests construct real ones from YAML instead of mocking.
- **D4** Stricter than the spec: every filter bind must carry the namespace and appear in its SQL;
  request placeholders are read from the SQL and checked against `binds()` on every call; the runtime
  SQL text must equal the startup text.
- **D5** `enabled: false` is rejected in the default layer, for a key the site does not inherit, and
  with params. The spec is silent; each is a misunderstanding worth stopping at startup.
- **D6** Params are validated per layer before merging; all errors are reported together; duplicate
  YAML keys and scalar coercion (`"7"` for 7) are rejected.
- **D7** "Core ships a default PolicyFactory" holds (`fifo` is in core), but which factory is the
  default is named only in the YAML `default` layer; there is no code-level fallback. One source.
- **D8** `site-config` is a resources folder, not a package: data only by construction.
- **D9** Hard rule 5 read strictly: no literal of any kind in filter SQL in this repo (flags are
  modelled as `revoked_at IS NULL`, `deleted_at IS NULL`), so no literal can be mistaken for a value.
- **D10** Tests use Quarkus Dev Services (Testcontainers 1.21.3 from the Quarkus BOM, cached), not the
  Testcontainers 2.0.5 listed in grounding: overriding the BOM's version under
  `quarkus-devservices-oracle` risks two Testcontainers lines on one classpath. Still its own container
  (`reuse=false`).
- **D11** Legacy lives in `src/test`. In a real target codebase legacy is main code until each site is
  switched; ADR 0004 says how to adapt (keep the harness and the closed list, drop the classpath wall).

Optional items: O8 adopted (owner decision). O1 skipped (three sites, overrides do not cluster). O2
skipped (four obvious filters; `explain` answers most "why"). O3 skipped. O4 skipped (the one
single-site need, min priority, is a general capability). O5, O6, O7, O9 (lists of two or three), O10,
O11 (ArchUnit and the classpath wall suffice) skipped. TimeSource: database SYSDATE once per unit of
work (the spec's preferred default).

## Synthesis decision

n/a (runner)

## Tradeoffs accepted

- We accept the Resolver depending on JDBI (it runs SQL) in exchange for modules having one door;
  composition itself stays a pure function in `core.profile`.
- We accept a package cycle `core` <-> `core.profile` (internals use the contracts) in exchange for
  modules importing only `com.example.fab.core`.
- We accept `internal` being visible across the whole Maven module in exchange for staying one module;
  ArchUnit rule 2 makes a crossing a build failure.
- We accept four hand lists in tests (filter cases, policy cases, module cases, legacy entry points) in
  exchange for fixture-specific expectations; each is fail-closed against a derived list.
- We accept recomposing the SQL string on every call (a few concatenations) in exchange for a runtime
  guard on hard rule 7.
- We accept a simulated 2 h time skew in the shadow test in exchange for the time-boundary class firing
  deterministically on every run.
- We accept `select` returning a `List` (ponytail comment in Resolver) until a module cannot hold its
  candidates in memory.

## Alternatives considered

- **Spec-literal: `orderFilters()` returns fragments, the module DAO composes (or calls a separate
  composer).** Exposes composition order, bind namespaces and `bindList` handling to every module and
  keeps two ways to build SQL. It is the prior candidate's flaw 7. Lost on depth.
- **Self-executing spec: an abstract `OrderQuery` base class with `select()` and an injected composer.**
  Saves one injected dependency per flow but mixes declaration with injection in a base class agents
  would extend for other reasons. Lost on coupling for no depth gain.
- **Profile through SmallRye `@ConfigMapping` + quarkus-config-yaml** ("use the existing config
  mechanism"). Typed per-variant params become indexed string keys; strict unknown-field rejection
  per variant needs our own converter anyway. Lost (ADR 0001).
- **Legacy as its own Maven module, test-scoped.** Closer to a real migration, but adds a parent pom to
  a repo whose targets are single-module; the `src/test` wall gives the same guarantee. Lost.
- **Shadow allow list of (site, order id, reason).** Simplest, and adding one line hides a regression.
  Lost to predicates plus must-fire plus mutation.

## Open questions and risks

1. Should the shadow test pin legacy SYSDATE with `ALTER SYSTEM SET FIXED_DATE` instead of the 2 h
   skew? UNKNOWN whether the Dev Services user may run it. Recommendation: keep the skew.
2. Do we add one REST entry (quarkus-rest) to show CORE 2 at an HTTP entry? Recommendation: no; the
   flow entry and AGENTS.md show the pattern, and it adds an extension and a test.
3. During rollout some sites still run legacy in production. Where does "site switched yes/no" live?
   It is a site decision at the entry, outside core. Recommendation: out of scope for this repo.
4. Risks the first build must settle (each has a fallback in the sketch): ArC resolving Kotlin
   `Instance<OrderFilter<*>>` (fallback `@All List`); Kotlin type capture when binding
   `OrderFilter<*>` (fallback: a default method on the interface); JDBI `ConstructorMapper` with Kotlin
   data classes (needs `-java-parameters`, one constructor, no default args in row types);
   `devservices.init-script-path` taking a list in 3.24.5 (fallback: one script);
   jackson-module-kotlin 2.19.x and quarkus-hibernate-validator are not cached (download); ArchUnit
   1.3.0 cached vs 1.5.1 in grounding.

## Next implementation step

Write `Contracts.kt`, the pure `Profile.kt` + `ProfileCompiler.kt` and `ProfileCompilerTest` (no
Docker), then one `@QuarkusTest` spike that injects `Instance<OrderFilter<*>>`, runs one composed query
with a `bindList` and a `CAST(:x AS DATE)` bind on Dev Services Oracle, and maps rows with
`ConstructorMapper`.
