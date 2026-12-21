# AGENTS.md

This repository is a worked example of refactoring a messy multi-site codebase into the shape of
`docs/spec.md`. `src/test/kotlin/com/example/fab/legacy/` holds three drifted per-site copies of one
module (planning); `src/main/` holds the same behavior refactored; the shadow test proves they agree.
When you refactor a real codebase, copy from here. Domain words: `GLOSSARY.md`.

Every rule below names the test that fails when you break it. "Review only" means no test enforces
it. Finish every change with `./mvnw verify` (Docker running). `./mvnw test` runs the Docker-free
tests in seconds.

## Where things are

- `core/Contracts.kt`: every type you implement or receive. Read its KDoc first.
- `core/Resolver.kt`: the only service a module calls (`select`, `policy`; support uses `explain`).
- `core/planning/`: the example module. Copy its shape for a new module.
- `capability/filter/`, `capability/policy/`: shared variants. The table in playbook step 3 says which
  file is the example for which kind of legacy difference.
- `entry/Entry.kt`: where a unit of work starts (site id resolved once, time read once).
- `src/main/resources/site-config/site-profiles.yaml`: which variants each site uses.
- `docs/migration/planning.md`: the legacy copies side by side and their classification.
- `docs/adr/`: the hard-to-reverse decisions.

## The playbook: find, classify, move, prove

Do one module at a time, and one or two low-difference sites first.

1. **Find.** In each site copy of the module, list every difference. Search for: `ThreadLocal` and
   holder objects, `when (site`, quoted site ids, SQL built with `+`, `SYSDATE` / `SYSTIMESTAMP`,
   `JOIN` in order queries, `.filter {` right after a query, sorts inside site branches.
   Example of every one of them: `legacy/` (each file lists its smells).
2. **Classify.** Copy `docs/migration/planning.md` to `docs/migration/<module>.md`. Put the copies'
   queries side by side, extract the common base query, one row per difference, one class per row:
   - bug fix present in some copies: core base query, all sites (row D1);
   - enhancement every site should have: core default;
   - overlapping customization (2+ sites): in this order, a param on an existing variant, a new
     filter, a new policy (rows D2 to D4, D6);
   - single-site customization: a param if possible, else a general capability (row D5); if neither
     fits, STOP and report (islands, O4, are not adopted here);
   - structure (site id from ambient state, values concatenated, copied loops): row D7;
   - migration artifact (SYSDATE at execution, JOIN duplicates): no code, a MigrationChange in the
     shadow test (rows D8, D9).
   Report the table, the TimeSource choice and the OPTIONAL decisions before writing code.
3. **Move.** Copy the nearest example. Record where each row went in the "Where it went" column of
   `docs/migration/<module>.md`, not in code comments (the code says what it does; the table says why).

   | You found | Write | Copy | Proven by |
   |---|---|---|---|
   | a condition on a literal value | an OrderFilter, value bound | `capability/filter/MinPriorityFilter.kt` | OrderFilterContractIT |
   | `IN ('X','Y')` | an OrderFilter with a list bind | `capability/filter/StatusInFilter.kt` | OrderFilterContractIT |
   | `SYSDATE + n` | an OrderFilter deriving from `ctx.now`; check the column type first | `capability/filter/DueWithinDaysFilter.kt` | DueWithinDaysTimeIT |
   | a JOIN used only to filter | an OrderFilter with EXISTS | `capability/filter/QualifiedToolExistsFilter.kt` | OrderFilterContractIT, PlanningShadowIT |
   | `.filter {}` after the query | an OrderFilter (never keep it in memory) | `MinPriorityFilter.kt` | PlanningShadowIT |
   | a request value in the SQL | a `:name` in the module's base query, value from `binds(input)` | `core/planning/Planning.kt` (PlanningOrderQuery) | ProfileMatrixIT |
   | a bug fixed in one copy | a conjunct of the base query | `PlanningOrderQuery.baseSql` | PlanningShadowIT (BugFixMovedToCore) |
   | `when (site)` choosing how a step works | a policy point, a core default, capability factories | `core/planning/SequenceRule.kt`, `capability/policy/*` | PolicyContractIT, PlanningShadowIT.sequenceMatchesLegacySort |
   | the site id from ambient state | `SiteContext` parameter, built at the entry | `entry/Entry.kt` | review only |
   | copied step loops | one shared function in core | `allocate()` in `Planning.kt` | AllocateTest |

   Then add each site's lines to `site-profiles.yaml`, citing the row. Startup (and
   ProfileCompilerTest) rejects any bad key, field or value.
