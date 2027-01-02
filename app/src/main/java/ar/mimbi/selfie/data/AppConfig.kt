package ar.mimbi.selfie.data

import android.os.Environment
import androidx.annotation.StringRes
import ar.mimbi.selfie.R

enum class PreviewFit { FIT, FILL, FIXED_ASPECT }
enum class FixedAspect { R4_3, R16_9, R3_4, R9_16 }
enum class DecorationFit {
STRETCH, COVER }
enum class CoverFit {
STRETCH, COVER }
enum class AppOrientation {
PORTRAIT,
LANDSCAPE,
AUTO }
enum class CameraFacing {
FRONT,
BACK }
enum class AppLanguage(
    val code: String,
    @param:StringRes val nameResId: Int,
    val flagEmoji: String,
) {
    SPANISH("es", R.string.config_language_spanish, "🇪🇸"),
    ENGLISH("en", R.string.config_language_english, "🇺🇸"),
    PORTUGUESE("pt", R.string.config_language_portuguese, "🇧🇷");

    val displayName: String
        get() = when (this) {
            SPANISH -> "Español"
            ENGLISH -> "English"
            PORTUGUESE -> "Português"
        }

    companion object {
        fun fromCode(code: String?): AppLanguage {
            val trimmed = code?.trim()
            if (trimmed.isNullOrEmpty()) return getDefault()
            return entries.firstOrNull {
                it.code.equals(trimmed, ignoreCase = true) || it.name.equals(trimmed, ignoreCase = true)
            } ?: getDefault()
        }

        fun getDefault(locale: java.util.Locale = java.util.Locale.getDefault()): AppLanguage {
            val languageCode = locale.language
            return entries.firstOrNull { it.code.equals(languageCode, ignoreCase = true) }
                ?: SPANISH
        }
    }
}
data class AppConfig(
    val frontPath: String? = null,
    val captureBoxPath: String? = null,
    val countdownSeconds: Int = 3,
    val destinationPath: String = Environment.DIRECTORY_PICTURES + "/selfie",
    val inputResolution: String? = null,
    val previewFit: PreviewFit = PreviewFit.FILL,
    val fixedAspect: FixedAspect = DEFAULT_FIXED_ASPECT,
    val decorationFit: DecorationFit = DecorationFit.STRETCH,
    val coverFit: CoverFit = CoverFit.STRETCH,
    val appOrientation: AppOrientation = AppOrientation.PORTRAIT,
    val cameraFacing: CameraFacing = CameraFacing.FRONT,
    val showCameraSwitchButton: Boolean = false,
    val showPrintButton: Boolean = false,
    val maxPrintCount: Int = 1,
    val printReq: Int = 0,
    val allowMultipleCopies: Boolean = true,
    val autoReturnToWelcome: Boolean = false,
    val autoReturnSeconds: Int = 10,
    val isPasswordProtected: Boolean = false,
    val passwordHash: String? = null,
    val passwordSalt: String? = null,
    val appLanguage: AppLanguage = AppLanguage.getDefault(),
) {
    val remainingPrints: Int
        get() = (maxPrintCount - printReq).coerceAtLeast(0)

    val isPrintButtonVisible: Boolean
        get() = (showPrintButton && remainingPrints > 0)

    fun determineCopiesToPrint(requestedCopies: Int = 1): Int {
        return if (allowMultipleCopies) requestedCopies.coerceAtLeast(1) else 1
    }

    companion object {
        val DEFAULT_FIXED_ASPECT = FixedAspect.R9_16
    }
}
