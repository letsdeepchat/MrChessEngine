package com.mrchess.core.learn

import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

/**
 * Progress on one opening line trained from one side.
 * @property completions runs played to the end of the line
 * @property cleanRuns runs completed without a single wrong try
 * @property bestMisses fewest wrong tries in a completed run
 */
data class LineProgress(
    val completions: Int = 0,
    val cleanRuns: Int = 0,
    val bestMisses: Int? = null,
    val lastPracticedAt: Long = 0,
) {
    /** 0–3 stars: completed once, completed cleanly, completed cleanly three times. */
    val mastery: Int get() = when {
        cleanRuns >= 3 -> 3
        cleanRuns >= 1 -> 2
        completions >= 1 -> 1
        else -> 0
    }

    fun merge(o: LineProgress) = LineProgress(
        completions = maxOf(completions, o.completions),
        cleanRuns = maxOf(cleanRuns, o.cleanRuns),
        bestMisses = listOfNotNull(bestMisses, o.bestMisses).minOrNull(),
        lastPracticedAt = maxOf(lastPracticedAt, o.lastPracticedAt),
    )
}

/**
 * An opening the player added: name, optional variation / ECO / notes, and the moves (UCI from
 * the start position). Deleting keeps a tombstone ([deleted]) so the delete also syncs.
 */
data class CustomOpening(
    val id: String,
    val side: Side,
    val name: String,
    val variation: String = "",
    val eco: String = "",
    val notes: String = "",
    val moves: List<String> = emptyList(),
    val createdAt: Long = 0,
    val updatedAt: Long = 0,
    val deleted: Boolean = false,
) {
    val title: String get() = if (variation.isBlank()) name else "$name: $variation"

    /** The opening as a drill line; its progress key is "custom:<id>". */
    fun toLine(): OpeningLine = OpeningLine(
        "custom:$id", title, eco.ifBlank { "—" }, moves,
        notes.ifBlank { "Your own line. Play every move of your side from memory." }, side, "My Openings",
    )
}

/** Turns typed or pasted opening moves into legal UCI moves. */
object OpeningMoves {
    private val NOISE = Regex("""\{[^}]*}|\([^)]*\)|\[[^\]]*]|\$\d+""")
    private val RESULT = setOf("1-0", "0-1", "1/2-1/2", "*")

    /**
     * Parses SAN or PGN move text ("1. e4 e5 2. Nf3 Nc6", "e4 e5 Nf3", PGN with tags/comments) or
     * UCI ("e2e4 e7e5"). Every move is checked for legality; the error names the first bad one.
     */
    fun parse(text: String): Result<List<String>> = runCatching {
        val tokens = text.replace(NOISE, " ").split(Regex("\\s+"))
            .map { it.trim().replace(Regex("^\\d+\\.+"), "") }
            .filter { it.isNotEmpty() && it !in RESULT && !it.matches(Regex("\\d+\\.*")) }
        require(tokens.isNotEmpty()) { "Enter at least one move, e.g. 1. e4 e5 2. Nf3" }
        var p = Position.start()
        tokens.mapIndexed { i, tok ->
            val moveNo = i / 2 + 1
            val label = "$moveNo${if (i % 2 == 0) "." else "..."} $tok"
            val m = runCatching { p.parseSan(tok) }.getOrNull()
                ?: runCatching { Move.fromUci(tok.lowercase()) }.getOrNull()?.takeIf { p.isLegal(it) }
                ?: throw IllegalArgumentException("$label is not a legal move here.")
            p = p.play(m)
            m.uci
        }
    }

    fun toSan(moves: List<String>): List<String> = Position.start().uciLineToSan(moves)
}

/**
 * Everything the Learn tab remembers for one account: completed lessons, where each journey was
 * left, opening line mastery and the player's own openings. Immutable; merge-safe for cloud sync
 * (union of completions, newest "last lesson" per journey, best counters per line, newest edit
 * per custom opening).
 */
