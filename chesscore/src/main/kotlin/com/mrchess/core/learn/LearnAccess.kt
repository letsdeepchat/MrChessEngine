package com.mrchess.core.learn

import com.mrchess.core.rules.Side

/**
 * Which parts of Learn are free: the first section of Fundamentals and Endgames, the first section of
 * the White and of the Black openings, and the player's own openings. Later sections need Premium.
 */
object LearnAccess {
    fun isFree(c: Chapter): Boolean = Curriculum.chapters(c.track).first().id == c.id

    fun isFree(line: OpeningLine, side: Side): Boolean =
        line.id.startsWith("custom:") || line.family == OpeningCatalog.families(side).first().first
}
