package com.mrchess.core.importer

import com.mrchess.core.rules.Pgn
import com.mrchess.core.rules.Side
import com.mrchess.core.tv.Json

enum class Platform(val id: String, val label: String) {
    CHESS_COM("chesscom", "Chess.com"), LICHESS("lichess", "Lichess");

    companion object { fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: CHESS_COM }
}

/** One public game as stored on the phone. [id] is "platform:game id", so importing again never duplicates it. */
data class PublicGame(
    val id: String, val platform: Platform, val username: String, val url: String,
    val white: String, val black: String, val whiteRating: Int?, val blackRating: Int?,
    val result: String, val userSide: Side?, val timeClass: String, val timeControl: String,
    val endedAt: Long, val eco: String?, val opening: String?, val pgn: String,
) {
    val outcome: Outcome get() = when {
        result == "1/2-1/2" -> Outcome.DRAW
        userSide == null || result == "*" -> Outcome.UNKNOWN
        (result == "1-0") == (userSide == Side.WHITE) -> Outcome.WIN
        else -> Outcome.LOSS
    }
}

enum class Outcome(val label: String) { WIN("Win"), LOSS("Loss"), DRAW("Draw"), UNKNOWN("–") }

/** How much to import: the [latest] games, or everything of one [month] ("2026-11"). */
data class ImportRange(val latest: Int? = 25, val month: String? = null) {
    init { require(month == null || MONTH.matches(month)) { "Bad month $month" } }
    val label: String get() = month?.let(::monthLabel) ?: "Latest $latest games"

    companion object {
        private val MONTH = Regex("""\d{4}-(0[1-9]|1[0-2])""")
        private val NAMES = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
        val LATEST = listOf(25, 50, 100).map { ImportRange(it) }
        fun monthLabel(m: String) = "${NAMES[m.substring(5).toInt() - 1]} ${m.substring(0, 4)}"
        /** The [n] months up to [year]-[month], newest first. */
        fun months(year: Int, month: Int, n: Int): List<ImportRange> =
            (0 until n).map { val k = year * 12 + month - 1 - it; ImportRange(null, "%04d-%02d".format(java.util.Locale.ROOT, k / 12, k % 12 + 1)) }
    }
}

object Usernames {
    /** The name as typed, trimmed and checked, or null. Both sites use letters, digits, _ and - only, so nothing else reaches a URL. */
    fun clean(raw: String): String? = raw.trim().removePrefix("@").takeIf { VALID.matches(it) }
    private val VALID = Regex("[A-Za-z0-9][A-Za-z0-9_-]{1,29}")
}

/** What went wrong, in the player's words. */
class ImportException(message: String) : Exception(message)

/**
 * Chess.com Published-Data API (public, read-only, no account):
 *  - `GET /pub/player/{username}/games/archives`: monthly archive URLs, oldest first,
 *  - `GET /pub/player/{username}/games/{YYYY}/{MM}`: the finished games of one month.
 */
object ChessComGames {
    private const val HOST = "https://api.chess.com/pub/player"
    fun archivesUrl(user: String) = "$HOST/${user.lowercase()}/games/archives"
    fun monthUrl(user: String, month: String) = "$HOST/${user.lowercase()}/games/${month.replace('-', '/')}"

    /** Months with games, newest first. Built from the reply's year and month only, never fetched as given. */
    fun months(json: String): List<String> =
        ((Json.parse(json) as? Map<*, *>)?.get("archives") as? List<*>).orEmpty()
            .mapNotNull { ARCHIVE.find(it as? String ?: "")?.let { m -> "${m.groupValues[1]}-${m.groupValues[2]}" } }.distinct().sortedDescending()
    private val ARCHIVE = Regex("""/games/(\d{4})/(0[1-9]|1[0-2])$""")

    /** The standard-chess games of a month, newest first. */
    fun games(json: String, user: String): List<PublicGame> =
        ((Json.parse(json) as? Map<*, *>)?.get("games") as? List<*>).orEmpty()
            .mapNotNull { runCatching { game(it as Map<*, *>, user) }.getOrNull() }.sortedByDescending { it.endedAt }

