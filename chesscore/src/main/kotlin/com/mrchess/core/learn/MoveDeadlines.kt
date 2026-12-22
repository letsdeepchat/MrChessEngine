package com.mrchess.core.learn

/**
 * Per-position move countdown deadlines on a monotonic clock ([now], e.g. `elapsedRealtime`;
 * never wall-clock time, so changing the phone's clock cannot jump a timer).
 *
 * Each position of a game (keyed by [id]) keeps its own deadline, so browsing back and forth never
 * resets a clock. [pause] freezes the remaining time of a position when the board leaves the
 * screen (tab switch, app in the background) and [resume] continues from exactly that time.
 *
 * The same deadlines drive the countdown badge and the piece lock ([remaining] > 0), so the board
 * unlocks at the very moment the badge reaches 0.
 */
class MoveDeadlines(private val now: () -> Long) {
    private val deadlines = HashMap<String, Long>()
    private var paused: Pair<String, Long>? = null

    /** Deadline of position [id]; started now with [totalMs] the first time it is asked for. */
    fun deadline(id: String, totalMs: Long): Long = deadlines.getOrPut(id) { now() + totalMs }

    /** Milliseconds left for [id] (≥ 0). */
    fun remaining(id: String, totalMs: Long): Long = (deadline(id, totalMs) - now()).coerceAtLeast(0L)

    fun pause(id: String) {
        deadlines[id]?.let { d -> paused = id to (d - now()).coerceAtLeast(0L) }
    }

    fun resume(id: String) {
        paused?.let { (pid, left) -> if (pid == id) deadlines[id] = now() + left }
        paused = null
    }

    /** New game, take-back or timer switched off: every move gets its full time again. */
    fun clear() {
        deadlines.clear()
        paused = null
    }
}
