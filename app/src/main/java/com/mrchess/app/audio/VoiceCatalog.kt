package com.mrchess.app.audio

import androidx.annotation.RawRes
import com.mrchess.app.R

/**
 * A coach voice that can be downloaded: a Piper voice, trained on public-domain LibriVox recordings and
 * packed by the sherpa-onnx project, whose GitHub release serves it. [sha256] is that of the model inside
 * the archive; nothing else is ever installed. [speed] brings all of them to the same unhurried pace.
 */
data class CoachVoice(
    val id: String, val name: String, val male: Boolean, val accent: String, val character: String,
    val speed: Float, val archiveBytes: Long, val sha256: String, @RawRes val preview: Int, val url: String = "$RELEASE$id.tar.bz2",
) {
    private companion object { const val RELEASE = "https://github.com/k2-fsa/sherpa-onnx/releases/download/tts-models/vits-piper-" }
}

object VoiceCatalog {
    val all = listOf(
        CoachVoice("en_US-john-medium-int8", "John", true, "US English", "Calm and natural", 0.82f, 20_800_096, "0a3b71e7913c62151336f5d6a290c2e0b7ad3a1ea1df6b7c90fab686f00550f2", R.raw.voice_john),
        CoachVoice("en_US-norman-medium-int8", "Norman", true, "US English", "Low and measured", 0.72f, 20_987_233, "83e3d04d5771744078e89534f94c59dc10eab7883e928d637e0342d126c806f4", R.raw.voice_norman),
        CoachVoice(KRISTIN, "Kristin", false, "US English", "Clear and warm", 0.82f, 20_882_061, "1ad109f578f24dc0008bcf5d2f6e2812ebde2572cf3aa6ce36569a074ee2258a", R.raw.voice_kristin),
        CoachVoice("en_GB-cori-medium-int8", "Cori", false, "British English", "Bright and friendly", 0.80f, 20_768_736, "2e390818b07a426469f204a2e9c865d9c3f612af58f32839f646bc1010078574", R.raw.voice_cori),
    )
    /** The voice that was part of the app in 1.20. */
    internal const val KRISTIN = "en_US-kristin-medium-int8"

    fun byId(id: String?) = all.firstOrNull { it.id == id }
}
