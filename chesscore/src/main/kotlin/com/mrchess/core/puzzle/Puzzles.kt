package com.mrchess.core.puzzle

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import kotlin.math.pow
import kotlin.random.Random
import kotlin.math.roundToInt

/**
 * A puzzle in Lichess format: [fen] is the position *before* the opponent's last move,
 * [moves][0] is that move, and the solver plays moves[1], moves[3], … with the opponent's
 * replies in between.
 */
data class Puzzle(
    val id: String, val fen: String, val moves: List<String>, val rating: Int, val themes: List<String>,
    /** Lichess OpeningTags of the source game, e.g. ["Sicilian_Defense", "Sicilian_Defense_Najdorf_Variation"]. */
    val openingTags: List<String> = emptyList(),
) {
    /** The position the solver sees after the opponent's setup move. */
    val solverSide: Side get() = Position.fromFen(fen).sideToMove.opposite
    val solverMoves: Int get() = moves.size / 2

    companion object {
        fun parseCsvLine(line: String): Puzzle? {
            val p = line.split(',')
            if (p.size < 5) return null
            return Puzzle(p[0], p[1], p[2].split(' ').filter { it.isNotBlank() }, p[3].toIntOrNull() ?: return null,
                p[4].split(' ').filter { it.isNotBlank() }, p.getOrNull(5).orEmpty().split(' ').filter { it.isNotBlank() })
        }
    }
}

/**
 * Skill tiers for the Puzzles tab, by puzzle rating. [range] is inclusive; Grandmaster is open-ended.
 */
enum class PuzzleTier(val id: String, val label: String, val range: IntRange) {
    BEGINNER("beginner", "Beginner", 0..999),
    INTERMEDIATE("intermediate", "Intermediate", 1000..1399),
    EXPERT("expert", "Expert", 1400..1999),
    MASTER("master", "Master / IM", 2000..2399),
    GRANDMASTER("gm", "Grandmaster", 2400..9999);

    /** "< 1000", "1000–1400", "2400+" */
    val ratingLabel: String get() = when {
        range.first == 0 -> "< ${range.last + 1}"
        range.last >= 9999 -> "${range.first}+"
        else -> "${range.first}–${range.last + 1}"
    }

    operator fun contains(p: Puzzle) = p.rating in range

    companion object {
        fun byId(id: String?): PuzzleTier? = entries.firstOrNull { it.id == id }
        fun of(rating: Int): PuzzleTier = entries.first { rating in it.range }
    }
}

/**
 * The bundled puzzles (Lichess puzzle database, CC0): puzzles_tiers.csv covers 400–2499 for the
 * Beginner…Grandmaster tiers, puzzles_gm.csv the 2500+ grandmaster set.
 */
object PuzzleSet {
    val all: List<Puzzle> by lazy {
        (load("puzzles_tiers.csv") + load("puzzles_gm.csv")).distinctBy { it.id }.sortedBy { it.rating }
    }

    private fun load(name: String): List<Puzzle> {
        val s = PuzzleSet::class.java.getResourceAsStream("/com/mrchess/core/puzzle/$name") ?: return emptyList()
        return s.bufferedReader().useLines { lines -> lines.drop(1).mapNotNull(Puzzle::parseCsvLine).toList() }
    }

    fun inTier(tier: PuzzleTier?): List<Puzzle> = if (tier == null) all else all.filter { it in tier }

    private val byIdMap: Map<String, Puzzle> by lazy { all.associateBy { it.id } }
    fun byId(id: String): Puzzle? = byIdMap[id]

    /** Solved and total puzzles of a tier (null = all tiers). */
    fun progress(tier: PuzzleTier?, h: PuzzleHistory): Pair<Int, Int> {
        val scope = inTier(tier)
        return scope.count { it.id in h.solved } to scope.size
    }

    /** Adaptive, randomised pick (see [PuzzleSelector]); [tier] null means "near my rating" across all tiers. */
    fun next(history: PuzzleHistory, exclude: String? = null, random: Random = Random.Default, tier: PuzzleTier? = null): Puzzle? =
        PuzzleSelector.pick(all, history, exclude, random, tier)
}

/** Where a puzzle stands for the player. [id] values are persisted. */
enum class PuzzleStatus(val id: String) {
    UNSEEN("unseen"), SOLVED("solved"), FAILED("failed");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: UNSEEN }
}

