# Spec: Multi-site customization on a single core system

Audience: a coding agent implementing this in an existing Kotlin / Quarkus / JDBI / Oracle / Maven codebase.

How to read this spec:

- Sections marked CORE are required. Implement them as written unless the codebase already has an equivalent.
- Sections marked OPTIONAL each carry an "Adopt when" and "Skip when" rule. Inspect the project, decide per item, and report your decision and reason before implementing.
- Interface sketches show the shape of the decision, not final code. Adapt names and packaging to existing project conventions.
- If a hard rule (section "Hard rules") conflicts with anything else, the hard rule wins.
- Keep every file you produce in plain ASCII punctuation (no em dash, en dash, arrows, or box characters).
- Names in examples (`DueWithinDaysFilter`, `StatusInFilter`, `PriorityRule`, `fifo`, `planning`, `F15`, `F18`) are illustrations only. Do not create them unless the real site differences call for them.
- Do not implement an OPTIONAL item unless its decision was reported and approved.
- When a fact cannot be confirmed from the repository (for example a column type or the deployment time zone), report it as UNKNOWN and say what is needed. Do not guess.

## Problem Statement

One system was copied to many sites (fabs). Each copy then received small site-specific changes. The copies are now being merged back into one central system, and each site must keep its customized behavior.

Known facts about the differences:

- Most customizations overlap between sites. They are combinations of a limited set of variants, not unique per site.
- The main difference is the order filter condition: each site selects orders with different conditions.
- Order volume is large. Filtering must happen in the database query, not in memory.
- Each core module has its own flow. The step order is the same across sites.
- Inside a step, the way it is done can differ slightly between sites.

Without a deliberate design, the merged code fills up with `if (site == "X")` branches, and every new site or rule change touches core code.

## Solution

Describe site differences as data, and business variants as code.

- A variant is a small, named, independently tested unit of behavior. It is named after what it does, never after a site.
- A site profile is declarative config that lists which variants a site uses and with which parameters.
- Core code asks a resolver for "the variant for the current site". Core code never checks which site it is.

Only two kinds of variation are built:

1. OrderFilter - a named SQL WHERE fragment, composed with AND onto a fixed base query.
2. Policy - a narrow replaceable decision inside a step.

Flows stay as plain code with fixed step order.

## User Stories

1. As a core developer, I want core modules to contain no site checks, so that adding a site never changes core code.
2. As a core developer, I want each order filter condition to be a named unit, so that I can test and review it alone.
3. As a core developer, I want filters composed into one SQL statement, so that filtering runs in Oracle and large order tables stay fast.
4. As a core developer, I want filter values bound as variables, so that there is no SQL injection risk and Oracle can reuse cursors.
5. As a core developer, I want a step's site-specific decision isolated behind a narrow interface, so that shared step logic is written once.
6. As a core developer, I want a default implementation for every policy, so that a declared site with no overrides still works.
7. As a core developer, I want one time value per unit of work, so that all queries in a flow agree on "now" and tests are repeatable.
8. As a site onboarding engineer, I want to bring up a new site whose needs match existing variants by writing config only, so that no code change is needed.
9. As a site onboarding engineer, I want a site to override only the parameters it changes, so that site config stays short.
10. As a site onboarding engineer, I want the service to refuse to start on an unknown variant key, unknown field, or invalid parameter, so that config mistakes are caught before production.
11. As a support engineer, I want to see the final effective config for a site and where each value came from, so that I can explain site behavior.
12. As a support engineer, I want to see the final composed SQL per site and module, so that I can reproduce a query by hand.
13. As a support engineer, I want to ask why a specific order was not selected, so that I can answer site users quickly. (OPTIONAL O2)
14. As a DBA, I want a small, stable set of SQL texts whose predicates can use indexes, so that I can review execution plans per site.
15. As a reviewer, I want CI to fail when core depends on variant packages or mentions a site id, so that the design does not erode.
16. As a reviewer, I want every variant of an interface to pass the same contract test, so that swapping variants is safe.
17. As a migration engineer, I want to compare old per-site query results with the new composed query, so that I can prove a site migrated without behavior change. (OPTIONAL O8)
18. As a tech lead, I want a truly single-site behavior isolated and dated for review, so that it does not pollute shared variants. (OPTIONAL O4)

