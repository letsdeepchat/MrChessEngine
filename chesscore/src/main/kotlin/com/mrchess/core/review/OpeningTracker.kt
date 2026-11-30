package com.mrchess.core.review

import com.mrchess.core.rules.GameTimeline

/**
 * Names the opening of a game as it is played: the deepest position of the line so far that the
 * built-in opening book knows. Once a game leaves the book the last named opening stays.
 */
object OpeningTracker {
    /** The opening reached by [ply] (default: the position on the board), or null if none is known. */
    fun at(t: GameTimeline, ply: Int = t.currentPly): OpeningBook.Opening? {
        for (i in minOf(ply, t.lastPly, OpeningBook.MAX_PLY) downTo 1) {
            OpeningBook.lookup(t.positionAt(i))?.let { return it }
        }
        return null
    }

    /** The opening of the whole game (its last book position). */
    fun ofGame(t: GameTimeline): OpeningBook.Opening? = at(t, t.lastPly)

    /** "C50 · Italian Game: Giuoco Piano" */
    fun label(o: OpeningBook.Opening): String = "${o.eco} · ${o.name}"
}
