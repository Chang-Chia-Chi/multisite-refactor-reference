package com.example.fab

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.io.File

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

    private fun forbidden(c: Char): Boolean = FORBIDDEN_RANGES.any { c.code in it } || c in FORBIDDEN_SINGLES

    private companion object {
        val DASHES_QUOTES_BULLETS_ELLIPSIS = 0x2010..0x2027
        val PRIMES_ANGLE_QUOTES_OTHER_PUNCTUATION = 0x2030..0x205E
        val ARROWS = 0x2190..0x21FF
        val SUPPLEMENTAL_ARROWS_A = 0x27F0..0x27FF
        val SUPPLEMENTAL_ARROWS_B = 0x2900..0x297F
        val BOX_DRAWING_AND_BLOCKS = 0x2500..0x259F
        val CJK_PUNCTUATION = 0x3000..0x303F
        val FULL_WIDTH_PUNCTUATION = 0xFF00..0xFF65
        val FORBIDDEN_RANGES = listOf(
            DASHES_QUOTES_BULLETS_ELLIPSIS, PRIMES_ANGLE_QUOTES_OTHER_PUNCTUATION,
            ARROWS, SUPPLEMENTAL_ARROWS_A, SUPPLEMENTAL_ARROWS_B,
            BOX_DRAWING_AND_BLOCKS, CJK_PUNCTUATION, FULL_WIDTH_PUNCTUATION,
        )
        const val LEFT_ANGLE_QUOTE = '\u00AB'
        const val RIGHT_ANGLE_QUOTE = '\u00BB'
        const val NO_BREAK_SPACE = '\u00A0'
        val FORBIDDEN_SINGLES = setOf(LEFT_ANGLE_QUOTE, RIGHT_ANGLE_QUOTE, NO_BREAK_SPACE)
    }
}
