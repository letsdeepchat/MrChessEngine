package com.mrchess.app.ui

import androidx.compose.material.icons.filled.Explore
import androidx.compose.ui.platform.UriHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.StarRate
import androidx.compose.material.icons.filled.Translate
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import android.app.Activity
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.PrivacyTip
import androidx.compose.material.icons.filled.Restore
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.mrchess.app.BuildConfig
import com.mrchess.app.ads.AdBanner
import com.mrchess.app.premium.QuotaStatus
import com.mrchess.core.premium.Tier
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import androidx.compose.foundation.layout.Box
import com.mrchess.app.ui.theme.MrLogo
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.ScrollHint
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.ThemeColor

/** Sheets any screen can open through [MainViewModel.openSheet]. */
enum class InfoSheet { PREMIUM, SUPPORT, HELP, ABOUT }

private const val ISSUES_URL = "https://github.com/letsdeepchat/mrchessengine/issues"
private const val SUBSCRIPTIONS_URL = "https://play.google.com/store/account/subscriptions"
private const val STORE_URL = "https://play.google.com/store/apps/details?id="

/** The fifth tab: Premium, then account and tools, then settings. */
@Composable
fun MoreScreen(username: String, savedGames: Int, signIn: (() -> Unit)?, vm: MainViewModel) {
    Page("More") {
        val tier by vm.tier.collectAsStateWithLifecycle()
        val quota by vm.quota.collectAsStateWithLifecycle()
        PremiumCard(tier, quota) { vm.openSheet(InfoSheet.PREMIUM) }
        MenuCard(MenuGroup("Account & tools", buildList {
            add(MenuRow("Profile", "@$username · stats, history and friends", Icons.Filled.AccountCircle) { vm.openProfile() })
            add(MenuRow("Import", "Chess.com, Lichess, PGN or screenshot", Icons.Filled.FileOpen) { vm.go(Screen.IMPORT) })
            add(MenuRow("Review", if (savedGames == 0) "Go through your games with the engine" else "$savedGames saved games to go through", Icons.Filled.Analytics) { vm.go(Screen.REVIEW) })
            if (signIn != null) add(MenuRow("Sign in to back up", "Keep your games when you change phones", Icons.Filled.CloudUpload, onClick = signIn))
        }))
        MenuCard(MenuGroup("Preferences & info", listOf(
            MenuRow("Settings", "Theme, gameplay, payments, help", Icons.Filled.Settings) { vm.go(Screen.SETTINGS) },
            rateRow(LocalUriHandler.current),
        )))
        AdBanner(vm.ads)
    }
}

/** Opens the app's page in the Play Store app, or in the browser on a phone without it. */
private fun rateRow(uri: UriHandler) = MenuRow("Rate Your App", "Tell other players what you think", Icons.Filled.StarRate) {
    runCatching { uri.openUri("market://details?id=${BuildConfig.APPLICATION_ID}") }
        .onFailure { runCatching { uri.openUri(STORE_URL + BuildConfig.APPLICATION_ID) } }
}

@Composable
private fun PremiumCard(tier: Tier, quota: QuotaStatus, onOpen: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), border = MrTokens.CardBorder, color = Color.Transparent) {
        Column(
            Modifier.fillMaxWidth().background(Brush.linearGradient(MrTokens.ButtonGradient.map { it.copy(alpha = 0.32f * MrTokens.themeColor.tint).compositeOver(MrTokens.BgSurface) })).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                MrLogo(36.dp)
                Spacer(Modifier.width(10.dp))
                Text("MrChess Premium", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(4.dp))
            Text(if (tier.paid) "${tier.label} plan · no ads" else "All lessons, more game reviews, no ads.", style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
            Spacer(Modifier.height(8.dp))
            QuotaBadge(quota)
            Spacer(Modifier.height(12.dp))
            GradientButton(onOpen, Modifier.fillMaxWidth()) { ButtonLabel(if (tier.paid) "Your plan" else "Upgrade to Premium") }
        }
    }
}

