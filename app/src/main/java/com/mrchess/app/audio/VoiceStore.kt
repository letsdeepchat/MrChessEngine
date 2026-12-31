package com.mrchess.app.audio

import android.content.Context
import android.util.Log
import com.mrchess.app.BuildConfig
import com.mrchess.app.data.Connectivity
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest

/** Where one voice of the catalogue stands on this phone. */
sealed interface VoiceStatus {
    data object Available : VoiceStatus
    /** [done] of [total] bytes; once everything has arrived the model is unpacked and checked. */
    data class Downloading(val done: Long, val total: Long) : VoiceStatus { val unpacking get() = done >= total }
    data class Failed(val why: String) : VoiceStatus
    data object Installed : VoiceStatus
}

/** The model the voice program should load. */
data class InstalledVoice(val voice: CoachVoice, val model: File)

/**
 * The coach voices on this phone. A voice is downloaded only when the player asks for it, checked against
 * its known SHA-256 and then works without the internet for good. Until one is there, and whenever none is
 * chosen, the coach speaks with the phone's own text-to-speech.
 */
class VoiceStore(
    private val context: Context, private val scope: CoroutineScope, val voices: List<CoachVoice> = VoiceCatalog.all,
    private val online: () -> Boolean = { Connectivity.isOnline(context) },
) {
    private val prefs = context.getSharedPreferences("mrchess_voice", Context.MODE_PRIVATE)
    private val dir = File(context.noBackupFilesDir, "voices")
    private fun model(v: CoachVoice) = File(dir, "${v.id}.onnx")
    private val jobs = HashMap<String, Job>()

    init { adoptBundledVoice() }

    private val _status = MutableStateFlow(voices.associate { it.id to if (model(it).exists()) VoiceStatus.Installed else VoiceStatus.Available })
    val status: StateFlow<Map<String, VoiceStatus>> = _status

    private val _selected = MutableStateFlow(prefs.getString(KEY, null)?.takeIf { id -> voices.any { it.id == id && model(it).exists() } })
    /** Id of the chosen voice; null = the phone's own voice. */
    val selected: StateFlow<String?> = _selected

    val current: InstalledVoice? get() = voices.firstOrNull { it.id == _selected.value }?.let { v -> model(v).takeIf { it.exists() }?.let { InstalledVoice(v, it) } }

    fun select(id: String?) {
        if (id != null && _status.value[id] != VoiceStatus.Installed) return
        prefs.edit().putString(KEY, id).apply()
        _selected.value = id
    }

    /** Fetches [v] and then uses it. A second call while it runs changes nothing; after a failure it is the retry. */
    @Synchronized fun download(v: CoachVoice) {
        if (jobs[v.id]?.isActive == true || _status.value[v.id] == VoiceStatus.Installed) return
        if (!online()) { set(v, VoiceStatus.Failed("You're offline. Connect to the internet to download this voice.")); return }
        set(v, VoiceStatus.Downloading(0, v.archiveBytes))
        val before = jobs[v.id]
        jobs[v.id] = scope.launch(Dispatchers.IO) {
            before?.join() // a cancelled download first clears up after itself
            set(v, VoiceStatus.Downloading(0, v.archiveBytes))
            val part = File(dir, "${v.id}.part")
            try {
                dir.mkdirs()
                if (dir.usableSpace < v.archiveBytes * 2) throw VoiceProblem("Not enough free space. The voice needs about ${v.archiveBytes * 2 / 1_000_000} MB while it is installed.")
                fetch(v, part)
                ensureActive()
                if (!part.renameTo(model(v))) throw IOException("rename failed")
                set(v, VoiceStatus.Installed)
                select(v.id)
            } catch (e: CancellationException) {
                set(v, VoiceStatus.Available)
                throw e
            } catch (e: Exception) {
                // Cancelling closes the connection, which reads as an I/O error here.
                if (coroutineContext[Job]?.isActive != true) { set(v, VoiceStatus.Available); return@launch }
                Log.w("MrChessVoice", "download of ${v.id} failed", e)
                set(v, VoiceStatus.Failed((e as? VoiceProblem)?.message ?: "The download stopped. Check your connection and try again."))
            } finally {
                part.delete()
            }
        }
    }

    fun cancel(v: CoachVoice) { jobs[v.id]?.cancel() }

    fun delete(v: CoachVoice) {
        if (_selected.value == v.id) select(null)
        model(v).delete()
        set(v, VoiceStatus.Available)
    }

    private fun set(v: CoachVoice, s: VoiceStatus) = _status.update { it + (v.id to s) }

    /** Unpacks the one file that is needed while the archive comes in, so nothing is stored twice. */
    private suspend fun fetch(v: CoachVoice, to: File) = kotlinx.coroutines.coroutineScope {
        val conn = URL(v.url).openConnection()
        conn.connectTimeout = 20_000
        conn.readTimeout = 30_000
        conn.setRequestProperty("User-Agent", "MrChess (Android)")
        val closer = launch(Dispatchers.IO) { try { awaitCancellation() } finally { (conn as? HttpURLConnection)?.disconnect() } }
        try {
            if (conn is HttpURLConnection && conn.responseCode != 200) throw VoiceProblem("The download server answered ${conn.responseCode}. Try again later.")
            val total = conn.contentLengthLong.takeIf { it > 0 } ?: v.archiveBytes
            val sha = MessageDigest.getInstance("SHA-256")
            var shown = 0L
            val counted = Counted(conn.getInputStream()) { n ->
                ensureActive()
                if (n - shown >= total / 200 || n >= total) { shown = n; set(v, VoiceStatus.Downloading(n.coerceAtMost(total), total)) }
            }
            counted.buffered(1 shl 16).use { raw ->
                val tar = BZip2CompressorInputStream(raw).buffered(1 shl 16)
                val size = seekInTar(tar) { it.endsWith(".onnx") }
                to.outputStream().use { out ->
                    val from = DigestInputStream(tar, sha)
                    val buf = ByteArray(1 shl 16)
                    var left = size
                    while (left > 0) {
                        ensureActive()
                        val n = from.read(buf, 0, minOf(left, buf.size.toLong()).toInt())
                        if (n < 0) throw IOException("The archive ended early")
                        out.write(buf, 0, n); left -= n
                    }
                }
            }
            if (sha.digest().joinToString("") { "%02x".format(it) } != v.sha256) throw VoiceProblem("The download arrived damaged. Try again.")
        } finally { closer.cancel() }
    }

    /** Up to 1.20 the voice "Kristin" came inside the app: phones that have it keep it, chosen, without a download. */
    private fun adoptBundledVoice() {
        val old = context.noBackupFilesDir.listFiles { f -> f.name.matches(Regex("voice-(\\d+|part)")) }.orEmpty()
        val v = voices.firstOrNull { it.id == VoiceCatalog.KRISTIN }
        old.forEach { d ->
            val onnx = File(d, "voice.onnx")
            if (v != null && d.name != "voice-part" && onnx.exists() && !model(v).exists() && (dir.mkdirs() || dir.exists()) && onnx.renameTo(model(v))) prefs.edit().putString(KEY, v.id).apply()
            d.deleteRecursively()
        }
        dir.listFiles { f -> f.name.endsWith(".part") }?.forEach { it.delete() }
    }

    /** Pronunciation data that every voice needs, copied out of the app once per version: another program can't read inside the APK. */
    @Synchronized fun sharedData(): File {
        val to = File(context.noBackupFilesDir, "voice-data-${BuildConfig.VERSION_CODE}")
        if (to.exists()) return to
        context.noBackupFilesDir.listFiles { f -> f.name.startsWith("voice-data-") }?.forEach { it.deleteRecursively() }
        val part = File(context.noBackupFilesDir, "voice-data-part")
        copyAsset("voice", part)
        if (!part.renameTo(to)) throw IOException("The voice data could not be unpacked")
        return to
    }

    private fun copyAsset(path: String, to: File) {
        val children = context.assets.list(path).orEmpty()
        if (children.isEmpty()) { to.parentFile?.mkdirs(); context.assets.open(path).use { i -> to.outputStream().use(i::copyTo) } }
        else children.forEach { copyAsset("$path/$it", File(to, it)) }
    }

    private class VoiceProblem(message: String) : IOException(message)

    private class Counted(private val from: InputStream, private val onRead: (Long) -> Unit) : InputStream() {
        private var n = 0L
        override fun read(): Int = from.read().also { if (it >= 0) onRead(++n) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = from.read(b, off, len).also { if (it > 0) { n += it; onRead(n) } }
        override fun close() = from.close()
    }

    internal companion object {
        private const val KEY = "coach_voice"

        /** Leaves [tar] at the first byte of the first file whose name fits, and returns its size. */
        fun seekInTar(tar: InputStream, fits: (String) -> Boolean): Long {
            val head = ByteArray(512)
            fun full(): Boolean { var at = 0; while (at < 512) { val n = tar.read(head, at, 512 - at); if (n < 0) return false; at += n }; return true }
            while (full() && head[0] != 0.toByte()) {
                val name = String(head, 0, 100).substringBefore('\u0000')
                val size = String(head, 124, 12).trim('\u0000', ' ').toLongOrNull(8) ?: throw IOException("Not a tar archive")
                val file = head[156] == '0'.code.toByte() || head[156] == 0.toByte()
                if (file && fits(name)) return size
                var skip = (size + 511) / 512 * 512
                while (skip > 0) { val n = tar.skip(skip); if (n > 0) skip -= n else { if (tar.read() < 0) throw IOException("The archive ended early"); skip-- } }
            }
            throw IOException("No voice in the archive")
        }
    }
}
