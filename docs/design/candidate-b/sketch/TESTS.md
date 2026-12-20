# Test list, mapped to the spec's Testing Decisions

"core" tests are plain JUnit (no Quarkus, no Docker, `./mvnw -pl core test`). "app" tests are
`@QuarkusTest` on one shared Oracle Free container (OracleResource). Each DB test class owns its rows
by a distinct area or probe site id.

| Spec testing decision | Test (module) | How |
|---|---|---|
| Filter tests on real Oracle, pass and reject rows, scalar and list binds | `StatusInFilterTest`, `DueWithinDaysFilterTest`, `HasLineInFamilyFilterTest`, `MinPriorityFilterTest` (app) | `FilterProbe`: one filter alone, compiled and bound by the production composer, run through `Orders.select`; assert ids. Scalar: min-priority. Lists: status-in, has-line-in-family. |
| Time tests: rows just before and after the boundary; one run with JVM zone UTC | `DueWithinDaysFilterTest` tagged `time` (app) | Rows at cutoff - 1 s, cutoff, cutoff + 1 s (DATE has seconds). Surefire runs tag `time` again with `-Duser.timezone=UTC`; the default run uses Asia/Taipei. Same ids both times. `DbTimeSourceTest` (tag `time`): equals `SYSDATE` to the second under both zones. |
| Index check for DATE time predicates | `DateIndexTest` (app) | Run site A's planning query with real binds, then `DBMS_XPLAN.DISPLAY_CURSOR` on that cursor: no `INTERNAL_FUNCTION` / conversion on `DUE_DATE`. Not EXPLAIN PLAN: it types binds as VARCHAR2, so the column-side conversion a TIMESTAMP bind causes would not show. |
| Stable SQL: same params, different QueryContext, same SQL | `StableSqlTest` (core) | Structural here (`where` gets no context), kept as the spec's check: compile twice, same SQL; bind with two contexts, same SQL text, only `*From` values differ. |
| Composer: no bind collisions across scalars and lists; same SQL for the same profile; same-key override keeps position; `enabled: false` removes | `CompositionTest` (core) | Fake filters with clashing local names (`v`) in both kinds; asserts on resolved order and bind names, not on SQL layout. Plus: disabling a filter no earlier layer enabled fails. |
| Policy contract: one suite per policy interface, every factory passes | `PolicyContractTest` (app) | Sealed `PolicyContract` subclasses x every `PolicyFactory` bean (CDI). Missing contract, stale contract, missing params example, a point with no default factory in core (CORE 7): each fails. |
| Profile matrix: every real profile resolves, runs its SQL per module, runs the main flow once | `PlanningMatrixTest` (app) | For each `resolver.sites`: `explain` resolves; `PlanningFlow.run(resolver.open(site), PlanningInput("MATRIX"), capacity)` on fixture rows; asserts the plan is non-empty and each site's expected first order. |
| Startup validation, one failure per case | `ProfileProblemsTest` (core) | Table of (YAML snippet, fake registry) to expected (path, message fragment). Spec cases: unknown `use` key; unknown module under `orderFilters`; duplicate `OrderQuery.module`; unknown policy point; point not the companion of its type, two points with one name (the spec's mismatched/shared point and type); unknown config field; invalid, empty and oversized list params; non-empty params on a NoParams variant; duplicate `use` in one layer; duplicate variant key; missing policy. Added: error path names the layer that wrote the entry; default params validated even when every site disables them; disabling a non-inherited filter; params on a disabled entry; duplicate YAML key; `B:` with no body; key naming a site; filter SQL with a quote, SYSDATE, JOIN or a hand-written placeholder; base SQL without `o.site = :site`, with ORDER BY, or using an `f0_` name. |
| Unknown site throws, never returns default values | `UnknownSiteTest` (core and app) | `open("Z")`, `explain("Z")` throw `UnknownSite`; `POST /sites/Z/planning/runs` is 404. |
| Tail: non-empty tailSql still valid with filters | planning itself (`ORDER BY o.id`), run by `PlanningMatrixTest`; `CompositionTest` asserts the tail follows the last filter | |
| Architecture, hard rule 2 (ArchUnit) | `HardRuleTest` (app) | `msr.core..` depends on no `msr.capability..`, `msr.ext..`, `msr.legacy..`. Also: only `msr.core.custom` and `msr.app` touch Jdbi, Handle or CompiledProfiles. |
| Architecture, hard rule 1 (source scan) | `HardRuleTest` (app) | Site ids from `site-profiles.yaml`; every `src/main/kotlin/msr/{core,capability}` file of the reactor; whole literals `"A"` and `'A'`. Plus no ambient clock (`LocalDateTime.now(` and friends). detekt is not configured, so no detekt rule. |
| O8 shadow comparison | `PlanningShadowTest` (app), `ShadowProofTest` (app) | See `app/src/test/kotlin/msr/shadow/`. `ShadowProofTest` feeds each proof made-up diffs over the shadow fixture rows and checks it refuses what it should: a non-deleted row, a conjunct absent from production SQL, an id missing on one side claimed as a duplicate, an OnlyNew row that stays at legacy now. A proof that accepts anything fails here. |

Added beyond the spec:

| Test | Why |
|---|---|
| `FilterContractTest` (app) | Every `OrderFilter` bean, with `ParamExamples`, compiles alone and runs on Oracle: a filter no profile uses yet is still exercised. Missing example fails. |
| `AllocateTest` (core) | The shared step, pure. |
