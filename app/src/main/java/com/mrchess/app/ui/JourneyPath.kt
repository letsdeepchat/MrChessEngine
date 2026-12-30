package com.mrchess.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.StarBorder
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.SolidColor
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.accentTint
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.tabular

/** Progress only; whether a step can be opened is [JourneyNode.locked]. */
enum class NodeState(val label: String) { COMPLETED("Completed"), IN_PROGRESS("In progress"), AVAILABLE("Not started") }

/** One node of a journey. [glyph] is a chess piece or short symbol; [stars] null = no star row. */
class JourneyNode(
    val key: String,
    val title: String,
    val subtitle: String,
    val glyph: String,
    val state: NodeState,
    /** Fill of the progress ring, 0..1. */
    val progress: Float,
    val stars: Int? = null,
    /** Where "Continue" leads: drawn with a soft glow. */
    val active: Boolean = false,
    /** Needs Premium: a tap opens the unlock sheet instead. */
    val locked: Boolean = false,
    val onClick: () -> Unit,
)

/** A titled part of a journey with its nodes. */
class JourneySection(val key: String, val stage: String, val title: String, val summary: String, val nodes: List<JourneyNode>, val locked: Boolean = false)

private val NodeSize = 60.dp
/** The path winds down the screen: horizontal node centres as a fraction of the width. */
private val Winding = floatArrayOf(0.24f, 0.40f, 0.66f, 0.76f, 0.60f, 0.34f)
internal fun windingX(i: Int): Float = Winding[i.mod(Winding.size)]