/** More → Settings. The gameplay cards are the very rows of ⋮ ([SharedMenus]). */
@Composable
fun SettingsScreen(menus: SharedMenus, language: AppLanguage, vm: MainViewModel) {
    var picker by remember { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    val activity = LocalContext.current as? Activity
    val tier by vm.tier.collectAsStateWithLifecycle()
    val debugTier by vm.debugTier.value.collectAsStateWithLifecycle()
    val adChoices by vm.ads.privacyChoices.collectAsStateWithLifecycle()
    Page("Settings", onBack = { vm.onBack() }) {
        MenuCard(MenuGroup("Appearance & display", listOf(
            MenuRow("Theme Color", "Accent and buttons", Icons.Filled.Palette, badge = MrTokens.themeColor.label) { picker = "Theme Color" },
            MenuRow("Language", "Menus, tabs and buttons", Icons.Filled.Translate, badge = language.label) { picker = "Language" },
        )))
        MenuCard(MenuGroup("Gameplay & match", menus.timer))
        MenuCard(MenuGroup("Display & coaching", menus.hints + menus.coaching))
        MenuCard(MenuGroup("Board & audio", menus.board))
        MenuCard(MenuGroup("Two Player board", menus.orientation))
        MenuCard(MenuGroup("Account, billing & support", buildList {
            add(MenuRow("Profile", "Stats, history and friends", Icons.Filled.AccountCircle) { vm.openProfile() })
            add(MenuRow("Your plan", "Plans, daily reviews, ads", Icons.Filled.WorkspacePremium, badge = tier.label) { vm.openSheet(InfoSheet.PREMIUM) })
            add(MenuRow("Restore Purchases", "After a new phone or reinstall", Icons.Filled.Restore) { vm.restorePurchases() })
            add(MenuRow("Support & Payment", "Payment help, subscriptions, billing", Icons.Filled.Payments) { vm.openSheet(InfoSheet.SUPPORT) })
            if (adChoices && !tier.adFree) add(MenuRow("Ad privacy choices", "Change what you agreed to", Icons.Filled.PrivacyTip) { activity?.let(vm.ads::showPrivacyChoices) })
            if (BuildConfig.DEBUG) add(MenuRow("Test plan", "Debug builds only: pretend to own a plan", Icons.Filled.BugReport, badge = debugTier?.label ?: "Off") { picker = "Test plan" })
        }))
        MenuCard(MenuGroup("General & feedback", listOf(
            MenuRow("Help & FAQ", "Short answers to common questions", Icons.AutoMirrored.Filled.HelpOutline) { vm.openSheet(InfoSheet.HELP) },
            MenuRow("App tour", "See again what the app can do", Icons.Filled.Explore) { vm.startTour() },
            rateRow(uri),
            MenuRow("App version", "Credits and licenses", Icons.Filled.Info, badge = BuildConfig.VERSION_NAME) { vm.openSheet(InfoSheet.ABOUT) },
        )))
    }
    when (picker) {
        "Theme Color" -> MenuSheet(listOf(MenuGroup("Theme Color", ThemeColor.entries.map { c ->
            MenuRow(c.label, if (c == ThemeColor.BLOSSOM) "Soft pink with pastel blue" else "Same dark screens, new accent", Icons.Filled.Palette, selected = c == MrTokens.themeColor, swatch = c.gradient) { vm.setThemeColor(c) }
        }))) { picker = null }
        "Test plan" -> MenuSheet(listOf(MenuGroup("Test plan", listOf(MenuRow("Off", "What Google Play says", Icons.Filled.BugReport, selected = debugTier == null) { vm.debugTier.set(null) }) +
            Tier.entries.map { t -> MenuRow(t.label, t.dailyReviews?.let { "$it reviews a day" } ?: "Unlimited reviews", Icons.Filled.BugReport, selected = t == debugTier) { vm.debugTier.set(t) } } +
            MenuRow("Reset today's reviews", "Start the daily count again", Icons.Filled.Restore) { vm.resetReviews() }))) { picker = null }
        "Language" -> MenuSheet(listOf(MenuGroup("Language", AppLanguage.entries.map { l ->
            MenuRow(l.label, l.note, Icons.Filled.Translate, selected = l == language) { vm.setLanguage(l) }
        }))) { picker = null }
    }
}

/** Header and a scrolling column of cards. */
@Composable
private fun Page(title: String, onBack: (() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize()) {
        ScreenHeader(title, onBack)
        val scroll = rememberScrollState()
        Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 12.dp).padding(top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
            ScrollHint(scroll)
        }
    }
}

