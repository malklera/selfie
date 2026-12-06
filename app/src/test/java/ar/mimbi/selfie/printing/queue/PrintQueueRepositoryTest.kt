package ar.mimbi.selfie.printing.queue

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.dataStore
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.printing.model.*
import ar.mimbi.selfie.printing.template.DefaultTemplates
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrintQueueRepositoryTest {

    private lateinit var context: Context
    private lateinit var database: AppDatabase
    private lateinit var configDataStore: ConfigDataStore
    private lateinit var repository: PrintQueueRepository

    @Before
    fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        val dsFile1 = File(context.filesDir, "datastore/settings.preferences_pb")
        if (dsFile1.exists()) dsFile1.delete()
        val dsFile2 = File(context.noBackupFilesDir, "datastore/settings.preferences_pb")
        if (dsFile2.exists()) dsFile2.delete()

        context.dataStore.edit { it.clear() }

        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        configDataStore = ConfigDataStore(context)
        repository = PrintQueueRepository(database, configDataStore)
    }

    @After
    fun tearDown() {
        database.close()
    }

    // ==========================================
    // Active Template Tests
    // ==========================================

    @Test
    fun testGetActiveTemplateReturnsDefaultWhenNotSet() = runBlocking {
        val activeTemplate = repository.getActiveTemplate()
        assertNotNull(activeTemplate)
        assertEquals(DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.id, activeTemplate.id)
    }

    @Test
    fun testSetActiveTemplateAndGetActiveTemplateFlow() = runBlocking {
        val newTemplate = DefaultTemplates.TEMPLATE_DOUBLE_STRIP
        repository.setActiveTemplate(newTemplate.id)

        val currentActive = repository.getActiveTemplate()
        assertEquals(newTemplate.id, currentActive.id)

        val flowTemplate = repository.getActiveTemplateFlow().first()
        assertEquals(newTemplate.id, flowTemplate.id)
    }

    @Test
    fun testSetActiveTemplateIgnoresInvalidId() = runBlocking {
        val initialActive = repository.getActiveTemplate()
        repository.setActiveTemplate(99999) // Invalid template ID
        val activeAfter = repository.getActiveTemplate()
        assertEquals(initialActive.id, activeAfter.id)
    }

    // ==========================================
    // Enqueue Photos Tests
    // ==========================================

    @Test
    fun testEnqueuePhotosSingleCopyCreatesIncompletePage() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS // slotCount = 4
        val photoUri = "file:///photo1.jpg"

        val itemIds = repository.enqueuePhotos(template, photoUri, copies = 1)
        assertEquals(1, itemIds.size)

        val pages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, pages.size)

        val page = pages.first()
        assertEquals(PrintPageStatus.INCOMPLETE, page.status)
        assertEquals(1, page.pageNumber)
        assertEquals(4, page.slotCount)
        assertEquals(1, page.items.size)

        val item = page.items.first()
        assertEquals(photoUri, item.photoUri)
        assertEquals(0, item.slotIndex)
        assertEquals(1L, item.sequence)
        assertEquals(PrintItemStatus.PENDING, item.status)

        // Verify template snapshot was saved
        val snapshot = page.getTemplateSnapshot()
        assertNotNull(snapshot)
        assertEquals(template.id, snapshot?.id)
    }

    @Test
    fun testEnqueuePhotosFillsPageToReadyStatus() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS // slotCount = 4
        val photoUri = "file:///photo.jpg"

        val itemIds = repository.enqueuePhotos(template, photoUri, copies = 4)
        assertEquals(4, itemIds.size)

        val pages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, pages.size)

        val page = pages.first()
        assertEquals(PrintPageStatus.READY, page.status)
        assertNotNull(page.readyAt)
        assertEquals(4, page.items.size)
        assertEquals(listOf(0, 1, 2, 3), page.items.map { it.slotIndex })
    }

    @Test
    fun testEnqueuePhotosMultipleCopiesSpanningPages() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS // slotCount = 4
        val photoUri = "file:///photo.jpg"

        // Enqueue 5 copies into a 4-slot template -> Page 1 (READY, 4 items), Page 2 (INCOMPLETE, 1 item)
        val itemIds = repository.enqueuePhotos(template, photoUri, copies = 5)
        assertEquals(5, itemIds.size)

        val pages = repository.getPagesByIds(listOf(1L, 2L))
        assertEquals(2, pages.size)

        val page1 = pages.find { it.id == 1L }!!
        assertEquals(PrintPageStatus.READY, page1.status)
        assertEquals(4, page1.items.size)

        val page2 = pages.find { it.id == 2L }!!
        assertEquals(PrintPageStatus.INCOMPLETE, page2.status)
        assertEquals(1, page2.items.size)

        // Verify global items sequence numbers are 1..5
        val allItems = page1.items + page2.items
        assertEquals(listOf(1L, 2L, 3L, 4L, 5L), allItems.map { it.sequence })
    }

    @Test
    fun testEnqueuePhotosAppendsToExistingIncompletePage() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 2)

        var pages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, pages.size)
        assertEquals(PrintPageStatus.INCOMPLETE, pages[0].status)
        assertEquals(2, pages[0].items.size)

        // Enqueue 1 more photo to same template
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 1)
        pages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, pages.size)
        assertEquals(PrintPageStatus.INCOMPLETE, pages[0].status)
        assertEquals(3, pages[0].items.size)

        // Enqueue 1 more photo to complete the page
        repository.enqueuePhotos(template, "file:///p3.jpg", copies = 1)
        pages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, pages.size)
        assertEquals(PrintPageStatus.READY, pages[0].status)
        assertEquals(4, pages[0].items.size)
    }

    // ==========================================
    // Status Mapping Tests
    // ==========================================

    @Test
    fun testUpdatePageStatusesMapsPageAndItemStatusesCorrectly() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 1)

        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        val statusMappings = listOf(
            PrintPageStatus.SENT to PrintItemStatus.SENT,
            PrintPageStatus.PRINTING to PrintItemStatus.PRINTING,
            PrintPageStatus.BLOCKED to PrintItemStatus.BLOCKED,
            PrintPageStatus.PRINTED to PrintItemStatus.PRINTED,
            PrintPageStatus.FAILED to PrintItemStatus.FAILED,
            PrintPageStatus.CANCELED to PrintItemStatus.CANCELED,
            PrintPageStatus.READY to PrintItemStatus.PENDING,
            PrintPageStatus.INCOMPLETE to PrintItemStatus.PENDING,
        )

        for ((pageStatus, expectedItemStatus) in statusMappings) {
            repository.updatePageStatuses(listOf(pageId), pageStatus, "Test message: ${pageStatus.name}")

            val page = repository.getPagesByIds(listOf(pageId)).first()
            assertEquals(pageStatus, page.status)
            assertEquals("Test message: ${pageStatus.name}", page.statusMessage)
            val item = page.items.first()
            assertEquals(expectedItemStatus, item.status)
        }
    }

    @Test
    fun testUpdatePageSentJobSetsSentStatusAndJobId() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 1)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.updatePageSentJob(listOf(pageId), jobId = "job_abc_123")

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertEquals(PrintPageStatus.SENT, page.status)
        assertEquals("job_abc_123", page.lastPrintJobId)
        assertEquals(PrintItemStatus.SENT, page.items.first().status)
    }

    @Test
    fun testUpdatePagesPrintedSetsPrintedAtAndStatus() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 1)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        val printTime = System.currentTimeMillis()
        repository.updatePagesPrinted(listOf(pageId), printedAt = printTime)

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertEquals(PrintPageStatus.PRINTED, page.status)
        assertEquals(printTime, page.printedAt)
        assertEquals(PrintItemStatus.PRINTED, page.items.first().status)
    }

    @Test
    fun testMarkPageWasPartialSetsFlagAndReadyStatus() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 1) // INCOMPLETE
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.markPageWasPartial(pageId)

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertTrue(page.wasPartial)
        assertEquals(PrintPageStatus.READY, page.status)
    }

    @Test
    fun testDeletePagesRemovesPageAndItems() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 2)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.deletePages(listOf(pageId))

        val pages = repository.getPagesByFilterFlow(null).first()
        assertTrue(pages.isEmpty())
    }

    @Test
    fun testClearPrintedPagesDeletesOnlyPrintedPages() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///photo1.jpg", copies = 1) // Page 1 READY (id = 1)
        repository.enqueuePhotos(template, "file:///photo2.jpg", copies = 1) // Page 2 READY (id = 2)

        val allPages = repository.getPagesByFilterFlow(null).first()
        val printedPage = allPages.find { it.id == 1L }!!
        val readyPage = allPages.find { it.id == 2L }!!

        repository.updatePagesPrinted(listOf(printedPage.id))

        repository.clearPrintedPages()

        val remainingPages = repository.getPagesByFilterFlow(null).first()
        assertEquals(1, remainingPages.size)
        assertEquals(readyPage.id, remainingPages.first().id)
        assertEquals(PrintPageStatus.READY, remainingPages.first().status)
    }

    @Test
    fun testClearQueueDeletesAllPagesAndItems() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 4)
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 2)

        repository.clearQueue()

        val pages = repository.getPagesByFilterFlow(null).first()
        assertTrue(pages.isEmpty())
    }

    // ==========================================
    // Queue Counts Tests
    // ==========================================

    @Test
    fun testGetQueueCountsFlowCalculatesCorrectStatusCounts() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE

        // Create pages in different statuses
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 1) // Page 1 (id=1) READY
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 1) // Page 2 (id=2) READY
        repository.enqueuePhotos(template, "file:///p3.jpg", copies = 1) // Page 3 (id=3) READY
        repository.enqueuePhotos(template, "file:///p4.jpg", copies = 1) // Page 4 (id=4) READY

        val t4 = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(t4, "file:///p5.jpg", copies = 1) // Page 5 (id=5) INCOMPLETE (1/4)

        repository.updatePagesPrinted(listOf(1L))
        repository.updatePageStatuses(listOf(2L), PrintPageStatus.FAILED)
        repository.updatePageStatuses(listOf(3L), PrintPageStatus.CANCELED)

        // Now we have:
        // 1 PRINTED (page id 1)
        // 1 FAILED (page id 2)
        // 1 CANCELED (page id 3)
        // 1 READY (page id 4)
        // 1 INCOMPLETE (page id 5)
        // Total = 5

        val counts = repository.getQueueCountsFlow().first()
        assertEquals(5, counts.total)
        assertEquals(1, counts.ready)
        assertEquals(1, counts.incomplete)
        assertEquals(1, counts.printed)
        assertEquals(2, counts.failed) // FAILED + CANCELED
    }

    // ==========================================
    // Queue Filter Flow & Query Tests
    // ==========================================

    @Test
    fun testGetPagesByFilterFlowReturnsFilteredStatusPages() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 1) // Page 1 (id=1) READY
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 1) // Page 2 (id=2) READY
        repository.enqueuePhotos(template, "file:///p3.jpg", copies = 1) // Page 3 (id=3) READY

        val t4 = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(t4, "file:///p4.jpg", copies = 1) // Page 4 (id=4) INCOMPLETE

        repository.updatePagesPrinted(listOf(1L))
        repository.updatePageStatuses(listOf(2L), PrintPageStatus.FAILED)

        val readyPages = repository.getPagesByFilterFlow("READY").first()
        assertEquals(1, readyPages.size)
        assertEquals(3L, readyPages.first().id)

        val incompletePages = repository.getPagesByFilterFlow("INCOMPLETE").first()
        assertEquals(1, incompletePages.size)
        assertEquals(4L, incompletePages.first().id)

        val printedPages = repository.getPagesByFilterFlow("PRINTED").first()
        assertEquals(1, printedPages.size)
        assertEquals(1L, printedPages.first().id)

        val failedPages = repository.getPagesByFilterFlow("FAILED").first()
        assertEquals(1, failedPages.size)
        assertEquals(2L, failedPages.first().id)
    }

    @Test
    fun testGetAllReadyPagesAndGetFailedOrCanceledPages() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 1) // id=1
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 1) // id=2
        repository.enqueuePhotos(template, "file:///p3.jpg", copies = 1) // id=3

        repository.updatePageStatuses(listOf(1L), PrintPageStatus.FAILED)
        repository.updatePageStatuses(listOf(2L), PrintPageStatus.CANCELED)

        val readyPages = repository.getAllReadyPages()
        assertEquals(1, readyPages.size)
        assertEquals(3L, readyPages.first().id)

        val failedOrCanceled = repository.getFailedOrCanceledPages()
        assertEquals(2, failedOrCanceled.size)
        assertTrue(failedOrCanceled.map { it.id }.containsAll(listOf(1L, 2L)))
    }

    // ==========================================
    // Sync Sent Jobs Tests
    // ==========================================

    @Test
    fun testSyncSentJobsWithPurgedJobIdMarksAsPrinted() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 1)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.updatePageSentJob(listOf(pageId), jobId = "purged_job_123")

        // Sync without active Android print manager (job is no longer active in printJobs list)
        repository.syncSentJobs()

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertEquals(PrintPageStatus.PRINTED, page.status)
        assertNotNull(page.printedAt)
    }

    @Test
    fun testSyncSentJobsWithoutJobIdResetsToReadyOrIncomplete() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 4) // Full page (4/4, id=1)
        repository.enqueuePhotos(template, "file:///photo2.jpg", copies = 1) // Incomplete page (1/4, id=2)

        // Set status to SENT without lastPrintJobId
        repository.updatePageStatuses(listOf(1L, 2L), PrintPageStatus.SENT)

        repository.syncSentJobs()

        val fullPageAfter = repository.getPagesByIds(listOf(1L)).first()
        assertEquals(PrintPageStatus.READY, fullPageAfter.status)

        val incompletePageAfter = repository.getPagesByIds(listOf(2L)).first()
        assertEquals(PrintPageStatus.INCOMPLETE, incompletePageAfter.status)
    }

    @Test
    fun testSyncSentJobsWithoutJobIdResetsPartialPageToReady() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///photo.jpg", copies = 1)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.markPageWasPartial(pageId) // sets wasPartial = true, READY
        repository.updatePageStatuses(listOf(pageId), PrintPageStatus.SENT) // status SENT, lastPrintJobId null

        repository.syncSentJobs()

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertEquals(PrintPageStatus.READY, page.status)
    }

    // ==========================================
    // Reset In-Flight Pages Tests
    // ==========================================

    @Test
    fun testResetInFlightPagesResetsPrintingPagesToReadyOrIncomplete() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 4) // Full page (id=1)
        repository.enqueuePhotos(template, "file:///p2.jpg", copies = 2) // Incomplete page (id=2)

        repository.updatePageStatuses(listOf(1L, 2L), PrintPageStatus.PRINTING)

        repository.resetInFlightPagesToReadyOrIncomplete()

        val fullPageAfter = repository.getPagesByIds(listOf(1L)).first()
        assertEquals(PrintPageStatus.READY, fullPageAfter.status)
        assertEquals(PrintItemStatus.PENDING, fullPageAfter.items.first().status)

        val incompletePageAfter = repository.getPagesByIds(listOf(2L)).first()
        assertEquals(PrintPageStatus.INCOMPLETE, incompletePageAfter.status)
        assertEquals(PrintItemStatus.PENDING, incompletePageAfter.items.first().status)
    }

    @Test
    fun testResetInFlightPagesResetsPartialPrintingPageToReady() = runBlocking {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.enqueuePhotos(template, "file:///p1.jpg", copies = 1)
        val pageId = repository.getPagesByFilterFlow(null).first().first().id

        repository.markPageWasPartial(pageId)
        repository.updatePageStatuses(listOf(pageId), PrintPageStatus.PRINTING)

        repository.resetInFlightPagesToReadyOrIncomplete()

        val page = repository.getPagesByIds(listOf(pageId)).first()
        assertEquals(PrintPageStatus.READY, page.status)
        assertEquals(PrintItemStatus.PENDING, page.items.first().status)
    }
}