## Implementation Decisions

### CORE 1: Module layout

Start with packages in one Maven module. Dependency direction is one way:

```text
core         flows, filter composer, policy interfaces + defaults, resolver
capability   shared OrderFilter and PolicyFactory implementations  (depends on core)
site-config  site profiles                                         (data only)
```

`core` must not depend on `capability`.

### CORE 2: Site context

Every HTTP request and scheduled job resolves the site id once at entry and passes `SiteContext` explicitly down into flows and `Resolver` calls for the whole unit of work.

```kotlin
data class SiteContext(val siteId: String)
```

Rules:

- Pass `SiteContext` explicitly as a method parameter. Do not store it in `ThreadLocal` or rely on ambient state. Batch jobs often iterate several sites in one job, and Quarkus event loops or coroutines can switch threads.
- Only `Resolver` reads `SiteContext` to select behavior. Business code may use `siteContext.siteId` as a data value (for example, binding `WHERE o.site = :site` or stamping audit columns), but must never branch on it.

### CORE 3: Variant base interface

```kotlin
interface Variant<P : Any> {
    val key: String              // capability name, e.g. "due-within-days". No site names.
    val paramType: KClass<P>     // data class, validated with Bean Validation
}

object NoParams                  // used by variants that take no parameters
```

- Parameters are typed data classes validated with Bean Validation.
- When `paramType` is `NoParams`, the resolver supplies `NoParams` directly and does not deserialize. If config still provides a non-empty `params` for such a variant, fail startup.

### CORE 4: QueryContext and time

```kotlin
data class QueryContext(
    val now: LocalDateTime       // wall-clock time in the business time zone
)

interface TimeSource {
    fun now(): LocalDateTime
}
```

Rules:

- Create one `QueryContext` per unit of work and reuse it for every query in that unit.
- `now` is a `LocalDateTime` in the business time zone, which is the zone the date columns are stored in (the value legacy queries got from `SYSDATE`). Do not use `Instant` for binds: the JDBC driver converts it with the JVM default zone, and pods often run in UTC while the data is in local time.
- Production `TimeSource`: preferred default is to read the database time once per unit of work (`SELECT SYSDATE FROM dual`), because it keeps legacy semantics and avoids app/DB clock skew. Alternative: an injected `Clock` plus a configured `ZoneId`. Choose one for the whole service and report the choice.
- Tests use a fixed `TimeSource`.
- Filters must not write `SYSDATE` or `SYSTIMESTAMP` in SQL. They derive values from `ctx.now` and bind them.
- Column type rule: before writing a time predicate, check the column type. A `LocalDateTime` bind reaches Oracle as TIMESTAMP. Compared directly with a DATE column, Oracle converts the column side and the index on that column is not used. For DATE columns write `o.col <= CAST(:name AS DATE)`. For TIMESTAMP columns compare directly.
- Migration note: if the legacy query used `SYSDATE` at execution time, results for rows near the boundary can differ slightly in shadow comparison (O8). Treat this as expected and document it.

### CORE 5: OrderFilter

```kotlin
data class SqlFragment(
    val sql: String,
    val binds: Map<String, Any?> = emptyMap(),
    val listBinds: Map<String, Collection<Any>> = emptyMap()
)

interface OrderFilter<P : Any> : Variant<P> {
    fun toSql(params: P, ctx: QueryContext, ns: String): SqlFragment
}
```

Rules for every filter:

