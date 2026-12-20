package com.example.fab.core

import com.example.fab.entry.DbTimeSource
import io.quarkus.test.junit.QuarkusTest
import jakarta.inject.Inject
import org.jdbi.v3.core.Jdbi
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.LocalDateTime
import java.util.TimeZone

/** The production TimeSource reads SYSDATE as a LocalDateTime with no JVM-zone shift. */
@QuarkusTest
class DbTimeSourceIT {

    @Inject lateinit var jdbi: Jdbi

    @Test fun nowIsDatabaseTimeWhateverTheJvmZone() {
        val original = TimeZone.getDefault()
        try {
            for (zone in listOf("UTC", "Asia/Taipei")) {
                TimeZone.setDefault(TimeZone.getTimeZone(zone))
                val now = DbTimeSource(jdbi).now()
                val text = jdbi.withHandle<String, Exception> { h ->
                    h.createQuery("SELECT TO_CHAR(SYSDATE, 'YYYY-MM-DD\"T\"HH24:MI:SS') FROM dual").mapTo(String::class.java).one()
                }
                val gap = Duration.between(LocalDateTime.parse(text), now).abs()
                assertTrue(gap <= Duration.ofSeconds(5), "zone $zone: DbTimeSource $now vs SYSDATE $text")
            }
        } finally {
            TimeZone.setDefault(original)
        }
    }
}
