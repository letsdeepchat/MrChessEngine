package com.mrchess.core.learn

/**
 * Move timer for local games (Play Bot and Two Player): a player has [secondsFor] (n) seconds for
 * their n-th move; when the time runs out a random legal move is played for them. "Move" is the player's own
 * full-move number (White's and Black's first moves are both move 1), see [moveNumberAtPly].
 *
 *   moves 1–5 → 3 s, moves 6–10 → 5 s, moves 11–20 → 10 s, move 21 onwards → 15 s (the ceiling).
 *
 * The timer can be switched off from the ⋮ menu ("Move timer"); then no move ever waits.
 */
object ThinkTime {
    /** The longest any single move ever has to wait. */
    const val MAX_SECONDS = 15

    fun secondsFor(moveNumber: Int): Int = when {
        moveNumber <= 5 -> 3
        moveNumber <= 10 -> 5
        moveNumber <= 20 -> 10
        else -> MAX_SECONDS
    }

    /**
     * The side to move's own move number at [ply] plies into a game: the side that moved first
     * plays its moves at plies 0, 2, 4…, the other side at plies 1, 3, 5…, so both count 1, 2, 3….
     */
    fun moveNumberAtPly(ply: Int): Int = ply / 2 + 1
}
