package com.mrchess.app.ui

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.mrchess.app.MrChessApp
import android.app.Activity
import com.mrchess.app.audio.SoundPack
import com.mrchess.app.data.Connectivity
import com.mrchess.app.data.GameRecordEntity
import com.mrchess.app.data.ProgressSync
import com.mrchess.app.data.SyncStatus
import com.mrchess.app.vision.ImageToFen
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ThemeColor
import com.mrchess.app.vision.Recognition
import com.mrchess.app.data.ReviewDatabase
import com.mrchess.app.premium.QuotaStatus
import com.mrchess.app.premium.ShopState
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.premium.Tier
import com.mrchess.core.rules.ClockPreset
import com.mrchess.core.rules.GameTimeline
import com.mrchess.core.rules.Pgn
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side
import com.mrchess.core.online.OnlinePlay
import com.mrchess.core.puzzle.PuzzleRating
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** PLAY, LEARN, PUZZLES, TV and MORE are the five tabs; IMPORT, REVIEW, SETTINGS and HELP and LEADERBOARD open from More. */
enum class Screen(val inMore: Boolean = false) { PLAY, LEARN, PUZZLES, TV, MORE(true), IMPORT(true), REVIEW(true), SETTINGS(true), HELP(true), LEADERBOARD(true) }

/** The three tabs at the top of the Play hub. */
enum class PlayMode(val label: String) { BOT("Play Bot"), TWO_PLAYER("Two Player"), ONLINE("Play Online") }

data class ImportState(
    val text: String = "",
    val recognizing: Boolean = false,
    val recognition: Recognition? = null,
    val sideToMove: Side = Side.WHITE,
    val blackAtBottom: Boolean = false,
    val error: String? = null,
)

class MainViewModel(app: Application) : AndroidViewModel(app) {
    private val ctx get() = getApplication<Application>()
    private val mrApp get() = getApplication<MrChessApp>()
    private val history get() = mrApp.history
    private var visionInstance: ImageToFen? = null
    private val vision: ImageToFen get() = visionInstance ?: ImageToFen(ctx).also { visionInstance = it }

    val narrator get() = mrApp.narrator
    val sounds get() = mrApp.sounds

    private val _screen = MutableStateFlow(Screen.PLAY)
    val screen: StateFlow<Screen> = _screen
    private val _import = MutableStateFlow(ImportState())
    val importState: StateFlow<ImportState> = _import
    val saved: StateFlow<List<GameRecordEntity>> =
        mrApp.history.games.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val soundPack: StateFlow<SoundPack> = mrApp.settings.soundPack.stateIn(viewModelScope, SharingStarted.Eagerly, SoundPack.DEFAULT)
    val boardTheme: StateFlow<BoardTheme> = mrApp.settings.boardTheme.stateIn(viewModelScope, SharingStarted.Eagerly, BoardTheme.DEFAULT)
    val cloudAvailable: Boolean get() = history.cloud.available
    val cloudAccount: StateFlow<String?> get() = history.cloud.account
    val cloudName: StateFlow<String?> get() = history.cloud.profileName
    val moveStyle: StateFlow<MoveStyle> = mrApp.settings.moveStyle.stateIn(viewModelScope, SharingStarted.Eagerly, MoveStyle.DEFAULT)
    private val _showMoveStyles = MutableStateFlow(false)
    val showMoveStyles: StateFlow<Boolean> = _showMoveStyles
    private val _showThemeSheet = MutableStateFlow(false)
    val showThemeSheet: StateFlow<Boolean> = _showThemeSheet
    private val _playMode = MutableStateFlow(PlayMode.BOT)
    /** Play hub tab: Play Bot, Two Player or Play Online. */
    val playMode: StateFlow<PlayMode> = _playMode
    fun setPlayMode(m: PlayMode) {
        _playMode.value = m
        narrator.stop()
        activate()
    }

    private val _showSoundSheet = MutableStateFlow(false)
    val showSoundSheet: StateFlow<Boolean> = _showSoundSheet
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message

    /** Read synchronously from SharedPreferences, so the very first frame shows the saved bot. */
    val botDefaults: StateFlow<BotDefaults> = mrApp.settings.botDefaults
    private val _pendingNewGame = MutableStateFlow(false)
    /** "+ New Game" was tapped in Import/Review: the Play tab should open its New Game dialog. */
    val pendingNewGame: StateFlow<Boolean> = _pendingNewGame

