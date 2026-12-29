package com.mrchess.app.ui

import com.mrchess.core.rules.Side
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.graphics.StrokeCap
import com.mrchess.app.ui.theme.tabular
import com.mrchess.app.ui.theme.SignOutButton
import com.mrchess.app.ui.theme.TonalPill
import com.mrchess.app.ui.theme.WalnutCard
import com.mrchess.app.ui.theme.MrTokens
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.data.AvatarPhoto
import com.mrchess.app.data.SyncStatus
import com.mrchess.core.profile.Countries
import com.mrchess.core.online.ChallengeOffer
import com.mrchess.core.online.TimeControl
import com.mrchess.core.profile.GameStat
import com.mrchess.core.profile.ModeFilter
import com.mrchess.core.profile.Outcome
import com.mrchess.core.profile.ProfileReport
import com.mrchess.core.profile.TimeRange
import com.mrchess.core.review.MovePoints
import com.mrchess.core.review.MoveQuality
import com.mrchess.core.social.Friend
import com.mrchess.core.social.ShareRecord
import com.mrchess.core.social.ShareStatus
import com.mrchess.core.social.SocialState
import java.text.DateFormat
import java.util.Date

/** Platform actions the profile needs from the activity (share sheet and contact picker). */
class ProfileActions(
    val share: (ShareIntent) -> Unit,
    /** Opens the system contact picker, then sends [ShareIntent] to the picked contact. */
    val shareToContact: (ShareIntent, onPicked: (String) -> Unit) -> Unit,
    val openGame: (GameStat, ply: Int?) -> Unit,
    val onClose: () -> Unit,
)

private val CardPad = 16.dp
private val Gap = 12.dp

