package com.mrchess.core

import com.mrchess.core.learn.Curriculum
import com.mrchess.core.learn.LearnAccess
import com.mrchess.core.learn.LearnProgress
import com.mrchess.core.learn.LearnTrack
import com.mrchess.core.premium.UnlockCode
import com.mrchess.core.rules.Side
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LearnAccessTest {
    @Test fun codeIgnoresCaseAndOuterSpaces() {
        for (ok in listOf("developer testing", "DEVELOPER TESTING", " Developer Testing\n")) assertTrue(ok, UnlockCode.matches(ok))
        for (bad in listOf("", " ", "developer", "developer  testing", "developertesting", "developer testing!")) assertFalse(bad, UnlockCode.matches(bad))
    }

    @Test fun continueStaysInsideTheFreeSection() {
        val free = Curriculum.chapters(LearnTrack.FUNDAMENTALS).first()
        var p = LearnProgress()
        for (l in free.lessons) { assertEquals(l, p.nextLesson(LearnTrack.FUNDAMENTALS, LearnAccess::isFree)!!.second); p = p.complete(free.key(l), 5) }
        assertNull(p.nextLesson(LearnTrack.FUNDAMENTALS, LearnAccess::isFree))
        assertTrue(p.nextLesson(LearnTrack.FUNDAMENTALS) != null)
    }

    @Test fun aResetReachesTheOtherPhone() {
        val old = LearnProgress().complete("a/1", 10).lineCompleted("x", Side.WHITE, 0, 11)
        val reset = old.reset(20).complete("a/2", 30)
        val merged = LearnProgress.merge(old, LearnProgress.fromMap(reset.toMap()))
        assertEquals(setOf("a/2"), merged.completed.keys); assertTrue(merged.lines.isEmpty()); assertEquals(20L, merged.resetAt)
        assertEquals("both", setOf("a/1", "b/1"), LearnProgress.merge(old, LearnProgress().complete("b/1", 12)).completed.keys)
    }

}
