package com.mrchess.core.online

import com.mrchess.core.rules.Side
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlin.math.pow
import kotlin.math.roundToInt

/** Online time controls. [id] is stored in Firestore, so it must never change. */
enum class TimeControl(val id: String, val label: String, val initialMs: Long, val incrementMs: Long) {
    BULLET_1("1+0", "1 min (Bullet)", 60_000, 0),
    BLITZ_3("3+0", "3 min (Blitz)", 180_000, 0),
    BLITZ_3_2("3+2", "3|2 (Blitz)", 180_000, 2_000),
    RAPID_10("10+0", "10 min (Rapid)", 600_000, 0),
    /** Classical / Total: 45 minutes plus 30 seconds per move. */
    CLASSICAL_45_30("45+30", "45+30 (Classical)", 2_700_000, 30_000);

    enum class Group(val label: String) { BULLET("Bullet"), BLITZ("Blitz"), RAPID("Rapid"), CLASSICAL("Classical") }

    val group: Group get() = when (this) {
        BULLET_1 -> Group.BULLET
        BLITZ_3, BLITZ_3_2 -> Group.BLITZ
        RAPID_10 -> Group.RAPID
        CLASSICAL_45_30 -> Group.CLASSICAL
    }

    /** Short time for selector chips: "3 min", "3 | 2", "Total 45+30". */
    val short: String get() = when (this) {
        CLASSICAL_45_30 -> "Total 45+30"
        else -> if (incrementMs == 0L) "${initialMs / 60_000} min" else "${initialMs / 60_000} | ${incrementMs / 1000}"
    }

    /** The mover's clock after a move at [ply] (0-based): time spent off, increment on; White's very first move is untimed. */
    fun clockAfterMove(storedMs: Long, spentMs: Long, ply: Int): Long =
        (storedMs - spentMs).coerceAtLeast(0) + if (ply >= 1) incrementMs else 0

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: BLITZ_3 }
}

/** How far from your own rating an opponent may be. [delta] null = any rating. */
enum class RatingFilter(val id: String, val label: String, val delta: Int?) {
    PM_100("100", "±100", 100), PM_200("200", "±200", 200), PM_400("400", "±400", 400), ANY("any", "Any rating", null);

    fun range(rating: Int): IntRange = if (delta == null) 0..9999 else (rating - delta)..(rating + delta)

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: PM_200 }
}

/** A player waiting in `matchmaking_queue/{uid}`. */
data class MatchTicket(
    val uid: String,
    val username: String,
    val rating: Int,
    val timeControl: String,
    val minRating: Int,
    val maxRating: Int,
    val status: String = STATUS_WAITING,
    val gameId: String? = null,
    /** Client clock (ms) of the last heartbeat; stale tickets are ignored. */
    val heartbeatMs: Long = 0,
    /** Private room code from a challenge: such tickets only pair with the same code (any rating). */
    val room: String? = null,
    /** The colour this player wants in a private room ("white" / "black"); null = random. */
    val color: String? = null,
    /** Casual private games don't change ratings. */
    val rated: Boolean = true,
    /** The fallback game on offer while [status] is [STATUS_PROPOSED]. */
    val proposalId: String? = null,
    /** Waited [Matchmaking.FALLBACK_AFTER_MS] without a match: may be offered any opponent. */
    val openToAny: Boolean = false,
    /** Opponents not to propose again during this search (either side declined). */
    val declined: List<String> = emptyList(),
) {
    companion object {
        const val STATUS_WAITING = "waiting"
        const val STATUS_PROPOSED = "proposed"
        const val STATUS_MATCHED = "matched"
    }
}

/**
 * Two tiers. First only opponents of the same category (Bullet, Blitz, Rapid or Classical), closest
 * rating first, inside a rating window that widens while you wait. After [FALLBACK_AFTER_MS] without one,
 * any waiting player may be proposed, whatever their category or rating; that game starts only when both
 * players accept it.
 */