/** Premium, Support & Payment, Help and About. [plans] is the content of the Premium sheet. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheets(sheet: InfoSheet, onDismiss: () -> Unit, plans: @Composable (manage: () -> Unit) -> Unit = {}) {
    val uri = LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        val scroll = rememberScrollState()
        Box {
        Column(Modifier.fillMaxWidth().verticalScroll(scroll).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (sheet) {
                InfoSheet.PREMIUM -> plans { open(SUBSCRIPTIONS_URL) }
                InfoSheet.SUPPORT -> {
                    SheetTitle("Support & Payment")
                    Faq("How do payments work?", "Every purchase goes through Google Play; the app never sees your card or UPI details. Subscriptions renew until you cancel them, Lifetime is a single payment.")
                    Faq("My plan is missing", "Settings → Restore Purchases asks Google Play again. Use the same Google account you bought it with.")
                    Faq("Where do I manage or cancel a subscription?", "In your Google Play account. The button below opens that page.")
                    Faq("Something is wrong with a payment", "Refunds for Play purchases are handled by Google Play. For anything else, report the problem and say which phone and app version you use (${BuildConfig.VERSION_NAME}). Reports are public, so leave out personal and payment details.")
                    SecondaryButton({ open(SUBSCRIPTIONS_URL) }, Modifier.fillMaxWidth()) { ButtonLabel("Manage subscriptions") }
                    GradientButton({ open(ISSUES_URL) }, Modifier.fillMaxWidth()) { ButtonLabel("Report a problem") }
                }
                InfoSheet.HELP -> {
                    SheetTitle("Help & FAQ")
                    Faq("What works offline?", "The bot, Two Player, puzzles, lessons, games you have imported and Engine Review. Live, Play Online, new imports and backup need the internet.")
                    Faq("What does accuracy % mean?", "How close a side's moves were to the engine's choices. 100% means every move kept the best winning chances.")
                    Faq("Why can't I move at once?", "The move timer keeps the pieces locked from move 6 so you think first. Switch it off in ⋮ or in Settings.")
                    Faq("How are puzzles chosen?", "“For you” picks puzzles near your puzzle Elo. Pick a level at the top to choose the difficulty yourself.")
                    Faq("Which lessons are free?", "Section 1 of Fundamentals, of Endgames and of the White and Black openings, and every opening you add yourself. The later sections come with any Premium plan.")
                    Faq("What counts as a game review?", "Live insights, Game Summary and Game Review of one game count once a day together. Free includes ${Tier.FREE.dailyReviews} games a day; the count starts again at midnight. With Show Move Accuracy off, a game only counts when you open its summary.")
                    Faq("Where are my old games?", "More → Review. They stay on this phone, and in your backup if you sign in.")
                    Faq("How do I open a game from another app?", "More → Import fetches your games from Chess.com or Lichess by username. You can also share a PGN or a board screenshot to MrChess.")
                    GradientButton({ open(ISSUES_URL) }, Modifier.fillMaxWidth().padding(top = ButtonIconGap)) { ButtonLabel("Report a problem") }
                }
                InfoSheet.ABOUT -> {
                    Row(verticalAlignment = Alignment.CenterVertically) { MrLogo(44.dp); Spacer(Modifier.width(12.dp)); SheetTitle("About MrChess") }
                    Text("Version ${BuildConfig.VERSION_NAME}")
                    HorizontalDivider(color = MrTokens.BorderSubtle)
                    Text("Engine Review, the bot and the coach run on the Stockfish chess engine (GPL v3, stockfishchess.org).", color = MrTokens.TextSecondary)
                    Text("The coach's voice: Piper voice “Kristin” from public-domain LibriVox recordings, spoken by sherpa-onnx (Apache 2.0), ONNX Runtime (MIT) and espeak-ng (GPL v3). Source: github.com/letsdeepchat/mrchessengine.", color = MrTokens.TextSecondary)
                    Text("Opening names: lichess-org/chess-openings (CC0). Puzzles: the Lichess puzzle database (CC0). MrChess is not affiliated with Chess.com or Lichess.", color = MrTokens.TextSecondary)
                    GradientButton(onDismiss, Modifier.fillMaxWidth()) { ButtonLabel("OK") }
                }
            }
        }
        ScrollHint(scroll)
        }
    }
}

@Composable
private fun SheetTitle(text: String) = Text(tr(text), style = MaterialTheme.typography.titleLarge)

@Composable
private fun Faq(question: String, answer: String) = Column {
    Text(question, fontWeight = FontWeight.SemiBold)
    Text(answer, style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
    HorizontalDivider(Modifier.padding(top = 12.dp), color = MrTokens.BorderSubtle)
}
