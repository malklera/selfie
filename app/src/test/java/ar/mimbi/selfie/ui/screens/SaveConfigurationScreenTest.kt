package ar.mimbi.selfie.ui.screens

import android.content.Context
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.R
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.ui.components.AppLanguageProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SaveConfigurationScreenTest {

    @get:Rule
    val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore
    private lateinit var initialConfig: AppConfig
    private lateinit var session: ConfigSessionState

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        ConfigSessionManager.resetForTesting()
        initialConfig = AppConfig(countdownSeconds = 3)
        configDataStore.saveConfig(initialConfig)
        session = ConfigSessionManager.getOrCreateSession(initialConfig)
    }

    @After
    fun tearDown() {
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testSavingConfigViaUiPersistsDataAndDoesNotTriggerClose() = runTest {
        // Modify session configuration
        session.countdownSeconds = "7"
        assertTrue(session.hasChanges())

        var closeCalled = false
        var savedConfig: AppConfig? = null

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                ConfigurationScreen(
                    initialConfig = initialConfig,
                    session = session,
                    onSave = { newConfig ->
                        session.isSaved = true
                        savedConfig = newConfig
                        runBlocking {
                            configDataStore.saveConfig(newConfig)
                        }
                    },
                    onClose = {
                        closeCalled = true
                    },
                    onNavigateToErrorHistory = {},
                )
            }
        }
        composeTestRule.waitForIdle()

        // Click the real Save control in TopAppBar
        composeTestRule
            .onNodeWithContentDescription(context.getString(R.string.btn_save))
            .performClick()
        composeTestRule.waitForIdle()

        // Verify data was persisted to DataStore
        val persistedConfig = configDataStore.appConfigFlow.first()
        assertEquals(7, persistedConfig.countdownSeconds)
        assertEquals(7, savedConfig?.countdownSeconds)

        // Verify that onClose was NOT called
        assertFalse("Saving configuration via UI must not trigger exit/onClose", closeCalled)
        assertTrue("Session should be marked as saved", session.isSaved)
        assertFalse("Session should no longer have unsaved changes", session.hasChanges())
    }

    @Test
    fun testExitAndDiscardPathWhenDirty() = runTest {
        // Modify session configuration so it has unsaved changes
        session.countdownSeconds = "9"
        assertTrue(session.hasChanges())

        var closeCalled = false
        var saveCalled = false

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                ConfigurationScreen(
                    initialConfig = initialConfig,
                    session = session,
                    onSave = { newConfig ->
                        saveCalled = true
                        session.isSaved = true
                        runBlocking {
                            configDataStore.saveConfig(newConfig)
                        }
                    },
                    onClose = {
                        closeCalled = true
                    },
                    onNavigateToErrorHistory = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Click the real Close control in TopAppBar
        composeTestRule
            .onNodeWithContentDescription(context.getString(R.string.btn_close))
            .performClick()
        composeTestRule.waitForIdle()

        // Close should not be triggered immediately; unsaved changes dialog should appear
        assertFalse("onClose should not be called immediately when session is dirty", closeCalled)
        composeTestRule
            .onNodeWithText(context.getString(R.string.config_unsaved_changes_title))
            .assertIsDisplayed()

        // Click Discard in the dialog
        composeTestRule
            .onNodeWithText(context.getString(R.string.btn_discard))
            .performClick()
        composeTestRule.waitForIdle()

        // Verify onClose IS called, save IS NOT called, and DataStore retains initial value
        assertTrue("onClose must be called after discarding unsaved changes", closeCalled)
        assertFalse("onSave must not be called when discarding unsaved changes", saveCalled)

        val persistedConfig = configDataStore.appConfigFlow.first()
        assertEquals("DataStore must retain original value on discard", 3, persistedConfig.countdownSeconds)
    }

    @Test
    fun testSaveFailurePathDoesNotCloseAndLeavesDataUnchanged() = runTest {
        session.countdownSeconds = "5"
        assertTrue(session.hasChanges())

        var closeCalled = false
        var saveAttempted = false

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                ConfigurationScreen(
                    initialConfig = initialConfig,
                    session = session,
                    onSave = { _ ->
                        saveAttempted = true
                        throw IllegalStateException("Save failed due to storage exception")
                    },
                    onClose = {
                        closeCalled = true
                    },
                    onNavigateToErrorHistory = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Click Save button and catch the thrown exception
        val result = runCatching {
            composeTestRule
                .onNodeWithContentDescription(context.getString(R.string.btn_save))
                .performClick()
        }
        composeTestRule.waitForIdle()

        assertTrue("Save attempt should have thrown exception", result.isFailure)
        assertTrue("Save must be attempted when Save control is clicked", saveAttempted)
        assertFalse("onClose must not be called on save failure", closeCalled)

        // Verify original config in DataStore was not updated
        val persistedConfig = configDataStore.appConfigFlow.first()
        assertEquals("DataStore must retain original value on save failure", 3, persistedConfig.countdownSeconds)
    }

    @Test
    fun testCleanExitWhenNotDirtyCallsOnCloseImmediately() = runTest {
        assertFalse(session.hasChanges())

        var closeCalled = false
        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                ConfigurationScreen(
                    initialConfig = initialConfig,
                    session = session,
                    onSave = {},
                    onClose = { closeCalled = true },
                    onNavigateToErrorHistory = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule
            .onNodeWithContentDescription(context.getString(R.string.btn_close))
            .performClick()
        composeTestRule.waitForIdle()

        assertTrue("onClose should be called immediately when screen is not dirty", closeCalled)
        composeTestRule
            .onNodeWithText(context.getString(R.string.config_unsaved_changes_title))
            .assertDoesNotExist()
    }
}
