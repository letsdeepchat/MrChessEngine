package com.mrchess.core.profile

import java.time.LocalDate
import java.time.format.DateTimeParseException
import java.time.temporal.ChronoUnit
import java.util.Locale

/**
 * Editable profile fields (besides the unique @username, which lives in settings and in the
 * public usernames/{name} entry). Synced inside the social document; the whole group is
 * last-write-wins by [updatedAt], so an edit on one phone never mixes with an older one.
 */
data class ProfileDetails(
    /** Friendly name shown beside the @username; blank = use the account name. */
    val displayName: String = "",
    val bio: String = "",
    /** ISO 3166 alpha-2 code ("IN", "US") or a free-text region for older entries; blank = not set. */
    val country: String = "",
    /** ISO date "yyyy-MM-dd"; blank = not set. Never shown publicly, only the age (when [showAge]). */
    val birthDate: String = "",
    val showAge: Boolean = false,
    /** "" = default (account photo, else initials), [Avatars.INITIALS], "preset:<id>" or [Avatars.PHOTO]. */
    val avatar: String = "",
    val updatedAt: Long = 0,
) {
    val birth: LocalDate? get() = Age.parse(birthDate)
    fun age(today: LocalDate): Int? = birth?.let { Age.of(it, today) }

    companion object {
        const val BIO_MAX = 160
        const val NAME_MAX = 40
    }
}

/** Date of birth rules and age arithmetic. */
object Age {
    const val MIN_AGE = 4
    const val MAX_AGE = 120

    fun parse(s: String?): LocalDate? = s?.takeIf { it.isNotBlank() }?.let {
        try { LocalDate.parse(it) } catch (_: DateTimeParseException) { null }
    }

    /** Whole years from [birth] to [today]: one less until this year's birthday has passed (29 Feb counts from 1 Mar). */
    fun of(birth: LocalDate, today: LocalDate): Int = ChronoUnit.YEARS.between(birth, today).toInt()

    /** Null when [birth] is acceptable, else the message to show under the field. */
    fun validate(birth: LocalDate, today: LocalDate): String? = when {
        birth.isAfter(today) -> "The date of birth can't be in the future."
        of(birth, today) < MIN_AGE -> "Please check the year: that's younger than $MIN_AGE."
        of(birth, today) > MAX_AGE -> "Please check the year: that's older than $MAX_AGE."
        else -> null
    }
}

/** Countries for the region picker, with flag emoji from the ISO code. */
object Countries {
    data class Country(val code: String, val name: String) {
        val flag: String get() = flag(code)
        val label: String get() = "$flag $name"
    }

    /** Regional-indicator flag for a two-letter code ("IN" → 🇮🇳); "" for anything else. */
    fun flag(code: String): String {
        val c = code.trim().uppercase(Locale.ROOT)
        if (c.length != 2 || !c.all { it in 'A'..'Z' }) return ""
        return String(Character.toChars(0x1F1E6 + (c[0] - 'A'))) + String(Character.toChars(0x1F1E6 + (c[1] - 'A')))
    }

    /** Every ISO country, sorted by its name in [locale]. */
    fun all(locale: Locale = Locale.getDefault()): List<Country> =
        Locale.getISOCountries().map { Country(it, Locale("", it).getDisplayCountry(locale).ifBlank { it }) }.sortedBy { it.name }

    /** "🇮🇳 India" for a code, or the stored free text unchanged. */
    fun label(stored: String, locale: Locale = Locale.getDefault()): String {
        if (stored.isBlank()) return ""
        val c = stored.trim().uppercase(Locale.ROOT)
        return if (c.length == 2 && c in Locale.getISOCountries()) "${flag(c)} ${Locale("", c).getDisplayCountry(locale)}" else stored
    }
}

/** Avatar choices that don't need a photo. */
object Avatars {
    const val INITIALS = "initials"
    const val PHOTO = "photo"
    private const val PRESET = "preset:"

    data class Preset(val id: String, val symbol: String, val color: Long)

    val presets: List<Preset> = listOf(
        // Warm avatar colours (ids are persisted and unchanged).
        Preset("king", "♚", 0xFF3ECF72), Preset("queen", "♛", 0xFFE06C9F), Preset("rook", "♜", 0xFFFF9248),
        Preset("bishop", "♝", 0xFFFF6E54), Preset("knight", "♞", 0xFFC98A4B), Preset("pawn", "♟", 0xFFF05454),
        Preset("king-gold", "♔", 0xFFF5A623), Preset("knight-night", "♘", 0xFF4A3426),
    )

    fun presetKey(p: Preset) = PRESET + p.id
    fun preset(avatar: String): Preset? = if (avatar.startsWith(PRESET)) presets.firstOrNull { it.id == avatar.removePrefix(PRESET) } else null
}
