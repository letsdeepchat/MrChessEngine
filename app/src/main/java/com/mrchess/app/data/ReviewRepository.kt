package com.mrchess.app.data

import android.content.Context
import com.mrchess.core.profile.GameCategory
import com.mrchess.core.review.GamePhase
import com.mrchess.core.review.GameSummary
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.rules.Side
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Pgn
import com.mrchess.core.sync.CloudGameRecord
import com.mrchess.core.sync.CloudSync
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import org.json.JSONArray
import java.io.File
import java.util.UUID

/**
 * Offline-first review history. Room is the source of truth; when a cloud account is signed
 * in, new or changed games are pushed and remote games are merged back (deduplicated by id).
 *
 * Saving never waits for the network: the cloud push runs in the background, is skipped while
 * offline, and catches up when a connection comes back. (Firestore only completes a write once
 * the server confirms it, so awaiting it offline used to hang the save.)
 */
class ReviewRepository(private val context: Context, val cloud: CloudSync) {
    private val dao by lazy { ReviewDatabase.get(context).games() }
    private val background = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val syncLock = Mutex()

    init {
        if (cloud.available) Connectivity.onOnline(context) { requestSync() }
    }

    val games: Flow<List<GameRecordEntity>> = dao.observeAll()

    /**
     * Inserts or updates a game; returns its id. Accuracy, badges, move points, predictions,
     * opening and skills come from the timeline's annotations. [userRating] is the player's rating
     * after a rated online game.
     */
    suspend fun save(t: GameTimeline, mode: String, id: String? = null, userRating: Int? = null): String = withContext(Dispatchers.IO) {
        val recId = id ?: UUID.randomUUID().toString()
        val existing = id?.let { dao.get(it) }
        val summary = GameSummary.of(t.nodes.map { it.mover to it.annotation })
        val game = t.toGame()
        val white = t.tags["White"] ?: "White"
        val black = t.tags["Black"] ?: "Black"
        val opponent = when {
            white == "You" -> black
            black == "You" -> white
            else -> "$white vs $black"
        }
        val e = GameRecordEntity(
            id = recId,
            pgn = game.toPgn(),
            initialFen = t.startFen,
            mode = mode,
            opponentLabel = opponent,
            title = "$white vs $black",
            result = game.result.pgn,
            whiteAccuracy = summary.accuracyWhite ?: existing?.whiteAccuracy,
            blackAccuracy = summary.accuracyBlack ?: existing?.blackAccuracy,
            moveClassificationsJson = JSONArray(t.nodes.map { it.annotation?.quality?.name ?: "" }).toString(),
            timestamp = existing?.timestamp ?: System.currentTimeMillis(),
            isSynced = false,
        ).withStats(t, mode, summary, userRating ?: existing?.userRating)
        dao.upsert(e)
        requestSync()
        recId
    }

    suspend fun load(id: String): GameTimeline? = withContext(Dispatchers.IO) {
        dao.get(id)?.let { runCatching { GameTimeline.fromGame(Pgn.parse(it.pgn), atEnd = false) }.getOrNull() }
    }

    suspend fun delete(id: String, alsoCloud: Boolean = true) = withContext(Dispatchers.IO) {
        dao.delete(id)
        if (alsoCloud && cloudReady()) background.launch { runCatching { withTimeout(CLOUD_TIMEOUT_MS) { cloud.delete(id) } } }
    }

    /** "Clear History": local only, or local and cloud. */
    suspend fun clear(alsoCloud: Boolean) = withContext(Dispatchers.IO) {
        dao.clear()
        if (alsoCloud && cloudReady()) background.launch { runCatching { withTimeout(CLOUD_TIMEOUT_MS) { cloud.deleteAll() } } }
    }

    private fun cloudReady() = cloud.available && cloud.account.value != null && Connectivity.isOnline(context)

    /** Starts a background sync if signed in and online; returns at once. */
    fun requestSync() {
        if (!cloudReady()) return
        background.launch { runCatching { sync() } }
    }

    /**
     * Push unsynced games and merge remote ones. Succeeds at once when signed out; fails fast
     * (without touching the network) when offline, and gives up after [CLOUD_TIMEOUT_MS].
     */
    suspend fun sync(): Result<Unit> = withContext(Dispatchers.IO) {
        if (!cloud.available || cloud.account.value == null) return@withContext Result.success(Unit)
        if (!Connectivity.isOnline(context)) return@withContext Result.failure(IllegalStateException(Connectivity.OFFLINE_MESSAGE))
        syncLock.withLock {
            runCatching {
                withTimeout(CLOUD_TIMEOUT_MS) {
                    val local = dao.unsynced()
                    if (local.isNotEmpty()) {
                        cloud.push(local.map { it.toCloud() })
                        dao.markSynced(local.map { it.id })
                    }
                    val remote = cloud.pull()
                    val merged = remote.filter { r -> dao.get(r.id)?.let { it.timestamp < r.timestamp || it.isSynced } ?: true }
                    if (merged.isNotEmpty()) dao.upsertAll(merged.map { it.toEntity() })
                }
            }.recoverCatching { e ->
                throw if (e is kotlinx.coroutines.TimeoutCancellationException) IllegalStateException("The cloud did not answer in time. Your games are safe on this phone and will sync later.", e) else e
            }
        }
    }

