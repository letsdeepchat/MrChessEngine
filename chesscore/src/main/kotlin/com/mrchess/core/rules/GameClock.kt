package com.mrchess.core.rules

/** Time controls of a Two Player game. Untimed is no clock at all. */
enum class ClockPreset(val id: String, val group: String, val baseMs: Long, val incrementMs: Long) {
    BLITZ_3_2("3+2", "Blitz", 180_000, 2_000), BLITZ_5_0("5+0", "Blitz", 300_000, 0),
    RAPID_10_0("10+0", "Rapid", 600_000, 0), RAPID_15_10("15+10", "Rapid", 900_000, 10_000),
    CLASSICAL_30_0("30+0", "Classical", 1_800_000, 0);

    val label: String get() = "$group $id"
    /** Value of the PGN TimeControl tag. */
    val pgn: String get() = if (incrementMs == 0L) "${baseMs / 1000}" else "${baseMs / 1000}+${incrementMs / 1000}"

    companion object {
        val DEFAULT = RAPID_10_0
        fun byId(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/**
 * The chess clock of one local game: immutable, with every reading taken from a monotonic clock
 * (`elapsedRealtime` in the app) that the caller passes in. White's time starts with White's first
 * move, so nobody loses time while the players sit down. [moved] adds the increment and starts the
 * other side in one step. The times before every half-move are kept, so a take-back gives them back.
 */
class GameClock private constructor(
    val preset: ClockPreset,
    /** Time left before half-move i, as White to Black. The last entry belongs to the side to move. */
    private val turns: List<Pair<Long, Long>>,
    val toMove: Side,
    /** Since when the side to move is using its time; null while the clock stands still. */
    private val since: Long?,
) {
    constructor(preset: ClockPreset, toMove: Side = Side.WHITE) : this(preset, listOf(preset.baseMs to preset.baseMs), toMove, null)

    /** Half-moves played on this clock. */
    val plies: Int get() = turns.size - 1
    val running: Boolean get() = since != null

    fun left(side: Side, now: Long): Long {
        val base = turns.last().let { if (side == Side.WHITE) it.first else it.second }
        return if (side == toMove && since != null) (base - (now - since)).coerceAtLeast(0) else base
    }

    fun flagged(now: Long): Boolean = left(toMove, now) <= 0

    /** The side to move has moved. The very first move is free: no time used, no increment. */
    fun moved(now: Long): GameClock {
        val after = left(toMove, now) + if (plies == 0) 0 else preset.incrementMs
        val t = turns.last()
        return GameClock(preset, turns + if (toMove == Side.WHITE) t.copy(first = after) else t.copy(second = after), toMove.opposite, now)
    }

    fun paused(now: Long): GameClock {
        if (since == null) return this
        val l = left(toMove, now)
        val t = turns.last()
        return GameClock(preset, turns.dropLast(1) + if (toMove == Side.WHITE) t.copy(first = l) else t.copy(second = l), toMove, null)
    }

    /** Goes on from exactly the time that was left. Before the first move there is nothing to start. */
    fun resumed(now: Long): GameClock = if (since != null || plies == 0) this else GameClock(preset, turns, toMove, now)

    /** Take-back to [ply] half-moves: both sides have again what they had when that position came up. */
    fun backTo(ply: Int, now: Long): GameClock {
        if (ply >= plies) return this
        val p = ply.coerceAtLeast(0)
        return GameClock(preset, turns.take(p + 1), if ((plies - p) % 2 == 0) toMove else toMove.opposite, if (p == 0) null else since?.let { now })
    }

    /** All times as text, standing still at [now], for [decode] after the app was closed. */
    fun encode(now: Long): String = paused(now).let { c -> "${preset.id};${toMove.name};" + c.turns.joinToString(",") { "${it.first}:${it.second}" } }

    companion object {
        fun decode(text: String): GameClock? = runCatching {
            val (id, side, times) = text.split(';')
            GameClock(ClockPreset.byId(id)!!, times.split(',').map { t -> t.split(':').let { it[0].toLong() to it[1].toLong() } }, Side.valueOf(side), null)
        }.getOrNull()

        /** "9:58", "1:02:03", and tenths under ten seconds: "0:07.4". Rounded up, so 0:00 means out of time. */
        fun format(ms: Long): String {
            if (ms <= 0) return "0:00"
            if (ms < 10_000) { val t = (ms + 99) / 100; return if (t >= 100) "0:10" else "0:0${t / 10}.${t % 10}" }
            val s = (ms + 999) / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, s / 60 % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }

        /** Tags for a game that ended on time: a win, or a draw when the other side has only its king. */
        fun timeoutTags(loser: Side, position: Position): Map<String, String> {
            val winner = loser.opposite
            val bare = (0 until 64).none { sq -> position[sq]?.let { it.side == winner && it.type != PieceType.KING } == true }
            return if (bare) mapOf("Result" to GameResult.DRAW.pgn, "Termination" to "${loser.label} ran out of time, ${winner.label} has only the king")
            else mapOf("Result" to (if (winner == Side.WHITE) GameResult.WHITE_WINS else GameResult.BLACK_WINS).pgn, "Termination" to "${loser.label} lost on time")
        }
    }
}
