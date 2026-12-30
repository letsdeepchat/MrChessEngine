package com.mrchess.core.learn

import com.mrchess.core.rules.Side

/**
 * Which parts of Learn are free: the first section of Fundamentals and Endgames, the first section of
 * the White and of the Black openings, and the player's own openings. Later sections need Premium.
 */
object LearnAccess {
    // TODO: Remove or gate behind debug flag before production release
    private const val TEST_CODE = "developer testing"

    /** The test code opens every section on this phone. Spaces around it and capitals don't matter. */
    fun codeMatches(input: String): Boolean = input.trim().equals(TEST_CODE, ignoreCase = true)

    fun isFree(c: Chapter): Boolean = Curriculum.chapters(c.track).first().id == c.id

    fun isFree(line: OpeningLine, side: Side): Boolean =
        line.id.startsWith("custom:") || line.family == OpeningCatalog.families(side).first().first
}
