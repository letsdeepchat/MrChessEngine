package com.mrchess.core.profile

import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleRecord
import com.mrchess.core.puzzle.PuzzleStatus
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.Side

/** Where a saved game came from, for the profile's mode filter. [id] is persisted. */
enum class GameCategory(val id: String, val label: String) {
    BOT("bot", "Play Bot"),
    TWO_PLAYER("two_player", "Two Player"),
    BULLET("bullet", "Bullet"),
    BLITZ("blitz", "Blitz"),
    RAPID("rapid", "Rapid"),
    CLASSICAL("classical", "Classical"),
    ANALYSIS("analysis", "Import / Review");

    val online: Boolean get() = this == BULLET || this == BLITZ || this == RAPID || this == CLASSICAL

    companion object {
        fun byId(id: String?) = entries.firstOrNull { it.id == id }

        /**
         * Category of a saved game from its session mode ("PLAY_AI", "TWO_PLAYER", "ONLINE", …) and,
         * for online games, the PGN "Event" tag ("Online 3 min (Blitz)").
         */
        fun of(mode: String, event: String?): GameCategory = when (mode) {
            "PLAY_AI" -> BOT
            "TWO_PLAYER" -> TWO_PLAYER
            "ONLINE" -> when {
                event == null -> BLITZ
                event.contains("Bullet", true) -> BULLET
                event.contains("Rapid", true) -> RAPID
                event.contains("Classical", true) -> CLASSICAL
                else -> BLITZ
            }
            else -> ANALYSIS
        }
    }
}

enum class TimeRange(val label: String, val days: Int?) {
    D7("7d", 7), D30("30d", 30), D90("90d", 90), Y1("1y", 365), ALL("All Time", null);

    fun since(now: Long): Long = days?.let { now - it * DAY_MS } ?: Long.MIN_VALUE

    companion object { const val DAY_MS = 86_400_000L }
}

enum class ModeFilter(val label: String, val categories: Set<GameCategory>?) {
    ALL("All", null),
    CLASSICAL("Classical", setOf(GameCategory.CLASSICAL)),
    RAPID("Rapid", setOf(GameCategory.RAPID)),
    BLITZ("Blitz", setOf(GameCategory.BLITZ)),
    BULLET("Bullet", setOf(GameCategory.BULLET)),
    BOT("Bot", setOf(GameCategory.BOT)),
    TWO_PLAYER("2P", setOf(GameCategory.TWO_PLAYER)),
    PUZZLES("Puzzles", emptySet());

    fun accepts(c: GameCategory): Boolean = categories?.contains(c) ?: (c != GameCategory.ANALYSIS)
}

enum class Outcome(val label: String) { WIN("Win"), LOSS("Loss"), DRAW("Draw") }

/**
 * One saved game as the profile sees it. [userSide] is the side the player had ("You", Player 1 in
 * Two Player, or the player's own @username online); null for games of others (imports).
 */
