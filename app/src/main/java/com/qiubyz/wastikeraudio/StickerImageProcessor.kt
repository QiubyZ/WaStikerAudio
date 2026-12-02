package com.qiubyz.wastikeraudio

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.RectF
import android.net.Uri
import android.os.Build
import java.io.ByteArrayOutputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Turns any picture into a 512x512 static WebP (<= 100 KB) as required by WhatsApp. */
object StickerImageProcessor {
    private const val SIZE = 512
    private const val MAX_BYTES = 100 * 1024
    private const val MAX_DECODE_SIDE = 2048

    fun toStickerWebp(context: Context, uri: Uri): ByteArray {
        val src = decode(context, uri)

        val canvasBmp = Bitmap.createBitmap(SIZE, SIZE, Bitmap.Config.ARGB_8888)
        val scale = min(SIZE / src.width.toFloat(), SIZE / src.height.toFloat())
        val w = (src.width * scale).roundToInt().coerceAtLeast(1)
        val h = (src.height * scale).roundToInt().coerceAtLeast(1)
        val left = (SIZE - w) / 2f
        val top = (SIZE - h) / 2f
        Canvas(canvasBmp).drawBitmap(
            src,
            null,
            RectF(left, top, left + w, top + h),
            Paint(Paint.FILTER_BITMAP_FLAG),
        )

        val out = ByteArrayOutputStream()
        var quality = 90
        while (quality >= 10) {
            out.reset()
            compressWebp(canvasBmp, quality, out)
            if (out.size() <= MAX_BYTES) return out.toByteArray()
            quality -= 10
        }
        throw IllegalStateException("Gambar terlalu rumit untuk batas 100 KB. Coba gambar yang lebih sederhana.")
    }

    private fun decode(context: Context, uri: Uri): Bitmap {
        val source = ImageDecoder.createSource(context.contentResolver, uri)
        return ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val longest = max(info.size.width, info.size.height)
            if (longest > MAX_DECODE_SIDE) {
                val s = MAX_DECODE_SIDE / longest.toFloat()
                decoder.setTargetSize(
                    (info.size.width * s).roundToInt().coerceAtLeast(1),
                    (info.size.height * s).roundToInt().coerceAtLeast(1),
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun compressWebp(bmp: Bitmap, quality: Int, out: ByteArrayOutputStream) {
        val format = if (Build.VERSION.SDK_INT >= 30) {
            Bitmap.CompressFormat.WEBP_LOSSY
        } else {
            Bitmap.CompressFormat.WEBP
        }
        bmp.compress(format, quality, out)
    }
}
