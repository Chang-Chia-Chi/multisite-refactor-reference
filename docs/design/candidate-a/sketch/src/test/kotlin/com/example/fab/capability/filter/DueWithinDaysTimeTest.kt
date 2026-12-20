package com.example.fab.capability.filter

import io.quarkus.test.junit.QuarkusTest
import org.junit.jupiter.api.Test

/**
 * Spec Testing Decisions "Time tests" and "Index check" for the one time-based filter.
 * Rows: db/fixture.sql site T line LF, ids 111 (FIXED_NOW + 7d - 1s), 112 (exactly + 7d), 113 (+ 7d + 1s).
 * Runs through the probe resolver of OrderFilterContractTest (shared helper), not a hand-written query.
 */
@QuarkusTest
class DueWithinDaysTimeTest {

    /** {111, 112} selected, 113 not: the bound is inclusive and second-exact, like SYSDATE + 7. */
    @Test fun boundaryRows(): Unit = TODO()

    /**
     * Same ids with TimeZone.setDefault(UTC) and with Asia/Taipei (restored in finally).
     * Proves the LocalDateTime bind does not move with the JVM zone (pods in UTC, data in local time).
     */
    @Test fun resultDoesNotShiftWithJvmZone(): Unit = TODO()

    /**
     * EXPLAIN PLAN for the composed probe SQL; the predicate on DUE_DATE must not wrap the column
     * (no INTERNAL_FUNCTION("O"."DUE_DATE")). EXPLAIN PLAN types binds as VARCHAR2, but the CAST in the
     * fragment fixes the compared type to DATE whatever the bind type, so a clean plan here holds at
     * runtime. Negative control in the same test: "o.due_date <= CAST(:x AS TIMESTAMP)" MUST show
     * INTERNAL_FUNCTION, which proves the check can fail.
     */
    @Test fun dateColumnIsNotConverted(): Unit = TODO()
}
