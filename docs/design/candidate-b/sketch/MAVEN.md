# Maven shape (Maven only, wrapper 3.9.16, Quarkus 3.24.5, JDK 22 compiling for 21)

## Decision: three modules, not one

| Need | One module (spec CORE 1) | core / app / legacy |
|---|---|---|
| `SiteWork`, `FilterSql`, compiled state unconstructible outside the machinery | ArchUnit constructor-call rules (a test an agent can edit or delete) | Kotlin `internal`: a compile error |
| core never imports capability | ArchUnit rule | reactor: core has no dependency on app; a cycle cannot be declared |
| legacy compiled and run by shadow tests, never used by new code | ArchUnit rule + path exclusions in every scan | `<scope>test</scope>` in app: main code cannot see it |
| cost | none | Jandex index in core, three small poms, `-pl core` for fast tests |

Capability stays inside `app` (spec packages kept): a fourth module would buy nothing a package rule
does not. This is O11 adopted in part; the owner must approve (spec: no OPTIONAL item without approval).

## Parent `pom.xml` (packaging pom)

```xml
<groupId>example.msr</groupId><artifactId>msr-parent</artifactId><version>0.1.0-SNAPSHOT</version>
<packaging>pom</packaging>
<modules><module>legacy</module><module>core</module><module>app</module></modules>
<properties>
  <maven.compiler.release>21</maven.compiler.release>
  <kotlin.compiler.jvmTarget>21</kotlin.compiler.jvmTarget>
  <quarkus.platform.version>3.24.5</quarkus.platform.version>
  <kotlin.version>2.2.0</kotlin.version>   <!-- must equal what quarkus-bom 3.24.5 manages: check first -->
  <jdbi.version>3.54.0</jdbi.version>
  <testcontainers.version>2.0.5</testcontainers.version>
  <archunit.version>1.5.1</archunit.version>
</properties>
<dependencyManagement>
  io.quarkus.platform:quarkus-bom:${quarkus.platform.version} (import)
  org.jdbi:jdbi3-bom:${jdbi.version} (import)
  org.testcontainers:testcontainers-oracle-free:${testcontainers.version}
  com.tngtech.archunit:archunit-junit5:${archunit.version}
  example.msr:core, example.msr:legacy : ${project.version}
</dependencyManagement>
<pluginManagement>
  kotlin-maven-plugin ${kotlin.version}: compile + test-compile, sourceDirs src/main/kotlin, src/test/kotlin
  maven-surefire-plugin (version from the Quarkus BOM docs), quarkus-maven-plugin, io.smallrye:jandex-maven-plugin
</pluginManagement>
```

## `legacy/pom.xml`

`kotlin-stdlib` only. kotlin-maven-plugin. No beans, no Jandex, no tests of its own.

## `core/pom.xml`

```xml
dependencies: io.quarkus:quarkus-arc (CDI, @Startup), org.jdbi:jdbi3-core,
              com.fasterxml.jackson.dataformat:jackson-dataformat-yaml,
              com.fasterxml.jackson.module:jackson-module-kotlin, org.jetbrains.kotlin:kotlin-reflect
test:         org.junit.jupiter:junit-jupiter (no Quarkus, no Docker: pure compiler tests)
plugins:      kotlin-maven-plugin; jandex-maven-plugin (goal jandex) so Quarkus discovers core's beans
```
Beans are `@Singleton` (no client proxy), so final Kotlin classes need no all-open plugin.

## `app/pom.xml`

```xml
dependencies: example.msr:core, io.quarkus:quarkus-kotlin, io.quarkus:quarkus-rest-jackson,
              io.quarkus:quarkus-agroal, io.quarkus:quarkus-jdbc-oracle
test:         io.quarkus:quarkus-junit5, example.msr:legacy (scope test),
              org.testcontainers:testcontainers-oracle-free, com.tngtech.archunit:archunit-junit5
plugins:      quarkus-maven-plugin (build, generate-code, generate-code-tests), kotlin-maven-plugin,
              maven-surefire-plugin with two executions:
                default-test : all tests,       argLine -Duser.timezone=Asia/Taipei
                utc          : groups "time",   argLine -Duser.timezone=UTC
              (same results under both zones prove binds do not shift; spec Testing Decisions)
```

`app/src/main/resources/application.properties`:

```properties
quarkus.datasource.db-kind=oracle
quarkus.datasource.devservices.enabled=false
%prod.quarkus.datasource.jdbc.url=${DB_URL}
quarkus.log.category."msr.core.custom".level=INFO
# DEBUG on msr.core.custom prints the full composed SQL per site and module at startup
```

Tests get their datasource from `OracleResource` (own container, no reuse of any other container).

## Unknowns to settle in the first build (do not guess)

1. The Kotlin version quarkus-bom 3.24.5 manages (2.2.0 is cached; use it only if it matches).
2. Whether testcontainers 2.0.5 coexists with the Testcontainers line Quarkus 3.24.5 itself depends
   on. If not: the BOM's managed line and its Oracle Free module.
3. Whether ArC resolves `Instance<OrderFilter<*>>` (Kotlin star projection, Java `OrderFilter<?>`).
   Fallback: `@All List<OrderFilter<*>>`.
4. `@QuarkusTestResource(restrictToAnnotatedClass = false)` versus `@WithTestResource` in 3.24.5 for one
   container across all test classes.
