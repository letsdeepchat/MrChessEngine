package com.mrchess.core.tv

import com.mrchess.core.engine.Score
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

/**
 * Lichess TV over the public, unauthenticated API (https://lichess.org/api#tag/TV):
 *  - `GET /api/tv/{channel}?nb=N` (ndjson): the best ongoing games of a channel,
 *  - `GET /api/tv/{channel}/feed` (ndjson): the featured game, switching to the next one when it ends,
 *  - `GET /api/stream/game/{id}` (ndjson): one game's positions and moves as they are played.
 * Only parsing lives here (pure Kotlin, unit-tested); the app does the HTTP.
 */
enum class TvChannel(val key: String, val label: String) {
    BULLET("bullet", "Bullet"),
    BLITZ("blitz", "Blitz"),
    RAPID("rapid", "Rapid"),
    CLASSICAL("classical", "Classical");

    companion object {
        fun byKey(k: String?) = entries.firstOrNull { it.key == k }
    }
}

data class TvPlayer(val name: String, val title: String? = null, val rating: Int? = null) {
    /** "GM Magnus (3200)" */
    val display: String get() = listOfNotNull(title, name).joinToString(" ") + (rating?.let { " ($it)" } ?: "")
}

/** One ongoing game in a channel's list. */
data class TvGame(val id: String, val white: TvPlayer, val black: TvPlayer) {
    val topRating: Int get() = maxOf(white.rating ?: 0, black.rating ?: 0)
}

/** What a spectator sees: the position, the last move and both clocks (seconds, at [receivedAtMs]). */
data class TvFrame(
    val position: Position,
    val lastMove: Move?,
    val whiteClock: Int?,
    val blackClock: Int?,
    val receivedAtMs: Long,
    /** White's view of the evaluation, when the stream sends one; usually it doesn't and the phone's engine works it out. */
    val eval: Score? = null,
) {
    /** Remaining seconds for [side], counting down for the side to move. */
    fun clock(side: Side, nowMs: Long): Int? {
        val base = if (side == Side.WHITE) whiteClock else blackClock
        base ?: return null
        if (position.sideToMove != side) return base
        return (base - ((nowMs - receivedAtMs) / 1000L).toInt()).coerceAtLeast(0)
    }
}

/** One parsed line of a feed or game stream. */
sealed interface TvEvent {
    /** A (new) game starts: who plays, which side is at the bottom, and its current frame. */
    data class Start(val gameId: String, val white: TvPlayer, val black: TvPlayer, val orientation: Side, val frame: TvFrame?) : TvEvent
    data class Update(val frame: TvFrame) : TvEvent
    /** The streamed game ended ([status] e.g. "mate", "resign", "outoftime"; [winner] may be null for a draw). */
    data class End(val status: String, val winner: Side?) : TvEvent
}

object LichessTv {
    const val HOST = "https://lichess.org"
    fun gamesUrl(c: TvChannel, nb: Int = 12) = "$HOST/api/tv/${c.key}?nb=$nb&moves=false&pgnInJson=false&clocks=false&opening=false"
    fun feedUrl(c: TvChannel) = "$HOST/api/tv/${c.key}/feed"
    fun gameStreamUrl(id: String) = "$HOST/api/stream/game/$id"

    private val finished = setOf("mate", "resign", "stalemate", "timeout", "draw", "outoftime", "cheat", "noStart", "aborted", "variantEnd", "insufficientMaterialClaim", "unknownFinish")

    /** One ndjson line of `/api/tv/{channel}` (game export format). */
    fun parseGameLine(line: String): TvGame? {
        val o = Json.parse(line) as? Map<*, *> ?: return null
        val id = o.str("id") ?: return null
        val players = o.obj("players") ?: return null
        return TvGame(id, player(players.obj("white")), player(players.obj("black")))
    }

    private fun player(o: Map<*, *>?): TvPlayer {
        val u = o?.obj("user")
        val name = u?.str("name") ?: o?.obj("aiLevel")?.let { "Stockfish" } ?: o?.int("aiLevel")?.let { "Stockfish level $it" } ?: "Anonymous"
        return TvPlayer(name, u?.str("title"), o?.int("rating"))
    }

    /**
     * One ndjson line of a TV feed (`{"t":"featured"|"fen","d":{…}}`) or of `/api/stream/game/{id}`
     * (first a game object, then `{"fen","lm","wc","bc"}` per move). Unknown lines give null.
     */
    fun parseEvent(line: String, nowMs: Long): TvEvent? {
        if (line.isBlank()) return null
        val o = runCatching { Json.parse(line) }.getOrNull() as? Map<*, *> ?: return null
        val t = o.str("t")
        val d = o.obj("d")
        if (t == "featured" && d != null) {
            val players = d["players"] as? List<*> ?: emptyList<Any>()
            fun side(color: String): TvPlayer {
                val p = players.firstOrNull { (it as? Map<*, *>)?.str("color") == color } as? Map<*, *>
                return player(p)
            }
            val clocks = players.mapNotNull { it as? Map<*, *> }.associate { it.str("color") to it.int("seconds") }
            val frame = d.str("fen")?.let { frame(it, d.str("lm"), clocks["white"], clocks["black"], nowMs) }
            return TvEvent.Start(d.str("id") ?: "", side("white"), side("black"), if (d.str("orientation") == "black") Side.BLACK else Side.WHITE, frame)
        }
        if (t == "fen" && d != null) {
            val f = frame(d.str("fen") ?: return null, d.str("lm"), d.int("wc"), d.int("bc"), nowMs, eval(d)) ?: return null
            return TvEvent.Update(f)
        }
        if (t != null) return null
        // Game stream. The first message describes the game.
        if (o.containsKey("id") && o.containsKey("players")) {
            val players = o.obj("players")
            val fen = o.str("fen")
            val frame = fen?.let { frame(it, o.str("lastMove"), o.int("wc"), o.int("bc"), nowMs) }
            val status = (o["status"] as? Map<*, *>)?.str("name") ?: o.str("status")
            if (frame == null && status != null && status in finished) return TvEvent.End(status, winner(o.str("winner")))
            return TvEvent.Start(o.str("id")!!, player(players?.obj("white")), player(players?.obj("black")), Side.WHITE, frame)
        }
        if (o.containsKey("fen")) {
            val f = frame(o.str("fen")!!, o.str("lm"), o.int("wc"), o.int("bc"), nowMs, eval(o)) ?: return null
            return TvEvent.Update(f)
        }
        val status = (o["status"] as? Map<*, *>)?.str("name") ?: o.str("status")
        if (status != null && status in finished) return TvEvent.End(status, winner(o.str("winner")))
        return null
    }

