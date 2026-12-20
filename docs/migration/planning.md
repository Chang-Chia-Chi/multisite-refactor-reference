# Planning: legacy differences and where each went

The before/after map of the planning module. Every variant, profile line and declared
MigrationChange cites a row here. Copy this file for the next module.

Legacy copies (frozen, in `src/test`): `legacy/sitea/PlanningA.kt`, `legacy/siteb/PlanningB.kt`,
`legacy/sitec/PlanningC.kt`, plus the shared util `legacy/common/LegacyCommon.kt`.

## The three order queries side by side

Site A:

```sql
SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o
 WHERE o.site = '<site>' AND o.line_id = '<line>'
   AND o.is_deleted = 'N'
   AND o.status IN ('RELEASED','WIP')
   AND o.due_date <= SYSDATE + 7
 ORDER BY o.id
-- then in Kotlin: .filter { it.priority >= 3 }
```

Site B:

```sql
SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o
  JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.active = 'Y'
 WHERE o.site = '<site>' AND o.line_id = '<line>'
   AND o.status IN ('RELEASED','WIP')
   AND o.due_date <= SYSDATE + 14
 ORDER BY o.id
```

Site C:

```sql
SELECT o.id, o.priority, o.due_date, o.created_at, o.qty FROM orders o
  JOIN tool_quals q ON q.product = o.product AND q.line_id = o.line_id AND q.active = 'Y'
 WHERE o.site = '<site>' AND o.line_id = '<line>'
   AND o.status IN ('RELEASED','WIP','REWORK')
 ORDER BY o.id
```

Common base extracted (`core/planning/Planning.kt`, PlanningOrderQuery):

```sql
SELECT ... FROM orders o WHERE o.site = :site AND o.is_deleted = 'N' AND o.line_id = :line
  [AND (filter) ...] ORDER BY o.id
```

## Classification

Classes are the spec's four (Further Notes, "Before writing code" step 3) plus "structure" (not a
site difference) and "migration artifact" (a difference the refactor itself causes on purpose; it
exists only in the shadow test as a MigrationChange).

| Row | What differs | A | B | C | Classification | Where it went |
|---|---|---|---|---|---|---|
| D1 | deleted orders | excluded (`is_deleted = 'N'`) | returned (bug) | returned (bug) | bug fix present in some sites | core base query `o.is_deleted = 'N'`, all sites; shadow: `BugFixMovedToCore` (B, C) |
| D2 | due window | `SYSDATE + 7` | `SYSDATE + 14` | none | overlapping customization: parameter | `due-within-days` days 7 (A), 14 (B) |
| D3 | statuses selected | RELEASED, WIP | RELEASED, WIP | RELEASED, WIP, REWORK | overlapping customization: parameter | `status-in` in default [RELEASED, WIP]; C overrides in place |
| D4 | qualified tool required | no | JOIN tool_quals | JOIN tool_quals | overlapping customization: filter | `qualified-tool-exists` (EXISTS, flag bound) |
| D5 | minimum priority | in memory `>= 3` | none | none | single-site, but a general capability | `min-priority` {min: 3}, in SQL |
| D6 | sort before allocation | created_at | due_date, then priority desc | priority >= 8 first, then due_date | in-step decision: policy | point `sequence-rule`: `fifo` (core default), `due-date-first`, `priority-band` {rushAt: 8}; PlanningShadowIT.sequenceMatchesLegacySort |
| D7 | site id, values in SQL, allocate loop | ThreadLocal, concatenated, own loop | same | same | structure (not a site difference) | `SiteContext` parameter from the entry; `:site` and `:line` binds; one `allocate()` |
| D8 | now | SYSDATE at execution | SYSDATE at execution | not used | migration artifact (CORE 4) | one bound now per unit of work (`DbTimeSource`); shadow: `BoundNowReplacesSysdate` (A, B) |
| D9 | an order repeated once per active tool | no | yes | yes | migration artifact (hard rule 6) | EXISTS returns it once; shadow: `JoinDuplicatesRemoved` (B, C) |

## Decisions reported

- TimeSource: database `SELECT SYSDATE FROM dual`, once per unit of work (docs/adr/0006).
- Business time zone of a real deployment: UNKNOWN; it is the database server's zone. Confirm per
  site before switching.
- Optional items: O8 adopted (shadow comparison). Skipped: O1 (three sites, overrides do not
  cluster), O2 (four obvious filters; `explain` answers most "why"), O3, O4 (the one single-site
  need, D5, is a general capability), O5, O6, O7, O9 (lists of two or three), O10, O11 (ArchUnit and
  the src/test wall suffice).

## Shadow result

`./mvnw verify` prints one report per site (PlanningShadowIT). Expected shape: A explains 1005 by
D8; B explains 2002 by D9, 2003 by D1, 2004 by D8; C explains 3003 by D9, 3004 by D1; nothing
unexplained, nothing idle.