/** Section banner: stage, title, what it teaches and how much of it is done. */
@Composable
internal fun JourneySectionHeader(s: JourneySection, number: Int, accent: Color, onUnlock: () -> Unit) {
    val done = s.nodes.count { it.state == NodeState.COMPLETED }
    Surface(
        color = MrTokens.BgSurface, shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(Modifier.then(if (s.locked) Modifier.clickable(onClickLabel = "Unlock ${s.title}", onClick = onUnlock) else Modifier).background(accentTint(0.26f, MrTokens.BgSurface)).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("SECTION $number · ${s.stage.uppercase()}", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(s.title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(s.summary, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Spacer(Modifier.width(12.dp))
            if (s.locked) Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Icon(Icons.Filled.Lock, null, Modifier.size(22.dp), tint = MrTokens.AccentPrimaryLight)
                Tag(tr("Premium"), MrTokens.AccentPrimaryLight)
            } else Box(Modifier.size(46.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { if (s.nodes.isEmpty()) 0f else done / s.nodes.size.toFloat() }, modifier = Modifier.fillMaxSize(),
                    color = if (done == s.nodes.size) MrTokens.SemanticEmerald else accent, trackColor = accent.copy(alpha = 0.18f), strokeWidth = 4.dp, strokeCap = StrokeCap.Round,
                )
                Text("$done/${s.nodes.size}", style = MaterialTheme.typography.labelSmall.tabular(), fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}

/**
 * One row of the path: the round node with its icon and progress ring, the title and state beside
 * it, and the connector to the previous and next node drawn behind. The two halves of a connector
 * meet at the row border, so rows may grow with the font size. A [JourneyNode.locked] one shows a lock.
 */
@Composable
internal fun JourneyNodeRow(n: JourneyNode, index: Int, count: Int, accent: Color) {
    val x = windingX(index)
    val from = if (index > 0) (windingX(index - 1) + x) / 2 else null
    val to = if (index < count - 1) (windingX(index + 1) + x) / 2 else null
    val color = if (n.state == NodeState.COMPLETED) MrTokens.SemanticEmerald else accent
    val done = n.state == NodeState.COMPLETED
    val glow = if (n.active && !rememberReducedMotion()) {
        val a by rememberInfiniteTransition(label = "glow").animateFloat(0.10f, 0.30f, infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "glowAlpha")
        a
    } else if (n.active) 0.22f else 0f
    BoxWithConstraints(
        Modifier.fillMaxWidth().heightIn(min = 98.dp)
            .drawBehind {
                val c = Offset(size.width * x, size.height / 2)
                val stroke = Stroke(
                    4.dp.toPx(), cap = StrokeCap.Round,
                    pathEffect = if (done) null else PathEffect.dashPathEffect(floatArrayOf(2.dp.toPx(), 10.dp.toPx())),
                )
                fun link(edgeX: Float, edgeY: Float) = drawPath(
                    Path().apply { moveTo(edgeX, edgeY); quadraticTo(c.x, edgeY, c.x, c.y) },
                    (if (done) MrTokens.SemanticEmerald else MrTokens.BorderSubtle).copy(alpha = 0.8f), style = stroke,
                )
                from?.let { link(size.width * it, 0f) }
                to?.let { link(size.width * it, size.height) }
            }
            .clickable(onClickLabel = (if (n.locked) "Unlock " else "Open ") + n.title, onClick = n.onClick)
            .semantics(mergeDescendants = true) { stateDescription = (if (n.locked) "Locked, Premium. " else "") + n.state.label + if (n.active) ", next up" else "" },
        contentAlignment = Alignment.CenterStart,
    ) {
        val nodeLeft = maxWidth * x - NodeSize / 2
        val textRight = x < 0.5f
        Box(Modifier.offset(x = nodeLeft).size(NodeSize), contentAlignment = Alignment.Center) {
            if (n.active) Box(Modifier.size(NodeSize).drawBehind { drawCircle(accent, size.minDimension * 0.68f, alpha = glow) })
            Box(Modifier.fillMaxSize().clip(CircleShape).background(MrTokens.BgCanvas))
            CircularProgressIndicator(
                progress = { n.progress }, modifier = Modifier.fillMaxSize(), color = color, trackColor = color.copy(alpha = 0.28f), strokeWidth = 4.dp, strokeCap = StrokeCap.Round,
            )
            // Next up: the full accent blend. Still to come: the same blend as a tint.
            Box(Modifier.size(NodeSize - 14.dp).clip(CircleShape).background(when { done -> SolidColor(color); n.active -> AccentBrush; else -> accentTint(0.34f, MrTokens.BgElevated) }), contentAlignment = Alignment.Center) {
                if (n.locked && !done) Icon(Icons.Filled.Lock, null, Modifier.size(20.dp), tint = MrTokens.TextSecondary)
                else Text(n.glyph, fontSize = 24.sp, maxLines = 1, color = when { done -> MrTokens.OnAccentDark; n.active -> MrTokens.OnGradient; else -> MrTokens.TextPrimary })
            }
            if (done) Box(
                Modifier.align(Alignment.BottomEnd).size(22.dp).clip(CircleShape).background(MrTokens.BgCanvas).padding(2.dp).clip(CircleShape).background(MrTokens.SemanticEmerald),
                contentAlignment = Alignment.Center,
            ) { Icon(Icons.Filled.Check, null, Modifier.size(14.dp), tint = MrTokens.OnAccentDark) }
        }
        val gap = 12.dp
        val textX = if (textRight) nodeLeft + NodeSize + gap else 12.dp
        val textW = if (textRight) maxWidth - textX - 12.dp else nodeLeft - gap - 12.dp
        Column(
            Modifier.offset(x = textX).width(textW).padding(vertical = 8.dp),
            horizontalAlignment = if (textRight) Alignment.Start else Alignment.End, verticalArrangement = Arrangement.spacedBy(1.dp),
        ) {
            val align = if (textRight) TextAlign.Start else TextAlign.End
            Text(n.title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Text(n.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
            n.stars?.let { StarRow(it) }
            Text(
                when { n.active -> "Next up"; done -> "✓ Completed"; n.locked -> "Premium"; else -> n.state.label },
                style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 1,
                color = when { n.active -> accent; done -> MrTokens.SemanticEmerald; n.state == NodeState.IN_PROGRESS -> MrTokens.SemanticWarning; else -> MrTokens.TextMuted },
            )
        }
    }
}

/** 0–3 mastery stars. */
@Composable
internal fun StarRow(stars: Int) {
    Row { repeat(3) { i -> Icon(if (i < stars) Icons.Filled.Star else Icons.Filled.StarBorder, null, Modifier.size(16.dp), tint = MrTokens.AccentPrimary) } }
}