object Matchmaking {
    /** A waiting ticket older than this (no heartbeat) belongs to a player who left. */
    const val STALE_MS = 25_000L
    /** How often a waiting player looks again and refreshes the heartbeat. */
    const val POLL_MS = 4_000L
    /** Same category and rating only for this long; then the fallback proposals begin. */
    const val FALLBACK_AFTER_MS = 12_000L
    /** With nobody at all, the search ends with "No match found". */
    const val GIVE_UP_AFTER_MS = 90_000L
    /** An unanswered proposal lapses. */
    const val PROPOSAL_MS = 20_000L
    private const val WIDEN_STEP = 50
    private const val WIDEN_MAX = 400

    /** The accepted ratings after [waitedMs]: the chosen filter, 50 points wider every [POLL_MS], at most 400 wider. */
    fun window(rating: Int, filter: RatingFilter, waitedMs: Long): IntRange {
        val d = filter.delta ?: return 0..9999
        val wide = d + ((waitedMs / POLL_MS).toInt() * WIDEN_STEP).coerceIn(0, WIDEN_MAX)
        return (rating - wide).coerceAtLeast(0)..(rating + wide)
    }

    private fun group(tc: String) = TimeControl.byId(tc).group

    private fun available(me: MatchTicket, other: MatchTicket, nowMs: Long) =
        other.uid != me.uid && other.status == MatchTicket.STATUS_WAITING && nowMs - other.heartbeatMs <= STALE_MS

    /**
     * Tier 1. Both players accept each other: the same private room (any time control: the waiting
     * host's wins), or two public tickets of the same category with each rating inside the other's window.
     */
    fun compatible(me: MatchTicket, other: MatchTicket, nowMs: Long): Boolean =
        available(me, other, nowMs) && other.room == me.room &&
            (me.room != null || (group(other.timeControl) == group(me.timeControl) &&
                other.rating in me.minRating..me.maxRating && me.rating in other.minRating..other.maxRating))

    /** Tier 2. Both have waited long enough and neither has declined the other. Never for private rooms. */
    fun proposable(me: MatchTicket, other: MatchTicket, nowMs: Long): Boolean =
        available(me, other, nowMs) && me.room == null && other.room == null && me.openToAny && other.openToAny &&
            other.uid !in me.declined && me.uid !in other.declined

    /** Exact time control first, then the closest rating, then whoever has waited longest. */
    fun order(me: MatchTicket): Comparator<MatchTicket> =
        compareBy<MatchTicket>({ it.timeControl != me.timeControl }, { group(it.timeControl) != group(me.timeControl) }, { kotlin.math.abs(it.rating - me.rating) }, { it.heartbeatMs })

    /** The best waiting opponent of tier 1. */
    fun bestOpponent(me: MatchTicket, waiting: List<MatchTicket>, nowMs: Long): MatchTicket? =
        waiting.filter { compatible(me, it, nowMs) }.minWithOrNull(order(me))

    /** The best opponent to propose a fallback game to. */
    fun bestFallback(me: MatchTicket, waiting: List<MatchTicket>, nowMs: Long): MatchTicket? =
        waiting.filter { proposable(me, it, nowMs) }.minWithOrNull(order(me))

    /**
     * Who plays White when [claimer] pairs with the waiting [host]: the host's wish first, then the
     * claimer's, else [coin] (random).
     */
    fun claimerIsWhite(claimer: MatchTicket, host: MatchTicket, coin: Boolean): Boolean = when {
        host.color == "white" -> false
        host.color == "black" -> true
        claimer.color == "white" -> true
        claimer.color == "black" -> false
        else -> coin
    }
}

/** Standard Elo. */
object Elo {
    const val ONLINE_START = 1000
    const val K = 32

    fun expected(rating: Int, opponent: Int): Double = 1.0 / (1.0 + 10.0.pow((opponent - rating) / 400.0))

    /** New rating after scoring [score] (1 win, 0.5 draw, 0 loss) against [opponent]. */
    fun update(rating: Int, opponent: Int, score: Double, k: Int = K): Int =
        (rating + k * (score - expected(rating, opponent))).roundToInt().coerceIn(100, 3500)
}