4. **Prove.** Add the module's legacy copies to a shadow test (copy `shadow/PlanningShadowIT.kt`),
   declare per site only the MigrationChange kinds your table names, add fixture rows (copy
   `src/test/resources/shadow/planning-fixture.sql`: per site, rows both sides select, one row each
   filter rejects, one row per declared change), then `./mvnw verify`. Done means: every filter has
   an Oracle case, the shadow report is clean for every site, nothing idle.

## Recipes for later changes

1. Bring up a site: add `X: {}` or its overrides under `sites`, add rows for it to
   `src/test/resources/db/fixture.sql` line LM. Fails until done: ProfileMatrixIT.everySiteEveryModule.
2. Change a parameter: edit the YAML. Startup and ProfileCompilerTest reject bad values.
3. Add a filter: copy the closest file in `capability/filter/`, add a FilterCase. Fails until done:
   OrderFilterContractIT.everyFilterHasACase.
4. Add a policy factory for an existing point: copy `DueDateFirstFactory` (no params) or
   `PriorityBandFactory` (params; add its ParamExamples entry). Fails until done: PolicyContractIT.
5. Add a variation point: only when params cannot express the difference. Interface with a
   `companion object : PolicyPoint<...>`, a default factory in core, a line in the YAML `default`
   layer, a `PolicyContract` subclass. Fails until done: startup ("no factory chosen"), PolicyContractIT.
6. Add a module order query: copy `PlanningOrderQuery` and `PlanningFlow`, add a ModuleCase. Fails
   until done: ProfileMatrixIT.everyModuleHasACase.

## Never

- Compare or branch on a site id in `core/` or `capability/`. ArchitectureTest.noSiteLiterals (the
  `when`/`==` form without a literal: review only).
- Import `capability` or `entry` from `core`. ArchitectureTest.coreDoesNotDependOnCapability.
- Import `core.profile` from a module or variant. ArchitectureTest.profileInternalsStayInsideCore.
- Read a clock in `core/` or `capability/` (`LocalDateTime.now`, SYSDATE in SQL). ArchitectureTest.noAmbientClock.
- Put a quote, SYSDATE, SYSTIMESTAMP or JOIN in filter SQL, or vary its text with time. Startup
  (checkFragment) and OrderFilterContractIT.sqlTextIsStable.
- Filter in memory after a query. Review only (PlanningShadowIT catches it when legacy did it).
- Create a `QueryContext` anywhere but an entry. Review only.
- Put SQL, expressions or step order in the YAML. Impossible: the schema has no field for it.
- Use non-ASCII punctuation in any file (em or en dash, curly quotes, ellipsis, arrows, box drawing,
  full-width punctuation). Letters of any script are fine. TextPunctuationTest.

## Shadow comparison rules

- S1. Never add an order id, a site-specific condition or a "known difference" list to a shadow
  test, and never add a MigrationChange kind to make it pass. An unexplained difference means the
  migration or the classification is wrong: STOP and report it. A new kind needs a classification
  row and the owner's review.
- S2. Never edit `legacy/`. It is the oracle.

## STOP and report as UNKNOWN

Do not guess these; say what is needed to settle them:

- the column type (DATE or TIMESTAMP) of any column a time predicate touches;
- the business time zone of a deployment (the database server's zone, if TimeSource reads SYSDATE);
- whether a difference is a bug fix or a deliberate site rule when the code and history disagree;
- a single-site need that is neither a parameter nor a general capability (O4 island decision);
- any shadow difference no declared MigrationChange proves;
- a site flow whose step order really differs (the spec says: a second flow, owner's call).
