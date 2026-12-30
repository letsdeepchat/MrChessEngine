package com.mrchess.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.util.Log
import com.mrchess.app.BuildConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.File
import java.io.IOException
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Where the samples go: the loudspeaker, or a list in tests. */
interface AudioSink {
    /** Takes mono 16-bit samples; may block while the buffer is full. */
    fun write(samples: ShortArray)
    /** Everything was written: returns when the last sample was heard. */
    suspend fun drain()
    /** Silence at once; also the last call of every readout. */
    fun close()
}

/** The voice stopped working; [spoken] of the sentences were read out before that. */
class VoiceFailure(val spoken: Int, cause: Throwable) : IOException(cause.message, cause)

/**
 * The coach's own voice: one Piper voice that comes inside the app, so it needs neither a download nor
 * the internet. It runs as a program of its own (native/coachvoice), like Stockfish, and is asked for one
 * sentence at a time while the one before is playing. Unused, it ends after [IDLE_MS] and frees its memory.
 */
class PiperVoice(
    private val context: Context,
    private val command: File = File(context.applicationInfo.nativeLibraryDir, "libcoachvoice.so"),
    private val newSink: (rate: Int) -> AudioSink = { SpeakerSink(context, it) },
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    /** Held while the program is started or talked to. */
    private val lock = Mutex()
    private var running: Running? = null
    private var idle: Job? = null
    private var failures = 0

    /** False without the program (other processors) or after repeated failures: use the phone's voice. */
    val usable: Boolean get() = failures < MAX_FAILURES && command.exists()

    private class Running(val process: Process, val rate: Int, val from: DataInputStream) {
        fun int(): Int = Integer.reverseBytes(from.readInt())
    }

    /** Starts the voice ahead of the first tap. */
    fun prepare() {
        if (!usable) return
        scope.launch { lock.withLock { runCatching { start() }.onFailure(::failed); endWhenIdle() } }
    }

    /** Reads [sentences] out; returns after the last one was heard. Cancel it to stop. */
    suspend fun speak(sentences: List<String>) {
        var spoken = 0
        var sink: AudioSink? = null
        try {
            coroutineScope {
                val audio = Channel<ShortArray>(Channel.UNLIMITED)
                // Makes the next sentence while this one plays, so there is no gap between them.
                launch(Dispatchers.IO) {
                    try {
                        lock.withLock {
                            idle?.cancel()
                            val r = start()
                            sink = newSink(r.rate)
                            for (s in sentences) { ensureActive(); sentence(r, s) { audio.trySend(it) }; audio.trySend(END) }
                            endWhenIdle()
                        }
                        audio.close()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        // What was made so far is still played; then the phone's voice takes over.
                        audio.close(e)
                    }
                }
                withContext(Dispatchers.IO) {
                    try {
                        for (chunk in audio) { ensureActive(); if (chunk === END) spoken++ else sink!!.write(chunk) }
                        sink?.drain()
                    } catch (e: CancellationException) {
                        sink?.close() // silence now, while the sentence being made is still read to its end
                        throw e
                    }
                }
            }
            failures = 0
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            lock.withLock { failed(e) }
            throw VoiceFailure(spoken, e)
        } finally {
            sink?.close()
        }
    }

    /** One sentence out and all of its audio in. A stop lets it finish, so the next readout starts clean. */
    private suspend fun sentence(r: Running, text: String, onAudio: (ShortArray) -> Unit) = withContext(NonCancellable) {
        watched(r.process, SENTENCE_MS) {
            r.process.outputStream.run { write((clean(text) + "\n").toByteArray()); flush() }
            while (true) {
                val n = r.int()
                if (n == 0) break
                if (n !in 1..MAX_CHUNK) throw IOException("Broken voice stream")
                val bytes = ByteArray(n * 2).also(r.from::readFully)
                onAudio(ShortArray(n).also { ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer().get(it) })
            }
        }
    }

    private suspend fun start(): Running {
        running?.takeIf { it.process.isAlive }?.let { return it }
        val t0 = System.nanoTime()
        val p = ProcessBuilder(command.path, voiceFiles().path).redirectError(File("/dev/null")).start()
        return withContext(NonCancellable) {
            watched(p, START_MS) {
                val from = DataInputStream(p.inputStream.buffered(1 shl 15))
                val magic = ByteArray(4).also(from::readFully)
                if (!magic.contentEquals("MRV1".toByteArray())) throw IOException("Not the voice program")
                Running(p, Integer.reverseBytes(from.readInt()), from)
            }
        }.also { running = it; Log.i(TAG, "voice ready in ${(System.nanoTime() - t0) / 1_000_000} ms") }
    }

    /** Reads can't be interrupted, so a program that hangs is ended, which makes the read fail. */
    private suspend fun <T> watched(p: Process, ms: Long, block: () -> T): T {
        val dog = scope.launch { delay(ms); p.destroyForcibly() }
        try { return block() } finally { dog.cancel() }
    }

    private fun failed(e: Throwable) {
        if (e is CancellationException) return
        failures++
        Log.w(TAG, "voice failed ($failures): ${e::class.simpleName}: ${e.message}", e)
        end()
    }

    private fun end() { running?.process?.destroy(); running = null }

    private fun endWhenIdle() {
        idle?.cancel()
        idle = scope.launch { delay(IDLE_MS); lock.withLock { end() } }
    }

    /** The voice's files, copied out of the app once per version: another program can't read inside the APK. */
    private fun voiceFiles(): File {
        val dir = File(context.noBackupFilesDir, "voice-${BuildConfig.VERSION_CODE}")
        if (dir.exists()) return dir
        context.noBackupFilesDir.listFiles { f -> f.name.startsWith("voice-") }?.forEach { it.deleteRecursively() }
        val part = File(context.noBackupFilesDir, "voice-part")
        copyAsset("voice", part)
        if (!part.renameTo(dir)) throw IOException("The voice could not be unpacked")
        return dir
    }

    private fun copyAsset(path: String, to: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) { to.parentFile?.mkdirs(); context.assets.open(path).use { i -> to.outputStream().use(i::copyTo) } }
        else { children.forEach { copyAsset("$path/$it", File(to, it)) } }
    }

    companion object {
        private const val TAG = "MrChessVoice"
        private const val MAX_FAILURES = 2
        private const val MAX_CHUNK = 1 shl 20
        private const val START_MS = 30_000L
        private const val SENTENCE_MS = 30_000L
        private const val IDLE_MS = 180_000L
        private val END = ShortArray(0)

        /** One line; and the a-file is not read like the article "a". */
        internal fun clean(s: String): String = s.replace(Regex("\\s+"), " ").trim()
            .replace(Regex("\\bfrom ([a-h])\\b(?![1-8])"), "from the $1-file")
            .replace(Regex("(^|[.:,;] )([a-h]) pawn takes"), "$1$2-pawn takes")
    }
}

