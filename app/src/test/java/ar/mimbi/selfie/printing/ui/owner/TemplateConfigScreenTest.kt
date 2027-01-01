package ar.mimbi.selfie.printing.ui.owner

import android.content.Context
import android.content.res.Configuration
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.R
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.AppLanguage
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.printing.queue.PrintQueueManager
import ar.mimbi.selfie.printing.queue.PrintQueueRepository
import ar.mimbi.selfie.printing.template.DefaultTemplates
import ar.mimbi.selfie.ui.components.AppLanguageProvider
import kotlinx.coroutines.flow.first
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
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TemplateConfigScreenTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var context: Context
    private lateinit var configDataStore: ConfigDataStore
    private lateinit var database: AppDatabase
    private lateinit var repository: PrintQueueRepository
    private lateinit var queueManager: PrintQueueManager
    private lateinit var initialConfig: AppConfig
    private lateinit var session: ConfigSessionState

    private fun getLocalizedContext(appLanguage: AppLanguage = session.appLanguage): Context {
        val locale = Locale.forLanguageTag(appLanguage.code)
        val config = Configuration(context.resources.configuration)
        config.setLocale(locale)
        return context.createConfigurationContext(config)
    }

    @Before
    fun setUp() = runTest {
        context = ApplicationProvider.getApplicationContext()
        configDataStore = ConfigDataStore(context)
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = PrintQueueRepository(database, configDataStore)
        queueManager = PrintQueueManager(repository, context = context)
        ConfigSessionManager.resetForTesting()

        // Start with default Template 1
        queueManager.setActiveTemplate(DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.id)

        initialConfig = AppConfig(appLanguage = AppLanguage.SPANISH)
        configDataStore.saveConfig(initialConfig)
        session = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1, defaultResKey = null)
    }

    @After
    fun tearDown() {
        database.close()
        ConfigSessionManager.resetForTesting()
    }

    @Test
    fun testSelectingTemplateUpdatesQueueManagerAndRepositoryImmediately() = runTest {
        val localizedContext = getLocalizedContext()

        // Render TemplateConfigScreen
        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                TemplateConfigScreen(
                    queueManager = queueManager,
                    session = session,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        // Verify initial state is Template 1
        assertEquals(1, repository.getActiveTemplate().id)
        assertEquals(1, queueManager.activeTemplateFlow.first().id)

        val template3Title = localizedContext.getString(R.string.template_config_template_title, 3)

        // Scroll to and click Template 3 in TemplateConfigScreen using resource-derived string
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText(template3Title))
        composeTestRule.onNodeWithText(template3Title).performClick()
        composeTestRule.waitForIdle()

        // Assert PrintQueueManager / Repository / DataStore updated to Template 3 immediately
        assertEquals(3, repository.getActiveTemplate().id)
        assertEquals(3, queueManager.activeTemplateFlow.first().id)
        assertEquals(3, session.selectedTemplateId)
    }

    @Test
    fun testTemplateSelectionUpdatesQueueManagementScreenAndEnqueueingFromSameSource() = runTest {
        val localizedContext = getLocalizedContext()
        var currentScreen by mutableStateOf("template_config")

        // Render TemplateConfigScreen initially, with ability to navigate/switch to QueueManagementScreen
        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                when (currentScreen) {
                    "template_config" -> TemplateConfigScreen(
                        queueManager = queueManager,
                        session = session,
                        onBack = {}
                    )
                    "queue_management" -> QueueManagementScreen(
                        queueManager = queueManager,
                        onBack = {}
                    )
                }
            }
        }
        composeTestRule.waitForIdle()

        val template2Title = localizedContext.getString(R.string.template_config_template_title, 2)
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText(template2Title))
        composeTestRule.onNodeWithText(template2Title).performClick()
        composeTestRule.waitForIdle()

        // Verify repository active template is Template 2
        val activeTemplate = repository.getActiveTemplate()
        assertEquals(2, activeTemplate.id)

        // Switch to QueueManagementScreen to verify UI syncing of active template
        currentScreen = "queue_management"
        composeTestRule.waitForIdle()

        val expectedBannerText = localizedContext.getString(R.string.queue_mgmt_active_template, 2)
        composeTestRule.onNodeWithText(expectedBannerText).assertIsDisplayed()

        // Enqueue a photo and verify the generated page has templateId 2
        val pageIds = queueManager.enqueuePhoto("file:///test/photo.jpg", 1)
        assertTrue("Enqueued photo pageIds should not be empty", pageIds.isNotEmpty())
        assertEquals(1, pageIds.size)

        val pages = repository.getPagesByIds(pageIds)
        assertEquals(1, pages.size)
        assertEquals(2, pages[0].templateId)
    }

    @Test
    fun testTopBarBackClickTriggersOnBackCallback() = runTest {
        val localizedContext = getLocalizedContext()
        var backClicked = false

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                TemplateConfigScreen(
                    queueManager = queueManager,
                    session = session,
                    onBack = { backClicked = true }
                )
            }
        }
        composeTestRule.waitForIdle()

        val backDesc = localizedContext.getString(R.string.btn_back)
        composeTestRule.onNodeWithContentDescription(backDesc).performClick()

        assertTrue("onBack callback should be triggered when top bar back button is clicked", backClicked)
    }

    @Test
    fun testSessionStateHasChangesAndDiscardBehavior() = runTest {
        val localizedContext = getLocalizedContext()

        // Initially no changes in session
        assertFalse(session.hasChanges())
        assertEquals(1, session.selectedTemplateId)

        composeTestRule.setContent {
            AppLanguageProvider(appLanguage = session.appLanguage) {
                TemplateConfigScreen(
                    queueManager = queueManager,
                    session = session,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        val template3Title = localizedContext.getString(R.string.template_config_template_title, 3)
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText(template3Title))
        composeTestRule.onNodeWithText(template3Title).performClick()
        composeTestRule.waitForIdle()

        // Verify session state flags unsaved changes
        assertEquals(3, session.selectedTemplateId)
        assertTrue("Session should report unsaved changes after selecting a new template", session.hasChanges())

        // Simulate discarding session (re-creating session from unchanged initialConfig without saving)
        ConfigSessionManager.resetForTesting()
        queueManager.setActiveTemplate(1)
        val freshSession = ConfigSessionManager.getOrCreateSession(initialConfig, templateId = 1, defaultResKey = null)

        assertEquals(1, freshSession.selectedTemplateId)
        assertFalse("Fresh session after discard should have no unsaved changes", freshSession.hasChanges())
        assertEquals(1, repository.getActiveTemplate().id)
    }
}