/**
 * One puzzle's history. [status] is SOLVED once it was solved cleanly (first try, no hint), and
 * then it is never drawn again; FAILED puzzles may come back.
 */
data class PuzzleRecord(
    val id: String,
    val status: PuzzleStatus,
    val attempts: Int = 0,
    val lastAttemptedAt: Long = 0,
    val solvedAt: Long? = null,
    val rating: Int = 0,
    val themes: List<String> = emptyList(),
    /** Time of the last rated attempt, from the first possible move to the result. */
    val timeTakenMs: Long? = null,
    /** Puzzle rating right after the last rated attempt (for the profile trend line). */
    val eloAfter: Int? = null,
) {
    fun merge(o: PuzzleRecord): PuzzleRecord {
        val newer = if (o.lastAttemptedAt > lastAttemptedAt) o else this
        // SOLVED on either side wins (only an explicit tier reset brings a puzzle back).
        val solved = status == PuzzleStatus.SOLVED || o.status == PuzzleStatus.SOLVED
        return newer.copy(
            status = if (solved) PuzzleStatus.SOLVED else newer.status,
            attempts = maxOf(attempts, o.attempts),
            solvedAt = listOfNotNull(solvedAt, o.solvedAt).minOrNull(),
            rating = if (newer.rating != 0) newer.rating else maxOf(rating, o.rating),
            themes = newer.themes.ifEmpty { themes.ifEmpty { o.themes } },
        )
    }
}

/**
 * Everything the selector needs to know about the player's puzzle past.
 *
 * @property solved ids solved at some point; they never come back (unless their tier is reset).
 * @property failed id → value of [attempts] when it was failed; it returns after [PuzzleSelector.RETRY_GAP] more attempts.
 * @property attempts rated puzzle attempts so far (solves and fails).
 * @property records per-puzzle status, attempts, timestamps and time taken.
 * @property streak clean solves in a row; [bestStreak] the longest such run.
 * @property resets tier id → time the player reset that tier's solved list (so a sync never restores them).
 */