- Returns one boolean SQL expression, without the leading `AND`.
- References the order table only through the fixed alias `o`.
- Needs another table: use `EXISTS (SELECT 1 FROM x WHERE x.order_id = o.id AND ...)`. A filter must never require a new JOIN in the base query. This keeps any combination of filters safe (no row multiplication, no interference).
- All values are bound. No string concatenation of values.
- Stable SQL text: `SqlFragment.sql` must be the same string for the same `params`, whatever `ctx` holds. Only bind values may change between calls. Do not build different SQL depending on `ctx.now` or other runtime values. (List expansion is fine: list size comes from config and is fixed per site.)
- Prefixes every bind name with `ns` to avoid collisions (for example `:f2_cutoff` or `<f0_statuses>`).
- Scalar binds go into `binds` and use `:ns_name` placeholders.
- List binds go into `listBinds`, use the JDBI list template syntax `IN (<ns_name>)`, and are bound by the composer with `bindList`. Never put a `Collection` into `binds`.
- List parameter validation: annotate every list parameter with `@NotEmpty` and `@Size(max = 1000)` (Oracle IN limit; JDBI rejects empty lists).
- Because `<name>` is template syntax in JDBI, do not write any other `<identifier>` sequence in filter SQL.
- Runtime inputs scope: conditions that need request-specific input beyond `QueryContext` (user search criteria, a target line) belong in the module's base query, never in an `OrderFilter`. Filters take input from config and `QueryContext` only.

Examples:

```kotlin
data class DueWithinParams(
    @field:Min(1) val days: Int
)

class DueWithinDaysFilter : OrderFilter<DueWithinParams> {
    override val key = "due-within-days"
    override val paramType = DueWithinParams::class

    override fun toSql(params: DueWithinParams, ctx: QueryContext, ns: String): SqlFragment {
        val cutoff = ctx.now.plusDays(params.days.toLong())
        return SqlFragment(
            sql = "o.due_date <= CAST(:${ns}_cutoff AS DATE)",   // due_date is a DATE column
            binds = mapOf("${ns}_cutoff" to cutoff)
        )
    }
}

data class StatusInParams(
    @field:NotEmpty @field:Size(max = 1000) val statuses: List<String>
)

class StatusInFilter : OrderFilter<StatusInParams> {
    override val key = "status-in"
    override val paramType = StatusInParams::class

    override fun toSql(params: StatusInParams, ctx: QueryContext, ns: String) =
        SqlFragment(
            sql = "o.status IN (<${ns}_statuses>)",
            listBinds = mapOf("${ns}_statuses" to params.statuses)
        )
}
```

### CORE 6: Filter composer

- Each module owns a fixed base query and registers it through an `@ApplicationScoped` `OrderQuerySpec` bean:

```kotlin
interface OrderQuerySpec {
    val module: String    // e.g. "planning"
    val baseSql: String   // SELECT ... FROM orders o WHERE o.site = :site [AND module conditions]
    val tailSql: String   // "" or ORDER BY / FETCH FIRST ...; appended after all filters
}
```

- `baseSql` always includes `o.site = :site` and must end inside its WHERE clause. It must not contain GROUP BY, ORDER BY, FETCH, or FOR UPDATE; those go in `tailSql`.
- Final SQL = `baseSql` + one ` AND (fragment)` per resolved filter + `tailSql`.
- Request-specific conditions and their binds (see "Runtime inputs scope") are written in `baseSql` and bound by the module's own DAO on the composed query. The composer binds only `:site` and the filter binds.
- The composer and resolver collect all `OrderQuerySpec` beans through CDI `Instance<OrderQuerySpec>`. The resolver does not depend on module DAOs and does not hardcode module SQL.
- The composer appends each resolved filter as ` AND (fragment)`, merges `binds` and `listBinds`, and applies `bindMap` and `bindList` to the JDBI query.
- Combination is AND only. No OR, NOT, or nesting in config. If a site needs "A or B", write a new named filter that contains that logic.
- Filter order in the SQL follows the resolved profile order and is deterministic, so the SQL text per site and module is fixed. This allows cursor reuse and makes SQL easy to diff and review.
- At startup, compose the SQL for every declared site and registered module once (using a fixed dummy `QueryContext`; allowed by the stable SQL text rule). Log a one-line summary per site at INFO and the full SQL at DEBUG. Expose the full composed SQL on demand through `Resolver.explain(siteId)`.

### CORE 7: Policy and PolicyFactory

Use a policy only when parameters alone cannot express the difference.

