package com.mrchess.app.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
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
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.premium.QuotaStatus
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.DestructiveButton
import com.mrchess.app.ui.theme.DropdownGroup
import com.mrchess.app.ui.theme.DropdownSelector
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrChip
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ScrollHint
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.core.importer.ImportRange
import com.mrchess.core.importer.Outcome
import com.mrchess.core.importer.Platform
import com.mrchess.core.importer.PublicGame
import com.mrchess.core.rules.Side
import java.text.DateFormat
import java.time.LocalDate
import java.util.Date

/** Chess.com and Lichess tabs of More → Import: fetch a player's public games, then the games kept on this phone. */
@Composable
fun ImportGamesScreen(
    st: GamesImportState, all: List<PublicGame>, c: ImportController, platform: Platform, quota: QuotaStatus,
    onBack: () -> Unit, onReview: (PublicGame) -> Unit, footer: @Composable () -> Unit = {},
) {
    val games = remember(all, st.source, st.filter, st.search) { st.shown(all) }
    val stored = remember(all, platform) { all.count { it.platform == platform } }
    val list = rememberLazyListState()
    var confirmClear by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Import", onBack)
        StickyTabs(ImportSource.entries, st.source, ImportSource::label, onSelect = c::setSource)
        Box(Modifier.fillMaxSize()) {
            LazyColumn(Modifier.fillMaxSize().padding(horizontal = 12.dp), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                item(key = "form") { ImportForm(st, c, platform) }
                item(key = "head") {
                    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Imported games ($stored)", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                        if (stored > 0) SecondaryButton({ confirmClear = true }) { ButtonLabel("Clear") }
                    }
                    QuotaBadge(quota, Modifier.padding(top = 4.dp))
                }
                if (stored > 0) item(key = "filters") {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        OutlinedTextField(
                            st.search, c::setSearch, Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("Search a username") },
                            leadingIcon = { Icon(Icons.Filled.Search, null) }, shape = RoundedCornerShape(14.dp),
                        )
                        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GameFilter.entries.forEach { f -> MrChip(st.filter == f, { c.setFilter(f) }, { Text(f.label, maxLines = 1) }) }
                        }
                    }
                }
                if (games.isEmpty()) item(key = "empty") {
                    Text(
                        if (stored > 0) "No game matches this filter." else "Games you import stay on this phone and open without internet.",
                        style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary, modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                items(games, key = { it.id }) { g -> GameCard(g) { onReview(g) } }
                item(key = "foot") {
                    footer()
                    Text(
                        "Uses the public ${platform.label} API and only games anyone can see; no password is needed. Mr. Chess is not affiliated with Chess.com or Lichess.",
                        style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted, modifier = Modifier.padding(top = 6.dp, bottom = 40.dp),
                    )
                }
            }
            ScrollHint(list)
        }
    }
    if (confirmClear) AlertDialog(
        onDismissRequest = { confirmClear = false }, title = { Text("Clear ${platform.label} games?") },
        text = { Text("The $stored games imported from ${platform.label} are removed from this phone. You can import them again.") },
        confirmButton = { DestructiveButton({ confirmClear = false; c.clear() }) { ButtonLabel("Clear") } },
        dismissButton = { SecondaryButton({ confirmClear = false }) { ButtonLabel("Cancel") } },
    )
}

@Composable
private fun ImportForm(st: GamesImportState, c: ImportController, p: Platform) {
    val focus = LocalFocusManager.current
    val start = { focus.clearFocus(); c.start() }
    val busy = st.progress != null
    val ranges = remember { LocalDate.now().let { d -> listOf(DropdownGroup("Newest first", ImportRange.LATEST), DropdownGroup("One month", ImportRange.months(d.year, d.monthValue, 24))) } }
    Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(
            st.username(p), c::setUsername, Modifier.fillMaxWidth(), enabled = !busy, singleLine = true, label = { Text("${p.label} username") }, isError = st.error != null,
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.None, autoCorrectEnabled = false, keyboardType = KeyboardType.Ascii, imeAction = ImeAction.Go),
            keyboardActions = KeyboardActions(onGo = { start() }), shape = RoundedCornerShape(14.dp),
        )
        DropdownSelector("Games", st.range, ranges, ImportRange::label, c::setRange, Modifier.fillMaxWidth(), enabled = !busy)
        if (!busy) GradientButton(start, Modifier.fillMaxWidth(), enabled = st.username(p).isNotBlank()) {
            Icon(Icons.Filled.Download, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)); ButtonLabel("Import Games")
        } else {
            val total = st.range.latest
            if (total != null && st.imported > 0) LinearProgressIndicator(progress = { st.imported / total.toFloat() }, Modifier.fillMaxWidth()) else LinearProgressIndicator(Modifier.fillMaxWidth())
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(st.progress.orEmpty(), Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                SecondaryButton(c::cancel) { ButtonLabel("Cancel") }
            }
        }
        st.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium) }
        st.notice?.let { Text(it, color = MrTokens.SemanticEmerald, style = MaterialTheme.typography.bodyMedium) }
    }
}

@Composable
private fun GameCard(g: PublicGame, onReview: () -> Unit) {
    Surface(shape = RoundedCornerShape(16.dp), color = MrTokens.BgSurface, border = MrTokens.CardBorder) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                Tag(g.platform.label, if (g.platform == Platform.CHESS_COM) MrTokens.SemanticEmerald else MrTokens.WhiteSideAccent)
                if (g.timeClass.isNotEmpty()) Tag(g.timeClass.replaceFirstChar(Char::uppercase), MrTokens.AccentPrimaryLight)
                Spacer(Modifier.weight(1f))
                val (label, color) = when (g.outcome) {
                    Outcome.WIN -> "Win" to MrTokens.SemanticEmerald
                    Outcome.LOSS -> "Loss" to MrTokens.SemanticCrimson
                    Outcome.DRAW -> "Draw" to MrTokens.TextSecondary
                    Outcome.UNKNOWN -> g.result to MrTokens.TextSecondary
                }
                Tag(label, color)
            }
            PlayerLine(g, Side.WHITE)
            PlayerLine(g, Side.BLACK)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(listOfNotNull(g.eco, g.opening).joinToString(" ").ifEmpty { "Opening unknown" }, style = MaterialTheme.typography.bodySmall, color = MrTokens.AccentPrimaryLight, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(g.endedAt)), style = MaterialTheme.typography.bodySmall, color = MrTokens.TextMuted)
                }
                Spacer(Modifier.width(8.dp))
                GradientButton(onReview) { Icon(Icons.Filled.QueryStats, null, Modifier.size(16.dp)); Spacer(Modifier.width(ButtonIconGap)); ButtonLabel("Review Game") }
            }
        }
    }
}

@Composable
private fun PlayerLine(g: PublicGame, side: Side) {
    val me = g.userSide == side
    val white = side == Side.WHITE
    Row(verticalAlignment = Alignment.CenterVertically) {
        Surface(color = if (white) MrTokens.WhiteChip else MrTokens.BlackChip, shape = RoundedCornerShape(3.dp), border = MrTokens.CardBorder, modifier = Modifier.size(12.dp)) {}
        Spacer(Modifier.width(8.dp))
        Text(
            if (white) g.white else g.black, Modifier.weight(1f, fill = false), color = if (me) MrTokens.AccentPrimaryLight else MrTokens.TextPrimary,
            fontWeight = if (me) FontWeight.Bold else FontWeight.Normal, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge,
        )
        (if (white) g.whiteRating else g.blackRating)?.let { Text("  $it", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary) }
        if (me) Text("  you", style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted)
    }
}