data class LearnProgress(
    /** Lesson key ("chapterId/lessonId") → when it was first completed. */
    val completed: Map<String, Long> = emptyMap(),
    /** Journey id → key of the lesson last opened there, with the time it was opened. */
    val lastLesson: Map<String, Pair<String, Long>> = emptyMap(),
    /** "lineId@w" / "lineId@b" → progress. */
    val lines: Map<String, LineProgress> = emptyMap(),
    val custom: Map<String, CustomOpening> = emptyMap(),
    /** Last local change (for sync status). */
    val updatedAt: Long = 0,
    /** "Reset Learn progress": lessons and lines finished up to then no longer count, on any device. */
    val resetAt: Long = 0,
) {
    fun isDone(key: String) = key in completed

    fun complete(key: String, now: Long): LearnProgress =
        if (key in completed) this else copy(completed = completed + (key to now), updatedAt = now)

    /** Every lesson and line back to not started; the player's own openings stay. */
    fun reset(now: Long): LearnProgress = copy(completed = emptyMap(), lastLesson = emptyMap(), lines = emptyMap(), updatedAt = now, resetAt = now)

    fun touch(track: LearnTrack, key: String, now: Long): LearnProgress =
        copy(lastLesson = lastLesson + (track.id to (key to now)), updatedAt = now)

    fun chapterDone(c: Chapter): Int = c.keys.count { it in completed }
    fun chapterComplete(c: Chapter): Boolean = chapterDone(c) == c.lessons.size

    /**
     * Where "Continue" leads in a journey: the first unfinished lesson at or after the lesson last
     * opened, else the first unfinished lesson of the journey; null once everything is done. Only
     * sections that are [open] count.
     */
    fun nextLesson(track: LearnTrack, open: (Chapter) -> Boolean = { true }): Pair<Chapter, Lesson>? {
        val all = Curriculum.chapters(track).filter(open).flatMap { c -> c.lessons.map { c to it } }
        val last = lastLesson[track.id]?.first
        val from = all.indexOfFirst { (c, l) -> c.key(l) == last }.coerceAtLeast(0)
        return (all.drop(from) + all.take(from)).firstOrNull { (c, l) -> c.key(l) !in completed }
    }

    fun trackDone(track: LearnTrack): Pair<Int, Int> {
        val keys = Curriculum.chapters(track).flatMap { it.keys }
        return keys.count { it in completed } to keys.size
    }

    // ------------------------------------------------------------------ openings

    fun line(lineId: String, side: Side): LineProgress = lines[lineKey(lineId, side)] ?: LineProgress()

    fun lineCompleted(lineId: String, side: Side, misses: Int, now: Long): LearnProgress {
        val k = lineKey(lineId, side)
        val cur = lines[k] ?: LineProgress()
        val next = LineProgress(
            completions = cur.completions + 1,
            cleanRuns = cur.cleanRuns + if (misses == 0) 1 else 0,
            bestMisses = minOf(cur.bestMisses ?: misses, misses),
            lastPracticedAt = now,
        )
        return copy(lines = lines + (k to next), updatedAt = now)
    }

    val customOpenings: List<CustomOpening> get() = custom.values.filter { !it.deleted }.sortedBy { it.createdAt }
    fun customFor(side: Side) = customOpenings.filter { it.side == side }

    fun saveCustom(o: CustomOpening, now: Long): LearnProgress {
        val created = custom[o.id]?.createdAt?.takeIf { it > 0 } ?: o.createdAt.takeIf { it > 0 } ?: now
        return copy(custom = custom + (o.id to o.copy(createdAt = created, updatedAt = now, deleted = false)), updatedAt = now)
    }

    fun deleteCustom(id: String, now: Long): LearnProgress {
        val o = custom[id] ?: return this
        return copy(custom = custom + (id to o.copy(deleted = true, updatedAt = now)), updatedAt = now)
    }

    /** Completed lessons of the Openings / Endgames / tactics chapters, for the profile skill cards. */
    fun completedIn(chapterIds: Set<String>): Int = completed.keys.count { it.substringBefore('/') in chapterIds }

    // ------------------------------------------------------------------ sync

    fun toMap(): Map<String, Any?> = mapOf(
        "v" to VERSION,
        "completed" to completed,
        "lastLesson" to lastLesson.mapValues { (_, v) -> mapOf("key" to v.first, "at" to v.second) },
        "lines" to lines.mapValues { (_, l) ->
            mapOf("completions" to l.completions, "cleanRuns" to l.cleanRuns, "bestMisses" to l.bestMisses, "at" to l.lastPracticedAt)
        },
        "custom" to custom.mapValues { (_, o) ->
            mapOf(
                "side" to if (o.side == Side.WHITE) "w" else "b", "name" to o.name, "variation" to o.variation, "eco" to o.eco,
                "notes" to o.notes, "moves" to o.moves, "createdAt" to o.createdAt, "updatedAt" to o.updatedAt, "deleted" to o.deleted,
            )
        },
        "updatedAt" to updatedAt,
        "resetAt" to resetAt,
    )

    companion object {
        const val VERSION = 1

        fun lineKey(lineId: String, side: Side) = "$lineId@${if (side == Side.WHITE) "w" else "b"}"

        private fun Any?.long(): Long = (this as? Number)?.toLong() ?: 0L
        private fun Any?.int(): Int = (this as? Number)?.toInt() ?: 0
        @Suppress("UNCHECKED_CAST")
        private fun Any?.map(): Map<String, Any?> = (this as? Map<String, Any?>).orEmpty()

        /** Lenient: unknown or broken entries are skipped, never thrown. */
        fun fromMap(m: Map<String, Any?>?): LearnProgress {
            if (m == null) return LearnProgress()
            return LearnProgress(
                completed = m["completed"].map().mapValues { it.value.long() },
                lastLesson = m["lastLesson"].map().mapNotNull { (k, v) ->
                    val e = v.map(); (e["key"] as? String)?.let { k to (it to e["at"].long()) }
                }.toMap(),
                lines = m["lines"].map().mapValues { (_, v) ->
                    val e = v.map()
                    LineProgress(e["completions"].int(), e["cleanRuns"].int(), (e["bestMisses"] as? Number)?.toInt(), e["at"].long())
                },
                custom = m["custom"].map().mapNotNull { (id, v) ->
                    val e = v.map()
                    val name = e["name"] as? String ?: return@mapNotNull null
                    @Suppress("UNCHECKED_CAST")
                    id to CustomOpening(
                        id, if (e["side"] == "b") Side.BLACK else Side.WHITE, name,
                        e["variation"] as? String ?: "", e["eco"] as? String ?: "", e["notes"] as? String ?: "",
                        (e["moves"] as? List<String>).orEmpty(), e["createdAt"].long(), e["updatedAt"].long(), e["deleted"] == true,
                    )
                }.toMap(),
                updatedAt = m["updatedAt"].long(),
                resetAt = m["resetAt"].long(),
            )
        }

        /** Conflict-safe merge of two devices' progress: nothing completed since the last reset is ever lost. */
        fun merge(x: LearnProgress, y: LearnProgress): LearnProgress {
            val resetAt = maxOf(x.resetAt, y.resetAt)
            val a = x.since(resetAt); val b = y.since(resetAt)
            return LearnProgress(
                completed = (a.completed.keys + b.completed.keys).associateWith { k -> listOfNotNull(a.completed[k], b.completed[k]).min() },
                lastLesson = (a.lastLesson.keys + b.lastLesson.keys).associateWith { k -> listOfNotNull(a.lastLesson[k], b.lastLesson[k]).maxBy { it.second } },
                lines = (a.lines.keys + b.lines.keys).associateWith { k ->
                    val p = a.lines[k]; val q = b.lines[k]
                    if (p != null && q != null) p.merge(q) else p ?: q!!
                },
                custom = (a.custom.keys + b.custom.keys).associateWith { k -> listOfNotNull(a.custom[k], b.custom[k]).maxBy { it.updatedAt } },
                updatedAt = maxOf(a.updatedAt, b.updatedAt),
                resetAt = resetAt,
            )
        }

        /** Without what was finished up to a reset; [at] = 0: never reset, keep everything. */
        private fun LearnProgress.since(at: Long) = if (at == 0L || resetAt == at) this else copy(
            completed = completed.filterValues { it > at }, lastLesson = lastLesson.filterValues { it.second > at }, lines = lines.filterValues { it.lastPracticedAt > at },
        )
    }
}