    /** One-time import of games saved as PGN files by earlier versions. */
    suspend fun migrateLegacyPgnFiles() = withContext(Dispatchers.IO) {
        val dir = File(context.filesDir, "games")
        dir.listFiles { f -> f.extension == "pgn" }.orEmpty().forEach { f ->
            runCatching {
                val g = Pgn.parse(f.readText())
                save(GameTimeline.fromGame(g), mode = "PLAY_AI")
                f.delete()
            }
        }
    }

    /** Profile statistics of a game: category, the player's side, points, predictions, opening, skills. */
    private fun GameRecordEntity.withStats(t: GameTimeline, mode: String, summary: GameSummary, userRating: Int?): GameRecordEntity {
        val userSide = Side.entries.firstOrNull { t.tags[if (it == Side.WHITE) "White" else "Black"] in setOf("You", "Player 1") }
        val sheet = MovePoints.sheet(t.nodes)
        val opening = runCatching { OpeningTracker.ofGame(t) }.getOrNull()
        val skills = userSide?.let { side ->
            buildMap {
                GamePhase.entries.forEach { ph -> summary.phase(side, ph)?.let { put(ph.name.lowercase(), it.accuracy) } }
                summary.tactics[side]?.let { put("tactics", it.accuracy) }
                summary.strategy[side]?.let { put("strategy", it.accuracy) }
            }
        }.orEmpty()
        val opponentElo = userSide?.let { t.tags[if (it == Side.WHITE) "BlackElo" else "WhiteElo"]?.toIntOrNull() }
            ?: Regex("""(\d{3,4})""").find(opponentLabel)?.value?.toIntOrNull()?.takeIf { mode == "PLAY_AI" }
        return copy(
            category = GameCategory.of(mode, t.tags["Event"]).id,
            userSide = userSide?.let { if (it == Side.WHITE) "w" else "b" },
            whitePoints = sheet.white.movePoints, blackPoints = sheet.black.movePoints,
            whiteBonus = sheet.white.bonus, blackBonus = sheet.black.bonus,
            whiteGuesses = sheet.white.guesses, whiteCorrect = sheet.white.correct,
            blackGuesses = sheet.black.guesses, blackCorrect = sheet.black.correct,
            eco = opening?.eco, openingName = opening?.name,
            opponentRating = opponentElo, userRating = userRating,
            skillsJson = if (skills.isEmpty()) null else JsonMaps.encode(skills),
        )
    }

    private fun GameRecordEntity.toCloud() = CloudGameRecord(
        id, pgn, initialFen, mode, opponentLabel, title, result, whiteAccuracy, blackAccuracy, moveClassificationsJson, timestamp,
        extras = mapOf(
            "category" to category, "userSide" to userSide, "whitePoints" to whitePoints, "blackPoints" to blackPoints,
            "whiteBonus" to whiteBonus, "blackBonus" to blackBonus, "whiteGuesses" to whiteGuesses, "whiteCorrect" to whiteCorrect,
            "blackGuesses" to blackGuesses, "blackCorrect" to blackCorrect, "eco" to eco, "openingName" to openingName,
            "opponentRating" to opponentRating, "userRating" to userRating, "skillsJson" to skillsJson,
        ),
    )

    /** Documents written by 1.14 / 1.15 have no points fields: null points are derived from the classifications. */
    private fun CloudGameRecord.toEntity(): GameRecordEntity {
        fun str(k: String) = extras[k] as? String
        fun int(k: String) = (extras[k] as? Number)?.toInt()
        return GameRecordEntity(
            id, pgn, initialFen, mode, opponentLabel, title, result, whiteAccuracy, blackAccuracy, moveClassificationsJson, timestamp, isSynced = true,
            category = str("category"), userSide = str("userSide"), whitePoints = int("whitePoints"), blackPoints = int("blackPoints"),
            whiteBonus = int("whiteBonus") ?: 0, blackBonus = int("blackBonus") ?: 0,
            whiteGuesses = int("whiteGuesses") ?: 0, whiteCorrect = int("whiteCorrect") ?: 0,
            blackGuesses = int("blackGuesses") ?: 0, blackCorrect = int("blackCorrect") ?: 0,
            eco = str("eco"), openingName = str("openingName"), opponentRating = int("opponentRating"), userRating = int("userRating"),
            skillsJson = str("skillsJson"),
        )
    }

    companion object {
        private const val CLOUD_TIMEOUT_MS = 25_000L

        /** Loads the Firebase implementation if this build includes it (see app/build.gradle.kts). */
        fun createCloudSync(context: Context): CloudSync = runCatching {
            if (!com.mrchess.app.BuildConfig.CLOUD_SYNC) return CloudSync.Disabled
            // Must be the *web* client (type 3), never the Android client (type 1).
            val res = context.resources.getIdentifier("default_web_client_id", "string", context.packageName)
            val webClientId = (if (res != 0) context.getString(res) else "").ifBlank { com.mrchess.app.BuildConfig.WEB_CLIENT_ID }
            if (webClientId.isBlank()) return CloudSync.Disabled
            val cls = Class.forName("com.mrchess.cloudsync.FirebaseCloudSync")
            cls.getConstructor(Context::class.java, String::class.java)
                .newInstance(context, webClientId) as CloudSync
        }.getOrDefault(CloudSync.Disabled)
    }
}
