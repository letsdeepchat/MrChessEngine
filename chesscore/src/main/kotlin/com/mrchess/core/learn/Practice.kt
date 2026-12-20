package com.mrchess.core.learn

import com.mrchess.core.rules.Side

/** What a practice game against the bot has to achieve. */
enum class PracticeTarget { WIN, DRAW }

/**
 * A position to play out against the bot, with a clear goal: checkmate the bot ([PracticeTarget.WIN])
 * or hold it ([PracticeTarget.DRAW]: a drawn result, or [holdMoves] of your own moves without losing).
 */
data class PracticePosition(
    val id: String, val title: String, val goal: String, val fen: String, val side: Side, val tip: String,
    val target: PracticeTarget = PracticeTarget.WIN,
    val holdMoves: Int = 0,
)

/** Practice: classic endings and conversions to play out against the engine. */
object PracticeSet {
    val positions: List<PracticePosition> = listOf(
        PracticePosition("kq-k", "Queen mate", "Checkmate the lone king with king and queen.", "8/8/8/4k3/8/8/8/3QK3 w - - 0 1", Side.WHITE,
            "Use the queen to shrink the king's box a knight's move away, then bring your own king up. Watch out for stalemate."),
        PracticePosition("kr-k", "Rook mate", "Checkmate the lone king with king and rook.", "8/8/8/4k3/8/8/8/R3K3 w - - 0 1", Side.WHITE,
            "Cut the king off along a rank or file, then use opposition with your king to push it to the edge."),
        PracticePosition("krr-k", "Two-rook ladder", "Checkmate with two rooks; your king can stay at home.", "8/8/8/4k3/8/8/8/R3K2R w - - 0 1", Side.WHITE,
            "The rooks take turns checking on neighbouring ranks, walking the king to the edge like a ladder."),
        PracticePosition("kp-k", "King and pawn", "Promote the pawn and win.", "3k4/8/3K4/3P4/8/8/8/8 w - - 0 1", Side.WHITE,
            "With your king on the sixth rank in front of the pawn the win is guaranteed: keep the opposition."),
        PracticePosition("lucena", "Lucena position", "Win the rook endgame by building a bridge.", "1K1k4/1P6/8/8/8/8/r7/2R5 w - - 0 1", Side.WHITE,
            "Cut the black king off, bring your rook to the 4th rank, then walk your king out and block checks with the rook."),
        PracticePosition("extra-piece", "Convert an extra piece", "You are a knight up. Win the game.", "r1bqk2r/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 1", Side.WHITE,
            "Develop, castle and trade pieces. Every trade makes your extra knight count for more."),
    )

    fun byId(id: String): PracticePosition? = positions.firstOrNull { it.id == id }
}

/** Decides when a practice game against the bot has reached its goal. */
object PracticeJudge {
    enum class Verdict { ACHIEVED, FAILED, PLAYING }

    fun judge(p: PracticePosition, t: com.mrchess.core.rules.GameTimeline): Verdict {
        val result = t.result
        val won = (result == com.mrchess.core.rules.GameResult.WHITE_WINS && p.side == Side.WHITE) ||
            (result == com.mrchess.core.rules.GameResult.BLACK_WINS && p.side == Side.BLACK)
        val lost = (result == com.mrchess.core.rules.GameResult.WHITE_WINS && p.side == Side.BLACK) ||
            (result == com.mrchess.core.rules.GameResult.BLACK_WINS && p.side == Side.WHITE)
        return when (p.target) {
            PracticeTarget.WIN -> when {
                won -> Verdict.ACHIEVED
                result != com.mrchess.core.rules.GameResult.ONGOING -> Verdict.FAILED
                else -> Verdict.PLAYING
            }
            PracticeTarget.DRAW -> when {
                lost -> Verdict.FAILED
                won || result == com.mrchess.core.rules.GameResult.DRAW -> Verdict.ACHIEVED
                p.holdMoves > 0 && t.nodes.count { it.mover == p.side } >= p.holdMoves -> Verdict.ACHIEVED
                else -> Verdict.PLAYING
            }
        }
    }
}
