package ar.mimbi.selfie

import android.os.Environment
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.CoverFit
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.PreviewFit
import org.junit.Assert.*
import org.junit.Test

class AppConfigTest {

    @Test
    fun testAppConfigDefaultValues() {
        val config = AppConfig()

        assertNull(config.frontPath)
        assertNull(config.captureBoxPath)
        assertEquals(3, config.countdownSeconds)
        assertEquals(Environment.DIRECTORY_PICTURES + "/selfie", config.destinationPath)
        assertNull(config.inputResolution)
        assertEquals(PreviewFit.FILL, config.previewFit)
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
        assertEquals(DecorationFit.STRETCH, config.decorationFit)
        assertEquals(CoverFit.STRETCH, config.coverFit)
        assertEquals(AppOrientation.PORTRAIT, config.appOrientation)
        assertEquals(ar.mimbi.selfie.data.CameraFacing.FRONT, config.cameraFacing)
        assertFalse(config.showCameraSwitchButton)
        assertTrue(config.allowMultipleCopies)
        assertFalse(config.autoReturnToWelcome)
        assertEquals(10, config.autoReturnSeconds)
        assertEquals(ar.mimbi.selfie.data.AppLanguage.getDefault(), config.appLanguage)
    }

    @Test
    fun testAppLanguageGetDefaultAndFromCode() {
        // Spanish locale
        val esLocale = java.util.Locale.forLanguageTag("es")
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.getDefault(esLocale))

        // Unavailable locale (e.g. English, French) falls back to Spanish
        val enLocale = java.util.Locale.forLanguageTag("en")
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.getDefault(enLocale))

        val frLocale = java.util.Locale.forLanguageTag("fr")
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.getDefault(frLocale))

        // fromCode
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.fromCode("es"))
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.fromCode("ES"))
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, ar.mimbi.selfie.data.AppLanguage.fromCode("unknown"))

        // Flag and displayName
        assertEquals("🇪🇸", ar.mimbi.selfie.data.AppLanguage.SPANISH.flagEmoji)
        assertEquals("Español", ar.mimbi.selfie.data.AppLanguage.SPANISH.displayName)
    }
}
