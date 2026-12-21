package com.mrchess.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.StrokeCap
import com.mrchess.app.ui.theme.tabular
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

/** Category accent for card [i]: Teal-Aqua, Warm Coral, Berry Rose, Meadow Emerald in turn. */
private fun accentFor(i: Int): Color = MrTokens.CategoryAccents[i.mod(MrTokens.CategoryAccents.size)]

/**
 * Learn tab: Fundamentals | Openings | Endgames (same segmented bar as Play). [practiceBoard]
 * draws the shared board screen for a practice lesson against the bot.
 */
@Composable
fun LearnScreen(st: LearnUiState, c: LearnController, practiceBoard: @Composable () -> Unit) {
    when {
        st.practiceLesson != null -> Column(Modifier.fillMaxSize()) {
            st.message?.let { Feedback(st, it, Modifier.padding(top = 4.dp)) }
            Box(Modifier.weight(1f)) { practiceBoard() }
        }
        st.lesson != null -> LessonBoard(st, c)
        st.drill != null -> DrillBoard(st, c)
        st.editor != null -> OpeningEditorScreen(st.editor, c)
        else -> LearnHome(st, c)
    }
}

@Composable
private fun LearnTabs(tab: LearnTab, onChange: (LearnTab) -> Unit) {
    val tabs = LearnTab.entries
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().height(36.dp)) {
        tabs.forEachIndexed { i, t ->
            SegmentedButton(selected = tab == t, onClick = { onChange(t) }, shape = SegmentedButtonDefaults.itemShape(i, tabs.size), icon = {}) {
                Text(t.label, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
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

@Composable
private fun LearnHome(st: LearnUiState, c: LearnController) {
    Column(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxWidth().padding(top = 4.dp, start = 8.dp, end = 8.dp)) { LearnTabs(st.tab, c::setTab) }
        val chapter = st.chapter
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            when {
                st.tab == LearnTab.OPENINGS -> OpeningsTab(st, c)
                chapter != null -> ChapterDetail(chapter, st.progress, c)
                else -> Journey(st.tab.track!!, st.progress, c)
            }
            st.message?.let { Spacer(Modifier.height(4.dp)); Feedback(st, it); TextButton(onClick = c::clearMessage, modifier = Modifier.padding(start = 8.dp)) { Text("OK") } }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun DifficultyBadge(d: Difficulty) {
    val color = when (d) { Difficulty.BEGINNER -> Green; Difficulty.INTERMEDIATE -> MrTokens.AccentPrimary; Difficulty.ADVANCED -> MrTokens.AccentCoral }
    Surface(color = MrTokens.tonal(color), contentColor = color, shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(color)) {
        Text(d.label, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp))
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

/** A journey: overall progress, Continue, then the chapters from Beginner to Advanced. */
@Composable
private fun Journey(track: LearnTrack, p: LearnProgress, c: LearnController) {
    val (done, total) = p.trackDone(track)
    val next = p.nextLesson(track)
    WalnutCard(Modifier.fillMaxWidth().padding(12.dp), accent = Accent, padding = 14.dp) {
        Column {
            Text(if (track == LearnTrack.FUNDAMENTALS) "Fundamentals journey" else "Endgames journey", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text("Beginner → Intermediate → Advanced", style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.height(8.dp))
            ProgressRow(done, total, Accent)
            Spacer(Modifier.height(10.dp))
            if (next != null) {
                val (ch, l) = next
                AccentButton(
                    (if (done == 0) "Start: " else "Continue: ") + "${ch.title} · ${ch.lessons.indexOf(l) + 1}. ${l.title}",
                    onClick = { c.continueTrack(track) }, modifier = Modifier.fillMaxWidth(),
                    icon = { Icon(Icons.Filled.PlayArrow, null, Modifier.size(18.dp)) },
                )
            } else {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.EmojiEvents, null, tint = Accent); Spacer(Modifier.width(6.dp))
                    Text("Journey complete! Replay any lesson below.", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
    Curriculum.chapters(track).forEachIndexed { i, ch ->
        val chDone = p.chapterDone(ch)
        val accent = accentFor(i)
        WalnutCard(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 5.dp), accent = accent,
            onClick = { c.openChapter(ch) }, padding = 14.dp,
        ) {
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // Numbered icon badge in the chapter's category colour.
                    Box(Modifier.size(32.dp).background(MrTokens.tonal(accent), RoundedCornerShape(10.dp)).border(MrTokens.tonalBorder(accent), RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
                        Text("${i + 1}", color = accent, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall.tabular())
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(ch.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                    if (chDone == ch.lessons.size) Icon(Icons.Filled.EmojiEvents, "Chapter complete", tint = Accent, modifier = Modifier.size(22.dp))
                }
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DifficultyBadge(ch.difficulty)
                    Spacer(Modifier.width(8.dp))
                    Text(ch.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.height(6.dp))
                ProgressRow(chDone, ch.lessons.size, accent)
            }
        }
    }
}

@Composable
private fun ChapterDetail(ch: Chapter, p: LearnProgress, c: LearnController) {
    val nextKey = ch.lessons.firstOrNull { !p.isDone(ch.key(it)) }?.let(ch::key)
    TopRow(ch.title, "${ch.difficulty.label} · ${p.chapterDone(ch)} / ${ch.lessons.size} completed", onBack = c::back)
    Text(ch.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 14.dp))
    Spacer(Modifier.height(6.dp))
    ch.lessons.forEachIndexed { i, l ->
        val key = ch.key(l)
        val done = p.isDone(key)
        WalnutCard(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            accent = if (key == nextKey) MrTokens.AccentCoral else null,
            onClick = { c.openLesson(ch, l) }, padding = 0.dp,
        ) {
            Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("${i + 1}. ${l.title}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(l.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        when {
                            l.practice != null -> "Play it out against the bot"
                            l.tasks.size == 1 -> "1 board exercise"
                            else -> "${l.tasks.size} board exercises"
                        } + if (key == nextKey) " · Next up" else "",
                        style = MaterialTheme.typography.labelSmall, color = if (key == nextKey) MrTokens.AccentCoral else MaterialTheme.colorScheme.primary,
                    )
                }
                if (done) Icon(Icons.Filled.CheckCircle, "Completed", tint = Green, modifier = Modifier.size(22.dp))
                else Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(18.dp))
            }
        }
    }
}

// ---------------------------------------------------------------------------- openings

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun OpeningsTab(st: LearnUiState, c: LearnController) {
    val side = st.openingSide
    val p = st.progress
    Spacer(Modifier.height(8.dp))
    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp).height(36.dp)) {
        listOf(Side.WHITE to "White Openings", Side.BLACK to "Black Openings").forEachIndexed { i, (sd, label) ->
            SegmentedButton(selected = side == sd, onClick = { c.setOpeningSide(sd) }, shape = SegmentedButtonDefaults.itemShape(i, 2), icon = {}) {
                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
            }
        }
    }
    val lines = OpeningCatalog.forSide(side)
    val practised = lines.count { p.line(it.id, side).completions > 0 }
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
        ProgressRow(practised, lines.size)
        Text(
            if (side == Side.WHITE) "Lines you play as White. The app answers with Black's main-line moves."
            else "Defences you play as Black against 1.e4 and 1.d4. The app plays White's moves.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(6.dp))
        FilledTonalButton(onClick = { c.newOpening(side) }, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Filled.Add, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp))
            Text("Add Opening (${side.label})")
        }
    }
    val mine = p.customFor(side)
    if (mine.isNotEmpty()) {
        GroupTitle("My Openings")
        mine.forEach { o -> CustomOpeningCard(o, p, c) }
    }
    OpeningCatalog.families(side).forEach { (family, variations) ->
        GroupTitle(family)
        variations.forEach { line -> LineCard(line, p, c) }
    }
}

@Composable
private fun GroupTitle(t: String) =
    Text(t, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(start = 14.dp, top = 10.dp, bottom = 2.dp))

@Composable
private fun Mastery(stars: Int) {
    Row { repeat(3) { i -> Icon(if (i < stars) Icons.Filled.Star else Icons.Filled.StarBorder, null, Modifier.size(16.dp), tint = Accent) } }
}

@Composable
private fun LineCard(line: OpeningLine, p: LearnProgress, c: LearnController) {
    val lp = p.line(line.id, line.side)
    WalnutCard(
        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
        accent = accentFor(line.id.hashCode()), onClick = { c.startDrill(line) }, padding = 0.dp,
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("${line.eco} · ${line.name}", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Mastery(lp.mastery)
            }
            Text(line.moveText, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (lp.completions > 0) Text("Practised ${lp.completions}× · best run ${lp.bestMisses ?: 0} wrong tries", style = MaterialTheme.typography.labelSmall, color = Green)
        }
    }
}

@Composable
private fun CustomOpeningCard(o: CustomOpening, p: LearnProgress, c: LearnController) {
    val line = o.toLine()
    val lp = p.line(line.id, o.side)
    var confirm by remember { mutableStateOf(false) }
    Surface(shape = RoundedCornerShape(12.dp), color = MrTokens.tonal(MrTokens.AccentBerry), border = MrTokens.tonalBorder(MrTokens.AccentBerry), modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text((if (o.eco.isNotBlank()) "${o.eco} · " else "") + o.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                Mastery(lp.mastery)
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
 * custom opening drills, the opening editor): equal-width 48 dp buttons, 8 dp apart, icon and
 * label centred 6 dp apart, labels on one line (ellipsis rather than wrapping at large font sizes).
 */
@Composable
private fun DrillActionBar(actions: List<DrillAction>, outerPadding: androidx.compose.ui.unit.Dp = 12.dp) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = outerPadding, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        for (a in actions) {
            val content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit = {
                if (!a.trailingIcon) { Icon(a.icon, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)) }
                Text(a.label, maxLines = 1, overflow = TextOverflow.Ellipsis, softWrap = false, style = MaterialTheme.typography.labelLarge)
                if (a.trailingIcon) { Spacer(Modifier.width(6.dp)); Icon(a.icon, null, Modifier.size(18.dp)) }
            }
            val mod = Modifier.weight(1f).heightIn(min = 48.dp)
            val pad = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 8.dp)
            if (a.primary) FilledTonalButton(onClick = a.onClick, enabled = a.enabled, modifier = mod, contentPadding = pad, content = content)
            else OutlinedButton(onClick = a.onClick, enabled = a.enabled, modifier = mod, contentPadding = pad, content = content)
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
                DrillAction("Reset", Icons.Filled.Replay, onClick = c::retryTask),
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
                DrillAction("Reset", Icons.Filled.Replay, onClick = c::restartDrill),
            ),
        )
        Text(d.line.idea, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(12.dp))
    }
}
