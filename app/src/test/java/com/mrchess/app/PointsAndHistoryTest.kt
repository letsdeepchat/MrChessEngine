package com.mrchess.app

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.data.ReviewDatabase
import com.mrchess.app.ui.SessionMode
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.rules.Side
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Games saved by 1.15 survive the update, and predictions pay out only on an exact match. */
@RunWith(RobolectricTestRunner::class)
class PointsAndHistoryTest {
    @Test fun upgradingFromSchema3KeepsEveryGame() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val file = context.getDatabasePath("review_history.db").also { it.parentFile!!.mkdirs(); it.delete() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            db.execSQL(
                "CREATE TABLE games (id TEXT NOT NULL PRIMARY KEY, pgn TEXT NOT NULL, initialFen TEXT NOT NULL, mode TEXT NOT NULL, opponentLabel TEXT NOT NULL, " +
                    "title TEXT NOT NULL, result TEXT NOT NULL, whiteAccuracy REAL, blackAccuracy REAL, moveClassificationsJson TEXT NOT NULL, timestamp INTEGER NOT NULL, " +
                    "isSynced INTEGER NOT NULL, category TEXT, userSide TEXT, eco TEXT, openingName TEXT, opponentRating INTEGER, userRating INTEGER, skillsJson TEXT)",
            )
            db.execSQL("INSERT INTO games VALUES ('old','1. e4 e5','fen','PLAY_AI','bot','old game','1-0',91.5,80.0,'[\"BEST\",\"GOOD\"]',5,1,'bot','w','C20','King''s Pawn',1500,NULL,NULL)")
            db.version = 3
        }
        val games = ReviewDatabase.get(context).games().observeAll().first()
        assertEquals(listOf("old"), games.map { it.id })
        assertEquals(91.5, games[0].whiteAccuracy!!, 0.0)
        assertNull("no stored points: the profile derives them", games[0].whitePoints)
        assertEquals(0, games[0].whiteBonus)
    }

    @Test fun aPredictionBelongsToItsMoveAndPaysOnlyOnAMatch() {
        val rig = BoardRig(SessionMode.TWO_PLAYER)
        try {
            rig.c.newTwoPlayerGame(); rig.c.setActive(true)
            rig.tap("e2")
            rig.c.setPrediction(MoveQuality.BEST)
            rig.c.setPrediction(MoveQuality.BRILLIANT) // changing your mind before the move is fine
            rig.tap("e4")
            assertEquals(MoveQuality.BRILLIANT, rig.c.state.value.timeline.nodes[0].prediction)
            assertNull("cleared for the next player", rig.c.state.value.prediction)
            rig.move("e7", "e5")
            assertNull(rig.c.state.value.timeline.nodes[1].prediction)
            if (java.io.File("/usr/games/stockfish").canExecute()) {
                BoardRig.waitUntil { rig.c.state.value.summary.annotated == 2 }
                val t = rig.c.state.value.timeline
                val white = t.points[Side.WHITE]
                assertEquals("a book move is no Brilliant", 0, white.bonus)
                assertEquals(1, white.guesses)
                assertEquals(MovePoints.of(t.nodes[0].annotation!!.quality), white.total)
            }
        } finally { rig.close() }
    }
}