/**
 * Chess.com-style profile in the app's own theme: a hero header (avatar, names, badges, bio,
 * sync status, Edit Profile / Share), a 2×2 stat grid, single-line filter strips, results,
 * the rating / accuracy trend, the ten move classifications (tap one, e.g. Brilliant, to list
 * those games and jump to the move), skills, friends & challenges and the paginated history.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ProfileScreen(
    st: ProfileUiState,
    social: SocialState,
    c: ProfileController,
    username: String,
    displayName: String?,
    email: String?,
    photoUrl: String?,
    stats: ProfileStats,
    sync: SyncStatus,
    cloud: CloudUi,
    photo: AvatarPhoto,
    editing: Boolean,
    actions: ProfileActions,
) {
    if (editing) {
        EditProfileScreen(c, username, displayName, photoUrl, social, photo, sync)
        return
    }
    BackHandler(onBack = actions.onClose)
    var challengeTarget by remember { mutableStateOf<Friend?>(null) }
    var challengeOpen by remember { mutableStateOf(false) }
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column {
            TopAppBar(
                title = { Text("Profile") },
                navigationIcon = { IconButton(onClick = actions.onClose) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Back") } },
                actions = { IconButton(onClick = { actions.share(c.invite("share")) }) { Icon(Icons.Filled.Share, "Invite friends") } },
            )
            val r = st.report
            val listed = st.listed
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = Gap, vertical = Gap),
                verticalArrangement = Arrangement.spacedBy(Gap),
            ) {
                item {
                    HeroHeader(
                        social, username, displayName, email, photoUrl, photo, sync,
                        onEdit = c::openEditor, onShare = { actions.share(c.invite("share")) },
                    )
                }
                item { StatGrid(r, stats) }
                item { AccountCard(cloud, email) }
                item { FilterRows(st, c) }
                if (st.mode == ModeFilter.PUZZLES) {
                    item { PuzzleStats(r) }
                } else {
                    item { ResultStats(r, st.loading) }
                    item { Classifications(r, st.classFilter, c::setClassFilter) }
                }
                if (r.trend.size >= 2) item { TrendCard(r.trendLabel, r.trend) }
                item { SkillsCard(r) }
                item {
                    SocialCard(
                        st, social, c,
                        onInvite = { actions.share(c.invite("share")) },
                        onInviteContact = { val i = c.invite("contact"); actions.shareToContact(i) { name -> c.logContactShare(name, com.mrchess.core.social.ShareKind.INVITE) } },
                        onChallenge = { f -> challengeTarget = f; challengeOpen = true },
                        onRematch = { rec -> actions.share(c.rematch(rec)) },
                    )
                }
                if (st.mode != ModeFilter.PUZZLES) {
                    item {
                        Text(
                            st.classFilter?.let { "Games with a ${it.label} move (${listed.size})" } ?: "Recent games (${listed.size})",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    if (listed.isEmpty() && !st.loading) item { Text("No games in this range yet.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                    items(listed.take(st.pageSize), key = { it.id }) { g -> GameRow(g, st.classFilter) { actions.openGame(g, c.plyFor(g.id)) } }
                    if (listed.size > st.pageSize) item {
                        OutlinedButton(onClick = c::loadMore, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text("Load more (${listed.size - st.pageSize} left)") }
                    }
                }
            }
        }
    }
    if (challengeOpen) ChallengeDialog(
        st, social, c, challengeTarget,
        onDismiss = { challengeOpen = false },
        onSend = { to, uid, tc, color, rated, viaContact ->
            challengeOpen = false
            if (viaContact) {
                val i = c.challenge(to, uid, tc, color, rated, "contact")
                actions.shareToContact(i) { name -> c.logContactShare(name, com.mrchess.core.social.ShareKind.CHALLENGE) }
            } else {
                val i = c.challenge(to, uid, tc, color, rated, "share")
                actions.share(i)
            }
        },
    )
    st.message?.let { m -> AlertDialog(onDismissRequest = c::clearMessage, confirmButton = { TextButton(onClick = c::clearMessage) { Text("OK") } }, text = { Text(m) }) }
}

private fun date(ms: Long) = DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(ms))
private fun monthYear(ms: Long) = java.text.SimpleDateFormat("MMM yyyy", java.util.Locale.getDefault()).format(Date(ms))

@Composable
private fun SectionCard(title: String?, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    WalnutCard(modifier.fillMaxWidth(), padding = CardPad) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            title?.let { Text(it, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold) }
            content()
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeroHeader(
    social: SocialState, username: String, accountName: String?, email: String?, googlePhoto: String?, photo: AvatarPhoto, sync: SyncStatus,
    onEdit: () -> Unit, onShare: () -> Unit,
) {
    val d = social.details
    val name = d.displayName.ifBlank { accountName ?: "@$username" }
    val age = d.age(java.time.LocalDate.now())?.takeIf { d.showAge }
    SectionCard(null) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.clickable(onClick = onEdit)) {
                // Accent avatar ring.
                ProfileAvatar(d, photo, googlePhoto, name, 88.dp, Modifier.border(BorderStroke(3.dp, MrTokens.AccentPrimary), CircleShape).padding(3.dp))
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, modifier = Modifier.align(Alignment.BottomEnd).size(28.dp)) {
                    Box(contentAlignment = Alignment.Center) { Icon(Icons.Filled.Edit, "Edit profile", Modifier.size(16.dp), tint = MaterialTheme.colorScheme.onPrimary) }
                }
            }
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("@$username", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(4.dp), modifier = Modifier.padding(top = 4.dp)) {
                    if (email != null) TonalPill("Google Account", MrTokens.SemanticEmerald) else TonalPill("Guest", MrTokens.AccentCoral)
                    Countries.label(d.country).takeIf { it.isNotBlank() }?.let { MiniBadge(it) }
                    age?.let { MiniBadge("Age $it") }
                    if (social.joinedAt > 0) MiniBadge("Joined ${monthYear(social.joinedAt)}")
                }
            }
        }
        if (d.bio.isNotBlank()) Text(d.bio, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            SyncPill(sync, email != null)
            Pill("${social.friends.size} friends", MrTokens.AccentBerry)
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onEdit, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Edit, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Edit Profile", maxLines = 1)
            }
            OutlinedButton(onClick = onShare, contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp), modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Share, null, Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text("Share / Invite", maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun MiniBadge(text: String) {
    Surface(color = MrTokens.BgElevated, shape = RoundedCornerShape(6.dp), border = BorderStroke(1.dp, MrTokens.BorderSubtle)) {
        Text(text, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp), maxLines = 1)
    }
}

@Composable
private fun SyncPill(sync: SyncStatus, signedIn: Boolean) {
    val (label, color) = when (sync) {
        is SyncStatus.Synced -> "☁ Synced" to MrTokens.SemanticEmerald
        is SyncStatus.Syncing -> "⟳ Syncing…" to MrTokens.AccentPrimary
        is SyncStatus.OfflineQueue -> "⏸ Offline queue (${sync.pending})" to MrTokens.SemanticWarning
        is SyncStatus.Failed -> "⚠ Sync paused" to MrTokens.SemanticCrimson
        SyncStatus.SignedOut -> (if (signedIn) "☁ Connecting…" else "📱 On this phone") to MrTokens.TextSecondary
    }
    Pill(label, color)
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(color = MrTokens.tonal(color), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(color)) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

/**
 * Accuracy & Activity: Avg White Accuracy and Avg Black Accuracy (near-white / light violet rings),
 * then games played, puzzles solved and best streak, then move points and predictions.
 */
