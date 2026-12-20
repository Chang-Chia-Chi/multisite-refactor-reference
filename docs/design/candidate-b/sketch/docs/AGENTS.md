# AGENTS.md (draft for the repo root)

This repository is a worked example. `legacy/` holds three drifted per-site copies of one module
(planning). `core/` and `app/` hold the same behavior refactored to `docs/spec.md`. When you refactor a
real codebase into that shape, copy from here. Read `GLOSSARY.md` for the domain words.

## The loop: find, classify, move, prove

Do one module at a time, and one or two low-difference sites first.

1. **Find.** In each site copy of the module, list every difference. Search for: `ThreadLocal` and
   holder objects, `when (site`, quoted site ids, SQL built with `+`, `SYSDATE` / `SYSTIMESTAMP`,
   `JOIN` in order queries, `.filter {` right after a query, sorts inside site branches.
2. **Classify.** Put the copies side by side in `docs/migration/<module>.md` (copy
   `docs/migration/planning.md`). One row per difference, one class per row:
   - bug fix present in some copies: core base query, all sites;
   - enhancement every site should have: core default;
   - overlapping customization (2+ sites): in this order, a param on an existing variant, a new
     filter, a new policy;
   - single-site customization: a param if possible, otherwise stop and ask the owner (islands are
     not adopted);
   - migration artifact (JOIN duplicates, SYSDATE): no code; a MigrationChange in the shadow test.
3. **Move.** Copy the nearest example; keep the `Legacy:` line pointing at your row.

   | You found | Write | Copy |
   |---|---|---|
   | a condition with a literal value | an OrderFilter, value via `sql.value` | `MinPriorityFilter` |
   | `IN ('X','Y')` | an OrderFilter, `sql.inList` | `StatusInFilter` |
   | `SYSDATE + n` | an OrderFilter, `sql.dateFrom` (DATE column) or `sql.timestampFrom` | `DueWithinDaysFilter` |
   | a JOIN used only to filter | an OrderFilter with EXISTS | `HasLineInFamilyFilter` |
   | `.filter {}` after the query | an OrderFilter (never keep it in memory) | `MinPriorityFilter` |
   | a request value in the SQL | a field of the module's input class, bound in `inputBinds` | `PlanningQuery` |
   | a `when (site)` choosing how a step works | a policy point + factories | `PriorityRule`, `EarliestDue`, `HotFirst` |
   | the site id from ambient state | `work: SiteWork` as first parameter; `resolver.open` at the entry | `SiteResource`, `PlanningFlow` |

   Then add each site's lines to `site-profiles.yaml`, citing the row.
4. **Prove.** Add the module's legacy copies and declared changes to its shadow test (copy
   `PlanningShadowTest`), then run `./mvnw verify` with Docker running. Done means: every filter has
   an Oracle test, the shadow test is clean, nothing else changed.

## The shortest path is the only path

- Core flows take `work: SiteWork` first. Only `resolver.open(siteId)` makes one, at the entry point.
- Order queries run only through `orders.select(work, query, input)`. You never bind `:site`, never
  pass `now`, never touch Jdbi in a module.
- Ask for a policy with `work.policy(ThePoint)`; the point is the companion object of the interface.
- Filters write SQL without seeing the clock or the site; values go through `FilterSql` only.
- If something does not compile, or startup lists a problem, the message says what to do. Do not work
  around it with a cast, a new constructor, or a second way in.

## Never

- Never add an order id, a site id, a row count or a "known difference" list to a shadow test. If a
  difference is unexplained, your migration or your classification is wrong: report it.
- Never add a `MigrationChange` kind without an ADR the owner approved.
- Never compare or branch on a site id, and never write one in `core/` or `capability/` code.
- Never put SQL, expressions or step order in `site-profiles.yaml`.
- Never make filter SQL depend on runtime values; never concatenate a value into SQL.

## Where things are

- `core/`: `msr.core.custom` (the machinery), `msr.core.<module>` (one per module: query, flow,
  policy points and their default factories).
- `app/`: `msr.capability.filter`, `msr.capability.policy` (shared variants), `msr.app` (entry points),
  `src/main/resources/site-profiles.yaml` (site config, data only), all integration tests.
- `legacy/`: the copies, compiled, used only by shadow tests.
- `docs/adr/`: decisions that are hard to reverse. `docs/migration/`: one difference table per module.

## Commands

- `./mvnw verify`: everything, with Docker running (tests start their own Oracle Free container).
- `./mvnw -pl core test`: compiler and composition tests only, no Docker, seconds.
- `GET /sites/{id}/explain` (dev mode): a site's effective profile, value sources and composed SQL.
