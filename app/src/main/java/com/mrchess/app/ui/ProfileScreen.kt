package com.mrchess.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.data.SyncStatus
import com.mrchess.core.online.ChallengeOffer
import com.mrchess.core.online.TimeControl
import com.mrchess.core.profile.GameStat
import com.mrchess.core.profile.ModeFilter
import com.mrchess.core.profile.Outcome
import com.mrchess.core.profile.ProfileReport
import com.mrchess.core.profile.TimeRange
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

/**
 * Chess.com-style profile: header with sync status, time and mode filters, stats with a rating /
 * accuracy sparkline, move classifications (tap Brilliant to list those games), skills, social
 * (invite, challenge, friends, share history) and the paginated game history.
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
    onSaveUsername: (String) -> String?,
    actions: ProfileActions,
) {
    BackHandler(onBack = actions.onClose)
    var editBio by remember { mutableStateOf(false) }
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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                item { ProfileCard(username, displayName, email, photoUrl, stats, cloud, onSaveUsername) }
                item { HeaderExtras(social, sync, onEdit = { editBio = true }) }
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
                            st.classFilter?.let { "Games with a ${it.label} move (${listed.size})" } ?: "Game history (${listed.size})",
                            style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold,
                        )
                    }
                    if (listed.isEmpty() && !st.loading) item { Text("No games in this range yet.", style = MaterialTheme.typography.bodyMedium) }
                    items(listed.take(st.pageSize), key = { it.id }) { g -> GameRow(g, st.classFilter) { actions.openGame(g, c.plyFor(g.id)) } }
                    if (listed.size > st.pageSize) item {
                        OutlinedButton(onClick = c::loadMore, modifier = Modifier.fillMaxWidth()) { Text("Load more (${listed.size - st.pageSize} left)") }
                    }
                }
            }
        }
    }
    if (editBio) BioDialog(social, onDismiss = { editBio = false }, onSave = { b, co -> c.setBio(b, co); editBio = false })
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeaderExtras(social: SocialState, sync: SyncStatus, onEdit: () -> Unit) {
    Column {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val (label, color) = when (sync) {
                is SyncStatus.Synced -> "☁ Synced" to Color(0xFF81B64C)
                is SyncStatus.Syncing -> "⟳ Syncing…" to Color(0xFF5C8BB0)
                is SyncStatus.OfflineQueue -> "⏸ Offline queue (${sync.pending})" to Color(0xFFE58F2A)
                is SyncStatus.Failed -> "⚠ Sync failed" to Color(0xFFCA3431)
                SyncStatus.SignedOut -> "📱 On this phone" to Color(0xFF9E9E9E)
            }
            Pill(label, color)
            if (social.joinedAt > 0) Pill("Joined ${date(social.joinedAt)}", MaterialTheme.colorScheme.secondary)
            if (social.country.isNotBlank()) Pill("🌍 ${social.country}", MaterialTheme.colorScheme.secondary)
            Pill("${social.friends.size} friends", MaterialTheme.colorScheme.secondary)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(social.bio.ifBlank { "Add a short bio and your country" }, style = MaterialTheme.typography.bodySmall,
                color = if (social.bio.isBlank()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f))
            IconButton(onClick = onEdit) { Icon(Icons.Filled.Edit, "Edit bio") }
        }
    }
}

@Composable
private fun Pill(text: String, color: Color) {
    Surface(color = color.copy(alpha = 0.16f), shape = RoundedCornerShape(50)) {
        Text(text, color = color, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
    }
}

@Composable
private fun FilterRows(st: ProfileUiState, c: ProfileController) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            TimeRange.entries.forEach { t -> FilterChip(selected = st.range == t, onClick = { c.setRange(t) }, label = { Text(t.label) }) }
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ModeFilter.entries.forEach { m -> FilterChip(selected = st.mode == m, onClick = { c.setMode(m) }, label = { Text(m.label) }) }
        }
    }
}

@Composable
private fun SectionCard(title: String, content: @Composable () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant), modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            content()
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier) {
    Surface(color = MaterialTheme.colorScheme.surface, shape = RoundedCornerShape(10.dp), modifier = modifier) {
        Column(Modifier.padding(vertical = 8.dp, horizontal = 4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}

private fun pct(v: Double?) = v?.let { "%.1f%%".format(it) } ?: "–"

@Composable
private fun ResultStats(r: ProfileReport, loading: Boolean) {
    SectionCard("Stats") {
        if (loading && r.played == 0) LinearProgressIndicator(Modifier.fillMaxWidth())
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatTile("Games", r.played.toString(), Modifier.weight(1f))
            StatTile("Wins", r.wins.toString(), Modifier.weight(1f))
            StatTile("Losses", r.losses.toString(), Modifier.weight(1f))
            StatTile("Draws", r.draws.toString(), Modifier.weight(1f))
        }
        if (r.decided > 0) Row(Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp))) {
            if (r.wins > 0) Box(Modifier.weight(r.wins.toFloat()).fillMaxSize().background(Color(0xFF81B64C)))
            if (r.draws > 0) Box(Modifier.weight(r.draws.toFloat()).fillMaxSize().background(Color(0xFF9E9E9E)))
            if (r.losses > 0) Box(Modifier.weight(r.losses.toFloat()).fillMaxSize().background(Color(0xFFCA3431)))
        }
        if (r.decided > 0) Text("Won ${"%.0f".format(r.pct(r.wins))}% · Drew ${"%.0f".format(r.pct(r.draws))}% · Lost ${"%.0f".format(r.pct(r.losses))}%", style = MaterialTheme.typography.bodySmall)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatTile("Win streak", "${r.currentWinStreak} (best ${r.bestWinStreak})", Modifier.weight(1f))
            StatTile("Avg accuracy", pct(r.averageAccuracy), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatTile("Avg move points", r.averageMovePoints?.let { "%+.1f".format(it) } ?: "–", Modifier.weight(1f))
            StatTile("Predictions", r.predictionAccuracy?.let { "${pct(it)} (+${r.predictionBonus})" } ?: "–", Modifier.weight(1f))
        }
        r.bestWin?.let { g ->
            Text("🏆 Best win: ${g.opponent}${g.opponentRating?.let { " ($it)" } ?: ""} · ${date(g.timestamp)}", style = MaterialTheme.typography.bodyMedium)
        }
        r.rating?.let { Text("Online rating: $it", style = MaterialTheme.typography.bodySmall) }
    }
}

@Composable
private fun PuzzleStats(r: ProfileReport) {
    val p = r.puzzles
    SectionCard("Puzzles") {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatTile("Rating", p.rating.toString(), Modifier.weight(1f))
            StatTile("Solved", p.solved.toString(), Modifier.weight(1f))
            StatTile("Failed", p.failed.toString(), Modifier.weight(1f))
            StatTile("Accuracy", pct(p.accuracy), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            StatTile("Streak", "${p.streak} (best ${p.bestStreak})", Modifier.weight(1f))
            StatTile("Avg time", p.averageTimeMs?.let { "%.0fs".format(it / 1000.0) } ?: "–", Modifier.weight(1f))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Classifications(r: ProfileReport, selected: MoveQuality?, onSelect: (MoveQuality?) -> Unit) {
    SectionCard("Move classifications") {
        if (r.classCounts.isEmpty()) Text("Analyse games in Review to see your Brilliant, Best and Blunder moves here.", style = MaterialTheme.typography.bodySmall)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MoveQuality.entries.filter { (r.classCounts[it] ?: 0) > 0 }.forEach { q ->
                FilterChip(
                    selected = selected == q, onClick = { onSelect(q) },
                    label = { Text("${q.symbol} ${q.label} ${r.classCounts[q]}") },
                    leadingIcon = { Box(Modifier.size(10.dp).background(Color(q.color), CircleShape)) },
                )
            }
        }
        if (selected != null) Text("Tap a game below to jump to its ${selected.label} move.", style = MaterialTheme.typography.bodySmall)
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
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text("%.0f".format(values.last()), fontWeight = FontWeight.Bold)
                Text("%+.0f".format(values.last() - values.first()), style = MaterialTheme.typography.labelSmall,
                    color = if (values.last() >= values.first()) Color(0xFF81B64C) else Color(0xFFCA3431))
            }
        }
    }
}

@Composable
private fun SkillsCard(r: ProfileReport) {
    SectionCard("Skills") {
        r.skills.forEach { s ->
            Column {
                Row {
                    Text(s.label, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    Text(s.score?.let { "%.0f".format(it) } ?: "–", fontWeight = FontWeight.Bold)
                }
                LinearProgressIndicator(progress = { ((s.score ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f) }, modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp))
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
    ShareStatus.ACCEPTED, ShareStatus.COMPLETED -> Color(0xFF81B64C)
    ShareStatus.DECLINED -> Color(0xFFCA3431)
    ShareStatus.EXPIRED -> Color(0xFF9E9E9E)
    ShareStatus.PENDING -> Color(0xFFE58F2A)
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

@Composable
private fun GameRow(g: GameStat, q: MoveQuality?, onClick: () -> Unit) {
    val (badge, color) = when (g.outcome) {
        Outcome.WIN -> "W" to Color(0xFF81B64C)
        Outcome.LOSS -> "L" to Color(0xFFCA3431)
        Outcome.DRAW -> "D" to Color(0xFF9E9E9E)
        null -> "–" to Color(0xFF5C8BB0)
    }
    Card(Modifier.fillMaxWidth().clickable(onClick = onClick)) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(32.dp).background(color, RoundedCornerShape(8.dp)), contentAlignment = Alignment.Center) {
                Text(badge, color = Color.White, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text("vs ${g.opponent}${g.opponentRating?.let { " ($it)" } ?: ""}", fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(g.category.label, g.eco?.let { e -> "$e ${g.openingName.orEmpty()}".trim() }, date(g.timestamp)).joinToString(" · "),
                    style = MaterialTheme.typography.labelSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val badges = g.badges()
                if (badges.isNotEmpty()) Text(badges.joinToString(" · "), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(horizontalAlignment = Alignment.End) {
                g.userAccuracy?.let { Text("%.1f%%".format(it), fontWeight = FontWeight.Bold) }
                if (q != null) Text("${q.symbol} jump", style = MaterialTheme.typography.labelSmall, color = Color(q.color))
            }
        }
    }
}

@Composable
private fun BioDialog(social: SocialState, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    var bio by remember { mutableStateOf(social.bio) }
    var country by remember { mutableStateOf(social.country) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("About you") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(bio, { bio = it.take(160) }, label = { Text("Bio (optional)") }, maxLines = 3)
                OutlinedTextField(country, { country = it.take(40) }, label = { Text("Country (optional)") }, singleLine = true)
            }
        },
        confirmButton = { Button(onClick = { onSave(bio.trim(), country.trim()) }) { Text("Save") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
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
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val tcs = listOf(TimeControl.BULLET_1, TimeControl.BLITZ_3, TimeControl.BLITZ_3_2, TimeControl.RAPID_10)
                    tcs.forEachIndexed { i, x ->
                        SegmentedButton(selected = tc == x, onClick = { tc = x }, shape = SegmentedButtonDefaults.itemShape(i, tcs.size)) { Text(x.id) }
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
