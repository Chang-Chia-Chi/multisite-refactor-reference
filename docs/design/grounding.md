# Grounding for the design arena

Read this, then `docs/spec.md` in full. The spec is the contract.

## What we are building

A runnable reference repository that other coding agents copy from when they refactor a
messy legacy multi-site codebase into the spec's shape. The audience is an agent that opens
only a few files, copies the nearest example and takes the shortest path that compiles.
So the repository must:

1. Contain a deliberately messy LEGACY part: three per-site copies (sites `A`, `B`, `C`,
   neutral ids) of one module (order planning: select orders, sort, allocate). The mess
   must be realistic: ThreadLocal site id, string-concatenated SQL with literal values,
   `SYSDATE` in SQL, a JOIN to another table that multiplies rows, an in-memory filter
   after the query, a `when (site)` sort decision, and one bug fixed in one copy only.
2. Contain the REFACTORED part built to the spec (CORE 1 to CORE 9, hard rules).
3. Prove the refactor: an O8 shadow comparison that runs each legacy site query and the
   new composed query on the same Oracle data and diffs the result sets. Each expected
   difference (the bug fix, JOIN duplicates removed, SYSDATE vs bound now) is listed
   with its classification; anything else fails the test.
4. Carry an agent playbook (`AGENTS.md`), `GLOSSARY.md` (domain terms only, no
   implementation) and ADRs for the hard-to-reverse choices.
5. Pass `./mvnw verify` with Docker running (Testcontainers Oracle Free).

The site ids, module name, filter keys and policy names are ours to choose. The spec's
`F15`, `status-in`, `fifo` are illustrations only.

## Environment facts (confirmed on this machine)

- Build: Maven only, via the Maven wrapper (3.9.16). No Gradle anywhere.
- JDK 22 installed; compile with release / jvmTarget 21.
- Quarkus 3.24.5 platform BOM, quarkus-junit5, quarkus-kotlin cached locally. Other
  Quarkus extensions will download.
- Kotlin maven plugin versions available: 2.2.0 and others. Pick one Quarkus 3.24 supports.
- JDBI 3.54.0 / 3.56.0 cached; quarkiverse `quarkus-jdbi` exists. Either a CDI producer of
  `Jdbi` over the Agroal datasource or the quarkiverse extension is acceptable.
- ojdbc11 23.26.4.0.0, Testcontainers 2.0.5 `testcontainers-oracle-free`, image
  `gvenzl/oracle-free:23-slim-faststart` already pulled. ArchUnit 1.5.1.
- Jackson YAML 2.19.2 and jackson-module-kotlin cached.
- Docker has about 7.4 GB; another Oracle container from another project is running.
  Tests must start their own (Testcontainers), never reuse that one.

## Owner decisions (2026-12-21)

- New repo at `C:/dev/multisite-refactor-reference`.
- Real Quarkus, so CDI `Instance<...>` collection is proven, not just described.
- Three legacy sites with the full set of smells above.
- Arena: two designs, then synthesis.

## A prior candidate (Gemini, never compiled) and what is wrong with it

Its shape: package `core.customization` holding `CoreContracts.kt` (all contracts),
`OrderFilterComposer` (compose + bindToQuery), `SiteProfileModel` (Jackson YAML DTOs with
`params: Map<String, Any?>`), `SiteProfileCompiler` (pure Kotlin merge and validation,
returns `Map<siteId, CompiledSiteState>`), `DefaultResolver` (@Startup wrapper that loads
`site-profiles.yaml` from the classpath). `core.planning` holds `PlanningOrderQuerySpec`,
`PlanningOrderDao` (binds request input, calls resolver + composer), `PriorityRule` with
the default factory, `AllocateStep`. `capability.filter` and `capability.policy` hold the
variants. Tests: ArchUnit core-to-capability rule, a site-literal source scan, and
compiler unit tests.

Worth keeping: the pure, Quarkus-free compiler (startup validation is unit-testable);
the before/after mapping; LinkedHashMap merge that keeps position on override.

Problems to avoid:

1. Never compiled. Template SQL `<f0_statuses>` with `bindList`, `Instance<OrderFilter<*>>`
   injection from Kotlin, LocalDateTime bind against a DATE column: none was run.
2. No test touches Oracle. Its "UTC time zone" test only checks Kotlin arithmetic; the
   real risk sits in the JDBC conversion.
3. No shadow comparison, which is the one thing that makes a messy refactor safe. Its own
   example changes behavior silently: legacy JOIN to holds returns an order twice when
   it has two holds; EXISTS returns it once.
4. Before/after do not line up (an in-memory `priority >= 3` filter with no matching
   filter class and no priority column).
5. The policy "contract test" is one loop over two instances, not a reusable suite a new
   factory is forced into.
6. Error messages blame `sites.X` for params that came from `default`; default params
   that every site disables are never validated.
7. Callers (the DAO) must coordinate resolver + composer + bind order: three calls to
   do one thing.

## Questions the design must answer

- What is the smallest public surface a module DAO uses to run its order query?
  (Candidate to beat: one call that takes site, ctx, module spec and a lambda for
  request binds.)
- Where does the profile live and how is it parsed, given "use the existing config
  mechanism if it fits" and the need for strict unknown-field rejection on typed params?
- How do legacy and new code coexist in one repo without the legacy part tripping the
  hard-rule tests, while still being compiled and run by the shadow test?
- How does the shadow test define "expected difference" so an agent cannot hide a real
  regression by adding it to an allow list?
- How is the policy contract suite made mandatory for every factory (derive the list of
  implementations, do not hand-sync it)?

## Spike results (2026-12-21, throwaway project)

- PROVEN: Quarkus 3.24.5 + Kotlin 2.1.21 (the BOM's version) + kotlin-maven-allopen on
  `@ApplicationScoped`, Maven build: `Instance<OrderFilter<*>>` injected into a Kotlin
  bean collects both `OrderFilter<DaysParams>` and `OrderFilter<NoParams>` beans.
- BOM pins: Testcontainers 1.21.3, ojdbc11 23.6, Jackson 2.19.2. JDBI is not in the BOM
  (use 3.54.0). Quarkus Dev Services for Oracle needs Docker.
- PENDING (Docker is off until the owner starts it): `bindList` with `<f0_statuses>`,
  LocalDateTime bind vs DATE column under UTC / Asia/Taipei / New York JVM zones,
  `SELECT SYSDATE` mapped to LocalDateTime, EXPLAIN PLAN for `CAST(:c AS DATE)`.
