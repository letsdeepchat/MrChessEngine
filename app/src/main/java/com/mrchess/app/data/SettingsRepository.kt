package com.mrchess.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.mrchess.app.audio.SoundPack
import com.mrchess.app.ui.AppLanguage
import com.mrchess.app.ui.BoardTheme
import com.mrchess.app.ui.MoveStyle
import com.mrchess.app.ui.TwoPlayerView
import com.mrchess.app.ui.theme.ThemeColor
import com.mrchess.app.ui.BotDefaults
import com.mrchess.app.ui.SideChoice
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import com.mrchess.core.online.Elo
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleTier
import com.mrchess.core.rules.ClockPreset
import com.mrchess.core.learn.TimerPreset
import kotlin.math.roundToInt

private val Context.settingsStore by preferencesDataStore(name = "settings")


/**
 * User preferences. Look-and-feel settings live in Jetpack Preferences DataStore; values the
 * first frame depends on (default bot Elo/colour) and progress that must never be lost (puzzle
 * history, username, online rating) live in SharedPreferences written with commit(), so they
 * are on disk before the call returns and readable synchronously at start-up.
 */
class SettingsRepository(private val context: Context) {
    private val prefs = context.getSharedPreferences("mrchess_prefs", Context.MODE_PRIVATE)
    private val themeKey = stringPreferencesKey("board_theme")
    private val moveStyleKey = stringPreferencesKey("move_style")
    private val legacySoundKey = booleanPreferencesKey("board_sounds")
    private val soundPackKey = stringPreferencesKey("sound_pack")
    private val puzzleRatingKey = doublePreferencesKey("puzzle_rating")
    private val puzzlePlayedKey = intPreferencesKey("puzzle_played")
    private val puzzleSolvedKey = intPreferencesKey("puzzle_solved")
    private val puzzleSeenKey = stringSetPreferencesKey("puzzle_seen")
    private val botEloKey = intPreferencesKey("default_bot_elo")
    private val botColorKey = stringPreferencesKey("default_bot_color")
    private val guestKey = booleanPreferencesKey("is_guest_mode")

    private val _botDefaults = MutableStateFlow(readBotDefaults())
    /** Stockfish New Game defaults ("Set as default Elo level and colour"). */
    val botDefaults: StateFlow<BotDefaults> = _botDefaults

    /** Synchronous read for cold start: the Play tab's first frame already uses the saved Elo. */
    fun readBotDefaults(): BotDefaults =
        if (!prefs.contains(KEY_BOT_ELO)) BotDefaults()
        else BotDefaults(prefs.getInt(KEY_BOT_ELO, 1500), SideChoice.byPrefValue(prefs.getString(KEY_BOT_COLOR, null)), saved = true)

    fun setBotDefaults(elo: Int, color: SideChoice) {
        prefs.edit().putInt(KEY_BOT_ELO, elo).putString(KEY_BOT_COLOR, color.prefValue).commit()
        _botDefaults.value = BotDefaults(elo, color, saved = true)
    }

    /** One-time copy of defaults saved by 1.6 and earlier (DataStore) into SharedPreferences. */
    suspend fun migrateBotDefaults(): BotDefaults? {
        if (prefs.contains(KEY_BOT_ELO)) return null
        val d = context.settingsStore.data.first()
        val elo = d[botEloKey] ?: return null
        setBotDefaults(elo, SideChoice.byId(d[botColorKey]))
        return _botDefaults.value
    }

    // ------------------------------------------------------------------ puzzles

    /** Per-account puzzle history, Learn progress and social data (see [ProgressStore]). */
    val progress = ProgressStore(context, prefs)

    val puzzleHistory: StateFlow<PuzzleHistory> get() = progress.puzzles

    fun savePuzzleHistory(h: PuzzleHistory) = progress.savePuzzles(h)

    /** One-time copy of the 1.6 DataStore puzzle stats (ids played then count as solved). */
    suspend fun migratePuzzles() {
        if (prefs.contains(KEY_PUZZLE_ELO) || progress.puzzles.value.attempts > 0) return
        val d = context.settingsStore.data.first()
        val rating = d[puzzleRatingKey] ?: return
        savePuzzleHistory(PuzzleHistory(rating.roundToInt(), d[puzzlePlayedKey] ?: 0, d[puzzleSolvedKey] ?: 0, d[puzzleSeenKey] ?: emptySet()))
    }

    /** "Reset puzzle rating": a fresh rating; keeps nothing but the tier resets so a sync can't bring solved puzzles back. */
    fun resetPuzzleHistory() = savePuzzleHistory(PuzzleHistory(resets = com.mrchess.core.puzzle.PuzzleTier.entries.associate { it.id to System.currentTimeMillis() }, updatedAt = System.currentTimeMillis()))

