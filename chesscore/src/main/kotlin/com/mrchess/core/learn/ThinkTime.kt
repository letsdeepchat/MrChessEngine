package com.mrchess.core.learn

/**
 * Mandatory think time for local games (Play Bot and Two Player): before a player may submit
 * their n-th move they must look at the position for at least [secondsFor] (n) seconds.
 *
 *   move 1 → 5 s, move 2 → 10 s, moves 3–15 → 15 s, move 16 onwards → 30 s.
 *
 * Moves 11–15 are not named in the specification; they keep the 15 s of moves 3–10.
 */
object ThinkTime {
    fun secondsFor(moveNumber: Int): Int = when {
        moveNumber <= 1 -> 5
        moveNumber == 2 -> 10
        moveNumber <= 15 -> 15
        else -> 30
    }

    /**
     * The side to move's own move number at [ply] plies into a game: the side that moved first
     * plays its moves at plies 0, 2, 4…, the other side at plies 1, 3, 5…, so both count 1, 2, 3….
     */
    fun moveNumberAtPly(ply: Int): Int = ply / 2 + 1
}