data class PuzzleHistory(
    val elo: Int = PuzzleRating.START.toInt(),
    val attempts: Int = 0,
    val solvedCount: Int = 0,
    val solved: Set<String> = emptySet(),
    val failed: Map<String, Int> = emptyMap(),
    val records: Map<String, PuzzleRecord> = emptyMap(),
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val resets: Map<String, Long> = emptyMap(),
    val updatedAt: Long = 0,
    /** The puzzle on the board (unsolved), so another device or a new sign-in continues with it. */
    val queued: String? = null,
    val queuedAt: Long = 0,
) {
    /** Remembers the puzzle now on the board. */
    fun queue(id: String?, now: Long): PuzzleHistory = if (id == queued) this else copy(queued = id, queuedAt = now)

    /** Applies one rated result and returns the new history (Elo, solved set, spaced-repetition queue, record, streak). */
    fun record(p: Puzzle, solvedCleanly: Boolean, now: Long = 0, timeTakenMs: Long? = null): PuzzleHistory {
        val newElo = PuzzleRating.update(elo.toDouble(), p.rating, solvedCleanly, attempts).roundToInt()
        val prev = records[p.id]
        val rec = PuzzleRecord(
            id = p.id,
            status = if (solvedCleanly) PuzzleStatus.SOLVED else PuzzleStatus.FAILED,
            attempts = (prev?.attempts ?: 0) + 1,
            lastAttemptedAt = now,
            solvedAt = if (solvedCleanly) now else prev?.solvedAt,
            rating = p.rating,
            themes = p.themes,
            timeTakenMs = timeTakenMs,
            eloAfter = newElo,
        )
        val newStreak = if (solvedCleanly) streak + 1 else 0
        return copy(
            elo = newElo,
            attempts = attempts + 1,
            solvedCount = solvedCount + if (solvedCleanly) 1 else 0,
            solved = if (solvedCleanly) solved + p.id else solved,
            failed = if (solvedCleanly) failed - p.id else failed + (p.id to attempts + 1),
            records = records + (p.id to rec),
            streak = newStreak,
            bestStreak = maxOf(bestStreak, newStreak),
            updatedAt = now,
            queued = if (queued == p.id) null else queued,
            queuedAt = if (queued == p.id) now else queuedAt,
        )
    }

    fun status(id: String): PuzzleStatus = when {
        id in solved -> PuzzleStatus.SOLVED
        records[id]?.status == PuzzleStatus.FAILED || id in failed -> PuzzleStatus.FAILED
        else -> PuzzleStatus.UNSEEN
    }

    /** Failed puzzles not solved since, newest first: the "Retry failed" list. */
    val toRetry: List<String> get() =
        (failed.keys + records.values.filter { it.status == PuzzleStatus.FAILED }.map { it.id }).toSet()
            .filter { it !in solved }
            .sortedByDescending { records[it]?.lastAttemptedAt ?: 0L }

    /** Every attempted puzzle, newest first. */
    val historyList: List<PuzzleRecord> get() = records.values.sortedByDescending { it.lastAttemptedAt }

    /** Clean solves / rated attempts, 0..100, or null before the first attempt. */
    val solveAccuracy: Double? get() = if (attempts == 0) null else solvedCount * 100.0 / attempts

    /** Explicit "reset this tier": its solved puzzles become drawable again (failed history stays). */
    fun resetTier(tier: PuzzleTier, all: List<Puzzle>, now: Long): PuzzleHistory {
        val ids = all.filter { it in tier }.map { it.id }.toSet()
        return copy(
            solved = solved - ids,
            records = records.mapValues { (id, r) -> if (id in ids && r.status == PuzzleStatus.SOLVED) r.copy(status = PuzzleStatus.UNSEEN) else r },
            resets = resets + (tier.id to now),
            updatedAt = now,
        )
    }

    fun toMap(): Map<String, Any?> = mapOf(
        "v" to 2,
        "puzzleElo" to elo,
        "puzzleAttempts" to attempts,
        "puzzleSolvedCount" to solvedCount,
        "solvedPuzzleIds" to solved.toList(),
        "failedPuzzleHistory" to failed,
        "streak" to streak,
        "bestStreak" to bestStreak,
        "resets" to resets,
        "updatedAt" to updatedAt,
        "queued" to queued,
        "queuedAt" to queuedAt,
        "records" to records.mapValues { (_, r) ->
            mapOf(
                "s" to r.status.id, "n" to r.attempts, "at" to r.lastAttemptedAt, "solvedAt" to r.solvedAt,
                "r" to r.rating, "th" to r.themes.joinToString(" "), "ms" to r.timeTakenMs, "e" to r.eloAfter,
            )
        },
    )

    companion object {
        private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
        private fun Any?.int(): Int = (this as? Number)?.toInt() ?: 0

        /** Reads [toMap] output, and the 1.10 cloud format (no records, streaks or resets). */
        @Suppress("UNCHECKED_CAST")
        fun fromMap(m: Map<String, Any?>?): PuzzleHistory? {
            if (m == null || m["puzzleAttempts"] == null) return null
            val recs = (m["records"] as? Map<String, Any?>).orEmpty().mapNotNull { (id, v) ->
                val e = v as? Map<String, Any?> ?: return@mapNotNull null
                id to PuzzleRecord(
                    id, PuzzleStatus.byId(e["s"] as? String), e["n"].int(), e["at"].long(), (e["solvedAt"] as? Number)?.toLong(),
                    e["r"].int(), (e["th"] as? String).orEmpty().split(' ').filter { it.isNotBlank() }, (e["ms"] as? Number)?.toLong(),
                    (e["e"] as? Number)?.toInt(),
                )
            }.toMap()
            return PuzzleHistory(
                elo = (m["puzzleElo"] as? Number)?.toInt() ?: PuzzleRating.START.toInt(),
                attempts = m["puzzleAttempts"].int(),
                solvedCount = m["puzzleSolvedCount"].int(),
                solved = (m["solvedPuzzleIds"] as? List<String>).orEmpty().toSet(),
                failed = (m["failedPuzzleHistory"] as? Map<String, Any?>).orEmpty().mapValues { it.value.int() },
                records = recs,
                streak = m["streak"].int(),
                bestStreak = m["bestStreak"].int(),
                resets = (m["resets"] as? Map<String, Any?>).orEmpty().mapValues { it.value.long() },
                updatedAt = m["updatedAt"].long(),
                queued = m["queued"] as? String,
                queuedAt = m["queuedAt"].long(),
            )
        }

        /**
         * Conflict-safe merge of two devices' histories: a puzzle SOLVED on either side stays solved
         * unless its tier was reset after it was solved; the rating and streak of whichever side
         * has played more; failed puzzles stay queued unless solved.
         */
        fun merge(a: PuzzleHistory, b: PuzzleHistory, all: List<Puzzle> = emptyList()): PuzzleHistory {
            val resets = (a.resets.keys + b.resets.keys).associateWith { maxOf(a.resets[it] ?: 0L, b.resets[it] ?: 0L) }
            val records = (a.records.keys + b.records.keys).associateWith { id ->
                val x = a.records[id]; val y = b.records[id]
                if (x != null && y != null) x.merge(y) else x ?: y!!
            }
            val tierOf: (String) -> PuzzleTier? = { id ->
                records[id]?.rating?.takeIf { it > 0 }?.let(PuzzleTier::of) ?: all.firstOrNull { it.id == id }?.let { PuzzleTier.of(it.rating) }
            }
            fun stillSolved(id: String): Boolean {
                val reset = tierOf(id)?.let { resets[it.id] } ?: return true
                val solvedAt = records[id]?.solvedAt ?: return reset == 0L
                return solvedAt > reset
            }
            val solved = (a.solved + b.solved).filter(::stillSolved).toSet()
            val lead = if (b.attempts > a.attempts) b else a
            val other = if (lead === a) b else a
            return PuzzleHistory(
                elo = lead.elo,
                attempts = maxOf(a.attempts, b.attempts),
                solvedCount = maxOf(a.solvedCount, b.solvedCount),
                solved = solved,
                failed = (other.failed + lead.failed) - solved,
                records = records.mapValues { (id, r) -> if (r.status == PuzzleStatus.SOLVED && id !in solved) r.copy(status = PuzzleStatus.UNSEEN) else r },
                streak = lead.streak,
                bestStreak = maxOf(a.bestStreak, b.bestStreak),
                resets = resets,
                updatedAt = maxOf(a.updatedAt, b.updatedAt),
                queued = (if (a.queuedAt >= b.queuedAt) a.queued else b.queued)?.takeIf { it !in solved },
                queuedAt = maxOf(a.queuedAt, b.queuedAt),
            )
        }
    }
}

