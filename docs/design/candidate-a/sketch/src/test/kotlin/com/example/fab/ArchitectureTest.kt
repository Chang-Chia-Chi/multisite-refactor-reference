package com.example.fab

import org.junit.jupiter.api.Test

/**
 * Boundaries that the compiler cannot enforce inside one Maven module. Plain JUnit, no Quarkus.
 *
 * Main classes (ClassFileImporter with ImportOption.DoNotIncludeTests):
 *   rule 1 (hard rule 2): no class in ..core.. depends on ..capability.. or ..ext..
 *   rule 2 (importable internals): classes in ..core.profile.. are accessed only by classes in
 *          com.example.fab.core (Resolver, Beans) and ..core.profile.. itself. Tests are not imported
 *          here, so tests may build probe and mutant resolvers.
 * Test classes (ImportOption.OnlyIncludeTests):
 *   rule 3: only ..shadow.. and ..legacy.. depend on ..legacy..
 *   rule 4: ..legacy.. depends on nothing in ..core.. or ..capability.. (it stays a faithful copy)
 * Not needed as rules, because the build already fails: src/main importing src/test (classpath).
 */
class ArchitectureTest {

    @Test fun coreDoesNotDependOnCapability(): Unit = TODO("rule 1")
    @Test fun profileInternalsStayInsideCore(): Unit = TODO("rule 2")
    @Test fun onlyShadowUsesLegacy(): Unit = TODO("rule 3")
    @Test fun legacyDoesNotUseNewCode(): Unit = TODO("rule 4")

    /**
     * Hard rule 1. ArchUnit cannot see string literals, so: read the declared site ids with
     * loadProfileDocument() (the one loader, so the list cannot drift), walk
     * src/main/kotlin/com/example/fab/core and .../capability, and fail on any whole quoted literal
     * "<id>" (regex "\"" + Regex.escape(id) + "\""), reporting file:line. Whole-literal match avoids
     * false hits on short ids like "A". detekt is not configured in this repo, so no detekt rule.
     */
    @Test fun noSiteLiterals(): Unit = TODO("not implemented")
}