    /** `"eval":{"cp":34}` or `{"mate":-3}`, from White's side. */
    private fun eval(o: Map<*, *>): Score? = o.obj("eval")?.let { e -> e.int("mate")?.let { Score(mate = it) } ?: e.int("cp")?.let { Score(cp = it) } }

    private fun winner(w: String?) = when (w) { "white" -> Side.WHITE; "black" -> Side.BLACK; else -> null }

    /** Lichess sends a FEN that may hold only the placement and side to move; the board fills in the rest. */
    fun frame(fen: String, lm: String?, wc: Int?, bc: Int?, nowMs: Long, eval: Score? = null): TvFrame? {
        val pos = runCatching { Position.fromFen(fen) }.getOrNull() ?: return null
        val move = lm?.takeIf { it.length in 4..5 }?.let { runCatching { Move.fromUci(it) }.getOrNull() }
        return TvFrame(pos, move?.let { normaliseCastle(it, pos) }, wc, bc, nowMs, eval)
    }

    /** Lichess may write castling as king-takes-rook (e1h1); the board highlights the king's real square. */
    private fun normaliseCastle(m: Move, after: Position): Move {
        val king = after[m.to]
        if (king != null) return m
        val uci = m.uci
        val fixed = when (uci) { "e1h1" -> "e1g1"; "e1a1" -> "e1c1"; "e8h8" -> "e8g8"; "e8a8" -> "e8c8"; else -> return m }
        return Move.fromUci(fixed)
    }

    /** "GM" before the name for titled players, ratings in brackets, a dash between: list item text. */
    fun describe(g: TvGame) = "${g.white.display} vs ${g.black.display}"

    /** "1:05" / "12:30" / "1:02:03" */
    fun formatClock(sec: Int): String {
        val h = sec / 3600; val m = sec % 3600 / 60; val s = sec % 60
        return if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
    }
}

private fun Map<*, *>.str(k: String) = this[k] as? String
private fun Map<*, *>.int(k: String) = (this[k] as? Number)?.toInt()
private fun Map<*, *>.obj(k: String) = this[k] as? Map<*, *>

/** Minimal JSON reader (objects → Map, arrays → List, numbers → Long/Double) for the TV messages. */
object Json {
    fun parse(s: String): Any? = Reader(s).run { val v = value(); ws(); require(i == s.length) { "Trailing data" }; v }

    private class Reader(val s: String) {
        var i = 0
        fun ws() { while (i < s.length && s[i].isWhitespace()) i++ }
        fun value(): Any? {
            ws()
            require(i < s.length) { "Unexpected end" }
            return when (val c = s[i]) {
                '{' -> obj()
                '[' -> arr()
                '"' -> str()
                't' -> lit("true", true)
                'f' -> lit("false", false)
                'n' -> lit("null", null)
                else -> if (c == '-' || c.isDigit()) num() else throw IllegalArgumentException("Bad JSON at $i")
            }
        }
        fun lit(w: String, v: Any?): Any? { require(s.startsWith(w, i)) { "Bad literal at $i" }; i += w.length; return v }
        fun num(): Any {
            val st = i
            while (i < s.length && (s[i].isDigit() || s[i] in "+-.eE")) i++
            val t = s.substring(st, i)
            return t.toLongOrNull() ?: t.toDouble()
        }
        fun str(): String {
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                require(i < s.length) { "Unterminated string" }
                val c = s[i++]
                when (c) {
                    '"' -> return sb.toString()
                    '\\' -> {
                        val e = s[i++]
                        when (e) {
                            'n' -> sb.append('\n'); 't' -> sb.append('\t'); 'r' -> sb.append('\r'); 'b' -> sb.append('\b'); 'f' -> sb.append('\u000C')
                            'u' -> { sb.append(s.substring(i, i + 4).toInt(16).toChar()); i += 4 }
                            else -> sb.append(e)
                        }
                    }
                    else -> sb.append(c)
                }
            }
        }
        fun obj(): Map<String, Any?> {
            i++
            val m = LinkedHashMap<String, Any?>()
            ws()
            if (s[i] == '}') { i++; return m }
            while (true) {
                ws(); require(s[i] == '"') { "Expected key at $i" }
                val k = str(); ws(); require(s[i] == ':') { "Expected : at $i" }; i++
                m[k] = value(); ws()
                when (s[i++]) { ',' -> continue; '}' -> return m; else -> throw IllegalArgumentException("Bad object at ${i - 1}") }
            }
        }
        fun arr(): List<Any?> {
            i++
            val l = ArrayList<Any?>()
            ws()
            if (s[i] == ']') { i++; return l }
            while (true) {
                l += value(); ws()
                when (s[i++]) { ',' -> continue; ']' -> return l; else -> throw IllegalArgumentException("Bad array at ${i - 1}") }
            }
        }
    }
}