@Composable
private fun StatGrid(r: ProfileReport, stats: ProfileStats) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccuracyTile("Avg White Accuracy", r.averageWhiteAccuracy, MrTokens.WhiteSideAccent, Modifier.weight(1f))
            AccuracyTile("Avg Black Accuracy", r.averageBlackAccuracy, MrTokens.BlackSideAccent, Modifier.weight(1f))
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GridTile("Games played", r.played.toString(), "${stats.gamesPlayed} saved", Modifier.weight(1f), MrTokens.AccentPrimary)
            GridTile("Puzzles solved", r.puzzles.solved.toString(), "Rating ${stats.puzzleRating}${if (stats.puzzleProvisional) "?" else ""}", Modifier.weight(1f), MrTokens.AccentBerry)
            GridTile("Best streak", maxOf(r.bestWinStreak, r.puzzles.bestStreak).toString(), "wins · puzzles", Modifier.weight(1f), MrTokens.AccentCoral)
        }
        Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GridTile("Avg move points", r.averageMovePoints?.let { "%+.2f".format(it) } ?: "–", "per move, +5 to −4", Modifier.weight(1f), MrTokens.AccentPrimary)
            GridTile("Predictions", r.predictionAccuracy?.let { "%.0f%%".format(it) } ?: "–", "correct · +${r.predictionBonus} bonus", Modifier.weight(1f), MrTokens.SemanticEmerald)
        }
        if (r.decided > 0) Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GridTile("Win rate", "%.0f%%".format(r.pct(r.wins)), "${r.wins}W · ${r.draws}D · ${r.losses}L", Modifier.weight(1f), MrTokens.SemanticEmerald) {
                WldBar(r, Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun AccuracyTile(label: String, value: Double?, accent: Color, modifier: Modifier) {
    WalnutCard(modifier.fillMaxHeight(), padding = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(
                    progress = { ((value ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxSize(),
                    color = accent, trackColor = accent.copy(alpha = 0.15f), strokeWidth = 5.dp, strokeCap = StrokeCap.Round,
                )
                Text(value?.let { "%.0f".format(it) } ?: "–", style = MaterialTheme.typography.titleMedium.tabular(), fontWeight = FontWeight.Bold, color = accent)
            }
            Spacer(Modifier.width(10.dp))
            Column {
                Text(label, style = MaterialTheme.typography.labelMedium, color = MrTokens.TextSecondary, maxLines = 3)
                Text(pct(value), style = MaterialTheme.typography.titleLarge.tabular(), fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            }
        }
    }
}

@Composable
private fun GridTile(label: String, value: String, caption: String, modifier: Modifier, accent: Color = MrTokens.AccentPrimary, extra: @Composable () -> Unit = {}) {
    WalnutCard(modifier.fillMaxHeight(), padding = 14.dp) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MrTokens.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(value, style = MaterialTheme.typography.headlineSmall.tabular(), fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
        Text(caption, style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted, maxLines = 2, overflow = TextOverflow.Ellipsis)
        extra()
    }
}

@Composable
private fun WldBar(r: ProfileReport, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp))) {
        if (r.wins > 0) Box(Modifier.weight(r.wins.toFloat()).fillMaxHeight().background(WinColor))
        if (r.draws > 0) Box(Modifier.weight(r.draws.toFloat()).fillMaxHeight().background(DrawColor))
        if (r.losses > 0) Box(Modifier.weight(r.losses.toFloat()).fillMaxHeight().background(LossColor))
    }
}

private val WinColor = MrTokens.SemanticEmerald
private val LossColor = MrTokens.SemanticCrimson
private val DrawColor = MrTokens.TextSecondary

@Composable
private fun AccountCard(cloud: CloudUi, email: String?) {
    when {
        !cloud.available -> Unit
        cloud.account == null -> SectionCard(null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Sign in to back up games, puzzles, Learn and your profile.", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                FilledTonalButton(onClick = cloud.onSignIn) { Text("Sign in") }
            }
        }
        else -> SectionCard("Account") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Cloud, null, Modifier.size(20.dp), tint = MrTokens.SemanticEmerald)
                Spacer(Modifier.width(10.dp))
                Text(email ?: cloud.account, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                TextButton(onClick = cloud.onSync) { Text("Sync now", color = MrTokens.AccentPrimary) }
            }
            HorizontalDivider(color = MrTokens.BorderSubtle)
            SignOutButton(cloud.onSignOut, cloud.signingOut)
        }
    }
}

