package ar.mimbi.selfie.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.core.net.toUri
import ar.mimbi.selfie.data.ErrorLogger

/**
 * Helper object for decoding bitmaps with downsampling.
 */
object ImageDecoding {

    /**
     * Decodes a bitmap from [pathOrUriStr] downsampled to at least [minW] x [minH].
     */
    fun decodeSampled(
        context: Context,
        pathOrUriStr: String,
        minW: Int,
        minH: Int
    ): Bitmap? {
        return try {
            val uri = pathOrUriStr.toUri()
            val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }

            fun openStream(): java.io.InputStream? = if (uri.scheme == "content" || uri.scheme == "file") {
                context.contentResolver.openInputStream(uri)
            } else {
                try {
                    java.io.FileInputStream(pathOrUriStr)
                } catch (_: Exception) {
                    context.contentResolver.openInputStream(uri)
                }
            }

            openStream()?.use { input ->
                BitmapFactory.decodeStream(input, null, options)
            }
            if (options.outWidth <= 0 || options.outHeight <= 0) return null

            var sample = 1
            val targetMax = maxOf(minW, minH)
            if (targetMax > 0) {
                while (options.outWidth / (sample * 2) >= targetMax && options.outHeight / (sample * 2) >= targetMax) {
                    sample *= 2
                }
            }

            val decodeOptions = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }

            openStream()?.use { input ->
                BitmapFactory.decodeStream(input, null, decodeOptions)
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error in decodeSampled ($pathOrUriStr): ${e.message}")
            null
        }
    }
}
