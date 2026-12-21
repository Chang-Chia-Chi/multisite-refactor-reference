package com.example.fab.core

import com.example.fab.core.planning.PlanRequest
import com.example.fab.core.planning.PlanningOrderQuery
import com.example.fab.core.planning.SequenceRule
import com.example.fab.core.profile.compile
import com.example.fab.core.profile.loadProfileDocument
import com.example.fab.core.profile.realRegistry
import com.example.fab.core.profile.testValidator
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows
import java.time.LocalDateTime

class ResolverTest {
    private val resolver = Resolver(compile(loadProfileDocument(), realRegistry(), testValidator), Jdbi.create("jdbc:oracle:thin:@unused:1/unused"))
    private val unknown = SiteContext("Z")

    @Test fun selectThrows() {
        assertThrows<UnknownSiteException> {
            resolver.select(unknown, QueryContext(LocalDateTime.of(2030, 1, 1, 0, 0)), PlanningOrderQuery(), PlanRequest("L", 1))
        }
    }

    @Test fun policyThrows() { assertThrows<UnknownSiteException> { resolver.policy(unknown, SequenceRule) } }

    @Test fun explainThrows() { assertThrows<UnknownSiteException> { resolver.explain("Z") } }

    @Test fun declaredSiteGetsItsOwnPolicy() =
        assertEquals("due-date-first", resolver.explain("B").policies.getValue("sequence-rule").use)
}
