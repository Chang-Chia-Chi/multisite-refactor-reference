# Synthesized design: multi-site refactor reference

This file is the contract for implementation. Base: candidate A
(`docs/design/candidate-a/`). Grafts and cuts are listed below; where this file and
candidate A disagree, this file wins. Where both are silent, `docs/spec.md` wins.

## Problem

See `docs/design/grounding.md` and candidate A's "Problem". In short: a runnable
single-module Maven / Quarkus / Kotlin / JDBI / Oracle repository that other agents copy
from when merging messy per-site copies, with the legacy copies, the refactored code and
an O8 shadow comparison that proves the refactor.

## Usage (caller's view)

Unchanged from candidate A "Usage", except the shadow call site, which follows the
grafted shadow core:

```kotlin
// a flow (core)
fun run(site: SiteContext, ctx: QueryContext, request: PlanRequest): AllocationPlan {
    val candidates = resolver.select(site, ctx, orders, request)
    val sequenced = candidates.sortedWith(resolver.policy(site, SequenceRule).comparator())
    return allocate(sequenced, request.capacity)
}

// the entry (outside core): resolve site once, read time once
val site = SiteContext(siteId)
val ctx = QueryContext(timeSource.now())
planningFlow.run(site, ctx, request)

// the shadow test (one site)
Shadow.compare("B", legacyIds, newIds, declared = setOf(
    BugFixMovedToCore("o.is_deleted = 'N'"), JoinDuplicatesRemoved, BoundNowReplacesSysdate), evidence
).assertClean()
```

## Shape

Candidate A's module map, packages and data flow, with these changes.

### Grafted from B

