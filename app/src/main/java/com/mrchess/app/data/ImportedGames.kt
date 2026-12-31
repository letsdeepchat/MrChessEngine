package com.mrchess.app.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import com.mrchess.core.importer.Platform
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.rules.Side
import kotlinx.coroutines.flow.Flow

/** A game fetched from Chess.com or Lichess, kept for offline use. The id holds the site's own game id, so a repeated import updates it. */
@Entity(tableName = "imported_games", indices = [Index("platform", "endedAt")])
data class ImportedGameEntity(
    @PrimaryKey val id: String, val platform: String, val username: String, val url: String, val white: String, val black: String,
    val whiteRating: Int?, val blackRating: Int?, val result: String, /** "w", "b" or null. */ val userSide: String?,
    val timeClass: String, val timeControl: String, val endedAt: Long, val eco: String?, val opening: String?, val pgn: String,
) {
    fun toGame() = PublicGame(
        id, Platform.byId(platform), username, url, white, black, whiteRating, blackRating, result,
        when (userSide) { "w" -> Side.WHITE; "b" -> Side.BLACK; else -> null }, timeClass, timeControl, endedAt, eco, opening, pgn,
    )

    companion object {
        fun of(g: PublicGame) = ImportedGameEntity(
            g.id, g.platform.id, g.username, g.url, g.white, g.black, g.whiteRating, g.blackRating, g.result,
            g.userSide?.let { if (it == Side.WHITE) "w" else "b" }, g.timeClass, g.timeControl, g.endedAt, g.eco, g.opening, g.pgn,
        )
    }
}

@Dao
interface ImportedGameDao {
    @Query("SELECT * FROM imported_games ORDER BY endedAt DESC")
    fun observeAll(): Flow<List<ImportedGameEntity>>

    @Upsert
    suspend fun upsertAll(games: List<ImportedGameEntity>)

    @Query("DELETE FROM imported_games WHERE platform = :platform")
    suspend fun clear(platform: String)
}