- Extract only the differing decision, not the whole step. The shared step logic stays in `core`.
- Separate the runtime policy interface (callers see no parameter type) from the config-time factory. The resolver calls `bind(validatedParams)` at startup and caches the bound instance per `(siteId, policyType)`. Callers get full type safety with no casts.
- Each policy variation point has a point name. It is the key used under `policies` in the site profile, and every factory for that point declares the same name.
- Core ships a default `PolicyFactory` for every policy interface.
- Factories and bound policy instances are stateless and thread-safe.

```kotlin
interface PolicyFactory<P : Any, T : Any> : Variant<P> {
    val point: String            // variation point name in config, e.g. "priority-rule"
    val policyType: KClass<T>
    fun bind(params: P): T
}

// Runtime policy interface. Callers never see parameter types.
interface PriorityRule {
    fun comparator(): Comparator<Order>
}

class AllocateStep(private val resolver: Resolver) {
    fun run(site: SiteContext, orders: List<Order>) {
        val rule = resolver.policy(site, PriorityRule::class)
        val sorted = orders.sortedWith(rule.comparator())   // the only site-specific part
        // shared allocation logic for all sites
    }
}
```

Preference order when a difference appears:

1. Parameter on existing code
2. Parameter on an existing variant
3. New variant

### CORE 8: Site profile

Declarative config, version controlled, reviewed like code. Two layers in core: `default` then `sites.<siteId>`. Later layer overrides earlier.

```yaml
default:
  orderFilters:
    planning:
      - use: status-in
        params:
          statuses: [RELEASED, WIP]
  policies:
    priority-rule:
      use: fifo

sites:
  F15:
    orderFilters:
      planning:
        - use: due-within-days
          params:
            days: 7
    policies:
      priority-rule:
        use: due-date-first
  F18: {}
```

Merge rules:

- Every active site must be declared under `sites` (use an empty entry such as `F18: {}` for a site that uses defaults only). An undeclared site id fails fast at runtime; it never falls back to `default` silently.
- `orderFilters` are grouped by module (or query purpose), because modules select orders differently.
- Filter lists are additive across layers.
- Within one layer and module, a `use` key may appear at most once (fail startup on duplicates). If a site needs the same condition twice with different parameters, write a new named filter for that case.
- When a later layer uses the same `use` key as an earlier layer, it replaces the earlier `params` in place, keeping the original position. New keys are appended in declared order. The purpose is a fixed, predictable SQL text.
- To remove an inherited filter, state it explicitly: `{ use: status-in, enabled: false }`.
- `policies`: one variant per variation point; a later layer replaces the earlier entry completely.
- Unknown properties in the profile or in variant `params` fail deserialization.
- Config contains only keys and parameters. No SQL, no expressions, no scripts.
- The `default` layer should include the most selective common filters, so no site ends up with an unfiltered scan.

Use the project's existing config mechanism if it fits. Do not introduce a new config library without need.

### CORE 9: Resolver

The single entry point between core code and customization.

```kotlin
interface Resolver {
    fun orderFilters(site: SiteContext, module: String, ctx: QueryContext): List<SqlFragment>
    fun <T : Any> policy(site: SiteContext, point: KClass<T>): T
    fun explain(siteId: String): EffectiveProfile   // final values, source layer of each, composed SQL
}
```

Registration:

- Unless the codebase uses another pattern, mark `OrderFilter`, `PolicyFactory`, and `OrderQuerySpec` implementations `@ApplicationScoped` and collect them with CDI `Instance<OrderFilter<*>>`, `Instance<PolicyFactory<*, *>>`, and `Instance<OrderQuerySpec>`. Do not keep manual registration lists.

Runtime lookup:

- Calling `orderFilters`, `policy`, or `explain` with a site id not declared under `sites` throws an exception. Never fall back to `default` silently.

Startup validation (fail fast: the service does not start on any error):

