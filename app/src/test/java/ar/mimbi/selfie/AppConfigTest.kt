package ar.mimbi.selfie

import android.os.Environment
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppLanguage
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.CameraFacing
import ar.mimbi.selfie.data.CoverFit
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.PreviewFit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.junit.runners.Parameterized
import java.util.Locale

class AppConfigTest {

    @Test
    fun testAppConfigDefaultValues() {
        val config = AppConfig()

        // Assert all 22 AppConfig default fields
        assertNull(config.frontPath)
        assertNull(config.captureBoxPath)
        assertEquals(3, config.countdownSeconds)
        assertEquals(Environment.DIRECTORY_PICTURES + "/selfie", config.destinationPath)
        assertNull(config.inputResolution)
        assertEquals(PreviewFit.FILL, config.previewFit)
        assertEquals(FixedAspect.R9_16, config.fixedAspect)
        assertEquals(FixedAspect.R9_16, AppConfig.DEFAULT_FIXED_ASPECT)
        assertEquals(DecorationFit.STRETCH, config.decorationFit)
        assertEquals(CoverFit.STRETCH, config.coverFit)
        assertEquals(AppOrientation.PORTRAIT, config.appOrientation)
        assertEquals(CameraFacing.FRONT, config.cameraFacing)
        assertFalse(config.showCameraSwitchButton)
        assertFalse(config.showPrintButton)
        assertEquals(1, config.maxPrintCount)
        assertEquals(0, config.printReq)
        assertTrue(config.allowMultipleCopies)
        assertFalse(config.autoReturnToWelcome)
        assertEquals(10, config.autoReturnSeconds)
        assertFalse(config.isPasswordProtected)
        assertNull(config.passwordHash)
        assertNull(config.passwordSalt)
        assertEquals(AppLanguage.getDefault(), config.appLanguage)
    }

    @Test
    fun testAppConfigCalculatedProperties() {
        val config = AppConfig()
        assertEquals(1, config.remainingPrints)
        assertFalse(config.isPrintButtonVisible)
        assertEquals(1, config.determineCopiesToPrint())
        assertEquals(3, config.determineCopiesToPrint(3))
        assertEquals(1, config.determineCopiesToPrint(0))

        val customConfig = AppConfig(showPrintButton = true, maxPrintCount = 5, printReq = 2)
        assertEquals(3, customConfig.remainingPrints)
        assertTrue(customConfig.isPrintButtonVisible)

        val noMultipleCopiesConfig = AppConfig(allowMultipleCopies = false)
        assertEquals(1, noMultipleCopiesConfig.determineCopiesToPrint(5))
    }

    @Test
    fun testAppLanguageGetDefault() {
        // Supported locales
        val esLocale = Locale.forLanguageTag("es")
        assertEquals(AppLanguage.SPANISH, AppLanguage.getDefault(esLocale))

        val enLocale = Locale.forLanguageTag("en")
        assertEquals(AppLanguage.ENGLISH, AppLanguage.getDefault(enLocale))

        val ptLocale = Locale.forLanguageTag("pt")
        assertEquals(AppLanguage.PORTUGUESE, AppLanguage.getDefault(ptLocale))

        // Unsupported locale (e.g. French) falls back to Spanish
        val frLocale = Locale.forLanguageTag("fr")
        assertEquals(AppLanguage.SPANISH, AppLanguage.getDefault(frLocale))
    }

    @Test
    fun testAppLanguageProperties() {
        // Spanish
        assertEquals("es", AppLanguage.SPANISH.code)
        assertEquals(R.string.config_language_spanish, AppLanguage.SPANISH.nameResId)
        assertEquals("🇪🇸", AppLanguage.SPANISH.flagEmoji)
        assertEquals("Español", AppLanguage.SPANISH.displayName)

        // English
        assertEquals("en", AppLanguage.ENGLISH.code)
        assertEquals(R.string.config_language_english, AppLanguage.ENGLISH.nameResId)
        assertEquals("🇺🇸", AppLanguage.ENGLISH.flagEmoji)
        assertEquals("English", AppLanguage.ENGLISH.displayName)

        // Portuguese
        assertEquals("pt", AppLanguage.PORTUGUESE.code)
        assertEquals(R.string.config_language_portuguese, AppLanguage.PORTUGUESE.nameResId)
        assertEquals("🇧🇷", AppLanguage.PORTUGUESE.flagEmoji)
        assertEquals("Português", AppLanguage.PORTUGUESE.displayName)
    }
}

@RunWith(Parameterized::class)
class AppLanguageFromCodeParameterizedTest(
    private val input: String?,
    private val expected: AppLanguage,
) {
    companion object {
        @JvmStatic
        @Parameterized.Parameters(name = "fromCode({0}) -> {1}")
        fun data(): Collection<Array<Any?>> {
            return listOf(
                // Null & blank
                arrayOf(null, AppLanguage.getDefault()),
                arrayOf("", AppLanguage.getDefault()),
                arrayOf("   ", AppLanguage.getDefault()),
                arrayOf("\t\n", AppLanguage.getDefault()),

                // Exact language codes
                arrayOf("es", AppLanguage.SPANISH),
                arrayOf("en", AppLanguage.ENGLISH),
                arrayOf("pt", AppLanguage.PORTUGUESE),

                // Mixed case language codes
                arrayOf("Es", AppLanguage.SPANISH),
                arrayOf("eN", AppLanguage.ENGLISH),
                arrayOf("pT", AppLanguage.PORTUGUESE),
                arrayOf("ES", AppLanguage.SPANISH),
                arrayOf("EN", AppLanguage.ENGLISH),
                arrayOf("PT", AppLanguage.PORTUGUESE),

                // Enum names (lower, upper, mixed case)
                arrayOf("SPANISH", AppLanguage.SPANISH),
                arrayOf("english", AppLanguage.ENGLISH),
                arrayOf("Portuguese", AppLanguage.PORTUGUESE),
                arrayOf("PORTUGUESE", AppLanguage.PORTUGUESE),
                arrayOf("Spanish", AppLanguage.SPANISH),

                // Surrounding whitespace
                arrayOf(" es ", AppLanguage.SPANISH),
                arrayOf("  en  ", AppLanguage.ENGLISH),
                arrayOf("\tpt\n", AppLanguage.PORTUGUESE),
                arrayOf("  SPANISH  ", AppLanguage.SPANISH),
                arrayOf("  english  ", AppLanguage.ENGLISH),

                // Unknown / unsupported codes
                arrayOf("fr", AppLanguage.getDefault()),
                arrayOf("unknown", AppLanguage.getDefault()),
                arrayOf("1234", AppLanguage.getDefault()),
            )
        }
    }

    @Test
    fun testFromCode() {
        assertEquals("Failed for input: '$input'", expected, AppLanguage.fromCode(input))
    }
}
