package com.mrchess.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.MenuBook
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lightbulb
import androidx.compose.material.icons.filled.Replay
import androidx.compose.material.icons.filled.School
import androidx.compose.material.icons.filled.SportsScore
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.core.learn.ClassicBasics
import com.mrchess.core.learn.OpeningCatalog
import com.mrchess.core.learn.PracticeSet
import com.mrchess.core.review.OpeningTracker
import com.mrchess.core.rules.Side

/**
 * Learn tab: Classic Basics (lessons), Practice (positions against the bot) and Opening Practice
 * (main lines move by move). [practiceBoard] draws the shared board screen for a practice game.
 */
@Composable
fun LearnScreen(st: LearnUiState, c: LearnController, practiceBoard: @Composable () -> Unit) {
    when {
        st.practice != null -> practiceBoard()
        st.lesson != null -> LessonBoard(st, c)
        st.drill != null -> DrillBoard(st, c)
        st.section == null -> LearnHome(c)
        else -> SectionList(st, c, st.section)
    }
}

@Composable
private fun TopRow(title: String, subtitle: String? = null, onBack: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } else Spacer(Modifier.width(8.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            subtitle?.let { Text(it, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
    }
}

@Composable
private fun LearnHome(c: LearnController) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow("Learn", onBack = null)
        for (sec in LearnSection.entries) {
            val icon: ImageVector = when (sec) {
                LearnSection.BASICS -> Icons.Filled.School
                LearnSection.PRACTICE -> Icons.Filled.SportsScore
                LearnSection.OPENINGS -> Icons.AutoMirrored.Filled.MenuBook
            }
            val count = when (sec) {
                LearnSection.BASICS -> "${ClassicBasics.lessons.size} lessons"
                LearnSection.PRACTICE -> "${PracticeSet.positions.size} positions"
                LearnSection.OPENINGS -> "${OpeningCatalog.lines.size} main lines"
            }
            Surface(
                onClick = { c.open(sec) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceVariant,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 6.dp),
            ) {
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.primaryContainer) {
                        Icon(icon, null, Modifier.padding(10.dp).size(28.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(sec.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(sec.blurb, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(count, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    }
                    Icon(Icons.AutoMirrored.Filled.ArrowForward, null)
                }
            }
        }
    }
}

@Composable
private fun ListItem(title: String, body: String, done: Boolean, onClick: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Surface(
        onClick = onClick, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
    ) {
        Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                if (done) Icon(Icons.Filled.CheckCircle, "Completed", tint = Color(0xFF81B64C), modifier = Modifier.size(20.dp))
            }
            Text(body, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            trailing?.invoke()
        }
    }
}

@Composable
private fun SectionList(st: LearnUiState, c: LearnController, sec: LearnSection) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow(sec.title, sec.blurb, onBack = c::back)
        when (sec) {
            LearnSection.BASICS -> ClassicBasics.lessons.forEachIndexed { i, l ->
                ListItem("${i + 1}. ${l.title}", l.summary, l.id in st.completedLessons, onClick = { c.startLesson(l) })
            }
            LearnSection.PRACTICE -> PracticeSet.positions.forEach { p ->
                ListItem(p.title, p.goal + " Play as ${p.side.label} against the bot.", false, onClick = { c.startPractice(p) })
            }
            LearnSection.OPENINGS -> OpeningCatalog.lines.forEach { line ->
                ListItem("${line.eco} · ${line.name}", line.sanMoves.chunked(2).mapIndexed { i, mv -> "${i + 1}. ${mv.joinToString(" ")}" }.joinToString(" "),
                    line.id in st.completedLines, onClick = { c.startDrill(line, Side.WHITE) }) {
                    Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilledTonalButton(onClick = { c.startDrill(line, Side.WHITE) }, modifier = Modifier.height(34.dp)) { Text("As White") }
                        OutlinedButton(onClick = { c.startDrill(line, Side.BLACK) }, modifier = Modifier.height(34.dp)) { Text("As Black") }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun Feedback(st: LearnUiState, fallback: String) {
    Surface(
        color = when (st.good) { true -> Color(0xFF2E7D32); false -> Color(0xFFC62828); null -> MaterialTheme.colorScheme.surfaceVariant },
        contentColor = if (st.good == null) MaterialTheme.colorScheme.onSurfaceVariant else Color.White,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp).heightIn(min = 44.dp),
    ) {
        Text(st.message ?: fallback, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(10.dp))
    }
}

@Composable
private fun LessonBoard(st: LearnUiState, c: LearnController) {
    val run = st.lesson ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        TopRow(run.lesson.title, "Task ${run.task + 1} of ${run.lesson.tasks.size}", onBack = c::back)
        Text(run.lesson.summary, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(6.dp))
        Feedback(st, run.current.prompt)
        Spacer(Modifier.height(6.dp))
        ChessBoard(
            position = run.position,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f),
            flipped = false,
            lastMove = run.lastMove,
            selected = st.selected ?: st.hintSquare,
            targets = st.targets,
            onTap = c::onSquareTap,
        )
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = c::retryTask, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Replay, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Reset")
            }
            FilledTonalButton(onClick = c::nextTask, enabled = run.done, modifier = Modifier.weight(1f)) {
                Text(if (run.last) "Finish lesson" else "Next task"); Spacer(Modifier.width(4.dp))
                Icon(Icons.AutoMirrored.Filled.ArrowForward, null, Modifier.size(16.dp))
            }
        }
    }
}

@Composable
private fun DrillBoard(st: LearnUiState, c: LearnController) {
    val d = st.drill ?: return
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        // The opening name follows the book as the line gets deeper.
        TopRow(d.line.name, st.drillOpening?.let(OpeningTracker::label) ?: "${d.line.eco} · playing as ${d.userSide.label}", onBack = c::back)
        Feedback(st, if (d.userTurn) "Your move as ${d.userSide.label}." else "Watch the reply…")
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
        Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = c::drillHint, enabled = d.userTurn && st.hintSquare == null, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Lightbulb, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Hint")
            }
            OutlinedButton(onClick = c::restartDrill, modifier = Modifier.weight(1f)) {
                Icon(Icons.Filled.Replay, null, Modifier.size(16.dp)); Spacer(Modifier.width(4.dp)); Text("Restart")
            }
        }
        Text(d.line.idea, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 12.dp))
        Spacer(Modifier.height(12.dp))
    }
}
