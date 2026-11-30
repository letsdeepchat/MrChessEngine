package com.mrchess.core.learn

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

/** A main line to learn by heart, with the plan behind it. */
data class OpeningLine(val id: String, val name: String, val eco: String, val moves: List<String>, val idea: String) {
    val sanMoves: List<String> by lazy { Position.start().uciLineToSan(moves) }
}

/** Opening Practice: popular main lines, played from either side. */
object OpeningCatalog {
    private fun line(id: String, eco: String, name: String, moves: String, idea: String) =
        OpeningLine(id, name, eco, moves.split(' '), idea)

    val lines: List<OpeningLine> = listOf(
        line("italian", "C53", "Italian Game: Giuoco Piano", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d4 e5d4",
            "White aims the bishop at f7 and builds a big centre with c3 and d4."),
        line("ruy-lopez", "C84", "Ruy Lopez: Closed", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6 c2c3 e8g8",
            "White pressures the knight that defends e5; Black gains space on the queenside with ...a6 and ...b5."),
        line("scotch", "C45", "Scotch Game", "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6 d4c6 b7c6 e4e5 d8e7",
            "White opens the centre at once with d4; Black counterattacks the e-pawn."),
        line("najdorf", "B90", "Sicilian Defense: Najdorf Variation", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6",
            "Black trades a wing pawn for a centre pawn and keeps flexible with ...a6."),
        line("dragon", "B70", "Sicilian Defense: Dragon Variation", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6",
            "Black fianchettoes the bishop on the long a1–h8 diagonal."),
        line("french-advance", "C02", "French Defense: Advance Variation", "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3 d8b6",
            "Black attacks White's pawn chain at its base, d4."),
        line("caro-kann", "B18", "Caro-Kann Defense: Classical Variation", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5 e4g3 f5g6",
            "Black develops the light-squared bishop before closing it in with ...e6."),
        line("scandinavian", "B01", "Scandinavian Defense: Main Line", "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5 d2d4 g8f6 g1f3 c8f5",
            "Black recaptures with the queen and parks it safely on a5."),
        line("qgd", "D60", "Queen's Gambit Declined: Orthodox Defense", "d2d4 g8f6 c2c4 e7e6 g1f3 d7d5 b1c3 f8e7 c1g5 e8g8 e2e3 b8d7",
            "Black holds the d5 pawn and finishes development solidly."),
        line("qga", "D20", "Queen's Gambit Accepted", "d2d4 d7d5 c2c4 d5c4 e2e3 g8f6 f1c4 e7e6 g1f3 c7c5",
            "Black takes the c4 pawn, then hits back in the centre with ...c5."),
        line("slav", "D17", "Slav Defense: Czech Variation", "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5",
            "Black supports d5 with a pawn and frees the light-squared bishop."),
        line("kings-indian", "E92", "King's Indian Defense: Classical Variation", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2 e7e5",
            "Black lets White build a centre, then strikes at it with ...e5."),
        line("nimzo", "E48", "Nimzo-Indian Defense", "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 e2e3 e8g8 f1d3 d7d5",
            "Black pins the c3 knight to fight for the e4 square."),
        line("london", "D02", "London System", "d2d4 d7d5 c1f4 g8f6 e2e3 e7e6 g1f3 c7c5 c2c3 b8c6",
            "White develops the bishop to f4 and builds a sturdy d4–e3–c3 pawn triangle."),
        line("english", "A29", "English Opening: King's English Variation", "c2c4 e7e5 b1c3 g8f6 g2g3 d7d5 c4d5 f6d5 f1g2 d5b6",
            "A reversed Sicilian: White controls d5 and opens the long diagonal."),
    )

    fun byId(id: String): OpeningLine? = lines.firstOrNull { it.id == id }
}

/**
 * Walks through one [OpeningLine]. The player must find each of their side's main-line moves;
 * the app plays the other side's. Immutable: every action returns a new drill.
 */
data class OpeningDrill(
    val line: OpeningLine,
    val userSide: Side,
    /** Number of moves of the line already on the board. */
    val ply: Int = 0,
    /** Wrong tries so far in this run. */
    val misses: Int = 0,
) {
    enum class Outcome { CORRECT, COMPLETE, WRONG, IGNORED }

    val position: Position by lazy(LazyThreadSafetyMode.PUBLICATION) {
        var p = Position.start()
        for (i in 0 until ply) p = p.play(Move.fromUci(line.moves[i]), validate = false)
        p
    }
    val lastMove: Move? get() = if (ply == 0) null else Move.fromUci(line.moves[ply - 1])
    val finished: Boolean get() = ply >= line.moves.size
    /** White moves at even plies. */
    val userTurn: Boolean get() = !finished && (ply % 2 == 0) == (userSide == Side.WHITE)
    val expected: Move? get() = line.moves.getOrNull(ply)?.let(Move::fromUci)

    /** The app plays the opponent's main-line move. */
    fun opponentMove(): OpeningDrill = if (finished || userTurn) this else copy(ply = ply + 1)

    fun userMove(m: Move): Pair<OpeningDrill, Outcome> {
        if (!userTurn) return this to Outcome.IGNORED
        if (!position.isLegal(m)) return this to Outcome.IGNORED
        val want = expected ?: return this to Outcome.IGNORED
        if (m.uci.take(4) != want.uci.take(4)) return copy(misses = misses + 1) to Outcome.WRONG
        val next = copy(ply = ply + 1)
        return next to if (next.finished) Outcome.COMPLETE else Outcome.CORRECT
    }

    fun restart() = OpeningDrill(line, userSide)
}
