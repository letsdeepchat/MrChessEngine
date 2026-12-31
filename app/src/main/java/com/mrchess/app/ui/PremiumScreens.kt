package com.mrchess.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.QueryStats
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.mrchess.app.premium.QuotaStatus
import com.mrchess.app.premium.ShopState
import com.mrchess.app.ui.theme.AccentBrush
import com.mrchess.app.ui.theme.ButtonLabel
import com.mrchess.app.ui.theme.GradientButton
import com.mrchess.app.ui.theme.MrLogo
import com.mrchess.app.ui.theme.MrTokens
import com.mrchess.app.ui.theme.SecondaryButton
import com.mrchess.app.ui.theme.accentTint
import com.mrchess.core.premium.Tier
import java.time.Duration
import java.time.LocalDateTime

private fun reviewsText(t: Tier) = t.dailyReviews?.let { "$it game reviews a day" } ?: "Unlimited game reviews"

/** "in 5 h 12 min": until the daily reviews start again at local midnight. */
internal fun untilReset(now: LocalDateTime = LocalDateTime.now()): String {
    val m = Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay()).toMinutes() + 1
    return if (m >= 60) "in ${m / 60} h ${m % 60} min" else "in $m min"
}

/** "2 / 3 free reviews left today". */
@Composable
internal fun QuotaBadge(q: QuotaStatus, modifier: Modifier = Modifier) {
    val out = q.left == 0
    val color = if (out) MrTokens.SemanticWarning else MrTokens.AccentPrimaryLight
    Surface(color = MrTokens.tonal(color), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(color), modifier = modifier) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(if (out) Icons.Filled.Lock else Icons.Filled.QueryStats, null, Modifier.size(14.dp), tint = color)
            Spacer(Modifier.width(6.dp))
            Text(q.label + if (out) " · resets ${untilReset()}" else "", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = color, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** In place of the live accuracy once today's reviews are used up; play goes on as before. */
@Composable
internal fun LockedPill(onUpgrade: () -> Unit) {
    Surface(onClick = onUpgrade, color = MrTokens.tonal(MrTokens.AccentPrimary), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(MrTokens.AccentPrimary)) {
        Row(Modifier.padding(horizontal = 10.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Filled.Lock, null, Modifier.size(12.dp), tint = MrTokens.AccentPrimaryLight)
            Text("  Insights locked", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MrTokens.AccentPrimaryLight, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
internal fun LockedCard(text: String, onUpgrade: () -> Unit, modifier: Modifier = Modifier) {
    Surface(color = Color.Transparent, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, AccentBrush), modifier = modifier.fillMaxWidth()) {
        Column(Modifier.background(accentTint(0.26f, MrTokens.BgSurface)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Filled.Lock, null, tint = MrTokens.AccentPrimaryLight)
                Text("  Today's reviews are used up", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            }
            Text("$text They open again at midnight, ${untilReset()}.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary)
            GradientButton(onUpgrade, Modifier.fillMaxWidth()) { ButtonLabel("Upgrade to Premium") }
            UnlockCodeEntry()
        }
    }
}

/**
 * The plans. Prices are Google Play's own text; only where Play has none to give are the planned rupee
 * prices shown, marked as a preview, and then nothing can be bought.
 */
@Composable
internal fun PremiumPlans(tier: Tier, shop: ShopState, quota: QuotaStatus, restoring: Boolean, onBuy: (Tier) -> Unit, onRestore: () -> Unit, onManage: () -> Unit) {
    var picked by remember(tier) { mutableStateOf(if (tier.paid && tier != Tier.LIFETIME) Tier.entries[tier.ordinal + 1] else Tier.ANNUAL) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        MrLogo(48.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text("Mr. Chess Premium", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
            Text(if (tier.paid) "Your plan: ${tier.label}. Thank you!" else "All lessons, more game reviews, no ads", style = MaterialTheme.typography.bodyMedium, color = MrTokens.TextSecondary)
        }
    }
    QuotaBadge(quota)
    UnlockCodeEntry()
    if (!tier.paid) Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Benefit("Live insights, Game Summary and Game Review for more games")
        Benefit("Review games imported from Chess.com and Lichess")
        Benefit("Move badges after every move in Two Player")
        Benefit("Every Learn section: Fundamentals, Openings and Endgames")
        Benefit("No ads anywhere")
        Text("Free: ${reviewsText(Tier.FREE)}, with ads. Playing, puzzles and section 1 of each Learn track stay free without limit.", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextMuted)
    }
    val fromPlay = shop.prices.isNotEmpty()
    for (p in Tier.PLANS) PlanCard(p, shop.prices[p], preview = !fromPlay, current = p == tier, selected = p == picked) { picked = p }
    val price = shop.prices[picked]
    when {
        tier == Tier.LIFETIME -> Unit
        price != null -> GradientButton({ onBuy(picked) }, Modifier.fillMaxWidth(), enabled = picked != tier, loading = shop.busy) {
            ButtonLabel(if (picked == tier) "Your current plan" else "Get ${picked.label} · $price")
        }
        else -> GradientButton({}, Modifier.fillMaxWidth(), enabled = false) { ButtonLabel(if (shop.loading) "Asking Google Play…" else "Not available right now") }
    }
    if (!fromPlay && !shop.loading) Text(
        "${shop.problem ?: ""} The prices above are a preview; Google Play shows the final price before you pay.".trim(),
        style = MaterialTheme.typography.bodySmall, color = MrTokens.SemanticWarning,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        SecondaryButton(onRestore, Modifier.weight(1f), enabled = !restoring) { ButtonLabel(if (restoring) "Restoring…" else "Restore Purchases") }
        if (tier.subscription) SecondaryButton(onManage, Modifier.weight(1f)) { ButtonLabel("Manage plan") }
    }
    Text(
        "Payment is charged to your Google Play account. Monthly, Quarterly, Half-Yearly and Annual plans renew automatically at the price shown until you cancel in Google Play → " +
            "Payments & subscriptions, at least 24 hours before the period ends. Lifetime is a single payment; if you have a running subscription, cancel it there yourself.",
        style = MaterialTheme.typography.bodySmall, color = MrTokens.TextMuted,
    )
}

@Composable
private fun Benefit(text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(Icons.Filled.Check, null, Modifier.size(18.dp), tint = MrTokens.SemanticEmerald)
    Spacer(Modifier.width(8.dp))
    Text(text, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun PlanCard(p: Tier, price: String?, preview: Boolean, current: Boolean, selected: Boolean, onPick: () -> Unit) {
    val best = p == Tier.ANNUAL
    Surface(
        selected = selected, onClick = onPick, shape = RoundedCornerShape(16.dp), color = Color.Transparent,
        border = if (selected) BorderStroke(2.dp, AccentBrush) else MrTokens.CardBorder,
    ) {
        Row(
            Modifier.fillMaxWidth().background(if (selected || best) accentTint(if (selected) 0.32f else 0.18f, MrTokens.BgSurface) else MrTokens.CardGradient)
                .heightIn(min = 72.dp).padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            RadioButton(selected, onClick = null, Modifier.padding(10.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(p.label, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1)
                    if (current) Tag("Your plan", MrTokens.SemanticEmerald) else if (best) Box(Modifier.background(AccentBrush, RoundedCornerShape(50)).padding(horizontal = 8.dp, vertical = 2.dp)) {
                        Text("Best value", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MrTokens.OnGradient, maxLines = 1)
                    }
                }
                Feature(Icons.Filled.QueryStats, reviewsText(p))
                Feature(Icons.Filled.Block, "Ad-free")
            }
            Spacer(Modifier.width(8.dp))
            Column(horizontalAlignment = Alignment.End) {
                Text(price ?: if (preview) "₹${p.previewInr}" else "–", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, color = if (price != null) MrTokens.TextPrimary else MrTokens.TextMuted)
                Text(if (p.subscription) "every ${p.period.removePrefix("1 ")}" else "once", style = MaterialTheme.typography.labelSmall, color = MrTokens.TextSecondary, maxLines = 1)
                if (price == null && preview) Text("preview", style = MaterialTheme.typography.labelSmall, color = MrTokens.SemanticWarning, maxLines = 1)
            }
        }
    }
}

@Composable
private fun Feature(icon: ImageVector, text: String) = Row(verticalAlignment = Alignment.CenterVertically) {
    Icon(icon, null, Modifier.size(13.dp), tint = MrTokens.AccentPrimaryLight)
    Text("  $text", style = MaterialTheme.typography.bodySmall, color = MrTokens.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun Tag(text: String, color: Color) = Surface(color = MrTokens.tonal(color), shape = RoundedCornerShape(50), border = MrTokens.tonalBorder(color)) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 2.dp), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false)
}
