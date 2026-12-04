package ar.mimbi.selfie.printing.model

import android.print.PrintAttributes

/**
 *
 */
enum class ColorMode(
    /**
     *
     */
    val label: String
) {
    /**
     *
     */
    COLOR("Color"),
    /**
     *
     */
    GREYSCALE("Escala de Grises");

    /**
     *
     */
    fun toAndroidColorMode(): Int {
        return when (this) {
            COLOR -> PrintAttributes.COLOR_MODE_COLOR
            GREYSCALE -> PrintAttributes.COLOR_MODE_MONOCHROME
        }
    }

    companion object {
        /**
         *
         */
        fun fromString(
            /**
             *
             */
            name: String?): ColorMode {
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