1. Shadow core: B's `sketch/app/src/test/kotlin/msr/shadow/Shadow.kt` replaces A's
   `ExpectedDifference.kt` and `ShadowComparison.kt`. Pure `Shadow.compare` over id
   lists; sealed `RowDiff`, `Verdict` (with refusals), closed sealed `MigrationChange`;
   `idle` declarations fail (A's must-fire, same idea); new-side duplicates fail first.
   `BugFixMovedToCore(conjunct)` proves by: conjunct occurs verbatim in this site's
   `resolver.explain(...)` SQL AND the row fails it in Oracle.
   `BoundNowReplacesSysdate` proves by re-running the production path (`resolver.select`)
   with `now = legacy statement's SYSDATE` and comparing membership. Legacy SYSDATE is
   pinned by reading `SELECT SYSDATE FROM dual` before and after the legacy call and
   retrying until both reads agree (DATE has second resolution). The new side's `now`
   is that value minus 2 hours so boundary rows fire deterministically; document it.
2. Typed policy points (B's `PolicyPoint`): a policy interface declares
   `companion object : PolicyPoint<SequenceRule>("sequence-rule", SequenceRule::class)`;
   `PolicyFactory<P, T>` exposes `val point: PolicyPoint<T>`; the call is
   `resolver.policy(site, SequenceRule)`. Point and type are one-to-one by construction;
   keep a startup check that two points do not share a name. Deviation from CORE 7/9
   (`KClass` lookup); record it in an ADR.
3. Policy contract suite derived, not hand-synced (B's `PolicyContracts.kt` idea):
   factories come from CDI `Instance<PolicyFactory<*, *>>`; one abstract contract class
   per point; the test fails for a point with no contract or with no core default
   factory. Contracts check generic properties (total order, deterministic, permutation
   of the input, stable under input reversal), not hand-written expected orderings.
   Params per factory come from one `ParamExamples` map that must cover every factory
   key with non-NoParams params (fail closed).
4. Quote guard: filter SQL (the fragment) must not contain `'`, `SYSDATE`,
   `SYSTIMESTAMP`, or the word `JOIN`; checked at startup. Values (including flags such
   as `'Y'`) are bound. This replaces A's D9: the schema keeps realistic `'Y'/'N'`
   flags (`is_deleted`, `active`), as real legacy does.
5. Ambient-clock scan (B): a source test fails if `core` or `capability` calls
   `LocalDateTime.now`, `Instant.now`, `Clock.system`, `SYSDATE` in Kotlin strings, or
   `System.currentTimeMillis`. The only `now` in main code is the `TimeSource` impl.

### Kept from A (selected)

- One Maven module, packages `core`, `core.profile` (internal, ArchUnit-fenced),
  `core.planning`, `capability.filter`, `capability.policy`; site config at
  `src/main/resources/site-config/site-profiles.yaml`.
- Spec names: `SiteContext`, `QueryContext`, `TimeSource`, `Variant`, `NoParams`,
  `SqlFragment`, `OrderFilter.toSql(params, ctx, ns)`, `OrderQuerySpec`,
  `PolicyFactory`, `Resolver`, `EffectiveProfile`. Bean Validation on params.
  `@ApplicationScoped` beans collected by CDI `Instance` (spike-proven).
- `Resolver.select(site, ctx, spec, input): List<R>` as the one door to an order query
  (A's D1, D2); `OrderQuerySpec<I, R>` owns base SQL, tail SQL, request binds, row type.
- Pure profile compiler: strict Jackson YAML, per-layer validation before merge, errors
  name the layer, all errors reported at once, SQL composed once at startup.
- Legacy as frozen copies in `src/test/.../legacy/` (A's D11), three sites A, B, C with
  the full smell list; ArchUnit fences legacy both ways.
- TimeSource = database `SELECT SYSDATE FROM dual` once per unit of work.
- Variants: `status-in`, `due-within-days`, `min-priority`, `qualified-tool-exists`
  (EXISTS); point `sequence-rule`: `fifo` (core default), `due-date-first`,
  `priority-band {rushAt}`.
- Index check: EXPLAIN PLAN with a negative control (A's DueWithinDaysTimeTest). If a
  bind is typed VARCHAR2 by EXPLAIN PLAN, use a typed literal
  (`CAST(TIMESTAMP '...' AS DATE)`) to stand for the TIMESTAMP bind; no catalog grants.

### Cut (over-built for a template agents copy)

- A's per-call recomposition of SQL and per-call `binds()` vs placeholder check
  (JDBI rejects unbound names; StableSqlTest covers hard rule 7). The startup check that
  request placeholders do not collide with the filter namespace stays.
- A's legacy SHA-256 freeze and the mutation canary.
- B's three-module reactor, `SiteWork`, `FilterSql` DSL, `init { require }` params,
  REST entry, Testcontainers 2.0.5, Kotlin 2.2.0.

## Synthesis decision

Base A: the cross-judge and the orchestrator agreed independently. A wins on
copyability into single-module targets (4 vs 2), spec fidelity (4 vs 2) and build risk
(4 vs 2). B's strongest guarantees rest on a Maven module wall that target codebases do
not have. B wins on the shadow core (pure, generic, proofs tied to production SQL, works
when legacy is still main code) and on typed policy points; both are grafted. Rejected
graft: B's `SiteWork` token (without the module wall its `internal` constructor
enforces nothing; the ambient-clock scan covers the main hole: a second `now`).
Rejected: B's `FilterSql` DSL (most of its protection is reached by startup checks plus
the stable-SQL test, at no cost in spec distance).

## Tradeoffs accepted

- `Resolver` depends on JDBI (it runs the query) in exchange for one door per query.
- The 2 h simulated skew in the shadow test, in exchange for the time class firing on
  every run.
- Filter fragments may carry no quoted literal at all, in exchange for an easy startup
  guard on hard rule 5.
- A caller can still build `QueryContext` by hand at an entry; the scan forbids clocks
  in core and capability, and AGENTS.md shows the one entry pattern.

## Alternatives considered

See candidate A and candidate B "Alternatives considered", and B as a whole (module wall,
token, filter DSL).

## Open questions and risks

- Docker is required for Oracle tests; the owner starts it.
- `devservices.init-script-path` list support in 3.24.5: fall back to one script.
- JDBI mapping to Kotlin data classes: use `KotlinMapper`/`ConstructorMapper` with
  `-java-parameters`, or a hand row mapper in the spec, whichever builds first.

## Next implementation step

Contracts, the pure compiler and `ProfileCompilerTest` (no Docker), then the Oracle
spike tests from grounding.md as real tests.
