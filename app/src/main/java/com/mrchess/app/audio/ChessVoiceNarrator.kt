package com.mrchess.app.audio

import android.content.Context
import android.media.AudioAttributes
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import com.mrchess.core.explain.Explanation
import com.mrchess.core.review.MoveAnnotation
import com.mrchess.core.rules.Position
import com.mrchess.core.speech.SpeechFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

/**
 * On-demand voice readout of coach explanations: nothing is ever spoken automatically, only when the
 * user taps the speaker button. The voice is the one downloaded and chosen in the voice list ([VoiceStore],
 * [PiperVoice]); without one, or if it fails, the phone's text-to-speech speaks, from the same sentence on.
 */
class ChessVoiceNarrator(context: Context, val voices: VoiceStore, private val voice: PiperVoice = PiperVoice(context, voices)) {
    private val _speaking = MutableStateFlow(false)
    val speaking: StateFlow<Boolean> = _speaking
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    /** Only created when it is needed. */
    private var phone: PhoneVoice? = null
    private val app = context.applicationContext

    /** A speaker button is on screen: the voice gets ready, so the first tap is answered quickly. */
    fun prepare() = voice.prepare()

    /** Speaks the parts in order; a second tap while speaking stops. */
    fun toggle(parts: List<String>) {
        if (_speaking.value) { stop(); return }
        if (parts.isEmpty()) return
        _speaking.value = true
        job = scope.launch {
            val left = if (!voice.usable) parts else try {
                voice.speak(parts)
                emptyList()
            } catch (e: VoiceFailure) {
                parts.drop(e.spoken)
            }
            if (left.isEmpty()) _speaking.value = false else (phone ?: PhoneVoice(app) { _speaking.value = false }.also { phone = it }).speak(left)
        }
    }

    fun stop() {
        job?.cancel()
        phone?.stop()
        _speaking.value = false
    }

    companion object {
        /**
         * Best installed English voice that works offline: highest quality first, then preferred
         * accents (US, India, UK), then names that indicate neural/enhanced voices, then latency.
         */
        fun pickVoice(voices: Collection<Voice>): Voice? = voices
            .filter { v ->
                v.locale.language == "en" && !v.isNetworkConnectionRequired &&
                    TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED !in v.features.orEmpty()
            }
            .filter { it.quality >= Voice.QUALITY_NORMAL }
            .maxByOrNull { v ->
                val accent = when (v.locale.country) { "US" -> 3; "IN" -> 2; "GB" -> 1; else -> 0 }
                val name = v.name.lowercase()
                val neural = listOf("neural", "wavenet", "enhanced", "premium", "natural").any { it in name }
                v.quality * 100 + (if (neural) 50 else 0) + accent * 10 - v.latency
            }

        /** Title, tags, bullet reasons and the expected continuation, in natural English. */
        fun script(e: Explanation, pos: Position): List<String> = buildList {
            val title = SpeechFormatter.san(e.san) ?: e.san
            add("Best move: $title. Evaluation ${SpeechFormatter.eval(e.scoreWhite.display()) ?: e.scoreWhite.display()}.")
            if (e.tags.isNotEmpty()) add(e.tags.joinToString(", ") { it.label } + ".")
            e.reasons.filterNot { it.startsWith("Expected continuation") }.take(3).forEach { add(SpeechFormatter.text(it)) }
            if (e.line.size > 1) add("Expected continuation: " + SpeechFormatter.line(e.line.take(3)) + ".")
            e.alternative?.let { a -> add("Second best: ${SpeechFormatter.san(a.san) ?: a.san}.") }
        }

        fun script(a: MoveAnnotation, playedSan: String): List<String> = buildList {
            add("${SpeechFormatter.san(playedSan) ?: playedSan}. ${a.quality.label}.")
            add(SpeechFormatter.text(a.rationale))
        }
    }
}

/** Android's text-to-speech with the best English voice that works offline. */
private class PhoneVoice(context: Context, private val onEnd: () -> Unit) {
    private var ready = false
    /** Asked for before the engine was ready. */
    private var waiting: List<String>? = null
    private val tts: TextToSpeech

    init {
        tts = TextToSpeech(context, ::onInit)
        tts.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) = Unit
            override fun onDone(id: String?) { if (id == LAST) onEnd() }
            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = onEnd()
        })
    }

    private fun onInit(status: Int) {
        if (status != TextToSpeech.SUCCESS) { waiting = null; onEnd(); return }
        ready = true
        val best = runCatching { ChessVoiceNarrator.pickVoice(tts.voices.orEmpty()) }.getOrNull()
        if (best != null) tts.voice = best
        else {
            val r = tts.setLanguage(Locale.US)
            if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale("en", "IN"))
        }
        tts.setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build())
        // Slower than the default: a calm pace for listening while looking at the board.
        tts.setSpeechRate(0.85f)
        tts.setPitch(1f)
        waiting?.let(::speak)
        waiting = null
    }

    fun speak(parts: List<String>) {
        if (!ready) { waiting = parts; return }
        parts.forEachIndexed { i, p -> tts.speak(p, if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, null, if (i == parts.lastIndex) LAST else "part$i") }
    }

    fun stop() { waiting = null; tts.stop() }

    private companion object { const val LAST = "last" }
}