- No duplicate filter keys. No duplicate `OrderQuerySpec.module` names. No duplicate factory keys within the same policy point.
- One-to-one mapping between `PolicyFactory.point` and `PolicyFactory.policyType`: one `policyType` does not use several point names, and two different `policyType` interfaces do not share a point name.
- Every `use` key in config exists in the registry. Every module key under `orderFilters` matches a registered `OrderQuerySpec.module`. Every key under `policies` matches a known point name.
- No duplicate `use` key within the same module inside one config layer.
- Every `params` deserializes strictly (unknown fields rejected) and passes Bean Validation.
- Every policy point resolves to exactly one factory for every declared site, and `bind(params)` succeeds.
- Every declared site and registered module composes to SQL without bind name collisions.

### OPTIONAL items

Decide each one from the actual project. Report: adopted or skipped, and why.

| ID | Item | Adopt when | Skip when |
|---|---|---|---|
| O1 | `group` profile layer between `default` and `site` (`default -> group -> site`, max three layers, groups do not inherit groups) | 3+ sites share the same set of overrides | Few sites, or overrides do not cluster |
| O2 | Diagnostic API: for one site and order id, run each filter alone (`SELECT 1 FROM orders o WHERE o.site = :site AND o.id = :id AND (fragment)`) and report which filters reject it | Support often asks "why was this order not picked" | Filters are few and obvious |
| O3 | Decision logging/metrics: site, variation point, variant key used | Production incidents need "core or variant?" answers | Low traffic, simple setup |
| O4 | Island package `ext-site-<id>`: single-site behavior implemented with the SAME `OrderFilter` / `PolicyFactory` interfaces, key prefixed with site id, with a review date | A need is confirmed to be one site only and cannot be named as a general capability | Every need so far is shared or parameterizable |
| O5 | Extension table per capability (same PK as core table) for extra data a variant needs | A variant needs persistent fields not shared by all sites | Variants only read existing columns |
| O6 | Hooks: core emits events, variants subscribe. Two kinds: in-transaction (failure fails the flow) and after-commit (failure isolated) | A site must do an extra action around a core step (notify, write extra record) | Differences are only filter and in-step decisions |
| O7 | Flow slots: named insertion points in a flow where config can add steps | A site needs an extra step between core steps | Step sets are identical across sites |
| O8 | Shadow comparison tool: run legacy per-site query and new composed query on the same data, diff the result sets | Migrating from existing per-site copies (expected for this project) | Greenfield |
| O9 | DB-backed list parameters, referenced via `EXISTS` | A list parameter can exceed 1000 items or changes often | Lists are short and stable |
| O10 | Runtime profile reload | Operations must change parameters without redeploy | Deploy is fast enough; prefer restart for safety |
| O11 | Split `core` / `capability` / `ext-site-*` into separate Maven modules | Package rules are being bypassed, or build isolation is needed | Package-level architecture tests are sufficient |

Notes on optional items:

- O4 is not a third mechanism. An island is an ordinary variant in a different package. Promoting it later means moving the class and renaming the key.
- O6 and O7 add real complexity. Do not build them speculatively.
- O10 changes the failure model (invalid config at runtime). If adopted, build and validate the full new profile snapshot (including policy binding and SQL composition) before an atomic swap, and keep the last known good profile on failure.
- O11: with separate modules, make sure variant classes are indexed for CDI discovery (Jandex) in each module.

### Hard rules

1. No site id comparison or site-specific branching in `core` or `capability`.
2. `core` does not depend on `capability` or `ext-site-*`.
3. Site config holds keys and parameters only. No logic.
4. Filter composition is AND only.
5. All filter values are bind variables (scalar `binds` or JDBI `listBinds`).
6. Filters reference only alias `o`; other tables via `EXISTS`.
7. Filter SQL text does not vary with `QueryContext` or other runtime values.
8. Flow step order is defined in code, not config.
9. Variant keys describe capability, not site (except O4 islands, which are explicitly prefixed).

## Testing Decisions

A good test here checks external behavior: which orders a query returns, which decision a policy makes. Do not assert on internal SQL string layout beyond what is needed for stability.

