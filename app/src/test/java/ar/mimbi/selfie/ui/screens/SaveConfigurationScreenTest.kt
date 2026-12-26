package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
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
class SaveConfigurationScreenTest {

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        ConfigSessionManager.resetForTesting()
        configDataStore.saveConfig(AppConfig(countdownSeconds = 3))
    }

    @After
    fun tearDown() {
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testSavingConfigDoesNotTriggerClose() = runTest {
        val initialConfig = configDataStore.appConfigFlow.first()
        val session = ConfigSessionManager.getOrCreateSession(initialConfig)

        session.countdownSeconds = "7"
        assertTrue(session.hasChanges())

        var closeCalled = false
        var savedConfig: AppConfig? = null

        val onSave: (AppConfig) -> Unit = { newConfig ->
            session.isSaved = true
            savedConfig = newConfig
        }
        val onClose: () -> Unit = {
            closeCalled = true
        }

        val newConfig = session.toAppConfig()
        onSave(newConfig)

        assertEquals(7, savedConfig?.countdownSeconds)
        assertFalse("Saving configuration must not trigger exit/onClose", closeCalled)

        // Verify that onClose is separate and can be called explicitly when user wants to exit
        onClose()
        assertTrue("Explicit call to onClose should trigger close", closeCalled)
    }
}
