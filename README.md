# Multi-site refactor reference

A runnable reference for merging drifted per-site copies of one system back into a single core
(spec: `docs/spec.md`). Kotlin, Quarkus 3.24, JDBI, Oracle, Maven. It holds:

- the legacy part: three frozen, deliberately messy per-site copies of order planning
  (`src/test/kotlin/com/example/fab/legacy/`);
- the refactored part: core, capability variants and site profiles (`src/main/`);
- the proof: an O8 shadow comparison of each legacy site against the new query on real Oracle
  (`src/test/kotlin/com/example/fab/shadow/`).

## Run

```
./mvnw test      # Docker-free tests: compiler, composer, shadow core, contracts, scans
./mvnw verify    # plus the *IT tests on an Oracle Free container (Quarkus Dev Services; Docker running)
```

Maven only, through the wrapper. JDK 21 or later.

## Reading order

1. `AGENTS.md`: the playbook and the rules, each with the test that enforces it.
2. `docs/migration/planning.md`: legacy side by side and the classification D1 to D9.
3. `src/main/kotlin/com/example/fab/core/Contracts.kt`, `core/Resolver.kt`.
4. `core/planning/`, then `src/main/resources/site-config/site-profiles.yaml`.
5. `capability/filter/`, `capability/policy/`.
6. `src/test/kotlin/com/example/fab/shadow/Shadow.kt` and `PlanningShadowIT.kt`.
7. `docs/adr/`, `GLOSSARY.md`. Design history: `docs/design/` (not needed to make a change).
