package com.mrchess.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.StrokeCap
import com.mrchess.app.ui.theme.tabular
import androidx.compose.material.icons.filled.Visibility
import kotlinx.coroutines.launch
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.layout.PaddingValues
import com.mrchess.app.ui.theme.AccentButton
import com.mrchess.app.ui.theme.WalnutCard
import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mrchess.core.learn.Chapter
import com.mrchess.core.learn.CustomOpening
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.Difficulty
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.OpeningLine
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

private val Green = MrTokens.SemanticEmerald
private val Accent = MrTokens.AccentPrimary

/** Category accent for card [i]: violet, coral, berry, emerald in turn. */
private fun accentFor(i: Int): Color = MrTokens.CategoryAccents[i.mod(MrTokens.CategoryAccents.size)]

/**
 * Learn tab: Fundamentals | Openings | Endgames (same segmented bar as Play). [practiceBoard]
 * draws the shared board screen for a practice lesson against the bot.
 */
@Composable
fun LearnScreen(st: LearnUiState, c: LearnController, practiceBoard: @Composable () -> Unit) {
    // One scroll position per tab, kept while a lesson or drill is open.
    val lists = LearnTab.entries.associateWith { rememberLazyListState() }
    when {
        st.practiceLesson != null -> Column(Modifier.fillMaxSize()) {
            st.message?.let { Feedback(st, it, Modifier.padding(top = 4.dp)) }
            Box(Modifier.weight(1f)) { practiceBoard() }
        }
        st.lesson != null -> LessonBoard(st, c)
        st.drill != null -> DrillBoard(st, c)
        st.editor != null -> OpeningEditorScreen(st.editor, c)
        else -> LearnHome(st, c, lists.getValue(st.tab))
    }
}

@Composable
private fun LearnTabs(tab: LearnTab, onChange: (LearnTab) -> Unit) {
    val tabs = LearnTab.entries
    // The longest label ("Fundamentals") must stay whole on a 360 dp phone with large fonts.
    val size = (12f / androidx.compose.ui.platform.LocalDensity.current.fontScale.coerceIn(1f, 1.3f)).sp
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(36.dp)) {
        tabs.forEachIndexed { i, t ->
            SegmentedButton(selected = tab == t, onClick = { onChange(t) }, shape = SegmentedButtonDefaults.itemShape(i, tabs.size), icon = {}) {
                Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium.copy(fontSize = size, letterSpacing = 0.sp), softWrap = false, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

@Composable
private fun TopRow(title: String, subtitle: String? = null, onBack: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } else Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 2, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The tab bar over one scrolling path: hero card, then sections of connected nodes. Nothing is ever locked. */
@Composable
private fun LearnHome(st: LearnUiState, c: LearnController, list: LazyListState) {
    val scope = rememberCoroutineScope()
    val openings = st.tab == LearnTab.OPENINGS
    val sections = remember(st.tab, st.openingSide, st.progress) {
        if (openings) openingSections(st.openingSide, st.progress, c) else trackSections(st.tab.track!!, st.progress, c)
    }
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp)) { LearnTabs(st.tab, c::setTab) }
        st.message?.let {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Feedback(st, it, Modifier.weight(1f)); TextButton(onClick = c::clearMessage) { Text("OK") }
            }
        }
        LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 24.dp)) {
            item(key = "hero") {
                val nodes = sections.flatMap { it.nodes }
                val active = nodes.firstOrNull { it.active }
                JourneyHero(
                    title = when { !openings -> "${st.tab.label} journey"; st.openingSide == Side.WHITE -> "White openings"; else -> "Black openings" },
                    subtitle = when {
                        st.tab == LearnTab.FUNDAMENTALS -> "Board basics → pieces → tactics → mates → openings → strategy"
                        !openings -> "Basic mates → pawns → rooks → minor pieces & queens → advanced"
                        st.openingSide == Side.WHITE -> "Lines you play as White. The app answers with Black's main-line moves."
                        else -> "Defences you play as Black against 1.e4 and 1.d4. The app plays White's moves."
                    },
                    done = nodes.count { it.state == NodeState.COMPLETED }, total = nodes.size, active = active,
                ) {
                    // Jump to the active node: its section header's position plus the node rows before it.
                    var index = 1 + if (openings) 1 else 0
                    for (sec in sections) {
                        val at = sec.nodes.indexOfFirst { it.active }
                        if (at >= 0) { index += 1 + at; break }
                        index += 1 + sec.nodes.size
                    }
                    scope.launch { list.animateScrollToItem((index - 1).coerceAtLeast(0)) }
                }
            }
            if (openings) item(key = "openingTools") { OpeningTools(st, c) }
            sections.forEachIndexed { si, sec ->
                val accent = accentFor(si)
                item(key = "s:${sec.key}") { JourneySectionHeader(sec, si + 1, accent) }
                itemsIndexed(sec.nodes, key = { _, n -> "n:${n.key}" }) { i, n -> JourneyNodeRow(n, i, sec.nodes.size, accent) }
            }
        }
    }
}

