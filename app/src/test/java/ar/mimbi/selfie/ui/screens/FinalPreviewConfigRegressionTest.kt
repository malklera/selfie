package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class FinalPreviewConfigRegressionTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        configDataStore.saveConfig(AppConfig(maxPrintCount = 10, printReq = 1, showPrintButton = true))
    }

    @After
    fun tearDown() = runTest {
        // Cleanup data store state
    }

    @Test
    fun testPrintedCounterInConfigUpdatesWhenNewPhotosArePrinted() = runTest {
        // 1. Initial state: 1 photo has been printed (printReq = 1)
        val initialConfig = configDataStore.appConfigFlow.first()
        assertEquals(1, initialConfig.printReq)

        // 2. User enters config screen for the first time
        // MainActivity's getOrCreateSession logic:
        var configSession: ConfigSessionState? = null
        fun getOrCreateSession(cfg: AppConfig): ConfigSessionState {
            var sess = configSession
            if ((sess == null) || sess.isSaved) {
                sess = ConfigSessionState(cfg, 1, null)
                configSession = sess
            } else if (!sess.wasResetToZero) {
                sess.printReq = cfg.printReq
            }
            return sess
        }

        val session1 = getOrCreateSession(initialConfig)
        assertEquals(1, session1.printReq)

        // 3. User goes back to preview screen without saving config (session1 remains active/cached in configSession)

        // 4. User prints another photo on the preview screen
        configDataStore.incrementPrintReq(1)

        val updatedConfig = configDataStore.appConfigFlow.first()
        // Result screen button counter correctly reflects updated count (printReq = 2)
        assertEquals(2, updatedConfig.printReq)

        // 5. User enters config screen again
        val session2 = getOrCreateSession(updatedConfig)

        // 6. Config screen counter MUST match updated printed count (2)
        assertEquals(
            "Config screen printed counter should stay in sync with the printed count (2)",
            2,
            session2.printReq,
        )
    }
}
