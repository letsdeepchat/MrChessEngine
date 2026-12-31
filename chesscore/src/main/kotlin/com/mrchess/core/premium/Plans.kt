package com.mrchess.core.premium

/**
 * What a player has: the free tier or one of the five plans sold on Google Play.
 *
 * Every plan is its own Play product, because a purchase only reports its product id (never the base
 * plan), and the daily limit depends on the plan.
 */
enum class Tier(
    val id: String, val label: String, val period: String,
    /** Google Play product id; null for the free tier. */
    val productId: String?,
    /** Subscription (one auto-renewing base plan) or a one-time purchase. */
    val subscription: Boolean,
    /** Shown only where Play can't be reached, and always marked as a preview. Real prices come from Play. */
    val previewInr: Int,
) {
    FREE("free", "Free", "", null, false, 0),
    MONTHLY("monthly", "Monthly", "1 month", "mrchess_monthly", true, 49),
    QUARTERLY("quarterly", "Quarterly", "3 months", "mrchess_quarterly", true, 99),
    HALF_YEARLY("half_yearly", "Half-Yearly", "6 months", "mrchess_half_yearly", true, 199),
    ANNUAL("annual", "Annual", "1 year", "mrchess_annual", true, 399),
    LIFETIME("lifetime", "Lifetime", "One payment, forever", "mrchess_lifetime", false, 999);

    val paid: Boolean get() = this != FREE
    val adFree: Boolean get() = paid
    /** Games per day with live insights, Game Summary and Game Review; null = unlimited. */
    val dailyReviews: Int? get() = DailyLimits.PER_TIER.getValue(this)

    companion object {
        val PLANS = entries.filter { it.paid }
        fun byId(id: String?) = entries.firstOrNull { it.id == id } ?: FREE
        fun byProduct(productId: String) = entries.firstOrNull { it.productId == productId }
        /** The best of several owned products (a lifetime purchase beats a running subscription). */
        fun best(productIds: Collection<String>): Tier = productIds.mapNotNull(::byProduct).maxOrNull() ?: FREE
    }
}

/** The one place to change a tier's daily review limit; null = unlimited. */
object DailyLimits {
    val PER_TIER: Map<Tier, Int?> = mapOf(
        Tier.FREE to 3,
        Tier.MONTHLY to 5,
        Tier.QUARTERLY to 10,
        Tier.HALF_YEARLY to 15,
        Tier.ANNUAL to 20,
        Tier.LIFETIME to null,
    )
}

/**
 * The games reviewed on one calendar day. A game counts once a day however often and wherever it is
 * opened (live insights, Game Summary, Game Review). The day is the phone's own local date: there is no
 * server clock, so a player who changes the phone's date can reset the count.
 */
data class DailyReviews(val day: String = "", val games: Set<String> = emptySet()) {
    fun on(today: String): DailyReviews = if (day == today) this else DailyReviews(today)
    fun used(today: String): Int = on(today).games.size
    /** Reviews left for [limit]; null = unlimited. */
    fun left(limit: Int?, today: String): Int? = limit?.let { (it - used(today)).coerceAtLeast(0) }
    fun allows(game: String, limit: Int?, today: String): Boolean =
        limit == null || game in on(today).games || used(today) < limit
    /** Counts [game], or null when the limit is reached. */
    fun use(game: String, limit: Int?, today: String): DailyReviews? =
        if (!allows(game, limit, today)) null else on(today).let { it.copy(games = it.games + game) }
}

/**
 * When a full-screen ad may be shown: only at a natural break after a finished game, never soon after
 * the app starts, at least [MIN_GAMES] games and [COOLDOWN_MS] after the previous one.
 */
data class InterstitialPolicy(val startedAt: Long, val gamesSince: Int = 0, val lastShownAt: Long? = null) {
    fun gameFinished() = copy(gamesSince = gamesSince + 1)
    fun shown(now: Long) = copy(gamesSince = 0, lastShownAt = now)
    fun mayShow(now: Long): Boolean =
        gamesSince >= MIN_GAMES && now - startedAt >= COOLDOWN_MS && (lastShownAt == null || now - lastShownAt >= COOLDOWN_MS)

    companion object {
        const val MIN_GAMES = 2
        const val COOLDOWN_MS = 4 * 60_000L
    }
}
