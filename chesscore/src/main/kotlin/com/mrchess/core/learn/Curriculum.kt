package com.mrchess.core.learn

import com.mrchess.core.rules.Side

/** The two chapter-wise journeys of the Learn tab (Openings has its own catalogue). [id] is persisted. */
enum class LearnTrack(val id: String, val label: String) {
    FUNDAMENTALS("fundamentals", "Fundamentals"),
    ENDGAMES("endgames", "Endgames");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } }
}

enum class Difficulty(val label: String) { BEGINNER("Beginner"), INTERMEDIATE("Intermediate"), ADVANCED("Advanced") }

/**
 * One chapter of a journey: numbered lessons, each either board tasks checked move by move or a
 * position played out against the bot ([Lesson.practice]).
 */
data class Chapter(
    val id: String,
    val track: LearnTrack,
    val title: String,
    val difficulty: Difficulty,
    val summary: String,
    val lessons: List<Lesson>,
) {
    /** Stable progress key of a lesson of this chapter: "chapterId/lessonId". */
    fun key(l: Lesson): String = "$id/${l.id}"
    val keys: List<String> get() = lessons.map(::key)
}

/**
 * The Fundamentals (Beginner → Advanced) and Endgames journeys. Every task position and every
 * accepted move was checked with Stockfish 16: tasks accept the best move (and equally good
 * alternatives), practice positions are wins (or holdable draws) for the player's side.
 * Lesson and chapter ids are persisted as progress keys, so never rename them.
 */
object Curriculum {
    private fun moves(vararg uci: String) = LessonGoal.Moves(uci.toSet())
    private fun basics(id: String): Lesson = ClassicBasics.byId(id) ?: error("No Classic Basics lesson $id")
    private fun practice(id: String, title: String, summary: String, p: PracticePosition) = Lesson(id, title, summary, emptyList(), p)

