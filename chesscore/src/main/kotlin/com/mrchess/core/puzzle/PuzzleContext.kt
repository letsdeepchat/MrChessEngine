package com.mrchess.core.puzzle

import com.mrchess.core.review.OpeningBook
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.PieceType
import com.mrchess.core.rules.Position

/**
 * What a puzzle grew out of: the opening of the source game, the phase of the game and the move
 * number, so the tactic has a setting. [themes] are only shown once the puzzle is over.
 */
data class PuzzleContext(val opening: String?, val phase: String, val moveNumber: Int, val themes: List<ThemeNote>) {
    data class ThemeNote(val name: String, val explanation: String?)

    /** "Sicilian Defense: Najdorf Variation · Middlegame, move 18" */
    val headline: String get() = listOfNotNull(opening, "$phase, move $moveNumber").joinToString(" · ")

    companion object {
        fun of(p: Puzzle): PuzzleContext {
            val start = Position.fromFen(p.fen)
            val shown = p.moves.firstOrNull()?.let { runCatching { start.play(Move.fromUci(it), validate = false) }.getOrNull() } ?: start
            val opening = openingName(p.openingTags) ?: (OpeningBook.lookup(shown) ?: OpeningBook.lookup(start))?.name
            return PuzzleContext(opening, phase(p, shown), shown.fullmoveNumber, p.themes.filter { it !in META }.map { ThemeNote(themeLabel(it), EXPLAIN[it]) })
        }

        /** ["Sicilian_Defense", "Sicilian_Defense_Najdorf_Variation"] → "Sicilian Defense: Najdorf Variation". */
        fun openingName(tags: List<String>): String? {
            if (tags.isEmpty()) return null
            val family = tags.first().replace('_', ' ').trim()
            val variation = tags.drop(1).lastOrNull()?.replace('_', ' ')?.removePrefix(family)?.trim()
            return if (variation.isNullOrEmpty()) family else "$family: $variation"
        }

        private fun phase(p: Puzzle, pos: Position): String = when {
            "opening" in p.themes -> "Opening"
            "endgame" in p.themes || p.themes.any { it.endsWith("Endgame") } -> "Endgame"
            "middlegame" in p.themes -> "Middlegame"
            pos.pieces().count { (_, pc) -> pc.type != PieceType.PAWN && pc.type != PieceType.KING } <= 4 -> "Endgame"
            else -> "Middlegame"
        }

        /** "mateIn2" → "mate in 2", "kingsideAttack" → "kingside attack". */
        fun themeLabel(t: String) = t.replace(Regex("([a-z])([A-Z0-9])"), "$1 $2").lowercase()

        /** Puzzle-length and source tags that say nothing about the tactic. */
        private val META = setOf("short", "long", "veryLong", "oneMove", "master", "masterVsMaster", "superGM", "opening", "middlegame", "endgame", "crushing", "advantage", "equality")

        private val EXPLAIN = mapOf(
            "fork" to "One piece attacks two targets at once; only one can be saved.",
            "pin" to "A piece cannot move without exposing a more valuable piece behind it.",
            "skewer" to "A valuable piece is attacked and, when it moves, the piece behind it falls.",
            "discoveredAttack" to "Moving one piece unmasks an attack by another.",
            "doubleCheck" to "Two pieces give check at once, so the king must move.",
            "sacrifice" to "Material is given up to gain something bigger.",
            "deflection" to "A defender is lured away from the square or piece it guards.",
            "attraction" to "A piece (often the king) is drawn onto a square where it can be attacked.",
            "decoy" to "A piece is lured onto a bad square.",
            "clearance" to "A square or line is vacated so another piece can use it.",
            "interference" to "A piece is placed between an enemy piece and what it defends.",
            "intermezzo" to "An in-between move that changes the situation before the expected reply.",
            "hangingPiece" to "An undefended piece can simply be taken.",
            "trappedPiece" to "A piece has no safe square to escape to.",
            "backRankMate" to "The king is mated on its home rank, boxed in by its own pawns.",
            "smotheredMate" to "A knight mates a king surrounded by its own pieces.",
            "mateIn1" to "Checkmate in one move.",
            "mateIn2" to "Checkmate in two moves.",
            "mateIn3" to "Checkmate in three moves.",
            "mateIn4" to "Checkmate in four moves.",
            "mateIn5" to "Checkmate in five or more moves.",
            "mate" to "The line ends in checkmate.",
            "promotion" to "A pawn reaches the last rank and promotes.",
            "advancedPawn" to "A pawn deep in enemy territory decides the game.",
            "kingsideAttack" to "An attack against the king castled on the kingside.",
            "queensideAttack" to "An attack against the king castled on the queenside.",
            "exposedKing" to "A king without pawn cover is attacked.",
            "quietMove" to "A move without check or capture that sets up an unstoppable threat.",
            "defensiveMove" to "The only move that holds the position.",
            "zugzwang" to "The opponent would like to pass: every move makes things worse.",
            "xRayAttack" to "A piece attacks through an enemy piece along the same line.",
            "capturingDefender" to "Taking the piece that defends a key square or piece.",
            "enPassant" to "The solution uses the en passant capture.",
            "castling" to "The solution uses castling.",
        )
    }
}
