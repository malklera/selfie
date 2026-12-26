package ar.mimbi.selfie.printing.ui.owner

import android.content.Context
import androidx.compose.ui.test.hasScrollToKeyAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.AppConfig
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ConfigSessionManager
import ar.mimbi.selfie.data.ConfigSessionState
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.printing.queue.PrintQueueManager
import ar.mimbi.selfie.printing.queue.PrintQueueRepository
import ar.mimbi.selfie.printing.template.DefaultTemplates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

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
    private lateinit var session: ConfigSessionState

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

        val initialConfig = AppConfig(appLanguage = ar.mimbi.selfie.data.AppLanguage.SPANISH)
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
        // Render TemplateConfigScreen
        composeTestRule.setContent {
            ar.mimbi.selfie.ui.components.AppLanguageProvider(appLanguage = session.appLanguage) {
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

        // Scroll to and click Template 3 ("Plantilla 3") in TemplateConfigScreen
        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText("Plantilla 3"))
        composeTestRule.onNodeWithText("Plantilla 3").performClick()
        composeTestRule.waitForIdle()

        // Assert PrintQueueManager / Repository / DataStore updated to Template 3 immediately
        assertEquals(3, repository.getActiveTemplate().id)
        assertEquals(3, queueManager.activeTemplateFlow.first().id)
        assertEquals(3, session.selectedTemplateId)
    }

    @Test
    fun testTemplateSelectionUpdatesQueueManagementScreenAndEnqueueingFromSameSource() = runTest {
        // Render TemplateConfigScreen and click Plantilla 2
        composeTestRule.setContent {
            ar.mimbi.selfie.ui.components.AppLanguageProvider(appLanguage = session.appLanguage) {
                TemplateConfigScreen(
                    queueManager = queueManager,
                    session = session,
                    onBack = {}
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNode(hasScrollToKeyAction()).performScrollToNode(hasText("Plantilla 2"))
        composeTestRule.onNodeWithText("Plantilla 2").performClick()
        composeTestRule.waitForIdle()

        // Verify repository active template is Template 2
        val activeTemplate = repository.getActiveTemplate()
        assertEquals(2, activeTemplate.id)

        // Enqueue a photo and verify the generated page has templateId 2
        val pageIds = queueManager.enqueuePhoto("file:///test/photo.jpg", 1)
        assertNotNull(pageIds)

        val pages = repository.getPagesByIds(pageIds)
        assertEquals(1, pages.size)
        assertEquals(2, pages[0].templateId)
    }
}
