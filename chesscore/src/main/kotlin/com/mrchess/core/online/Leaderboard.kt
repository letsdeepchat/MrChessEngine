package com.mrchess.core.online

/** One line of the leaderboard. Players with the same rating share a [rank]. */
data class BoardRow(val rank: Int, val username: String, val rating: Int)

object Leaderboard {
    const val SIZE = 100

    /** Best rating first; equal ratings share a rank and the next one skips (1, 2, 2, 4). */
    fun rows(players: List<PublicProfile>): List<BoardRow> {
        val sorted = players.sortedWith(compareByDescending<PublicProfile> { it.rating }.thenBy { it.username.lowercase() })
        var rank = 0
        return sorted.mapIndexed { i, p ->
            if (i == 0 || p.rating != sorted[i - 1].rating) rank = i + 1
            BoardRow(rank, p.username, p.rating)
        }
    }

    /** The last list, kept on the phone for reading without a connection. */
    fun save(rows: List<BoardRow>): String = rows.joinToString("\n") { "${it.rank}\t${it.rating}\t${it.username}" }
    fun load(text: String?): List<BoardRow> = text.orEmpty().lines().mapNotNull { l ->
        val p = l.split('\t', limit = 3)
        val rank = p[0].toIntOrNull(); val rating = p.getOrNull(1)?.toIntOrNull(); val name = p.getOrNull(2)
        if (rank == null || rating == null || name == null) null else BoardRow(rank, name, rating)
    }
}
