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
    }

}
