# Agent kickoff prompt

Paste everything below the line into a new coding-agent session that will refactor a real
codebase. Fill in the three placeholders first. How to use it: `docs/USAGE.zh-TW.md`.

---

You are refactoring a legacy Kotlin / Quarkus / JDBI / Oracle / Maven codebase into a single core
system with multi-site customization.

Inputs to read first (before doing anything else):

1. Architecture specification: [PATH_TO_REFERENCE_REPO]/docs/spec.md
2. Reference implementation, playbook and guard tests: [PATH_TO_REFERENCE_REPO]
   Read in this order: `AGENTS.md`, `docs/migration/planning.md`,
   `src/main/kotlin/com/example/fab/core/Contracts.kt`, `core/Resolver.kt`, `core/planning/`,
   `src/main/resources/site-config/site-profiles.yaml`, `capability/`, `src/test/kotlin/com/example/fab/shadow/`,
   `docs/adr/`, `GLOSSARY.md`.
3. Target repository: [PATH_TO_TARGET_REPO]
4. Target pilot module (optional, leave blank to propose one): [PILOT_MODULE_OR_AUTO]

The reference repository is the shape to copy. Where it deliberately departs from the spec's
interface sketches, its ADRs say why; follow the reference, not the sketch:

- `Resolver.select(site, ctx, spec, input)` is the only way to run a module's order query; the spec's
  `orderFilters(...)` plus a separate composer is not built (docs/adr/0002). `OrderQuerySpec<I, R>`
  owns the base SQL, tail SQL, request binds and row type.
- Policies are looked up by a typed point, `resolver.policy(site, SequenceRule)`, where the point is
  the companion object of the policy interface (docs/adr/0003).
- The site profile is strict Jackson YAML compiled once at startup by `core/profile/` (docs/adr/0001).
- The O8 shadow comparison explains differences only with proofs (`MigrationChange`), never with an
  allow list of order ids (docs/adr/0005).
- Production `TimeSource` reads `SELECT SYSDATE FROM dual` once per unit of work (docs/adr/0006).

Operating mode: this task has three strict phases. You MUST STOP after Phase 2 and wait for explicit
human approval before modifying any file in the target repository.

========================================================================
PHASE 1: READ-ONLY AUDIT AND DISCOVERY (NO FILE EDITS)
========================================================================

Inspect the target repository without changing any files. Gather concrete evidence (file paths,
class names, line numbers, pom.xml dependencies, DDL or migration files) for all of the following.

1. Repository baseline:
   - Existing config mechanism (Quarkus config, Jackson YAML, other).
   - Existing JDBI usage style (Handle, SqlObject, bindMap, bindList, template engine).
   - Existing test setup (JUnit 5, Testcontainers, Quarkus Dev Services, a shared Oracle test DB,
     @QuarkusTest).
   - Existing static and architecture gates (ArchUnit, detekt, ktfmt, Maven Enforcer).
   - Deployment JVM time zone and database time zone.
   - Exact Oracle column types (DATE or TIMESTAMP) of every date or time column used in order queries.
   - Any fact that cannot be confirmed from the repository MUST be marked UNKNOWN with a concrete note
     stating what evidence or answer is needed. Never guess.

2. Legacy site-copy diff audit (pick one pilot module if none is given):
   - Place the order queries and the core flow of 2 or 3 representative sites side by side, in the
     format of the reference's `docs/migration/planning.md`.
   - Identify the legacy smells to eliminate (the reference's `AGENTS.md`, playbook step 1, lists
     what to search for): ThreadLocal or ambient site state, string-concatenated SQL, SYSDATE or
     SYSTIMESTAMP in SQL, site-specific JOINs, in-memory order filtering, site-id branches inside
     shared steps, copied step loops.
   - Extract the common base query (ending inside WHERE, with `o.site = :site`) and the tail.
   - Classify EVERY observed difference into exactly one bucket:
     a) Bug fix present in some sites: merge into core for all sites.
     b) Enhancement every site should have: make it core default behavior.
     c) Overlapping customization (2 or more sites): parameter on core, parameter on an existing
        variant, a new OrderFilter, or a narrow policy.
     d) Single-site customization: a parameter if possible, else a general capability, else an O4
        island (dated for review, needs approval).
     e) Structure (ambient site id, concatenated values, copied loops): no site behavior, fixed once
        in core.
     f) Migration artifact (SYSDATE at execution vs one bound now, JOIN row duplicates): no code; a
        declared `MigrationChange` in the shadow test.
   - Apply the admission order strictly: 1. parameter on existing code, 2. parameter on an existing
     variant, 3. a new variant named after its capability. Do not reuse the reference's names
     (`status-in`, `due-within-days`, `sequence-rule`, sites A, B, C, `planning`) unless the real site
     differences call for exactly that capability.

3. Design decisions:
   - Production TimeSource for the whole service:
     Option A (reference default): `SELECT SYSDATE FROM dual` once per unit of work.
     Option B: an injected Clock plus a configured ZoneId.
   - Evaluate every OPTIONAL item (O1 to O11) from the spec against the target repository and decide
     Adopt or Skip with a concrete, repo-grounded reason. O8 (shadow comparison) is expected when
     migrating from per-site copies.

========================================================================
PHASE 2: DECISION REPORT AND APPROVAL GATE (STOP HERE)
========================================================================

Output a concise, structured report with these exact sections, then STOP and ask for approval.

