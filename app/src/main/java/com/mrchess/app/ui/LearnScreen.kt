package com.mrchess.app.ui

import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.layout.imePadding
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.Lock
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonKind
import com.mrchess.app.ui.theme.TightButtonPadding
import androidx.compose.foundation.border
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
import com.mrchess.app.ui.theme.WalnutCard
import com.mrchess.app.ui.theme.MrTokens
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import com.mrchess.core.learn.CustomOpening
import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.OpeningLine
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.rules.Position
import com.mrchess.core.rules.Side

private val Green = MrTokens.SemanticEmerald
private val Accent get() = MrTokens.AccentPrimary

/** Category accent for card [i]: violet, coral, berry, emerald in turn. */
private fun accentFor(i: Int): Color = MrTokens.CategoryAccents[i.mod(MrTokens.CategoryAccents.size)]

/**
 * Learn tab: Fundamentals | Openings | Endgames (same segmented bar as Play). [practiceBoard]
 * draws the shared board screen for a practice lesson against the bot.
 */
@Composable
fun LearnScreen(st: LearnUiState, c: LearnController, menu: List<MenuGroup>, onPlans: () -> Unit = {}, practiceBoard: @Composable (notice: (@Composable () -> Unit)?) -> Unit) {
    // One scroll position per tab, kept while a lesson or drill is open.
    val lists = LearnTab.entries.associateWith { rememberLazyListState() }
    when {
        st.practiceLesson != null -> practiceBoard(st.message?.let { m -> { Feedback(st, m, compact = true) } })
        st.lesson != null -> LessonBoard(st, c)
        st.drill != null -> DrillBoard(st, c)
        st.editor != null -> OpeningEditorScreen(st.editor, c)
        else -> LearnHome(st, c, menu, lists.getValue(st.tab))
    }
    st.unlock?.let { UnlockSheet(it, st.codeError, onPlans, c::submitCode, c::closeUnlock) }
}

/** What a locked section shows instead of opening: Premium, or a code. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UnlockSheet(section: String, error: Boolean, onPlans: () -> Unit, onCode: (String) -> Unit, onDismiss: () -> Unit) {
    var code by remember { mutableStateOf("") }
    // The message belongs to what was submitted; typing on clears it.
    var submitted by remember { mutableStateOf<String?>(null) }
    val wrong = error && submitted == code
    val submit = { submitted = code; onCode(code) }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).imePadding().padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, null, tint = MrTokens.AccentPrimaryLight)
                Spacer(Modifier.width(10.dp))
                Text("Unlock “$section”", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            }
            Text(
                "Section 1 of Fundamentals, Openings and Endgames is free. Every later section comes with any Premium plan. Your own openings are always free.",
                style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary,
            )
            GradientButton({ onDismiss(); onPlans() }, Modifier.fillMaxWidth()) { ButtonLabel("See Premium plans") }
            HorizontalDivider(color = MrTokens.BorderSubtle)
            OutlinedTextField(
                code, { code = it.take(40) }, Modifier.fillMaxWidth(), label = { Text(tr("Unlock code")) }, singleLine = true, isError = wrong,
                supportingText = if (wrong) ({ Text(tr("That code isn't valid. The section stays locked.")) }) else null,
                keyboardOptions = KeyboardOptions(autoCorrectEnabled = false, imeAction = ImeAction.Done), keyboardActions = KeyboardActions(onDone = { submit() }),
            )
            SecondaryButton(submit, Modifier.fillMaxWidth(), enabled = code.isNotBlank()) { ButtonLabel("Unlock with code") }
        }
    }
}

@Composable
private fun TopRow(title: String, subtitle: String? = null, onBack: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } else Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

/** The tab bar over one scrolling path: hero card, then sections of connected nodes. Later sections are Premium. */
@Composable
private fun LearnHome(st: LearnUiState, c: LearnController, menu: List<MenuGroup>, list: LazyListState) {
    val scope = rememberCoroutineScope()
    var confirmReset by remember { mutableStateOf(false) }
    val openings = st.tab == LearnTab.OPENINGS
    val sections = remember(st.tab, st.openingSide, st.progress, st.unlocked) {
        if (openings) openingSections(st.openingSide, st, c) else trackSections(st.tab.track!!, st, c)
    }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Learn", menu = listOf(MenuGroup("Learn", buildList {
            add(MenuRow("Reset Learn progress", "Every lesson back to not started", Icons.Filled.Replay, destructive = true) { confirmReset = true })
            if (st.byCode) add(MenuRow("Lock Learn again", "Undo the unlock code on this phone", Icons.Filled.Lock) { c.lockAgain() })
        })) + menu)
        if (confirmReset) AlertDialog(
            onDismissRequest = { confirmReset = false },
            title = { Text("Reset Learn progress?") },
            text = { Text("Completed lessons and opening stars start again, also in your backup. Your own openings are kept.") },
            confirmButton = { DestructiveButton(onClick = { confirmReset = false; c.resetProgress() }) { ButtonLabel("Reset") } },
            dismissButton = { SecondaryButton(onClick = { confirmReset = false }) { ButtonLabel("Cancel") } },
        )
        StickyTabs(LearnTab.entries, st.tab, LearnTab::label, onSelect = c::setTab)
        st.message?.let {
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                Feedback(st, it, Modifier.weight(1f)); GradientButton(onClick = c::clearMessage) { ButtonLabel("OK") }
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
                    // The free part is done and the rest is Premium.
                    onUnlock = sections.firstOrNull { it.locked }?.let { l -> { c.askToUnlock(l.title) } },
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
                item(key = "s:${sec.key}") { JourneySectionHeader(sec, si + 1, accent) { c.askToUnlock(sec.title) } }
                itemsIndexed(sec.nodes, key = { _, n -> "n:${n.key}" }) { i, n -> JourneyNodeRow(n, i, sec.nodes.size, accent) }
            }
        }
    }
}

