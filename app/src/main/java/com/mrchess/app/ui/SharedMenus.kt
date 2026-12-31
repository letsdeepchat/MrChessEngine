package com.mrchess.app.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Animation
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.GridOn
import androidx.compose.material.icons.filled.HourglassBottom
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.Percent
import androidx.compose.material.icons.filled.RecordVoiceOver
import androidx.compose.material.icons.filled.ScreenRotation
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.TouchApp
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.audio.VoiceCatalog
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.rules.ClockPreset

/**
 * Every in-game setting, once. ⋮ on the boards and More → Settings show these same rows, and each
 * row reads and writes the one stored value in SettingsRepository.
 */
class SharedMenus(
    val clock: List<MenuRow>, val badges: List<MenuRow>, val timer: List<MenuRow>, val hints: List<MenuRow>, val coaching: List<MenuRow>, val orientation: List<MenuRow>, val board: List<MenuRow>, val app: List<MenuRow>,
) {
    /** ⋮ of Play Bot. */
    val play get() = listOf(MenuGroup(MATCH_GROUP, timer), MenuGroup("Display & coaching", hints + coaching)) + common
    /** ⋮ of Two Player: also how the board faces the players. */
    val twoPlayer get() = listOf(MenuGroup(MATCH_GROUP, badges + clock + timer), MenuGroup("Board orientation", orientation), MenuGroup("Display & coaching", hints + coaching)) + common
    /** ⋮ of Import, Review and Learn practice. */
    val analysis get() = listOf(MenuGroup("Display & coaching", coaching)) + common
    /** ⋮ of Play Online, Puzzles and Live. */
    val common get() = listOf(MenuGroup("Board & audio", board), MenuGroup("App & account", app))
}

@Composable
fun sharedMenus(vm: MainViewModel): SharedMenus {
    val timerOn by vm.moveTimer.collectAsStateWithLifecycle()
    val preset by vm.timerPreset.collectAsStateWithLifecycle()
    val moveHints by vm.showMoveHints.collectAsStateWithLifecycle()
    val predictions by vm.movePredictions.collectAsStateWithLifecycle()
    val accuracy by vm.showMoveAccuracy.collectAsStateWithLifecycle()
    val coach by vm.liveCoach.collectAsStateWithLifecycle()
    val view by vm.twoPlayerView.collectAsStateWithLifecycle()
    val theme by vm.boardTheme.collectAsStateWithLifecycle()
    val moveStyle by vm.moveStyle.collectAsStateWithLifecycle()
    val sound by vm.soundPack.collectAsStateWithLifecycle()
    val account by vm.cloudAccount.collectAsStateWithLifecycle()
    val badges by vm.twoPlayerBadges.collectAsStateWithLifecycle()
    val clock by vm.gameClock.collectAsStateWithLifecycle()
    val tier by vm.tier.collectAsStateWithLifecycle()
    val voice by vm.narrator.voices.selected.collectAsStateWithLifecycle()
    return SharedMenus(
        clock = (ClockPreset.entries + null).map { p -> MenuRow(clockLabel(p), if (p == null) "Two Player without chess clocks" else "Two Player clock, from the next game", Icons.Filled.HourglassBottom, selected = p == clock) { vm.setGameClock(p) } },
        badges = listOf(MenuRow("Move badges", if (tier.paid) "Two Player: the move type after every move" else "Two Player · Premium", if (tier.paid) Icons.Filled.Stars else Icons.Filled.Lock, checked = badges) { vm.setTwoPlayerBadges(!badges) }),
        timer = listOf(MenuRow("Move timer", "Think before you move, from move 6 (not with chess clocks)", Icons.Filled.Timer, checked = timerOn) { vm.setMoveTimer(!timerOn) }) +
            TimerPreset.entries.map { p -> MenuRow(p.label, "Timer preset · ${p.detail} per move", Icons.Filled.Speed, selected = p == preset) { vm.setTimerPreset(p) } },
        hints = listOf(
            MenuRow("Show Move Hints", "Dots where a piece can go", Icons.Filled.TouchApp, checked = moveHints) { vm.setShowMoveHints(!moveHints) },
            MenuRow("Move predictions", "Guess how good your move is", Icons.Filled.MyLocation, checked = predictions) { vm.setMovePredictions(!predictions) },
        ),
        coaching = listOf(
            MenuRow("Show Move Accuracy", "Accuracy % and move badges", Icons.Filled.Percent, checked = accuracy) { vm.setShowMoveAccuracy(!accuracy) },
            MenuRow("Live coach", "Explains the best moves", Icons.Filled.RecordVoiceOver, checked = coach) { vm.setLiveCoach(!coach) },
        ),
        orientation = TwoPlayerView.entries.map { v -> MenuRow(v.label, v.detail, Icons.Filled.ScreenRotation, selected = v == view) { vm.setTwoPlayerView(v) } },
        board = buildList {
            add(MenuRow("Board theme", "Colours of the squares", Icons.Filled.GridOn, badge = theme.label) { vm.openThemeSheet() })
            add(MenuRow("Move style", "How a move looks on the board", Icons.Filled.Animation, badge = moveStyle.label) { vm.openMoveStyles() })
            add(MenuRow("Board sounds", "Moves, captures, checks", Icons.Filled.MusicNote, badge = sound.label) { vm.openSoundSheet() })
            add(MenuRow("Coach's voice", "Natural voices to listen to and download", Icons.Filled.GraphicEq, badge = VoiceCatalog.byId(voice)?.name ?: "Phone") { vm.openVoiceSheet() })
        },
        app = buildList {
            add(MenuRow("Profile", "Stats, history and friends", Icons.Filled.AccountCircle) { vm.openProfile() })
            add(MenuRow("About & licenses", "Version, engine and puzzle credits", Icons.Filled.Info) { vm.openSheet(InfoSheet.ABOUT) })
            if (vm.cloudAvailable && account == null) add(MenuRow("Sign in to back up", "Keep your games when you change phones", Icons.Filled.CloudUpload) { vm.openAuth() })
        },
    )
}