data class GameStat(
    val id: String,
    val timestamp: Long,
    val category: GameCategory,
    val userSide: Side?,
    /** "1-0", "0-1", "1/2-1/2" or "*". */
    val result: String,
    val opponent: String,
    val opponentRating: Int? = null,
    /** The player's rating after the game, when it is a rated mode. */
    val userRating: Int? = null,
    val eco: String? = null,
    val openingName: String? = null,
    val whiteAccuracy: Double? = null,
    val blackAccuracy: Double? = null,
    /** Classification per ply (null: not analysed). Ply 0 is the first move of the game. */
    val qualities: List<MoveQuality?> = emptyList(),
    /** True when the first move of the game was White's (false for imported positions with Black to move). */
    val whiteMovesFirst: Boolean = true,
    /** Stored move points without the prediction bonus; null = derive them from [qualities]. */
    val whitePoints: Int? = null,
    val blackPoints: Int? = null,
    val whiteBonus: Int = 0,
    val blackBonus: Int = 0,
    val whiteGuesses: Int = 0,
    val whiteCorrect: Int = 0,
    val blackGuesses: Int = 0,
    val blackCorrect: Int = 0,
    /** The player's phase / skill accuracies from Engine Review ("opening", "middlegame", "endgame", "tactics", "strategy"). */
    val skills: Map<String, Double> = emptyMap(),
) {
    fun moverAt(ply: Int): Side = if ((ply % 2 == 0) == whiteMovesFirst) Side.WHITE else Side.BLACK

    val outcome: Outcome? get() {
        val me = userSide ?: return null
        return when (result) {
            "1/2-1/2" -> Outcome.DRAW
            "1-0" -> if (me == Side.WHITE) Outcome.WIN else Outcome.LOSS
            "0-1" -> if (me == Side.BLACK) Outcome.WIN else Outcome.LOSS
            else -> null
        }
    }

    fun accuracy(side: Side) = if (side == Side.WHITE) whiteAccuracy else blackAccuracy
    val userAccuracy: Double? get() = userSide?.let(::accuracy)

    /** Classified moves of [side]: ply index → quality. */
    fun movesOf(side: Side): List<Pair<Int, MoveQuality>> =
        qualities.mapIndexedNotNull { i, q -> if (q != null && moverAt(i) == side) i to q else null }

    fun pointsOf(side: Side): Int =
        (if (side == Side.WHITE) whitePoints else blackPoints) ?: movesOf(side).sumOf { MovePoints.of(it.second) }

    fun bonusOf(side: Side) = if (side == Side.WHITE) whiteBonus else blackBonus
    /** Move points plus prediction bonus, or null when none of [side]'s moves was classified. */
    fun totalOf(side: Side): Int? = if (movesOf(side).isEmpty()) null else pointsOf(side) + bonusOf(side)
    fun guessesOf(side: Side) = if (side == Side.WHITE) whiteGuesses else blackGuesses
    fun correctOf(side: Side) = if (side == Side.WHITE) whiteCorrect else blackCorrect

    /** Counts of the player's move classes (both sides' in Two Player, where both are the player's). */
    fun userCounts(): Map<MoveQuality, Int> = userMoves().groupingBy { it.second }.eachCount()

    /** The player's own moves: one side, or both sides in a Two Player game. */
    fun userMoves(): List<Pair<Int, MoveQuality>> = when {
        category == GameCategory.TWO_PLAYER -> qualities.mapIndexedNotNull { i, q -> q?.let { i to it } }
        userSide != null -> movesOf(userSide)
        else -> emptyList()
    }

    /** "1 Brilliant", "2 Mistakes" style badges for the history list. */
    fun badges(): List<String> {
        val c = userCounts()
        fun n(q: MoveQuality, one: String, many: String) = c[q]?.takeIf { it > 0 }?.let { "$it ${if (it == 1) one else many}" }
        return listOfNotNull(
            n(MoveQuality.BRILLIANT, "Brilliant", "Brilliants"), n(MoveQuality.GREAT, "Great", "Greats"),
            n(MoveQuality.BLUNDER, "Blunder", "Blunders"), n(MoveQuality.MISTAKE, "Mistake", "Mistakes"),
        )
    }
}

/** A move to jump to from the classification filter. */
data class MoveRef(val gameId: String, val ply: Int)

data class SkillScore(val label: String, val score: Double?, val detail: String)

data class PuzzleSummary(
    val attempts: Int = 0,
    val solved: Int = 0,
    val failed: Int = 0,
    val accuracy: Double? = null,
    val rating: Int = 1500,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val averageTimeMs: Long? = null,
    /** Puzzle rating after each attempt in range, oldest first. */
    val trend: List<Int> = emptyList(),
    val recent: List<PuzzleRecord> = emptyList(),
)

/** Everything the profile's stats section shows for one time range and mode. */
data class ProfileReport(
    val games: List<GameStat> = emptyList(),
    val wins: Int = 0,
    val losses: Int = 0,
    val draws: Int = 0,
    val currentWinStreak: Int = 0,
    val bestWinStreak: Int = 0,
    /** Highest-rated opponent beaten (online) or strongest bot beaten. */
    val bestWin: GameStat? = null,
    val averageAccuracy: Double? = null,
    /** Average accuracy of the player's games as White (both sides' White moves in Two Player). */
    val averageWhiteAccuracy: Double? = null,
    /** Average accuracy of the player's games as Black (both sides' Black moves in Two Player). */
    val averageBlackAccuracy: Double? = null,
    /** Average points per analysed game (bonus included); both sides' mean in Two Player. */
    val averageMovePoints: Double? = null,
    /** Correct pre-move predictions out of all made, 0..100. */
    val predictionAccuracy: Double? = null,
    val predictionBonus: Int = 0,
    val classCounts: Map<MoveQuality, Int> = emptyMap(),
    val classMoves: Map<MoveQuality, List<MoveRef>> = emptyMap(),
    /** Rating (online / puzzles) or accuracy (bot, two player) per game, oldest first. */
    val trend: List<Double> = emptyList(),
    val trendLabel: String = "Accuracy",
    val rating: Int? = null,
    val skills: List<SkillScore> = emptyList(),
    val puzzles: PuzzleSummary = PuzzleSummary(),
) {
    val played: Int get() = games.size
    val decided: Int get() = wins + losses + draws
    fun pct(n: Int): Double = if (decided == 0) 0.0 else n * 100.0 / decided
}

/**
 * Pure aggregation behind the profile: filters by time range and mode, and derives win/loss
 * stats, streaks, move classes (with the moves to jump to), points, predictions, White / Black accuracy and the skill
 * categories. Runs off the main thread in the app.
 */