    private fun game(o: Map<*, *>, user: String): PublicGame? {
        if (o.str("rules") != "chess") return null
        val pgn = o.str("pgn") ?: return null
        val w = o["white"] as Map<*, *>
        val b = o["black"] as Map<*, *>
        val url = o.str("url") ?: return null
        val white = w.str("username") ?: return null
        val black = b.str("username") ?: return null
        val result = when { w.str("result") == "win" -> "1-0"; b.str("result") == "win" -> "0-1"; else -> "1/2-1/2" }
        fun tag(name: String) = Regex("""\[$name "([^"]*)"]""").find(pgn)?.groupValues?.get(1)
        return PublicGame(
            "${Platform.CHESS_COM.id}:${url.substringAfter("/game/").replace('/', '-')}", Platform.CHESS_COM, user.lowercase(), url, white, black, w.int("rating"), b.int("rating"), result,
            sideOf(user, white, black), o.str("time_class") ?: "", o.str("time_control") ?: "",
            (o.long("end_time") ?: 0) * 1000, tag("ECO"), tag("ECOUrl")?.let(::openingName), pgn,
        )
    }

    /** ".../openings/Italian-Game-Two-Knights-Defense-4.Ng5" → "Italian Game Two Knights Defense"; "Alapin-Sicilian-Defense...6.cxd4-b6" → "Alapin Sicilian Defense". */
    internal fun openingName(ecoUrl: String): String? =
        ecoUrl.substringAfterLast('/').substringBefore("...").split('-').takeWhile { p -> p.isNotEmpty() && !p[0].isDigit() }.joinToString(" ").ifBlank { null }
}

/** Lichess game export: `GET /api/games/user/{username}` as ndjson, one game a line, newest first. */
object LichessGames {
    fun url(user: String, max: Int?, sinceMs: Long? = null, untilMs: Long? = null) = buildString {
        append("https://lichess.org/api/games/user/$user?pgnInJson=true&opening=true&clocks=false&evals=false&moves=true")
        append("&perfType=ultraBullet,bullet,blitz,rapid,classical,correspondence")
        max?.let { append("&max=$it") }
        sinceMs?.let { append("&since=$it") }
        untilMs?.let { append("&until=$it") }
    }

    /** One line, or null for variants, unfinished games and anything unreadable. */
    fun game(line: String, user: String): PublicGame? = runCatching {
        val o = Json.parse(line) as Map<*, *>
        val id = o.str("id")!!
        if (o.str("variant") != "standard") return null
        val status = o.str("status")
        if (status in NO_RESULT) return null
        val players = o["players"] as Map<*, *>
        fun name(p: Map<*, *>?) = (p?.get("user") as? Map<*, *>)?.str("name") ?: p?.int("aiLevel")?.let { "Stockfish level $it" } ?: "Anonymous"
        val w = players["white"] as? Map<*, *>
        val b = players["black"] as? Map<*, *>
        val clock = o["clock"] as? Map<*, *>
        val opening = o["opening"] as? Map<*, *>
        val speed = o.str("speed") ?: ""
        PublicGame(
            "${Platform.LICHESS.id}:$id", Platform.LICHESS, user.lowercase(), "https://lichess.org/$id", name(w), name(b), w?.int("rating"), b?.int("rating"),
            when (o.str("winner")) { "white" -> "1-0"; "black" -> "0-1"; else -> "1/2-1/2" }, sideOf(user, name(w), name(b)),
            when (speed) { "ultraBullet" -> "bullet"; "correspondence" -> "daily"; else -> speed },
            clock?.let { "${it.int("initial")}+${it.int("increment")}" } ?: "-",
            o.long("lastMoveAt") ?: o.long("createdAt") ?: 0, opening?.str("eco"), opening?.str("name"), o.str("pgn")!!,
        )
    }.getOrNull()

    private val NO_RESULT = setOf("created", "started", "aborted", "noStart", "unknownFinish")
}

/** False when the moves can't be replayed: such a game is left out instead of failing later in Review. */
fun PublicGame.playable(): Boolean = runCatching { Pgn.parse(pgn).positions.size > 1 }.getOrDefault(false)

private fun sideOf(user: String, white: String, black: String): Side? = when {
    white.equals(user, ignoreCase = true) -> Side.WHITE
    black.equals(user, ignoreCase = true) -> Side.BLACK
    else -> null
}

private fun Map<*, *>.str(k: String) = this[k] as? String
private fun Map<*, *>.int(k: String) = (this[k] as? Number)?.toInt()
private fun Map<*, *>.long(k: String) = (this[k] as? Number)?.toLong()
