package com.mrchess.core.learn

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

/**
 * A main line to learn by heart, with the plan behind it. [side] is the repertoire it belongs to
 * (the side the player trains); [family] groups variations of one opening in the list.
 */
data class OpeningLine(
    val id: String,
    val name: String,
    val eco: String,
    val moves: List<String>,
    val idea: String,
    val side: Side = Side.WHITE,
    val family: String = name.substringBefore(':'),
) {
    val sanMoves: List<String> by lazy { Position.start().uciLineToSan(moves) }
    /** "1. e4 e5 2. Nf3 Nc6" */
    val moveText: String get() = sanMoves.chunked(2).mapIndexed { i, mv -> "${i + 1}. ${mv.joinToString(" ")}" }.joinToString(" ")
}

/**
 * Opening Practice: curated White and Black repertoires with key variations. Ids are persisted
 * as progress keys, so never rename them.
 */
object OpeningCatalog {
    private val W = Side.WHITE
    private val B = Side.BLACK
    private fun line(id: String, eco: String, name: String, moves: String, idea: String, side: Side, family: String) =
        OpeningLine(id, name, eco, moves.split(' '), idea, side, family)

    val lines: List<OpeningLine> = listOf(
        // ---------------------------------------------------------------- White repertoire
        line("italian", "C53", "Italian Game: Giuoco Piano", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 c2c3 g8f6 d2d4 e5d4",
            "White aims the bishop at f7 and builds a big centre with c3 and d4.", W, "Italian Game"),
        line("two-knights", "C55", "Italian Game: Two Knights Defense, Modern Bishop's Opening", "e2e4 e7e5 g1f3 b8c6 f1c4 g8f6 d2d3 f8e7 e1g1 e8g8",
            "The quiet Italian: d3 protects e4, White castles and prepares c3 and d4 slowly.", W, "Italian Game"),
        line("evans", "C52", "Italian Game: Evans Gambit, Main Line", "e2e4 e7e5 g1f3 b8c6 f1c4 f8c5 b2b4 c5b4 c2c3 b4a5 d2d4",
            "White gives a pawn to gain time for c3 and d4 and a fast attack.", W, "Italian Game"),
        line("ruy-lopez", "C84", "Ruy Lopez: Closed", "e2e4 e7e5 g1f3 b8c6 f1b5 a7a6 b5a4 g8f6 e1g1 f8e7 f1e1 b7b5 a4b3 d7d6 c2c3 e8g8",
            "White pressures the knight that defends e5; Black gains space on the queenside with ...a6 and ...b5.", W, "Ruy Lopez"),
        line("berlin", "C67", "Ruy Lopez: Berlin Defense", "e2e4 e7e5 g1f3 b8c6 f1b5 g8f6 e1g1 f6e4 d2d4 e4d6 b5c6 d7c6 d4e5 d6f5",
            "The Berlin endgame: Black gives up castling for the bishop pair and a rock-solid position.", W, "Ruy Lopez"),
        line("scotch", "C45", "Scotch Game", "e2e4 e7e5 g1f3 b8c6 d2d4 e5d4 f3d4 g8f6 d4c6 b7c6 e4e5 d8e7",
            "White opens the centre at once with d4; Black counterattacks the e-pawn.", W, "Scotch Game"),
        line("qga", "D20", "Queen's Gambit Accepted", "d2d4 d7d5 c2c4 d5c4 e2e3 g8f6 f1c4 e7e6 g1f3 c7c5",
            "Black takes the c4 pawn, then hits back in the centre with ...c5.", W, "Queen's Gambit"),
        line("qgd-exchange", "D35", "Queen's Gambit Declined: Exchange Variation", "d2d4 d7d5 c2c4 e7e6 b1c3 g8f6 c4d5 e6d5 c1g5 f8e7 e2e3 e8g8",
            "White fixes the pawn structure with cxd5 and plans a minority attack with b4–b5.", W, "Queen's Gambit"),
        line("london", "D02", "London System", "d2d4 d7d5 c1f4 g8f6 e2e3 e7e6 g1f3 c7c5 c2c3 b8c6",
            "White develops the bishop to f4 and builds a sturdy d4–e3–c3 pawn triangle.", W, "London System"),
        line("vienna", "C29", "Vienna Game: Vienna Gambit", "e2e4 e7e5 b1c3 g8f6 f2f4 d7d5 f4e5 f6e4 g1f3 f8e7",
            "Nc3 first, then f4: White opens the f-file while Black strikes back with ...d5.", W, "Vienna Game"),
        line("kings-gambit", "C39", "King's Gambit Accepted: Kieseritzky Gambit", "e2e4 e7e5 f2f4 e5f4 g1f3 g7g5 h2h4 g5g4 f3e5",
            "White sacrifices the f-pawn for quick development and an open f-file against f7.", W, "King's Gambit"),
        line("english", "A29", "English Opening: King's English Variation", "c2c4 e7e5 b1c3 g8f6 g2g3 d7d5 c4d5 f6d5 f1g2 d5b6",
            "A reversed Sicilian: White controls d5 and opens the long diagonal.", W, "English Opening"),
        line("reti", "A09", "Réti Opening", "g1f3 d7d5 c2c4 e7e6 g2g3 g8f6 f1g2 f8e7 e1g1 e8g8",
            "Hypermodern: White attacks the centre from the side with c4 and the fianchettoed bishop.", W, "Réti Opening"),
        // ---------------------------------------------------------------- Black repertoire
        line("najdorf", "B90", "Sicilian Defense: Najdorf Variation", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 a7a6",
            "Black trades a wing pawn for a centre pawn and keeps flexible with ...a6.", B, "Sicilian Defense"),
        line("dragon", "B70", "Sicilian Defense: Dragon Variation", "e2e4 c7c5 g1f3 d7d6 d2d4 c5d4 f3d4 g8f6 b1c3 g7g6",
            "Black fianchettoes the bishop on the long a1–h8 diagonal.", B, "Sicilian Defense"),
        line("sicilian-alapin", "B22", "Sicilian Defense: Alapin Variation", "e2e4 c7c5 c2c3 g8f6 e4e5 f6d5 d2d4 c5d4 g1f3",
            "Against c3, Black hits e4 with ...Nf6 and plays against White's centre.", B, "Sicilian Defense"),
        line("french-advance", "C02", "French Defense: Advance Variation", "e2e4 e7e6 d2d4 d7d5 e4e5 c7c5 c2c3 b8c6 g1f3 d8b6",
            "Black attacks White's pawn chain at its base, d4.", B, "French Defense"),
        line("french-winawer", "C18", "French Defense: Winawer Variation", "e2e4 e7e6 d2d4 d7d5 b1c3 f8b4 e4e5 c7c5 a2a3 b4c3 b2c3",
            "Black pins the knight, gives the bishop for it and attacks the doubled c-pawns.", B, "French Defense"),
        line("caro-kann", "B18", "Caro-Kann Defense: Classical Variation", "e2e4 c7c6 d2d4 d7d5 b1c3 d5e4 c3e4 c8f5 e4g3 f5g6",
            "Black develops the light-squared bishop before closing it in with ...e6.", B, "Caro-Kann Defense"),
        line("caro-advance", "B12", "Caro-Kann Defense: Advance Variation", "e2e4 c7c6 d2d4 d7d5 e4e5 c8f5 g1f3 e7e6 f1e2 c6c5",
            "The bishop comes out to f5 first, then ...e6 and ...c5 attack the centre.", B, "Caro-Kann Defense"),
        line("scandinavian", "B01", "Scandinavian Defense: Main Line", "e2e4 d7d5 e4d5 d8d5 b1c3 d5a5 d2d4 g8f6 g1f3 c8f5",
            "Black recaptures with the queen and parks it safely on a5.", B, "Scandinavian Defense"),
        line("petrov", "C42", "Petrov's Defense: Classical Attack", "e2e4 e7e5 g1f3 g8f6 f3e5 d7d6 e5f3 f6e4 d2d4 d6d5 f1d3",
            "Black mirrors White's attack on e5; ...d6 first, then take on e4.", B, "Petrov's Defense"),
        line("qgd", "D60", "Queen's Gambit Declined: Orthodox Defense", "d2d4 g8f6 c2c4 e7e6 g1f3 d7d5 b1c3 f8e7 c1g5 e8g8 e2e3 b8d7",
            "Black holds the d5 pawn and finishes development solidly.", B, "Queen's Gambit Declined"),
        line("slav", "D17", "Slav Defense: Czech Variation", "d2d4 d7d5 c2c4 c7c6 g1f3 g8f6 b1c3 d5c4 a2a4 c8f5",
            "Black supports d5 with a pawn and frees the light-squared bishop.", B, "Slav Defense"),
        line("kings-indian", "E92", "King's Indian Defense: Classical Variation", "d2d4 g8f6 c2c4 g7g6 b1c3 f8g7 e2e4 d7d6 g1f3 e8g8 f1e2 e7e5",
            "Black lets White build a centre, then strikes at it with ...e5.", B, "King's Indian Defense"),
        line("nimzo", "E48", "Nimzo-Indian Defense", "d2d4 g8f6 c2c4 e7e6 b1c3 f8b4 e2e3 e8g8 f1d3 d7d5",
            "Black pins the c3 knight to fight for the e4 square.", B, "Nimzo-Indian Defense"),
        line("pirc", "B08", "Pirc Defense: Classical Variation", "e2e4 d7d6 d2d4 g8f6 b1c3 g7g6 g1f3 f8g7 f1e2 e8g8 e1g1",
            "Black allows a big centre, fianchettoes and counterattacks it later with ...c5 or ...e5.", B, "Pirc / Modern Defense"),
        line("modern", "B06", "Modern Defense: Standard Defense", "e2e4 g7g6 d2d4 f8g7 b1c3 d7d6 c1e3 a7a6",
            "Even more flexible than the Pirc: the knight stays home while Black prepares ...b5.", B, "Pirc / Modern Defense"),
    )

    fun byId(id: String): OpeningLine? = lines.firstOrNull { it.id == id }

    /** The curated repertoire of one colour, in list order. */
    fun forSide(side: Side): List<OpeningLine> = lines.filter { it.side == side }

    /** Repertoire of one colour grouped into openings with their variations. */
    fun families(side: Side): List<Pair<String, List<OpeningLine>>> =
        forSide(side).groupBy { it.family }.toList()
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

    /** The drill at the player's previous turn, or null at their first move of the line. */
    fun previousTurn(): OpeningDrill? =
        (ply - 1 downTo 0).firstOrNull { (it % 2 == 0) == (userSide == Side.WHITE) }?.let { copy(ply = it) }

    fun restart() = OpeningDrill(line, userSide)
}
