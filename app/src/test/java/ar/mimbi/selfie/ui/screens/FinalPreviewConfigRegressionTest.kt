package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinalPreviewConfigRegressionTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        configDataStore.saveConfig(AppConfig(printReq = 1, showPrintButton = true))
    }

    @After
    fun tearDown() = runTest {
        // Cleanup data store state
    }

    @Test
    fun testResetPrintedCounterFromFinalPreviewPreservesZeroOnReentry() = runTest {
        // 1. App is in final preview screen with print button visible and print counter at 1.
        val currentConfig = configDataStore.appConfigFlow.first()
        assertEquals(1, currentConfig.printReq)

        // 2. User enters config screen from final preview screen
        val session1 = ConfigSessionState(
            initialConfig = currentConfig,
            initialTemplateId = 1,
            defaultResKey = null,
        )
        assertEquals(1, session1.printReq)

        // 3. User resets printed counter in config screen to 0
        session1.printReq = 0
        session1.wasResetToZero = true

        // 4. User saves configuration
        val savedConfig = session1.toAppConfig()
        assertEquals(0, savedConfig.printReq)

        // Simulate save flow as launched in MainActivity when saving config:
        // scope.launch { configDataStore.saveConfig(newConfig) }
        // session1.isSaved = true
        // configSession = null
        val testScope = TestScope(UnconfinedTestDispatcher(testScheduler))
        testScope.launch {
            configDataStore.saveConfig(savedConfig)
        }
        session1.isSaved = true

        // 5. User immediately re-enters config screen from final preview screen
        // (UI passes currentConfig which had printReq = 1 before async save propagates)
        val configAtReentry = currentConfig
        val session2 = ConfigSessionState(
            initialConfig = configAtReentry,
            initialTemplateId = 1,
            defaultResKey = null,
        )

        // 6. The printed counter on re-entering config should stay at 0
        assertEquals(
            "Expected printed counter to stay at 0 when re-entering config screen after reset and save from final preview",
            0,
            session2.printReq,
        )
    }
}