@Composable
private fun JourneyHero(title: String, subtitle: String, done: Int, total: Int, active: JourneyNode?, onUnlock: (() -> Unit)?, onShow: () -> Unit) {
    WalnutCard(Modifier.fillMaxWidth().padding(12.dp), accent = Accent, padding = 14.dp) {
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(8.dp))
        ProgressRow(done, total, Accent)
        Spacer(Modifier.height(10.dp))
        if (active != null) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GradientButton(active.onClick, Modifier.weight(1f)) {
                Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap))
                ButtonLabel((if (done == 0) "Start: " else "Continue: ") + active.title)
            }
            SecondaryButton(onShow) { ButtonLabel("Show") }
        } else if (onUnlock != null) GradientButton(onUnlock, Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Lock, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap))
            ButtonLabel("Unlock the next sections")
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

private fun trackSections(track: LearnTrack, st: LearnUiState, c: LearnController): List<JourneySection> {
    val p = st.progress
    val next = p.nextLesson(track, st::isOpen)?.let { (ch, l) -> ch.key(l) }
    val last = p.lastLesson[track.id]?.first
    return Curriculum.chapters(track).map { ch ->
        val locked = !st.isOpen(ch)
        JourneySection(ch.id, "${Curriculum.stage(ch)} · ${ch.difficulty.label}", ch.title, ch.summary, ch.lessons.map { l ->
            val key = ch.key(l)
            val done = p.isDone(key)
            JourneyNode(
                key, l.title,
                when { l.practice != null -> "Play it out against the bot"; l.tasks.size == 1 -> "1 board exercise"; else -> "${l.tasks.size} board exercises" },
                glyphFor(ch.id, l.title),
                when { done -> NodeState.COMPLETED; key == last -> NodeState.IN_PROGRESS; else -> NodeState.AVAILABLE },
                progress = if (done) 1f else 0f, active = key == next, locked = locked, onClick = { c.openLesson(ch, l) },
            )
        }, locked)
    }
}

private fun openingSections(side: Side, st: LearnUiState, c: LearnController): List<JourneySection> {
    val p = st.progress
    val families = OpeningCatalog.families(side)
    val next = families.flatMap { it.second }.firstOrNull { st.isOpen(it, side) && p.line(it.id, side).mastery < 2 }?.id
    fun node(line: OpeningLine, active: Boolean): JourneyNode {
        val lp = p.line(line.id, side)
        return JourneyNode(
            line.id, line.name.substringAfter(": ", line.name), "${line.eco} · " + if (lp.completions > 0) "practised ${lp.completions}×" else "${(line.moves.size + 1) / 2} moves",
            if (side == Side.WHITE) "♙\uFE0E" else "♟\uFE0E",
            when { lp.mastery >= 2 -> NodeState.COMPLETED; lp.completions > 0 -> NodeState.IN_PROGRESS; else -> NodeState.AVAILABLE },
            progress = lp.mastery / 3f, stars = lp.mastery, active = active, locked = !st.isOpen(line, side), onClick = { c.startDrill(line, side) },
        )
    }
    return families.map { (family, lines) ->
        JourneySection("$side:$family", if (side == Side.WHITE) "White repertoire" else "Black repertoire", family, lines.first().idea, lines.map { node(it, it.id == next) }, locked = !st.isOpen(lines.first(), side))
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
    StickyTabs(listOf(Side.WHITE, Side.BLACK), side, Side::label, onSelect = c::setOpeningSide)
    GroupTitle("My Custom Openings")
    if (mine.isEmpty()) Text(
        "Add your own ${side.label} lines and drill them like the built-in ones.", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 14.dp),
    )
    mine.forEach { o -> CustomOpeningCard(o, st.progress, c) }
    GradientButton({ c.newOpening(side) }, Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp)) {
        Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap))
        ButtonLabel("Add Custom Opening")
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
                GradientButton({ c.startDrill(line, o.side) }) { ButtonLabel("Practice") }
                IconButton(onClick = { c.editOpening(o) }) { Icon(Icons.Filled.Edit, "Edit") }
                IconButton(onClick = { confirm = true }) { Icon(Icons.Filled.Delete, "Delete") }
            }
        }
    }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text("Delete “${o.title}”?") },
        text = { Text("It is removed from My Openings on all your devices.") },
        confirmButton = { DestructiveButton(onClick = { confirm = false; c.deleteOpening(o.id) }) { ButtonLabel("Delete") } },
        dismissButton = { SecondaryButton(onClick = { confirm = false }) { ButtonLabel("Cancel") } },
    )
}

