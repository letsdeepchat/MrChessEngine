package com.mrchess.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.core.rules.Move
import com.mrchess.core.rules.Position
import kotlinx.coroutines.delay

/**
 * How the move just played looks on every board: what marks its squares, and how the piece travels
 * in [ms]. [id] is what gets persisted, so never rename it.
 */
enum class MoveStyle(val id: String, val label: String, val note: String, val mark: Mark, val ms: Int, val hop: Boolean = false, val settle: Boolean = false) {
    CLASSIC("classic", "Classic", "Both squares light up and the piece glides", Mark.TINT, 180, settle = true),
    ARROW("arrow", "Arrow", "An arrow follows the piece", Mark.ARROW, 260),
    TRAIL("trail", "Trail", "Dots show the way it came", Mark.TRAIL, 340),
    HOP("hop", "Hop", "The piece jumps and lands in a ring", Mark.RINGS, 360, hop = true),
    FRAME("frame", "Frame", "Corners around both squares", Mark.CORNERS, 180),
    INSTANT("instant", "Instant", "Both squares light up, no movement", Mark.TINT, 0);

    enum class Mark { TINT, ARROW, TRAIL, RINGS, CORNERS }

    companion object {
        val DEFAULT = CLASSIC
        fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: DEFAULT
    }
}

/** The style the whole app's boards use; provided at the top of the activity. */
val LocalMoveStyle = staticCompositionLocalOf { MoveStyle.DEFAULT }

/** Board & audio → Move style: tap one and the small board plays three moves with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MoveStyleSheet(current: MoveStyle, onPick: (MoveStyle) -> Unit, onDismiss: () -> Unit) {
    val line = remember {
        listOf("e2e4", "d7d5", "g1f3").runningFold(Position.start() to null as Move?) { (p, _), uci -> Move.fromUci(uci).let { p.play(it) to it } }
    }
    var ply by remember { mutableIntStateOf(line.lastIndex) }
    var plays by remember { mutableIntStateOf(0) }
    var shown by remember { mutableStateOf(current) }
    LaunchedEffect(plays) {
        if (plays == 0) return@LaunchedEffect
        for (i in line.indices) { ply = i; delay(if (i == 0) 250 else 700) }
    }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(tr("Move style"), style = MaterialTheme.typography.titleLarge)
            Text("For every board: Play Bot, Two Player, Play Online, Live, puzzles, lessons and review.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)
            ChessBoard(line[ply].first, Modifier.widthIn(max = 220.dp).align(Alignment.CenterHorizontally), lastMove = line[ply].second, moveStyle = shown)
            for (pair in MoveStyle.entries.chunked(2)) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (s in pair) {
                    val on = s == current
                    Surface(
                        Modifier.weight(1f).fillMaxHeight().selectable(on, role = Role.RadioButton) { shown = s; plays++; onPick(s) },
                        shape = RoundedCornerShape(14.dp), color = if (on) MrTokens.BgElevated else MrTokens.BgSurface,
                        border = if (on) BorderStroke(2.dp, MrTokens.AccentPrimary) else MrTokens.CardBorder,
                    ) {
                        Column(Modifier.heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 8.dp)) {
                            Text(tr(s.label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                            Text(s.note, style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)
                        }
                    }
                }
            }
        }
    }
}