    val fundamentals: List<Chapter> by lazy {
        listOf(
            Chapter(
                "board-moves", LearnTrack.FUNDAMENTALS, "Board & Piece Movement", Difficulty.BEGINNER, "How every piece moves across the board.",
                listOf(
                basics("rook"),
                basics("bishop"),
                basics("queen"),
                basics("knight"),
                basics("king"),
                basics("pawn"),
                ),
            ),
            Chapter(
                "capture-protect", LearnTrack.FUNDAMENTALS, "Capturing & Protection", Difficulty.BEGINNER, "Win free material and keep your own pieces safe.",
                listOf(
                Lesson(
                    "free-piece", "Take the Free Piece", "A piece nobody defends is a gift. Count attackers and defenders before you capture.",
                    listOf(
                        LessonTask("6k1/5ppp/8/3n4/8/8/8/3RK3 w - - 0 1", "The black knight has no defender. Capture it.", moves("d1d5"),
                        "Free material: nothing can recapture on d5.", "Your rook is on the same file as the knight."),
                    ),
                ),
                Lesson(
                    "biggest-capture", "Capture the Biggest Piece", "When you can take two things, take the more valuable one: queen 9, rook 5, bishop and knight 3, pawn 1.",
                    listOf(
                        LessonTask("6k1/8/8/2n1r3/3P4/8/8/6K1 w - - 0 1", "Your pawn attacks a knight and a rook. Take the right one.", moves("d4e5"),
                        "A rook (5) is worth more than a knight (3).", "Compare the values of the two pieces."),
                    ),
                ),
                Lesson(
                    "save-piece", "Save an Attacked Piece", "When a piece is attacked by something cheaper, move it to a safe square.",
                    listOf(
                        LessonTask("6k1/5ppp/8/3p4/4N3/8/5PPP/6K1 w - - 0 1", "The pawn on d5 attacks your knight. Move the knight to safety.", moves("e4c3", "e4c5", "e4g5", "e4g3", "e4d6", "e4d2"),
                        "The knight is safe and you stay a piece up.", "Pawns attack diagonally forward: c4 and e4 are attacked."),
                    ),
                ),
                ),
            ),
            Chapter(
                "check-mate", LearnTrack.FUNDAMENTALS, "Check, Checkmate & Stalemate", Difficulty.BEGINNER, "Attack the king, finish the game, and avoid the stalemate draw.",
                listOf(
                Lesson(
                    "escape-check", "Getting out of Check", "There are three ways out of check: move the king, block, or capture the checking piece. Pick one that loses nothing.",
                    listOf(
                        LessonTask("4r1k1/8/8/8/8/8/3B4/4K3 w - - 0 1", "Your king is in check. Escape without losing material.", moves("e1d1", "e1f1", "e1f2"),
                        "Safe. Blocking with Be3 would have lost the bishop to Rxe3+.", "Blocking on e3 is not safe here: the bishop would be captured."),
                    ),
                ),
                basics("check"),
                basics("stalemate"),
                ),
            ),
            Chapter(
                "special-rules", LearnTrack.FUNDAMENTALS, "Special Rules", Difficulty.BEGINNER, "Castling, en passant and promotion.",
                listOf(
                basics("castling"),
                Lesson(
                    "castle-through-check", "When You Can't Castle", "You may not castle out of, through or into check.",
                    listOf(
                        LessonTask("4k3/8/8/8/2b5/8/8/R3K2R w KQ - 0 1", "One side is not allowed. Castle on the side that is legal.", moves("e1c1"),
                        "The bishop on c4 attacks f1, so kingside castling would pass through check.", "Look at which squares the black bishop attacks."),
                    ),
                ),
                basics("en-passant"),
                basics("promotion"),
                ),
            ),
            Chapter(
                "mate-patterns", LearnTrack.FUNDAMENTALS, "Basic Checkmating Patterns", Difficulty.BEGINNER, "Back-rank mate, Fool's and Scholar's mate, the ladder and the queen mate.",
                listOf(
                Lesson(
                    "back-rank", "Back-Rank Mate", "A king hiding behind its own pawns can be mated on the back rank.",
                    listOf(
                        LessonTask("3r2k1/5ppp/8/8/8/8/5PPP/3R2K1 w - - 0 1", "Deliver a back-rank checkmate.", LessonGoal.Checkmate,
                        "Checkmate: the king's own pawns block every escape.", "Capture on d8 with check."),
                    ),
                ),
                Lesson(
                    "fools-mate", "Fool's Mate", "The fastest checkmate in chess: White weakened the e1–h4 diagonal with f3 and g4.",
                    listOf(
                        LessonTask("rnbqkbnr/pppp1ppp/8/4p3/6P1/5P2/PPPPP2P/RNBQKBNR b KQkq - 0 2", "Black to move: checkmate in one.", LessonGoal.Checkmate,
                        "Qh4#! Never open the diagonal in front of your own king.", "The queen can reach h4."),
                    ),
                ),
                Lesson(
                    "scholars-defence", "Stopping Scholar's Mate", "Queen and bishop both aim at f7. Defend it before it is too late.",
                    listOf(
                        LessonTask("r1bqkbnr/pppp1ppp/2n5/4p2Q/2B1P3/8/PPPP1PPP/RNB1K1NR b KQkq - 3 3", "White threatens Qxf7#. Stop the mate.", moves("g7g6", "d8e7", "d8f6"),
                        "f7 is safe. g6 even attacks the queen.", "Block the queen's path or defend f7 with your queen."),
                    ),
                ),
                Lesson(
                    "ladder", "The Ladder Mate", "Two rooks take turns: one cuts off a rank, the other checks on the next one.",
                    listOf(
                        LessonTask("6k1/R7/8/8/8/8/8/1R4K1 w - - 0 1", "Finish the ladder: checkmate in one.", LessonGoal.Checkmate,
                        "Checkmate: the rook on a7 covers the 7th rank, the other one checks on the 8th.", "The a7 rook already guards the 7th rank."),
                    ),
                ),
                Lesson(
                    "queen-mate", "Queen and King Mate", "The king guards the queen while the queen gives check.",
                    listOf(
                        LessonTask("k7/8/2K5/8/8/8/8/1Q6 w - - 0 1", "Checkmate with the queen.", LessonGoal.Checkmate,
                        "Checkmate: your king protects the queen on b7.", "Put the queen next to the black king where your king defends it."),
                    ),
                ),
                ),
            ),
            Chapter(
                "tactics", LearnTrack.FUNDAMENTALS, "Tactical Foundations", Difficulty.INTERMEDIATE, "Forks, pins, skewers, discovered and double checks, deflection and removing the defender.",
                listOf(
                Lesson(
                    "fork", "The Fork", "One piece attacks two targets at once. Knights are the best forkers.",
                    listOf(
                        LessonTask("2q3k1/5ppp/8/3N4/8/8/5PPP/6K1 w - - 0 1", "Fork the king and the queen.", moves("d5e7"),
                        "Ne7+ checks the king and attacks the queen. The queen falls next move.", "Find a knight check that also hits c8."),
                    ),
                ),
                Lesson(
                    "pin", "The Pin", "A pinned piece cannot move without exposing something more valuable behind it.",
                    listOf(
                        LessonTask("6k1/6pp/8/3q4/8/1P6/4BPPP/6K1 w - - 0 1", "Pin the black queen to its king.", moves("e2c4"),
                        "Bc4! The queen cannot leave the diagonal, and Qxc4 bxc4 wins it for a bishop.", "Line up the bishop with the queen and the king on g8."),
                    ),
                ),
                Lesson(
                    "skewer", "The Skewer", "Attack a valuable piece; when it moves away, take the piece behind it.",
                    listOf(
                        LessonTask("6q1/8/8/3k4/8/8/7K/1B6 w - - 0 1", "Skewer the king and win the queen.", moves("b1a2"),
                        "Ba2+! The king must step aside and Bxg8 wins the queen.", "King and queen are on the same diagonal."),
                    ),
                ),
                Lesson(
                    "discovered", "Discovered Attack", "Move one piece out of the way and the piece behind it attacks.",
                    listOf(
                        LessonTask("4k3/1q3ppp/8/8/4N3/8/5PPP/4R1K1 w - - 0 1", "Move the knight to uncover a check from your rook, and attack the queen.", moves("e4d6", "e4c5", "e4f6"),
                        "Discovered check! Black has to deal with the king, and the knight takes the queen next.", "The rook on e1 checks as soon as the knight leaves e4."),
                    ),
                ),
                Lesson(
                    "double-check", "Double Check", "Two pieces give check at once. The only answer is to move the king.",
                    listOf(
                        LessonTask("4k3/3p1p2/8/8/4N3/8/5PPP/4R1K1 w - - 0 1", "Give a double check.", moves("e4f6", "e4d6"),
                        "Double check: knight and rook both attack the king, so blocking or capturing is impossible.", "The knight must check the king as it uncovers the rook."),
                    ),
                ),
                Lesson(
                    "deflection", "Deflection", "Lure a defender away from the square it guards.",
                    listOf(
                        LessonTask("3rr1k1/5ppp/8/8/Q7/8/5PPP/4R1K1 w - - 0 1", "The rook on d8 guards e8. Deflect it and mate.", moves("a4e8", "e1e8"),
                        "Whichever piece takes on e8, the other one mates on the back rank.", "Capture on e8 with check."),
                    ),
                ),
                Lesson(
                    "remove-defender", "Removing the Defender", "Capture the piece that holds the position together.",
                    listOf(
                        LessonTask("5rk1/5ppp/5n2/7Q/8/3B4/1B3PPP/6K1 w - - 0 1", "The knight on f6 is the only defender of h7. Remove it.", moves("b2f6"),
                        "Bxf6! Now Qxh7 is mate, and taking the bishop doesn't stop it.", "Your bishop on b2 sees f6."),
                    ),
                ),
                ),
            ),
            Chapter(
                "piece-safety", LearnTrack.FUNDAMENTALS, "Piece Safety & Blunder Checks", Difficulty.INTERMEDIATE, "Before every move: what is attacked, what is defended, what does my opponent threaten?",
                listOf(
                Lesson(
                    "queen-attacked", "Save the Queen", "An early queen gets chased. Find a square where it is safe and still useful.",
                    listOf(
                        LessonTask("r1bqkbnr/pppp1ppp/2n5/8/3QP3/8/PPP2PPP/RNB1KBNR w KQkq - 1 4", "The knight attacks your queen. Retreat to a safe square.", moves("d4a4", "d4e3", "d4c4", "d4d3", "d4d2", "d4d1"),
                        "Safe. Qc3?? would have walked into ...Bb4, pinning and winning the queen.", "Avoid squares the knight or a bishop can hit next move."),
                    ),
                ),
                Lesson(
                    "poisoned-queen", "The Poisoned Queen", "A free queen can be bait. Check every check and capture before grabbing material.",
                    listOf(
                        LessonTask("rn1qkbnr/ppp2p1p/3p2p1/4N3/2B1P1b1/2N5/PPPP1PPP/R1BQK2R b KQkq - 0 5", "White left the queen en prise. Don't take it: find a safe move.", moves("d6e5", "g4e6"),
                        "Right: ...Bxd1?? runs into Bxf7+ Ke7 Nd5#, Legal's mate.", "Count White's checks if you take on d1."),
                    ),
                ),
                ),
            ),
            Chapter(
                "opening-principles", LearnTrack.FUNDAMENTALS, "Opening Principles", Difficulty.INTERMEDIATE, "Centre, development and king safety.",
                listOf(
                Lesson(
                    "centre", "Take the Centre", "Pawns on e4 and d4 control the key central squares.",
                    listOf(
                        LessonTask("rnbqkbnr/pppppppp/8/8/8/8/PPPPPPPP/RNBQKBNR w KQkq - 0 1", "Occupy the centre with a pawn.", moves("e2e4", "d2d4"),
                        "A central pawn frees your pieces and claims space.", "Push the e- or d-pawn two squares."),
                    ),
                ),
                Lesson(
                    "develop", "Develop Your Pieces", "Bring knights and bishops out before moving the same piece twice.",
                    listOf(
                        LessonTask("rnbqkbnr/pppp1ppp/8/4p3/4P3/8/PPPP1PPP/RNBQKBNR w KQkq - 0 2", "Develop a knight towards the centre.", moves("g1f3", "b1c3"),
                        "Knights belong on f3 and c3, eyeing the centre.", "Knights before bishops."),
                    ),
                ),
                Lesson(
                    "castle-early", "Castle Early", "Castling hides the king and brings a rook towards the centre.",
                    listOf(
                        LessonTask("r1bqk2r/pppp1ppp/2n2n2/2b1p3/2B1P3/3P1N2/PPP2PPP/RNBQK2R w KQkq - 1 5", "Make your king safe.", moves("e1g1"),
                        "Castled: the king is safe and the rook is ready for the centre.", "The squares between the king and the h1 rook are empty."),
                    ),
                ),
                ),
            ),
            Chapter(
                "middlegame", LearnTrack.FUNDAMENTALS, "Middlegame Strategy & Calculation", Difficulty.ADVANCED, "Plans, pressure and converting an advantage.",
                listOf(
                practice("convert", "Convert an Extra Piece", "Up material? Develop, castle, then trade pieces: every trade makes your extra piece count more.",
                    PracticePosition("middlegame/convert", "Convert an Extra Piece", "You are a knight up. Win the game against the bot.", "r1bqk2r/pppp1ppp/2n5/2b1p3/2B1P3/5N2/PPPP1PPP/RNBQK2R w KQkq - 0 1", Side.WHITE,
                        "Develop, castle and trade pieces.", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "combinations", LearnTrack.FUNDAMENTALS, "Advanced Tactics & Combinations", Difficulty.ADVANCED, "Sacrifices that lead to mate or decisive material.",
                listOf(
                Lesson(
                    "smothered", "Smothered Mate", "A knight mates a king that is boxed in by its own pieces.",
                    listOf(
                        LessonTask("6rk/6pp/8/6N1/8/8/8/6K1 w - - 0 1", "Checkmate with the knight.", LessonGoal.Checkmate,
                        "Nf7#: the king's own rook and pawns smother it.", "The knight jumps next to the king."),
                    ),
                ),
                Lesson(
                    "arabian", "Arabian Mate", "Rook and knight cooperate against a king in the corner.",
                    listOf(
                        LessonTask("7k/1R6/5N2/8/8/8/8/6K1 w - - 0 1", "Checkmate in one.", LessonGoal.Checkmate,
                        "Rh7#: the knight guards the rook and covers g8.", "Slide the rook along the 7th rank next to the king."),
                    ),
                ),
                Lesson(
                    "greek-gift", "The Greek Gift", "Bxh7+ rips open the castled king, followed by Ng5+ and Qh5.",
                    listOf(
                        LessonTask("rnbq1rk1/pppn1ppp/4p3/3pP3/1b1P4/2NB1N2/PPP2PPP/R1BQK2R w KQ - 0 7", "Sacrifice to break open the king.", moves("d3h7"),
                        "Bxh7+! Kxh7 Ng5+ and Qh5 gives a crushing attack.", "The h7 pawn is defended only by the king."),
                    ),
                ),
                ),
            ),
        )
    }

    val endgames: List<Chapter> by lazy {
        listOf(
            Chapter(
                "basic-mates", LearnTrack.ENDGAMES, "Basic Checkmates", Difficulty.BEGINNER, "K+Q, K+R, two rooks, two bishops and bishop + knight against a lone king.",
                listOf(
                Lesson(
                    "kq-k", "K+Q vs K", "Shrink the king's box with the queen a knight's move away, then bring your king. Beware of stalemate.",
                    listOf(
                        LessonTask("k7/8/2K5/8/8/8/8/1Q6 w - - 0 1", "Finish it: checkmate in one.", LessonGoal.Checkmate,
                        "Checkmate.", "Your king defends b7."),
                    ),
                ),
                practice("kq-k-play", "K+Q vs K: Play It Out", "Shrink the king's box with the queen a knight's move away, then bring your king. Beware of stalemate.",
                    PracticePosition("basic-mates/kq-k-play", "K+Q vs K: Play It Out", "Checkmate the lone king.", "8/8/8/4k3/8/8/8/3QK3 w - - 0 1", Side.WHITE,
                        "Queen a knight's move from the king, then walk your king up.", PracticeTarget.WIN)),
                Lesson(
                    "kr-k", "K+R vs K", "Cut the king off with the rook and use the opposition to push it to the edge.",
                    listOf(
                        LessonTask("4k3/8/4K3/8/8/8/8/7R w - - 0 1", "Checkmate in one.", LessonGoal.Checkmate,
                        "Checkmate on the back rank.", "Kings face each other: check on the 8th rank."),
                    ),
                ),
                practice("kr-k-play", "K+R vs K: Play It Out", "Cut the king off with the rook and use the opposition to push it to the edge.",
                    PracticePosition("basic-mates/kr-k-play", "K+R vs K: Play It Out", "Checkmate with king and rook.", "8/8/8/4k3/8/8/8/R3K3 w - - 0 1", Side.WHITE,
                        "Cut the king off, then take the opposition.", PracticeTarget.WIN)),
                practice("k2r-k", "K+2R vs K", "The ladder: the rooks take turns on neighbouring ranks. Your king can stay home.",
                    PracticePosition("basic-mates/k2r-k", "K+2R vs K", "Checkmate with two rooks.", "8/8/8/4k3/8/8/8/R3K2R w - - 0 1", Side.WHITE,
                        "Keep the rooks far from the enemy king.", PracticeTarget.WIN)),
                practice("k2b-k", "K+2B vs K", "Bishops side by side make a wall the king cannot cross; drive it into a corner.",
                    PracticePosition("basic-mates/k2b-k", "K+2B vs K", "Checkmate with two bishops.", "8/8/3k4/8/8/8/8/2B1KB2 w - - 0 1", Side.WHITE,
                        "Bishops next to each other on adjacent diagonals form a barrier.", PracticeTarget.WIN)),
                practice("kbn-k", "K+B+N vs K", "The hardest basic mate: drive the king to a corner of your bishop's colour (the W manoeuvre).",
                    PracticePosition("basic-mates/kbn-k", "K+B+N vs K", "Checkmate with bishop and knight.", "8/8/3k4/8/8/8/8/1N2KB2 w - - 0 1", Side.WHITE,
                        "Mate only happens in a corner your bishop controls (h1 or a8 for a light bishop).", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "pawn-endgames", LearnTrack.ENDGAMES, "Pawn Endgames", Difficulty.INTERMEDIATE, "Opposition, key squares, the square of the pawn, breakthroughs and pawn races.",
                listOf(
                practice("opposition", "The Opposition", "Kings facing each other with one square between: the side NOT to move holds the opposition.",
                    PracticePosition("pawn-endgames/opposition", "The Opposition", "Promote the pawn.", "3k4/8/3K4/3P4/8/8/8/8 w - - 0 1", Side.WHITE,
                        "With the king on the 6th rank in front of the pawn you always win: keep the opposition.", PracticeTarget.WIN)),
                practice("key-squares", "Key Squares", "Reach a key square in front of the pawn and the pawn promotes, whatever the defender does.",
                    PracticePosition("pawn-endgames/key-squares", "Key Squares", "Win by reaching a key square.", "8/8/3k4/8/8/3K4/3P4/8 w - - 0 1", Side.WHITE,
                        "Lead with the king, not the pawn. Key squares are two ranks in front of the pawn.", PracticeTarget.WIN)),
                practice("square", "The Square of the Pawn", "Draw a square from the pawn to its promotion rank. If the king can step into it, it catches the pawn.",
                    PracticePosition("pawn-endgames/square", "The Square of the Pawn", "Catch the passed pawn.", "7k/8/8/p7/8/8/8/5K2 w - - 0 1", Side.WHITE,
                        "Head for the square of the pawn at once: Ke2 or Ke1 first.", PracticeTarget.DRAW, holdMoves = 12)),
                Lesson(
                    "breakthrough", "Pawn Breakthrough", "Three pawns against three: a sacrifice breaks through and one pawn queens.",
                    listOf(
                        LessonTask("8/ppp5/8/PPP5/8/8/7k/5K2 w - - 0 1", "Find the breakthrough.", moves("b5b6"),
                        "b6! axb6 c6! or cxb6 a6!, and a pawn promotes.", "Sacrifice the middle pawn first."),
                    ),
                ),
                practice("outside-passer", "Outside Passed Pawn", "A passed pawn far from the other pawns decoys the enemy king.",
                    PracticePosition("pawn-endgames/outside-passer", "Outside Passed Pawn", "Use the outside passed pawn to win.", "8/5kpp/8/8/P7/8/5KPP/8 w - - 0 1", Side.WHITE,
                        "Push the a-pawn; when the king chases it, your king eats the kingside.", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "rook-endgames", LearnTrack.ENDGAMES, "Rook Endgames", Difficulty.ADVANCED, "Lucena, Philidor, cutting off the king, the active rook and the Tarrasch rule.",
                listOf(
                practice("lucena", "Lucena Position (Building a Bridge)", "The rook comes to the 4th rank to shield the king from checks.",
                    PracticePosition("rook-endgames/lucena", "Lucena Position (Building a Bridge)", "Win by building a bridge.", "1K1k4/1P6/8/8/8/8/r7/2R5 w - - 0 1", Side.WHITE,
                        "Rook to the 4th rank, walk the king out, block checks with the rook.", PracticeTarget.WIN)),
                practice("philidor", "Philidor Position", "Defend with the rook on the 3rd rank; once the pawn advances, check from behind.",
                    PracticePosition("rook-endgames/philidor", "Philidor Position", "Hold the draw with Black.", "4k3/8/8/4PK2/8/8/r7/1R6 b - - 0 1", Side.BLACK,
                        "Rook to the 6th rank (Ra6) until the pawn steps forward, then check from behind.", PracticeTarget.DRAW, holdMoves = 20)),
                practice("cut-off", "Cutting off the King", "A rook on a file between the kings keeps the defender away from the pawn.",
                    PracticePosition("rook-endgames/cut-off", "Cutting off the King", "Cut off the king and promote.", "8/8/8/8/2k5/8/4PK2/R7 w - - 0 1", Side.WHITE,
                        "Rd1 or Rc1: keep the king away from the e-pawn.", PracticeTarget.WIN)),
                practice("tarrasch", "Rook Behind the Passed Pawn", "Tarrasch's rule: rooks belong behind passed pawns, yours or your opponent's.",
                    PracticePosition("rook-endgames/tarrasch", "Rook Behind the Passed Pawn", "Win with the rook behind the a-pawn.", "8/5kpp/8/P7/8/8/5KPP/R7 w - - 0 1", Side.WHITE,
                        "The rook pushes the pawn from behind; the enemy rook gets stuck in front of it.", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "minor-pieces", LearnTrack.ENDGAMES, "Minor Piece Endgames", Difficulty.INTERMEDIATE, "Bishops, knights and the wrong rook pawn.",
                listOf(
                practice("wrong-rook-pawn", "Wrong-Coloured Rook Pawn", "A rook pawn with a bishop that does not control the promotion square is a draw if the king reaches the corner.",
                    PracticePosition("minor-pieces/wrong-rook-pawn", "Wrong-Coloured Rook Pawn", "Hold the draw: reach the corner.", "8/8/8/1k6/8/P7/8/K1B5 b - - 0 1", Side.BLACK,
                        "Run to a8. The dark-squared bishop can never drive you out of the light corner.", PracticeTarget.DRAW, holdMoves = 20)),
                practice("bishop-vs-knight", "Bishop vs Knight", "With pawns on both wings the long-range bishop beats the knight.",
                    PracticePosition("minor-pieces/bishop-vs-knight", "Bishop vs Knight", "Win with the bishop against the knight.", "8/5kpp/8/8/P7/5B2/n4PPP/6K1 w - - 0 1", Side.WHITE,
                        "The bishop stops the knight from catching your a-pawn and covers both wings at once.", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "queen-endgames", LearnTrack.ENDGAMES, "Queen Endgames", Difficulty.ADVANCED, "Perpetual check, queen against a far-advanced pawn and queen against rook.",
                listOf(
                practice("q-vs-pawn", "Queen vs Advanced Pawn", "Force the king in front of its pawn with checks, then bring your king one step closer.",
                    PracticePosition("queen-endgames/q-vs-pawn", "Queen vs Advanced Pawn", "Stop the b-pawn and win.", "Q7/8/8/8/8/8/1pk5/7K w - - 0 1", Side.WHITE,
                        "Check, check, pin: when the king blocks its pawn on b1, step your king closer.", PracticeTarget.WIN)),
                practice("q-vs-r", "Queen vs Rook", "The queen wins, but slowly: drive the king to the edge and watch for rook forks.",
                    PracticePosition("queen-endgames/q-vs-r", "Queen vs Rook", "Beat the rook.", "8/8/8/3k4/8/8/2r5/Q3K3 w - - 0 1", Side.WHITE,
                        "Keep king and queen together and avoid squares where the rook can fork or skewer.", PracticeTarget.WIN)),
                ),
            ),
            Chapter(
                "advanced-endgames", LearnTrack.ENDGAMES, "Advanced Endgame Technique", Difficulty.ADVANCED, "Zugzwang, fortresses and practical conversion.",
                listOf(
                practice("zugzwang", "Zugzwang", "Sometimes the side to move loses only because it has to move.",
                    PracticePosition("advanced-endgames/zugzwang", "Zugzwang", "Win as Black: put White in zugzwang.", "8/8/8/8/8/2k5/2p5/2K5 b - - 0 1", Side.BLACK,
                        "Kd3! White's king must leave c1 and the pawn promotes.", PracticeTarget.WIN)),
                practice("fortress", "Fortress: Rook against Queen", "A rook guarded by its pawn next to the king builds a wall the queen cannot break.",
                    PracticePosition("advanced-endgames/fortress", "Fortress: Rook against Queen", "Hold the draw a queen down for a rook.", "6k1/5p2/4r3/8/3K4/8/8/7Q b - - 0 1", Side.BLACK,
                        "Give the check on d6 first, then keep the rook on squares the f7 pawn guards (e6 and g6) and the king beside the pawn.", PracticeTarget.DRAW, holdMoves = 20)),
                practice("conversion", "Practical Conversion", "An extra exchange wins by trading down and creating a passed pawn.",
                    PracticePosition("advanced-endgames/conversion", "Practical Conversion", "Convert the extra exchange.", "6k1/5ppp/8/8/8/5b2/5PPP/3R2K1 w - - 0 1", Side.WHITE,
                        "Activate the rook, bring the king up, and trade the bishop if you can.", PracticeTarget.WIN)),
                ),
            ),
        )
    }

    /** Fundamentals in journey order: board basics → piece mechanics → tactics → checkmates → openings → strategy. */
    private val journeyOrder = listOf(
        "board-moves" to "Board basics", "special-rules" to "Piece mechanics", "capture-protect" to "Piece mechanics",
        "check-mate" to "Piece mechanics", "piece-safety" to "Tactics", "tactics" to "Tactics", "combinations" to "Tactics",
        "mate-patterns" to "Checkmate patterns", "opening-principles" to "Opening principles", "middlegame" to "Strategy",
        "basic-mates" to "Basic checkmates", "pawn-endgames" to "Pawn endings", "rook-endgames" to "Rook endings",
        "minor-pieces" to "Minor-piece endings", "queen-endgames" to "Queen endings", "advanced-endgames" to "Advanced",
    )

    /** The stage of the journey a chapter belongs to ("Tactics", "Rook endings"). */
    fun stage(c: Chapter): String = journeyOrder.firstOrNull { it.first == c.id }?.second ?: c.difficulty.label

    private val fundamentalsJourney by lazy { fundamentals.sortedBy { c -> journeyOrder.indexOfFirst { it.first == c.id } } }

    fun chapters(track: LearnTrack): List<Chapter> = if (track == LearnTrack.FUNDAMENTALS) fundamentalsJourney else endgames

    val all: List<Chapter> get() = fundamentals + endgames

    fun chapter(id: String): Chapter? = all.firstOrNull { it.id == id }

    /** The lesson behind a progress key ("chapterId/lessonId"). */
    fun lesson(key: String): Pair<Chapter, Lesson>? {
        val c = chapter(key.substringBefore('/')) ?: return null
        return c.lessons.firstOrNull { c.key(it) == key }?.let { c to it }
    }
}
