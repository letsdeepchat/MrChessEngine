package com.mrchess.app.ui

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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.material3.Icon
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
import com.mrchess.app.BuildConfig
import com.mrchess.app.ui.theme.ButtonIconGap
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrTokens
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
        PremiumCard { vm.openSheet(InfoSheet.PREMIUM) }
        MenuCard(MenuGroup("Account & tools", buildList {
            add(MenuRow("Profile", "@$username · stats, history and friends", Icons.Filled.AccountCircle) { vm.openProfile() })
            add(MenuRow("Import", "A PGN, FEN or board screenshot", Icons.Filled.FileOpen) { vm.go(Screen.IMPORT) })
            add(MenuRow("Review", if (savedGames == 0) "Go through your games with the engine" else "$savedGames saved games to go through", Icons.Filled.Analytics) { vm.go(Screen.REVIEW) })
            if (signIn != null) add(MenuRow("Sign in to back up", "Keep your games when you change phones", Icons.Filled.CloudUpload, onClick = signIn))
        }))
        MenuCard(MenuGroup("Preferences & info", listOf(
            MenuRow("Settings", "Theme, gameplay, payments, help", Icons.Filled.Settings) { vm.go(Screen.SETTINGS) },
        )))
    }
}

@Composable
private fun PremiumCard(onOpen: () -> Unit) {
    Surface(shape = RoundedCornerShape(18.dp), border = MrTokens.CardBorder, color = Color.Transparent) {
        Column(
            Modifier.fillMaxWidth().background(Brush.linearGradient(MrTokens.ButtonGradient.map { it.copy(alpha = 0.32f).compositeOver(MrTokens.BgSurface) })).padding(16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.WorkspacePremium, null, Modifier.size(28.dp), tint = MrTokens.AccentPrimaryLight)
                Spacer(Modifier.width(10.dp))
                Text("MrChess Premium", style = MaterialTheme.typography.titleLarge)
            }
            Spacer(Modifier.height(4.dp))
            Text("Serious chess training at a price that makes sense in India.", style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
            Spacer(Modifier.height(12.dp))
            GradientButton(onOpen, Modifier.fillMaxWidth()) { ButtonLabel("Upgrade to Premium") }
        }
    }
}

/** More → Settings. The gameplay cards are the very rows of ⋮ ([SharedMenus]). */
@Composable
fun SettingsScreen(menus: SharedMenus, language: AppLanguage, vm: MainViewModel) {
    var picker by remember { mutableStateOf<String?>(null) }
    val uri = LocalUriHandler.current
    Page("Settings", onBack = { vm.onBack() }) {
        MenuCard(MenuGroup("Appearance & display", listOf(
            MenuRow("Theme Color", "Accent and buttons", Icons.Filled.Palette, badge = MrTokens.themeColor.label) { picker = "Theme Color" },
            MenuRow("Language", "Menus, tabs and buttons", Icons.Filled.Translate, badge = language.label) { picker = "Language" },
        )))
        MenuCard(MenuGroup("Gameplay & match", menus.timer))
        MenuCard(MenuGroup("Display & coaching", menus.hints + menus.coaching))
        MenuCard(MenuGroup("Board & audio", menus.board))
        MenuCard(MenuGroup("Two Player board", menus.orientation))
        MenuCard(MenuGroup("Account, billing & support", listOf(
            MenuRow("Profile", "Stats, history and friends", Icons.Filled.AccountCircle) { vm.openProfile() },
            MenuRow("Support & Payment", "Payment help, subscriptions, billing", Icons.Filled.Payments) { vm.openSheet(InfoSheet.SUPPORT) },
        )))
        MenuCard(MenuGroup("General & feedback", listOf(
            MenuRow("Help & FAQ", "Short answers to common questions", Icons.AutoMirrored.Filled.HelpOutline) { vm.openSheet(InfoSheet.HELP) },
            MenuRow("Rate the App", "Tell other players what you think", Icons.Filled.StarRate) {
                runCatching { uri.openUri("market://details?id=${BuildConfig.APPLICATION_ID}") }
                    .onFailure { runCatching { uri.openUri(STORE_URL + BuildConfig.APPLICATION_ID) } }
            },
            MenuRow("App version", "Credits and licenses", Icons.Filled.Info, badge = BuildConfig.VERSION_NAME) { vm.openSheet(InfoSheet.ABOUT) },
        )))
    }
    when (picker) {
        "Theme Color" -> MenuSheet(listOf(MenuGroup("Theme Color", ThemeColor.entries.map { c ->
            MenuRow(c.label, if (c == ThemeColor.VIOLET) "The original look" else "Same dark screens, new accent", Icons.Filled.Palette, selected = c == MrTokens.themeColor, swatch = c.gradient) { vm.setThemeColor(c) }
        }))) { picker = null }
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
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(top = 6.dp, bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(18.dp), content = content)
    }
}

