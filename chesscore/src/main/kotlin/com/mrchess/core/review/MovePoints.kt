package com.mrchess.core.review

import com.mrchess.core.rules.MoveNode
import com.mrchess.core.rules.Side

/**
 * Move-quality points and pre-move predictions.
 *
 *   Brilliant +5 · Great +4 · Best +3 · Excellent +2 · Good +1 · Book 0 · Forced 0
 *   Inaccuracy −1 · Miss −2 · Mistake −3 · Blunder −4
 *
 * A player may tag a move with the quality they expect before playing it ([PREDICTABLE]). When the
 * engine's classification is exactly that tag, the move earns [PREDICTION_BONUS] extra points;
 * otherwise no bonus (the move's own points still count).
 */
object MovePoints {
    const val PREDICTION_BONUS = 2

    /** Tags offered on the pre-move bar, weakest to strongest. */
    val PREDICTABLE = listOf(MoveQuality.GOOD, MoveQuality.EXCELLENT, MoveQuality.BEST, MoveQuality.GREAT, MoveQuality.BRILLIANT)

    fun of(q: MoveQuality): Int = when (q) {
        MoveQuality.BRILLIANT -> 5
        MoveQuality.GREAT -> 4
        MoveQuality.BEST -> 3
        MoveQuality.EXCELLENT -> 2
        MoveQuality.GOOD -> 1
        MoveQuality.BOOK, MoveQuality.FORCED -> 0
        MoveQuality.INACCURACY -> -1
        MoveQuality.MISS -> -2
        MoveQuality.MISTAKE -> -3
        MoveQuality.BLUNDER -> -4
    }

    /** "+3", "0", "−2". */
    fun signed(n: Int): String = when {
        n > 0 -> "+$n"
        n < 0 -> "−${-n}"
        else -> "0"
    }

    /** Points of one side: move points by quality, prediction results and the totals. */
    data class SideScore(
        val byQuality: Map<MoveQuality, Int> = emptyMap(),
        val guesses: Int = 0,
        /** Predictions whose move is classified so far. */
        val judged: Int = 0,
        val correct: Int = 0,
    ) {
        val movePoints: Int get() = byQuality.entries.sumOf { of(it.key) * it.value }
        val bonus: Int get() = correct * PREDICTION_BONUS
        val total: Int get() = movePoints + bonus
        /** Correct guesses / judged guesses, 0..100, or null without any judged guess. */
        val predictionAccuracy: Double? get() = if (judged == 0) null else correct * 100.0 / judged
    }

    data class Sheet(val white: SideScore = SideScore(), val black: SideScore = SideScore()) {
        operator fun get(side: Side): SideScore = if (side == Side.WHITE) white else black
    }

    /** Outcome of one move's prediction: null when there was none or the move is not classified yet. */
    fun predictionHit(node: MoveNode): Boolean? {
        val p = node.prediction ?: return null
        val q = node.annotation?.quality ?: return null
        return p == q
    }

    fun sheet(nodes: List<MoveNode>): Sheet {
        fun side(s: Side): SideScore {
            val mine = nodes.filter { it.mover == s }
            val counts = mine.mapNotNull { it.annotation?.quality }.groupingBy { it }.eachCount()
            val guessed = mine.filter { it.prediction != null }
            val judged = guessed.mapNotNull { predictionHit(it) }
            return SideScore(counts, guessed.size, judged.size, judged.count { it })
        }
        return Sheet(side(Side.WHITE), side(Side.BLACK))
    }

    // ---- persistence in a PGN tag, so saved games keep their predictions: "3:BEST,4:GOOD"

    const val TAG = "MrPredictions"

    fun encode(nodes: List<MoveNode>): String? =
        nodes.mapIndexedNotNull { i, n -> n.prediction?.let { "$i:${it.name}" } }.joinToString(",").ifEmpty { null }

    fun decode(s: String?): Map<Int, MoveQuality> = s.orEmpty().split(',').mapNotNull { e ->
        val i = e.indexOf(':')
        if (i <= 0) return@mapNotNull null
        val idx = e.substring(0, i).toIntOrNull() ?: return@mapNotNull null
        val q = MoveQuality.entries.firstOrNull { it.name == e.substring(i + 1) } ?: return@mapNotNull null
        idx to q
    }.toMap()
}
