package com.mrchess.app

import com.mrchess.core.online.MatchEvent
import com.mrchess.core.online.OnlineGame
import com.mrchess.core.online.OnlineIdentity
import com.mrchess.core.online.OnlinePlay
import com.mrchess.core.online.RatingFilter
import com.mrchess.core.online.RoomRequest
import com.mrchess.core.online.TimeControl
import com.mrchess.core.rules.Position
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow

/** An online opponent in memory: pairs at once, "me" plays White. */
class FakeOnline : OnlinePlay by OnlinePlay.Disabled {
    override val available = true
    val game = MutableStateFlow(newGame(TimeControl.BLITZ_3))
    override suspend fun ensureSignedIn() = Result.success("me")
    override fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter, room: RoomRequest?): Flow<MatchEvent> = flow {
        game.value = newGame(tc)
        emit(MatchEvent.Matched("g"))
    }
    override fun observeGame(gameId: String): Flow<OnlineGame> = game
    override suspend fun sendMove(gameId: String, ply: Int, uci: String, remainingMs: Long, result: String?, termination: String?): Result<Unit> {
        game.value = game.value.let {
            it.copy(
                moves = it.moves + uci, whiteMs = if (ply % 2 == 0) remainingMs else it.whiteMs, blackMs = if (ply % 2 == 1) remainingMs else it.blackMs,
                result = result, termination = termination, status = if (result != null) OnlineGame.STATUS_FINISHED else it.status,
            )
        }
        return Result.success(Unit)
    }
    override suspend fun finish(gameId: String, ply: Int, result: String, termination: String): Result<Unit> {
        game.value = game.value.copy(result = result, termination = termination, status = OnlineGame.STATUS_FINISHED)
        return Result.success(Unit)
    }

    private companion object {
        fun newGame(tc: TimeControl) = OnlineGame(
            "g", "me", "you", "me", "a_long_opponent_name", 1000, 1012, tc.id, Position.START_FEN, emptyList(),
            tc.initialMs, tc.initialMs, OnlineGame.STATUS_ACTIVE,
        )
    }
}

/** Plays back the search step by step, as the test sends it. */
class ScriptedOnline : OnlinePlay by OnlinePlay.Disabled {
    override val available = true
    var signIn = CompletableDeferred<Result<String>>()
    var events = Channel<MatchEvent>(Channel.UNLIMITED)
    val answers = mutableListOf<Pair<String, Boolean>>()
    fun reset() { signIn = CompletableDeferred(); events = Channel(Channel.UNLIMITED) }
    override suspend fun ensureSignedIn() = signIn.await()
    override fun findMatch(me: OnlineIdentity, tc: TimeControl, filter: RatingFilter, room: RoomRequest?): Flow<MatchEvent> = events.consumeAsFlow()
    override suspend fun answerProposal(id: String, accept: Boolean): Result<Unit> { answers += id to accept; return Result.success(Unit) }
}
