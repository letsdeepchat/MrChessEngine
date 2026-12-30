package com.mrchess.app.data

import com.mrchess.app.BuildConfig
import com.mrchess.core.importer.ChessComGames
import com.mrchess.core.importer.ImportException
import com.mrchess.core.importer.ImportRange
import com.mrchess.core.importer.LichessGames
import com.mrchess.core.importer.Platform
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.importer.playable
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.YearMonth
import java.time.ZoneOffset
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** One GET, read line by line. Tests put a fake in its place. */
fun interface LineHttp {
    /** Calls [onLine] for every line of a 200 reply. */
    suspend fun get(url: String, accept: String, onLine: suspend (String) -> Unit): Reply

    data class Reply(val code: Int, val retryAfterSec: Int? = null)
}

/** The User-Agent names the app and where its maker can be reached, as Chess.com asks of API clients. */
object UrlConnectionHttp : LineHttp {
    val USER_AGENT = "MrChessTrainer/${BuildConfig.VERSION_NAME} (Android; contact: ${BuildConfig.API_CONTACT})"

    override suspend fun get(url: String, accept: String, onLine: suspend (String) -> Unit): LineHttp.Reply = coroutineScope {
        val conn = URL(url).openConnection() as HttpURLConnection
        // A blocked read doesn't notice cancellation; closing the connection ends it.
        val closer = launch(Dispatchers.IO) { try { awaitCancellation() } finally { conn.disconnect() } }
        try {
            withContext(Dispatchers.IO) {
                conn.connectTimeout = 15_000
                conn.readTimeout = 30_000
                conn.setRequestProperty("User-Agent", USER_AGENT)
                conn.setRequestProperty("Accept", accept)
                val code = conn.responseCode
                if (code == 200) conn.inputStream.bufferedReader().useLines { lines -> for (l in lines) { ensureActive(); onLine(l) } }
                LineHttp.Reply(code, conn.getHeaderField("Retry-After")?.toIntOrNull())
            }
        } finally { closer.cancel() }
    }
}

/**
 * Finished public games of a player, newest first, from the two sites' read-only APIs. One request at a
 * time, as both ask; "too many requests" waits as long as the site says (Lichess: a full minute).
 */
class PublicGamesClient(private val http: LineHttp = UrlConnectionHttp, private val wait: suspend (Long) -> Unit = { delay(it) }) {
    /** [onStatus]: one line for the player; [onGames]: games ready to store, as they arrive. */
    suspend fun fetch(platform: Platform, user: String, range: ImportRange, onStatus: (String) -> Unit, onGames: suspend (List<PublicGame>) -> Unit) = try {
        when (platform) {
            Platform.CHESS_COM -> chessCom(user, range, onStatus, onGames)
            Platform.LICHESS -> lichess(user, range, onStatus, onGames)
        }
    } catch (e: IOException) {
        throw ImportException("The connection to ${platform.label} was lost. Check your internet and try again.")
    }

    private suspend fun chessCom(user: String, range: ImportRange, onStatus: (String) -> Unit, onGames: suspend (List<PublicGame>) -> Unit) {
        val months = range.month?.let(::listOf) ?: run {
            onStatus("Fetching archives…")
            parsed(Platform.CHESS_COM) { ChessComGames.months(body(ChessComGames.archivesUrl(user), Platform.CHESS_COM, user, onStatus)) }
        }
        var left = range.latest ?: Int.MAX_VALUE
        for (m in months) {
            if (left <= 0) break
            onStatus("Fetching ${ImportRange.monthLabel(m)}…")
            val json = body(ChessComGames.monthUrl(user, m), Platform.CHESS_COM, user, onStatus)
            val games = withContext(Dispatchers.Default) { parsed(Platform.CHESS_COM) { ChessComGames.games(json, user) }.asSequence().filter { it.playable() }.take(left).toList() }
            left -= games.size
            // In small steps, so the counter moves while a big month is stored.
            games.chunked(25).forEach { onGames(it) }
        }
    }

    private suspend fun lichess(user: String, range: ImportRange, onStatus: (String) -> Unit, onGames: suspend (List<PublicGame>) -> Unit) {
        onStatus("Fetching games…")
        val m = range.month?.let(YearMonth::parse)
        fun start(y: YearMonth) = y.atDay(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        val url = LichessGames.url(user, range.latest, m?.let(::start), m?.let { start(it.plusMonths(1)) - 1 })
        val batch = mutableListOf<PublicGame>()
        request(url, "application/x-ndjson", Platform.LICHESS, user, onStatus) { line ->
            LichessGames.game(line, user)?.takeIf { it.playable() }?.let(batch::add)
            if (batch.size >= 5) { onGames(batch.toList()); batch.clear() }
        }
        if (batch.isNotEmpty()) onGames(batch)
    }

    private suspend fun body(url: String, p: Platform, user: String, onStatus: (String) -> Unit) =
        buildString { request(url, "application/json", p, user, onStatus) { appendLine(it) } }

    private suspend fun request(url: String, accept: String, p: Platform, user: String, onStatus: (String) -> Unit, onLine: suspend (String) -> Unit) {
        for (attempt in 0 until ATTEMPTS) {
            val r = http.get(url, accept, onLine)
            when (r.code) {
                200 -> return
                404, 410 -> throw ImportException("${p.label} has no player called “$user”. Check the spelling.")
                429 -> {
                    if (attempt == ATTEMPTS - 1) break
                    val sec = if (p == Platform.LICHESS) maxOf(60, r.retryAfterSec ?: 0) else (r.retryAfterSec ?: (5 shl attempt))
                    onStatus("${p.label} is busy. Trying again in $sec s…")
                    wait(sec.coerceAtMost(300) * 1000L)
                }
                else -> throw ImportException("${p.label} answered with error ${r.code}. Please try again later.")
            }
        }
        throw ImportException("${p.label} is limiting requests right now. Please try again in a few minutes.")
    }

    private inline fun <T> parsed(p: Platform, block: () -> T): T = try {
        block()
    } catch (e: CancellationException) { throw e } catch (e: ImportException) { throw e } catch (e: IOException) { throw e } catch (e: Exception) {
        throw ImportException("${p.label} sent an answer this app can't read. Please try again later.")
    }

    private companion object { const val ATTEMPTS = 4 }
}
