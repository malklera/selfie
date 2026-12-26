package ar.mimbi.selfie

import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.CoverFit
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.PreviewFit
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfigSessionStateTest {

    @After
    fun tearDown() {
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testInitialStateHasNoChanges() {
        val initialConfig = AppConfig(
            maxPrintCount = 10,
            printReq = 2
        )
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertFalse(session.hasChanges())
    }

    @Test
    fun testMainConfigChangesDetected() {
        val initialConfig = AppConfig()
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.countdownSeconds = "10"
        assertTrue(session.hasChanges())

        session.countdownSeconds = "3"
        assertFalse(session.hasChanges())

        session.appOrientation = AppOrientation.LANDSCAPE
        assertTrue(session.hasChanges())
    }

    @Test
    fun testAutoReturnConfigChangesDetectedAndSaved() {
        val initialConfig = AppConfig()
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertFalse(session.autoReturnToWelcome)
        assertEquals("10", session.autoReturnSeconds)
        assertFalse(session.hasChanges())

        session.autoReturnToWelcome = true
        assertTrue(session.hasChanges())

        session.autoReturnSeconds = "20"
        assertTrue(session.hasChanges())

        val updatedConfig = session.toAppConfig()
        assertTrue(updatedConfig.autoReturnToWelcome)
        assertEquals(20, updatedConfig.autoReturnSeconds)
    }

    @Test
    fun testPrintConfigChangesDetectedAndSavedInAppConfig() {
        val initialConfig = AppConfig(maxPrintCount = 5, printReq = 3)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.showPrintButton = true
        assertTrue(session.hasChanges())

        session.maxPrintCount = "20"
        assertTrue(session.hasChanges())

        session.printReq = 0
        session.wasResetToZero = true
        assertTrue(session.hasChanges())

        val updatedConfig = session.toAppConfig()
        assertTrue(updatedConfig.showPrintButton)
        assertEquals(20, updatedConfig.maxPrintCount)
        assertEquals(0, updatedConfig.printReq)
        assertTrue(session.wasResetToZero)
    }

    @Test
    fun testTemplateConfigChangesDetected() {
        val initialConfig = AppConfig()
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.selectedTemplateId = 3
        assertTrue(session.hasChanges())

        session.selectedTemplateId = 1
        assertFalse(session.hasChanges())
    }

    @Test
    fun testIsSavedTrueReturnsNoChanges() {
        val initialConfig = AppConfig()
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.countdownSeconds = "10"
        session.appOrientation = AppOrientation.LANDSCAPE
        session.selectedTemplateId = 5
        assertTrue(session.hasChanges())

        session.isSaved = true
        assertFalse(session.hasChanges())
    }

    @Test
    fun testPictureResolutionUsesDefaultResKeyWhenConfigHasNoValue() {
        val initialConfig = AppConfig(inputResolution = null)
        val defaultKey = "1920x1080"
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = defaultKey)

        assertEquals("1920x1080", session.pictureResolution)
        assertFalse(session.hasChanges())

        session.pictureResolution = "1280x720"
        assertTrue(session.hasChanges())

        session.pictureResolution = defaultKey
        assertFalse(session.hasChanges())

        session.pictureResolution = null
        assertTrue(session.hasChanges())
    }

    @Test
    fun testEveryIndividualFieldTriggersDirtyState() {
        val initialConfig = AppConfig(
            frontPath = "/init/front.png",
            captureBoxPath = "/init/box.png",
            countdownSeconds = 3,
            destinationPath = "/init/dest",
            inputResolution = "1920x1080",
            previewFit = PreviewFit.FIT,
            fixedAspect = FixedAspect.R16_9,
            decorationFit = DecorationFit.STRETCH,
            appOrientation = AppOrientation.PORTRAIT,
            showPrintButton = false,
            maxPrintCount = 10,
            printReq = 2
        )
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertFalse(session.hasChanges())

        // frontPath
        session.frontPath = "/new/front.png"
        assertTrue(session.hasChanges())
        session.frontPath = "/init/front.png"
        assertFalse(session.hasChanges())

        // captureBoxPath
        session.captureBoxPath = "/new/box.png"
        assertTrue(session.hasChanges())
        session.captureBoxPath = "/init/box.png"
        assertFalse(session.hasChanges())

        // countdownSeconds
        session.countdownSeconds = "5"
        assertTrue(session.hasChanges())
        session.countdownSeconds = "3"
        assertFalse(session.hasChanges())

        // destinationPath
        session.destinationPath = "/new/dest"
        assertTrue(session.hasChanges())
        session.destinationPath = "/init/dest"
        assertFalse(session.hasChanges())

        // pictureResolution
        session.pictureResolution = "1280x720"
        assertTrue(session.hasChanges())
        session.pictureResolution = "1920x1080"
        assertFalse(session.hasChanges())

        // previewFit
        session.previewFit = PreviewFit.FILL
        assertTrue(session.hasChanges())
        session.previewFit = PreviewFit.FIT
        assertFalse(session.hasChanges())

        // fixedAspect
        session.fixedAspect = FixedAspect.R4_3
        assertTrue(session.hasChanges())
        session.fixedAspect = FixedAspect.R16_9
        assertFalse(session.hasChanges())

        // decorationFit
        session.decorationFit = DecorationFit.COVER
        assertTrue(session.hasChanges())
        session.decorationFit = DecorationFit.STRETCH
        assertFalse(session.hasChanges())

        // coverFit
        session.coverFit = CoverFit.COVER
        assertTrue(session.hasChanges())
        session.coverFit = CoverFit.STRETCH
        assertFalse(session.hasChanges())

        // appOrientation
        session.appOrientation = AppOrientation.LANDSCAPE
        assertTrue(session.hasChanges())
        session.appOrientation = AppOrientation.PORTRAIT
        assertFalse(session.hasChanges())

        // cameraFacing
        session.cameraFacing = ar.mimbi.selfie.data.CameraFacing.BACK
        assertTrue(session.hasChanges())
        session.cameraFacing = ar.mimbi.selfie.data.CameraFacing.FRONT
        assertFalse(session.hasChanges())

        // showCameraSwitchButton
        session.showCameraSwitchButton = true
        assertTrue(session.hasChanges())
        session.showCameraSwitchButton = false
        assertFalse(session.hasChanges())

        // showPrintButton
        session.showPrintButton = true
        assertTrue(session.hasChanges())
        session.showPrintButton = false
        assertFalse(session.hasChanges())

        // maxPrintCount
        session.maxPrintCount = "20"
        assertTrue(session.hasChanges())
        session.maxPrintCount = "10"
        assertFalse(session.hasChanges())

        // printReq
        session.printReq = 5
        assertTrue(session.hasChanges())
        session.printReq = 2
        assertFalse(session.hasChanges())

        // allowMultipleCopies
        session.allowMultipleCopies = false
        assertTrue(session.hasChanges())
        session.allowMultipleCopies = true
        assertFalse(session.hasChanges())

        // appLanguage
        val otherLanguage = ar.mimbi.selfie.data.AppLanguage.entries.first { it != initialConfig.appLanguage }
        session.appLanguage = otherLanguage
        assertTrue(session.hasChanges())
        session.appLanguage = initialConfig.appLanguage
        assertFalse(session.hasChanges())

        // selectedTemplateId
        session.selectedTemplateId = 2
        assertTrue(session.hasChanges())
        session.selectedTemplateId = 1
        assertFalse(session.hasChanges())
    }

    @Test
    fun testInvalidCountdownAndMaxPrintStrings() {
        val initialConfig = AppConfig(countdownSeconds = 3, maxPrintCount = 5)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        // Invalid countdownSeconds string: string differs from initialConfig.countdownSeconds.toString(),
        // so hasChanges() evaluates to true.
        session.countdownSeconds = "invalid"
        assertTrue(session.hasChanges())

        // toAppConfig() falls back to 3 when countdownSeconds cannot be parsed as Int
        val configWithInvalidCountdown = session.toAppConfig()
        assertEquals(3, configWithInvalidCountdown.countdownSeconds)

        // Reset countdownSeconds and test invalid maxPrintCount string
        session.countdownSeconds = "3"
        session.maxPrintCount = "invalid"
        assertTrue(session.hasChanges())

        // toAppConfig() falls back to 0 when maxPrintCount cannot be parsed as Int
        val configWithInvalidMaxPrint = session.toAppConfig()
        assertEquals(0, configWithInvalidMaxPrint.maxPrintCount)
    }

    @Test
    fun testWasResetToZeroSemantics() {
        val initialConfig = AppConfig(printReq = 5)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertFalse(session.wasResetToZero)

        session.printReq = 0
        session.wasResetToZero = true
        assertTrue(session.wasResetToZero)
        assertTrue(session.hasChanges())

        // Restoring printReq to 5 makes hasChanges() false, but wasResetToZero remains true
        session.printReq = 5
        assertFalse(session.hasChanges())
        assertTrue(session.wasResetToZero)
    }

    @Test
    fun testToAppConfigRoundTripsAllFields() {
        val initialConfig = AppConfig()
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.frontPath = "/custom/front.png"
        session.captureBoxPath = "/custom/box.png"
        session.countdownSeconds = "7"
        session.destinationPath = "/custom/pictures"
        session.pictureResolution = "3840x2160"
        session.previewFit = PreviewFit.FILL
        session.fixedAspect = FixedAspect.R4_3
        session.decorationFit = DecorationFit.COVER
        session.coverFit = CoverFit.COVER
        session.appOrientation = AppOrientation.LANDSCAPE
        session.cameraFacing = ar.mimbi.selfie.data.CameraFacing.BACK
        session.showCameraSwitchButton = true
        session.showPrintButton = true
        session.maxPrintCount = "15"
        session.printReq = 3
        session.allowMultipleCopies = false
        session.appLanguage = ar.mimbi.selfie.data.AppLanguage.SPANISH

        val exportedConfig = session.toAppConfig()

        assertEquals("/custom/front.png", exportedConfig.frontPath)
        assertEquals("/custom/box.png", exportedConfig.captureBoxPath)
        assertEquals(7, exportedConfig.countdownSeconds)
        assertEquals("/custom/pictures", exportedConfig.destinationPath)
        assertEquals("3840x2160", exportedConfig.inputResolution)
        assertEquals(PreviewFit.FILL, exportedConfig.previewFit)
        assertEquals(FixedAspect.R4_3, exportedConfig.fixedAspect)
        assertEquals(DecorationFit.COVER, exportedConfig.decorationFit)
        assertEquals(CoverFit.COVER, exportedConfig.coverFit)
        assertEquals(AppOrientation.LANDSCAPE, exportedConfig.appOrientation)
        assertEquals(ar.mimbi.selfie.data.CameraFacing.BACK, exportedConfig.cameraFacing)
        assertTrue(exportedConfig.showCameraSwitchButton)
        assertTrue(exportedConfig.showPrintButton)
        assertEquals(15, exportedConfig.maxPrintCount)
        assertEquals(3, exportedConfig.printReq)
        assertFalse(exportedConfig.allowMultipleCopies)
        assertEquals(ar.mimbi.selfie.data.AppLanguage.SPANISH, exportedConfig.appLanguage)
    }

    @Test
    fun testGetOrCreateSessionSyncsUntouchedImagesFromSavedConfig() {
        val initialConfig = AppConfig(
            frontPath = "/old/front.png",
            captureBoxPath = "/old/border.png"
        )
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)

        val savedConfig = initialConfig.copy(
            frontPath = "/new/front.png",
            captureBoxPath = "/new/border.png"
        )
        val returned = ConfigSessionManager.getOrCreateSession(savedConfig)

        assertSame("The active session should be reused", session, returned)
        assertEquals("/new/front.png", returned.frontPath)
        assertEquals("/new/border.png", returned.captureBoxPath)
        assertFalse("Synced values should not count as unsaved changes", returned.hasChanges())
    }

    @Test
    fun testGetOrCreateSessionKeepsImagesEditedInTheSession() {
        val initialConfig = AppConfig(
            frontPath = "/old/front.png",
            captureBoxPath = "/old/border.png"
        )
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        session.frontPath = "/user/front.png"

        val savedConfig = initialConfig.copy(
            frontPath = "/saved/front.png",
            captureBoxPath = "/saved/border.png"
        )
        val returned = ConfigSessionManager.getOrCreateSession(savedConfig)

        assertEquals("User edit must not be overwritten", "/user/front.png", returned.frontPath)
        assertEquals("Untouched image should follow the saved config", "/saved/border.png", returned.captureBoxPath)
        assertTrue(returned.hasChanges())
    }

    @Test
    fun testGetOrCreateSessionSyncsUntouchedTemplateIdFromSavedConfig() {
        val initialConfig = AppConfig()
        val session = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1)

        val returned = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 3)

        assertSame("The active session should be reused", session, returned)
        assertEquals(3, returned.selectedTemplateId)
        assertEquals(3, returned.initialTemplateId)
        assertFalse("Synced templateId should not count as unsaved changes", returned.hasChanges())
    }

    @Test
    fun testGetOrCreateSessionKeepsTemplateIdEditedInTheSession() {
        val initialConfig = AppConfig()
        val session = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1)
        session.selectedTemplateId = 2

        val returned = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 3)

        assertEquals("User edit must not be overwritten", 2, returned.selectedTemplateId)
        assertEquals(1, returned.initialTemplateId)
        assertTrue(returned.hasChanges())
    }

    @Test
    fun testGetOrCreateSessionSyncsUntouchedFitsAndSettingsFromSavedConfig() {
        val initialConfig = AppConfig(
            coverFit = CoverFit.STRETCH,
            decorationFit = DecorationFit.STRETCH
        )
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)

        val savedConfig = initialConfig.copy(
            coverFit = CoverFit.COVER,
            decorationFit = DecorationFit.COVER
        )
        val returned = ConfigSessionManager.getOrCreateSession(savedConfig)

        assertSame("The active session should be reused", session, returned)
        assertEquals(CoverFit.COVER, returned.coverFit)
        assertEquals(DecorationFit.COVER, returned.decorationFit)
        assertFalse("Synced fit values should not count as unsaved changes", returned.hasChanges())
    }

    @Test
    fun testGetOrCreateSessionKeepsFitsEditedInTheSession() {
        val initialConfig = AppConfig(
            coverFit = CoverFit.STRETCH,
            decorationFit = DecorationFit.STRETCH
        )
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        session.coverFit = CoverFit.COVER

        val savedConfig = initialConfig.copy(
            coverFit = CoverFit.STRETCH,
            decorationFit = DecorationFit.COVER
        )
        val returned = ConfigSessionManager.getOrCreateSession(savedConfig)

        assertEquals("User edit must not be overwritten", CoverFit.COVER, returned.coverFit)
        assertEquals("Untouched fit should follow saved config", DecorationFit.COVER, returned.decorationFit)
        assertTrue(returned.hasChanges())
    }

    @Test
    fun testPasswordProtectedAutoTogglesOffWhenNoPasswordSetOnSave() {
        val initialConfig = AppConfig(isPasswordProtected = false)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.isPasswordProtected = true
        assertTrue("Session should indicate changes when password protection is toggled on", session.hasChanges())

        val exportedConfig = session.toAppConfig()
        assertFalse("isPasswordProtected in session should automatically toggle off if no password was set", session.isPasswordProtected)
        assertFalse("Exported AppConfig should have isPasswordProtected = false", exportedConfig.isPasswordProtected)
        assertEquals(null, exportedConfig.passwordHash)
        assertEquals(null, exportedConfig.passwordSalt)
    }

    @Test
    fun testPasswordProtectedPreservedWhenPasswordSetOnSave() {
        val initialConfig = AppConfig(isPasswordProtected = false)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        session.isPasswordProtected = true
        session.passwordSalt = "testSalt"
        session.passwordHash = "testHash"
        assertTrue(session.hasChanges())

        val exportedConfig = session.toAppConfig()
        assertTrue("isPasswordProtected should remain true when a password hash is present", session.isPasswordProtected)
        assertTrue("Exported AppConfig should have isPasswordProtected = true", exportedConfig.isPasswordProtected)
        assertEquals("testHash", exportedConfig.passwordHash)
        assertEquals("testSalt", exportedConfig.passwordSalt)
    }
}