@Composable
private fun JourneyHero(title: String, subtitle: String, done: Int, total: Int, active: JourneyNode?, onShow: () -> Unit) {
    WalnutCard(Modifier.fillMaxWidth().padding(12.dp), accent = Accent, padding = 14.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        ProgressRow(done, total, Accent)
        Spacer(Modifier.height(10.dp))
        if (active != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccentButton(
                (if (done == 0) "Start: " else "Continue: ") + active.title, onClick = active.onClick, modifier = Modifier.weight(1f),
                icon = { Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)) },
            )
            OutlinedButton(onClick = onShow, modifier = Modifier.heightIn(min = 48.dp)) { Text("Show", maxLines = 1) }
        } else Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.EmojiEvents, null, tint = Accent); Spacer(Modifier.width(6.dp))
            Text("Journey complete! Replay any step below.", fontWeight = FontWeight.SemiBold)
        }
    }
}

/** Piece or symbol drawn inside a node, from what the step is about. */
private fun glyphFor(chapter: String, title: String): String {
    val t = title.lowercase()
    return when {
        "rook" in t || "k+r" in t || "2r" in t || "ladder" in t || "lucena" in t || "philidor" in t -> "♜\uFE0E"
        "bishop" in t || "2b" in t || "b+n" in t || "pin" in t.split(' ') -> "♝\uFE0E"
        "knight" in t || "fork" in t || "smothered" in t -> "♞\uFE0E"
        "queen" in t || "k+q" in t -> "♛\uFE0E"
        "pawn" in t || "promot" in t || "passant" in t || "square" in t -> "♟\uFE0E"
        "king" in t || "check" in t || "castl" in t || "mate" in t || "opposition" in t -> "♚\uFE0E"
        else -> when (chapter) {
            "tactics", "combinations" -> "⚡"
            "piece-safety", "capture-protect" -> "⛨"
            "opening-principles" -> "①"
            "middlegame" -> "◎"
            else -> "♚\uFE0E"
        }
    }
}

private fun trackSections(track: LearnTrack, p: LearnProgress, c: LearnController): List<JourneySection> {
    val next = p.nextLesson(track)?.let { (ch, l) -> ch.key(l) }
    val last = p.lastLesson[track.id]?.first
    return Curriculum.chapters(track).map { ch ->
        JourneySection(ch.id, "${Curriculum.stage(ch)} · ${ch.difficulty.label}", ch.title, ch.summary, ch.lessons.map { l ->
            val key = ch.key(l)
            val done = p.isDone(key)
            JourneyNode(
                key, l.title,
                when { l.practice != null -> "Play it out against the bot"; l.tasks.size == 1 -> "1 board exercise"; else -> "${l.tasks.size} board exercises" },
                glyphFor(ch.id, l.title),
                when { done -> NodeState.COMPLETED; key == last -> NodeState.IN_PROGRESS; else -> NodeState.AVAILABLE },
                progress = if (done) 1f else 0f, active = key == next, onClick = { c.openLesson(ch, l) },
            )
        })
    }
}

