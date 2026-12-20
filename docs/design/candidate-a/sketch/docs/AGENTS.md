# AGENTS.md (skeleton, candidate A)

You are changing a multi-site system. Site differences are data (`site-config/site-profiles.yaml`);
business variants are code (`capability/`). Core code never asks which site it is.

Every rule below names the test that fails when you break it. A rule marked "review only" has no
test; a reviewer checks it. Finish every change with `./mvnw verify` (Docker running).

## Where things are

- `core/Contracts.kt`: every type you implement or receive. Read its KDoc first.
- `core/Resolver.kt`: the only service a module calls (`select`, `policy`; support uses `explain`).
- `core/planning/`: the example module. Copy its shape for a new module.
- `capability/filter/`, `capability/policy/`: shared variants. Each file says what it is an example of.
- `site-config/site-profiles.yaml`: which variants each site uses.
- `docs/migration/planning.md`: how the legacy copies were classified. `GLOSSARY.md`: domain words.

## Recipes

Answer the admission questions in order before writing code: can an existing variant with other
params do it? can it be a general capability? only then a new variant, named by what it does.

1. Bring up a site. Add `X: {}` or its overrides under `sites`. Add rows for it to
   `db/fixture.sql` line LM. Fails until done: ProfileMatrixTest.everySiteEveryModule.
2. Change a parameter. Edit the YAML. Startup and ProfileCompilerTest reject bad values.
3. Add a filter. Copy the closest file in `capability/filter/` (list, time, scalar, other table).
   Add a FilterCase with rows it passes and rejects. Fails until done:
   OrderFilterContractTest.everyFilterHasACase.
4. Add a policy factory for an existing point. Copy `DueDateFirstFactory` (no params) or
   `PriorityBandFactory` (params). Use the point's POINT constant. Add a PolicyCase. Fails until done:
   SequenceRuleContractTest.casesNameEveryFactory.
5. Add a variation point. Only when params cannot express the difference. Policy interface + default
   factory in the module's core package (copy `SequenceRule.kt`), name the default in the YAML
   `default` layer, add a PolicyContract subclass. Fails until done: startup ("missing policy"),
   PolicyContractCoverageTest.
6. Add a module order query. Copy `PlanningOrderQuery` + `PlanningFlow`. Request input goes in
   `baseSql` placeholders and `binds()`, never in a filter. Add a ModuleCase. Fails until done:
   ProfileMatrixTest.everyModuleHasACase.

## Never

- Compare or branch on a site id in `core/` or `capability/`. ArchitectureTest.noSiteLiterals
  (the `when`/`==` form without a literal: review only).
- Import `capability` from `core`. ArchitectureTest.coreDoesNotDependOnCapability.
- Import `core.profile` from a module or variant. ArchitectureTest.profileInternalsStayInsideCore.
- Write SYSDATE, SYSTIMESTAMP or JOIN in a filter, put a value in SQL text, or vary SQL text with
  time. Startup + OrderFilterContractTest.fragmentsFollowTheRules / sqlTextIsStable.
- Filter in memory after a query. Review only.
- Create a `QueryContext` anywhere but the flow entry. Review only.
- Put SQL, expressions or ordering of steps in the YAML. Impossible: the schema has no field for it.

## Shadow comparison (migration only)

- S1. Never add an entry to `shadow/ExpectedDifference.kt` or widen a site's allowed set to make the
  shadow test pass. A new entry needs a classification row in `docs/migration/planning.md` and the
  owner's review. PlanningShadowTest.droppingAnyFilterIsCaught fails if an entry explains too much.
- S2. Never edit `legacy/`. It is the oracle. PlanningShadowTest.legacyIsFrozen.
