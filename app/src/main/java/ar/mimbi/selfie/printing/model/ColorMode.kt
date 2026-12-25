package ar.mimbi.selfie.printing.model

import android.content.Context
import android.print.PrintAttributes
import androidx.annotation.StringRes
import ar.mimbi.selfie.R

enum class ColorMode(
    @param:StringRes val labelRes: Int
) {
    COLOR(R.string.color_mode_color),
    GREYSCALE(R.string.color_mode_greyscale);

    fun getLabel(context: Context): String = context.getString(labelRes)

    val label: String
        get() = when (this) {
            COLOR -> "Color"
            GREYSCALE -> "Escala de Grises"
        }

    fun toAndroidColorMode(): Int {
        return when (this) {
            COLOR -> PrintAttributes.COLOR_MODE_COLOR
            GREYSCALE -> PrintAttributes.COLOR_MODE_MONOCHROME
        }
    }

    companion object {
        fun fromString(
            name: String?
        ): ColorMode {
            if (name.isNullOrBlank()) return COLOR
            return try {
                valueOf(name.uppercase())
            } catch (_: Exception) {
                when (name.lowercase()) {
                    "color" -> COLOR
                    "greyscale", "grayscale", "monochrome" -> GREYSCALE
                    else -> COLOR
                }
            }
        }
    }
}
