package com.mrchess.cloudsync

import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.AggregateSource
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.SetOptions
import com.google.firebase.firestore.FieldPath
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.Source
import com.google.firebase.firestore.Transaction
import com.mrchess.core.online.ChallengeOffer
import com.mrchess.core.online.MatchEvent
import com.mrchess.core.online.MatchProposal
import com.mrchess.core.online.MatchTicket
import com.mrchess.core.online.Matchmaking
import com.mrchess.core.online.OnlineGame
import com.mrchess.core.online.OnlineIdentity
import com.mrchess.core.online.OnlinePlay
import com.mrchess.core.online.PublicProfile
import com.mrchess.core.online.RatingFilter
import com.mrchess.core.online.RoomRequest
import com.mrchess.core.online.TimeControl
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlin.random.Random

/**
 * Online play on Cloud Firestore.
 *
 *  matchmaking_queue/{uid}  one ticket per waiting player (time control, rating, accepted range, heartbeat)
 *  match_proposals/{id}     a fallback game both players must accept
 *  online_games/{gameId}    players, clocks, moves (UCI list), status, result, draw offer
 *  users/{uid}              profile: username, onlineElo, puzzle progress (owner only)
 *  users/{uid}/data/{name}  Learn progress, puzzle records, friends & share history (owner only)
 *  usernames/{lower}        public lookup for @username search: uid, username, rating
 *  challenges/{id}          in-app challenges between two accounts (only those two can read them)
 *
 * Pairing (rules in [Matchmaking]): every search first puts its own ticket in the queue, then looks for
 * an opponent every few seconds. Tier 1 claims a waiting player of the same category and rating window in a
 * transaction that re-reads both tickets (so two players can't grab the same opponent) and creates the
 * game. After the wait window tier 2 writes a match_proposals/{id} instead; both players see it and the
 * game is created only by the second "accept". Private rooms (challenges) use the same queue with a room
 * code: tickets only pair with the same code, at any rating, and the host's colour wish is honoured.
 * Heartbeats are server timestamps, so a wrong phone clock can't hide a player. Rules: firestore.rules.
 */
class FirebaseOnlinePlay(@Suppress("UNUSED_PARAMETER") context: Context) : OnlinePlay {
    private val auth = FirebaseAuth.getInstance()
    private val db by lazy { FirebaseFirestore.getInstance() }
    private fun queue() = db.collection("matchmaking_queue")
    private fun games() = db.collection("online_games")
    private fun proposals() = db.collection("match_proposals")
    /** Leaving the queue outlives the search that is being cancelled. */
    private val cleanup = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override val available = true

    override suspend fun ensureSignedIn(): Result<String> = runCatching {
        auth.currentUser?.uid ?: try {
            withTimeout(NET_TIMEOUT_MS) { auth.signInAnonymously().await() }.user?.uid ?: error("Sign-in returned no user")
        } catch (e: TimeoutCancellationException) {
            throw IllegalStateException(NO_ANSWER, e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "anonymous sign-in failed: ${e::class.simpleName}: ${e.message}")
            throw IllegalStateException(
                CloudErrors.friendly(e) ?: "Couldn't start an online session. Sign in from ⋮ (guest play needs Anonymous sign-in enabled in Firebase).", e,
            )
        }
    }

