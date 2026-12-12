package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShowPrintButtonRegressionTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        ConfigSessionManager.resetForTesting()
        configDataStore.saveConfig(AppConfig(showPrintButton = false, maxPrintCount = 0, printReq = 0))
    }

    @After
    fun tearDown() = runTest {
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testShowPrintButtonToggleStateInSession() {
        val initialConfig = AppConfig(showPrintButton = false)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertFalse(session.showPrintButton)
        assertFalse(session.hasChanges())

        // User toggles show print button to true
        session.showPrintButton = true
        assertTrue("Session should indicate changes when showPrintButton is toggled", session.hasChanges())
        assertTrue("toAppConfig() should reflect toggled showPrintButton state", session.toAppConfig().showPrintButton)

        // User toggles show print button back to false
        session.showPrintButton = false
        assertFalse("Session should reflect false state when toggled back", session.showPrintButton)
        assertFalse("toAppConfig() should reflect false state", session.toAppConfig().showPrintButton)
    }

    @Test
    fun testShowPrintButtonSaveAndLoadRoundTrip() = runTest {
        val initialConfig = configDataStore.appConfigFlow.first()
        assertFalse(initialConfig.showPrintButton)

        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        session.showPrintButton = true

        // Save updated config
        val updatedConfig = session.toAppConfig()
        configDataStore.saveConfig(updatedConfig)
        session.isSaved = true

        val loadedConfig = configDataStore.appConfigFlow.first()
        assertTrue(
            "DataStore should retain showPrintButton = true after save",
            loadedConfig.showPrintButton,
        )
    }

    @Test
    fun testShowPrintButtonRevertsIfSessionClosedWithoutSaving() = runTest {
        val initialConfig = configDataStore.appConfigFlow.first()
        assertFalse(initialConfig.showPrintButton)

        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        session.showPrintButton = true

        // Discard session without saving
        ConfigSessionManager.resetForTesting()

        val reloadedConfig = configDataStore.appConfigFlow.first()
        assertFalse(
            "showPrintButton should remain false if session was closed without saving",
            reloadedConfig.showPrintButton,
        )
    }

    @Test
    fun testCaptureScreenPrintButtonVisibilityConditionWithZeroMaxPrints() {
        // When showPrintButton is true, but maxPrintCount is 0 (default)
        val config = AppConfig(showPrintButton = true, maxPrintCount = 0, printReq = 0)

        val remainingPrints = (config.maxPrintCount - config.printReq).coerceAtLeast(0)
        val isButtonVisibleOnScreen = config.showPrintButton && (remainingPrints > 0)

        assertEquals(0, remainingPrints)
        assertFalse(
            "Print button is hidden on CaptureScreen when maxPrintCount is 0 even if showPrintButton is true",
            isButtonVisibleOnScreen,
        )
    }

    @Test
    fun testCaptureScreenPrintButtonVisibilityConditionWhenPrintLimitReached() {
        val config = AppConfig(showPrintButton = true, maxPrintCount = 5, printReq = 5)

        val remainingPrints = (config.maxPrintCount - config.printReq).coerceAtLeast(0)
        val isButtonVisibleOnScreen = config.showPrintButton && (remainingPrints > 0)

        assertEquals(0, remainingPrints)
        assertFalse(
            "Print button turns off on CaptureScreen once maxPrintCount is reached",
            isButtonVisibleOnScreen,
        )
    }

    @Test
    fun testSessionDoesNotResetShowPrintButtonOnRecomposition() {
        val initialConfig = AppConfig(showPrintButton = false)
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        assertFalse(session.showPrintButton)

        // User toggles showPrintButton to true
        session.showPrintButton = true

        // Simulate recomposition calling getOrCreateSession with the saved DataStore config (showPrintButton = false)
        val sessionOnRecompose = ConfigSessionManager.getOrCreateSession(initialConfig)

        assertTrue(
            "Session should maintain showPrintButton = true after recomposition query",
            sessionOnRecompose.showPrintButton
        )
        assertTrue(
            "Session should retain hasChanges = true",
            sessionOnRecompose.hasChanges()
        )
    }
}