private fun openingSections(side: Side, p: LearnProgress, c: LearnController): List<JourneySection> {
    val families = OpeningCatalog.families(side)
    val next = families.flatMap { it.second }.firstOrNull { p.line(it.id, side).mastery < 2 }?.id
    fun node(line: OpeningLine, active: Boolean): JourneyNode {
        val lp = p.line(line.id, side)
        return JourneyNode(
            line.id, line.name.substringAfter(": ", line.name), "${line.eco} · " + if (lp.completions > 0) "practised ${lp.completions}×" else "${(line.moves.size + 1) / 2} moves",
            if (side == Side.WHITE) "♙\uFE0E" else "♟\uFE0E",
            when { lp.mastery >= 2 -> NodeState.COMPLETED; lp.completions > 0 -> NodeState.IN_PROGRESS; else -> NodeState.AVAILABLE },
            progress = lp.mastery / 3f, stars = lp.mastery, active = active, onClick = { c.startDrill(line, side) },
        )
    }
    return families.map { (family, lines) ->
        JourneySection("$side:$family", if (side == Side.WHITE) "White repertoire" else "Black repertoire", family, lines.first().idea, lines.map { node(it, it.id == next) })
    }
}

@Composable
private fun ProgressRow(done: Int, total: Int, color: Color = Green) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        LinearProgressIndicator(
            progress = { if (total == 0) 0f else done / total.toFloat() }, modifier = Modifier.weight(1f).height(8.dp),
            color = color, trackColor = color.copy(alpha = 0.15f), strokeCap = StrokeCap.Round, gapSize = 0.dp, drawStopIndicator = {},
        )
        Spacer(Modifier.width(8.dp))
        Text("$done / $total", style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.SemiBold)
    }
}

// ---------------------------------------------------------------------------- openings

/** Openings: the White | Black toggle, then "My Custom Openings" with its add button. */
@Composable
private fun OpeningTools(st: LearnUiState, c: LearnController) {
    val side = st.openingSide
    val mine = st.progress.customFor(side)
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).heightIn(min = 40.dp)) {
        listOf(Side.WHITE to "White", Side.BLACK to "Black").forEachIndexed { i, (sd, label) ->
            SegmentedButton(selected = side == sd, onClick = { c.setOpeningSide(sd) }, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) {
                Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    GroupTitle("My Custom Openings")
    if (mine.isEmpty()) Text(
        "Add your own ${side.label} lines and drill them like the built-in ones.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp),
    )
    mine.forEach { o -> CustomOpeningCard(o, st.progress, c) }
    FilledTonalButton(onClick = { c.newOpening(side) }, modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp).heightIn(min = 48.dp)) {
        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
        Text("Add Custom Opening", maxLines = 1)
    }
}

@Composable
private fun GroupTitle(t: String) =
    Text(t, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp))

@Composable
private fun CustomOpeningCard(o: CustomOpening, p: LearnProgress, c: LearnController) {
    val line = o.toLine()
    val lp = p.line(line.id, o.side)
    var confirm by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(12.dp), color = MrTokens.tonal(MrTokens.AccentBerry), border = MrTokens.tonalBorder(MrTokens.AccentBerry), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (o.eco.isNotBlank()) "${o.eco} · " else "") + o.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                StarRow(lp.mastery)
            }
            Text(line.moveText, style = MaterialTheme.typography.bodySmall)
            if (o.notes.isNotBlank()) Text(o.notes, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onTertiaryContainer.copy(alpha = 0.8f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                FilledTonalButton(onClick = { c.startDrill(line, o.side) }, modifier = Modifier.height(34.dp)) { Text("Practice") }
                IconButton(onClick = { c.editOpening(o) }) { Icon(Icons.Filled.Edit, "Edit") }
                IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete “${o.title}”?") },
        text = { Text("It is removed from My Openings on all your devices.") },
        confirmButton = { TextButton(onClick = { confirm = false; c.deleteOpening(o.id) }) { Text("Delete") } },
        dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
    )
}

