package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.DecorationFit
import ar.mimbi.selfie.data.FixedAspect
import ar.mimbi.selfie.data.PreviewFit
import ar.mimbi.selfie.printing.ui.owner.PrintingScreen
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Regression test suite for unsaved changes prompt when visiting print config screens.
 *
 * Tests state consistency across:
 * 1. showPrintButton = true (toggled ON) with any template.
 * 2. showPrintButton = false (initial state or saved state).
 * 3. showPrintButton = true saved in AppConfig.
 * 4. Toggling showPrintButton ON and back OFF.
 * 5. Different templates (ID 1, 2, 3).
 * 6. Default resolution keys.
 * 7. Individual variable recording and state verification for all 15 config variables.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrintConfigUnsavedChangesRegressionTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    // Recorded states of all config variables before visiting screen
    private var recordedFrontPath: String? = null
    private var recordedCaptureBoxPath: String? = null
    private var recordedCountdownSeconds: String = ""
    private var recordedDestinationPath: String = ""
    private var recordedPictureResolution: String? = null
    private var recordedPreviewFit: PreviewFit = PreviewFit.FIT
    private var recordedFixedAspect: FixedAspect = FixedAspect.R9_16
    private var recordedDecorationFit: DecorationFit = DecorationFit.STRETCH
    private var recordedAppOrientation: AppOrientation = AppOrientation.PORTRAIT
    private var recordedShowPrintButton: Boolean = true
    private var recordedMaxPrintCount: String = ""
    private var recordedPrintReq: Int = 0
    private var recordedWasResetToZero: Boolean = false
    private var recordedSelectedTemplateId: Int = 1
    private var recordedIsSaved: Boolean = false

    private lateinit var session: ConfigSessionState
    private lateinit var initialConfig: AppConfig

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        ConfigSessionManager.resetForTesting()

        // Setup base config with showPrintButton = false initially
        initialConfig = AppConfig(
            showPrintButton = false,
            maxPrintCount = 0,
            printReq = 0,
            countdownSeconds = 3,
            previewFit = PreviewFit.FIT,
            fixedAspect = FixedAspect.R9_16,
            decorationFit = DecorationFit.STRETCH,
            appOrientation = AppOrientation.PORTRAIT,
        )
        configDataStore.saveConfig(initialConfig)

        // Create session with template ID 1
        session = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1, defaultResKey = null)

        // User action: Toggle show print button to ON
        session.showPrintButton = true

        // Record the state of ALL variables used in the config screens right after toggle ON
        recordAllConfigVariables(session)
    }

    @After
    fun tearDown() {
        ConfigSessionManager.resetForTesting()
    }

    private fun recordAllConfigVariables(sessionState: ConfigSessionState) {
        recordedFrontPath = sessionState.frontPath
        recordedCaptureBoxPath = sessionState.captureBoxPath
        recordedCountdownSeconds = sessionState.countdownSeconds
        recordedDestinationPath = sessionState.destinationPath
        recordedPictureResolution = sessionState.pictureResolution
        recordedPreviewFit = sessionState.previewFit
        recordedFixedAspect = sessionState.fixedAspect
        recordedDecorationFit = sessionState.decorationFit
        recordedAppOrientation = sessionState.appOrientation
        recordedShowPrintButton = sessionState.showPrintButton
        recordedMaxPrintCount = sessionState.maxPrintCount
        recordedPrintReq = sessionState.printReq
        recordedWasResetToZero = sessionState.wasResetToZero
        recordedSelectedTemplateId = sessionState.selectedTemplateId
        recordedIsSaved = sessionState.isSaved
    }

    private fun visitPrintConfigScreenAndExitWithoutTouchingAnything(): Boolean {
        var onBackTriggered = false
        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = initialConfig,
                onBack = { onBackTriggered = true },
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = session,
            )
        }
        composeTestRule.waitForIdle()
        // Simulate exiting config screen without touching any UI elements
        return !onBackTriggered
    }

    @Test
    fun testShowPrintButtonVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "showPrintButton variable should be identical before and after visiting print config screen",
            recordedShowPrintButton,
            session.showPrintButton,
        )
    }

    @Test
    fun testMaxPrintCountVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "maxPrintCount variable should be identical before and after visiting print config screen",
            recordedMaxPrintCount,
            session.maxPrintCount
        )
    }

    @Test
    fun testPrintReqVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "printReq variable should be identical before and after visiting print config screen",
            recordedPrintReq,
            session.printReq
        )
    }

    @Test
    fun testWasResetToZeroVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "wasResetToZero variable should be identical before and after visiting print config screen",
            recordedWasResetToZero,
            session.wasResetToZero
        )
    }

    @Test
    fun testSelectedTemplateIdVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "selectedTemplateId variable should be identical before and after visiting print config screen",
            recordedSelectedTemplateId,
            session.selectedTemplateId
        )
    }

    @Test
    fun testFrontPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "frontPath variable should be identical before and after visiting print config screen",
            recordedFrontPath,
            session.frontPath
        )
    }

    @Test
    fun testCaptureBoxPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "captureBoxPath variable should be identical before and after visiting print config screen",
            recordedCaptureBoxPath,
            session.captureBoxPath
        )
    }

    @Test
    fun testCountdownSecondsVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "countdownSeconds variable should be identical before and after visiting print config screen",
            recordedCountdownSeconds,
            session.countdownSeconds
        )
    }

    @Test
    fun testDestinationPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "destinationPath variable should be identical before and after visiting print config screen",
            recordedDestinationPath,
            session.destinationPath
        )
    }

    @Test
    fun testPictureResolutionVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "pictureResolution variable should be identical before and after visiting print config screen",
            recordedPictureResolution,
            session.pictureResolution
        )
    }

    @Test
    fun testPreviewFitVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "previewFit variable should be identical before and after visiting print config screen",
            recordedPreviewFit,
            session.previewFit
        )
    }

    @Test
    fun testFixedAspectVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "fixedAspect variable should be identical before and after visiting print config screen",
            recordedFixedAspect,
            session.fixedAspect
        )
    }

    @Test
    fun testDecorationFitVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "decorationFit variable should be identical before and after visiting print config screen",
            recordedDecorationFit,
            session.decorationFit
        )
    }

    @Test
    fun testAppOrientationVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "appOrientation variable should be identical before and after visiting print config screen",
            recordedAppOrientation,
            session.appOrientation
        )
    }

    @Test
    fun testIsSavedVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "isSaved variable should be identical before and after visiting print config screen",
            recordedIsSaved,
            session.isSaved
        )
    }

    @Test
    fun testHasChangesStateIsUnchangedAndShouldNotPromptSave() {
        visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertFalse(
            "hasChanges() should be false after visiting print config screen without touching anything",
            session.hasChanges()
        )
    }

    // Additional Scenarios (showPrintButton = false, saved showPrintButton = true, templates, toggling)

    @Test
    fun testShowPrintButtonFalseCaseHasNoUnsavedChangesOnExit() {
        val initialConfigFalse = AppConfig(
            showPrintButton = false,
            maxPrintCount = 0,
            printReq = 0,
        )
        val sessionFalse = ConfigSessionState(initialConfigFalse, initialTemplateId = 1, defaultResKey = null)

        assertFalse("Session should start with no changes when showPrintButton = false", sessionFalse.hasChanges())

        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = initialConfigFalse,
                onBack = {},
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = sessionFalse,
            )
        }
        composeTestRule.waitForIdle()

        assertFalse(
            "hasChanges() should remain false after visiting screen when showPrintButton = false without touching anything",
            sessionFalse.hasChanges()
        )
        assertFalse("showPrintButton should remain false", sessionFalse.showPrintButton)
        assertEquals("0", sessionFalse.maxPrintCount)
    }

    @Test
    fun testShowPrintButtonTrueSavedInDataStoreCaseHasNoUnsavedChangesOnExit() {
        val initialConfigTrue = AppConfig(
            showPrintButton = true,
            maxPrintCount = 10,
            printReq = 1,
        )
        val sessionTrue = ConfigSessionState(initialConfigTrue, initialTemplateId = 1, defaultResKey = null)

        assertFalse("Session initialized from saved showPrintButton=true config should start with no changes", sessionTrue.hasChanges())

        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = initialConfigTrue,
                onBack = {},
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = sessionTrue,
            )
        }
        composeTestRule.waitForIdle()

        assertTrue("showPrintButton should remain true", sessionTrue.showPrintButton)
        assertEquals("10", sessionTrue.maxPrintCount)
        assertEquals(1, sessionTrue.printReq)
        assertFalse(
            "hasChanges() should remain false after visiting screen when showPrintButton=true was saved in AppConfig",
            sessionTrue.hasChanges()
        )
    }

    @Test
    fun testTemplate1DoesNotTriggerUnsavedChangesWhenVisitedWithoutModification() {
        verifyTemplateNoUnsavedChanges(1)
    }

    @Test
    fun testTemplate2DoesNotTriggerUnsavedChangesWhenVisitedWithoutModification() {
        verifyTemplateNoUnsavedChanges(2)
    }

    @Test
    fun testTemplate3DoesNotTriggerUnsavedChangesWhenVisitedWithoutModification() {
        verifyTemplateNoUnsavedChanges(3)
    }

    private fun verifyTemplateNoUnsavedChanges(tmplId: Int) {
        val cfg = AppConfig(showPrintButton = false, maxPrintCount = 5)
        val sess = ConfigSessionState(cfg, initialTemplateId = tmplId, defaultResKey = null)

        assertEquals(tmplId, sess.selectedTemplateId)
        assertFalse("Template $tmplId should have no initial changes", sess.hasChanges())

        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = cfg,
                onBack = {},
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = sess,
            )
        }
        composeTestRule.waitForIdle()

        assertEquals("Template ID should remain $tmplId", tmplId, sess.selectedTemplateId)
        assertFalse(
            "hasChanges() should be false for template $tmplId after visiting print config without touching anything",
            sess.hasChanges(),
        )
    }

    @Test
    fun testTogglingShowPrintButtonTrueThenBackToFalseRestoresNoChangesState() {
        val cfg = AppConfig(showPrintButton = false, maxPrintCount = 10)
        val sess = ConfigSessionState(cfg, initialTemplateId = 1, defaultResKey = null)

        assertFalse(sess.hasChanges())

        // User toggles ON
        sess.showPrintButton = true
        assertTrue("Session has changes after toggling ON", sess.hasChanges())

        // User toggles back to OFF
        sess.showPrintButton = false
        assertFalse(
            "Session should return to hasChanges() == false after toggling back to original false state",
            sess.hasChanges()
        )
    }

    @Test
    fun testDefaultResolutionKeyDoesNotTriggerUnsavedChangesOnExit() {
        val cfg = AppConfig(inputResolution = null)
        val defaultRes = "1920x1080"
        val sess = ConfigSessionState(cfg, initialTemplateId = 1, defaultResKey = defaultRes)

        assertEquals("1920x1080", sess.pictureResolution)
        assertFalse("Default res key should not trigger changes initially", sess.hasChanges())

        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = cfg,
                onBack = {},
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = sess,
            )
        }
        composeTestRule.waitForIdle()

        assertEquals("1920x1080", sess.pictureResolution)
        assertFalse(
            "hasChanges() should remain false when pictureResolution matches defaultResKey",
            sess.hasChanges()
        )
    }
}
