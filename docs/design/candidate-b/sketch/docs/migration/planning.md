# Planning: legacy differences and where each went

The before/after map of the planning module. Every variant, profile line and declared MigrationChange
cites a row here. Copy this file for the next module.

Legacy: `legacy/src/main/kotlin/msr/legacy/site{a,b,c}/planning/OrderPlanner.kt`.
Classification uses the spec's four kinds plus "migration artifact" (a difference the refactor itself
causes on purpose; it exists only in the shadow test).

| Row | What differs | A | B | C | Classification | Where it went |
|---|---|---|---|---|---|---|
| D1 | statuses selected | RELEASED, WIP | RELEASED, WIP | RELEASED | overlapping: param on a variant | `status-in`; default [RELEASED, WIP]; C overrides in place |
| D2 | due window | `SYSDATE + 7` | `SYSDATE + 14` | none | overlapping (A, B): param | `due-within-days` days 7 / 14 |
| D3 | product family | none | JOIN lines MEM, LOGIC | JOIN lines LOGIC | overlapping (B, C): new filter | `has-line-in-family` (EXISTS, list bind) |
| D4 | minimum priority | in memory `>= 3` | none | in memory `>= 5` | overlapping (A, C): new filter; in memory moved to SQL | `min-priority` (scalar bind) |
| D5 | deleted orders | returned (bug) | returned (bug) | excluded | bug fix present in one site | core base query `o.is_deleted = 'N'`, all sites |
| D6 | sort before allocation | created_at | due_date | priority >= 8 first, then due_date | policy point (params cannot express it) | `priority-rule`: `oldest-first` (core default), `earliest-due`, `hot-first` hotFrom 8 |
| D7 | ties in the sort | follow fetch order (no ORDER BY) | same | same | enhancement every site should have | every PriorityRule ends with id (contract); base tail `ORDER BY o.id` |
| D8 | where the site id comes from | ThreadLocal SiteHolder | same | same | structure | SiteWork from `Resolver.open` at the entry point |
| D9 | values in SQL | site and area concatenated as literals | same | same | bug (injection) and enhancement (cursor reuse) | binds; area is PlanningQuery's request input |
| D10 | now | SYSDATE at execution | SYSDATE at execution | not used | migration artifact | one bound `now` per unit of work (DbTimeSource); shadow: `BoundNowReplacesSysdate` (A, B) |
| D11 | JOIN repeats an order per matching line | not applicable | yes | yes | migration artifact | EXISTS returns it once; shadow: `JoinDuplicatesRemoved` (B, C) |
| (none) | allocate loop | identical | identical | identical | shared | core `allocate()` |

Not adopted, with reason: O1 group layer (3 sites, overrides do not cluster), O4 islands (every
difference above names a general capability), O2, O3, O5, O6, O7, O9, O10 (no need found in the copies).
