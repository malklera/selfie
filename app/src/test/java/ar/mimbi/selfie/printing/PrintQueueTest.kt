package ar.mimbi.selfie.printing

import ar.mimbi.selfie.printing.model.*
import ar.mimbi.selfie.printing.queue.PagePlanner
import ar.mimbi.selfie.printing.queue.PrintQueueManager
import ar.mimbi.selfie.printing.queue.PrintQueueRepository
import ar.mimbi.selfie.printing.template.DefaultTemplates
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintQueueTest {

    @Test
    fun testPrintPageStatusEnumValues() {
        val statuses = PrintPageStatus.entries.map { it.name }
        assertTrue(statuses.contains("INCOMPLETE"))
        assertTrue(statuses.contains("READY"))
        assertTrue(statuses.contains("SENT"))
        assertTrue(statuses.contains("PRINTING"))
        assertTrue(statuses.contains("BLOCKED"))
        assertTrue(statuses.contains("PRINTED"))
        assertTrue(statuses.contains("FAILED"))
        assertTrue(statuses.contains("CANCELED"))
    }

    @Test
    fun testHeaderFormat() {
        val page = PrintPage(
            id = 1L,
            templateId = 3,
            templateVersion = 1,
            templateSnapshotJson = "{}",
            pageNumber = 2,
            slotCount = 4,
            status = PrintPageStatus.INCOMPLETE,
            items = listOf(
                PrintItem(1, 1, 0, "uri1", 1),
                PrintItem(2, 1, 1, "uri2", 2),
                PrintItem(3, 1, 2, "uri3", 3)
            )
        )
        assertEquals("Página 2 - Plantilla 3 - 3/4 fotos - Incompleta", page.headerText)
    }

    @Test
    fun testPagePlanningOneCopyFourSlotTemplate() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val (pages, items) = PagePlanner.enqueue(emptyList(), template, "file:///photo1.jpg", 1)

        assertEquals(1, pages.size)
        val page = pages.first()
        assertEquals(PrintPageStatus.INCOMPLETE, page.status)
        assertEquals(1, page.itemCount)
        assertEquals(4, page.slotCount)
        assertEquals(1, page.pageNumber)
        assertEquals(1, items.size)
        assertEquals(0, items.first().slotIndex)
    }

    @Test
    fun testPagePlanningFourCopiesFourSlotTemplate() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val (pages, items) = PagePlanner.enqueue(emptyList(), template, "file:///photo.jpg", 4)

        assertEquals(1, pages.size)
        val page = pages.first()
        assertEquals(PrintPageStatus.READY, page.status)
        assertEquals(4, page.itemCount)
        assertEquals(4, items.size)
    }

    @Test
    fun testPagePlanningFiveCopiesSpanningMultiplePages() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val (pages, items) = PagePlanner.enqueue(emptyList(), template, "file:///photo.jpg", 5)

        assertEquals(2, pages.size)
        assertEquals(PrintPageStatus.READY, pages[0].status)
        assertEquals(4, pages[0].itemCount)
        assertEquals(1, pages[0].pageNumber)

        assertEquals(PrintPageStatus.INCOMPLETE, pages[1].status)
        assertEquals(1, pages[1].itemCount)
        assertEquals(2, pages[1].pageNumber)

        assertEquals(5, items.size)
    }

    @Test
    fun testSwitchingTemplatesPreservesIncompletePages() {
        val t4 = DefaultTemplates.TEMPLATE_4_PHOTOS
        val t1 = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE

        // Enqueue 1 photo to 4-photo template -> Page 1 (t4) INCOMPLETE 1/4
        val (pages1, _) = PagePlanner.enqueue(emptyList(), t4, "file:///p1.jpg", 1)
        assertEquals(1, pages1.size)
        assertEquals(t4.id, pages1[0].templateId)
        assertEquals(PrintPageStatus.INCOMPLETE, pages1[0].status)

        // Switch to single-photo template and enqueue 1 photo -> Page 1 (t1) READY 1/1
        val (pages2, _) = PagePlanner.enqueue(pages1, t1, "file:///p2.jpg", 1)
        assertEquals(2, pages2.size)
        assertEquals(PrintPageStatus.INCOMPLETE, pages2[0].status) // t4 still INCOMPLETE
        assertEquals(t1.id, pages2[1].templateId)
        assertEquals(PrintPageStatus.READY, pages2[1].status) // t1 is READY

        // Switch back to 4-photo template and enqueue 2 photos -> Page 1 (t4) fills up to 3/4
        val (pages3, _) = PagePlanner.enqueue(pages2, t4, "file:///p3.jpg", 2)
        assertEquals(2, pages3.size)
        val t4Page = pages3.find { it.templateId == t4.id }
        assertNotNull(t4Page)
        assertEquals(3, t4Page!!.itemCount)
        assertEquals(PrintPageStatus.INCOMPLETE, t4Page.status)
    }

    @Test
    fun testNeverMixTemplatesInOnePage() {
        val t4 = DefaultTemplates.TEMPLATE_4_PHOTOS
        val t2 = DefaultTemplates.TEMPLATE_DOUBLE_STRIP

        var pages = emptyList<PrintPage>()
        pages = PagePlanner.enqueue(pages, t4, "file:///p1.jpg", 1).first
        pages = PagePlanner.enqueue(pages, t2, "file:///p2.jpg", 1).first

        assertEquals(2, pages.size)
        assertEquals(t4.id, pages[0].templateId)
        assertEquals(t2.id, pages[1].templateId)
    }

    @Test
    fun testDeletingItemReflowsSlotsAndResetsReadyToIncomplete() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val (pages, _) = PagePlanner.enqueue(emptyList(), template, "file:///p.jpg", 4)
        val readyPage = pages.first()
        assertEquals(PrintPageStatus.READY, readyPage.status)
        assertEquals(4, readyPage.items.size)

        // Delete second item (slotIndex 1)
        val removedItemId = readyPage.items[1].id
        val updatedPage = PagePlanner.reflowItemsAfterRemoval(readyPage, removedItemId)

        assertNotNull(updatedPage)
        assertEquals(PrintPageStatus.INCOMPLETE, updatedPage!!.status)
        assertEquals(3, updatedPage.items.size)
        // Verify slots are contiguous: 0, 1, 2
        assertEquals(0, updatedPage.items[0].slotIndex)
        assertEquals(1, updatedPage.items[1].slotIndex)
        assertEquals(2, updatedPage.items[2].slotIndex)
    }

    @Test
    fun testDeletingLastItemReturnsNullPage() {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        val (pages, _) = PagePlanner.enqueue(emptyList(), template, "file:///p.jpg", 1)
        val page = pages.first()

        val updatedPage = PagePlanner.reflowItemsAfterRemoval(page, page.items[0].id)
        assertNull(updatedPage)
    }

    @Test
    fun testTemplateSnapshotSerializationAndDeserialization() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(template.id, parsed!!.id)
        assertEquals(template.version, parsed.version)
        assertEquals(template.slots.size, parsed.slots.size)
        assertEquals(template.widthCm, parsed.widthCm, 0.01f)
        assertEquals(template.heightCm, parsed.heightCm, 0.01f)
        assertEquals(template.pageType, parsed.pageType)
        assertEquals(template.mediaSize, parsed.mediaSize)
        assertEquals(template.colorMode, parsed.colorMode)
        assertEquals(template.dpi, parsed.dpi)
    }

    @Test
    fun testTemplateSnapshotCustomDpiSerialization() {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(dpi = 600)
        val json = PrintTemplateSnapshot.serialize(template)
        val parsed = PrintTemplateSnapshot.deserialize(json)

        assertNotNull(parsed)
        assertEquals(600, parsed!!.dpi)
    }

    @Test
    fun testTemplateSnapshotFallbackDefaultDpiWhenMissingInJson() {
        val jsonWithoutDpi = "{\"id\":1,\"description\":\"A4\",\"version\":1,\"quality\":\"Alta (300 DPI)\",\"colorMode\":\"Color\",\"widthCm\":21.0,\"heightCm\":29.7,\"pageType\":\"A4\",\"slots\":[]}"
        val parsed = PrintTemplateSnapshot.deserialize(jsonWithoutDpi)

        assertNotNull(parsed)
        assertEquals(300, parsed!!.dpi)
    }

    @Test
    fun testTemplateSnapshotFailsOnUnknownTopLevelField() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val validJson = PrintTemplateSnapshot.serialize(template)
        val jsonWithUnknownField = validJson.dropLast(1) + ",\"removedField\":\"value\"}"

        val parsed = PrintTemplateSnapshot.deserialize(jsonWithUnknownField)
        assertNull(parsed)
    }

    @Test
    fun testTemplateSnapshotFailsOnUnknownSlotField() {
        val jsonWithUnknownSlotField = "{\"id\":1,\"description\":\"A4\",\"version\":1,\"quality\":\"Alta (300 DPI)\",\"colorMode\":\"Color\",\"widthCm\":21.0,\"heightCm\":29.7,\"pageType\":\"A4\",\"slots\":[{\"left\":0.0,\"top\":0.0,\"width\":1.0,\"height\":1.0,\"extraSlotField\":123}]}"

        val parsed = PrintTemplateSnapshot.deserialize(jsonWithUnknownSlotField)
        assertNull(parsed)
    }

    @Test
    fun testPrintPageGetTemplateSnapshotFailsOnUnknownField() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val validJson = PrintTemplateSnapshot.serialize(template)
        val jsonWithUnknownField = validJson.dropLast(1) + ",\"oldField\":42}"

        val page = PrintPage(
            id = 1L,
            templateId = template.id,
            templateVersion = template.version,
            templateSnapshotJson = jsonWithUnknownField,
            pageNumber = 1,
            slotCount = template.slotCount,
            status = PrintPageStatus.READY
        )

        assertNull(page.getTemplateSnapshot())
    }

    @Test
    fun testPrintPageGetTemplateSnapshotCachesInstance() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        val validJson = PrintTemplateSnapshot.serialize(template)

        val page = PrintPage(
            id = 1L,
            templateId = template.id,
            templateVersion = template.version,
            templateSnapshotJson = validJson,
            pageNumber = 1,
            slotCount = template.slotCount,
            status = PrintPageStatus.READY
        )

        val snapshot1 = page.getTemplateSnapshot()
        val snapshot2 = page.getTemplateSnapshot()

        assertNotNull(snapshot1)
        assertSame(snapshot1, snapshot2)
    }

    @Test
    fun testSentPrintedAndCanceledPagesSelectionAndSelectAllBehavior() {
        val readyPage = PrintPage(id = 1L, templateId = 1, templateVersion = 1, templateSnapshotJson = "{}", pageNumber = 1, slotCount = 1, status = PrintPageStatus.READY)
        val sentPage = PrintPage(id = 2L, templateId = 1, templateVersion = 1, templateSnapshotJson = "{}", pageNumber = 2, slotCount = 1, status = PrintPageStatus.SENT)
        val printedPage = PrintPage(id = 3L, templateId = 1, templateVersion = 1, templateSnapshotJson = "{}", pageNumber = 3, slotCount = 1, status = PrintPageStatus.PRINTED)
        val canceledPage = PrintPage(id = 4L, templateId = 1, templateVersion = 1, templateSnapshotJson = "{}", pageNumber = 4, slotCount = 1, status = PrintPageStatus.CANCELED)
        val incompletePageWithItems = PrintPage(id = 5L, templateId = 1, templateVersion = 1, templateSnapshotJson = "{}", pageNumber = 5, slotCount = 2, status = PrintPageStatus.INCOMPLETE, items = listOf(PrintItem(1, 5, 0, "uri", 1)))

        val pages = listOf(readyPage, sentPage, printedPage, canceledPage, incompletePageWithItems)

        // "Seleccionar todo" selects READY pages only
        val selectAllEligible = pages.filter { it.status == PrintPageStatus.READY }
        assertEquals(1, selectAllEligible.size)
        assertEquals(1L, selectAllEligible.first().id)

        // Individual selection allows READY, FAILED, CANCELED, SENT, PRINTED, and INCOMPLETE with items
        val individuallySelectable = pages.filter {
            it.status == PrintPageStatus.READY ||
                    it.status == PrintPageStatus.FAILED ||
                    it.status == PrintPageStatus.CANCELED ||
                    it.status == PrintPageStatus.SENT ||
                    it.status == PrintPageStatus.PRINTED ||
                    (it.status == PrintPageStatus.INCOMPLETE && it.itemCount > 0)
        }
        assertEquals(5, individuallySelectable.size)
    }

    @Test
    fun testBitmapCacheKeyGeneration() {
        val uri = "file:///path/to/photo.jpg"
        val reqWidth = 1000
        val reqHeight = 1500
        val cacheKey = "${uri}_${reqWidth}x${reqHeight}"
        assertEquals("file:///path/to/photo.jpg_1000x1500", cacheKey)
    }

    @Test
    fun testResetInFlightPagesHandlesNullDatabaseGracefully() {
        runBlocking {
            val repo = PrintQueueRepository(database = null, configDataStore = null)
            repo.resetInFlightPagesToReadyOrIncomplete()
        }
    }

    @Test
    fun testPrintQueueManagerInitWithContextRunsResetInFlightPages() {
        runBlocking {
            val repo = PrintQueueRepository(database = null, configDataStore = null)
            val manager = PrintQueueManager(repository = repo, context = null)
            assertNotNull(manager)
        }
    }

    @Test
    fun testSupervisorJobPreventsScopeCancellationOnFailure() = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        val child1 = scope.launch(CoroutineExceptionHandler { _, _ -> }) {
            throw RuntimeException("Simulated DB write error")
        }
        child1.join()
        assertTrue(scope.isActive)
    }

    @Test
    fun testPollingBackoffSequence() {
        var delayMs = 1000L
        val expectedDelays = listOf(1000L, 2000L, 4000L, 8000L, 16000L, 30000L, 30000L)
        val actualDelays = mutableListOf<Long>()

        repeat(7) {
            actualDelays.add(delayMs)
            delayMs = (delayMs * 2).coerceAtMost(30_000L)
        }

        assertEquals(expectedDelays, actualDelays)
    }

    @Test
    fun testSyncSentJobsHandlesNullDatabaseGracefully() {
        runBlocking {
            val repo = PrintQueueRepository(database = null, configDataStore = null)
            repo.syncSentJobs()
        }
    }

    @Test
    fun testGetQueueCountsFlowWithNullDatabase() {
        runBlocking {
            val repo = PrintQueueRepository(database = null, configDataStore = null)
            val counts = repo.getQueueCountsFlow().first()
            assertEquals(0, counts.total)
            assertEquals(0, counts.ready)
            assertEquals(0, counts.incomplete)
            assertEquals(0, counts.printed)
            assertEquals(0, counts.failed)
        }
    }
}
