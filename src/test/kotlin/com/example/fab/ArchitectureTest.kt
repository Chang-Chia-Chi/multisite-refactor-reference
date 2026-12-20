package com.example.fab

import com.example.fab.core.profile.loadProfileDocument
import com.tngtech.archunit.core.domain.JavaClasses
import com.tngtech.archunit.core.importer.ClassFileImporter
import com.tngtech.archunit.core.importer.ImportOption
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.classes
import com.tngtech.archunit.lang.syntax.ArchRuleDefinition.noClasses
import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Boundaries the compiler cannot enforce inside one Maven module, and the hard rules a type cannot
 * express. Plain JUnit, no Quarkus, no database.
 */
class ArchitectureTest {

    private val main: JavaClasses = ClassFileImporter().withImportOption(ImportOption.DoNotIncludeTests()).importPackages(ROOT)
    private val tests: JavaClasses = ClassFileImporter().withImportOption(ImportOption.OnlyIncludeTests()).importPackages(ROOT)

    /** Hard rule 2. */
    @Test fun coreDoesNotDependOnCapability() = noClasses().that().resideInAPackage("$ROOT.core..")
        .should().dependOnClassesThat().resideInAnyPackage("$ROOT.capability..", "$ROOT.ext..", "$ROOT.entry..")
        .check(main)

    /** core.profile is internal: modules and variants see only the contracts and the Resolver. */
    @Test fun profileInternalsStayInsideCore() = classes().that().resideInAPackage("$ROOT.core.profile..")
        .should().onlyBeAccessed().byClassesThat().resideInAnyPackage("$ROOT.core", "$ROOT.core.profile..")
        .check(main)

    /** Legacy is the shadow test's oracle and nothing else's. */
    @Test fun onlyShadowUsesLegacy() = noClasses().that().resideOutsideOfPackages("$ROOT.shadow..", "$ROOT.legacy..")
        .should().dependOnClassesThat().resideInAPackage("$ROOT.legacy..")
        .check(tests)

    /** Legacy stays a faithful copy of the old code: it uses nothing new. */
    @Test fun legacyDoesNotUseNewCode() = noClasses().that().resideInAPackage("$ROOT.legacy..")
        .should().dependOnClassesThat().resideInAnyPackage("$ROOT.core..", "$ROOT.capability..", "$ROOT.entry..")
        .check(tests)

    /**
     * `./mvnw test` must run without Docker. Every Quarkus test starts Oracle, and Quarkus starts it as
     * soon as JUnit loads the class, so Quarkus tests are named *IT and only the verify run loads them.
     */
    @Test fun quarkusTestsAreNamedIT() = classes().that().areAnnotatedWith(QuarkusTest::class.java)
        .should().haveSimpleNameEndingWith("IT").check(tests)

    /**
     * Hard rule 1. ArchUnit cannot see string literals, so: read the declared site ids with the one
     * loader and fail on any whole Kotlin literal "<id>" or SQL literal '<id>' in core or capability.
     * Whole-literal match keeps short ids such as "A" from hitting ordinary text.
     * Not caught: a `when`/`==` on siteId without a literal (review only; no detekt in this repo).
     */
    @Test fun noSiteLiterals() {
        val ids = loadProfileDocument().sites.keys
        assertEquals(emptyList<String>(), scan { line -> ids.any { "\"$it\"" in line || "'$it'" in line } })
    }

    /** CORE 4: one time value per unit of work. No clock in core or capability; SQL never reads one either. */
    @Test fun noAmbientClock() {
        assertTrue(readsAClock("val t = LocalDateTime.now()") && readsAClock("val s = \"SELECT SYSDATE FROM dual\""))
        assertTrue(!readsAClock("// legacy used SYSDATE") && !readsAClock("val r = Regex(\"SYS(DATE)\")"))
        assertEquals(emptyList<String>(), scan(::readsAClock))
    }

    private fun readsAClock(line: String): Boolean {
        if (isComment(line)) return false
        val calls = listOf("LocalDateTime.now", "LocalDate.now", "Instant.now", "Clock.system", "System.currentTimeMillis")
        return calls.any { it in line } || STRING.findAll(line).any { CLOCK_SQL.containsMatchIn(it.value) }
    }

    /** file:line of every non-comment line in core and capability sources that [bad] flags. */
    private fun scan(bad: (String) -> Boolean): List<String> = listOf("core", "capability")
        .flatMap { File("src/main/kotlin/com/example/fab/$it").walkTopDown().filter { f -> f.extension == "kt" } }
        .also { assertTrue(it.isNotEmpty(), "no sources found; run from the project root") }
        .flatMap { f -> f.readLines().mapIndexedNotNull { i, l -> if (!isComment(l) && bad(l)) "${f.path}:${i + 1}: ${l.trim()}" else null } }

    private fun isComment(line: String) = line.trimStart().let { it.startsWith("//") || it.startsWith("*") || it.startsWith("/*") }

    companion object {
        const val ROOT = "com.example.fab"
        private val STRING = Regex(""""([^"\\]|\\.)*"""")
        private val CLOCK_SQL = Regex("""\bSYS(DATE|TIMESTAMP)\b""", RegexOption.IGNORE_CASE)
    }
}