    private val _puzzleTier = MutableStateFlow(PuzzleTier.byId(prefs.getString(KEY_PUZZLE_TIER, null)))
    /** Skill tier chosen at the top of the Puzzles tab; null = "For you" (near the player's Elo, any tier). */
    val puzzleTier: StateFlow<PuzzleTier?> = _puzzleTier
    fun setPuzzleTier(t: PuzzleTier?) {
        prefs.edit().putString(KEY_PUZZLE_TIER, t?.id).commit()
        _puzzleTier.value = t
    }

    // ------------------------------------------------------------------ board session toggles

    private val _moveTimer = MutableStateFlow(prefs.getBoolean(KEY_MOVE_TIMER, true))
    /** ⋮ "Move timer": per-move think time in Play Bot and Two Player (on by default). */
    val moveTimer: StateFlow<Boolean> = _moveTimer
    fun setMoveTimer(on: Boolean) { prefs.edit().putBoolean(KEY_MOVE_TIMER, on).commit(); _moveTimer.value = on }

    private val _timerPreset = MutableStateFlow(TimerPreset.byId(prefs.getString(KEY_TIMER_PRESET, null)))
    /** ⋮ "Timer Preset" under the Move timer switch: Blitz, Standard or Deep Thinking. */
    val timerPreset: StateFlow<TimerPreset> = _timerPreset
    fun setTimerPreset(p: TimerPreset) { prefs.edit().putString(KEY_TIMER_PRESET, p.id).commit(); _timerPreset.value = p }

    private val _movePredictions = MutableStateFlow(prefs.getBoolean(KEY_PREDICTIONS, true))
    /** ⋮ "Move predictions": the pre-move quality chips in Play Bot and Two Player (on by default). */
    val movePredictions: StateFlow<Boolean> = _movePredictions
    fun setMovePredictions(on: Boolean) { prefs.edit().putBoolean(KEY_PREDICTIONS, on).commit(); _movePredictions.value = on }

    private val _showMoveAccuracy = MutableStateFlow(prefs.getBoolean(KEY_SHOW_ACCURACY, true))
    /** ⋮ "Show Move Accuracy": live accuracy chips, move badges and per-move accuracy (on by default). */
    val showMoveAccuracy: StateFlow<Boolean> = _showMoveAccuracy
    fun setShowMoveAccuracy(on: Boolean) { prefs.edit().putBoolean(KEY_SHOW_ACCURACY, on).commit(); _showMoveAccuracy.value = on }

    private val _showMoveHints = MutableStateFlow(prefs.getBoolean(KEY_SHOW_HINTS, true))
    /** ⋮ "Show Move Hints": legal-move dots for the picked-up piece in Play Bot and Two Player (on by default). */
    val showMoveHints: StateFlow<Boolean> = _showMoveHints
    fun setShowMoveHints(on: Boolean) { prefs.edit().putBoolean(KEY_SHOW_HINTS, on).commit(); _showMoveHints.value = on }

    private val _liveCoach = MutableStateFlow(prefs.getBoolean(KEY_LIVE_COACH, false))
    /** "Live coach" on every board (off by default). */
    val liveCoach: StateFlow<Boolean> = _liveCoach
    fun setLiveCoach(on: Boolean) { prefs.edit().putBoolean(KEY_LIVE_COACH, on).commit(); _liveCoach.value = on }

    private val _twoPlayerView = MutableStateFlow(TwoPlayerView.entries.firstOrNull { it.name == prefs.getString(KEY_TWO_PLAYER_VIEW, null) } ?: TwoPlayerView.OPPOSITE)
    /** How the Two Player board faces the players. */
    val twoPlayerView: StateFlow<TwoPlayerView> = _twoPlayerView
    fun setTwoPlayerView(v: TwoPlayerView) { prefs.edit().putString(KEY_TWO_PLAYER_VIEW, v.name).commit(); _twoPlayerView.value = v }

    private val _themeColor = MutableStateFlow(ThemeColor.byId(prefs.getString(KEY_THEME_COLOR, null)))
    /** More → Settings → Theme Color. */
    val themeColor: StateFlow<ThemeColor> = _themeColor
    fun setThemeColor(c: ThemeColor) { prefs.edit().putString(KEY_THEME_COLOR, c.id).commit(); _themeColor.value = c }

    private val _language = MutableStateFlow(AppLanguage.byId(prefs.getString(KEY_LANGUAGE, null)))
    /** More → Settings → Language. */
    val language: StateFlow<AppLanguage> = _language
    fun setLanguage(l: AppLanguage) { prefs.edit().putString(KEY_LANGUAGE, l.id).commit(); _language.value = l }