/** Streams to the media volume and lowers other apps' sound meanwhile. */
private class SpeakerSink(context: Context, private val rate: Int) : AudioSink {
    private val attributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()
    private val manager = context.getSystemService(AudioManager::class.java)
    private val focus = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK).setAudioAttributes(attributes).build()
    private val track = AudioTrack.Builder().setAudioAttributes(attributes)
        .setAudioFormat(AudioFormat.Builder().setSampleRate(rate).setEncoding(AudioFormat.ENCODING_PCM_16BIT).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
        .setBufferSizeInBytes(maxOf(AudioTrack.getMinBufferSize(rate, AudioFormat.CHANNEL_OUT_MONO, AudioFormat.ENCODING_PCM_16BIT), rate / 2))
        .setTransferMode(AudioTrack.MODE_STREAM).build()
    private var written = 0
    private var closed = false

    init { manager.requestAudioFocus(focus); track.play() }

    override fun write(samples: ShortArray) {
        // Short pieces, so a stop is heard at once.
        var at = 0
        while (at < samples.size) {
            val n = track.write(samples, at, minOf(rate / 10, samples.size - at))
            if (n <= 0) throw IOException("AudioTrack error $n")
            at += n; written += n
        }
    }

    override suspend fun drain() {
        // Some phones report position 0 once stopped, so what is left is read before.
        val left = (written - track.playbackHeadPosition).coerceIn(0, rate)
        track.stop() // plays the rest, however short
        delay(left * 1000L / rate + 120)
    }

    override fun close() {
        if (closed) return
        closed = true
        runCatching { track.pause(); track.flush() }
        track.release()
        manager.abandonAudioFocusRequest(focus)
    }
}
