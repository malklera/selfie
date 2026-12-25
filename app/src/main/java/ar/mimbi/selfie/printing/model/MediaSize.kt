package ar.mimbi.selfie.printing.model

import android.content.Context
import android.print.PrintAttributes
import androidx.annotation.StringRes
import ar.mimbi.selfie.R

enum class MediaSize(
    val widthCm: Float,
    val heightCm: Float,
    val defaultLabel: String,
    @param:StringRes val labelRes: Int? = null
) {
    ISO_A4(21.0f, 29.7f, "A4"),
    ISO_A3(29.7f, 42.0f, "A3"),
    ISO_A5(14.8f, 21.0f, "A5"),
    NA_LETTER(21.59f, 27.94f, "Carta", R.string.media_size_letter);

    fun getLabel(context: Context): String = labelRes?.let { context.getString(it) } ?: defaultLabel

    val label: String
        get() = defaultLabel

    fun toAndroidMediaSize(isLandscape: Boolean): PrintAttributes.MediaSize {
        val base = when (this) {
            ISO_A4 -> PrintAttributes.MediaSize.ISO_A4
            ISO_A3 -> PrintAttributes.MediaSize.ISO_A3
            ISO_A5 -> PrintAttributes.MediaSize.ISO_A5
            NA_LETTER -> PrintAttributes.MediaSize.NA_LETTER
        }
        return if (isLandscape) base.asLandscape() else base.asPortrait()
    }

    companion object {
        fun fromString(name: String?): MediaSize {
            if (name.isNullOrBlank()) return ISO_A4
            return try {
                valueOf(name.uppercase())
            } catch (_: Exception) {
                when (name.uppercase()) {
                    "A4" -> ISO_A4
                    "A3" -> ISO_A3
                    "A5" -> ISO_A5
                    "LETTER", "NA_LETTER" -> NA_LETTER
                    else -> ISO_A4
                }
            }
        }
    }
}
