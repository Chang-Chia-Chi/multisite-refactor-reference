# 0004 Legacy copies live in src/test as a frozen oracle

## Context

The legacy per-site copies must compile and run (the shadow test executes them) but must never
leak into production paths, and their site literals must not trip the hard-rule scans.

## Decision

The three copies and their shared util live under `src/test/kotlin/.../legacy/`. Main code cannot
import test code (Maven classpath). ArchUnit fences them both ways: only `shadow` may use `legacy`,
and `legacy` uses nothing new. Legacy files are never edited to agree with new code.

## Consequences

- The site-literal and ambient-clock scans read only `src/main` core and capability.
- In this repository legacy is never deployed.

## Reverse when

In a real target codebase legacy is still main code until each site is switched. Keep the shadow
harness and the closed list of MigrationChange kinds; drop the classpath wall and keep the ArchUnit
fence (`onlyShadowUsesLegacy`) instead. Delete legacy per site after the switch.