/**
 * Premium, Support & Payment, Help and About. [onUpgrade] starts the purchase; while it is null no
 * shop is connected, and the sheet says so instead of offering a button that can't work.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InfoSheets(sheet: InfoSheet, onDismiss: () -> Unit, onUpgrade: (() -> Unit)? = null) {
    val uri = LocalUriHandler.current
    fun open(url: String) { runCatching { uri.openUri(url) } }
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true), containerColor = MrTokens.BgCanvas) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp).padding(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            when (sheet) {
                InfoSheet.PREMIUM -> {
                    SheetTitle("MrChess Premium")
                    Text("Other chess apps ask $4 to $5 a month. Premium is meant to cost far less, so that every Indian player can afford it.", color = MrTokens.TextSecondary)
                    for (line in listOf(
                        "Extra training features as they are added",
                        "No account needed to keep playing offline",
                        "Bot, puzzles, lessons and Engine Review stay as they are",
                    )) Row { Icon(Icons.Filled.Check, null, Modifier.size(20.dp), tint = MrTokens.SemanticEmerald); Spacer(Modifier.width(10.dp)); Text(line) }
                    GradientButton({ onUpgrade?.invoke() }, Modifier.fillMaxWidth(), enabled = onUpgrade != null) { ButtonLabel(if (onUpgrade != null) "Upgrade to Premium" else "Coming soon") }
                    if (onUpgrade == null) Text("Premium isn't on sale yet. Everything in the app is free today and nothing will be charged.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextMuted)
                }
                InfoSheet.SUPPORT -> {
                    SheetTitle("Support & Payment")
                    Faq("Have I been charged?", "No. The app has no paid features yet, so it never takes a payment.")
                    Faq("Where do I manage or cancel a subscription?", "Anything you buy through Google Play is listed in your Play account. The button below opens that page.")
                    Faq("Something is wrong with a payment", "Refunds for Play purchases are handled by Google Play. For anything else, report the problem and say which phone and app version you use (${BuildConfig.VERSION_NAME}). Reports are public, so leave out personal and payment details.")
                    SecondaryButton({ open(SUBSCRIPTIONS_URL) }, Modifier.fillMaxWidth()) { ButtonLabel("Manage subscriptions") }
                    GradientButton({ open(ISSUES_URL) }, Modifier.fillMaxWidth()) { ButtonLabel("Report a problem") }
                }
                InfoSheet.HELP -> {
                    SheetTitle("Help & FAQ")
                    Faq("What works offline?", "The bot, Two Player, puzzles, lessons, import and Engine Review. Live, Play Online and backup need the internet.")
                    Faq("What does accuracy % mean?", "How close a side's moves were to the engine's choices. 100% means every move kept the best winning chances.")
                    Faq("Why can't I move at once?", "The move timer keeps the pieces locked from move 6 so you think first. Switch it off in ⋮ or in Settings.")
                    Faq("How are puzzles chosen?", "“For you” picks puzzles near your puzzle Elo. Pick a level at the top to choose the difficulty yourself.")
                    Faq("Where are my old games?", "More → Review. They stay on this phone, and in your backup if you sign in.")
                    Faq("How do I open a game from another app?", "Share its PGN or a board screenshot to MrChess, or paste it in More → Import.")
                    GradientButton({ open(ISSUES_URL) }, Modifier.fillMaxWidth().padding(top = ButtonIconGap)) { ButtonLabel("Report a problem") }
                }
                InfoSheet.ABOUT -> {
                    SheetTitle("About MrChess")
                    Text("Version ${BuildConfig.VERSION_NAME}")
                    HorizontalDivider(color = MrTokens.BorderSubtle)
                    Text("Engine Review, the bot and the coach run on the Stockfish chess engine (GPL v3, stockfishchess.org).", color = MrTokens.TextSecondary)
                    Text("Opening names: lichess-org/chess-openings (CC0). Puzzles: the Lichess puzzle database (CC0).", color = MrTokens.TextSecondary)
                    GradientButton(onDismiss, Modifier.fillMaxWidth()) { ButtonLabel("OK") }
                }
            }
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
