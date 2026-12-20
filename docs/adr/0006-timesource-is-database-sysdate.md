# 0006 Production time is database SYSDATE, read once per unit of work

## Context

Legacy SQL read `SYSDATE` at execution. CORE 4 requires one bound now per unit of work and offers
two sources: the database clock or an injected Clock plus a configured zone.

## Decision

`entry/Entry.kt` DbTimeSource runs `SELECT SYSDATE FROM dual` once per unit of work and maps it to
`LocalDateTime`. It lives outside core and capability, which may not read any clock
(ArchitectureTest.noAmbientClock). Tests use `support.FixedTimeSource`.

## Consequences

- Same semantics as legacy (the database server's zone), no app/DB clock skew, the JVM zone does
  not matter (DbTimeSourceIT, DueWithinDaysTimeIT run under UTC and Asia/Taipei).
- One extra round trip per unit of work.
- The business zone of each real deployment is the database server's: UNKNOWN until confirmed per
  site.

## Reverse when

The database clock is not the business clock (for example a shared database across zones): switch
to an injected Clock plus a configured ZoneId, in the same one place.
