package com.mrchess.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.data.ImportedGameEntity
import com.mrchess.app.data.LineHttp
import com.mrchess.app.data.PublicGamesClient
import com.mrchess.app.data.ReviewDatabase
import com.mrchess.app.ui.GameFilter
import com.mrchess.app.ui.ImportSource
import com.mrchess.app.ui.InfoSheet
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.Screen
import com.mrchess.core.importer.ImportException
import com.mrchess.core.importer.ImportRange
import com.mrchess.core.importer.Platform
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.premium.Tier
import com.mrchess.core.rules.Side
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.GraphicsMode

/** 1.18 in the real app: puzzle buttons, the daily review limit, plans and imported games. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class Upgrade118ScreensTest(private val qualifiers: String, private val font: Float) {
    @get:Rule val rule = createEmptyComposeRule()

    private fun app(block: (AppScreens) -> Unit) {
        RuntimeEnvironment.setQualifiers(qualifiers)
        AppScreens(rule, font, tier = null).use(block)
    }

    @Test fun puzzleButtonsAreATwoByTwoGrid() = app { app ->
        app.go(Screen.PUZZLES)
        val vm = app.vm
        BoardRig.waitUntil { app.settle(20); vm.puzzles.state.value.session?.state == com.mrchess.core.puzzle.PuzzleSession.State.YOUR_TURN }
        app.settle(); app.shot("puzzle-buttons")
        val (hint, solution, retry, skip) = listOf("Hint", "Solution", "Retry", "Skip Puzzle").map(app::boundsOf)
        val dp = app.density
        assertEquals(hint.top, solution.top, 1f); assertEquals(retry.top, skip.top, 1f)
        assertEquals(hint.left, retry.left, 1f); assertEquals(solution.left, skip.left, 1f)
        for (b in listOf(hint, solution, retry, skip)) { assertTrue("$b", b.height >= 44 * dp - 1 && b.height <= 48 * dp + 1); assertEquals(hint.width, b.width, 1f) }
        assertTrue("side by side", solution.left - hint.right in 8 * dp - 1..12 * dp + 1)
        assertTrue("one over the other", retry.top - hint.bottom in 8 * dp - 1..12 * dp + 1)
        assertTrue("clear of the board", hint.top >= app.board().bottom)
    }

    @Test fun freeReviewsRunOutButPlayGoesOn() = app { app ->
        val vm = app.vm
        val quota = vm.getApplication<MrChessApp>().quota
        assertEquals("3 / 3 free reviews left today", vm.quota.value.label)
        assertTrue(quota.tryUse("a")); assertTrue(quota.tryUse("a")); assertTrue(quota.tryUse("b"))
        BoardRig.waitUntil { app.settle(20); quota.status.value.left != 3 && quota.status.value.left != 2 } // the count is shown from a background flow
        assertEquals("the same game counts once", 1, quota.status.value.left)
        assertTrue(quota.tryUse("c")); assertFalse(quota.tryUse("d")); app.settle()

        vm.setMoveTimer(false)
        vm.setPlayMode(PlayMode.TWO_PLAYER); app.settle()
        for (m in listOf("e2e4", "e7e5", "g1f3", "b8c6", "f1c4")) { vm.twoPlayer.playUci(m); app.settle() }
        assertEquals("the game goes on", 5, vm.twoPlayer.state.value.timeline.nodes.size)
        assertTrue(app.has("  Insights locked")); app.shot("locked-play")
        assertEquals("nothing is analysed", 0, vm.twoPlayer.state.value.summary.annotated)
        vm.twoPlayer.openSummary(); app.settle(); app.shotDialog("locked-summary")
        assertTrue(app.has("  Today's reviews are used up")); vm.twoPlayer.closeSummary()
        vm.reviewFrom(vm.twoPlayer); app.settle()
        assertEquals("Review stays closed", Screen.PLAY, vm.screen.value)
        assertNotNull("and the way to unlock it opens", vm.lockedFeature.value)
        app.shotDialog("locked-review"); vm.closeUnlock()
        vm.openSheet(InfoSheet.PREMIUM); app.settle(); app.shotDialog("plans"); vm.closeSheet()

        // A plan opens everything at once, on the very game that was locked.
        vm.debugTier.set(Tier.LIFETIME); app.settle()
        assertNull(vm.quota.value.left)
        assertFalse(vm.twoPlayer.state.value.insightsLocked)
        vm.reviewFrom(vm.twoPlayer); app.settle()
        assertEquals(Screen.REVIEW, vm.screen.value)
        vm.debugTier.set(null)
    }

    @Test fun importedGamesAreListedFilteredAndReviewed() = app { app ->
        val vm = app.vm
        val pgn = "[White \"Rival_1\"]\n[Black \"DeepPawn\"]\n[Result \"0-1\"]\n\n1. f3 e5 2. g4 Qh4# 0-1"
        fun g(n: Int, p: Platform, white: String, black: String, result: String, side: Side, tc: String) =
            PublicGame("${p.id}:$n", p, "deeppawn", "https://example.org/$n", white, black, 1480 + n, 1512, result, side, tc, "180+2", 1_790_000_000_000 - n * 86_400_000L, "B20", "Sicilian Defense Bowdler Attack", pgn)
        val dao = ReviewDatabase.get(ApplicationProvider.getApplicationContext()).imported()
        val first = g(1, Platform.CHESS_COM, "Rival_1", "DeepPawn", "0-1", Side.BLACK, "blitz")
        runBlocking {
            dao.upsertAll(listOf(first, g(2, Platform.CHESS_COM, "DeepPawn", "Rival_2", "0-1", Side.WHITE, "rapid"), g(3, Platform.CHESS_COM, "DeepPawn", "Another", "1/2-1/2", Side.WHITE, "bullet"), g(4, Platform.LICHESS, "DeepPawn", "li", "1-0", Side.WHITE, "blitz")).map(ImportedGameEntity::of))
            dao.upsertAll(listOf(ImportedGameEntity.of(first))) // importing again adds nothing
        }
        app.go(Screen.IMPORT); vm.gamesImport.setSource(ImportSource.CHESS_COM)
        BoardRig.waitUntil { app.settle(20); app.has("Imported games (3)") }
        app.settle(); app.shot("import-chesscom")
        app.scroll(260); app.shot("import-list")
        vm.gamesImport.setFilter(GameFilter.WON); app.settle()
        assertEquals(listOf("chesscom:1"), vm.gamesImport.state.value.shown(vm.gamesImport.games.value).map { it.id })
        vm.gamesImport.setFilter(GameFilter.ALL); vm.gamesImport.setSearch("another")
        assertEquals(listOf("chesscom:3"), vm.gamesImport.state.value.shown(vm.gamesImport.games.value).map { it.id })
        vm.reviewImported(first); BoardRig.waitUntil { app.settle(20); vm.reviewWorkspace.value != null }; app.settle()
        assertTrue("seen from the player's side", vm.reviewWorkspace.value!!.state.value.flipped)
        assertEquals(2, vm.quota.value.left)
        app.shot("import-review")
        rule.runOnUiThread { app.back() }; app.settle()
        assertEquals("Back returns to the list", Screen.IMPORT, vm.screen.value)
        vm.gamesImport.setSource(ImportSource.CHESS_COM); vm.gamesImport.setUsername("../x"); vm.gamesImport.start()
        assertNotNull(vm.gamesImport.state.value.error)
    }

    companion object {
        @JvmStatic @ParameterizedRobolectricTestRunner.Parameters(name = "{0} x{1}")
        fun params() = listOf(arrayOf("w360dp-h780dp-xhdpi", 1.0f), arrayOf("w360dp-h780dp-xhdpi", 1.3f), arrayOf("w360dp-h640dp-xhdpi", 1.0f), arrayOf("w412dp-h915dp-xhdpi", 1.0f))
    }
}

/** The import client against a scripted server. */
@RunWith(RobolectricTestRunner::class)
class PublicGamesClientTest {
    private val pgn = "1. e4 e5 1-0"
    private fun month(vararg ids: Int) = ids.joinToString(",", """{"games":[""", "]}") {
        """{"url":"https://www.chess.com/game/live/$it","pgn":"$pgn","time_class":"blitz","rules":"chess","end_time":$it,"white":{"username":"Me","result":"win"},"black":{"username":"B","result":"resigned"}}"""
    }