/** One live game as stored in `online_games/{id}`. */
data class OnlineGame(
    val id: String,
    val whiteUid: String,
    val blackUid: String,
    val whiteName: String,
    val blackName: String,
    val whiteRating: Int,
    val blackRating: Int,
    val timeControl: String,
    val startFen: String,
    val moves: List<String>,
    /** Remaining time of each side when the last move was made. */
    val whiteMs: Long,
    val blackMs: Long,
    val status: String,
    /** "1-0", "0-1", "1/2-1/2" once finished. */
    val result: String? = null,
    val termination: String? = null,
    /** uid of the player offering a draw, if any. */
    val drawOfferBy: String? = null,
    /** False for casual challenge games (no rating change). */
    val rated: Boolean = true,
) {
    val finished: Boolean get() = status == STATUS_FINISHED
    val sideToMove: Side get() = if ((moves.size + if (startFen.split(' ').getOrNull(1) == "b") 1 else 0) % 2 == 0) Side.WHITE else Side.BLACK
    fun sideOf(uid: String): Side? = when (uid) { whiteUid -> Side.WHITE; blackUid -> Side.BLACK; else -> null }
    fun uidOf(side: Side) = if (side == Side.WHITE) whiteUid else blackUid
    fun nameOf(side: Side) = if (side == Side.WHITE) whiteName else blackName
    fun ratingOf(side: Side) = if (side == Side.WHITE) whiteRating else blackRating
    fun msOf(side: Side) = if (side == Side.WHITE) whiteMs else blackMs

    companion object {
        const val STATUS_ACTIVE = "active"
        const val STATUS_FINISHED = "finished"
    }
}

/** What the searching player sees. */
sealed interface MatchEvent {
    /** [fallback]: the strict search found nobody, so any opponent may now be proposed. */
    data class Searching(val range: IntRange, val fallback: Boolean = false) : MatchEvent
    /** A fallback game that starts only if both players accept ([OnlinePlay.answerProposal]). */
    data class Proposed(val proposal: MatchProposal) : MatchEvent
    /** Nobody came within [Matchmaking.GIVE_UP_AFTER_MS]. */
    data object NoMatch : MatchEvent
    data class Matched(val gameId: String) : MatchEvent
    data class Failed(val message: String) : MatchEvent
}

/** "Play @opponent (rating) at this time control?", as one of the two players sees it. */
data class MatchProposal(val id: String, val opponent: String, val opponentRating: Int, val timeControl: TimeControl, val accepted: Boolean = false)

/** A private room to join: the challenge's code, colour wish ("white"/"black"/null) and rated flag. */
data class RoomRequest(val code: String, val color: String? = null, val rated: Boolean = true)

/** Public part of a profile, from usernames/{lower}. */
data class PublicProfile(val uid: String, val username: String, val rating: Int)

/** A challenge stored in challenges/{id}. [color] is the challenger's colour ("white", "black" or "random"). */
data class ChallengeOffer(
    val id: String = "",
    val fromUid: String = "",
    val fromName: String = "",
    val toUid: String = "",
    val toName: String = "",
    val timeControl: String = TimeControl.BLITZ_3.id,
    val color: String = "random",
    val rated: Boolean = false,
    val code: String = "",
    val status: String = "pending",
    val createdAt: Long = 0,
)

/** Who is playing online: Firebase uid plus the public profile fields. */
data class OnlineIdentity(val uid: String, val username: String, val rating: Int)

/**
 * Live online play (Firebase Firestore in the :cloudsync module). The app uses [Disabled] when the
 * build has no Firebase config.
 */
interface OnlinePlay {
    val available: Boolean

    /** Signs in (anonymously for guests) and returns the uid. */
    suspend fun ensureSignedIn(): Result<String>

