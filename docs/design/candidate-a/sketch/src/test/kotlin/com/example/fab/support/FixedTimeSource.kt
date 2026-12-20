package com.example.fab.support

import com.example.fab.contract.FIXED_NOW
import com.example.fab.core.TimeSource
import jakarta.inject.Singleton
import java.time.LocalDateTime

/** The TimeSource bean in every @QuarkusTest: DbTimeSource is @DefaultBean, so this one wins. */
@Singleton
class FixedTimeSource : TimeSource {
    override fun now(): LocalDateTime = FIXED_NOW
}
