package com.mrchess.core

import com.mrchess.core.learn.ThinkTime
import com.mrchess.core.learn.TimerPreset
import com.mrchess.core.profile.Age
import com.mrchess.core.profile.Avatars
import com.mrchess.core.profile.Countries
import com.mrchess.core.profile.ProfileDetails
import com.mrchess.core.puzzle.PuzzleHistory
import com.mrchess.core.puzzle.PuzzleSet
import com.mrchess.core.social.SocialState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 1.13: profile details, age rules, country flags, puzzle resume, timer start. */
class Upgrade113Test {
    @Test fun ageCountsWholeYearsAndRejectsBadDates() {
        val today = LocalDate.of(2026, 12, 20)
        assertEquals(26, Age.of(LocalDate.of(2000, 12, 20), today))
        assertEquals(25, Age.of(LocalDate.of(2000, 12, 21), today)) // birthday not reached yet
        assertEquals(1, Age.of(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 3, 1)))
        assertEquals(0, Age.of(LocalDate.of(2024, 2, 29), LocalDate.of(2025, 2, 28)))
        assertNotNull(Age.validate(LocalDate.of(2027, 1, 1), today))
        assertNotNull(Age.validate(LocalDate.of(1890, 1, 1), today))
        assertNotNull(Age.validate(LocalDate.of(2025, 1, 1), today))
        assertNull(Age.validate(LocalDate.of(1990, 6, 15), today))
        assertNull(Age.parse("not a date"))
        assertEquals(36, ProfileDetails(birthDate = "1990-06-15").age(today))
    }

    @Test fun countryFlagsAndLabels() {
        assertEquals("🇮🇳", Countries.flag("in"))
        assertEquals("", Countries.flag("India"))
        assertTrue(Countries.label("IN").endsWith("India") || Countries.label("IN").isNotBlank())
        assertEquals("Middle-earth", Countries.label("Middle-earth"))
        assertTrue(Countries.all().size > 200)
    }

    @Test fun profileDetailsSyncAsOneNewestEdit() {
        val old = SocialState(details = ProfileDetails(displayName = "Old", bio = "hi", country = "IN", updatedAt = 10), updatedAt = 10)
        val new = SocialState(details = ProfileDetails(displayName = "New", birthDate = "1990-01-01", showAge = true, avatar = "preset:knight", updatedAt = 20), updatedAt = 5)
        val m = SocialState.merge(old, new)
        assertEquals("New", m.details.displayName)
        assertEquals("", m.details.bio) // the newer edit cleared it: no mixing of fields
        assertEquals(m.details, SocialState.fromMap(m.toMap()).details)
        // 1.12 documents (no edit time) still merge field by field.
        val legacy = SocialState.merge(SocialState(details = ProfileDetails(bio = "a"), updatedAt = 1), SocialState(details = ProfileDetails(country = "US"), updatedAt = 2))
        assertEquals("a", legacy.details.bio)
        assertEquals("US", legacy.details.country)
        assertEquals("knight", Avatars.preset(m.details.avatar)!!.id)
    }

    @Test fun queuedPuzzleSyncsAndClearsWhenPlayed() {
        val (a, b) = PuzzleSet.all.take(2)
        val phone = PuzzleHistory().queue(a.id, 100)
        val tablet = PuzzleHistory().queue(b.id, 200)
        assertEquals(b.id, PuzzleHistory.merge(phone, tablet).queued)
        assertEquals(b.id, PuzzleHistory.fromMap(tablet.copy(attempts = 1).toMap())!!.queued)
        assertNull(tablet.record(b, true, now = 300).queued)
        // A solved puzzle is never queued after a merge.
        assertNull(PuzzleHistory.merge(tablet, PuzzleHistory().record(b, true, now = 50)).queued)
    }

    @Test fun moveTimerStartsAtMoveSix() {
        assertEquals(5, ThinkTime.BOOK_MOVES)
        for (p in TimerPreset.entries) for (n in 1..5) assertNull(p.secondsFor(n))
        assertEquals(3, TimerPreset.BLITZ.secondsFor(6))
        assertEquals(5, TimerPreset.STANDARD.secondsFor(6))
        assertEquals(10, TimerPreset.DEEP.secondsFor(6))
    }
}
