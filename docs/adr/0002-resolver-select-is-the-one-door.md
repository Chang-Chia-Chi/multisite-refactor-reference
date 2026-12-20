# 0002 Modules run order queries only through Resolver.select

## Context

The spec's `Resolver.orderFilters(site, module, ctx): List<SqlFragment>` makes every module DAO
compose the SQL, merge namespaces and call `bindMap` / `bindList` in the right order: three calls
for one job, and a second way to build SQL.

## Decision

`Resolver.select(site, ctx, spec, input): List<R>` is the only way to run a module's order query.
`OrderQuerySpec<I, R>` carries what only the module knows: base SQL, tail SQL, request binds, row
type. The composed SQL text is fixed at startup per site and module; `select` only binds values.

## Consequences

- `Resolver` depends on JDBI (it runs the query).
- Fragments never leave core, so no module can compose differently or forget a bind.
- A module that needs streaming or a different row mapping needs a new method on Resolver
  (`ponytail:` comment in Resolver.kt).

## Reverse when

A codebase must keep its DAOs as they are for a while: expose the spec's `orderFilters` next to
`select` for that period, and remove it after.
