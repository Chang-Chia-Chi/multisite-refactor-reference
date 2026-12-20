# Implementation notes

Where the build differs from `docs/design/rationale.md` (the contract) or from the candidate A
sketch it builds on, and why. Each entry: what, why, evidence.

## Deviations

1. **Test split by class name, not by JUnit tag.**
   What: Quarkus tests are named `*IT`; surefire `default-test` (phase `test`) excludes `**/*IT.java`,
   a second surefire execution `oracle-tests` (phase `integration-test`, so part of `verify`)
   includes only them. ArchitectureTest.quarkusTestsAreNamedIT keeps it that way.
   Why: with `excludedGroups=oracle` the Docker-free run still started an Oracle container.
   Quarkus 3.24's test class loader (FacadeClassLoader) builds the application, Dev Services
   included, as soon as JUnit loads a `@QuarkusTest` class during discovery, before tag filtering.
   Evidence: `./mvnw test` hung in `QuarkusAugmentor.run` (jstack of the surefire fork, stack from
   `FacadeClassLoader.loadClass`), and `docker ps` showed a new oracle-free and ryuk container.

2. **New package `entry` (PlanningEntry, DbTimeSource).**
   What: the production TimeSource and the unit-of-work entry live in `com.example.fab.entry`, not
   in `core/Beans.kt` as in sketch A. `PlanningFlow.run(site, ctx, request)` takes the context.
   Why: rationale graft 5 forbids SYSDATE in Kotlin strings in core and capability ("the only now in
   main code is the TimeSource impl"), and rationale's usage puts the entry outside core.
   Evidence: ArchitectureTest.noAmbientClock fails if DbTimeSource moves into core.

3. **Policy contracts run through CDI, so they are an IT.**
   What: PolicyContractIT takes factories from `Instance<PolicyFactory<*, *>>` (rationale graft 3).
   The contract checks themselves are pure; PolicyContractSelfTest (Docker-free) proves each check
   and each coverage rule can fail.
   Why: the task brief listed policy contracts among the pure tests; the rationale wins.

4. **Bean Validation messages pinned to English.**
   What: `quarkus.default-locale=en-US`; surefire `argLine -Duser.language=en -Duser.country=US`.
   Why: on this machine Hibernate Validator produced zh-TW messages, and the compiler tests assert on
   message text. Evidence: first ProfileCompilerTest run, 4 failures with localized messages.

5. **Text scan checks punctuation, not every non-ASCII character.**
   What: TextPunctuationTest fails on dashes, curly quotes, ellipsis, arrows, box drawing, CJK and
   full-width punctuation; letters of any script pass.
   Why: owner's scope change (a Traditional Chinese guide will be added).

6. **Smaller additions, no change of design.**
   - `parseProfile` wraps Jackson errors in ProfileException, so a bad YAML reports like any other
     config error.
   - `checkFragment` also requires the fragment's placeholders to equal its bind names, and rejects
     a leading AND.
   - The site-literal scan also rejects SQL literals `'A'` (candidate B's form), not only `"A"`.
   - ArchitectureTest rule 1 also forbids core depending on `entry`.

## Versions actually used

Quarkus 3.24.5, Kotlin 2.1.21, JDBI 3.54.0, ArchUnit 1.3.0 (cached; grounding mentioned 1.5.1),
Testcontainers 1.21.3 from the Quarkus BOM through Dev Services, image
`gvenzl/oracle-free:23-slim-faststart`, `init-script-path` as a list (it is `List<String>` in
3.24.5, so two scripts: `db/schema.sql`, `db/fixture.sql`).

## Docker

Testcontainers 1.21.3 started its containers against Docker Engine 29.7.2 (API 1.55) without an
`api.version` override.

## Cut as the rationale says

Per-call SQL recomposition and `binds()` check, the legacy SHA-256 freeze, the mutation canary.
