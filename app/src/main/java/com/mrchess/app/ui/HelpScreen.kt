package com.mrchess.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.Shop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.core.premium.Tier

internal class HelpTopic(val title: String, val items: List<Pair<String, String>>)

internal val HelpTopics = listOf(
    HelpTopic("Moves and accuracy", listOf(
        "What do the move badges mean?" to
            "The engine compares every move with its own best one.\n!! Brilliant: a sound sacrifice\n! Great: the only move that keeps the position\n★ Best: the strongest move\n👍 Excellent and ✓ Good: nearly as strong\n📖 Book: a known opening move\n" +
            "?! Inaccuracy, ? Mistake and ?? Blunder: give away a little, a lot or the game\n❌ Miss: a chance to win that was not taken",
        "How is accuracy % calculated?" to
            "Every move is scored by how much of your winning chances it keeps, from 100% down to 0. The game's accuracy is an average in which bad moves weigh more and book moves less, so a few blunders pull it down.",
        "A badge is missing" to
            "Book and forced moves get theirs at once, the others as soon as the engine has looked at them, usually within a second. In Play Bot switch Show Move Accuracy on; in Two Player use Move badges under the board, which is part of Premium. The free plan includes ${Tier.FREE.dailyReviews} games a day with insights.",
    )),
    HelpTopic("Coach's voice", listOf(
        "How do I get a natural voice?" to
            "Settings → Coach's voice. Tap ▶ to listen to a voice, then Download. Each one is about 21 MB, is needed once and works without the internet afterwards. You can cancel, try again, and download more than one.",
        "How do I switch or delete a voice?" to "In the same list: Use switches at once, the bin deletes the voice and frees its space. Phone voice needs no download and speaks whenever no other voice is chosen.",
        "When does the coach speak?" to "Only when you tap the speaker on the coach's card. A second tap stops it.",
    )),
    HelpTopic("Playing", listOf(
        "How do the Two Player clocks work?" to
            "Pick Blitz (3+2, 5+0), Rapid (10+0, 15+10), Classical (30+0) or Untimed before the first move, or in New Game. White's first move starts the clocks. Every move adds the increment and starts the other side's time. " +
            "The button between the clocks pauses the game, and so does leaving the app. At 0:00 the game is lost on time.",
        "Can I change how the board and the moves look?" to "Yes. ⋮ or Settings → Board theme picks the colours of the squares, and Move style how a move is shown: Classic, Arrow, Trail, Hop, Frame or Instant. Both count for every board, also when you play online.",
        "What works offline?" to "Play Bot, Two Player, puzzles, lessons, game review, games you have imported and downloaded voices. Live, Play Online, the leaderboard, new imports, voice downloads and backup need the internet.",
        "Why can't I move at once?" to "The move timer locks the pieces for a few seconds from move 6, so that you think first. Switch it off in ⋮ or in Settings. Games with chess clocks don't use it.",
        "How does the leaderboard work?" to "More → Leaderboard ranks players by their Elo from rated Play Online games. You are listed only after you sign in, finish a game and tap Join. Others see your @username and Elo, nothing else, and you can leave at any time.",
        "How are puzzles chosen?" to "“For you” picks puzzles near your puzzle Elo. Pick a level at the top to choose the difficulty yourself.",
    )),
    HelpTopic("Review and import", listOf(
        "How do I review a game?" to "Tap Review under the board, or More → Review for your saved games. Start Review goes through the game move by move, and Auto plays it for you.",
        "How do I import games from Lichess or Chess.com?" to "More → Import, choose the site and enter a public username. No password is needed. You can also paste a PGN or FEN, or share a board screenshot to Mr. Chess.",
        "Where are my old games?" to "More → Review. They stay on this phone, and in your backup if you sign in.",
    )),
    HelpTopic("Premium", listOf(
        "What does Premium unlock?" to "Every Learn section, move badges in Two Player, more or unlimited game reviews a day, and no ads. Playing, puzzles and section 1 of each Learn track stay free.",
        "How do I unlock it?" to "Tap anything with a lock, or More → Upgrade to Premium. Pick a plan, which Google Play charges, or enter an unlock code if you were given one. It opens at once.",
        "I paid, but it is still locked" to "Settings → Restore Purchases asks Google Play again. Use the Google account you bought it with.",
    )),
)

/** Help & FAQ: questions that open one at a time, the walkthrough, Google Play and a way to report a problem. */
@Composable
fun HelpScreen(packageName: String, onBack: () -> Unit, onTour: () -> Unit) {
    val uri = LocalUriHandler.current
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    Page("Help & FAQ", onBack) {
        GradientButton(onTour, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Explore, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)); ButtonLabel("Start Walkthrough") }
        for (t in HelpTopics) Column {
            Text(tr(t.title), Modifier.padding(start = 6.dp, bottom = 8.dp), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimary)
            Surface(shape = RoundedCornerShape(18.dp), color = MrTokens.BgSurface, border = MrTokens.CardBorder) {
                Column {
                    t.items.forEachIndexed { i, (q, a) ->
                        if (i > 0) HorizontalDivider(color = MrTokens.BorderSubtle)
                        Question(q, a, open == q) { open = if (open == q) null else q }
                    }
                }
            }
        }
        SecondaryButton({ openStore(uri, packageName) }, Modifier.fillMaxWidth()) { Icon(Icons.Filled.Shop, null, Modifier.size(18.dp)); Spacer(Modifier.width(ButtonIconGap)); ButtonLabel("Open Google Play") }
        TextButton({ runCatching { uri.openUri(ISSUES_URL) } }, Modifier.fillMaxWidth()) { Text(tr("Report a problem"), color = MrTokens.AccentPrimary) }
        Text("Live games powered by Lichess", Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelSmall, color = MrTokens.TextMuted, textAlign = TextAlign.Center)
    }
}

@Composable
private fun Question(q: String, a: String, open: Boolean, onToggle: () -> Unit) {
    val turn by animateFloatAsState(if (open) 180f else 0f, label = "faq")
    Column(Modifier.fillMaxWidth().clickable(onClick = onToggle).semantics { stateDescription = if (open) "Open" else "Closed" }.padding(horizontal = 14.dp)) {
        Row(Modifier.heightIn(min = 52.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(q, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold)
            Icon(Icons.Filled.KeyboardArrowDown, null, Modifier.rotate(turn), tint = MrTokens.AccentPrimary)
        }
        AnimatedVisibility(open) { Text(a, Modifier.padding(bottom = 14.dp), style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary) }
    }
}