    override fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter, room: RoomRequest?): Flow<MatchEvent> = callbackFlow {
        val started = SystemClock.elapsedRealtime()
        fun waited() = SystemClock.elapsedRealtime() - started
        fun range() = if (room != null) 0..9999 else Matchmaking.window(me.rating, filter, waited())
        fun open() = room == null && waited() >= Matchmaking.FALLBACK_AFTER_MS
        var ticket = range().let { w ->
            MatchTicket(me.uid, me.username, me.rating, tc.id, w.first, w.last, room = room?.code, color = room?.color, rated = room?.rated ?: true)
        }
        val myRef = queue().document(me.uid)
        var done = false
        var ticketReg: ListenerRegistration? = null
        var offerReg: ListenerRegistration? = null
        var offerTimer: Job? = null
        /** The proposal being answered right now; no other pairing is looked for meanwhile. */
        var offer: String? = null
        var offerPending = false

        fun finish(ev: MatchEvent) {
            if (done) return
            done = true
            trySend(ev)
            close()
        }
        fun fail(e: Throwable) {
            Log.w(TAG, "matchmaking failed: ${e::class.simpleName}: ${e.message}")
            finish(MatchEvent.Failed(CloudErrors.friendly(e) ?: (e.message ?: "Matchmaking failed")))
        }

        fun watchOffer(id: String) {
            if (offer == id || done) return
            offer = id
            offerPending = true
            offerReg?.remove()
            offerTimer?.cancel()
            offerTimer = launch {
                delay(Matchmaking.PROPOSAL_MS)
                runCatching { proposals().document(id).update("status", "expired").await() }
            }
            offerReg = proposals().document(id).addSnapshotListener { d, err ->
                if (done || offer != id) return@addSnapshotListener
                if (err != null) { fail(err); return@addSnapshotListener }
                if (d == null || !d.exists()) return@addSnapshotListener
                val iAmA = d.getString("aUid") == me.uid
                val other = d.getString(if (iAmA) "bUid" else "aUid") ?: return@addSnapshotListener
                val accepted = me.uid in (d.get("acceptedBy") as? List<*>).orEmpty()
                when (d.getString("status")) {
                    "pending" -> trySend(MatchEvent.Proposed(MatchProposal(
                        id, d.getString(if (iAmA) "bName" else "aName") ?: "player", d.getLong(if (iAmA) "bRating" else "aRating")?.toInt() ?: me.rating,
                        TimeControl.byId(d.getString("timeControl")), accepted,
                    )))
                    "accepted" -> d.getString("gameId")?.let { finish(MatchEvent.Matched(it)) }
                    else -> {
                        offerPending = false
                        offerTimer?.cancel()
                        // Not answered at all: the player is away, so don't keep offering them.
                        if (d.getString("status") == "expired" && !accepted) { finish(MatchEvent.NoMatch); return@addSnapshotListener }
                        ticket = ticket.copy(declined = ticket.declined + other)
                        launch {
                            runCatching {
                                myRef.update(mapOf("status" to MatchTicket.STATUS_WAITING, "proposalId" to null, "matchedBy" to null, "declined" to ticket.declined)).await()
                            }.onFailure { if (it !is CancellationException) fail(it) }
                            offer = null
                            trySend(MatchEvent.Searching(range(), open()))
                        }
                    }
                }
            }
        }

        launch {
            try {
                trySend(MatchEvent.Searching(range()))
                // 1. Into the queue. This replaces the ticket of an earlier search: a leftover "matched"
                //    one used to send the player straight back to the old, finished game.
                val offset = try {
                    withTimeout(NET_TIMEOUT_MS) {
                        myRef.set(ticket.copy(heartbeatMs = System.currentTimeMillis()).toMap()).await()
                        val stored = myRef.get(Source.SERVER).await().getTimestamp("seenAt")?.toDate()?.time
                        (stored ?: System.currentTimeMillis()) - System.currentTimeMillis()
                    }
                } catch (e: TimeoutCancellationException) {
                    throw IllegalStateException(NO_ANSWER, e)
                }
                ticketReg = myRef.addSnapshotListener { snap, err ->
                    if (err != null) { fail(err); return@addSnapshotListener }
                    if (done || snap == null || !snap.exists()) return@addSnapshotListener
                    when (snap.getString("status")) {
                        MatchTicket.STATUS_MATCHED -> snap.getString("gameId")?.let { finish(MatchEvent.Matched(it)) }
                        MatchTicket.STATUS_PROPOSED -> snap.getString("proposalId")?.let(::watchOffer)
                    }
                }
                // 2. Look for an opponent, again and again, while the ticket waits for one to find it.
                while (!done) {
                    if (offer == null) {
                        if (room == null && waited() >= Matchmaking.GIVE_UP_AFTER_MS) { finish(MatchEvent.NoMatch); break }
                        // Server time, so a phone with a wrong clock still finds (and is found by) everyone.
                        val now = System.currentTimeMillis() + offset
                        val w = range()
                        ticket = ticket.copy(minRating = w.first, maxRating = w.last, openToAny = open())
                        trySend(MatchEvent.Searching(w, ticket.openToAny))
                        val waiting = waiting(ticket)
                        val game = waiting.filter { Matchmaking.compatible(ticket, it, now) }.sortedWith(Matchmaking.order(ticket)).take(3)
                            .firstNotNullOfOrNull { claim(ticket, it) }
                        if (game != null) { finish(MatchEvent.Matched(game)); break }
                        if (ticket.openToAny && offer == null) Matchmaking.bestFallback(ticket, waiting(ticket, anyone = true), now)?.let { propose(ticket, it) }
                    }
                    delay(Matchmaking.POLL_MS)
                    if (!done) myRef.update(mapOf(
                        "minRating" to ticket.minRating, "maxRating" to ticket.maxRating, "openToAny" to ticket.openToAny,
                        "heartbeatMs" to System.currentTimeMillis() + offset, "seenAt" to FieldValue.serverTimestamp(),
                    )).await()
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                fail(e)
            }
        }
        awaitClose {
            ticketReg?.remove()
            offerReg?.remove()
            val open = offer.takeIf { offerPending && !done }
            // Out of the queue, matched or not: a leftover ticket would answer the next search.
            cleanup.launch {
                if (open != null) answerProposal(open, accept = false)
                runCatching { withTimeout(NET_TIMEOUT_MS) { myRef.delete().await() } }
            }
        }
    }

    /** Waiting tickets of my category (or room), or of [anyone]. */
    private suspend fun waiting(me: MatchTicket, anyone: Boolean = false): List<MatchTicket> {
        val q = when {
            me.room != null -> queue().whereEqualTo("room", me.room)
            anyone -> queue().whereEqualTo("openToAny", true)
            else -> queue().whereIn("timeControl", TimeControl.entries.filter { it.group == TimeControl.byId(me.timeControl).group }.map { it.id })
        }
        return q.whereEqualTo("status", MatchTicket.STATUS_WAITING).limit(50).get().await().documents.mapNotNull { it.toTicket() }
    }

    /** True while both tickets still wait, read inside a transaction so two players can't take the same opponent. */
    private fun bothWaiting(tx: Transaction, a: String, b: String): Boolean =
        listOf(a, b).map { tx.get(queue().document(it)).getString("status") }.all { it == MatchTicket.STATUS_WAITING }

    /** Tier 1: pairs with [other] at once; the new game's id, or null if they were taken meanwhile. */
    private suspend fun claim(me: MatchTicket, other: MatchTicket): String? {
        val gameId = games().document().id
        val ok = attempt {
            db.runTransaction { tx ->
                if (!bothWaiting(tx, me.uid, other.uid)) return@runTransaction false
                val iAmWhite = Matchmaking.claimerIsWhite(me, other, Random.nextBoolean())
                // The waiting player's time control is played (the same category, or a private room).
                tx.set(games().document(gameId), newGame(if (iAmWhite) me else other, if (iAmWhite) other else me, TimeControl.byId(other.timeControl), me.rated && other.rated, me.room))
                for (uid in listOf(me.uid, other.uid)) tx.update(queue().document(uid), mapOf("status" to MatchTicket.STATUS_MATCHED, "gameId" to gameId, "matchedBy" to me.uid))
                true
            }.await()
        }
        return if (ok) gameId else null
    }

    /** Tier 2: asks both players; nothing starts until both accept. The ticket listeners show the proposal. */
    private suspend fun propose(me: MatchTicket, other: MatchTicket) {
        val ref = proposals().document()
        attempt {
            db.runTransaction { tx ->
                if (!bothWaiting(tx, me.uid, other.uid)) return@runTransaction false
                tx.set(ref, mapOf(
                    "players" to listOf(me.uid, other.uid),
                    "aUid" to me.uid, "aName" to me.username, "aRating" to me.rating,
                    "bUid" to other.uid, "bName" to other.username, "bRating" to other.rating,
                    "timeControl" to other.timeControl, "status" to "pending", "acceptedBy" to emptyList<String>(), "gameId" to null,
                    "createdAt" to FieldValue.serverTimestamp(),
                ))
                for (uid in listOf(me.uid, other.uid)) tx.update(queue().document(uid), mapOf("status" to MatchTicket.STATUS_PROPOSED, "proposalId" to ref.id, "matchedBy" to me.uid))
                true
            }.await()
        }
    }

    /** A lost race is normal (false); refused access is a set-up fault and must be shown, not swallowed. */
    private suspend fun attempt(block: suspend () -> Boolean): Boolean = try {
        block()
    } catch (e: FirebaseFirestoreException) {
        if (e.code == FirebaseFirestoreException.Code.PERMISSION_DENIED) throw e
        Log.w(TAG, "pairing attempt failed: ${e.code}: ${e.message}")
        false
    }

    private fun newGame(w: MatchTicket, b: MatchTicket, tc: TimeControl, rated: Boolean, room: String?) = mapOf(
        "whiteUid" to w.uid, "blackUid" to b.uid, "players" to listOf(w.uid, b.uid),
        "whiteName" to w.username, "blackName" to b.username,
        "whiteRating" to w.rating, "blackRating" to b.rating,
        "timeControl" to tc.id, "startFen" to Position.START_FEN, "moves" to emptyList<String>(),
        "whiteMs" to tc.initialMs, "blackMs" to tc.initialMs,
        "status" to OnlineGame.STATUS_ACTIVE, "result" to null, "termination" to null, "drawOfferBy" to null,
        "rated" to rated, "room" to room,
        "createdAt" to FieldValue.serverTimestamp(), "updatedAt" to FieldValue.serverTimestamp(),
    )

    override suspend fun answerProposal(id: String, accept: Boolean): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("Not signed in")
        val gameId = games().document().id
        withTimeout(NET_TIMEOUT_MS) {
            db.runTransaction { tx ->
                val ref = proposals().document(id)
                val d = tx.get(ref)
                val accepted = (d.get("acceptedBy") as? List<*>).orEmpty().filterIsInstance<String>()
                if (d.getString("status") != "pending" || uid in accepted) return@runTransaction
                if (!accept) { tx.update(ref, "status", "declined"); return@runTransaction }
                val both = accepted + uid
                if (both.size < 2) { tx.update(ref, "acceptedBy", both); return@runTransaction }
                // The second yes starts the game.
                fun player(k: String) = MatchTicket(d.getString("${k}Uid")!!, d.getString("${k}Name") ?: "player", d.getLong("${k}Rating")?.toInt() ?: 1000, "", 0, 0)
                val (w, b) = listOf(player("a"), player("b")).shuffled()
                tx.set(games().document(gameId), newGame(w, b, TimeControl.byId(d.getString("timeControl")), rated = true, room = null))
                tx.update(ref, mapOf("acceptedBy" to both, "status" to "accepted", "gameId" to gameId))
            }.await()
        }
        Unit
    }

    override fun observeGame(gameId: String): Flow<OnlineGame> = callbackFlow {
        val reg = games().document(gameId).addSnapshotListener { snap, err ->
            if (err != null) { close(IllegalStateException(CloudErrors.friendly(err) ?: err.message, err)); return@addSnapshotListener }
            snap?.toGame()?.let { trySend(it) }
        }
        awaitClose { reg.remove() }
    }

    override suspend fun sendMove(gameId: String, ply: Int, uci: String, remainingMs: Long, result: String?, termination: String?): Result<Unit> = tx(gameId) { g, uid ->
        check(g.status == OnlineGame.STATUS_ACTIVE) { "The game is over." }
        check(g.moves.size == ply) { "The position changed. Try again." }
        val side = g.sideOf(uid) ?: error("You're not in this game.")
        check(g.sideToMove == side) { "It's not your turn." }
        buildMap {
            put("moves", g.moves + uci)
            put(if (side == com.mrchess.core.rules.Side.WHITE) "whiteMs" else "blackMs", remainingMs.coerceAtLeast(0))
            put("drawOfferBy", null)
            if (result != null) { put("status", OnlineGame.STATUS_FINISHED); put("result", result); put("termination", termination) }
        }
    }

    override suspend fun finish(gameId: String, ply: Int, result: String, termination: String): Result<Unit> = tx(gameId) { g, uid ->
        check(g.sideOf(uid) != null) { "You're not in this game." }
        check(g.status == OnlineGame.STATUS_ACTIVE) { "The game is already over." }
        check(g.moves.size == ply) { "The position changed." }
        mapOf("status" to OnlineGame.STATUS_FINISHED, "result" to result, "termination" to termination, "drawOfferBy" to null)
    }

    override suspend fun offerDraw(gameId: String, offer: Boolean): Result<Unit> = tx(gameId) { g, uid ->
        check(g.status == OnlineGame.STATUS_ACTIVE) { "The game is over." }
        mapOf("drawOfferBy" to if (offer) uid else null)
    }

    override suspend fun saveProfile(fields: Map<String, Any?>): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("Not signed in")
        db.collection("users").document(uid).set(fields + ("updatedAt" to FieldValue.serverTimestamp()), SetOptions.merge()).await()
        Unit
    }

    override suspend fun loadProfile(): Result<Map<String, Any?>> = runCatching {
        val uid = auth.currentUser?.uid ?: error("Not signed in")
        db.collection("users").document(uid).get().await().data.orEmpty()
    }

    private fun me(): String = auth.currentUser?.uid ?: error("Not signed in")
    private fun userData(name: String) = db.collection("users").document(me()).collection("data").document(name)

    override suspend fun saveUserData(name: String, fields: Map<String, Any?>): Result<Unit> = runCatching {
        // Whole-document write: the caller always sends the merged state.
        userData(name).set(fields + ("syncedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override suspend fun loadUserData(name: String): Result<Map<String, Any?>?> = runCatching {
        userData(name).get().await().data
    }

    override suspend fun claimUsername(username: String, rating: Int, boardRating: Int?): Result<Unit> = runCatching {
        val uid = me()
        val ref = db.collection("usernames").document(username.lowercase())
        db.runTransaction { t ->
            val cur = t.get(ref)
            val owner = cur.getString("uid")
            if (owner != null && owner != uid) throw IllegalStateException("@$username is already taken.")
            t.set(ref, mapOf("uid" to uid, "username" to username, "rating" to rating, "updatedAt" to FieldValue.serverTimestamp()) +
                // Only players who joined the leaderboard have this field, so the query finds nobody else.
                (boardRating?.let { mapOf(BOARD to it) } ?: emptyMap()))
            Unit
        }.await()
        // Release names this player held before (best effort), so they become free for others.
        runCatching {
            db.collection("usernames").whereEqualTo("uid", uid).get().await().documents
                .filter { it.id != username.lowercase() }
                .forEach { it.reference.delete().await() }
        }
        Unit
    }

    override suspend fun leaderboard(limit: Int): Result<List<PublicProfile>> = runCatching {
        // From the server only: the phone's cache could hold a few names from a search and look like a full list.
        db.collection("usernames").orderBy(BOARD, Query.Direction.DESCENDING).limit(limit.toLong()).get(Source.SERVER).await().documents.mapNotNull { d ->
            PublicProfile(d.getString("uid") ?: return@mapNotNull null, (d.getString("username") ?: d.id).take(20), d.getLong(BOARD)?.toInt() ?: return@mapNotNull null)
        }
    }

    override suspend fun playersAbove(rating: Int): Result<Int> = runCatching {
        db.collection("usernames").whereGreaterThan(BOARD, rating).count().get(AggregateSource.SERVER).await().count.toInt()
    }

    override suspend fun usernameAvailable(username: String): Result<Boolean> = runCatching {
        val d = db.collection("usernames").document(username.lowercase()).get().await()
        val owner = d.getString("uid")
        owner == null || owner == auth.currentUser?.uid
    }

    override suspend fun searchUsers(prefix: String): Result<List<PublicProfile>> = runCatching {
        val p = prefix.lowercase().trim().removePrefix("@")
        if (p.length < 2) return@runCatching emptyList()
        db.collection("usernames").orderBy(FieldPath.documentId()).startAt(p).endAt(p + "\uf8ff").limit(10)
            .get().await().documents.mapNotNull { d ->
                PublicProfile(d.getString("uid") ?: return@mapNotNull null, d.getString("username") ?: d.id, d.getLong("rating")?.toInt() ?: 1000)
            }.filter { it.uid != auth.currentUser?.uid }
    }

    private fun challenges() = db.collection("challenges")

    override suspend fun sendChallenge(c: ChallengeOffer): Result<String> = runCatching {
        val ref = if (c.id.isNotBlank()) challenges().document(c.id) else challenges().document()
        ref.set(mapOf(
            "fromUid" to me(), "fromName" to c.fromName, "toUid" to c.toUid, "toName" to c.toName,
            "timeControl" to c.timeControl, "color" to c.color, "rated" to c.rated, "code" to c.code, "status" to "pending",
            "createdAt" to System.currentTimeMillis(), "updatedAt" to FieldValue.serverTimestamp(),
        )).await()
        ref.id
    }

    override suspend fun updateChallenge(id: String, status: String): Result<Unit> = runCatching {
        challenges().document(id).update(mapOf("status" to status, "updatedAt" to FieldValue.serverTimestamp())).await()
        Unit
    }

    override fun observeChallenges(): Flow<List<ChallengeOffer>> = callbackFlow {
        val uid = auth.currentUser?.uid ?: run { close(); return@callbackFlow }
        val incoming = HashMap<String, ChallengeOffer>()
        val outgoing = HashMap<String, ChallengeOffer>()
        fun emit() { trySend((incoming.values + outgoing.values).sortedByDescending { it.createdAt }) }
        fun listen(field: String, into: HashMap<String, ChallengeOffer>): ListenerRegistration =
            challenges().whereEqualTo(field, uid).limit(50).addSnapshotListener { snap, _ ->
                if (snap == null) return@addSnapshotListener
                into.clear()
                snap.documents.forEach { d ->
                    into[d.id] = ChallengeOffer(
                        d.id, d.getString("fromUid") ?: "", d.getString("fromName") ?: "", d.getString("toUid") ?: "", d.getString("toName") ?: "",
                        d.getString("timeControl") ?: TimeControl.BLITZ_3.id, d.getString("color") ?: "random", d.getBoolean("rated") ?: false,
                        d.getString("code") ?: "", d.getString("status") ?: "pending", d.getLong("createdAt") ?: 0,
                    )
                }
                emit()
            }
        val a = listen("toUid", incoming)
        val b = listen("fromUid", outgoing)
        awaitClose { a.remove(); b.remove() }
    }

    /** Reads the game, lets [change] validate it and return the fields to write, in one transaction. */
    private suspend fun tx(gameId: String, change: (OnlineGame, String) -> Map<String, Any?>): Result<Unit> = runCatching {
        val uid = auth.currentUser?.uid ?: error("Not signed in")
        withContext(NonCancellable) {
            db.runTransaction { t ->
                val ref = games().document(gameId)
                val g = t.get(ref).toGame() ?: error("Game not found")
                t.update(ref, change(g, uid) + ("updatedAt" to FieldValue.serverTimestamp()))
                Unit
            }.await()
        }
    }

    private fun MatchTicket.toMap() = mapOf(
        "uid" to uid, "username" to username, "rating" to rating, "timeControl" to timeControl,
        "minRating" to minRating, "maxRating" to maxRating, "status" to status, "gameId" to gameId,
        "heartbeatMs" to heartbeatMs, "createdAt" to FieldValue.serverTimestamp(),
        "seenAt" to FieldValue.serverTimestamp(),
        "room" to room, "color" to color, "rated" to rated,
        "proposalId" to proposalId, "openToAny" to openToAny, "declined" to declined,
    )

    private fun DocumentSnapshot.toTicket(): MatchTicket? = runCatching {
        MatchTicket(
            uid = getString("uid") ?: id, username = getString("username") ?: "player",
            rating = getLong("rating")?.toInt() ?: return null, timeControl = getString("timeControl") ?: return null,
            minRating = getLong("minRating")?.toInt() ?: 0, maxRating = getLong("maxRating")?.toInt() ?: 9999,
            status = getString("status") ?: return null, gameId = getString("gameId"),
            heartbeatMs = getTimestamp("seenAt")?.toDate()?.time ?: getLong("heartbeatMs") ?: 0,
            room = getString("room"), color = getString("color"), rated = getBoolean("rated") ?: true,
            proposalId = getString("proposalId"), openToAny = getBoolean("openToAny") ?: false,
            declined = (get("declined") as? List<*>).orEmpty().filterIsInstance<String>(),
        )
    }.getOrNull()

    @Suppress("UNCHECKED_CAST")
    private fun DocumentSnapshot.toGame(): OnlineGame? {
        if (!exists()) return null
        return runCatching {
            OnlineGame(
                id = id,
                whiteUid = getString("whiteUid")!!, blackUid = getString("blackUid")!!,
                whiteName = getString("whiteName") ?: "White", blackName = getString("blackName") ?: "Black",
                whiteRating = getLong("whiteRating")?.toInt() ?: 1000, blackRating = getLong("blackRating")?.toInt() ?: 1000,
                timeControl = getString("timeControl") ?: TimeControl.BLITZ_3.id,
                startFen = getString("startFen") ?: Position.START_FEN,
                moves = (get("moves") as? List<String>).orEmpty(),
                whiteMs = getLong("whiteMs") ?: 0, blackMs = getLong("blackMs") ?: 0,
                status = getString("status") ?: OnlineGame.STATUS_ACTIVE,
                result = getString("result"), termination = getString("termination"), drawOfferBy = getString("drawOfferBy"),
                rated = getBoolean("rated") ?: true,
            )
        }.getOrNull()
    }

    private companion object {
        const val BOARD = "boardRating"
        const val TAG = "MrChessOnline"
        const val NET_TIMEOUT_MS = 15_000L
        const val NO_ANSWER = "The game server didn't answer. Check your internet connection and try again."
    }
}
