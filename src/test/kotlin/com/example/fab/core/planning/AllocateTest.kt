package com.example.fab.core.planning

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.time.LocalDateTime

class AllocateTest {
    private val t = LocalDateTime.of(2030, 1, 1, 0, 0)
    private fun o(id: Long, qty: Int) = PlanningOrder(id, "N$id", "P1", 5, t, t, qty)

    @Test fun takesWhatFitsInSequenceOrder() =
        assertEquals(AllocationPlan(listOf(1, 2), emptyList()), allocate(listOf(o(1, 4), o(2, 6)), 10))

    @Test fun skipsATooLargeOrderAndKeepsGoing() =
        assertEquals(AllocationPlan(listOf(1, 3), listOf(2)), allocate(listOf(o(1, 4), o(2, 7), o(3, 6)), 10))

    @Test fun zeroCapacityTakesNothing() =
        assertEquals(AllocationPlan(emptyList(), listOf(1)), allocate(listOf(o(1, 1)), 0))
}
