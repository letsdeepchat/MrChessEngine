package com.mrchess.core.learn

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position

/** What a lesson task asks for. */
sealed interface LessonGoal {
    /** Any of these moves (UCI; a bare "a7a8" accepts every promotion piece). */
    data class Moves(val uci: Set<String>) : LessonGoal
    /** Any move that gives checkmate. */
    data object Checkmate : LessonGoal

    fun accepts(before: Position, m: Move): Boolean {
        if (!before.isLegal(m)) return false
        return when (this) {
            is Moves -> m.uci in uci || m.uci.take(4) in uci
            Checkmate -> before.play(m).isCheckmate
        }
    }
}

/** One board in a lesson: the position, what to do, and what the player learns once it is done. */
data class LessonTask(val fen: String, val prompt: String, val goal: LessonGoal, val success: String, val hint: String)

/**
 * A lesson: board [tasks] checked move by move, or (when [practice] is set) a position played out
 * against the bot until its goal is reached.
 */
data class Lesson(
    val id: String,
    val title: String,
    val summary: String,
    val tasks: List<LessonTask>,
    val practice: PracticePosition? = null,
)

/** Classic Basics: how every piece moves, the special moves, and the first checkmates. */
object ClassicBasics {
    private fun moves(vararg uci: String) = LessonGoal.Moves(uci.toSet())

    val lessons: List<Lesson> = listOf(
        Lesson(
            "rook", "The Rook", "Rooks move any number of squares along a rank or a file.",
            listOf(
                LessonTask("7k/8/n7/8/8/8/8/R6K w - - 0 1", "Capture the knight with your rook.", moves("a1a6"),
                    "The rook slid straight up the a-file. Nothing may stand in its way.", "The knight is on the same file as your rook."),
                LessonTask("7k/8/8/8/8/8/8/R4b1K w - - 0 1", "Capture the bishop along the first rank.", moves("a1f1"),
                    "Rooks are just as strong sideways as they are forwards.", "Look along the bottom rank."),
            ),
        ),
        Lesson(
            "bishop", "The Bishop", "Bishops move diagonally and always stay on squares of one colour.",
            listOf(
                LessonTask("7k/8/8/5p2/8/8/8/1B5K w - - 0 1", "Capture the pawn with your bishop.", moves("b1f5"),
                    "The bishop travelled the long diagonal b1–f5.", "Follow the diagonal up and to the right."),
            ),
        ),
        Lesson(
            "queen", "The Queen", "The queen combines the rook and the bishop: straight lines and diagonals.",
            listOf(
                LessonTask("7k/8/8/8/3r4/8/8/3Q3K w - - 0 1", "Capture the rook with your queen.", moves("d1d4"),
                    "A straight-line capture, like a rook.", "The rook is on the d-file."),
                LessonTask("7k/8/8/8/8/8/8/3Q2nK w - - 0 1", "Now win the knight.", moves("d1g1"),
                    "Sideways along the rank. The queen is the most powerful piece.", "Look along the first rank."),
            ),
        ),
        Lesson(
            "knight", "The Knight", "Knights jump in an L: two squares one way, one square to the side. They leap over pieces.",
            listOf(
                LessonTask("7k/8/8/8/4p3/8/3N4/7K w - - 0 1", "Capture the pawn with your knight.", moves("d2e4"),
                    "Two squares up and one to the right: an L-shaped jump.", "Count two up, one across."),
                LessonTask("7k/8/8/8/2PPP3/2PNP3/2PPP3/7K w - - 0 1", "Jump out of the pawn ring.", moves("d3b2", "d3b4", "d3c1", "d3c5", "d3e1", "d3e5", "d3f2", "d3f4"),
                    "Only the knight can jump over other pieces.", "The knight ignores the pawns around it."),
            ),
        ),
        Lesson(
            "king", "The King", "The king moves one square in any direction and may never move into check.",
            listOf(
                LessonTask("7k/8/8/8/8/8/4p3/4K3 w - - 0 1", "Capture the pawn with your king.", moves("e1e2"),
                    "One step forward. The pawn had no defender, so the capture is safe.", "The pawn is right in front of your king."),
            ),
        ),
        Lesson(
            "pawn", "The Pawn", "Pawns move straight forward (two squares on their first move) but capture diagonally.",
            listOf(
                LessonTask("7k/8/8/8/8/8/4P3/7K w - - 0 1", "Advance the pawn two squares.", moves("e2e4"),
                    "From its starting square a pawn may move one or two squares.", "Pawns on their first move may jump two squares forward."),
                LessonTask("7k/8/8/8/3p4/4P3/8/7K w - - 0 1", "Capture the black pawn.", moves("e3d4"),
                    "Pawns capture one square diagonally forward.", "Capture diagonally, not straight ahead."),
            ),
        ),
        Lesson(
            "castling", "Castling", "Once per game the king moves two squares towards a rook, and the rook jumps over it.",
            listOf(
                LessonTask("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1", "Castle kingside: move your king two squares to the right.", moves("e1g1"),
                    "The king is tucked away on g1 and the rook comes to f1.", "Tap the king, then g1."),
                LessonTask("r3k2r/pppppppp/8/8/8/8/PPPPPPPP/R3K2R w KQkq - 0 1", "Now castle queenside.", moves("e1c1"),
                    "Queenside castling: king to c1, rook to d1.", "Tap the king, then c1."),
            ),
        ),
        Lesson(
            "en-passant", "En Passant", "A pawn that jumps two squares past an enemy pawn can be captured as if it had moved one.",
            listOf(
                LessonTask("7k/8/8/3pP3/8/8/8/7K w - d6 0 1", "Black just played d7–d5. Capture it en passant.", moves("e5d6"),
                    "Your pawn captured on d6 and the d5 pawn left the board. This is only allowed right after the double step.", "Move your pawn diagonally behind the black pawn."),
            ),
        ),
        Lesson(
            "promotion", "Promotion", "A pawn that reaches the last rank becomes a queen, rook, bishop or knight.",
            listOf(
                LessonTask("7k/P7/8/8/8/8/8/7K w - - 0 1", "Promote your pawn.", moves("a7a8"),
                    "Usually you choose a queen, the strongest piece.", "Push the pawn to the eighth rank."),
            ),
        ),
        Lesson(
            "check", "Check and Checkmate", "Attacking the king is check. If the king cannot escape, it is checkmate and the game is over.",
            listOf(
                LessonTask("6k1/5ppp/8/8/8/8/8/R5K1 w - - 0 1", "Deliver a back-rank checkmate.", LessonGoal.Checkmate,
                    "Checkmate! The king is boxed in by its own pawns.", "The black king has no escape squares on the 7th rank."),
                LessonTask("k7/8/1K6/8/8/8/7Q/8 w - - 0 1", "Checkmate with the queen (careful not to stalemate).", LessonGoal.Checkmate,
                    "Checkmate! Your king guards the escape squares and the queen gives the check.", "Use the h-file to reach the 8th rank."),
            ),
        ),
        Lesson(
            "stalemate", "Stalemate", "If the side to move has no legal move but is not in check, the game is a draw.",
            listOf(
                LessonTask("7k/8/6K1/8/8/8/8/5Q2 w - - 0 1", "Give checkmate, not stalemate.", LessonGoal.Checkmate,
                    "Well done. Qf7?? would have left Black with no legal move and no check: a stalemate draw.", "Check the king along the 8th rank."),
            ),
        ),
    )

    fun byId(id: String): Lesson? = lessons.firstOrNull { it.id == id }
}
