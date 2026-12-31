package com.mrchess.app.data

import android.content.Context
import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Upsert
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

/** One finished or reviewed game. Kept until the user deletes it or clears app storage. */
@Entity(tableName = "games")
data class GameRecordEntity(
    @PrimaryKey val id: String,
    val pgn: String,
    val initialFen: String,
    /** SessionMode name the game came from. */
    val mode: String,
    val opponentLabel: String,
    val title: String,
    val result: String,
    val whiteAccuracy: Double?,
    val blackAccuracy: Double?,
    /** JSON array of MoveQuality names per move ("" for unanalysed moves). */
    val moveClassificationsJson: String,
    val timestamp: Long,
    val isSynced: Boolean = false,
    // ---- schema 2 (1.12): profile statistics. Nullable / defaulted so old rows stay valid.
    /** GameCategory id: bot, two_player, bullet, blitz, rapid, classical, analysis. */
    val category: String? = null,
    /** The player's side: "w" or "b" (Player 1 in Two Player); null for other people's games. */
    val userSide: String? = null,
    // ---- schema 4 (1.16): move points and pre-move predictions per side. Null points = saved by
    // 1.14 / 1.15, which had no points: the profile derives them from the move classifications.
    val whitePoints: Int? = null,
    val blackPoints: Int? = null,
    @ColumnInfo(defaultValue = "0") val whiteBonus: Int = 0,
    @ColumnInfo(defaultValue = "0") val blackBonus: Int = 0,
    @ColumnInfo(defaultValue = "0") val whiteGuesses: Int = 0,
    @ColumnInfo(defaultValue = "0") val whiteCorrect: Int = 0,
    @ColumnInfo(defaultValue = "0") val blackGuesses: Int = 0,
    @ColumnInfo(defaultValue = "0") val blackCorrect: Int = 0,
    val eco: String? = null,
    val openingName: String? = null,
    val opponentRating: Int? = null,
    /** The player's rating after a rated game. */
    val userRating: Int? = null,
    /** JSON object of the player's Engine Review skills: opening, middlegame, endgame, tactics, strategy. */
    val skillsJson: String? = null,
)