@Composable
private fun FilterRows(st: ProfileUiState, c: ProfileController) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TimeRange.entries.forEach { t -> FilterChip(selected = st.range == t, onClick = { c.setRange(t) }, label = { Text(t.label, maxLines = 1, softWrap = false) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeFilter.entries.forEach { m -> FilterChip(selected = st.mode == m, onClick = { c.setMode(m) }, label = { Text(m.label, maxLines = 1, softWrap = false) }) }
        }
    }
}

@Composable
private fun StatLine(label: String, value: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

private fun pct(v: Double?) = v?.let { "%.1f%%".format(it) } ?: "–"

@Composable
private fun ResultStats(r: ProfileReport, loading: Boolean) {
    SectionCard("Results") {
        if (loading && r.played == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultTile("Wins", r.wins, WinColor, Modifier.weight(1f))
            ResultTile("Draws", r.draws, DrawColor, Modifier.weight(1f))
            ResultTile("Losses", r.losses, LossColor, Modifier.weight(1f))
        }
        if (r.decided > 0) WldBar(r)
        HorizontalDivider()
        StatLine("Games", r.played.toString())
        StatLine("Win streak", "${r.currentWinStreak} (best ${r.bestWinStreak})")
        StatLine("Avg White accuracy", pct(r.averageWhiteAccuracy))
        StatLine("Avg Black accuracy", pct(r.averageBlackAccuracy))
        StatLine("Avg move points", r.averageMovePoints?.let { "%+.2f".format(it) } ?: "–")
        StatLine("Prediction accuracy", pct(r.predictionAccuracy))
        r.bestWin?.let { g -> StatLine("🏆 Best win", "${g.opponent}${g.opponentRating?.let { " ($it)" } ?: ""}") }
        r.rating?.let { StatLine("Online rating", it.toString()) }
    }
}

@Composable
private fun ResultTile(label: String, n: Int, color: Color, modifier: Modifier) {
    Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(Modifier.padding(vertical = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(n.toString(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = color)
            Text(label, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun PuzzleStats(r: ProfileReport) {
    val p = r.puzzles
    SectionCard("Puzzles") {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ResultTile("Solved", p.solved, WinColor, Modifier.weight(1f))
            ResultTile("Failed", p.failed, LossColor, Modifier.weight(1f))
        }
        StatLine("Rating", p.rating.toString())
        StatLine("Accuracy", pct(p.accuracy))
        StatLine("Streak", "${p.streak} (best ${p.bestStreak})")
        StatLine("Average time", p.averageTimeMs?.let { "%.0f s".format(it / 1000.0) } ?: "–")
    }
}

/** All ten classifications with counts and shares; tap one to list the games that have it. */
@Composable
private fun Classifications(r: ProfileReport, selected: MoveQuality?, onSelect: (MoveQuality?) -> Unit) {
    val tiers = MoveQuality.entries.filter { it != MoveQuality.FORCED }
    val total = tiers.sumOf { r.classCounts[it] ?: 0 }.coerceAtLeast(1)
    SectionCard("Move quality") {
        if (r.classCounts.isEmpty()) Text("Analyse games in Review to see your Brilliant, Best and Blunder moves here.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        tiers.forEach { q ->
            val n = r.classCounts[q] ?: 0
            val on = selected == q
            val highlight = q == MoveQuality.BRILLIANT && n > 0
            Surface(
                onClick = { if (n > 0) onSelect(q) },
                color = when { on -> Color(q.color).copy(alpha = 0.28f); highlight -> Color(q.color).copy(alpha = 0.14f); else -> Color.Transparent },
                shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth(),
            ) {
                Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(26.dp).background(Color(q.color), CircleShape), contentAlignment = Alignment.Center) {
                        Text(q.symbol, color = Color(MoveQuality.GLYPH_COLOR), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                    Spacer(Modifier.width(10.dp))
                    Text(q.label, style = MaterialTheme.typography.bodyMedium, fontWeight = if (highlight || on) FontWeight.Bold else FontWeight.Normal, modifier = Modifier.width(92.dp), maxLines = 1)
                    Box(Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(q.color).copy(alpha = 0.15f))) {
                        Box(Modifier.fillMaxWidth(n.toFloat() / total).fillMaxHeight().background(Color(q.color)))
                    }
                    Text(n.toString(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                    Text("%.0f%%".format(n * 100.0 / total), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.End, modifier = Modifier.width(40.dp))
                }
            }
        }
        if (selected != null) Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Showing games with a ${selected.label} move. Tap a game to jump to it.", style = MaterialTheme.typography.bodySmall, modifier = Modifier.weight(1f))
            TextButton(onClick = { onSelect(selected) }) { Text("Clear") }
        }
    }
}

@Composable
private fun TrendCard(label: String, values: List<Double>) {
    SectionCard(label) {
        val line = MaterialTheme.colorScheme.primary
        val min = values.min(); val max = values.max()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.weight(1f).height(64.dp)) {
                val span = (max - min).takeIf { it > 0 } ?: 1.0
                val path = Path()
                values.forEachIndexed { i, v ->
                    val x = if (values.size == 1) 0f else i * size.width / (values.size - 1)
                    val y = (size.height - ((v - min) / span * size.height)).toFloat()
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(path, line, style = Stroke(width = 3.dp.toPx()))
                val last = values.last()
                drawCircle(line, 4.dp.toPx(), Offset(size.width, (size.height - ((last - min) / span * size.height)).toFloat()))
            }
            Spacer(Modifier.width(12.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("%.0f".format(values.last()), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                Text("%+.0f".format(values.last() - values.first()), style = MaterialTheme.typography.labelMedium,
                    color = if (values.last() >= values.first()) WinColor else LossColor)
            }
        }
    }
}

@Composable
private fun SkillsCard(r: ProfileReport) {
    SectionCard("Skills") {
        r.skills.forEach { s ->
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(s.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(s.score?.let { "%.0f".format(it) } ?: "–", fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(progress = { ((s.score ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)))
                Text(s.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SocialCard(
    st: ProfileUiState,
    social: SocialState,
    c: ProfileController,
    onInvite: () -> Unit,
    onInviteContact: () -> Unit,
    onChallenge: (Friend?) -> Unit,
    onRematch: (ShareRecord) -> Unit,
) {
    var showAllHistory by remember { mutableStateOf(false) }
    val now = System.currentTimeMillis()
    SectionCard("Friends & challenges") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Button(onClick = { onChallenge(null) }, modifier = Modifier.weight(1f)) { Text("Challenge") }
            FilledTonalButton(onClick = onInvite, modifier = Modifier.weight(1f)) { Text("Invite") }
        }
        TextButton(onClick = onInviteContact) { Icon(Icons.Filled.PersonAdd, null); Spacer(Modifier.width(6.dp)); Text("Invite a contact…") }
        Text("Your referral code: ${social.referralCode}", style = MaterialTheme.typography.bodySmall)
        st.incoming.forEach { o -> IncomingChallenge(o, onAccept = { c.acceptOffer(o) }, onDecline = { c.decline(o) }) }
        if (social.friends.isNotEmpty()) {
            HorizontalDivider()
            Text("Friends & recent opponents", style = MaterialTheme.typography.titleSmall)
            social.friendList.take(10).forEach { f ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Avatar(null, f.username, 28.dp)
                    Spacer(Modifier.width(8.dp))
                    Column(Modifier.weight(1f)) {
                        Text("@${f.username}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(if (f.lastPlayedAt > 0) "Played ${date(f.lastPlayedAt)}" else "Added ${date(f.addedAt)}", style = MaterialTheme.typography.labelSmall)
                    }
                    TextButton(onClick = { onChallenge(f) }) { Text("Challenge") }
                    TextButton(onClick = { c.removeFriend(f) }) { Text("Remove") }
                }
            }
        }
        val hist = social.historyList
        if (hist.isNotEmpty()) {
            HorizontalDivider()
            Text("Challenge & share history", style = MaterialTheme.typography.titleSmall)
            (if (showAllHistory) hist else hist.take(5)).forEach { h ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "${h.kind.label} ${if (h.outgoing) "to" else "from"} ${if (h.counterpart == "friend") "a friend" else "@" + h.counterpart}",
                            fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis,
                        )
                        val status = h.effectiveStatus(now)
                        Text(listOfNotNull(status.label, h.timeControl?.let { TimeControl.byId(it).label }, if (h.kind != com.mrchess.core.social.ShareKind.INVITE) (if (h.rated) "rated" else "casual") else null, h.code, date(h.createdAt)).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall, color = statusColor(status))
                    }
                    if (h.kind == com.mrchess.core.social.ShareKind.CHALLENGE) TextButton(onClick = { onRematch(h) }) {
                        Text(if (h.effectiveStatus(now) == ShareStatus.COMPLETED) "Rematch" else "Challenge again")
                    }
                }
            }
            if (hist.size > 5) TextButton(onClick = { showAllHistory = !showAllHistory }) { Text(if (showAllHistory) "Show less" else "Show all (${hist.size})") }
        }
    }
}

private fun statusColor(s: ShareStatus) = when (s) {
    ShareStatus.ACCEPTED, ShareStatus.COMPLETED -> MrTokens.SemanticEmerald
    ShareStatus.DECLINED -> MrTokens.SemanticCrimson
    ShareStatus.EXPIRED -> MrTokens.TextMuted
    ShareStatus.PENDING -> MrTokens.SemanticWarning
}

@Composable
private fun IncomingChallenge(o: ChallengeOffer, onAccept: () -> Unit, onDecline: () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.primaryContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("⚔ @${o.fromName} challenges you", fontWeight = FontWeight.Bold)
                Text("${TimeControl.byId(o.timeControl).label} · ${if (o.rated) "rated" else "casual"}", style = MaterialTheme.typography.labelSmall)
            }
            TextButton(onClick = onDecline) { Text("Decline") }
            Button(onClick = onAccept) { Text("Accept") }
        }
    }
}

/** A game card: result stripe on the left, opponent and opening, White / Black accuracy on the right. */
@Composable
private fun GameRow(g: GameStat, q: MoveQuality?, onClick: () -> Unit) {
    val (badge, color) = when (g.outcome) {
        Outcome.WIN -> "Win" to WinColor
        Outcome.LOSS -> "Loss" to LossColor
        Outcome.DRAW -> "Draw" to DrawColor
        null -> "–" to MrTokens.AccentPrimary
    }
    Card(
        onClick = onClick, shape = RoundedCornerShape(14.dp), border = MrTokens.CardBorder,
        colors = CardDefaults.cardColors(containerColor = MrTokens.BgSurface), modifier = Modifier.fillMaxWidth(),
    ) {
        Row(Modifier.height(IntrinsicSize.Min)) {
            Box(Modifier.width(5.dp).fillMaxHeight().background(color))
            Row(Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text("vs ${g.opponent}${g.opponentRating?.let { " ($it)" } ?: ""}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        g.eco?.let { e ->
                            Surface(color = MrTokens.tonal(MrTokens.AccentPrimary), shape = RoundedCornerShape(4.dp)) {
                                Text(e, style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                            }
                            Spacer(Modifier.width(6.dp))
                        }
                        Text(g.openingName ?: "", style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                    Text("$badge · ${g.category.label} · ${date(g.timestamp)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                    val badges = g.badges()
                    if (badges.isNotEmpty()) Text(badges.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                Spacer(Modifier.width(8.dp))
                Column(horizontalAlignment = Alignment.End) {
                    Text("W " + (g.whiteAccuracy?.let { "%.1f%%".format(it) } ?: "–"), style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = if (g.userSide == Side.WHITE) FontWeight.Bold else FontWeight.Normal, color = MrTokens.WhiteSideAccent)
                    Text("B " + (g.blackAccuracy?.let { "%.1f%%".format(it) } ?: "–"), style = MaterialTheme.typography.labelMedium.tabular(),
                        fontWeight = if (g.userSide == Side.BLACK) FontWeight.Bold else FontWeight.Normal, color = MrTokens.BlackSideAccent)
                    val mine = g.userSide
                    val points = if (mine != null) g.totalOf(mine)?.let { "${MovePoints.signed(it)} pts" to it }
                    else g.totalOf(Side.WHITE)?.let { w -> "${MovePoints.signed(w)} / ${MovePoints.signed(g.totalOf(Side.BLACK) ?: 0)} pts" to w }
                    points?.let { (text, p) ->
                        Text(text, style = MaterialTheme.typography.labelMedium.tabular(), fontWeight = FontWeight.Bold, color = if (p >= 0) WinColor else LossColor, maxLines = 1)
                    }
                    if (q != null) Text("${q.symbol} jump", style = MaterialTheme.typography.labelSmall, color = Color(q.color), fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun ChallengeDialog(
    st: ProfileUiState,
    social: SocialState,
    c: ProfileController,
    initial: Friend?,
    onDismiss: () -> Unit,
    onSend: (to: String?, uid: String?, tc: TimeControl, color: String, rated: Boolean, viaContact: Boolean) -> Unit,
) {
    var target by remember { mutableStateOf(initial) }
    var tc by remember { mutableStateOf(TimeControl.BLITZ_3) }
    var color by remember { mutableStateOf("random") }
    var rated by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Challenge a friend") },
        text = {
            Column(Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val t = target
                if (t != null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Opponent: @${t.username}", fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { target = null }) { Text("Change") }
                    }
                } else {
                    OutlinedTextField(st.searchQuery, c::search, label = { Text("Find by @username") }, singleLine = true, prefix = { Text("@") },
                        supportingText = { Text(if (st.searching) "Searching…" else "Or leave empty and share a link / room code.") })
                    st.searchResults.forEach { p ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("@${p.username} (${p.rating})", modifier = Modifier.weight(1f))
                            TextButton(onClick = { c.addFriend(p) }) { Text("Add") }
                            TextButton(onClick = { target = Friend(p.username, p.uid, "search") }) { Text("Pick") }
                        }
                    }
                    if (st.searchResults.isEmpty() && social.friends.isNotEmpty()) {
                        Text("Friends", style = MaterialTheme.typography.labelMedium)
                        social.friendList.take(6).forEach { f ->
                            Text("@${f.username}", modifier = Modifier.fillMaxWidth().clickable { target = f }.padding(vertical = 6.dp))
                        }
                    }
                }
                Text("Time control", style = MaterialTheme.typography.labelMedium)
                // Bullet | Blitz | Rapid | Classical (Total 45+30), scrolling sideways in the narrow dialog.
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TimeControl.entries.forEach { x ->
                        FilterChip(selected = tc == x, onClick = { tc = x }, label = { Text("${x.group.label} · ${x.short}", maxLines = 1, softWrap = false) })
                    }
                }
                Text("Your colour", style = MaterialTheme.typography.labelMedium)
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val cs = listOf("white" to "White", "random" to "Random", "black" to "Black")
                    cs.forEachIndexed { i, (id, label) ->
                        SegmentedButton(selected = color == id, onClick = { color = id }, shape = SegmentedButtonDefaults.itemShape(i, cs.size)) { Text(label) }
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (rated) "Rated (changes online rating)" else "Casual (no rating change)", modifier = Modifier.weight(1f))
                    Switch(rated, { rated = it })
                }
                TextButton(onClick = { onSend(target?.username, target?.uid, tc, color, rated, true) }) { Text("Send to a contact…") }
            }
        },
        confirmButton = {
            Button(onClick = { onSend(target?.username, target?.uid, tc, color, rated, false) }) {
                Text(if (target?.uid != null) "Send & share link" else "Share link")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}