    @Test fun newestMonthsFirstAndNoMoreThanAsked() = runBlocking {
        val asked = mutableListOf<String>()
        val http = LineHttp { url, _, onLine ->
            asked += url.substringAfter("/me/")
            onLine(when { url.endsWith("archives") -> """{"archives":["x/games/2026/10","x/games/2026/11","x/games/2026/12"]}"""; url.endsWith("12") -> month(50, 51); else -> month(40, 41, 42) })
            LineHttp.Reply(200)
        }
        val got = mutableListOf<PublicGame>()
        PublicGamesClient(http).fetch(Platform.CHESS_COM, "Me", ImportRange(4), {}) { got += it }
        assertEquals(listOf("chesscom:live-51", "chesscom:live-50", "chesscom:live-42", "chesscom:live-41"), got.map { it.id })
        assertEquals("October is never asked for", listOf("games/archives", "games/2026/12", "games/2026/11"), asked)
    }

    @Test fun busyServersAreWaitedForAndUnknownPlayersNamed() = runBlocking {
        val waits = mutableListOf<Long>()
        var calls = 0
        val busyOnce = LineHttp { _, _, onLine -> if (calls++ == 0) LineHttp.Reply(429, 2) else { onLine("""{"id":"a","variant":"standard","status":"mate","winner":"white","players":{"white":{"user":{"name":"Me"}},"black":{}},"pgn":"$pgn"}"""); LineHttp.Reply(200) } }
        val got = mutableListOf<PublicGame>()
        PublicGamesClient(busyOnce) { waits += it }.fetch(Platform.LICHESS, "Me", ImportRange(25), {}) { got += it }
        assertEquals("Lichess asks for a full minute", listOf(60_000L), waits)
        assertEquals(1, got.size)
        for ((code, word) in listOf(404 to "no player", 500 to "500", 429 to "limiting")) try {
            PublicGamesClient({ _, _, _ -> LineHttp.Reply(code) }) {}.fetch(Platform.CHESS_COM, "Nobody", ImportRange(25), {}) {}
            fail("$code")
        } catch (e: ImportException) { assertTrue(e.message!!, word in e.message!!) }
        try {
            PublicGamesClient({ _, _, l -> l("<html>"); LineHttp.Reply(200) }).fetch(Platform.CHESS_COM, "Me", ImportRange(25), {}) {}
            fail("malformed")
        } catch (e: ImportException) { assertTrue("can't read" in e.message!!) }
    }
}
