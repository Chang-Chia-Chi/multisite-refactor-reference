package com.example.fab.core.profile

import org.junit.jupiter.api.Test

/**
 * Startup validation and composer tests. Pure: YAML strings in, compile(), assert on ProfileException
 * errors or on CompiledSite. No Quarkus, no database. Variants: the real filters and factories (plain
 * constructors) plus a few test doubles defined here for duplicate-key and mapping cases.
 * The Validator comes from Validation.byDefaultProvider() with ParameterMessageInterpolator (no EL needed).
 *
 * Each test asserts the error text names the right path, e.g. "default.orderFilters.planning[0]".
 */
class ProfileCompilerTest {

    // Spec list, one test each:
    @Test fun unknownFilterKey(): Unit = TODO()
    @Test fun unknownModuleUnderOrderFilters(): Unit = TODO()
    @Test fun duplicateQuerySpecModule(): Unit = TODO()
    @Test fun unknownPolicyPoint(): Unit = TODO()
    @Test fun onePolicyTypeUnderTwoPoints(): Unit = TODO()
    @Test fun twoPolicyTypesShareAPoint(): Unit = TODO()
    @Test fun unknownFieldInProfile(): Unit = TODO()
    @Test fun unknownFieldInParams(): Unit = TODO()
    @Test fun invalidParam(): Unit = TODO("days: 0")
    @Test fun emptyListParam(): Unit = TODO()
    @Test fun oversizedListParam(): Unit = TODO("1001 statuses")
    @Test fun paramsOnNoParamsVariant(): Unit = TODO()
    @Test fun duplicateUseKeyInOneLayer(): Unit = TODO()
    @Test fun duplicateVariantKey(): Unit = TODO()
    @Test fun missingPolicyForASite(): Unit = TODO()
    @Test fun factoryBindFailure(): Unit = TODO()
    @Test fun bindNameCollisionOrMissingNamespace(): Unit = TODO()

    // Added by this design (rationale.md, deviations D5 and D6):
    @Test fun disableInDefaultLayer(): Unit = TODO()
    @Test fun disableOfKeyNotInherited(): Unit = TODO()
    @Test fun disableWithParams(): Unit = TODO()
    @Test fun invalidDefaultParamsFailEvenWhenEverySiteDisablesThem(): Unit = TODO()
    @Test fun allErrorsReportedAtOnce(): Unit = TODO()
    @Test fun duplicateSiteKeyInYaml(): Unit = TODO()
    @Test fun scalarCoercionRejected(): Unit = TODO("days: \"7\"")
    @Test fun baseSqlWithOrderByRejected(): Unit = TODO()

    // Composer (spec "Composer tests"; Oracle execution is covered by the contract and matrix tests):
    @Test fun filtersCombineWithoutBindCollisionsAcrossBindsAndListBinds(): Unit = TODO()
    @Test fun sameProfileGivesIdenticalSql(): Unit = TODO()
    @Test fun sameKeyOverrideKeepsOriginalPosition(): Unit = TODO()
    @Test fun enabledFalseRemovesInheritedFilter(): Unit = TODO()
    @Test fun explainNamesTheWinningLayer(): Unit = TODO()
}