@Composable
private fun OpeningEditorScreen(e: OpeningEditor, c: LearnController) {
    BoardScaffold(
        header = { TopRow(if (e.id == null) "Add ${e.side.label} Opening" else "Edit Opening", e.opening?.let(OpeningTracker::label), onBack = c::closeEditor) },
        above = {
            StickyTabs(listOf(Side.WHITE, Side.BLACK), e.side, { "I play ${it.label}" }) { sd -> c.updateEditor { it.copy(side = sd) } }
            Column(Modifier.padding(horizontal = 12.dp)) {
                OutlinedTextField(
                    e.name, { v -> c.updateEditor { it.copy(name = v.take(60)) } }, placeholder = { Text("Opening name") }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Text(e.sanText.ifBlank { "Play the moves on the board" }, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 14.dp))
        },
        below = {
            DrillActionBar(
                listOf(
                    DrillAction("Undo", Icons.AutoMirrored.Filled.Undo, enabled = e.moves.isNotEmpty(), onClick = c::editorUndo),
                    DrillAction("Clear", Icons.Filled.Replay, enabled = e.moves.isNotEmpty(), kind = ButtonKind.DESTRUCTIVE, onClick = c::editorClear),
                    DrillAction("Save", Icons.Filled.Check, kind = ButtonKind.PRIMARY) { c.saveOpening() },
                ),
            )
        },
        panel = {
            Column(Modifier.padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                e.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(e.variation, { v -> c.updateEditor { it.copy(variation = v.take(60)) } }, label = { Text("Variation (optional)") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(e.eco, { v -> c.updateEditor { it.copy(eco = v.take(4)) } }, label = { Text("ECO") }, singleLine = true, modifier = Modifier.width(90.dp))
                }
                OutlinedTextField(e.notes, { v -> c.updateEditor { it.copy(notes = v.take(400)) } }, label = { Text("Notes / plan (optional)") }, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(
                    e.pasted, { v -> c.updateEditor { it.copy(pasted = v.take(2000)) } },
                    label = { Text("Paste SAN / PGN (e.g. 1. e4 e5 2. Nf3 Nc6)") }, modifier = Modifier.fillMaxWidth(),
                )
                SecondaryButton(onClick = c::applyPasted, enabled = e.pasted.isNotBlank()) { ButtonLabel("Use pasted moves") }
            }
        },
    ) {
        ChessBoard(
            position = e.position,
            modifier = Modifier.fillMaxSize(),
            flipped = e.side == Side.BLACK,
            lastMove = e.lastMove,
            selected = e.selected,
            targets = e.targets,
            onTap = c::editorTap,
        )
    }
}

// ---------------------------------------------------------------------------- shared drill controls

/** One button of [DrillActionBar]. */
private class DrillAction(
    val label: String,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val enabled: Boolean = true,
    val kind: ButtonKind = ButtonKind.SECONDARY,
    val trailingIcon: Boolean = false,
    val onClick: () -> Unit,
)

/**
 * The one action bar under every Learn board (Fundamentals and Endgames lessons, built-in and
 * custom opening drills, the opening editor): rows of equal-width buttons, 8 dp apart, 12 dp
 * from the edges, icon and label centred 6 dp apart, labels on one line. With large fonts the
 * three-button rows drop the icons, so the words stay whole.
 */
@Composable
private fun DrillActionBar(vararg rows: List<DrillAction>) {
    val largeFont = androidx.compose.ui.platform.LocalDensity.current.fontScale > 1.1f
    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (actions in rows) Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            val icons = !(largeFont && actions.size > 2)
            for (a in actions) {
                GradientButton(a.onClick, Modifier.weight(1f), a.enabled, a.kind, contentPadding = TightButtonPadding) {
                    if (icons && !a.trailingIcon) { Icon(a.icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)) }
                    ButtonLabel(a.label, Modifier.weight(1f, fill = false))
                    if (icons && a.trailingIcon) { Spacer(Modifier.width(ButtonIconGap)); Icon(a.icon, null, Modifier.size(18.dp)) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- boards

@Composable
private fun Feedback(st: LearnUiState, text: String, modifier: Modifier = Modifier, compact: Boolean = false) {
    Surface(
        color = when (st.good) { true -> MrTokens.tonal(MrTokens.SemanticEmerald); false -> MrTokens.tonal(MrTokens.SemanticCrimson); null -> MrTokens.BgElevated },
        contentColor = when (st.good) { true -> MrTokens.SemanticEmerald; false -> MrTokens.SemanticCrimson; null -> MaterialTheme.colorScheme.onSurfaceVariant },
        shape = RoundedCornerShape(10.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp),
    ) {
        Text(
            text, style = if (compact) MaterialTheme.typography.labelMedium.copy(letterSpacing = 0.sp) else MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold,
            maxLines = if (compact) 2 else 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 10.dp, vertical = if (compact) 3.dp else 6.dp),
        )
    }
}

@Composable
private fun LessonBoard(st: LearnUiState, c: LearnController) {
    val run = st.lesson ?: return
    BoardScaffold(
        header = { TopRow("${run.number}. ${run.lesson.title}", "${run.chapter.title} · exercise ${run.task + 1} of ${run.lesson.tasks.size}", onBack = c::back) },
        above = {
            LessonNote(run.lesson.summary, Modifier.weight(1f))
            Feedback(st, st.message ?: run.current.prompt)
        },
        below = {
        DrillActionBar(
            listOf(
                DrillAction("Hint", Icons.Filled.Lightbulb, enabled = !run.done, onClick = c::lessonHint),
                DrillAction("Show Solution", Icons.Filled.Visibility, enabled = !run.done, onClick = c::lessonSolution),
            ),
            listOf(
                DrillAction("Previous", Icons.AutoMirrored.Filled.ArrowBack, enabled = c.hasPreviousTask, onClick = c::previousTask),
                DrillAction(if (st.good == false) "Retry" else "Reset", Icons.Filled.Replay, onClick = c::retryTask),
                DrillAction(if (run.last) "Finish" else "Next", Icons.AutoMirrored.Filled.ArrowForward, enabled = run.done, kind = ButtonKind.PRIMARY, trailingIcon = true, onClick = c::nextTask),
            ),
        )
        },
    ) {
        ChessBoard(
            position = run.position,
            modifier = Modifier.fillMaxSize(),
            flipped = Position.fromFen(run.current.fen).sideToMove == Side.BLACK,
            lastMove = run.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
    }
}

/** The idea behind a lesson or line; it scrolls inside its own slot when it is long. */
@Composable
private fun LessonNote(text: String, modifier: Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()).padding(horizontal = 12.dp)) {
        Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DrillBoard(st: LearnUiState, c: LearnController) {
    val d = st.drill ?: return
    BoardScaffold(
        // The opening name follows the book as the line gets deeper.
        header = { TopRow(d.line.name, st.drillOpening?.let(OpeningTracker::label) ?: "${d.line.eco} · playing as ${d.userSide.label}", onBack = c::back) },
        above = {
            LessonNote("${d.ply} of ${d.line.moves.size} half-moves played. ${d.line.idea}", Modifier.weight(1f))
            Feedback(st, st.message ?: if (d.userTurn) "Your move as ${d.userSide.label}." else "Watch the reply…")
        },
        below = {
        DrillActionBar(
            listOf(
                DrillAction("Hint", Icons.Filled.Lightbulb, enabled = d.userTurn && st.hintSquare == null, onClick = c::drillHint),
                DrillAction("Show Solution", Icons.Filled.Visibility, enabled = d.userTurn, onClick = c::drillSolution),
            ),
            listOf(
                DrillAction("Previous", Icons.AutoMirrored.Filled.ArrowBack, enabled = d.previousTurn() != null, onClick = c::drillPrevious),
                DrillAction(if (d.finished) "Retry" else "Reset", Icons.Filled.Replay, onClick = c::restartDrill),
                DrillAction("Next", Icons.AutoMirrored.Filled.ArrowForward, enabled = d.finished && c.nextLine != null, kind = ButtonKind.PRIMARY, trailingIcon = true, onClick = c::drillNextLine),
            ),
        )
        },
    ) {
        ChessBoard(
            position = d.position,
            modifier = Modifier.fillMaxSize(),
            flipped = d.userSide == Side.BLACK,
            lastMove = d.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
    }
}