/**
 * Chess.com / Lichess-style puzzle choice: never in file order, never a solved puzzle, close to
 * the player's rating, and missed puzzles come back only after a few others (spaced repetition).
 */
object PuzzleSelector {
    const val WINDOW = 150
    const val WIDE_WINDOW = 300
    const val MIN_CANDIDATES = 10
    /** A missed puzzle may return once this many other puzzles have been attempted. */
    const val RETRY_GAP = 5
    /** If fewer than [MIN_CANDIDATES] are within ±[WIDE_WINDOW], pick among this many closest-rated puzzles. */
    const val NEAREST = 20

    fun eligible(all: List<Puzzle>, h: PuzzleHistory, exclude: String?): List<Puzzle> = all.filter { p ->
        p.id != exclude && p.id !in h.solved && h.failed[p.id].let { at -> at == null || h.attempts - at >= RETRY_GAP }
    }

    /**
     * A random unsolved puzzle near the player's Elo. With a [tier], only that tier's puzzles are
     * candidates and the target rating is the player's Elo clamped into the tier, so a 1500 player
     * choosing Beginner gets the hardest beginner puzzles first, never the same sequence twice.
     * Returns null when every puzzle of [tier] (or of the whole set) is solved.
     */
    fun pick(all: List<Puzzle>, h: PuzzleHistory, exclude: String? = null, random: Random = Random.Default, tier: PuzzleTier? = null): Puzzle? {
        val scope = if (tier == null) all else all.filter { it in tier }
        val target = if (tier == null) h.elo else h.elo.coerceIn(tier.range.first, minOf(tier.range.last, 3400))
        var pool = eligible(scope, h, exclude)
        if (pool.isEmpty()) {
            // Only missed puzzles are left (waiting to come back): offer them early. Solved puzzles
            // are never drawn again; when the tier has nothing else, return null (tier complete).
            pool = scope.filter { it.id !in h.solved && it.id != exclude }.ifEmpty { scope.filter { it.id !in h.solved } }
        }
        if (pool.isEmpty()) return null
        fun within(w: Int) = pool.filter { kotlin.math.abs(it.rating - target) <= w }
        val near = within(WINDOW)
        val candidates = when {
            near.size >= MIN_CANDIDATES -> near
            else -> within(WIDE_WINDOW).takeIf { it.size >= MIN_CANDIDATES } ?: pool.sortedBy { kotlin.math.abs(it.rating - target) }.take(NEAREST)
        }
        return candidates.random(random)
    }
}