@Dao
interface GameRecordDao {
    @Query("SELECT * FROM games ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<GameRecordEntity>>

    @Query("SELECT * FROM games WHERE id = :id")
    suspend fun get(id: String): GameRecordEntity?

    @Query("SELECT * FROM games WHERE isSynced = 0")
    suspend fun unsynced(): List<GameRecordEntity>

    @Upsert
    suspend fun upsert(e: GameRecordEntity)

    @Upsert
    suspend fun upsertAll(e: List<GameRecordEntity>)

    @Query("UPDATE games SET isSynced = 1 WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<String>)

    @Query("DELETE FROM games WHERE id = :id")
    suspend fun delete(id: String)

    @Query("DELETE FROM games")
    suspend fun clear()
}

@Database(entities = [GameRecordEntity::class, ImportedGameEntity::class], version = 5, exportSchema = false)
abstract class ReviewDatabase : RoomDatabase() {
    abstract fun games(): GameRecordDao
    abstract fun imported(): ImportedGameDao

    companion object {
        @Volatile private var instance: ReviewDatabase? = null

        /**
         * 1 → 2 (1.12): profile statistics columns. Purely additive, existing games are kept and
         * their category and side are filled in from the stored mode and title. There is no
         * destructive fallback: a missing migration must fail loudly instead of wiping history.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "category TEXT", "userSide TEXT", "whitePoints INTEGER", "blackPoints INTEGER",
                    "whiteBonus INTEGER NOT NULL DEFAULT 0", "blackBonus INTEGER NOT NULL DEFAULT 0",
                    "whiteGuesses INTEGER NOT NULL DEFAULT 0", "whiteCorrect INTEGER NOT NULL DEFAULT 0",
                    "blackGuesses INTEGER NOT NULL DEFAULT 0", "blackCorrect INTEGER NOT NULL DEFAULT 0",
                    "eco TEXT", "openingName TEXT", "opponentRating INTEGER", "userRating INTEGER", "skillsJson TEXT",
                ).forEach { db.execSQL("ALTER TABLE games ADD COLUMN $it") }
                db.execSQL("UPDATE games SET category = 'bot' WHERE mode = 'PLAY_AI'")
                db.execSQL("UPDATE games SET category = 'two_player' WHERE mode = 'TWO_PLAYER'")
                db.execSQL("UPDATE games SET category = 'analysis' WHERE mode IN ('IMPORT_ANALYSIS', 'POST_GAME_REVIEW')")
                db.execSQL("UPDATE games SET userSide = 'w' WHERE title LIKE 'You vs %' OR title LIKE 'Player 1 vs %'")
                db.execSQL("UPDATE games SET userSide = 'b' WHERE userSide IS NULL AND (title LIKE '% vs You' OR title LIKE '% vs Player 1')")
            }
        }

        /** Room's own CREATE statement for schema 3 (copied from the generated ReviewDatabase_Impl). */
        internal const val CREATE_GAMES_V3 = "CREATE TABLE IF NOT EXISTS `games` (`id` TEXT NOT NULL, `pgn` TEXT NOT NULL, " +
            "`initialFen` TEXT NOT NULL, `mode` TEXT NOT NULL, `opponentLabel` TEXT NOT NULL, `title` TEXT NOT NULL, " +
            "`result` TEXT NOT NULL, `whiteAccuracy` REAL, `blackAccuracy` REAL, `moveClassificationsJson` TEXT NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, `isSynced` INTEGER NOT NULL, `category` TEXT, `userSide` TEXT, `eco` TEXT, " +
            "`openingName` TEXT, `opponentRating` INTEGER, `userRating` INTEGER, `skillsJson` TEXT, PRIMARY KEY(`id`))"

        /** Every column of schema 3, in table order (the points / prediction columns are gone). */
        private const val V3_COLUMNS = "id, pgn, initialFen, mode, opponentLabel, title, result, whiteAccuracy, blackAccuracy, " +
            "moveClassificationsJson, timestamp, isSynced, category, userSide, eco, openingName, opponentRating, userRating, skillsJson"

        /**
         * 2 → 3 (1.14): the move-points system is retired. The table is rebuilt without its eight
         * columns (whitePoints … blackCorrect), copying every game, accuracy, badge, opening and
         * skill unchanged. SQLite before 3.35 (Android < 14) cannot DROP COLUMN, hence the copy;
         * it runs in Room's migration transaction, so a failure leaves schema 2 untouched.
         */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(CREATE_GAMES_V3.replace("`games`", "`games_v3`"))
                db.execSQL("INSERT INTO games_v3 ($V3_COLUMNS) SELECT $V3_COLUMNS FROM games")
                db.execSQL("DROP TABLE games")
                db.execSQL("ALTER TABLE games_v3 RENAME TO games")
            }
        }

        /** 3 → 4 (1.16): the points / prediction columns are back. Purely additive; every game is kept. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                listOf(
                    "whitePoints INTEGER", "blackPoints INTEGER",
                    "whiteBonus INTEGER NOT NULL DEFAULT 0", "blackBonus INTEGER NOT NULL DEFAULT 0",
                    "whiteGuesses INTEGER NOT NULL DEFAULT 0", "whiteCorrect INTEGER NOT NULL DEFAULT 0",
                    "blackGuesses INTEGER NOT NULL DEFAULT 0", "blackCorrect INTEGER NOT NULL DEFAULT 0",
                ).forEach { db.execSQL("ALTER TABLE games ADD COLUMN $it") }
            }
        }

        /** 4 → 5 (1.18): the table of games imported from Chess.com and Lichess. The history is not touched. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `imported_games` (`id` TEXT NOT NULL, `platform` TEXT NOT NULL, `username` TEXT NOT NULL, `url` TEXT NOT NULL, " +
                        "`white` TEXT NOT NULL, `black` TEXT NOT NULL, `whiteRating` INTEGER, `blackRating` INTEGER, `result` TEXT NOT NULL, `userSide` TEXT, " +
                        "`timeClass` TEXT NOT NULL, `timeControl` TEXT NOT NULL, `endedAt` INTEGER NOT NULL, `eco` TEXT, `opening` TEXT, `pgn` TEXT NOT NULL, PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_imported_games_platform_endedAt` ON `imported_games` (`platform`, `endedAt`)")
            }
        }

        fun get(context: Context): ReviewDatabase = instance ?: synchronized(this) {
            instance ?: Room.databaseBuilder(context.applicationContext, ReviewDatabase::class.java, "review_history.db")
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                .build().also { instance = it }
        }
    }
}
