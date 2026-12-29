package com.mrchess.app

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.BackHandler
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.NavigationBarItemDefaults
import com.mrchess.app.ui.theme.MrChessTheme
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.core.review.MovePoints
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import android.view.WindowManager
import com.mrchess.app.ui.LiveTvScreen
import com.mrchess.app.ui.BoardThemeSheet
import com.mrchess.app.ui.CloudUi
import com.mrchess.app.ui.OnlineScreen
import com.mrchess.app.ui.PlayHubTabs
import com.mrchess.app.ui.PlayMode
import com.mrchess.app.ui.LearnScreen
import com.mrchess.app.ui.BarAction
import com.mrchess.app.ui.ProfileCard
import com.mrchess.app.ui.ProfileActions
import com.mrchess.app.ui.ProfileScreen
import com.mrchess.app.ui.ShareIntent
import com.mrchess.app.ui.HeaderAction
import com.mrchess.app.ui.LocalBoardTheme
import com.mrchess.app.ui.ImportScreen
import com.mrchess.app.ui.MainViewModel
import com.mrchess.app.ui.PuzzleScreen
import com.mrchess.app.ui.ReviewList
import com.mrchess.app.ui.ReviewScreen
import com.mrchess.app.ui.WelcomeScreen
import com.mrchess.app.ui.WorkspaceHooks
import com.mrchess.app.ui.SoundPackSheet
import com.mrchess.app.ui.Screen
import com.mrchess.app.ui.UnifiedChessWorkspace
import com.mrchess.app.ui.WorkspaceController
import com.mrchess.core.learn.TimerPreset

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            // Dark "Midnight Violet" theme on every launch (see ui/theme/MrChessTheme.kt).
            MrChessTheme {
              val boardTheme by vm.boardTheme.collectAsStateWithLifecycle()
              CompositionLocalProvider(LocalBoardTheme provides boardTheme) {
                val screen by vm.screen.collectAsStateWithLifecycle()
                val importWs by vm.importWorkspace.collectAsStateWithLifecycle()
                val reviewWs by vm.reviewWorkspace.collectAsStateWithLifecycle()
                val importState by vm.importState.collectAsStateWithLifecycle()
                val saved by vm.saved.collectAsStateWithLifecycle()
                val soundPack by vm.soundPack.collectAsStateWithLifecycle()
                val soundSheet by vm.showSoundSheet.collectAsStateWithLifecycle()
                val theme by vm.boardTheme.collectAsStateWithLifecycle()
                val themeSheet by vm.showThemeSheet.collectAsStateWithLifecycle()
                val naturalVoice by vm.narrator.hasNaturalVoice.collectAsStateWithLifecycle()
                val account by vm.cloudAccount.collectAsStateWithLifecycle()
                val accountName by vm.cloudName.collectAsStateWithLifecycle()
                val message by vm.message.collectAsStateWithLifecycle()
                val showWelcome by vm.showWelcome.collectAsStateWithLifecycle()
                val showAuth by vm.showAuth.collectAsStateWithLifecycle()
                val authBusy by vm.authBusy.collectAsStateWithLifecycle()
                val botDefaults by vm.botDefaults.collectAsStateWithLifecycle()
                val moveTimer by vm.moveTimer.collectAsStateWithLifecycle()
                val timerPreset by vm.timerPreset.collectAsStateWithLifecycle()
                val showAccuracy by vm.showMoveAccuracy.collectAsStateWithLifecycle()
                val predictions by vm.movePredictions.collectAsStateWithLifecycle()
                val showMoveHints by vm.showMoveHints.collectAsStateWithLifecycle()
                val pendingNewGame by vm.pendingNewGame.collectAsStateWithLifecycle()
                val playMode by vm.playMode.collectAsStateWithLifecycle()
                val username by vm.username.collectAsStateWithLifecycle()
                val profileStats by vm.profileStats.collectAsStateWithLifecycle()
                val photo by vm.cloudPhoto.collectAsStateWithLifecycle()
                val showProfile by vm.showProfile.collectAsStateWithLifecycle()
                var showAbout by remember { mutableStateOf(false) }
                val learnBoardOpen = screen == Screen.LEARN && vm.learn.state.collectAsStateWithLifecycle().value.boardOpen
                val signingOut by vm.signingOut.collectAsStateWithLifecycle()
                val cloudUi = CloudUi(vm.cloudAvailable, account, vm::openAuth, vm::signOut, vm::syncNow, accountName, signingOut)
                val profileCard: @Composable () -> Unit = {
                    val social by vm.profile.social.collectAsStateWithLifecycle()
                    val avatarPhoto by vm.profile.avatar.collectAsStateWithLifecycle()
                    ProfileCard(
                        username, accountName, account, photo, profileStats, cloudUi, vm::setUsername, onOpenProfile = vm::openProfile,
                        details = social.details, photo = avatarPhoto, onEdit = vm::editProfile,
                    )
                }
                // ⋮ menu: customisation and account (game actions are one tap away under the board).
                val common = buildList {
                    add(HeaderAction("Board theme: ${theme.label}…") { vm.openThemeSheet() })
                    add(HeaderAction("Board sounds: ${soundPack.label}…") { vm.openSoundSheet() })
                    if (!naturalVoice) add(HeaderAction("Download natural voice") { vm.downloadNaturalVoice() })
                    add(HeaderAction("Profile / Account…") { vm.openProfile() })
                    add(HeaderAction("About & licenses…") { showAbout = true })
                    if (vm.cloudAvailable && account == null) add(HeaderAction("Sign in / Sign up to back up games…") { vm.openAuth() })
                }
                // Board toggles sit at the top of ⋮ on the board screens (switches; the menu stays open).
                val accuracyToggle = HeaderAction("Show Move Accuracy", checked = showAccuracy) { vm.setShowMoveAccuracy(!showAccuracy) }
                // Move timer switch, then its three presets right below it (the clock runs from move 6).
                val playMenu = buildList {
                    add(HeaderAction("Move timer", checked = moveTimer) { vm.setMoveTimer(!moveTimer) })
                    add(HeaderAction("Timer Preset (from move 6)", caption = true))
                    TimerPreset.entries.forEachIndexed { i, p ->
                        add(HeaderAction("Preset ${i + 1} — ${p.label} (${p.detail})", selected = p == timerPreset) { vm.setTimerPreset(p) })
                    }
                    add(HeaderAction("Show Move Hints", checked = showMoveHints) { vm.setShowMoveHints(!showMoveHints) })
                    add(HeaderAction("Move predictions (+${MovePoints.PREDICTION_BONUS} bonus)", checked = predictions) { vm.setMovePredictions(!predictions) })
                    add(accuracyToggle)
                } + common
                val analysisMenu = listOf(accuracyToggle) + common
                fun hooks(c: WorkspaceController, actions: List<BarAction>? = null) = WorkspaceHooks(
                    onReview = { fromMove1 -> vm.reviewFrom(c, fromMove1) },
                    onClose = { if (c === vm.importWorkspace.value) vm.closeImported() else vm.closeReview() },
                    onNewGameElsewhere = vm::newGameFromElsewhere,
                    botDefaults = botDefaults,
                    onBotGameStarted = vm::botGameStarted,
                    openNewGame = pendingNewGame && c === vm.play,
                    onNewGameOpened = vm::newGameOpened,
                    onShare = ::shareText,
                    topSlot = when {
                        c === vm.play -> ({ PlayHubTabs(PlayMode.BOT, onChange = vm::setPlayMode) })
                        c === vm.twoPlayer -> ({ PlayHubTabs(PlayMode.TWO_PLAYER, onChange = vm::setPlayMode) })
                        else -> null
                    },
                    actionsOverride = actions,
                    showAccuracy = showAccuracy,
                    // Only where the ⋮ switch is: Learn's guided boards and Import / Review keep their dots.
                    predictions = predictions && (c === vm.play || c === vm.twoPlayer),
                    timerRow = moveTimer && (c === vm.play || c === vm.twoPlayer),
                    showMoveHints = showMoveHints || (c !== vm.play && c !== vm.twoPlayer),
                )
                if (showWelcome == null) return@CompositionLocalProvider // settings still loading: avoid a flash of the wrong screen
                if (showWelcome == true || showAuth) {
                    WelcomeScreen(
                        busy = authBusy,
                        cloudAvailable = vm.cloudAvailable,
                        dismissible = showWelcome != true,
                        onGoogle = { vm.signIn(this@MainActivity) },
                        onEmail = vm::signInWithEmail,
                        onResetPassword = vm::resetPassword,
                        onGuest = { if (showWelcome == true) vm.continueAsGuest() else vm.closeAuth() },
                    )
                    message?.let { m ->
                        AlertDialog(onDismissRequest = vm::clearMessage, confirmButton = { TextButton(onClick = vm::clearMessage) { Text("OK") } }, text = { Text(m) })
                    }
                    return@CompositionLocalProvider
                }
                // System and predictive Back step back inside the app (sheet → sub-step → previous
                // screen → Play) and only leave the app from the Play root. Dialogs, sheets and the
                // profile screen register their own handlers above this one.
                BackHandler(enabled = screen != Screen.PLAY) { if (!vm.onBack()) finish() }
                Scaffold(
                    bottomBar = {
                        // Violet nav surface with a 1 dp top divider; the active tab sits in an accent pill.
                        // The bar paints under the system navigation bar and pads its items above it
                        // (edge-to-edge is enforced from API 35): a fixed 64 dp NavigationBar with its
                        // default insets used to squeeze the icons under 3-button navigation.
                        Column(Modifier.background(MrTokens.BgNavSurface).navigationBarsPadding()) {
                            HorizontalDivider(thickness = 1.dp, color = MrTokens.BorderSubtle)
                            NavigationBar(
                                Modifier.heightIn(min = 64.dp), containerColor = MrTokens.BgNavSurface, tonalElevation = 0.dp,
                                windowInsets = WindowInsets(0, 0, 0, 0),
                            ) {
                                val navColors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = MrTokens.OnAccentDark, selectedTextColor = MrTokens.AccentPrimaryLight,
                                    indicatorColor = MrTokens.AccentPrimary,
                                    unselectedIconColor = MrTokens.TextSecondary, unselectedTextColor = MrTokens.TextSecondary,
                                )
                                NavigationBarItem(screen == Screen.PLAY, { vm.go(Screen.PLAY) }, { Icon(Icons.Filled.SportsEsports, null) }, label = { NavLabel("Play") }, colors = navColors)
                                NavigationBarItem(screen == Screen.LEARN, { vm.go(Screen.LEARN) }, { Icon(Icons.Filled.School, null) }, label = { NavLabel("Learn") }, colors = navColors)
                                NavigationBarItem(screen == Screen.IMPORT, { vm.go(Screen.IMPORT) }, { Icon(Icons.Filled.FileOpen, null) }, label = { NavLabel("Import") }, colors = navColors)
                                NavigationBarItem(screen == Screen.REVIEW, { vm.go(Screen.REVIEW) }, { Icon(Icons.Filled.Analytics, null) }, label = { NavLabel("Review") }, colors = navColors)
                                NavigationBarItem(screen == Screen.PUZZLES, { vm.go(Screen.PUZZLES) }, { Icon(Icons.Filled.Extension, null) }, label = { NavLabel("Puzzles") }, colors = navColors)
                                NavigationBarItem(screen == Screen.TV, { vm.go(Screen.TV) }, { Icon(Icons.Filled.LiveTv, null) }, label = { NavLabel("Live") }, colors = navColors)
                            }
                        }
                    },
                ) { pad ->
                    // Every chessboard session keeps the screen on: Play (bot and online), 2 Player,
                    // an open Import / Review analysis, Puzzles and Live TV. The lists stay normal.
                    KeepScreenOn(
                        when (screen) {
                            Screen.IMPORT -> importWs != null
                            Screen.LEARN -> learnBoardOpen
                            Screen.REVIEW -> reviewWs != null
                            else -> true
                        },
                    )
                    Box(Modifier.fillMaxSize().padding(pad)) {
                        when (screen) {
                            // One Play shell: header, tabs, board and docked controls keep their
                            // places, so switching modes only fades what differs.
                            Screen.PLAY -> Crossfade(playMode, animationSpec = tween(220), label = "playMode") { mode ->
                                when (mode) {
                                    PlayMode.ONLINE -> {
                                        val os by vm.onlineController.state.collectAsStateWithLifecycle()
                                        OnlineScreen(
                                            os, vm.onlineController, username, common,
                                            onPlayMode = vm::setPlayMode,
                                            onSignIn = if (vm.cloudAvailable && account == null) vm::openAuth else null,
                                        )
                                    }
                                    PlayMode.TWO_PLAYER -> Workspace(vm.twoPlayer, playMenu, hooks(vm.twoPlayer))
                                    PlayMode.BOT -> Workspace(vm.play, playMenu, hooks(vm.play))
                                }
                            }
                            Screen.LEARN -> {
                                val ls by vm.learn.state.collectAsStateWithLifecycle()
                                val learn = vm.learn
                                LearnScreen(ls, learn) {
                                    Workspace(learn.practice, analysisMenu, hooks(learn.practice, listOf(
                                        BarAction(Icons.AutoMirrored.Filled.ArrowBack, "Practice", onClick = learn::back),
                                        BarAction(Icons.Filled.RestartAlt, "Restart", onClick = learn::restartPractice),
                                        BarAction(Icons.AutoMirrored.Filled.Undo, "Undo") { learn.practice.undo() },
                                        BarAction(Icons.Filled.QueryStats, "Review") { vm.reviewFrom(learn.practice) },
                                    )))
                                }
                            }
                            Screen.IMPORT -> importWs?.let { c ->
                                Workspace(c, analysisMenu, hooks(c))
                            } ?: ImportScreen(vm, importState)
                            Screen.PUZZLES -> {
                                val ps by vm.puzzles.state.collectAsStateWithLifecycle()
                                PuzzleScreen(ps, vm.puzzles, common)
                            }
                            Screen.TV -> {
                                val ts by vm.tv.state.collectAsStateWithLifecycle()
                                LiveTvScreen(ts, vm.tv, common)
                            }
                            Screen.REVIEW -> reviewWs?.let { c ->
                                val rs by c.state.collectAsStateWithLifecycle()
                                val speaking by vm.narrator.speaking.collectAsStateWithLifecycle()
                                // Back in the top bar and system Back take the same way out: to the screen Review was opened from.
                                ReviewScreen(rs, c, vm.narrator, speaking, analysisMenu, hooks(c).copy(onClose = { vm.onBack() }))
                            } ?: ReviewList(
                                saved, cloudUi,
                                vm::reviewSaved, vm::deleteSaved, vm::clearHistory,
                                header = profileCard,
                            )
                        }
                    }
                }
                if (showProfile) {
                    val ps by vm.profile.state.collectAsStateWithLifecycle()
                    val social by vm.profile.social.collectAsStateWithLifecycle()
                    val sync by vm.syncStatus.collectAsStateWithLifecycle()
                    val avatarPhoto by vm.profile.avatar.collectAsStateWithLifecycle()
                    val editingProfile by vm.profile.editing.collectAsStateWithLifecycle()
                    ProfileScreen(
                        ps, social, vm.profile, username, accountName, account, photo, profileStats, sync, cloudUi, avatarPhoto, editingProfile,
                        ProfileActions(
                            share = ::shareInvite,
                            shareToContact = ::shareToContact,
                            openGame = { g, ply -> vm.reviewSavedAt(g.id, ply) },
                            onClose = vm::closeProfile,
                        ),
                    )
                }
                if (showAbout) AlertDialog(
                    onDismissRequest = { showAbout = false },
                    confirmButton = { TextButton(onClick = { showAbout = false }) { Text("OK") } },
                    title = { Text("About MrChess") },
                    text = {
                        Text(
                            "Version ${BuildConfig.VERSION_NAME}.\n\nEngine Review, the bot and the coach run on the Stockfish chess engine " +
                                "(GPL v3, stockfishchess.org). Opening names: lichess-org/chess-openings (CC0). " +
                                "Puzzles: the Lichess puzzle database (CC0).",
                        )
                    },
                )
                if (themeSheet) BoardThemeSheet(theme, vm::setBoardTheme, vm::closeThemeSheet)
                if (soundSheet) SoundPackSheet(soundPack, vm::setSoundPack, vm::closeSoundSheet)
                message?.let { m ->
                    AlertDialog(onDismissRequest = vm::clearMessage, confirmButton = { TextButton(onClick = vm::clearMessage) { Text("OK") } }, text = { Text(m) })
                }
              }
            }
        }
    }

    @Composable
    private fun Workspace(c: WorkspaceController, menu: List<HeaderAction>, hooks: WorkspaceHooks) {
        val st by c.state.collectAsStateWithLifecycle()
        val speaking by vm.narrator.speaking.collectAsStateWithLifecycle()
        UnifiedChessWorkspace(st, c, vm.narrator, speaking, menu, hooks)
    }

    /**
     * FLAG_KEEP_SCREEN_ON on the window while [on]: the display never dims during long thinks,
     * engine analysis or spectating. Android drops it by itself while the app is in the background.
     */
    @Composable
    private fun KeepScreenOn(on: Boolean) {
        DisposableEffect(on) {
            val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
            if (on) window.addFlags(flag) else window.clearFlags(flag)
            onDispose { window.clearFlags(flag) }
        }
    }

    /** Bottom-bar label: one line, slightly smaller, so "2 Player" lines up with the other tabs. */
    @Composable
    private fun NavLabel(text: String) =
        Text(text, maxLines = 1, softWrap = false, overflow = TextOverflow.Visible, fontSize = 11.sp)

    /** Game review text (accuracy, game rating, move counts, PGN) to the Android share sheet. */
    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "MrChess engine review")
            putExtra(Intent.EXTRA_TEXT, text)
        }
        startActivity(Intent.createChooser(send, "Share engine review"))
    }

    override fun onStart() {
        super.onStart()
        vm.setAppVisible(true)
    }

    override fun onStop() {
        super.onStop()
        vm.narrator.stop()
        // Background: pause the engine and the Play think-timers (Play Online clocks are server-side and untouched).
        vm.setAppVisible(false)
    }

    /** Invite / challenge text to the Android share sheet (the user picks the app and the person). */
    private fun shareInvite(i: ShareIntent) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, i.subject)
            putExtra(Intent.EXTRA_TEXT, i.text)
        }
        startActivity(Intent.createChooser(send, i.subject))
    }

    private var pendingContactShare: Pair<ShareIntent, (String) -> Unit>? = null

    /**
     * System phone picker: the user picks one contact and Android grants access to that row only,
     * so no READ_CONTACTS permission is needed. The invite then opens in the SMS app.
     */
    private val pickContact = registerForActivityResult(androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()) { res ->
        val (share, onPicked) = pendingContactShare ?: return@registerForActivityResult
        pendingContactShare = null
        val uri = res.data?.data ?: return@registerForActivityResult
        val cols = arrayOf(android.provider.ContactsContract.CommonDataKinds.Phone.NUMBER, android.provider.ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME)
        val (number, name) = runCatching {
            contentResolver.query(uri, cols, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) to (c.getString(1) ?: "contact") else null }
        }.getOrNull() ?: return@registerForActivityResult
        onPicked(name)
        val sms = Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:" + Uri.encode(number))).putExtra("sms_body", share.text)
        runCatching { startActivity(sms) }.onFailure { shareInvite(share) }
    }

    private fun shareToContact(i: ShareIntent, onPicked: (String) -> Unit) {
        pendingContactShare = i to onPicked
        val pick = Intent(Intent.ACTION_PICK, android.provider.ContactsContract.CommonDataKinds.Phone.CONTENT_URI)
        runCatching { pickContact.launch(pick) }.onFailure { pendingContactShare = null; shareInvite(i) }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    /** Images or text shared to the app by the user (never captured automatically). */
    private fun handleIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.toString()?.let(vm::openLink)
            return
        }
        if (intent?.action != Intent.ACTION_SEND) return
        val type = intent.type ?: return
        if (type.startsWith("image/")) {
            val uri: Uri? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(Intent.EXTRA_STREAM)
            uri?.let(vm::importImage)
        } else if (type == "text/plain") {
            intent.getStringExtra(Intent.EXTRA_TEXT)?.let {
                vm.closeImported()
                vm.setImportText(it)
                vm.go(Screen.IMPORT)
            }
        }
    }
}