@Composable
private fun OpeningEditorScreen(e: OpeningEditor, c: LearnController) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow(if (e.id == null) "Add ${e.side.label} Opening" else "Edit Opening", e.opening?.let(OpeningTracker::label), onBack = c::closeEditor)
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(36.dp)) {
            listOf(Side.WHITE, Side.BLACK).forEachIndexed { i, sd ->
                SegmentedButton(selected = e.side == sd, onClick = { c.updateEditor { it.copy(side = sd) } }, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) {
                    Text("I play ${sd.label}")
                }
            }
        }
        Column(Modifier.padding(horizontal = 12.dp)) {
            OutlinedTextField(e.name, { v -> c.updateEditor { it.copy(name = v.take(60)) } }, label = { Text("Opening name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(e.variation, { v -> c.updateEditor { it.copy(variation = v.take(60)) } }, label = { Text("Variation (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(e.eco, { v -> c.updateEditor { it.copy(eco = v.take(4)) } }, label = { Text("ECO") }, singleLine = true, modifier = Modifier.width(90.dp))
            }
            OutlinedTextField(e.notes, { v -> c.updateEditor { it.copy(notes = v.take(400)) } }, label = { Text("Notes / plan (optional)") }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            Text("Play the moves on the board, or paste them below.", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        ChessBoard(
            position = e.position,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            flipped = e.side == Side.BLACK,
            lastMove = e.lastMove,
            selected = e.selected,
            targets = e.targets,
            onTap = c::editorTap,
        )
        Column(Modifier.padding(horizontal = 12.dp)) {
            Text(e.sanText.ifBlank { "No moves yet" }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(vertical = 4.dp))
            DrillActionBar(
                listOf(
                    DrillAction("Undo", Icons.AutoMirrored.Filled.Undo, enabled = e.moves.isNotEmpty(), onClick = c::editorUndo),
                    DrillAction("Clear", Icons.Filled.Replay, enabled = e.moves.isNotEmpty(), onClick = c::editorClear),
                ),
                outerPadding = 0.dp,
            )
            OutlinedTextField(
                e.pasted, { v -> c.updateEditor { it.copy(pasted = v.take(2000)) } },
                label = { Text("Paste SAN / PGN (e.g. 1. e4 e5 2. Nf3 Nc6)") }, modifier = Modifier.fillMaxWidth(),
            )
            TextButton(onClick = c::applyPasted, enabled = e.pasted.isNotBlank()) { Text("Use pasted moves") }
            e.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
            Spacer(Modifier.height(6.dp))
            Button(onClick = { c.saveOpening() }, modifier = Modifier.fillMaxWidth()) { Text("Save to My Openings") }
        }
        Spacer(Modifier.height(16.dp))
    }
}

// ---------------------------------------------------------------------------- shared drill controls

/** One button of [DrillActionBar]. */
private class DrillAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val enabled: Boolean = true,
    val primary: Boolean = false,
    val trailingIcon: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The one action bar under every Learn board (Fundamentals and Endgames lessons, built-in and
 * custom opening drills, the opening editor): rows of equal-width 48 dp buttons, 8 dp apart, 12 dp
 * from the edges, icon and label centred 6 dp apart, labels on one line. With large fonts the
 * three-button rows drop the icons, so the words stay whole.
 */
@Composable
private fun DrillActionBar(vararg rows: List<DrillAction>, outerPadding: androidx.compose.ui.unit.Dp = 12.dp) {
    val largeFont = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f
    Column(Modifier.fillMaxWidth().padding(horizontal = outerPadding, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (actions in rows) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val icons = !(largeFont && actions.size > 2)
            for (a in actions) {
                val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                    if (icons && !a.trailingIcon) { Icon(a.icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                    Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false, style = MaterialTheme.typography.labelLarge, modifier = Modifier.weight(1f, fill = false))
                    if (icons && a.trailingIcon) { Spacer(Modifier.width(6.dp)); Icon(a.icon, null, Modifier.size(18.dp)) }
                }
                val mod = Modifier.weight(1f).heightIn(min = 48.dp)
                val pad = PaddingValues(horizontal = 6.dp, vertical = 8.dp)
                val shape = RoundedCornerShape(14.dp)
                if (a.primary) Button(onClick = a.onClick, enabled = a.enabled, modifier = mod, shape = shape, contentPadding = pad, content = content)
                else FilledTonalButton(onClick = a.onClick, enabled = a.enabled, modifier = mod, shape = shape, contentPadding = pad, content = content)
            }
        }
    }
}

// ---------------------------------------------------------------------------- boards

@Composable
private fun Feedback(st: LearnUiState, text: String, modifier: Modifier = Modifier) {
    Surface(
        color = when (st.good) { true -> MrTokens.tonal(MrTokens.SemanticEmerald); false -> MrTokens.tonal(MrTokens.SemanticCrimson); null -> MrTokens.BgElevated },
        contentColor = when (st.good) { true -> MrTokens.SemanticEmerald; false -> MrTokens.SemanticCrimson; null -> MaterialTheme.colorScheme.onSurfaceVariant },
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 44.dp),
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
    }
}

@Composable
private fun LessonBoard(st: LearnUiState, c: LearnController) {
    val run = st.lesson ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow("${run.number}. ${run.lesson.title}", "${run.chapter.title} · exercise ${run.task + 1} of ${run.lesson.tasks.size}", onBack = c::back)
        Text(run.lesson.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(6.dp))
        Feedback(st, st.message ?: run.current.prompt)
        Spacer(Modifier.height(6.dp))
        ChessBoard(
            position = run.position,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            flipped = Position.fromFen(run.current.fen).sideToMove == Side.BLACK,
            lastMove = run.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
        DrillActionBar(
            listOf(
                DrillAction("Hint", Icons.Filled.Lightbulb, enabled = !run.done, onClick = c::lessonHint),
                DrillAction("Show Solution", Icons.Filled.Visibility, enabled = !run.done, onClick = c::lessonSolution),
            ),
            listOf(
                DrillAction("Previous", Icons.AutoMirrored.Filled.ArrowBack, enabled = c.hasPreviousTask, onClick = c::previousTask),
                DrillAction(if (st.good == false) "Retry" else "Reset", Icons.Filled.Replay, onClick = c::retryTask),
                DrillAction(if (run.last) "Finish" else "Next", Icons.AutoMirrored.Filled.ArrowForward, enabled = run.done, primary = true, trailingIcon = true, onClick = c::nextTask),
            ),
        )
    }
}

@Composable
private fun DrillBoard(st: LearnUiState, c: LearnController) {
    val d = st.drill ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // The opening name follows the book as the line gets deeper.
        TopRow(d.line.name, st.drillOpening?.let(OpeningTracker::label) ?: "${d.line.eco} · playing as ${d.userSide.label}", onBack = c::back)
        Feedback(st, st.message ?: if (d.userTurn) "Your move as ${d.userSide.label}." else "Watch the reply…")
        Spacer(Modifier.height(6.dp))
        ChessBoard(
            position = d.position,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            flipped = d.userSide == Side.BLACK,
            lastMove = d.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
        Text(
            "${d.ply} of ${d.line.moves.size} half-moves played",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
        )
        DrillActionBar(
            listOf(
                DrillAction("Hint", Icons.Filled.Lightbulb, enabled = d.userTurn && st.hintSquare == null, onClick = c::drillHint),
                DrillAction("Show Solution", Icons.Filled.Visibility, enabled = d.userTurn, onClick = c::drillSolution),
            ),
            listOf(
                DrillAction("Previous", Icons.AutoMirrored.Filled.ArrowBack, enabled = d.previousTurn() != null, onClick = c::drillPrevious),
                DrillAction(if (d.finished) "Retry" else "Reset", Icons.Filled.Replay, onClick = c::restartDrill),
                DrillAction("Next", Icons.AutoMirrored.Filled.ArrowForward, enabled = d.finished && c.nextLine != null, primary = true, trailingIcon = true, onClick = c::drillNextLine),
            ),
        )
        Text(d.line.idea, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(12.dp))
    }
}