- Filter tests: run each filter against a real Oracle (Testcontainers or the project's test DB) with a fixed `QueryContext` and fixture rows that should pass and rows that should be rejected. Cover scalar binds and list binds. Do not test filters by string comparison only.
- Time tests: for each time-based filter, include rows just before and just after the boundary. Run at least one test with the JVM default time zone set to UTC to prove the result does not shift.
- Index check: for time predicates on DATE columns, verify once (EXPLAIN PLAN or review) that the predicate has no conversion on the column side.
- Stable SQL test: calling `toSql` twice with the same params and different `QueryContext` values returns the same `sql` string.
- Composer tests: multiple filters combine without bind collisions across `binds` and `listBinds`; output SQL is identical for the same profile; same-key override keeps the original position; `enabled: false` removes an inherited filter.
- Policy contract tests: one shared test suite per policy interface; every `PolicyFactory` implementation (defaults, shared capabilities, islands) must pass it.
- Profile matrix: for every site profile that actually exists, CI (a) resolves the profile, (b) executes the composed SQL once per module against Oracle, (c) runs the module's main flow once. Test real profiles, not all permutations.
- Startup validation tests: unknown key, unknown module name under `orderFilters`, duplicate `OrderQuerySpec.module`, unknown policy point, mismatched or shared point / `policyType` mapping, unknown config field, invalid / empty / oversized list params, non-empty params on a `NoParams` variant, duplicate `use` key in one layer, duplicate variant key, and missing policy each cause startup failure.
- Unknown site test: calling `Resolver` with an undeclared site id throws an exception and does not return `default` values.
- Tail test: a module with a non-empty `tailSql` (for example ORDER BY) still produces valid SQL with filters applied.
- Architecture tests:
  - Hard rule 2: ArchUnit rule that `..core..` does not depend on `..capability..` or `..ext..`.
  - Hard rule 1: ArchUnit cannot inspect string literals, so do not try to use it for this. Write a plain test that loads all declared site ids from `site-config` and scans the source files of `core` and `capability` for those ids as whole quoted string literals (whole-literal match avoids false hits on short ids such as "F1"). If detekt is configured in the repo, also add a custom rule that forbids equality checks and `when` branches on `siteId`.

Follow the existing test style and tooling in the codebase where present.

## Out of Scope

- Rule engine, expression language, or scripting in config.
- Config-driven step ordering or step removal.
- In-memory order filtering.
- Per-site branches, forks, or per-site deploy artifacts.
- UI for editing site profiles.
- Tenant-level data isolation or security beyond the `site` column.
- Hooks and flow slots, unless O6 / O7 are adopted.

## Further Notes

### Before writing code

1. Explore the repo: existing config mechanism, JDBI usage style, test setup, ArchUnit / detekt presence, JVM time zone of the deployment, and the column types (DATE or TIMESTAMP) of the order table's time columns.
2. Pick one module. Put the order query of 2-3 sites side by side. Extract the common base query and the per-site conditions.
3. Classify every difference found between site copies:
   - Bug fix present in some sites: merge into core for all sites.
   - Enhancement every site should have: make it core default behavior.
   - Overlapping customization (2+ sites): parameter, `OrderFilter`, or policy.
   - Single-site customization: parameter if possible, otherwise O4 island.
4. Report the classification, the `TimeSource` choice, and your OPTIONAL decisions. Then implement.

Handling the first two categories first usually removes a large share of the apparent customization.

### Rollout

- Migrate one module and one or two low-difference sites first. Prove equality with O8 before switching.
- Add remaining sites in batches. Do not switch all sites at once.

### Admission rule for new customization requests

Answer in order:

1. Can an existing variant with different parameters do it?
2. Can it be a general capability usable by any site?
3. Only then add a new variant, named by capability.

If a second site needs behavior similar to an island, promote the island to `capability`. Review islands on their review date and remove those of retired sites.

### Known limits

- Where to cut variation points cannot be decided in advance. Derive them from real differences; extract an interface when the second variant appears, not before.
- Two variants that modify the same data can conflict. Rely on explicit ordering and profile matrix tests.
- If one site's flow truly differs in structure, define a second flow for it and select the whole flow, instead of forcing it through many small variation points.
