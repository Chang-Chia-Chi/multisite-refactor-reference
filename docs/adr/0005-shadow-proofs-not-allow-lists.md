# 0005 Shadow differences are proofs, not allow lists

## Context

An O8 shadow test with an allow list of (site, order id, reason) lets anyone make a red test green
by adding a line, which hides a real regression.

## Decision

`src/test/.../shadow/Shadow.kt` holds a closed sealed set of `MigrationChange` kinds. A difference
passes only when a change declared for that site proves it against the database and the
production code path: `BugFixMovedToCore(conjunct)` needs the conjunct verbatim in the site's
production SQL and the row failing it in Oracle; `BoundNowReplacesSysdate` re-runs
`Resolver.select` at the legacy statement's SYSDATE; `JoinDuplicatesRemoved` needs a row both sides
return with legacy repeating it. A declared change that proves nothing (idle) fails, and an id the
new side returns twice fails first.

## Consequences

- There is nothing to add an order id to.
- A new kind of change needs a classification row in `docs/migration/<module>.md` and the owner's
  review.
- The test simulates a 2 hour gap between the unit of work's now and the legacy statement, so the
  time difference fires on every run (documented in PlanningShadowIT).

## Reverse when

Never for a migration; the harness is the point of the repository.
