package com.example.fab.contract

import com.example.fab.core.PolicyFactory
import io.quarkus.test.junit.QuarkusTest
import jakarta.enterprise.inject.Instance
import jakarta.inject.Inject
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.DynamicTest
import org.junit.jupiter.api.DynamicTest.dynamicTest
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestFactory

/** Every PolicyFactory the application registers (CDI), against the contract of its point. */
@QuarkusTest
class PolicyContractIT {

    @Inject lateinit var factories: Instance<PolicyFactory<*, *>>

    @Test fun everyPointHasAContractADefaultAndExamples() =
        assertEquals(emptyList<String>(), PolicyContracts.coverageProblems(factories.toList()))

    @TestFactory fun everyFactoryPassesTheContractOfItsPoint(): List<DynamicTest> =
        factories.map { f -> dynamicTest("${f.point.name} / ${f.key}") { PolicyContracts.check(f) } }
}
