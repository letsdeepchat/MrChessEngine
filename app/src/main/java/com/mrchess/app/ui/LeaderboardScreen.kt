package com.mrchess.app.ui

import android.content.Context
import android.text.format.DateUtils
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.EmojiEvents
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.data.Connectivity
import com.mrchess.app.data.SettingsRepository
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.core.online.BoardRow
import com.mrchess.core.online.Leaderboard
import com.mrchess.core.online.OnlinePlay
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

data class LeaderboardUiState(
    val rows: List<BoardRow> = emptyList(),
    /** When [rows] were loaded (0: never). */
    val at: Long = 0,
    /** This player's place, also beyond the visible list. */
    val myRank: Int? = null,
    val loading: Boolean = false,
    val note: String? = null,
)

/** Loads the leaderboard when its page is open, at most once in [FRESH_MS] unless asked, and keeps the last list for offline. */
class LeaderboardController(private val context: Context, private val scope: CoroutineScope, private val online: OnlinePlay, private val settings: SettingsRepository) {
    private val _state = MutableStateFlow(settings.leaderboard.let { (at, text) -> LeaderboardUiState(Leaderboard.load(text), at) })
    val state: StateFlow<LeaderboardUiState> = _state
    val available get() = online.available
    val joined get() = settings.onLeaderboard
    val elo get() = settings.onlineElo
    val played get() = settings.onlineGames > 0
    private var job: Job? = null
    private var stale = true

    /** The player's own line changed (joined, left, played): the next look loads again. */
    fun changed() { stale = true }

    fun open() { if (stale || System.currentTimeMillis() - _state.value.at > FRESH_MS) refresh() }

    fun refresh() {
        if (job?.isActive == true) return
        if (!available) { _state.update { it.copy(note = "The leaderboard needs the cloud build (Firebase).") }; return }
        if (!Connectivity.isOnline(context)) { _state.update { it.copy(note = "You're offline. " + if (it.rows.isEmpty()) "The leaderboard needs the internet." else "This is the last list you loaded.") }; return }
        _state.update { it.copy(loading = true, note = null) }
        job = scope.launch {
            val list = withTimeoutOrNull(15_000) { online.ensureSignedIn().mapCatching { online.leaderboard().getOrThrow() } }?.getOrNull()
            if (list == null) { _state.update { it.copy(loading = false, note = "The leaderboard didn't load. Check your connection and try again.") }; return@launch }
            val rows = Leaderboard.rows(list); val now = System.currentTimeMillis()
            stale = false
            settings.saveLeaderboard(now, Leaderboard.save(rows))
            val rank = if (joined.value && played) withTimeoutOrNull(10_000) { online.playersAbove(elo.value).getOrNull() }?.plus(1) else null
            _state.value = LeaderboardUiState(rows, now, rank)
        }
    }

    private companion object { const val FRESH_MS = 5 * 60_000L }
}

/** More → Leaderboard: the best rated players of Play Online, and the player's own place. */
@Composable
fun LeaderboardScreen(vm: MainViewModel, username: String, signIn: (() -> Unit)?) {
    val c = vm.leaderboard
    val st by c.state.collectAsStateWithLifecycle()
    val joined by c.joined.collectAsStateWithLifecycle()
    val elo by c.elo.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { c.open() }
    Column(Modifier.fillMaxSize()) {
        ScreenHeader("Leaderboard", { vm.onBack() }) {
            if (st.loading) CircularProgressIndicator(Modifier.padding(12.dp).size(24.dp), strokeWidth = 2.5.dp, color = MrTokens.AccentPrimary)
            else IconButton(c::refresh, enabled = c.available) { Icon(Icons.Filled.Refresh, "Refresh the leaderboard") }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                OwnPlace(
                    username, elo, st.myRank, joined, played = c.played, signIn,
                    onJoin = { vm.setOnLeaderboard(true) }, onLeave = { vm.setOnLeaderboard(false) },
                    onPlay = { vm.setPlayMode(PlayMode.ONLINE); vm.go(Screen.PLAY) }.takeIf { c.available },
                )
            }
            st.note?.let { n -> item { Text(n, Modifier.padding(horizontal = 6.dp, vertical = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MrTokens.SemanticWarning) } }
            if (st.rows.isNotEmpty()) item {
                Text("Top ${Leaderboard.SIZE} by Play Online Elo · updated ${DateUtils.getRelativeTimeSpanString(st.at, maxOf(st.at, System.currentTimeMillis()), DateUtils.MINUTE_IN_MILLIS)}",
                    Modifier.padding(horizontal = 6.dp, vertical = 6.dp), style = MaterialTheme.typography.labelMedium, color = MrTokens.TextSecondary)
            } else if (st.at > 0 && !st.loading && st.note == null) item {
                Text("Nobody has joined yet. The first player to join leads the board.", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
            }
            items(st.rows) { PlayerRow(it, mine = joined && it.username.equals(username, ignoreCase = true)) }
        }
    }
}

@Composable
private fun OwnPlace(username: String, elo: Int, rank: Int?, joined: Boolean, played: Boolean, signIn: (() -> Unit)?, onJoin: () -> Unit, onLeave: () -> Unit, onPlay: (() -> Unit)?) {
    Surface(shape = RoundedCornerShape(18.dp), color = MrTokens.BgSurface, border = MrTokens.CardBorder) {
        Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(if (rank != null && joined) "#$rank" else "–", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimary)
                Text("@$username", Modifier.weight(1f).padding(horizontal = 12.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Elo $elo", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, maxLines = 1)
            }
            when {
                signIn != null -> {
                    Hint("Sign in to join. Your place then follows you to a new phone.")
                    GradientButton(signIn, Modifier.fillMaxWidth()) { ButtonLabel("Sign in") }
                }
                onPlay == null -> Unit
                !joined -> {
                    Hint("Every player who opens this page will see @$username and your Elo, nothing else. You can change the name in your profile and leave at any time.")
                    GradientButton(onJoin, Modifier.fillMaxWidth()) { ButtonLabel("Join leaderboard") }
                }
                else -> {
                    if (!played) {
                        Hint("Finish one rated Play Online game to get your place.")
                        GradientButton(onPlay, Modifier.fillMaxWidth()) { ButtonLabel("Play Online") }
                    }
                    TextButton(onLeave, Modifier.align(Alignment.End)) { Text(tr("Leave leaderboard"), color = MrTokens.AccentPrimary) }
                }
            }
        }
    }
}

@Composable
private fun Hint(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)

@Composable
private fun PlayerRow(r: BoardRow, mine: Boolean) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        Modifier.fillMaxWidth().background(if (mine) MrTokens.BgElevated else MrTokens.BgSurface, shape).heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(r.rank.toString(), Modifier.widthIn(min = 32.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimary, maxLines = 1)
        Box(Modifier.size(24.dp), contentAlignment = Alignment.Center) { if (r.rank <= 3) Icon(Icons.Filled.EmojiEvents, null, Modifier.size(20.dp), tint = MrTokens.AccentPrimary) }
        Text("@${r.username}" + if (mine) " (you)" else "", Modifier.weight(1f).padding(horizontal = 8.dp), style = MaterialTheme.typography.bodyLarge, fontWeight = if (mine) FontWeight.Bold else FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(r.rating.toString(), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
}