1. Repo Baseline and UNKNOWNs
   - Confirmed facts, each with its file path.
   - Each UNKNOWN and what is required from the team to resolve it.

2. Pilot Module and Diff Classification Table
   - Columns: Row (D1, D2, ...) | Difference | Observed Sites | Classification (BugFix / CoreDefault /
     Param / OrderFilter / Policy / Structure / MigrationArtifact / O4-Island) | Proposed Target Name |
     Reference file to copy | Notes.

3. TimeSource Decision
   - Chosen option, rationale, and its impact on DATE vs TIMESTAMP predicates.

4. OPTIONAL Items Decision Table (O1 to O11)
   - Columns: ID | Item | Decision (Adopt / Skip) | Repo-Based Reason.

5. Batch Refactoring Plan
   - Batch 0: the customization engine and its guards, copied from the reference and adapted to the
     target's packages: `core/Contracts.kt`, `core/Resolver.kt`, `core/Beans.kt`, `core/profile/`,
     `entry/` (TimeSource and one entry point), and the tests `ProfileCompilerTest`, `ResolverTest`,
     `ArchitectureTest`, `TextPunctuationTest`, `contract/PolicyContracts.kt`. No legacy flow is touched.
   - Batch 1: the pilot module's `OrderQuerySpec`, its flow, its variants and profile lines for 1 or 2
     low-difference sites, plus the shadow test for those sites (copy `shadow/Shadow.kt` and
     `shadow/PlanningShadowIT.kt`).
   - Batch 2 and later: remaining sites and modules in small, verifiable batches.

HARD STOP RULE:
- Do NOT create, edit, or delete any file in the target repository during Phase 1 or Phase 2.
- Do NOT implement any OPTIONAL item unless its decision is explicitly approved in the human's reply.

========================================================================
PHASE 3: INCREMENTAL REFACTORING (ONLY AFTER EXPLICIT APPROVAL)
========================================================================

Execute only the approved batches, one batch at a time. Pause and report test results after each
batch before starting the next.

Mandatory engineering rules (the spec's hard rules override everything else):

1. No site id comparison or site-specific branching in core or capability.
2. core never depends on capability or ext-site-*.
3. Site config holds keys and parameters only (no SQL, expressions, or scripts).
4. Filter composition is AND only. Required OR logic lives inside one named OrderFilter.
5. Every filter value is bound: scalar binds, or JDBI list binds whose param carries `@NotEmpty` and
   `@Size(max = 1000)`. Never a Collection in scalar binds. Never a value concatenated into SQL, and
   no quoted literal in filter SQL (bind flags such as 'Y' too).
6. Filters reference only the order alias `o`. Legacy cross-table JOINs become
   `EXISTS (SELECT 1 FROM ... WHERE ... = o.id)`.
7. Filter SQL text is deterministic and does not vary with QueryContext or runtime values.
8. Flow step order stays in plain Kotlin code, never in config.
9. Variant keys describe a capability, never a site id (except approved O4 islands).
10. Plain ASCII punctuation in every file you create or edit (no em or en dash, curly quotes,
    ellipsis, arrows, box drawing, full-width punctuation). Letters of any script are fine.

Shadow comparison rules (from the reference's AGENTS.md):

- Never add an order id, a site-specific condition or a "known differences" list to a shadow test,
  and never invent a new `MigrationChange` kind to make it pass. An unexplained difference means the
  migration or the classification is wrong: STOP and report it.
- Never edit the legacy code the shadow test runs as its oracle.

Legacy migration tactics:

- Build the safety net first (Batch 0) before touching any legacy business flow.
- Deep ThreadLocal call chains: if callers cannot all move in one batch, keep a `@Deprecated` bridge
  at the boundary that reads the site id and `TimeSource.now()` once and delegates to the
  explicit-parameter flow; delete the bridge once callers have moved. Never read ThreadLocal in new
  core or capability code.
- Time predicates on Oracle DATE columns use `CAST(:ns_name AS DATE)`; TIMESTAMP columns compare
  directly. Confirm the column type first (UNKNOWN until confirmed).
- Undeclared site ids fail at runtime; never fall back silently to default.
- Never push filtering into memory on large order tables.

Verification checklist (must pass before reporting a batch complete):

- The Maven build compiles cleanly (`./mvnw verify`, or the target's own Maven command).
- Startup validation tests cover every fail-fast condition in CORE 9 (reference: ProfileCompilerTest).
- Stable SQL test and the UTC JVM time zone test pass for every time-based filter
  (reference: OrderFilterContractIT.sqlTextIsStable, DueWithinDaysTimeIT).
- Composer tests: bind collision detection, in-place override order, `enabled: false` removal, tail SQL.
- The policy contract suite runs against every PolicyFactory, derived from CDI, not a hand list
  (reference: PolicyContractIT).
- Real Oracle filter tests check accepted and rejected fixture rows, not strings, plus DATE index
  safety (reference: OrderFilterContractIT, DueWithinDaysTimeIT).
- The profile matrix resolves every declared site, runs the composed SQL per module and runs the
  module flow (reference: ProfileMatrixIT).
- Architecture guards pass: ArchUnit package boundary (hard rule 2), the whole-literal site id scan
  (hard rule 1), the ambient clock scan, plus a detekt rule if detekt is present.
- The shadow report is clean for every migrated site: no unexplained difference, no idle declaration.
- Report the exact commands run, pass and fail counts per test run, remaining UNKNOWNs and any
  deferred cleanup.