object ProfileAnalytics {
    /** Rough per-move quality score for the skill cards when Engine Review data is missing. */
    private fun qualityScore(q: MoveQuality): Double = when (q) {
        MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.BEST, MoveQuality.BOOK, MoveQuality.FORCED -> 100.0
        MoveQuality.EXCELLENT -> 90.0
        MoveQuality.GOOD -> 75.0
        MoveQuality.INACCURACY -> 50.0
        MoveQuality.MISTAKE -> 30.0
        MoveQuality.MISS -> 25.0
        MoveQuality.BLUNDER -> 10.0
    }

    private val TACTICAL = setOf(MoveQuality.BRILLIANT, MoveQuality.GREAT, MoveQuality.MISS, MoveQuality.BLUNDER)
    private val TACTICAL_CHAPTERS = setOf("tactics", "combinations", "piece-safety", "mate-patterns")

    fun filter(games: List<GameStat>, range: TimeRange, mode: ModeFilter, now: Long): List<GameStat> {
        val since = range.since(now)
        return games.filter { it.timestamp >= since && mode.accepts(it.category) }.sortedByDescending { it.timestamp }
    }

    fun report(
        all: List<GameStat>,
        range: TimeRange,
        mode: ModeFilter,
        now: Long,
        puzzles: PuzzleHistory = PuzzleHistory(),
        learn: LearnProgress = LearnProgress(),
        onlineRating: Int? = null,
    ): ProfileReport {
        val puzzleSummary = puzzleSummary(puzzles, range, now)
        if (mode == ModeFilter.PUZZLES) {
            return ProfileReport(
                puzzles = puzzleSummary, trend = puzzleSummary.trend.map { it.toDouble() }, trendLabel = "Puzzle rating",
                rating = puzzles.elo, skills = skills(emptyList(), puzzleSummary, learn),
            )
        }
        val games = filter(all, range, mode, now)
        val decided = games.filter { it.outcome != null }
        val chrono = decided.sortedBy { it.timestamp }
        var cur = 0; var best = 0
        for (g in chrono) { if (g.outcome == Outcome.WIN) { cur++; best = maxOf(best, cur) } else cur = 0 }
        val bestWin = decided.filter { it.outcome == Outcome.WIN }.maxByOrNull { it.opponentRating ?: 0 }
        val accs = games.mapNotNull { it.userAccuracy }
        fun sideAccuracies(side: Side) = games.mapNotNull { g ->
            when {
                g.category == GameCategory.TWO_PLAYER -> g.accuracy(side)
                g.userSide == side -> g.accuracy(side)
                else -> null
            }
        }
        val whiteAccs = sideAccuracies(Side.WHITE)
        val blackAccs = sideAccuracies(Side.BLACK)
        val pts = games.mapNotNull { g ->
            val sides = if (g.category == GameCategory.TWO_PLAYER) Side.entries else listOfNotNull(g.userSide)
            sides.mapNotNull { g.totalOf(it) }.takeIf { it.isNotEmpty() }?.average()
        }
        var guesses = 0; var correct = 0; var bonus = 0
        for (g in games) {
            val sides = if (g.category == GameCategory.TWO_PLAYER) Side.entries else listOfNotNull(g.userSide)
            for (s in sides) { guesses += g.guessesOf(s); correct += g.correctOf(s); bonus += g.bonusOf(s) }
        }
        val counts = HashMap<MoveQuality, Int>()
        val refs = HashMap<MoveQuality, MutableList<MoveRef>>()
        for (g in games) for ((ply, q) in g.userMoves()) {
            counts[q] = (counts[q] ?: 0) + 1
            refs.getOrPut(q) { mutableListOf() } += MoveRef(g.id, ply)
        }
        val online = mode.categories?.all { it.online } == true
        val trend = games.sortedBy { it.timestamp }.mapNotNull { g ->
            if (online) g.userRating?.toDouble() else g.userAccuracy ?: if (g.category == GameCategory.TWO_PLAYER) listOfNotNull(g.whiteAccuracy, g.blackAccuracy).takeIf { it.isNotEmpty() }?.average() else null
        }
        return ProfileReport(
            games = games,
            wins = decided.count { it.outcome == Outcome.WIN },
            losses = decided.count { it.outcome == Outcome.LOSS },
            draws = decided.count { it.outcome == Outcome.DRAW },
            currentWinStreak = cur,
            bestWinStreak = best,
            bestWin = bestWin,
            averageAccuracy = accs.takeIf { it.isNotEmpty() }?.average(),
            averageWhiteAccuracy = whiteAccs.takeIf { it.isNotEmpty() }?.average(),
            averageBlackAccuracy = blackAccs.takeIf { it.isNotEmpty() }?.average(),
            averageMovePoints = pts.takeIf { it.isNotEmpty() }?.average(),
            predictionAccuracy = if (guesses == 0) null else correct * 100.0 / guesses,
            predictionBonus = bonus,
            classCounts = counts,
            classMoves = refs,
            trend = trend,
            trendLabel = if (online) "Rating" else "Accuracy",
            rating = if (online || mode == ModeFilter.ALL) onlineRating else null,
            skills = skills(games, puzzleSummary, learn),
            puzzles = puzzleSummary,
        )
    }

