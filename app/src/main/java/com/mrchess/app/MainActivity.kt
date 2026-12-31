package com.mrchess.app

import com.mrchess.app.ui.theme.SecondaryButton
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.semantics.clearAndSetSemantics
import com.mrchess.app.ui.TourSpot
import com.mrchess.app.ui.AppTour
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.ButtonLabel
import android.content.Intent
import android.content.pm.ActivityInfo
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
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import com.mrchess.app.ui.FitSmallPhone
import com.mrchess.app.ui.theme.MrChessTheme
import com.mrchess.app.ui.theme.BottomTab
import com.mrchess.app.ui.theme.MrBottomBar
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.landingBackground
import androidx.compose.ui.graphics.Color
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.material3.AlertDialog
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
import com.mrchess.app.ui.LocalBoardTheme
import com.mrchess.app.ui.LocalMoveStyle
import com.mrchess.app.ui.MoveStyleSheet
import com.mrchess.app.ui.ImportScreen
import com.mrchess.app.ui.InfoSheets
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.unit.dp
import com.mrchess.app.ads.AdBanner
import com.mrchess.app.ui.ImportSource
import com.mrchess.app.ui.InfoSheet
import com.mrchess.app.ui.PremiumPlans
import com.mrchess.app.ui.GameSetup
import com.mrchess.app.ui.MenuGroup
import com.mrchess.app.ui.MoreScreen
import com.mrchess.app.ui.SettingsScreen
import com.mrchess.app.ui.sharedMenus
import com.mrchess.app.ui.tr
import com.mrchess.app.ui.MainViewModel
import com.mrchess.app.ui.PuzzleScreen
import com.mrchess.app.ui.ReviewList
import com.mrchess.app.ui.ReviewScreen
import com.mrchess.app.ui.VoiceSheet
import com.mrchess.app.ui.WelcomeScreen
import com.mrchess.core.premium.Tier
import com.mrchess.app.ui.WorkspaceHooks
import com.mrchess.app.ui.SoundPackSheet
import com.mrchess.app.ui.Screen
import com.mrchess.app.ui.HelpScreen
import com.mrchess.app.ui.LeaderboardScreen
import com.mrchess.app.ui.LocalCodeUnlock
import com.mrchess.app.ui.UnifiedChessWorkspace
import com.mrchess.app.ui.UnlockSheet
import com.mrchess.app.ui.WorkspaceController

/** The five tabs of the bottom bar. */
private val Tabs = listOf(
    Triple(Screen.PLAY, Icons.Filled.SportsEsports, "Play"),
    Triple(Screen.LEARN, Icons.Filled.School, "Learn"),
    Triple(Screen.PUZZLES, Icons.Filled.Extension, "Puzzles"),
    Triple(Screen.TV, Icons.Filled.LiveTv, "Live"),
    Triple(Screen.MORE, Icons.Filled.Menu, "More"),
)

/** The footer tabs the walkthrough points at. */
private val NavSpots = mapOf(Screen.LEARN to TourSpot.NAV_LEARN, Screen.PUZZLES to TourSpot.NAV_PUZZLES, Screen.TV to TourSpot.NAV_LIVE, Screen.MORE to TourSpot.NAV_MORE)