    /** First-launch gate: null while settings load, true = show the welcome / sign-in screen. */
    val showWelcome: StateFlow<Boolean?> = combine(mrApp.settings.guestMode, history.cloud.account) { guest, account -> !guest && account == null }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)
    private val _showAuth = MutableStateFlow(false)
    /** The sign-in screen opened later from ⋮ or the Review tab. */
    val showAuth: StateFlow<Boolean> = _showAuth
    private val _authBusy = MutableStateFlow(false)
    val authBusy: StateFlow<Boolean> = _authBusy

    /** The code typed into any Premium lock; it opens everything on this phone. */
    val codeUnlock get() = mrApp.codeUnlock
    private val _locked = MutableStateFlow<LockedFeature?>(null)
    /** A locked feature was tapped: the unlock sheet is open for it. */
    val lockedFeature: StateFlow<LockedFeature?> = _locked
    fun askToUnlock(f: LockedFeature) { _locked.value = f }
    fun closeUnlock() { _locked.value = null }

    /** Two Player "Move badges": on only with a paid plan (or the code) and the player's switch. */
    val twoPlayerBadges: StateFlow<Boolean> by lazy {
        combine(mrApp.settings.twoPlayerBadges, tier) { on, t -> on && t.paid }.stateIn(viewModelScope, SharingStarted.Eagerly, mrApp.settings.twoPlayerBadges.value && tier.value.paid)
    }
    fun setTwoPlayerBadges(on: Boolean) {
        if (on && !tier.value.paid) askToUnlock(LockedFeature("Move badges in Two Player", "Brilliant, Best, Book, Mistake and the other move types appear on the board after every move of both players.") { setTwoPlayerBadges(true) })
        else mrApp.settings.setTwoPlayerBadges(on)
    }
    val gameClock: StateFlow<ClockPreset?> get() = mrApp.settings.gameClock
    fun setGameClock(p: ClockPreset?) = mrApp.settings.setGameClock(p)

    fun askForInsights() = askToUnlock(LockedFeature("Live insights", "Today's free game reviews are used up. Accuracy, move badges, hints, Game Summary and Game Review open again at midnight, or now with Premium."))

    private fun controller(mode: SessionMode) =
        WorkspaceController(
            ctx, viewModelScope, mode, sounds, history,
            timerEnabled = mrApp.settings.moveTimer, timerPreset = mrApp.settings.timerPreset,
            coach = mrApp.settings.liveCoach, setCoach = mrApp.settings::setLiveCoach,
            quota = mrApp.quota, onLocked = ::askForInsights,
            insightsOn = if (mode != SessionMode.TWO_PLAYER) mrApp.settings.showMoveAccuracy
                else combine(mrApp.settings.showMoveAccuracy, twoPlayerBadges) { a, b -> a || b }.stateIn(viewModelScope, SharingStarted.Eagerly, true),
            gameClock = mrApp.settings.gameClock, onGameEnded = mrApp.ads::gameFinished,
        )

    // ------------------------------------------------------------------ plans, daily reviews, ads

    val tier: StateFlow<Tier> get() = mrApp.quota.tier
    val shop: StateFlow<ShopState> get() = mrApp.entitlements.shop
    val quota: StateFlow<QuotaStatus> get() = mrApp.quota.status
    val ads get() = mrApp.ads
    /** Debug builds only: pretend to own a plan. */
    val debugTier get() = mrApp.debugTier
    fun resetReviews() = mrApp.quota.resetForTesting()
    fun buy(activity: Activity, plan: Tier) = mrApp.entitlements.buy(activity, plan)
    private val _restoring = MutableStateFlow(false)
    val restoring: StateFlow<Boolean> = _restoring
    fun restorePurchases() {
        if (_restoring.value) return
        _restoring.value = true
        viewModelScope.launch {
            _message.value = mrApp.entitlements.restore()
            _restoring.value = false
        }
    }

    /** Games from Chess.com and Lichess. */
    val gamesImport by lazy {
        ImportController(viewModelScope, ReviewDatabase.get(ctx).imported(), ctx.getSharedPreferences("mrchess_import", android.content.Context.MODE_PRIVATE), { Connectivity.isOnline(ctx) })
    }
    fun reviewImported(g: PublicGame) {
        viewModelScope.launch {
            val t = withContext(Dispatchers.Default) { runCatching { GameTimeline.fromGame(Pgn.parse(g.pgn), atEnd = false).withTag(WorkspaceController.GAME_ID, g.id) }.getOrNull() }
                ?: run { _message.value = "Could not open that game"; return@launch }
            openReview(t, "${g.white} vs ${g.black}")
            if (g.userSide == Side.BLACK && _reviewWs.value?.state?.value?.flipped == false) _reviewWs.value?.flip()
        }
    }

    /** ⋮ "Move timer" (Play Bot and Two Player think time); persisted. */
    val moveTimer: StateFlow<Boolean> get() = mrApp.settings.moveTimer
    /** ⋮ "Timer Preset" (Blitz / Standard / Deep Thinking); persisted. */
    val timerPreset: StateFlow<com.mrchess.core.learn.TimerPreset> get() = mrApp.settings.timerPreset
    fun setTimerPreset(p: com.mrchess.core.learn.TimerPreset) = mrApp.settings.setTimerPreset(p)
    fun setMoveTimer(on: Boolean) = mrApp.settings.setMoveTimer(on)

    /** ⋮ "Show Move Accuracy" (live accuracy chips, move badges, per-move accuracy); persisted. */
    val showMoveAccuracy: StateFlow<Boolean> get() = mrApp.settings.showMoveAccuracy
    fun setShowMoveAccuracy(on: Boolean) = mrApp.settings.setShowMoveAccuracy(on)

    /** ⋮ "Move predictions" (pre-move quality chips); persisted. */
    val movePredictions: StateFlow<Boolean> get() = mrApp.settings.movePredictions
    fun setMovePredictions(on: Boolean) = mrApp.settings.setMovePredictions(on)

    /** ⋮ "Show Move Hints" (legal-move dots in Play Bot and Two Player); persisted. */
    val showMoveHints: StateFlow<Boolean> get() = mrApp.settings.showMoveHints
    fun setShowMoveHints(on: Boolean) = mrApp.settings.setShowMoveHints(on)

    /** "Live coach" on every board; persisted. */
    val liveCoach: StateFlow<Boolean> get() = mrApp.settings.liveCoach
    fun setLiveCoach(on: Boolean) = mrApp.settings.setLiveCoach(on)

    /** How the Two Player board faces the players; persisted. */
    val twoPlayerView: StateFlow<TwoPlayerView> get() = mrApp.settings.twoPlayerView
    fun setTwoPlayerView(v: TwoPlayerView) { mrApp.settings.setTwoPlayerView(v); twoPlayer.setTwoPlayerView(v) }

    val themeColor: StateFlow<ThemeColor> get() = mrApp.settings.themeColor
    fun setThemeColor(c: ThemeColor) { mrApp.settings.setThemeColor(c); MrTokens.themeColor = c }
    val language: StateFlow<AppLanguage> get() = mrApp.settings.language
    fun setLanguage(l: AppLanguage) { mrApp.settings.setLanguage(l); AppLanguage.current = l }

    private val _sheet = MutableStateFlow<InfoSheet?>(null)
    /** Premium, Support & Payment, Help or About, open over any screen. */
    val sheet: StateFlow<InfoSheet?> = _sheet
    fun openSheet(s: InfoSheet) { _sheet.value = s }
    fun closeSheet() { _sheet.value = null }

    val puzzles by lazy { PuzzleController(viewModelScope, mrApp.settings, sounds, onHistoryChanged = { }) }

    /** Lichess Live TV (streams only while the TV tab is visible). */
    val tv by lazy { LiveTvController(ctx, viewModelScope, mrApp.settings, sounds) }

    // ------------------------------------------------------------------ profile & online

    val online: OnlinePlay = createOnlinePlay()
    val cloudPhoto: StateFlow<String?> get() = history.cloud.photoUrl

    /** The @username: the one the player chose, else a handle derived from the account name / e-mail. */
    val username: StateFlow<String> = combine(mrApp.settings.username, history.cloud.profileName, history.cloud.account) { u, n, e ->
        u ?: Profile.defaultHandle(n, e, mrApp.settings.guestNumber)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, mrApp.settings.username.value ?: Profile.defaultHandle(null, null, mrApp.settings.guestNumber))

    val profileStats: StateFlow<ProfileStats> = combine(mrApp.settings.puzzleHistory, mrApp.settings.onlineElo, saved) { ph, elo, games ->
        ProfileStats(puzzleRating = ph.elo, puzzleProvisional = ph.attempts < PuzzleRating.PROVISIONAL, onlineRating = elo,
            gamesPlayed = games.size, averageAccuracy = Profile.averageAccuracy(games))
    }.stateIn(viewModelScope, SharingStarted.Eagerly, ProfileStats())

    private val _showProfile = MutableStateFlow(false)
    /** The profile card opened from ⋮ → Profile / Account. */
    val showProfile: StateFlow<Boolean> = _showProfile
    fun openProfile() { _showProfile.value = true }
    /** Opens the profile straight into Edit Profile (the edit badge on the Review tab's card). */
    fun editProfile() { _showProfile.value = true; profile.openEditor() }
    fun closeProfile() { _showProfile.value = false }

    /** Saves a new @username; returns an error message, or null when it was saved. */
    fun setUsername(raw: String): String? {
        val name = Profile.sanitize(raw) ?: return "Use 3–20 letters, digits or underscores."
        mrApp.settings.setUsername(name)
        pushProfileSoon()
        return null
    }

    val onlineController: OnlineController by lazy {
        OnlineController(ctx, viewModelScope, online, mrApp.settings, sounds, history, username, onReview = ::reviewOnline, onRatingChanged = ::pushProfileSoon,
            onGameFinished = { opp, room -> mrApp.ads.gameFinished(); profile.onGameFinished(opp, room) })
    }

    val leaderboard: LeaderboardController by lazy { LeaderboardController(ctx, viewModelScope, online, mrApp.settings) }
    /** Joining needs an account, so that a rating belongs to one player and survives a new phone. */
    fun setOnLeaderboard(on: Boolean) {
        if (!Connectivity.isOnline(ctx)) { _message.value = Connectivity.OFFLINE_MESSAGE; return }
        mrApp.settings.setOnLeaderboard(on); pushProfileSoon()
    }

    /** Puzzles, Learn and social state per account, synced to users/{uid}/data with an offline queue. */
    val progressSync = ProgressSync(ctx, viewModelScope, mrApp.settings.progress, online, history.cloud.account)
    val syncStatus: StateFlow<SyncStatus> get() = progressSync.status

    /** Full profile screen: stats, history and social. */
    val profile: ProfileController by lazy {
        ProfileController(ctx, viewModelScope, saved, mrApp.settings.progress, online, history.cloud.account, mrApp.settings.onlineElo, username,
            hostRoom = { code, tc, color, rated ->
                _showProfile.value = false
                _playMode.value = PlayMode.ONLINE
                go(Screen.PLAY)
                onlineController.joinRoom(code, tc, color, rated)
            },
            saveUsername = { n -> mrApp.settings.setUsername(n); pushProfileSoon() })
    }

    /** A challenge link (mrchess://challenge?…) opened the app. */
    fun openLink(uri: String) {
        val c = com.mrchess.core.social.ChallengeLink.parse(uri)
        if (c != null) {
            if (!online.available) { _message.value = "Online play isn't set up in this build."; return }
            profile.accept(c)
            _message.value = "Joining @${c.from}'s ${c.timeControl.label} challenge (code ${c.code})…"
        } else if (uri.startsWith("${com.mrchess.core.social.ChallengeLink.SCHEME}://invite")) {
            val from = Regex("from=([^&]+)").find(uri)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }
            if (from != null) {
                val now = System.currentTimeMillis()
                mrApp.settings.progress.updateSocial { it.addFriend(com.mrchess.core.social.Friend(from, null, "invite", now), now) }
                _message.value = "@$from was added to your friends. Challenge them from your Profile."
            }
        }
    }

    /** Opens a saved game in Review, at [ply] (0-based move index) when given. */
    fun reviewSavedAt(id: String, ply: Int?) {
        val title = saved.value.firstOrNull { it.id == id }?.title ?: "Game review"
        val origin = currentOrigin()
        viewModelScope.launch {
            val t = history.load(id) ?: run { _message.value = "Could not open that game"; return@launch }
            _showProfile.value = false
            openReview(t, title, id, origin)
            if (ply != null) _reviewWs.value?.goTo(ply + 1)
        }
    }

    private var profileJob: kotlinx.coroutines.Job? = null
    /** Backs up username, puzzle history and online rating to users/{uid} (signed-in accounts only). */
    fun pushProfileSoon() {
        if (!online.available || history.cloud.account.value == null || !Connectivity.isOnline(ctx)) return
        profileJob?.cancel()
        profileJob = viewModelScope.launch {
            kotlinx.coroutines.delay(1_500)
            online.saveProfile(Profile.toCloud(username.value, mrApp.settings.puzzleHistory.value, mrApp.settings.onlineElo.value, mrApp.settings.onlineGames) + ("onLeaderboard" to mrApp.settings.onLeaderboard.value))
            // Public @username → uid entry, so friends can find and challenge this player.
            kotlinx.coroutines.withTimeoutOrNull(15_000) { online.claimUsername(username.value, mrApp.settings.onlineElo.value, mrApp.settings.onlineElo.value.takeIf { mrApp.settings.onLeaderboard.value && mrApp.settings.onlineGames > 0 }) }
            leaderboard.changed(); if (_screen.value == Screen.LEADERBOARD) leaderboard.refresh()
        }
    }

    /** After sign-in: merge the cloud profile into this phone's, then back up the result. */
    private suspend fun pullProfile() {
        if (!online.available || !Connectivity.isOnline(ctx)) return
        val remote = online.loadProfile().getOrNull() ?: return
        val st = mrApp.settings
        (remote["username"] as? String)?.let { if (st.username.value == null) st.setUsername(it) }
        (remote["onLeaderboard"] as? Boolean)?.let { if (!st.leaderboardAnswered) st.setOnLeaderboard(it) }
        // Puzzles, Learn and social state are merged by ProgressSync (users/{uid}/data).
        val games = (remote["onlineGames"] as? Number)?.toInt() ?: 0
        if (games > st.onlineGames) (remote["onlineElo"] as? Number)?.toInt()?.let { st.setOnlineElo(it, games) }
        pushProfileSoon()
    }

    private fun createOnlinePlay(): OnlinePlay = runCatching {
        if (!history.cloud.available) return OnlinePlay.Disabled
        Class.forName("com.mrchess.cloudsync.FirebaseOnlinePlay").getConstructor(android.content.Context::class.java).newInstance(ctx) as OnlinePlay
    }.getOrDefault(OnlinePlay.Disabled)

    private fun reviewOnline(t: GameTimeline, title: String) {
        if (t.nodes.isEmpty()) return
        openReview(t.toStart(), title)
    }
    val play = controller(SessionMode.PLAY_AI)
    val twoPlayer = controller(SessionMode.TWO_PLAYER).also { it.newTwoPlayerGame(); it.setTwoPlayerView(mrApp.settings.twoPlayerView.value) }

    /** Learn tab: Classic Basics, Practice (positions against the bot) and Opening Practice. */
    val learn by lazy {
        LearnController(
            viewModelScope, sounds, mrApp.settings.progress,
            practice = WorkspaceController(ctx, viewModelScope, SessionMode.PLAY_AI, sounds, history, thinkTime = false,
                coach = mrApp.settings.liveCoach, setCoach = mrApp.settings::setLiveCoach),
            initialTab = LearnTab.byId(mrApp.settings.learnTab),
            onTabChanged = { mrApp.settings.learnTab = it.id },
            onChanged = { activate() },
            premium = tier.map { it.paid }, onLocked = ::askToUnlock,
        )
    }
    private val _importWs = MutableStateFlow<WorkspaceController?>(null)
    val importWorkspace: StateFlow<WorkspaceController?> = _importWs
    private val _reviewWs = MutableStateFlow<WorkspaceController?>(null)
    val reviewWorkspace: StateFlow<WorkspaceController?> = _reviewWs

    // Read by activate(), so they must be initialised before the init block below runs it. They used
    // to be declared after it: on a cold start activate() saw appVisible = false, onStart then found
    // it already true, and the Play board stayed inactive (no bot move, no move timer) until the
    // player changed tab or left the app and came back.
    private var learnStarted = false
    private var appVisible = true

    init {
        // Cold start: the saved default bot (SharedPreferences, read synchronously) is set up
        // before the first frame, so the header, the engine strength and the New Game slider all
        // start at the saved Elo instead of flashing 1500.
        MrTokens.themeColor = mrApp.settings.themeColor.value
        AppLanguage.current = mrApp.settings.language.value
        val d = mrApp.settings.readBotDefaults()
        play.newGame(if (d.saved) d.color.resolve() else Side.WHITE, d.elo)
        mrApp.settings.openGame(PlayMode.BOT.name)?.let(play::resume)
        mrApp.settings.openGame(PlayMode.TWO_PLAYER.name)?.let(twoPlayer::resume)
        activate()
        viewModelScope.launch {
            // Defaults saved by 1.6 or earlier live in DataStore: copy them over once.
            val migrated = mrApp.settings.migrateBotDefaults()
            if (migrated != null && play.state.value.timeline.nodes.isEmpty()) play.newGame(migrated.color.resolve(), migrated.elo)
        }
        viewModelScope.launch {
            history.cloud.account.collect { acc -> if (acc != null) pullProfile() }
        }
        viewModelScope.launch {
            history.migrateLegacyPgnFiles()
            history.requestSync() // background, and skipped while offline
        }
        viewModelScope.launch { soundPack.collect { sounds.pack = it } }
        viewModelScope.launch { mrApp.entitlements.messages.collect { _message.value = it } }
        mrApp.quota.refresh()
        mrApp.entitlements.refresh() // silent: restores the plan at every launch
    }

    private var helpFrom = Screen.MORE

    fun go(s: Screen) {
        if (s == Screen.LEARN) learnStarted = true
        val was = _screen.value
        if (s == Screen.HELP && was != Screen.HELP) helpFrom = if (was == Screen.SETTINGS) was else Screen.MORE
        _screen.value = s
        narrator.stop()
        activate()
        if (s == Screen.PUZZLES && was != Screen.PUZZLES) puzzles.onOpened()
    }

    private val _tour = MutableStateFlow<TourStep?>(null)
    /** The walkthrough's current step; null while it isn't running. */
    val tour: StateFlow<TourStep?> = _tour
    /** After the welcome screen, once; a file or link that opened the app comes first. */
    fun tourIfNew() { if (!mrApp.settings.tourSeen && _screen.value == Screen.PLAY && _tour.value == null) startTour() }
    fun startTour() { setPlayMode(PlayMode.BOT); showTour(TourStep.WELCOME) }
    fun tourNext() { _tour.value?.let { s -> TourStep.entries.getOrNull(s.ordinal + 1)?.let(::showTour) ?: endTour() } }
    fun tourBack() { _tour.value?.let { s -> TourStep.entries.getOrNull(s.ordinal - 1)?.let(::showTour) } }
    fun endTour() { mrApp.settings.tourSeen = true; _tour.value = null; go(Screen.PLAY) }
    private fun showTour(s: TourStep) { if (_screen.value != s.screen) go(s.screen); _tour.value = s }

    /** Only the visible session may use the engine. */
    private fun activate() {
        val s = _screen.value
        val visible = appVisible
        play.setActive(visible && s == Screen.PLAY && playMode.value == PlayMode.BOT)
        twoPlayer.setActive(visible && s == Screen.PLAY && playMode.value == PlayMode.TWO_PLAYER)
        if (learnStarted) learn.practice.setActive(visible && s == Screen.LEARN && learn.state.value.practiceLesson != null)
        _importWs.value?.setActive(visible && s == Screen.IMPORT)
        _reviewWs.value?.setActive(visible && s == Screen.REVIEW)
    }

    /** MainActivity onStart / onStop: boards (engine and Play think-timers) pause while the app is in the background. */
    fun setAppVisible(v: Boolean) {
        if (appVisible == v) return
        appVisible = v
        activate()
        if (!v) {
            // Android may close the app from here on without another word.
            mrApp.settings.keepGame(PlayMode.BOT.name, play.keep())
            mrApp.settings.keepGame(PlayMode.TWO_PLAYER.name, twoPlayer.keep())
        }
        if (v) {
            progressSync.requestSync()
            mrApp.quota.refresh() // a new day may have begun
            mrApp.entitlements.refresh()
        }
    }

    private val _voiceSheet = MutableStateFlow(false)
    /** The coach's voices: listen, download, switch, delete. */
    val showVoiceSheet: StateFlow<Boolean> = _voiceSheet
    fun openVoiceSheet() { narrator.stop(); _voiceSheet.value = true }
    fun closeVoiceSheet() { _voiceSheet.value = false }

    fun openSoundSheet() { _showSoundSheet.value = true }
    fun closeSoundSheet() { _showSoundSheet.value = false }
    fun setSoundPack(p: SoundPack) {
        sounds.preview(p)
        viewModelScope.launch { mrApp.settings.setSoundPack(p) }
    }

    fun openMoveStyles() { _showMoveStyles.value = true }
    fun closeMoveStyles() { _showMoveStyles.value = false }
    fun setMoveStyle(s: MoveStyle) { viewModelScope.launch { mrApp.settings.setMoveStyle(s) } }

    fun openThemeSheet() { _showThemeSheet.value = true }
    fun closeThemeSheet() { _showThemeSheet.value = false }
    fun setBoardTheme(t: BoardTheme) {
        viewModelScope.launch { mrApp.settings.setBoardTheme(t) }
        _showThemeSheet.value = false
    }


    fun clearMessage() { _message.value = null }

    // ------------------------------------------------------------------ cloud backup

    fun signIn(activity: Activity) = authenticate { history.cloud.signIn(activity) }

    fun signInWithEmail(email: String, password: String, create: Boolean) =
        authenticate { history.cloud.signInWithEmail(email.trim(), password, create) }

    fun resetPassword(email: String) {
        if (!Connectivity.isOnline(ctx)) { _message.value = Connectivity.OFFLINE_MESSAGE; return }
        viewModelScope.launch {
            history.cloud.sendPasswordReset(email.trim())
                .onSuccess { _message.value = "Password reset e-mail sent to ${email.trim()}." }
                .onFailure { e -> _message.value = e.message ?: "Could not send the reset e-mail" }
        }
    }

    private fun authenticate(block: suspend () -> Result<String>) {
        if (_authBusy.value) return
        if (!Connectivity.isOnline(ctx)) { _message.value = Connectivity.OFFLINE_MESSAGE; return }
        viewModelScope.launch {
            _authBusy.value = true
            try {
                block()
                    .onSuccess { email ->
                        _showAuth.value = false
                        _message.value = "Signed in as $email. Merging your games with the cloud…"
                        // Sync in the background; the sign-in screen closes at once.
                        viewModelScope.launch {
                            history.sync()
                                .onSuccess { _message.value = "Signed in as $email. Your game history is backed up and synced." }
                                .onFailure { e -> _message.value = "Signed in as $email, but backup failed: ${e.message}" }
                        }
                    }
                    .onFailure { e -> if (e !is kotlinx.coroutines.CancellationException) _message.value = e.message ?: "Sign-in failed" }
            } finally {
                _authBusy.value = false
            }
        }
    }

    fun continueAsGuest() {
        _showAuth.value = false
        viewModelScope.launch { mrApp.settings.setGuestMode(true) }
    }

    fun openAuth() { _showAuth.value = true }
    fun closeAuth() { _showAuth.value = false }

    // ------------------------------------------------------------------ new game plumbing

    fun botGameStarted(elo: Int, color: SideChoice, save: Boolean) {
        if (save) mrApp.settings.setBotDefaults(elo, color) // commit(): survives an immediate force-close
    }

    fun newGameFromElsewhere() {
        _pendingNewGame.value = true
        _playMode.value = PlayMode.BOT
        go(Screen.PLAY)
    }

    fun newGameOpened() { _pendingNewGame.value = false }

    private val _signingOut = MutableStateFlow(false)
    /** True while a sign-out runs: the Sign Out button shows a spinner and repeated taps are ignored. */
    val signingOut: StateFlow<Boolean> = _signingOut

    fun signOut() {
        if (_signingOut.value) return // debounce: one sign-out at a time
        _signingOut.value = true
        viewModelScope.launch {
            val ok = runCatching { kotlinx.coroutines.withTimeout(10_000) { history.cloud.signOut() } }.isSuccess
            _signingOut.value = false
            if (ok) _showProfile.value = false
            else _message.value = "Sign out did not finish. Check your connection and try again."
        }
    }

    fun syncNow() {
        viewModelScope.launch {
            history.sync()
                .onSuccess { if (history.cloud.account.value != null) _message.value = "Games backed up and synced." }
                .onFailure { e -> _message.value = "Sync failed: ${e.message}" }
        }
    }

    fun clearHistory(alsoCloud: Boolean) {
        viewModelScope.launch { history.clear(alsoCloud) }
    }

    // ------------------------------------------------------------------ import

    fun setImportText(t: String) = _import.update { it.copy(text = t, error = null) }

    private fun openImported(t: GameTimeline, title: String) {
        _importWs.value?.setActive(false)
        val c = controller(SessionMode.IMPORT_ANALYSIS)
        c.load(t, title)
        _importWs.value = c
        _screen.value = Screen.IMPORT
        activate()
    }

    fun closeImported() {
        _importWs.value?.setActive(false)
        _importWs.value = null
        narrator.stop()
    }

    /** Accepts a FEN, a PGN, or a bare SAN move list. */
    fun importText() {
        val t = _import.value.text.trim()
        if (t.isEmpty()) return
        val looksFen = t.count { it == '/' } == 7 && !t.contains('[') && t.lines().size == 1
        try {
            if (looksFen) {
                val problems = Position.validate(t)
                if (problems.isNotEmpty()) throw IllegalArgumentException(problems.joinToString("; "))
                openImported(GameTimeline(Position.fromFen(t).toFen()), "Imported position")
            } else {
                val g = Pgn.parse(t)
                openImported(GameTimeline.fromGame(g), "${g.tags["White"] ?: "White"} vs ${g.tags["Black"] ?: "Black"}")
            }
        } catch (e: Exception) {
            _import.update { it.copy(error = e.message ?: "Could not read FEN/PGN") }
        }
    }

    /** Opens a pasted PGN in the review workspace (full annotation + summary). */
    fun reviewPgn(text: String) {
        runCatching { Pgn.parse(text) }
            .onSuccess { g -> openReview(GameTimeline.fromGame(g, atEnd = false), "${g.tags["White"] ?: "White"} vs ${g.tags["Black"] ?: "Black"}") }
            .onFailure { e -> _import.update { it.copy(error = e.message) } }
    }

    fun importImage(uri: Uri) {
        gamesImport.setSource(ImportSource.MANUAL)
        _screen.value = Screen.IMPORT
        closeImported()
        _import.update { it.copy(recognizing = true, recognition = null, error = null) }
        viewModelScope.launch {
            try {
                val r = withContext(Dispatchers.Default) { vision.recognize(uri) }
                _import.update { it.copy(recognizing = false, recognition = r, blackAtBottom = r.likelyBlackAtBottom) }
            } catch (e: Exception) {
                _import.update { it.copy(recognizing = false, error = "Could not recognise a board: ${e.message}") }
            }
        }
    }

    fun setImportSide(side: Side) = _import.update { it.copy(sideToMove = side) }
    fun setBlackAtBottom(v: Boolean) = _import.update { it.copy(blackAtBottom = v) }

    fun recognizedFen(): String? {
        val s = _import.value
        return s.recognition?.toFen(s.sideToMove, s.blackAtBottom)
    }

    fun analyzeRecognized() {
        val fen = recognizedFen() ?: return
        val problems = Position.validate(fen)
        if (problems.isNotEmpty()) { _import.update { it.copy(error = problems.joinToString("; ")) }; return }
        openImported(GameTimeline(Position.fromFen(fen).toFen()), "Screenshot position")
    }

    fun playFromHere(fen: String, side: Side) {
        val problems = Position.validate(fen)
        if (problems.isNotEmpty()) { _import.update { it.copy(error = problems.joinToString("; ")) }; return }
        val engine = WorkspaceController.engineLabel(play.state.value.elo)
        val t = GameTimeline(Position.fromFen(fen).toFen(), tags = mapOf("White" to if (side == Side.WHITE) "You" else engine, "Black" to if (side == Side.BLACK) "You" else engine))
        play.newGame(side, play.state.value.elo)
        play.load(t, WorkspaceController.defaultTitle(SessionMode.PLAY_AI, play.state.value.elo))
        _playMode.value = PlayMode.BOT
        go(Screen.PLAY)
    }

    fun editRecognizedAsText() {
        val fen = recognizedFen() ?: return
        _import.update { it.copy(text = fen, recognition = null) }
    }

    // ------------------------------------------------------------------ review

    fun deleteSaved(g: GameRecordEntity) {
        viewModelScope.launch { history.delete(g.id) }
    }

    fun reviewSaved(g: GameRecordEntity) {
        viewModelScope.launch {
            val t = history.load(g.id) ?: run { _message.value = "Could not open that game"; return@launch }
            openReview(t, g.title, g.id)
        }
    }

    /** Where a Review was opened from, so Back returns exactly there. */
    private data class ReviewOrigin(val screen: Screen, val playMode: PlayMode, val profile: Boolean)
    private var reviewOrigin: ReviewOrigin? = null

    private fun openReview(t: GameTimeline, title: String, recordId: String? = null, origin: ReviewOrigin? = currentOrigin()) {
        // The daily limit is checked here once for every way into Review.
        if (!mrApp.quota.allows(t.tags[WorkspaceController.GAME_ID] ?: WorkspaceController.gameIdOf(t))) { askForInsights(); return }
        reviewOrigin = origin
        _reviewWs.value?.setActive(false)
        val c = controller(SessionMode.POST_GAME_REVIEW)
        c.load(t, title, recordId)
        _reviewWs.value = c
        _screen.value = Screen.REVIEW
        activate()
    }

    fun closeReview() {
        _reviewWs.value?.setActive(false)
        _reviewWs.value = null
        reviewOrigin = null
        narrator.stop()
    }

    private fun currentOrigin() = ReviewOrigin(_screen.value, _playMode.value, _showProfile.value)

    /** Leaves an open Review for the screen it came from (Play, Import, Profile, the games list…). */
    private fun leaveReview() {
        val o = reviewOrigin
        closeReview()
        when {
            o == null -> go(Screen.PLAY) // opened from outside the app's own screens: back to the root
            o.screen == Screen.REVIEW -> Unit // the saved-games list
            else -> {
                _playMode.value = o.playMode
                go(o.screen)
            }
        }
        if (o?.profile == true) _showProfile.value = true
    }

    /**
     * System / predictive Back, one step at a time: an open sheet or the coach card first, then
     * a sub-step of the screen (a lesson, an imported board, a TV game), then the screen the user
     * came from; from any other tab back to Play. Returns false only on the Play root.
     */
    fun onBack(): Boolean {
        if (_showMoveStyles.value) { closeMoveStyles(); return true }
        if (_showThemeSheet.value) { closeThemeSheet(); return true }
        if (_showSoundSheet.value) { closeSoundSheet(); return true }
        activeWorkspace()?.let { ws ->
            val st = ws.state.value
            if (st.showSummary) { ws.closeSummary(); return true }
            if (st.cardOpen && (st.currentHint != null || st.inspecting)) { ws.dismissCard(); return true }
        }
        when (_screen.value) {
            Screen.PLAY -> return false
            Screen.REVIEW -> if (_reviewWs.value != null) leaveReview() else go(Screen.MORE)
            Screen.IMPORT -> if (_importWs.value != null) closeImported() else go(Screen.MORE)
            Screen.LEARN -> {
                val l = learn.state.value
                if (l.boardOpen) learn.back() else go(Screen.PLAY)
            }
            Screen.TV -> if (!tv.state.value.featured) tv.watchFeatured() else go(Screen.PLAY)
            Screen.SETTINGS -> go(Screen.MORE)
            Screen.HELP -> go(helpFrom)
            Screen.LEADERBOARD -> go(Screen.MORE)
            Screen.PUZZLES, Screen.MORE -> go(Screen.PLAY)
        }
        return true
    }

    private fun activeWorkspace(): WorkspaceController? = when (_screen.value) {
        Screen.PLAY -> when (_playMode.value) { PlayMode.BOT -> play; PlayMode.TWO_PLAYER -> twoPlayer; PlayMode.ONLINE -> null }
        Screen.IMPORT -> _importWs.value
        Screen.REVIEW -> _reviewWs.value
        Screen.LEARN -> if (learnStarted && learn.state.value.practiceLesson != null) learn.practice else null
        else -> null
    }

    /** Opens the current Play / Two Player game in Review. */
    fun reviewFrom(c: WorkspaceController, fromMove1: Boolean = false) {
        val st = c.state.value
        if (st.timeline.nodes.isEmpty()) return
        openReview(st.timeline.toStart(), st.title)
        if (fromMove1 && _screen.value == Screen.REVIEW) _reviewWs.value?.startReview()
    }

    override fun onCleared() {
        visionInstance?.close()
        // Cancel bot searches and analysis of every board session (the shared engine process stays up).
        play.dispose()
        twoPlayer.dispose()
        if (learnStarted) learn.practice.dispose()
        _importWs.value?.dispose()
        _reviewWs.value?.dispose()
    }
}
