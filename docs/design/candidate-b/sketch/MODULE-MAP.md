# Module map

## Maven reactor (three modules, ADR 0001)

```text
pom.xml (parent, packaging pom)
  legacy   jar          depends on nothing of ours; JDK JDBC only
  core     jar          quarkus-arc, jdbi3-core, jackson yaml + kotlin, kotlin-reflect; Jandex index
  app      quarkus app  --> core
                        --> legacy   (test scope only: main code cannot import it)
```

Edges are one way and the build enforces them: `core` cannot see `app` (where capability lives) or
`legacy`; `app` main cannot see `legacy`; nothing outside `core` can reach a Kotlin `internal`.

## Packages and dependency arrows

```text
core
  msr.core.custom            the machinery: SiteWork, Variant, OrderFilter, FilterSql, PolicyPoint,
                             PolicyFactory, OrderQuery, Orders, Resolver, CompiledProfiles (+ internal state)
  msr.core.planning   -->  msr.core.custom
                             PlanningQuery, PlanningFlow, PriorityRule (+ point), OldestFirst (default), allocate

app (main)
  msr.capability.filter  -->  msr.core.custom
  msr.capability.policy  -->  msr.core.custom, msr.core.planning
  msr.app                -->  msr.core.custom, msr.core.planning      (never imports capability: CDI finds it)
  resources/site-profiles.yaml                                          site-config: data only

app (test)
  msr.testkit            -->  msr.core.custom                           FixedTimeSource, OracleResource, FilterProbe
  msr.capability.*Test   -->  msr.testkit, msr.capability.*
  msr.contract           -->  msr.core.*, msr.capability.policy         sealed PolicyContract suite
  msr.shadow             -->  msr.legacy.*, msr.core.*, msr.testkit     O8
  msr.arch                                                              ArchUnit + source scans
  msr.matrix             -->  msr.core.*                                profile matrix

legacy
  msr.legacy                  SiteHolder (ThreadLocal)
  msr.legacy.site{a,b,c}.planning   three copies of OrderPlanner
```

## Call path of one planning run (three files)

```text
SiteResource.plan (app)                     resolver.open(siteId)            -> SiteWork
  PlanningFlow.run (core.planning)          orders.select(work, query, input) -> List<PlanningOrder>
    Orders.select (core.custom)             precomposed SQL + :site + filter binds + input binds
                                            work.policy(PriorityRule)        -> PriorityRule
                                            allocate(sorted, capacity)       -> Plan
```

## Repository tree (target)

```text
AGENTS.md                     playbook: find, classify, move, prove (draft: sketch/docs/AGENTS.md)
GLOSSARY.md                   domain terms only (draft: sketch/docs/GLOSSARY.md)
pom.xml  mvnw  mvnw.cmd  .mvn/
docs/
  spec.md
  adr/0001 ... 0006           see sketch/docs/adr/INDEX.md
  migration/planning.md       difference table D1 to D11 (draft: sketch/docs/migration/planning.md)
legacy/src/main/kotlin/msr/legacy/...
core/src/main/kotlin/msr/core/{custom,planning}/...
core/src/test/kotlin/msr/core/custom/...      pure: compiler, composition, problems (no Docker)
core/src/test/kotlin/msr/core/planning/...    pure: allocate
app/src/main/kotlin/msr/{capability,app}/...
app/src/main/resources/{application.properties, site-profiles.yaml}
app/src/test/kotlin/msr/{testkit,capability,contract,shadow,arch,matrix}/...
app/src/test/resources/db/schema.sql
```