class MainActivity : ComponentActivity() {
    private val vm: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // On its side a phone has no room for the board and the controls; tablets turn freely.
        if (resources.configuration.smallestScreenWidthDp < 600) requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            // Light pink and white unless another theme was picked (see ui/theme/MrChessTheme.kt).
            MrChessTheme { FitSmallPhone {
              val moveStyle by vm.moveStyle.collectAsStateWithLifecycle()
              val boardTheme by vm.boardTheme.collectAsStateWithLifecycle()
              CompositionLocalProvider(LocalBoardTheme provides boardTheme, LocalMoveStyle provides moveStyle, LocalCodeUnlock provides vm.codeUnlock) {
                val screen by vm.screen.collectAsStateWithLifecycle()
                val importWs by vm.importWorkspace.collectAsStateWithLifecycle()
                val reviewWs by vm.reviewWorkspace.collectAsStateWithLifecycle()
                val importState by vm.importState.collectAsStateWithLifecycle()
                val saved by vm.saved.collectAsStateWithLifecycle()
                val soundPack by vm.soundPack.collectAsStateWithLifecycle()
                val soundSheet by vm.showSoundSheet.collectAsStateWithLifecycle()
                val theme by vm.boardTheme.collectAsStateWithLifecycle()
                val moveStyles by vm.showMoveStyles.collectAsStateWithLifecycle()
                val themeSheet by vm.showThemeSheet.collectAsStateWithLifecycle()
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
                val twoPlayerBadges by vm.twoPlayerBadges.collectAsStateWithLifecycle()
                val gameClock by vm.gameClock.collectAsStateWithLifecycle()
                val showMoveHints by vm.showMoveHints.collectAsStateWithLifecycle()
                val pendingNewGame by vm.pendingNewGame.collectAsStateWithLifecycle()
                val playMode by vm.playMode.collectAsStateWithLifecycle()
                val username by vm.username.collectAsStateWithLifecycle()
                val profileStats by vm.profileStats.collectAsStateWithLifecycle()
                val photo by vm.cloudPhoto.collectAsStateWithLifecycle()
                val showProfile by vm.showProfile.collectAsStateWithLifecycle()
                val sheet by vm.sheet.collectAsStateWithLifecycle()
                val language by vm.language.collectAsStateWithLifecycle()
                val quota by vm.quota.collectAsStateWithLifecycle()
                val menus = sharedMenus(vm)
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
                        c === vm.play -> ({ PlayHubTabs(PlayMode.BOT, vm::setPlayMode) })
                        c === vm.twoPlayer -> ({ PlayHubTabs(PlayMode.TWO_PLAYER, vm::setPlayMode) })
                        else -> null
                    },
                    actionsOverride = actions,
                    showAccuracy = showAccuracy,
                    showBadges = if (c === vm.twoPlayer) twoPlayerBadges else showAccuracy,
                    onBadges = if (c === vm.twoPlayer) vm::setTwoPlayerBadges else null,
                    badgesLocked = quota.limit == Tier.FREE.dailyReviews,
                    // Only where the ⋮ switch is: Learn's guided boards and Import / Review keep their dots.
                    predictions = predictions && (c === vm.play || c === vm.twoPlayer),
                    // A game with chess clocks has no countdown per move.
                    timerRow = moveTimer && (c === vm.play || (c === vm.twoPlayer && gameClock == null)),
                    showMoveHints = showMoveHints || (c !== vm.play && c !== vm.twoPlayer),
                    quota = quota,
                    onUpgrade = vm::askForInsights,
                    onSummaryLeft = { vm.ads.afterSummary(this@MainActivity) },
                    setup = if (c === vm.play || c === vm.twoPlayer) GameSetup(
                        timerPreset.takeIf { moveTimer }, { p -> vm.setMoveTimer(p != null); p?.let(vm::setTimerPreset) }, vm::setTwoPlayerView, gameClock, vm::setGameClock,
                    ) else null,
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
                        AlertDialog(onDismissRequest = vm::clearMessage, confirmButton = { GradientButton(onClick = vm::clearMessage) { ButtonLabel("OK") } }, text = { Text(m) })
                    }
                    return@CompositionLocalProvider
                }
                // System and predictive Back step back inside the app (sheet → sub-step → previous
                // screen → Play); from the Play root the app asks before it closes. Dialogs, sheets and the
                // profile screen register their own handlers above this one.
                var confirmExit by rememberSaveable { mutableStateOf(false) }
                BackHandler { if (!vm.onBack()) confirmExit = true }
                val tour by vm.tour.collectAsStateWithLifecycle()
                LaunchedEffect(Unit) { vm.tourIfNew() }
                // Past the welcome screen, never at a cold first launch: consent, then ads (free plan only).
                LaunchedEffect(quota.limit, tour == null) { if (tour == null) vm.ads.start(this@MainActivity) }
                Scaffold(
                    // While the tour runs, screen readers only meet its card.
                    modifier = Modifier.landingBackground().then(if (tour != null) Modifier.clearAndSetSemantics {} else Modifier), containerColor = Color.Transparent, contentColor = MrTokens.TextPrimary,
                    bottomBar = {
                        MrBottomBar(Tabs.map { (tab, icon, label) ->
                            BottomTab(tr(label), icon, if (tab == Screen.MORE) screen.inMore else screen == tab, NavSpots[tab]) { vm.go(tab) }
                        })
                    },
                ) { pad ->
                    // Every chessboard session keeps the screen on: Play (bot and online), 2 Player,
                    // an open Import / Review analysis, Puzzles and Live TV. The lists stay normal.
                    KeepScreenOn(
                        when (screen) {
                            Screen.IMPORT -> importWs != null
                            Screen.LEARN -> learnBoardOpen
                            Screen.REVIEW -> reviewWs != null
                            Screen.MORE, Screen.SETTINGS, Screen.HELP, Screen.LEADERBOARD -> false
                            Screen.PLAY, Screen.PUZZLES, Screen.TV -> true
                        },
                    )
                    Box(Modifier.fillMaxSize().padding(pad).consumeWindowInsets(pad)) {
                        when (screen) {
                            // One Play shell: header, tabs, board and docked controls keep their
                            // places, so switching modes only fades what differs.
                            Screen.PLAY -> Crossfade(playMode, animationSpec = tween(220), label = "playMode") { mode ->
                                when (mode) {
                                    PlayMode.ONLINE -> {
                                        val os by vm.onlineController.state.collectAsStateWithLifecycle()
                                        OnlineScreen(
                                            os, vm.onlineController, username, menus.common,
                                            onPlayMode = vm::setPlayMode,
                                            onSignIn = if (vm.cloudAvailable && account == null) vm::openAuth else null,
                                            onLeft = { vm.ads.afterSummary(this@MainActivity) },
                                        )
                                    }
                                    PlayMode.TWO_PLAYER -> Workspace(vm.twoPlayer, menus.twoPlayer, hooks(vm.twoPlayer))
                                    PlayMode.BOT -> Workspace(vm.play, menus.play, hooks(vm.play))
                                }
                            }
                            Screen.LEARN -> {
                                val ls by vm.learn.state.collectAsStateWithLifecycle()
                                val learn = vm.learn
                                LearnScreen(ls, learn, menus.common) { notice ->
                                    Workspace(learn.practice, menus.analysis, hooks(learn.practice, listOf(
                                        BarAction(Icons.AutoMirrored.Filled.ArrowBack, "Practice", onClick = learn::back),
                                        BarAction(Icons.Filled.RestartAlt, "Restart", onClick = learn::restartPractice),
                                        BarAction(Icons.AutoMirrored.Filled.Undo, "Undo") { learn.practice.undo() },
                                        BarAction(Icons.Filled.QueryStats, "Review") { vm.reviewFrom(learn.practice) },
                                    )).copy(topSlot = notice))
                                }
                            }
                            Screen.IMPORT -> importWs?.let { c ->
                                Workspace(c, menus.analysis, hooks(c))
                            } ?: ImportScreen(vm, importState, menus.common)
                            Screen.PUZZLES -> {
                                val ps by vm.puzzles.state.collectAsStateWithLifecycle()
                                PuzzleScreen(ps, vm.puzzles, menus.common)
                            }
                            Screen.TV -> {
                                val ts by vm.tv.state.collectAsStateWithLifecycle()
                                LiveTvScreen(ts, vm.tv, menus.common) { AdBanner(vm.ads, Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) }
                            }
                            Screen.REVIEW -> reviewWs?.let { c ->
                                val rs by c.state.collectAsStateWithLifecycle()
                                val speaking by vm.narrator.speaking.collectAsStateWithLifecycle()
                                // Back in the top bar and system Back take the same way out: to the screen Review was opened from.
                                ReviewScreen(rs, c, vm.narrator, speaking, menus.analysis, hooks(c).copy(onClose = { vm.onBack() }))
                            } ?: ReviewList(
                                saved, cloudUi,
                                vm::reviewSaved, vm::deleteSaved, vm::clearHistory,
                                header = profileCard, onBack = { vm.onBack() }, quota = quota,
                            )
                            Screen.MORE -> MoreScreen(username, saved.size, if (vm.cloudAvailable && account == null) vm::openAuth else null, vm)
                            Screen.SETTINGS -> SettingsScreen(menus, language, vm)
                            Screen.LEADERBOARD -> LeaderboardScreen(vm, username, if (vm.cloudAvailable && account == null) vm::openAuth else null)
                            Screen.HELP -> HelpScreen(packageName, onBack = { vm.onBack() }, onTour = vm::startTour)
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
                tour?.let { AppTour(it, onBack = vm::tourBack, onNext = vm::tourNext, onSkip = vm::endTour) }
                if (confirmExit) AlertDialog(
                    onDismissRequest = { confirmExit = false },
                    title = { Text(tr("Exit Mr. Chess?")) },
                    text = { Text(tr("Do you really want to close the app?")) },
                    confirmButton = { GradientButton(onClick = { confirmExit = false; finish() }) { ButtonLabel("Exit") } },
                    dismissButton = { SecondaryButton(onClick = { confirmExit = false }) { ButtonLabel("Stay") } },
                )
                sheet?.let {
                    InfoSheets(it, vm::closeSheet) { manage ->
                        val tier by vm.tier.collectAsStateWithLifecycle()
                        val shop by vm.shop.collectAsStateWithLifecycle()
                        val restoring by vm.restoring.collectAsStateWithLifecycle()
                        PremiumPlans(tier, shop, quota, restoring, onBuy = { p -> vm.buy(this@MainActivity, p) }, onRestore = vm::restorePurchases, onManage = manage)
                    }
                }
                val locked by vm.lockedFeature.collectAsStateWithLifecycle()
                locked?.let { f ->
                    val tier by vm.tier.collectAsStateWithLifecycle()
                    UnlockSheet(f, tier.paid, onPlans = { vm.openSheet(InfoSheet.PREMIUM) }, onDismiss = vm::closeUnlock)
                }
                if (moveStyles) MoveStyleSheet(moveStyle, vm::setMoveStyle, vm::closeMoveStyles)
                if (themeSheet) BoardThemeSheet(theme, vm::setBoardTheme, vm::closeThemeSheet)
                val voiceSheet by vm.showVoiceSheet.collectAsStateWithLifecycle()
                if (voiceSheet) VoiceSheet(vm.narrator.voices, vm::closeVoiceSheet)
                if (soundSheet) SoundPackSheet(soundPack, vm::setSoundPack, vm::closeSoundSheet)
                message?.let { m ->
                    AlertDialog(onDismissRequest = vm::clearMessage, confirmButton = { GradientButton(onClick = vm::clearMessage) { ButtonLabel("OK") } }, text = { Text(m) })
                }
              }
            } }
        }
    }

    @Composable
    private fun Workspace(c: WorkspaceController, menu: List<MenuGroup>, hooks: WorkspaceHooks) {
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

    /** Game review text (accuracy, game rating, move counts, PGN) to the Android share sheet. */
    private fun shareText(text: String) {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, "Mr. Chess engine review")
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
                vm.gamesImport.setSource(ImportSource.MANUAL)
                vm.setImportText(it)
                vm.go(Screen.IMPORT)
            }
        }
    }
}
