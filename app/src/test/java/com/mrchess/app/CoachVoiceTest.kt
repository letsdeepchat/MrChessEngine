package com.mrchess.app

import android.app.Application
import android.os.Looper
import android.speech.tts.TextToSpeech
import androidx.test.core.app.ApplicationProvider
import com.mrchess.app.audio.AudioSink
import com.mrchess.app.audio.ChessVoiceNarrator
import com.mrchess.app.audio.CoachVoice
import com.mrchess.app.audio.PiperVoice
import com.mrchess.app.audio.VoiceStatus
import com.mrchess.app.audio.VoiceStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowTextToSpeech
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.security.MessageDigest
import kotlin.concurrent.thread
import kotlin.random.Random

/**
 * The coach's voice with the real speech program and a real model (HOST=1 scripts/build_coach_voice_android.sh),
 * the phone's voice when there is none or it dies, and downloading, switching and deleting voices.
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
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val model = File(System.getenv("COACHVOICE_MODEL") ?: "../build/coachvoice/voice/en_US-kristin-medium.onnx")
    private val voices = File(app.noBackupFilesDir, "voices")
    private fun store(vararg v: CoachVoice, online: Boolean = true) = VoiceStore(app, scope, v.toList(), { online })
    /** A phone that has this voice and uses it. */
    private fun installed(id: String = "k", from: File? = null): VoiceStore {
        voices.mkdirs(); File(voices, "$id.onnx").let { f -> if (from == null) f.writeText("model") else if (!f.exists()) from.copyTo(f) }
        return store(voice(id)).also { it.select(id) }
    }
    private fun voice(id: String, url: String = "file:/nowhere", bytes: Long = 100, sha: String = "") = CoachVoice(id, id, true, "US", "", 0.82f, bytes, sha, 0, url)
    private fun narrator(command: File, msPerChunk: Long = 0, store: VoiceStore = if (model.exists()) installed(from = model) else installed()) =
        ChessVoiceNarrator(app, store, PiperVoice(app, store, command) { r -> Recorder(r, msPerChunk).also { sinks += it } })
    @After fun cleanUp() { scope.cancel(); app.noBackupFilesDir.listFiles()!!.forEach { it.deleteRecursively() } }
    private fun script(body: String) = File.createTempFile("voice", ".sh").apply { writeText("#!/bin/bash\n$body\n"); setExecutable(true) }
    /** What the phone's own voice was asked to say. */
    private fun phoneSaid(): List<String> {
        shadowOf(Looper.getMainLooper()).idle()
        val tts = ShadowTextToSpeech.getLastTextToSpeechInstance() ?: return emptyList()
        shadowOf(tts).onInitListener.onInit(TextToSpeech.SUCCESS)
        shadowOf(Looper.getMainLooper()).idle()
        return shadowOf(tts).spokenTextList.toList()
    }

    /** 22 050 Hz used to give an odd buffer, and every downloaded voice fell silent for the phone's own. */
    @Test fun `the loudspeaker buffer holds whole samples`() {
        for (rate in listOf(16_000, 22_050, 24_000, 44_100, 48_000)) for (minimum in listOf(-1, 3_528, 14_112)) {
            val size = com.mrchess.app.audio.speakerBufferBytes(minimum, rate)
            org.junit.Assert.assertEquals("$rate Hz", 0, size % 2)
            org.junit.Assert.assertTrue(size >= minimum && size >= rate / 2 - 1)
        }
    }

    @Test fun theOwnVoiceSpeaksAndStops() {
        assumeTrue(program.canExecute() && model.exists())
        val n = narrator(program)
        n.toggle(listOf("Best move: Knight takes e5.", "It forks the queen and the rook."))
        assertTrue("the button shows Stop at once", n.speaking.value)
        BoardRig.waitUntil { !n.speaking.value }
        val s = sinks.single()
        assertEquals(22_050, s.rate)
        assertTrue("${s.seconds} s", s.seconds in 3f..9f); assertTrue("not silence: ${s.peak}", s.peak > 3_000)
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
        assertTrue("only the new sentence: ${sinks[2].seconds} s", sinks[2].seconds in 0.6f..2.4f)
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
        assertEquals(listOf<Short>(1, 2), sinks.single().samples.take(2))
        assertFalse("over when the phone is done", n.speaking.value)
    }

    @Test fun somethingElseThanTheVoice() {
        assumeTrue(app.assets.list("voice")!!.isNotEmpty())
        val n = narrator(script("echo hello there"))
        n.toggle(listOf("One."))
        BoardRig.waitUntil { ShadowTextToSpeech.getLastTextToSpeechInstance() != null }
        assertEquals(listOf("One."), phoneSaid())
    }

    @Test fun withoutADownloadedVoiceThePhoneSpeaks() {
        val n = narrator(script("exit 1"), store = store(voice("k")))
        n.toggle(listOf("One."))
        assertEquals(listOf("One."), phoneSaid()); assertTrue(sinks.isEmpty())
    }

    // ------------------------------------------------------------------ downloading

    /** An archive like the real ones: folder, a small file, the model, another file. */
    private fun archive(model: ByteArray): File {
        val f = File.createTempFile("voice", ".tar.bz2")
        TarArchiveOutputStream(BZip2CompressorOutputStream(f.outputStream())).use { t ->
            for ((name, data) in listOf("v/README" to ByteArray(700) { 65 }, "v/en.onnx" to model, "v/tokens.txt" to ByteArray(10))) {
                t.putArchiveEntry(TarArchiveEntry(name).also { it.size = data.size.toLong() }); t.write(data); t.closeArchiveEntry()
            }
        }
        return f
    }
    private fun sha(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }
    private fun VoiceStore.settled(id: String): VoiceStatus { BoardRig.waitUntil { status.value[id] !is VoiceStatus.Downloading }; return status.value.getValue(id) }

    @Test fun aVoiceIsDownloadedCheckedChosenAndDeleted() {
        val bytes = Random(1).nextBytes(300_000); val a = archive(bytes)
        val v = voice("a", a.toURI().toString(), a.length(), sha(bytes)); val s = store(v)
        assertEquals(VoiceStatus.Available, s.status.value["a"]); s.select("a"); assertNull("not here yet", s.selected.value)
        s.download(v)
        assertEquals(VoiceStatus.Installed, s.settled("a")); BoardRig.waitUntil { s.selected.value == "a" }
        assertArrayEquals(bytes, s.current!!.model.readBytes())
        assertEquals("nothing else is left on the phone", listOf("a.onnx"), voices.list()!!.toList())
        val again = store(v, online = false)
        assertEquals("kept, also offline", "a", again.selected.value); assertEquals(VoiceStatus.Installed, again.status.value["a"])
        again.select(null); assertNull(again.current); again.select("a")
        again.delete(v)
        assertNull(again.selected.value); assertEquals(VoiceStatus.Available, again.status.value["a"]); assertEquals(0, voices.list()!!.size)
    }

    @Test fun badDownloadsAreRefusedAndCanBeRetried() {
        val bytes = Random(2).nextBytes(50_000); val a = archive(bytes)
        val damaged = voice("a", a.toURI().toString(), a.length(), sha(ByteArray(3)))
        store(damaged).let { s -> s.download(damaged); assertTrue("${s.settled("a")}", (s.settled("a") as VoiceStatus.Failed).why.contains("damaged")); assertNull(s.selected.value); assertEquals(0, voices.list()!!.size) }
        val cut = File.createTempFile("cut", ".tar.bz2").apply { writeBytes(a.readBytes().copyOf(20_000)) }
        val half = voice("a", cut.toURI().toString(), a.length(), sha(bytes)); val s = store(half)
        s.download(half); assertTrue(s.settled("a") is VoiceStatus.Failed)
        cut.writeBytes(a.readBytes()); s.download(half); assertEquals("the retry works", VoiceStatus.Installed, s.settled("a"))
        val off = store(voice("b"), online = false); off.download(off.voices[0]); assertTrue((off.status.value["b"] as VoiceStatus.Failed).why.startsWith("You're offline"))
    }

    @Test fun cancellingLeavesNothingBehind() {
        // A server that sends half a voice and then waits.
        val a = archive(Random(3).nextBytes(400_000)).readBytes()
        ServerSocket(0, 5, InetAddress.getLoopbackAddress()).use { server ->
            thread(isDaemon = true) { runCatching { while (true) { val c = server.accept(); c.getInputStream().read(ByteArray(4096)); c.getOutputStream().run { write("HTTP/1.1 200 OK\r\nContent-Length: ${a.size}\r\n\r\n".toByteArray()); write(a, 0, a.size / 2); flush() } } } }
            val v = voice("a", "http://127.0.0.1:${server.localPort}/v", a.size.toLong(), ""); val s = store(v)
            s.download(v); BoardRig.waitUntil { (s.status.value["a"] as VoiceStatus.Downloading).done > a.size / 4 }
            s.cancel(v)
            assertEquals(VoiceStatus.Available, s.settled("a")); BoardRig.waitUntil { voices.list()!!.isEmpty() }
        }
    }

    @Test fun theVoiceOf120IsKept() {
        File(app.noBackupFilesDir, "voice-30").run { mkdirs(); File(this, "voice.onnx").writeText("kristin"); File(this, "tokens.txt").writeText("x") }
        val s = VoiceStore(app, scope)
        assertEquals("Kristin", s.current?.voice?.name); assertEquals("kristin", s.current!!.model.readText())
        assertFalse(File(app.noBackupFilesDir, "voice-30").exists())
        s.delete(s.current!!.voice); assertNull("deleting it stays deleted", VoiceStore(app, scope).current)
    }

    /** The published files themselves; needs the internet, so only with REAL_DOWNLOAD=1. */
    @Test fun thePublishedVoices() {
        assumeTrue(System.getenv("REAL_DOWNLOAD") == "1")
        val s = VoiceStore(app, scope, online = { true })
        for (v in s.voices) {
            s.download(v); val end = System.currentTimeMillis() + 240_000
            while (s.status.value[v.id] is VoiceStatus.Downloading && System.currentTimeMillis() < end) Thread.sleep(100)
            assertEquals(v.name, VoiceStatus.Installed, s.status.value[v.id])
            val n = ChessVoiceNarrator(app, s, PiperVoice(app, s, program) { r -> Recorder(r).also { sinks += it } })
            n.toggle(listOf("Knight takes e5.")); BoardRig.waitUntil { !n.speaking.value }
            assertTrue(v.name, sinks.last().drained && sinks.last().peak > 3_000)
        }
    }
}
