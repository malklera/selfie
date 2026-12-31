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
class AllowMultipleCopiesTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        ConfigSessionManager.resetForTesting()
        configDataStore.saveConfig(AppConfig(allowMultipleCopies = true, showPrintButton = true, maxPrintCount = 10, printReq = 0))
    }

    @After
    fun tearDown() = runTest {
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testAllowMultipleCopiesToggleInSession() {
        val initialConfig = AppConfig(allowMultipleCopies = true)
        val session = ConfigSessionState(initialConfig, initialTemplateId = 1, defaultResKey = null)

        assertTrue(session.allowMultipleCopies)
        assertFalse(session.hasChanges())

        // User toggles allow multiple copies to false
        session.allowMultipleCopies = false
        assertTrue("Session should indicate changes when allowMultipleCopies is toggled", session.hasChanges())
        assertFalse("toAppConfig() should reflect allowMultipleCopies = false", session.toAppConfig().allowMultipleCopies)

        // User toggles back to true
        session.allowMultipleCopies = true
        assertTrue("Session should reflect true state when toggled back", session.allowMultipleCopies)
        assertFalse("Session should indicate no changes when toggled back to initial value", session.hasChanges())
        assertTrue("toAppConfig() should reflect true state", session.toAppConfig().allowMultipleCopies)
    }

    @Test
    fun testAllowMultipleCopiesSaveAndLoadRoundTrip() = runTest {
        val initialConfig = configDataStore.appConfigFlow.first()
        assertTrue(initialConfig.allowMultipleCopies)

        val session = ConfigSessionManager.getOrCreateSession(initialConfig)
        session.allowMultipleCopies = false

        // Save updated config
        val updatedConfig = session.toAppConfig()
        configDataStore.saveConfig(updatedConfig)
        session.isSaved = true

        val loadedConfig = configDataStore.appConfigFlow.first()
        assertFalse(
            "DataStore should retain allowMultipleCopies = false after save",
            loadedConfig.allowMultipleCopies,
        )
    }

    @Test
    fun testAllowMultipleCopiesOffSendsOneCopyAndDecrementsCounter() = runTest {
        val config = AppConfig(allowMultipleCopies = false, showPrintButton = true, maxPrintCount = 10, printReq = 0)
        configDataStore.saveConfig(config)

        // Evaluate copies to send via production app logic when allowMultipleCopies is false
        val copiesToSend = config.determineCopiesToPrint(requestedCopies = 3)
        assertEquals(1, copiesToSend)

        configDataStore.incrementPrintReq(copiesToSend)

        val updatedConfig = configDataStore.appConfigFlow.first()

        assertEquals(1, updatedConfig.printReq)
        assertEquals(9, updatedConfig.remainingPrints)
    }

    @Test
    fun testAllowMultipleCopiesOnSendsRequestedCopies() = runTest {
        val config = AppConfig(allowMultipleCopies = true, showPrintButton = true, maxPrintCount = 10, printReq = 0)
        configDataStore.saveConfig(config)

        val copiesToSend = config.determineCopiesToPrint(requestedCopies = 3)
        assertEquals(3, copiesToSend)

        configDataStore.incrementPrintReq(copiesToSend)

        val updatedConfig = configDataStore.appConfigFlow.first()

        assertEquals(3, updatedConfig.printReq)
        assertEquals(7, updatedConfig.remainingPrints)
    }
}
