# ADRs (titles and decisions; each becomes one short file in docs/adr/)

Each ADR: context (3 lines), decision, consequences, "what would make us reverse it".

- **0001 Three Maven modules: core, app, legacy.** Core is its own module so Kotlin `internal` and the
  reactor make internals and the dependency direction build errors, not test failures. Capability and
  site config live in `app`. Legacy is a test-scope dependency of `app`: compiled and run by shadow
  tests, unreachable from main code. (Adopts O11 in part; needs owner approval.) Reverse if the owner
  wants the spec's single module: the guarantees then move to ArchUnit rules listed in rationale.md.
- **0002 Production TimeSource reads SYSDATE once per unit of work.** Keeps legacy semantics, no
  app/DB skew, JVM zone irrelevant. Tests replace it with FixedTimeSource. Business zone: the DB
  server's (UNKNOWN for a real site; must be confirmed per deployment).
- **0003 Site profile: Jackson YAML from the classpath; params validate themselves.** Quarkus config
  cannot parse per-variant typed params strictly or keep the YAML path of each value. Params are data
  classes with `init { require }` instead of Bean Validation: an invalid value cannot be constructed.
  List limits live in `FilterSql.inList`, once.
- **0004 Filter SQL is written without QueryContext and composed once at startup.** `where(params, sql)`
  cannot see the clock, so SQL text cannot vary with it; context values are deferred binds. Composition
  happens at startup per site and module; runtime only binds.
- **0005 Typed handles instead of names at call sites.** `SiteWork` (from `Resolver.open` only),
  `OrderQuery<In, Row>` beans as module handles, policy points as companion objects. Strings exist
  only where config needs them, each written once.
- **0006 Shadow differences are proofs, not allow lists.** Closed sealed set of MigrationChange kinds,
  each proved per order against the database and production code; idle declarations fail. A new kind
  needs a new ADR.