    fun puzzleSummary(h: PuzzleHistory, range: TimeRange, now: Long): PuzzleSummary {
        val since = range.since(now)
        val recs = h.records.values.filter { it.lastAttemptedAt >= since }.sortedBy { it.lastAttemptedAt }
        // Before 1.12 there were no per-puzzle records: "All Time" falls back to the totals.
        val legacy = range == TimeRange.ALL && recs.isEmpty() && h.attempts > 0
        val solved = if (legacy) h.solvedCount else recs.count { it.status == PuzzleStatus.SOLVED }
        val failed = if (legacy) h.attempts - h.solvedCount else recs.count { it.status == PuzzleStatus.FAILED }
        val attempts = if (legacy) h.attempts else recs.sumOf { it.attempts.coerceAtLeast(1) }.coerceAtLeast(solved + failed)
        val times = recs.mapNotNull { it.timeTakenMs }
        return PuzzleSummary(
            attempts = attempts, solved = solved, failed = failed,
            accuracy = if (attempts == 0) null else solved * 100.0 / attempts,
            rating = h.elo, streak = h.streak, bestStreak = h.bestStreak,
            averageTimeMs = times.takeIf { it.isNotEmpty() }?.average()?.toLong(),
            trend = recs.mapNotNull { it.eloAfter },
            recent = recs.reversed().take(50),
        )
    }

    /**
     * Skill cards: Tactics (sharp-position accuracy from Engine Review, the share of Brilliant/Great
     * against Miss/Blunder, and puzzle solve rate), Strategy (quiet-position accuracy), Openings /
     * Middlegame / Endgame (phase accuracy from Engine Review, else move classes by move number),
     * each nudged by the matching Learn progress.
     */
    fun skills(games: List<GameStat>, p: PuzzleSummary, learn: LearnProgress): List<SkillScore> {
        fun avg(xs: List<Double>) = xs.takeIf { it.isNotEmpty() }?.average()
        fun skill(key: String) = avg(games.mapNotNull { it.skills[key] })
        fun phaseProxy(range: IntRange) = avg(games.flatMap { g -> g.userMoves().filter { (ply, _) -> ply / 2 + 1 in range }.map { qualityScore(it.second) } })
        fun blend(vararg parts: Double?) = parts.filterNotNull().takeIf { it.isNotEmpty() }?.average()

        val tacticalMoves = games.flatMap { g -> g.userMoves().map { it.second }.filter { it in TACTICAL } }
        val tacticalShare = if (tacticalMoves.isEmpty()) null
            else tacticalMoves.count { it == MoveQuality.BRILLIANT || it == MoveQuality.GREAT } * 100.0 / tacticalMoves.size
        val tacticsLearn = Curriculum.fundamentals.filter { it.id in TACTICAL_CHAPTERS }.let { cs ->
            val total = cs.sumOf { it.lessons.size }; if (total == 0) null else learn.completedIn(TACTICAL_CHAPTERS) * 100.0 / total
        }
        val openingLines = OpeningCatalog.lines.size
        val mastered = OpeningCatalog.lines.count { l -> learn.line(l.id, l.side).completions > 0 }
        val (endDone, endTotal) = learn.trackDone(LearnTrack.ENDGAMES)
        val (fundDone, fundTotal) = learn.trackDone(LearnTrack.FUNDAMENTALS)

        val tactics = blend(skill("tactics"), tacticalShare, p.accuracy, tacticsLearn)
        val strategy = blend(skill("strategy"), if (fundTotal == 0) null else fundDone * 100.0 / fundTotal)
        val opening = blend(skill("opening") ?: phaseProxy(1..10), mastered * 100.0 / openingLines)
        val middle = skill("middlegame") ?: phaseProxy(11..25)
        val endgame = blend(skill("endgame") ?: phaseProxy(26..999), if (endTotal == 0) null else endDone * 100.0 / endTotal)
        return listOf(
            SkillScore("Tactics", tactics, "Sharp positions, puzzles (${p.solved} solved) and tactics lessons"),
            SkillScore("Strategy", strategy, "Quiet-position accuracy and Fundamentals ($fundDone/$fundTotal lessons)"),
            SkillScore("Openings", opening, "Moves 1–10 and opening lines practised ($mastered/$openingLines)"),
            SkillScore("Middlegame", middle, "Moves 11–25"),
            SkillScore("Endgame", endgame, "Moves 26+ and Endgames ($endDone/$endTotal lessons)"),
        )
    }
}