    /** 1.19 and 1.20 kept the Learn unlock code here. Reads and forgets it. */
    fun takeOldLearnCode(): Boolean = prefs.getBoolean(KEY_LEARN_CODE, false).also { if (it) prefs.edit().remove(KEY_LEARN_CODE).commit() }

    private val _twoPlayerBadges = MutableStateFlow(prefs.getBoolean(KEY_TWO_PLAYER_BADGES, true))
    /** Two Player "Move badges" (Premium): the player's wish; it takes effect with a paid plan. */
    val twoPlayerBadges: StateFlow<Boolean> = _twoPlayerBadges
    fun setTwoPlayerBadges(on: Boolean) { prefs.edit().putBoolean(KEY_TWO_PLAYER_BADGES, on).commit(); _twoPlayerBadges.value = on }

    private val _gameClock = MutableStateFlow(readGameClock())
    /** Time control of Two Player games; null = untimed. */
    val gameClock: StateFlow<ClockPreset?> = _gameClock
    fun setGameClock(p: ClockPreset?) { prefs.edit().putString(KEY_GAME_CLOCK, p?.id ?: UNTIMED).commit(); _gameClock.value = p }
    private fun readGameClock(): ClockPreset? = when (val id = prefs.getString(KEY_GAME_CLOCK, null)) { null -> ClockPreset.DEFAULT; else -> ClockPreset.byId(id) }

    /** The walkthrough was finished or skipped. */
    var tourSeen: Boolean
        get() = prefs.getBoolean(KEY_TOUR_SEEN, false)
        set(v) { prefs.edit().putBoolean(KEY_TOUR_SEEN, v).apply() }

    /** Last Live TV time-control channel (key of [com.mrchess.core.tv.TvChannel]). */
    var tvChannel: String?
        get() = prefs.getString(KEY_TV_CHANNEL, null)
        set(v) { prefs.edit().putString(KEY_TV_CHANNEL, v).apply() }

    /** Last Learn tab (fundamentals / openings / endgames). */
    var learnTab: String?
        get() = prefs.getString("learn_tab", null)
        set(v) { prefs.edit().putString("learn_tab", v).apply() }

    // ------------------------------------------------------------------ profile & online

    /** The digits of a guest's "player1234": drawn once, so the name is the same at every start. */
    val guestNumber: Int by lazy {
        prefs.getInt(KEY_GUEST, 0).takeIf { it > 0 } ?: (1000..9999).random().also { prefs.edit().putInt(KEY_GUEST, it).commit() }
    }

    private val _username = MutableStateFlow(prefs.getString(KEY_USERNAME, null))
    /** The player's chosen @username (null: not chosen yet, a default is derived from the account). */
    val username: StateFlow<String?> = _username
    fun setUsername(name: String) { prefs.edit().putString(KEY_USERNAME, name).commit(); _username.value = name }

    /** The unfinished local game of a play mode, see WorkspaceController.keep(). */
    fun openGame(mode: String): String? = prefs.getString(KEY_OPEN_GAME + mode, null)
    fun keepGame(mode: String, game: String?) { prefs.edit().putString(KEY_OPEN_GAME + mode, game).commit() }

    private val _onlineElo = MutableStateFlow(prefs.getInt(KEY_ONLINE_ELO, Elo.ONLINE_START))
    val onlineElo: StateFlow<Int> = _onlineElo
    val onlineGames: Int get() = prefs.getInt(KEY_ONLINE_GAMES, 0)
    fun setOnlineElo(elo: Int, games: Int = onlineGames) {
        prefs.edit().putInt(KEY_ONLINE_ELO, elo).putInt(KEY_ONLINE_GAMES, games).commit()
        _onlineElo.value = elo
    }

    private val _onLeaderboard = MutableStateFlow(prefs.getBoolean(KEY_ON_BOARD, false))
    /** The player asked to be listed. Off until then, because a handle can come from an account name. */
    val onLeaderboard: StateFlow<Boolean> = _onLeaderboard
    val leaderboardAnswered: Boolean get() = prefs.contains(KEY_ON_BOARD)
    fun setOnLeaderboard(on: Boolean) { prefs.edit().putBoolean(KEY_ON_BOARD, on).apply(); _onLeaderboard.value = on }
    /** The last leaderboard and when it was loaded. */
    val leaderboard: Pair<Long, String?> get() = prefs.getLong("board_at", 0) to prefs.getString("board", null)
    fun saveLeaderboard(at: Long, text: String) { prefs.edit().putLong("board_at", at).putString("board", text).apply() }