    /** Queue for a game; emits [MatchEvent.Matched] once paired. Cancelling the flow leaves the queue. */
    fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter): Flow<MatchEvent> = findMatch(me, tc, filter, null)

    /** Like [findMatch]; with a [room] code only the player holding the same code can be paired. */
    fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter, room: RoomRequest?): Flow<MatchEvent>

    /** Accept or decline a [MatchEvent.Proposed] game. The outcome arrives through the running [findMatch] flow. */
    suspend fun answerProposal(id: String, accept: Boolean): Result<Unit> = Result.failure(UnsupportedOperationException())

    fun observeGame(gameId: String): Flow<OnlineGame>

    /**
     * Appends [uci] if the game is still at [ply] moves and it is the caller's turn. [remainingMs]
     * is the mover's clock after the move (increment included). [result]/[termination] end the game.
     */
    suspend fun sendMove(gameId: String, ply: Int, uci: String, remainingMs: Long, result: String? = null, termination: String? = null): Result<Unit>

    /** Ends the game if it is still active and still at [ply] moves (resign, timeout, agreed draw, abort). */
    suspend fun finish(gameId: String, ply: Int, result: String, termination: String): Result<Unit>

    suspend fun offerDraw(gameId: String, offer: Boolean): Result<Unit>

    /** Public profile fields at `users/{uid}` (username, onlineElo, puzzle stats …). */
    suspend fun saveProfile(fields: Map<String, Any?>): Result<Unit>
    suspend fun loadProfile(): Result<Map<String, Any?>>

    /** Private per-account documents (users/{uid}/data/{name}): Learn progress, puzzle history, social. */
    suspend fun saveUserData(name: String, fields: Map<String, Any?>): Result<Unit> = Result.failure(UnsupportedOperationException())
    suspend fun loadUserData(name: String): Result<Map<String, Any?>?> = Result.failure(UnsupportedOperationException())

    /**
     * Reserves usernames/{lower} for this account so friends can find it; fails if someone else has it.
     * [boardRating] is the rating the leaderboard shows; null keeps the player off it.
     */
    suspend fun claimUsername(username: String, rating: Int, boardRating: Int? = null): Result<Unit> = Result.failure(UnsupportedOperationException())
    /** Public profiles whose @username starts with [prefix] (lower case), at most 10. */
    suspend fun searchUsers(prefix: String): Result<List<PublicProfile>> = Result.failure(UnsupportedOperationException())
    /** The highest rated players who joined the leaderboard, best first. */
    suspend fun leaderboard(limit: Int = Leaderboard.SIZE): Result<List<PublicProfile>> = Result.failure(UnsupportedOperationException())
    /** How many players on the leaderboard are rated above [rating]. */
    suspend fun playersAbove(rating: Int): Result<Int> = Result.failure(UnsupportedOperationException())
    /** True when nobody else holds @[username] (the caller's own claim counts as available). */
    suspend fun usernameAvailable(username: String): Result<Boolean> = Result.failure(UnsupportedOperationException())
    /** Sends a challenge to a registered player; returns its id. */
    suspend fun sendChallenge(c: ChallengeOffer): Result<String> = Result.failure(UnsupportedOperationException())
    suspend fun updateChallenge(id: String, status: String): Result<Unit> = Result.failure(UnsupportedOperationException())
    /** Challenges sent to or by this account (live). */
    fun observeChallenges(): Flow<List<ChallengeOffer>> = emptyFlow()

    object Disabled : OnlinePlay {
        private val off = IllegalStateException("Online play is not set up in this build.")
        override val available = false
        override suspend fun ensureSignedIn() = Result.failure<String>(off)
        override fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter, room: RoomRequest?): Flow<MatchEvent> = emptyFlow()
        override fun observeGame(gameId: String): Flow<OnlineGame> = emptyFlow()
        override suspend fun sendMove(gameId: String, ply: Int, uci: String, remainingMs: Long, result: String?, termination: String?) = Result.failure<Unit>(off)
        override suspend fun finish(gameId: String, ply: Int, result: String, termination: String) = Result.failure<Unit>(off)
        override suspend fun offerDraw(gameId: String, offer: Boolean) = Result.failure<Unit>(off)
        override suspend fun saveProfile(fields: Map<String, Any?>) = Result.failure<Unit>(off)
        override suspend fun loadProfile() = Result.failure<Map<String, Any?>>(off)
    }
}
