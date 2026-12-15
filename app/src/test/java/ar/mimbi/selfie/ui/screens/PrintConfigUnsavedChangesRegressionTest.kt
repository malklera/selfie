package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.CoverFit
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
 * DO NOT MODIFY PRODUCTION CODE (app/src/main/).
 * This test suite MUST fail when the reported bug is present in the codebase.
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
    private var recordedCoverFit: CoverFit = CoverFit.STRETCH
    private var recordedAppOrientation: AppOrientation = AppOrientation.PORTRAIT
    private var recordedShowPrintButton: Boolean = true
    private var recordedMaxPrintCount: String = ""
    private var recordedPrintReq: Int = 0
    private var recordedAllowMultipleCopies: Boolean = true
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

        // Base configuration
        initialConfig = AppConfig(
            showPrintButton = false,
            maxPrintCount = 0,
            printReq = 0,
            countdownSeconds = 3,
            previewFit = PreviewFit.FIT,
            fixedAspect = FixedAspect.R9_16,
            decorationFit = DecorationFit.STRETCH,
            coverFit = CoverFit.STRETCH,
            appOrientation = AppOrientation.PORTRAIT,
        )
        configDataStore.saveConfig(initialConfig)

        // Session created with template ID 1
        session = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1, defaultResKey = null)

        // Record initial variables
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
        recordedCoverFit = sessionState.coverFit
        recordedAppOrientation = sessionState.appOrientation
        recordedShowPrintButton = sessionState.showPrintButton
        recordedMaxPrintCount = sessionState.maxPrintCount
        recordedPrintReq = sessionState.printReq
        recordedAllowMultipleCopies = sessionState.allowMultipleCopies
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
            session.maxPrintCount,
        )
    }

    @Test
    fun testPrintReqVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "printReq variable should be identical before and after visiting print config screen",
            recordedPrintReq,
            session.printReq,
        )
    }

    @Test
    fun testAllowMultipleCopiesVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "allowMultipleCopies variable should be identical before and after visiting print config screen",
            recordedAllowMultipleCopies,
            session.allowMultipleCopies,
        )
    }

    @Test
    fun testWasResetToZeroVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "wasResetToZero variable should be identical before and after visiting print config screen",
            recordedWasResetToZero,
            session.wasResetToZero,
        )
    }

    @Test
    fun testSelectedTemplateIdVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "selectedTemplateId variable should be identical before and after visiting print config screen",
            recordedSelectedTemplateId,
            session.selectedTemplateId,
        )
    }

    @Test
    fun testFrontPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "frontPath variable should be identical before and after visiting print config screen",
            recordedFrontPath,
            session.frontPath,
        )
    }

    @Test
    fun testCaptureBoxPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "captureBoxPath variable should be identical before and after visiting print config screen",
            recordedCaptureBoxPath,
            session.captureBoxPath,
        )
    }

    @Test
    fun testCountdownSecondsVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "countdownSeconds variable should be identical before and after visiting print config screen",
            recordedCountdownSeconds,
            session.countdownSeconds,
        )
    }

    @Test
    fun testDestinationPathVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "destinationPath variable should be identical before and after visiting print config screen",
            recordedDestinationPath,
            session.destinationPath,
        )
    }

    @Test
    fun testPictureResolutionVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "pictureResolution variable should be identical before and after visiting print config screen",
            recordedPictureResolution,
            session.pictureResolution,
        )
    }

    @Test
    fun testPreviewFitVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "previewFit variable should be identical before and after visiting print config screen",
            recordedPreviewFit,
            session.previewFit,
        )
    }

    @Test
    fun testFixedAspectVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "fixedAspect variable should be identical before and after visiting print config screen",
            recordedFixedAspect,
            session.fixedAspect,
        )
    }

    @Test
    fun testDecorationFitVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "decorationFit variable should be identical before and after visiting print config screen",
            recordedDecorationFit,
            session.decorationFit,
        )
    }

    @Test
    fun testCoverFitVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "coverFit variable should be identical before and after visiting print config screen",
            recordedCoverFit,
            session.coverFit,
        )
    }

    @Test
    fun testAppOrientationVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "appOrientation variable should be identical before and after visiting print config screen",
            recordedAppOrientation,
            session.appOrientation,
        )
    }

    @Test
    fun testIsSavedVariableUnchanged() {
        val exited = visitPrintConfigScreenAndExitWithoutTouchingAnything()
        assertTrue("Should navigate back on exit", exited)
        assertEquals(
            "isSaved variable should be identical before and after visiting print config screen",
            recordedIsSaved,
            session.isSaved,
        )
    }

    /**
     * RECREATES THE BUG REPORTED BY USER:
     * Having show print button toggled ON, reaching print config screen and exiting without touching anything.
     * Expectation: hasChanges() should be false (no prompt to save).
     * Actual behavior on unfixed codebase: hasChanges() is TRUE, causing exit dialog to prompt for saving changes.
     */
    @Test
    fun testReachingConfigScreenWithShowPrintButtonToggledOnPromptsUnsavedChangesOnExitWithoutTouch() {
        val initialCfg = AppConfig(showPrintButton = true, maxPrintCount = 10)
        val activeSession = ConfigSessionManager.getOrCreateSession(initialCfg, templateId = 1, defaultResKey = null)

        // User visits print config screen and touches NOTHING on that screen
        composeTestRule.setContent {
            PrintingScreen(
                initialConfig = initialCfg,
                onBack = {},
                onNavigateToPrinterConfig = {},
                onNavigateToTemplateConfig = {},
                onNavigateToQueueManagement = {},
                session = activeSession,
            )
        }
        composeTestRule.waitForIdle()

        assertFalse(
            "Visiting config screen without making changes on that screen should not prompt to save changes",
            activeSession.hasChanges(),
        )
    }
}
