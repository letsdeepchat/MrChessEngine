package com.mrchess.core.tv

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

/**
 * The moves of a live game, rebuilt from positions. Lichess sends positions, not a move list, over two
 * streams: the game stream repeats the whole game from move 1 but a few seconds late, the TV feed is
 * immediate but starts in the middle. [history] takes the first, [live] the second; both grow one line,
 * and what the feed sent before the history caught up waits until it connects.
 */
class TvLine private constructor(
    val start: Position,
    private val moves: List<Pair<String, Position>>,
    /** Positions already read from the game stream. */
    private val read: Int,
    private val waiting: List<TvFrame>,
) {
    constructor(start: Position) : this(start, emptyList(), 1, emptyList())

    val last: Position get() = moves.lastOrNull()?.second ?: start
    val size: Int get() = moves.size
    val sans: List<String> get() = moves.map { it.first }

    private fun with(moves: List<Pair<String, Position>> = this.moves, read: Int = this.read, waiting: List<TvFrame> = this.waiting) = TvLine(start, moves, read, waiting)
    private fun at(i: Int) = if (i == 0) start else moves[i - 1].second

    /** The line with the move that leads from its end to [f], or null when no legal move does. */
    private fun extended(f: TvFrame): TvLine? {
        val from = last
        if (from.sideToMove == f.position.sideToMove) return null
        fun fits(m: Move) = same(from.play(m, validate = false), f.position)
        val m = f.lastMove?.takeIf { from.isLegal(it) && fits(it) } ?: from.legalMoves().firstOrNull(::fits) ?: return null
        return with(moves = moves + (from.toSan(m) to from.play(m, validate = false)))
    }

    private fun connected(): TvLine {
        var line = this
        while (true) {
            val f = line.waiting.firstOrNull() ?: return line
            line = if (same(line.last, f.position)) line.with(waiting = line.waiting.drop(1)) else line.extended(f)?.let { it.with(waiting = line.waiting.drop(1)) } ?: return line
        }
    }

    /** The next position of the game stream. It is the authority: where it disagrees the line follows it. */
    fun history(f: TvFrame): TvLine {
        if (read == 1 && moves.isEmpty() && same(start, f.position)) return this
        if (read <= moves.size) {
            if (same(at(read), f.position)) return with(read = read + 1)
            return with(moves = moves.take(read - 1)).history(f)
        }
        return (extended(f)?.with(read = read + 1) ?: with(waiting = waiting + f)).connected()
    }

    /** A position of the TV feed, as it is played. */
    fun live(f: TvFrame): TvLine = when {
        same(last, f.position) -> this
        waiting.isEmpty() -> extended(f) ?: with(waiting = listOf(f))
        else -> with(waiting = (waiting + f).takeLast(MAX_WAITING)).connected()
    }

    /** "1. e4 e5", "2. Nf3": one entry per full move. A line that starts with Black reads "12… Rd8". */
    fun pairs(): List<String> {
        val out = ArrayList<String>()
        var no = start.fullmoveNumber
        var i = 0
        if (start.sideToMove == Side.BLACK && moves.isNotEmpty()) { out += "$no… ${moves[0].first}"; no++; i = 1 }
        while (i < moves.size) { out += "$no. " + moves.subList(i, minOf(i + 2, moves.size)).joinToString(" ") { it.first }; no++; i += 2 }
        return out
    }

    companion object {
        private const val MAX_WAITING = 400
        /** The feed leaves castling rights and counters out: the pieces and the side to move decide. */
        fun same(a: Position, b: Position): Boolean = a.sideToMove == b.sideToMove && (0 until 64).all { a[it] == b[it] }
    }
}
