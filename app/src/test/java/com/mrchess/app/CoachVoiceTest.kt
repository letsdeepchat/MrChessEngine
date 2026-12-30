package com.mrchess.app

import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.audio.AudioSink
import com.mrchess.app.audio.ChessVoiceNarrator
import com.mrchess.app.audio.PiperVoice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.io.File

/**
 * The coach's voice with the real speech program and the packed voice (HOST=1
 * scripts/build_coach_voice_android.sh), and the phone's voice when it is missing or dies.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class CoachVoiceTest {
    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val program = File(System.getenv("COACHVOICE_PATH") ?: "../build/coachvoice/host/coachvoice")

    private class Recorder(val rate: Int, private val msPerChunk: Long = 0) : AudioSink {
        val samples = mutableListOf<Short>()
        @Volatile var drained = false
        @Volatile var closed = false
        override fun write(samples: ShortArray) { check(!closed); synchronized(this) { this.samples += samples.toList() }; Thread.sleep(msPerChunk) }
        override suspend fun drain() { drained = true }
        override fun close() { closed = true }
        val seconds get() = synchronized(this) { samples.size / rate.toFloat() }
        val peak get() = synchronized(this) { samples.maxOfOrNull { kotlin.math.abs(it.toInt()) } ?: 0 }
    }
    private val sinks = java.util.concurrent.CopyOnWriteArrayList<Recorder>()
    private fun narrator(command: File, msPerChunk: Long = 0) = ChessVoiceNarrator(app, PiperVoice(app, command) { r -> Recorder(r, msPerChunk).also { sinks += it } })
    private fun script(body: String) = File.createTempFile("voice", ".sh").apply { writeText("#!/bin/bash\n$body\n"); setExecutable(true) }
    /** What the phone's own voice was asked to say. */
    private fun phoneSaid(): List<String> {
        shadowOf(Looper.getMainLooper()).idle()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance() ?: return emptyList()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(tts).spokenTextList.toList()
    }

    @Test fun theOwnVoiceSpeaksAndStops() {
        assumeTrue(program.canExecute())
        val n = narrator(program)
        n.toggle(listOf("Best move: Knight takes e5.", "It forks the queen and the rook."))
        assertTrue("the button shows Stop at once", n.speaking.value)
        BoardRig.waitUntil { !n.speaking.value }
        val s = sinks.single()
        assertEquals(22_050, s.rate)
        assertTrue("${s.seconds} s", s.seconds in 2.5f..9f); assertTrue("not silence: ${s.peak}", s.peak > 3_000)
        assertTrue("heard to the end", s.drained && s.closed)

        // Stop in the middle: silent at once, and the next readout starts clean.
        val slow = narrator(program, msPerChunk = 60)
        slow.toggle(List(6) { "This is a long sentence about a rook on the seventh rank." })
        BoardRig.waitUntil { sinks.size == 2 && sinks[1].samples.isNotEmpty() }
        slow.toggle(listOf("ignored"))
        assertFalse(slow.speaking.value)
        BoardRig.waitUntil { sinks[1].closed }
        assertFalse(sinks[1].drained)
        slow.toggle(listOf("Checkmate."))
        BoardRig.waitUntil { !slow.speaking.value }
        assertTrue("only the new sentence: ${sinks[2].seconds} s", sinks[2].seconds in 0.4f..2f)
        assertEquals("the phone's voice was never asked", null, ShadowTextToSpeech.getLastTextToSpeechInstance())
    }

    @Test fun withoutTheProgramThePhoneSpeaks() {
        val n = narrator(File("/nowhere"))
        n.prepare(); n.toggle(listOf("One.", "Two."))
        assertEquals(listOf("One.", "Two."), phoneSaid())
        assertTrue(sinks.isEmpty())
    }

    @Test fun whenItDiesThePhoneGoesOnFromThatSentence() {
        assumeTrue(app.assets.list("voice")!!.isNotEmpty())
        // Header, one sentence of two samples, then the program dies.
        val n = narrator(script("printf 'MRV1\\x22\\x56\\x00\\x00'; read a; printf '\\x02\\x00\\x00\\x00\\x01\\x00\\x02\\x00\\x00\\x00\\x00\\x00'; read b; exit 1"))
        n.toggle(listOf("One.", "Two.", "Three."))
        BoardRig.waitUntil { ShadowTextToSpeech.getLastTextToSpeechInstance() != null }
        assertEquals(listOf("Two.", "Three."), phoneSaid())
        assertEquals(2, sinks.single().samples.size)
        assertFalse("over when the phone is done", n.speaking.value)
    }

    @Test fun somethingElseThanTheVoice() {
        assumeTrue(app.assets.list("voice")!!.isNotEmpty())
        val n = narrator(script("echo hello there"))
        n.toggle(listOf("One."))
        BoardRig.waitUntil { ShadowTextToSpeech.getLastTextToSpeechInstance() != null }
        assertEquals(listOf("One."), phoneSaid())
    }
}
