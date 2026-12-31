package com.mrchess.app.premium

import android.app.Activity
import android.content.SharedPreferences
import com.mrchess.app.BuildConfig
import com.mrchess.core.premium.DailyReviews
import com.mrchess.core.premium.Tier
import com.mrchess.core.premium.UnlockCode
import java.time.LocalDate
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

/** The shop as the Premium screen shows it. */
data class ShopState(
    /** Google Play's own formatted price per plan; a plan without one can't be bought here. */
    val prices: Map<Tier, String> = emptyMap(),
    val loading: Boolean = true,
    /** Why nothing can be bought right now. */
    val problem: String? = null,
    val busy: Boolean = false,
)

/** What the player owns, and the way to buy or restore it. The rest of the app knows nothing about the store behind it. */
interface EntitlementRepository {
    /** The plan in force; the last known one while the store can't be reached. */
    val tier: StateFlow<Tier>
    val shop: StateFlow<ShopState>
    /** Results of purchases, for a dialog. */
    val messages: Flow<String>
    /** Silent re-check with the store: at launch and whenever the app comes back. */
    fun refresh()
    fun buy(activity: Activity, plan: Tier)
    /** Asks the store again and says what was found. */
    suspend fun restore(): String
}

/** Debug builds can pretend to own any plan. Release builds have no such switch: the store decides alone. */
class DebugTier(private val prefs: SharedPreferences) {
    private val _value = MutableStateFlow(if (BuildConfig.DEBUG) prefs.getString(KEY, null)?.let(Tier::byId) else null)
    val value: StateFlow<Tier?> = _value
    fun set(t: Tier?) {
        if (!BuildConfig.DEBUG) return
        prefs.edit().putString(KEY, t?.id).apply()
        _value.value = t
    }
    fun over(real: StateFlow<Tier>, scope: CoroutineScope): StateFlow<Tier> =
        if (!BuildConfig.DEBUG) real else combine(_value, real) { d, r -> d ?: r }.stateIn(scope, SharingStarted.Eagerly, _value.value ?: real.value)

    private companion object { const val KEY = "debug_tier" }
}

/**
 * The test code ([UnlockCode]), kept on this phone. While it is in force the app behaves as with the
 * Lifetime plan, everywhere and at once; nothing is bought and Google Play is not involved.
 */
class CodeUnlock(private val prefs: SharedPreferences) {
    private val _on = MutableStateFlow(prefs.getBoolean(KEY, false))
    val on: StateFlow<Boolean> = _on

    /** False = not a valid code; nothing changes. */
    fun submit(input: String): Boolean = UnlockCode.matches(input).also { if (it) set(true) }
    fun relock() = set(false)

    /** Before 1.21 the code opened Learn only: a phone that had it stays unlocked. */
    fun adopt(old: Boolean) { if (old) set(true) }

    private fun set(v: Boolean) { prefs.edit().putBoolean(KEY, v).commit(); _on.value = v }

    fun over(real: StateFlow<Tier>, scope: CoroutineScope): StateFlow<Tier> =
        combine(_on, real) { c, r -> if (c) Tier.LIFETIME else r }.stateIn(scope, SharingStarted.Eagerly, if (_on.value) Tier.LIFETIME else real.value)

    private companion object { const val KEY = "unlocked_by_code" }
}

/** How many games may still be opened today. [left] null = unlimited. */
data class QuotaStatus(val left: Int?, val limit: Int?) {
    val label: String get() = if (left == null) "Unlimited reviews" else "$left / $limit ${if (limit == Tier.FREE.dailyReviews) "free reviews" else "reviews"} left today"
}

/**
 * The daily review quota ([com.mrchess.core.premium.DailyLimits]): live insights, Game Summary and Game
 * Review share it. A game counts once a day; the count starts again at local midnight.
 */
class ReviewQuota(
    private val prefs: SharedPreferences, val tier: StateFlow<Tier>, scope: CoroutineScope,
    private val today: () -> String = { LocalDate.now().toString() },
) {
    private val reviews = MutableStateFlow(DailyReviews(prefs.getString(KEY_DAY, "").orEmpty(), prefs.getStringSet(KEY_GAMES, emptySet()).orEmpty().toSet()))
    val status: StateFlow<QuotaStatus> = combine(reviews, tier) { r, t -> statusOf(r, t) }.stateIn(scope, SharingStarted.Eagerly, statusOf(reviews.value, tier.value))

    private fun statusOf(r: DailyReviews, t: Tier) = QuotaStatus(r.left(t.dailyReviews, today()), t.dailyReviews)

    fun allows(game: String) = reviews.value.allows(game, tier.value.dailyReviews, today())

    /** Opens [game] for today, or false when today's reviews are used up. */
    @Synchronized fun tryUse(game: String): Boolean {
        val next = reviews.value.use(game, tier.value.dailyReviews, today()) ?: return false
        save(next)
        return true
    }

    /** After midnight the badge must show the new day's count. */
    fun refresh() { if (reviews.value.day != today()) save(reviews.value.on(today())) }

    /** Debug builds: today starts over, to test the limit again. */
    fun resetForTesting() { if (BuildConfig.DEBUG) save(DailyReviews(today())) }

    private fun save(r: DailyReviews) {
        if (r == reviews.value) return
        prefs.edit().putString(KEY_DAY, r.day).putStringSet(KEY_GAMES, r.games).apply()
        reviews.value = r
    }

    private companion object { const val KEY_DAY = "review_day"; const val KEY_GAMES = "review_games" }
}
