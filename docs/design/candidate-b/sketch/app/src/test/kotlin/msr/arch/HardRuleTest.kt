package msr.arch

import org.junit.jupiter.api.Test

/**
 * Hard rules a type cannot express. Everything else is enforced by the build (Maven module edges,
 * `internal`) or at startup (ProfileCompiler). See rationale.md, table "Where each hard rule is enforced".
 * ArchUnit imports main classes only (ImportOption.DoNotIncludeTests) from the whole classpath, so it sees
 * core's jar and the app's own classes alike.
 */
class HardRuleTest {

    /** Hard rule 2. Redundant with the reactor for app-module packages, but it also catches a class an agent
     *  puts under a msr.core package inside the app module, where the reactor cannot see it. */
    @Test
    fun `core depends on no capability, island or legacy package`(): Unit = TODO("not implemented")
    // noClasses().that().resideInAPackage("msr.core..")
    //     .should().dependOnClassesThat().resideInAnyPackage("msr.capability..", "msr.ext..", "msr.legacy..")

    /** No side door around Orders.select (which applies the filters) and no second way to open a SiteWork. */
    @Test
    fun `only the customization machinery and entry points touch Jdbi or CompiledProfiles`(): Unit = TODO("not implemented")
    // noClasses().that().resideOutsideOfPackages("msr.core.custom..", "msr.app..")
    //     .should().dependOnClassesThat().belongToAnyOf(Jdbi::class.java, Handle::class.java, CompiledProfiles::class.java)

    /**
     * Hard rule 1. Site ids are read from site-profiles.yaml (`sites:` keys). Files: every
     * `<module>/src/main/kotlin/msr/{core,capability}/` .kt file of the reactor (by package directory,
     * whichever Maven module it sits in). Forbidden: the id as a whole Kotlin literal ("A") or a whole
     * SQL literal ('A'). Whole-literal match keeps short ids from hitting ordinary text.
     */
    @Test
    fun `no declared site id appears as a literal in core or capability`(): Unit = TODO("not implemented")

    /** CORE 4: one time value per unit of work. No ambient clock in the same files. */
    @Test
    fun `no ambient clock in core or capability`(): Unit = TODO("not implemented")
    // forbid "LocalDateTime.now(", "LocalDate.now(", "Instant.now(", "Clock.system"
}
