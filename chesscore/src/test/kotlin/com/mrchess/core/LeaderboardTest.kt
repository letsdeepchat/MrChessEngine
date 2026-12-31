package com.mrchess.core

import com.mrchess.core.online.BoardRow
import com.mrchess.core.online.Leaderboard
import com.mrchess.core.online.PublicProfile
import org.junit.Assert.assertEquals
import org.junit.Test

class LeaderboardTest {
    @Test fun equalRatingsShareARank() {
        val rows = Leaderboard.rows(listOf(PublicProfile("1", "cy", 1200), PublicProfile("2", "Ann", 1300), PublicProfile("3", "Bo", 1200), PublicProfile("4", "di", 900)))
        assertEquals(listOf(BoardRow(1, "Ann", 1300), BoardRow(2, "Bo", 1200), BoardRow(2, "cy", 1200), BoardRow(4, "di", 900)), rows)
        assertEquals(rows, Leaderboard.load(Leaderboard.save(rows)))
        assertEquals(emptyList<BoardRow>(), Leaderboard.load(null)); assertEquals(emptyList<BoardRow>(), Leaderboard.load("broken\n1\tx\ty"))
    }
}
