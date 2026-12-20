package com.mrchess.app.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.ByteArrayOutputStream

/**
 * Turns a picked photo into a small square profile picture: decoded at a reduced size, centre
 * cropped, scaled to at most [SIZE] px and compressed to WebP (JPEG before Android 9) under
 * [MAX_BYTES]. Runs on one background thread with a timeout; intermediate bitmaps are recycled.
 */
object AvatarImages {
    const val SIZE = 512
    const val MAX_BYTES = 150 * 1024
    private const val TIMEOUT_MS = 15_000L

    @OptIn(ExperimentalCoroutinesApi::class)
    private val worker = Dispatchers.Default.limitedParallelism(1)

    suspend fun prepare(context: Context, uri: Uri): Result<ByteArray> = withContext(worker) {
        runCatching {
            withTimeout(TIMEOUT_MS) {
                val decoded = decode(context, uri) ?: error("That image couldn't be read. Try another photo.")
                val square = cropSquare(decoded)
                if (square !== decoded) decoded.recycle()
                val scaled = if (square.width > SIZE) Bitmap.createScaledBitmap(square, SIZE, SIZE, true) else square
                if (scaled !== square) square.recycle()
                try { compress(scaled) } finally { scaled.recycle() }
            }
        }
    }

    /** Decodes [bytes] for display (small, so on any background thread). */
    fun decode(bytes: ByteArray): Bitmap? = runCatching { BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }.getOrNull()

    private fun decode(context: Context, uri: Uri): Bitmap? {
        if (Build.VERSION.SDK_INT >= 28) {
            // ImageDecoder applies the EXIF rotation and lets us decode at a reduced size.
            val src = ImageDecoder.createSource(context.contentResolver, uri)
            return ImageDecoder.decodeBitmap(src) { d, info, _ ->
                val short = minOf(info.size.width, info.size.height)
                var sample = 1
                while (short / (sample * 2) >= SIZE) sample *= 2
                d.setTargetSampleSize(sample)
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            }
        }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        val short = minOf(bounds.outWidth, bounds.outHeight).takeIf { it > 0 } ?: return null
        var sample = 1
        while (short / (sample * 2) >= SIZE) sample *= 2
        val opts = BitmapFactory.Options().apply { inSampleSize = sample }
        return context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
    }

    private fun cropSquare(b: Bitmap): Bitmap {
        val side = minOf(b.width, b.height)
        if (b.width == b.height) return b
        return Bitmap.createBitmap(b, (b.width - side) / 2, (b.height - side) / 2, side, side)
    }

    private fun compress(b: Bitmap): ByteArray {
        @Suppress("DEPRECATION")
        val format = when {
            Build.VERSION.SDK_INT >= 30 -> Bitmap.CompressFormat.WEBP_LOSSY
            Build.VERSION.SDK_INT >= 28 -> Bitmap.CompressFormat.WEBP
            else -> Bitmap.CompressFormat.JPEG
        }
        var quality = 85
        while (true) {
            val out = ByteArrayOutputStream()
            b.compress(format, quality, out)
            if (out.size() <= MAX_BYTES || quality <= 35) return out.toByteArray()
            quality -= 10
        }
    }
}
