package com.example.fab

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

/**
 * Every text file uses plain ASCII punctuation (spec): no em or en dash, curly quote, ellipsis, arrow,
 * box-drawing character or full-width punctuation. Letters of any script are fine (a Traditional
 * Chinese guide is welcome). Binary files (holding a NUL byte) are skipped.
 */
class TextPunctuationTest {

    @Test fun theRuleCatchesWhatItShould() {
        listOf('\u2014', '\u2013', '\u201C', '\u2019', '\u2026', '\u2192', '\u2500', '\u3002', '\uFF0C').forEach { assertTrue(forbidden(it), "U+%04X".format(it.code)) }
        listOf('a', '-', '"', '\u4E2D', '\u6587', '\u00E9').forEach { assertFalse(forbidden(it), "U+%04X".format(it.code)) }
    }

    @Test fun everyTextFileUsesAsciiPunctuation() {
        val skip = setOf(".git", "target", ".idea", ".codegraph")
        val bad = File(".").walkTopDown().onEnter { it.name !in skip }.filter { it.isFile }.flatMap { f ->
            val bytes = f.readBytes()
            if (0.toByte() in bytes) emptySequence()
            else bytes.decodeToString().lineSequence().mapIndexedNotNull { i, line ->
                line.firstOrNull(::forbidden)?.let { "${f.path}:${i + 1}: U+%04X".format(it.code) }
            }
        }.toList()
        assertEquals(emptyList<String>(), bad)
    }

    private fun forbidden(c: Char): Boolean = c.code in 0x2010..0x2027 ||  // dashes, curly quotes, bullets, ellipsis
        c.code in 0x2030..0x205E ||                                        // primes, angle quotes, other punctuation
        c.code in 0x2190..0x21FF || c.code in 0x27F0..0x27FF || c.code in 0x2900..0x297F || // arrows
        c.code in 0x2500..0x259F ||                                        // box drawing, blocks
        c.code in 0x3000..0x303F ||                                        // CJK punctuation
        c.code in 0xFF00..0xFF65 ||                                        // full-width punctuation
        c == '\u00AB' || c == '\u00BB' || c == '\u00A0'                    // angle quotes, no-break space
}
