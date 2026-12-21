package com.mrchess.core

import com.mrchess.core.review.MoveQuality
import org.junit.Assert.assertEquals
import org.junit.Test

/** Locks the Chess.com-style classification symbols and colours so a theme change can't re-tint them again. */
class MoveQualityStyleTest {
    @Test fun symbolsAndColoursAreTheStandardOnes() {
        val expected = mapOf(
            MoveQuality.BRILLIANT to ("!!" to 0xFF1BACA6),
            MoveQuality.GREAT to ("!" to 0xFF5C8BB0),
            MoveQuality.BEST to ("★" to 0xFF81B64C),
            MoveQuality.EXCELLENT to ("👍" to 0xFF96BC4B),
            MoveQuality.GOOD to ("✓" to 0xFF96AF8B),
            MoveQuality.BOOK to ("📖" to 0xFFA88865),
            MoveQuality.INACCURACY to ("?!" to 0xFFF7C631),
            MoveQuality.MISTAKE to ("?" to 0xFFE58F2A),
            MoveQuality.MISS to ("❌" to 0xFFFF7769),
            MoveQuality.BLUNDER to ("??" to 0xFFCA3431),
            MoveQuality.FORCED to ("□" to 0xFF9E9E9E),
        )
        assertEquals(MoveQuality.entries.toSet(), expected.keys)
        for ((q, e) in expected) {
            assertEquals("$q symbol", e.first, q.symbol)
            assertEquals("$q colour", e.second, q.color)
        }
    }

    @Test fun everyClassHasADistinctColourAndTheAppAccentIsNotUsed() {
        val colours = MoveQuality.entries.map { it.color }
        assertEquals(colours.size, colours.toSet().size)
        // The app accent (Teal-Aqua #2BB3A3) must never leak into the semantic badge palette.
        assert(0xFF2BB3A3 !in colours)
    }
}
