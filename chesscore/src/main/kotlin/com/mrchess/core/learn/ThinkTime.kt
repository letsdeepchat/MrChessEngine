package com.mrchess.core.learn

/**
 * Move timer profiles for local games (Play Bot and Two Player). "Move" is the player's own
 * full-move number (White's and Black's first moves are both move 1), see [ThinkTime.moveNumberAtPly].
 *
 * Moves 1–5 of each side are the opening phase: no countdown and no lock. The clock starts at each
 * side's move 6.
 * It is a think-first timer: the player's pieces stay locked until it reaches 0, then they move
 * by hand. It never plays or forfeits a move for anyone.
 *
 * [id] is persisted, so never rename it.
 */
enum class TimerPreset(val id: String, val label: String, val detail: String, private val tiers: List<Pair<Int, Int>>, private val ceiling: Int) {
    /** 6–10: 3 s, 11–15: 5 s, 16–20: 10 s, 21+: 15 s. */
    BLITZ("blitz", "Fast / Blitz", "3s → 15s", listOf(10 to 3, 15 to 5, 20 to 10), 15),
    /** 6–10: 5 s, 11–15: 10 s, 16–20: 15 s, 21+: 30 s. */
    STANDARD("standard", "Standard Escalating", "5s → 30s", listOf(10 to 5, 15 to 10, 20 to 15), 30),
    /** 6–10: 10 s, 11–15: 20 s, 16–20: 30 s, 21–25: 50 s, 26+: 60 s. */
    DEEP("deep", "Deep Thinking", "10s → 60s", listOf(10 to 10, 15 to 20, 20 to 30, 25 to 50), 60);

    /** Seconds for the player's [moveNumber]-th move (null during the opening phase, moves 1..[ThinkTime.BOOK_MOVES]). */
    fun secondsFor(moveNumber: Int): Int? {
        if (moveNumber <= ThinkTime.BOOK_MOVES) return null
        return tiers.firstOrNull { moveNumber <= it.first }?.second ?: ceiling
    }

    /** The longest any single move ever has to wait with this preset. */
    val maxSeconds: Int get() = ceiling

    companion object {
        val DEFAULT = BLITZ
        fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

object ThinkTime {
    /** Moves 1..BOOK_MOVES of each side have no countdown: the timer starts at move 6. */
    const val BOOK_MOVES = 5

    /**
     * The side to move's own move number at [ply] plies into a game: the side that moved first
     * plays its moves at plies 0, 2, 4…, the other side at plies 1, 3, 5…, so both count 1, 2, 3….
     */
    fun moveNumberAtPly(ply: Int): Int = ply / 2 + 1
}