/** Walks through one puzzle. Immutable: every action returns a new session. */
data class PuzzleSession(
    val puzzle: Puzzle,
    /** Number of moves from [Puzzle.moves] already on the board. */
    val ply: Int = 0,
    val state: State = State.SETUP,
    /** True once the user missed a move, asked for a hint or the solution (no rating gain). */
    val failed: Boolean = false,
) {
    enum class State { SETUP, YOUR_TURN, OPPONENT_TURN, SOLVED, FAILED }
    enum class Outcome { CORRECT, SOLVED, WRONG, IGNORED }

    /** Parsed once per session instance (the UI reads it on every frame; legal moves stay cached). */
    val position: Position by lazy(LazyThreadSafetyMode.PUBLICATION) { replay(ply) }
    val lastMove: Move? by lazy(LazyThreadSafetyMode.PUBLICATION) { if (ply == 0) null else Move.fromUci(puzzle.moves[ply - 1]) }
    val expected: Move? get() = puzzle.moves.getOrNull(ply)?.let(Move::fromUci)
    val finished: Boolean get() = state == State.SOLVED || state == State.FAILED

    fun positionAt(n: Int): Position = if (n == ply) position else replay(n)

    private fun replay(n: Int): Position {
        var p = Position.fromFen(puzzle.fen)
        for (i in 0 until n) p = p.play(Move.fromUci(puzzle.moves[i]), validate = false)
        return p
    }

    /** Plays the opponent's setup move or reply. */
    fun opponentMove(): PuzzleSession {
        if (state != State.SETUP && state != State.OPPONENT_TURN) return this
        return copy(ply = ply + 1, state = State.YOUR_TURN)
    }

    /**
     * The solver's move. The stored move is correct; any other move that mates immediately is
     * also accepted (as on Lichess).
     */
    fun userMove(m: Move): Pair<PuzzleSession, Outcome> {
        if (state != State.YOUR_TURN) return this to Outcome.IGNORED
        val want = expected ?: return this to Outcome.IGNORED
        val pos = position
        if (!pos.isLegal(m)) return this to Outcome.IGNORED
        val mates = pos.play(m).isCheckmate
        if (m.uci != want.uci && !mates) return copy(state = State.FAILED, failed = true) to Outcome.WRONG
        val next = ply + 1
        if (mates || next >= puzzle.moves.size) {
            // Show the user's own move if it differs from the stored one.
            val s = if (m.uci == want.uci) copy(ply = next, state = State.SOLVED)
                    else copy(puzzle = puzzle.copy(moves = puzzle.moves.take(ply) + m.uci), ply = next, state = State.SOLVED)
            return s to Outcome.SOLVED
        }
        return copy(ply = next, state = State.OPPONENT_TURN) to Outcome.CORRECT
    }

    fun markAssisted() = copy(failed = true)

    /** Restart from the setup move without changing the rating again. */
    fun retry() = PuzzleSession(puzzle, failed = true)

    /** Shows the full solution. */
    fun reveal() = copy(ply = puzzle.moves.size, state = State.FAILED, failed = true)
}

/**
 * Elo estimate from puzzle results. Everyone starts at [START]; K shrinks as more puzzles are
 * played (provisional for the first [PROVISIONAL] puzzles).
 */
object PuzzleRating {
    const val START = 1500.0
    const val PROVISIONAL = 10

    fun expected(user: Double, puzzle: Int): Double = 1.0 / (1.0 + 10.0.pow((puzzle - user) / 400.0))

    /** K = 32 during the provisional period, 16 afterwards. */
    fun k(played: Int) = if (played < PROVISIONAL) 32.0 else 16.0

    fun update(user: Double, puzzle: Int, solved: Boolean, played: Int): Double =
        (user + k(played) * ((if (solved) 1.0 else 0.0) - expected(user, puzzle))).coerceIn(400.0, 3400.0)

    fun title(r: Double): String = when (r.roundToInt()) {
        in 2500..9999 -> "Grandmaster level"
        in 2400..2499 -> "International Master level"
        in 2300..2399 -> "FIDE Master level"
        in 2200..2299 -> "Candidate Master level"
        in 2000..2199 -> "Expert"
        in 1800..1999 -> "Class A"
        in 1600..1799 -> "Class B"
        in 1400..1599 -> "Class C"
        else -> "Club player"
    }
}