    /** Applies a finished online game's rating change once; returns false if it was already counted. */
    fun markOnlineGameRated(gameId: String): Boolean {
        val done = prefs.getStringSet(KEY_RATED_GAMES, emptySet())!!
        if (gameId in done) return false
        prefs.edit().putStringSet(KEY_RATED_GAMES, (done.toList().takeLast(50) + gameId).toHashSet()).commit()
        return true
    }

    var onlineTimeControl: String?
        get() = prefs.getString(KEY_ONLINE_TC, null)
        set(v) { prefs.edit().putString(KEY_ONLINE_TC, v).commit() }
    var onlineFilter: String?
        get() = prefs.getString(KEY_ONLINE_FILTER, null)
        set(v) { prefs.edit().putString(KEY_ONLINE_FILTER, v).commit() }

    /** True once the player chose "Play as Guest" on the welcome screen. */
    val guestMode: Flow<Boolean> = context.settingsStore.data.map { it[guestKey] ?: false }
    suspend fun setGuestMode(on: Boolean) = context.settingsStore.edit { it[guestKey] = on }

    val boardTheme: Flow<BoardTheme> = context.settingsStore.data.map { BoardTheme.byId(it[themeKey]) }

    /** Older versions only had an on/off switch; "off" becomes the Muted pack. */
    val soundPack: Flow<SoundPack> = context.settingsStore.data.map {
        it[soundPackKey]?.let(SoundPack::byId) ?: if (it[legacySoundKey] == false) SoundPack.MUTED else SoundPack.DEFAULT
    }

    val moveStyle: Flow<MoveStyle> = context.settingsStore.data.map { MoveStyle.byId(it[moveStyleKey]) }
    suspend fun setMoveStyle(s: MoveStyle) = context.settingsStore.edit { it[moveStyleKey] = s.id }
    suspend fun setBoardTheme(t: BoardTheme) = context.settingsStore.edit { it[themeKey] = t.id }
    suspend fun setSoundPack(p: SoundPack) = context.settingsStore.edit { it[soundPackKey] = p.id }

    companion object {
        private const val KEY_BOT_ELO = "default_bot_elo"
        private const val KEY_BOT_COLOR = "default_bot_color"
        private const val KEY_PUZZLE_ELO = "user_puzzle_elo"
        private const val KEY_PUZZLE_ATTEMPTS = "puzzle_attempts"
        private const val KEY_PUZZLE_SOLVED_COUNT = "puzzle_solved_count"
        private const val KEY_SOLVED = "solved_puzzle_ids"
        private const val KEY_FAILED = "failed_puzzle_history"
        private const val KEY_PUZZLE_TIER = "puzzle_tier"
        private const val KEY_TV_CHANNEL = "tv_channel"
        private const val KEY_MOVE_TIMER = "move_timer_enabled"
        private const val KEY_SHOW_ACCURACY = "show_move_accuracy"
        private const val KEY_SHOW_HINTS = "show_move_hints"
        private const val KEY_TIMER_PRESET = "move_timer_preset"
        private const val KEY_PREDICTIONS = "move_predictions_enabled"
        private const val KEY_LIVE_COACH = "live_coach_enabled"
        private const val KEY_TWO_PLAYER_VIEW = "two_player_view"
        private const val KEY_THEME_COLOR = "theme_color"
        private const val KEY_LEARN_CODE = "learn_unlocked_by_code"
        private const val KEY_TWO_PLAYER_BADGES = "two_player_badges"
        private const val KEY_GAME_CLOCK = "two_player_clock"
        private const val UNTIMED = "untimed"
        private const val KEY_TOUR_SEEN = "app_tour_seen"
        private const val KEY_LANGUAGE = "app_language"
        private const val KEY_ON_BOARD = "on_leaderboard"
        private const val KEY_USERNAME = "username"
        private const val KEY_OPEN_GAME = "open_game_"
        private const val KEY_GUEST = "guest_number"
        private const val KEY_ONLINE_ELO = "online_elo"
        private const val KEY_ONLINE_GAMES = "online_games_played"
        private const val KEY_RATED_GAMES = "online_rated_game_ids"
        private const val KEY_ONLINE_TC = "online_time_control"
        private const val KEY_ONLINE_FILTER = "online_rating_filter"

        /** "id:attempt,id:attempt" */
        fun encodeFailed(m: Map<String, Int>) = m.entries.joinToString(",") { "${it.key}:${it.value}" }
        fun decodeFailed(s: String?): Map<String, Int> = s.orEmpty().split(',').mapNotNull { e ->
            val i = e.lastIndexOf(':'); if (i <= 0) null else e.substring(0, i) to (e.substring(i + 1).toIntOrNull() ?: return@mapNotNull null)
        }.toMap()
    }
}
