package com.mrchess.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.animateRectAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.LiveTv
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsEsports
import androidx.compose.material.icons.filled.Tune
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.SecondaryButton

/** A part of the real screen that the walkthrough can point at. */
enum class TourSpot { PLAY_MODES, SCORE, BEST_MOVE, MENU, NAV_LEARN, NAV_PUZZLES, NAV_LIVE, NAV_MORE }

/**
 * The walkthrough: it runs on the app's own screens, opening each one and lighting up what it talks
 * about. Shown once after the welcome screen; More → Settings → App tour plays it again. Fully offline.
 */
enum class TourStep(val title: String, val text: String, val icon: ImageVector, val screen: Screen, val spot: TourSpot?) {
    WELCOME("Welcome to Mr. Chess", "A quick look around: what each part does and where to find it. It takes under a minute.", Icons.Filled.AutoAwesome, Screen.PLAY, null),
    MODES("Three ways to play", "Play the bot at your level, share one phone with a friend, or find an opponent online.", Icons.Filled.SportsEsports, Screen.PLAY, TourSpot.PLAY_MODES),
    SCORE("Every move gets a verdict", "The engine marks each move with a badge, from Brilliant to Blunder, and keeps White's and Black's accuracy up to date here.", Icons.Filled.QueryStats, Screen.PLAY, TourSpot.SCORE),
    HINT("Stuck? Ask for the best move", "It shows the strongest move on the board and explains why it works.", Icons.Filled.Lightbulb, Screen.PLAY, TourSpot.BEST_MOVE),
    MENU("Make it yours", "Move timer, move hints, live coach, board colours and sounds are all in this menu.", Icons.Filled.Tune, Screen.PLAY, TourSpot.MENU),
    LEARN("Learn step by step", "Fundamentals, openings and endgames, played on the board. The first section of each is free.", Icons.Filled.School, Screen.LEARN, TourSpot.NAV_LEARN),
    PUZZLES("Train your tactics", "Puzzles near your own rating, also without internet. Or choose a level yourself.", Icons.Filled.Extension, Screen.PUZZLES, TourSpot.NAV_PUZZLES),
    LIVE("Watch strong players", "Top games as they are played, with the engine's view beside them. This one needs the internet.", Icons.Filled.LiveTv, Screen.TV, TourSpot.NAV_LIVE),
    MORE("Import, review and settings", "Bring in games from Chess.com or Lichess, go through them with the engine, and change the theme or language. This tour is in Settings too.", Icons.Filled.MoreHoriz, Screen.MORE, TourSpot.NAV_MORE),
}

/** Where each [TourSpot] is on the screen right now. */
internal val TourBounds = mutableStateMapOf<TourSpot, Rect>()

internal fun Modifier.tourSpot(s: TourSpot): Modifier = onGloballyPositioned { c -> c.boundsInRoot().let { if (!it.isEmpty && TourBounds[s] != it) TourBounds[s] = it } }

/** Dims the app around the step's spot and explains it on a card above or below. */
@Composable
fun AppTour(step: TourStep, onBack: () -> Unit, onNext: () -> Unit, onSkip: () -> Unit) {
    BackHandler { if (step.ordinal == 0) onSkip() else onBack() }
    val d = LocalDensity.current
    val last = step.ordinal == TourStep.entries.lastIndex
    BoxWithConstraints(
        // Taps never reach the app below; only the card's own buttons move on.
        Modifier.fillMaxSize().testTag("tour").clickable(remember { MutableInteractionSource() }, indication = null, onClick = {}),
    ) {
        val height = maxHeight
        val target = step.spot?.let(TourBounds::get)?.inflate(with(d) { 4.dp.toPx() })
            // A ring at the edge of the screen stays whole.
            ?.intersect(with(d) { Rect(3.dp.toPx(), 3.dp.toPx(), maxWidth.toPx() - 3.dp.toPx(), maxHeight.toPx() - 3.dp.toPx()) })
        val none = with(d) { Rect(maxWidth.toPx() / 2, maxHeight.toPx() / 2, maxWidth.toPx() / 2, maxHeight.toPx() / 2) }
        val hole by animateRectAsState(target ?: none, if (rememberReducedMotion()) snap() else tween(260), label = "tourHole")
        Canvas(Modifier.fillMaxSize()) {
            val r = CornerRadius(16.dp.toPx())
            drawPath(Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(0f, 0f, size.width, size.height))
                if (target != null) addRoundRect(RoundRect(hole, r))
            }, MrTokens.Dim.copy(alpha = if (MrTokens.isLight) 0.62f else 0.80f))
            if (target != null) drawRoundRect(AccentBrush, hole.topLeft, Size(hole.width, hole.height), r, style = Stroke(2.5.dp.toPx()))
        }
        val gap = 12.dp
        val place = when {
            target == null -> Modifier.align(Alignment.Center)
            target.center.y > with(d) { height.toPx() } / 2 -> Modifier.align(Alignment.BottomCenter).padding(bottom = height - with(d) { target.top.toDp() } + gap)
            else -> Modifier.align(Alignment.TopCenter).padding(top = with(d) { target.bottom.toDp() } + gap)
        }
        Surface(
            Modifier.systemBarsPadding().then(place).padding(horizontal = 14.dp).widthIn(max = 420.dp).fillMaxWidth().testTag("tourCard"),
            shape = RoundedCornerShape(20.dp), color = MrTokens.BgElevated, contentColor = MrTokens.TextPrimary, border = BorderStroke(1.dp, AccentBrush), shadowElevation = 12.dp,
        ) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(step.icon, null, Modifier.background(AccentBrush, RoundedCornerShape(12.dp)).padding(8.dp).size(22.dp), tint = MrTokens.OnGradient)
                    Spacer(Modifier.width(12.dp))
                    Text(tr(step.title), Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                }
                Text(tr(step.text), style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    LinearProgressIndicator(
                        progress = { (step.ordinal + 1f) / TourStep.entries.size }, Modifier.weight(1f), color = MrTokens.AccentPrimary,
                        trackColor = MrTokens.BorderSubtle, gapSize = 0.dp, drawStopIndicator = {},
                    )
                    Text("${step.ordinal + 1} / ${TourStep.entries.size}", style = MaterialTheme.typography.labelMedium, color = MrTokens.TextSecondary)
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (!last) TextButton(onSkip) { Text(tr("Skip"), color = MrTokens.AccentPrimaryLight, maxLines = 1) }
                    Spacer(Modifier.weight(1f))
                    if (step.ordinal > 0) SecondaryButton(onBack) { ButtonLabel("Back") }
                    GradientButton(onNext) { ButtonLabel(if (last) "Start playing" else "Next") }
                }
            }
        }
    }
}
