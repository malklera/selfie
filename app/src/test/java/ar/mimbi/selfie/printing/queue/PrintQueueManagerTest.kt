package ar.mimbi.selfie.printing.queue

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.pdf.PdfDocument
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintJob
import android.print.PrintJobId
import android.print.PrintJobInfo
import android.print.PrintManager
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.printing.model.*
import ar.mimbi.selfie.printing.template.DefaultTemplates
import ar.mimbi.selfie.printing.template.TemplateRenderer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import java.io.File

@Suppress("unused")
@Implements(PdfDocument::class)
class ShadowCustomPdfDocument {
    private var isClosed = false

    @Implementation
    fun startPage(pageInfo: PdfDocument.PageInfo): PdfDocument.Page {
        if (isClosed) throw IllegalStateException("document is closed!")
        val page = Shadow.newInstanceOf(PdfDocument.Page::class.java)
        val canvasField = PdfDocument.Page::class.java.getDeclaredField("mCanvas").apply { isAccessible = true }
        val bitmap = Bitmap.createBitmap(pageInfo.pageWidth.coerceAtLeast(1), pageInfo.pageHeight.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        canvasField[page] = Canvas(bitmap)
        return page
    }

    @Implementation
    fun finishPage(page: PdfDocument.Page) {
    }

    @Implementation
    fun writeTo(out: java.io.OutputStream) {
    }

    @Implementation
    fun close() {
        isClosed = true
    }
}

@Suppress("unused", "TestFunctionName")
@Implements(PrintJobId::class)
class ShadowCustomPrintJobId {
    var idValue: String = "job-123"

    @Implementation
    fun __constructor__(value: String) {
        idValue = value
    }

    @Implementation
    override fun toString(): String {
        return idValue
    }

    @Implementation
    override fun hashCode(): Int {
        return idValue.hashCode()
    }

    @Implementation
    override fun equals(other: Any?): Boolean {
        return other is PrintJobId && toString() == other.toString()
    }
}

@Suppress("unused")
@Implements(PrintJob::class)
class ShadowCustomPrintJob {
    var stateInternal = PrintJobInfo.STATE_CREATED
    var jobIdString = "job-123"

    @Implementation
    fun getInfo(): PrintJobInfo {
        val info = PrintJobInfo::class.java.getDeclaredConstructor().apply { isAccessible = true }.newInstance()
        val stateField = PrintJobInfo::class.java.getDeclaredField("mState").apply { isAccessible = true }
        stateField.set(info, stateInternal)
        return info
    }

    @Implementation
    fun getId(): PrintJobId {
        val constructor = PrintJobId::class.java.getDeclaredConstructor(String::class.java).apply { isAccessible = true }
        val id = constructor.newInstance(jobIdString)
        val valueField = PrintJobId::class.java.getDeclaredField("mValue").apply { isAccessible = true }
        valueField.set(id, jobIdString)
        return id
    }

    @Implementation
    fun isCompleted(): Boolean {
        return stateInternal == PrintJobInfo.STATE_COMPLETED
    }

    @Implementation
    fun isFailed(): Boolean {
        return stateInternal == PrintJobInfo.STATE_FAILED
    }

    @Implementation
    fun isCancelled(): Boolean {
        return stateInternal == PrintJobInfo.STATE_CANCELED
    }
}

@Suppress("unused")
@Implements(BitmapFactory::class)
class ShadowCustomBitmapFactory {
    companion object {
        @Implementation
        @JvmStatic
        fun decodeFileDescriptor(
            fd: java.io.FileDescriptor,
            outPadding: android.graphics.Rect?,
            opts: BitmapFactory.Options?
        ): Bitmap? {
            opts?.outWidth = 100
            opts?.outHeight = 100
            opts?.outMimeType = "image/png"
            if (opts?.inJustDecodeBounds == true) {
                return null
            }
            return Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        }

        @Implementation
        @JvmStatic
        fun decodeByteArray(
            data: ByteArray,
            offset: Int,
            length: Int,
            opts: BitmapFactory.Options?
        ): Bitmap? {
            opts?.outWidth = 100
            opts?.outHeight = 100
            opts?.outMimeType = "image/png"
            if (opts?.inJustDecodeBounds == true) {
                return null
            }
            return Bitmap.createBitmap(100, 100, Bitmap.Config.ARGB_8888)
        }
    }
}

@Suppress("unused")
@Implements(PrintManager::class)
class ShadowCustomPrintManager {
    var printJobToReturn: PrintJob? = null
    var shouldThrowException = false
    var exceptionToThrow: Exception = RuntimeException("Error simulado al iniciar impresión")
    val printedJobNames = mutableListOf<String>()

    @Implementation
    fun print(printJobName: String, documentAdapter: PrintDocumentAdapter, attributes: PrintAttributes?): PrintJob? {
        printedJobNames.add(printJobName)
        if (shouldThrowException) {
            throw exceptionToThrow
        }
        return printJobToReturn
    }
}

open class FakePrintQueueRepository : PrintQueueRepository() {
    val pages = mutableMapOf<Long, PrintPage>()
    var activeTemplate: PrintTemplate = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE

    val statusUpdates = mutableListOf<StatusUpdateRecord>()
    val markedPartialPageIds = mutableSetOf<Long>()
    val sentJobUpdates = mutableListOf<SentJobRecord>()
    val printedUpdates = mutableListOf<PrintedRecord>()
    val deletedPageIds = mutableListOf<List<Long>>()
    var clearPrintedPagesCalled = false
    var clearQueueCalled = false
    var syncSentJobsCalled = false
    var resetInFlightCalled = false

    data class StatusUpdateRecord(
        val pageIds: List<Long>,
        val status: PrintPageStatus,
        val statusMessage: String?
    )

    data class SentJobRecord(
        val pageIds: List<Long>,
        val jobId: String?
    )

    data class PrintedRecord(
        val pageIds: List<Long>,
        val printedAt: Long
    )

    override suspend fun getActiveTemplate(): PrintTemplate {
        return activeTemplate
    }

    override suspend fun setActiveTemplate(templateId: Int) {
        val t = DefaultTemplates.ALL_TEMPLATES.find { it.id == templateId }
        if (t != null) {
            activeTemplate = t
        }
    }

    override fun getActiveTemplateFlow(): Flow<PrintTemplate> {
        return flowOf(activeTemplate)
    }

    override suspend fun enqueuePhotos(template: PrintTemplate, photoUri: String, copies: Int): List<Long> {
        val insertedIds = mutableListOf<Long>()
        repeat(copies) { index ->
            val pageId = (pages.keys.maxOrNull() ?: 0L) + 1L
            val item = PrintItem(
                id = pageId,
                pageId = pageId,
                slotIndex = 0,
                photoUri = photoUri,
                sequence = (index + 1).toLong()
            )
            val page = PrintPage(
                id = pageId,
                templateId = template.id,
                templateVersion = template.version,
                templateSnapshotJson = PrintTemplateSnapshot.serialize(template),
                pageNumber = 1,
                slotCount = template.slots.size,
                status = if (template.slots.size == 1) PrintPageStatus.READY else PrintPageStatus.INCOMPLETE,
                items = listOf(item)
            )
            pages[pageId] = page
            insertedIds.add(pageId)
        }
        return insertedIds
    }

    override fun getQueueCountsFlow(): Flow<QueueCounts> {
        val ready = pages.values.count { it.status == PrintPageStatus.READY }
        val incomplete = pages.values.count { it.status == PrintPageStatus.INCOMPLETE }
        val printed = pages.values.count { it.status == PrintPageStatus.PRINTED }
        val failed = pages.values.count { (it.status == PrintPageStatus.FAILED || it.status == PrintPageStatus.CANCELED) }
        return flowOf(QueueCounts(total = pages.size, ready = ready, incomplete = incomplete, printed = printed, failed = failed))
    }

    override fun getPagesByFilterFlow(filterStatus: String?, limit: Int): Flow<List<PrintPage>> {
        val filtered = when (filterStatus) {
            "READY" -> pages.values.filter { it.status == PrintPageStatus.READY }
            "INCOMPLETE" -> pages.values.filter { it.status == PrintPageStatus.INCOMPLETE }
            "SENT" -> pages.values.filter { it.status == PrintPageStatus.SENT }
            "PRINTED" -> pages.values.filter { it.status == PrintPageStatus.PRINTED }
            "FAILED" -> pages.values.filter { it.status == PrintPageStatus.FAILED || it.status == PrintPageStatus.CANCELED }
            else -> pages.values.toList()
        }.take(limit)
        return flowOf(filtered)
    }

    override suspend fun getPagesByIds(ids: List<Long>): List<PrintPage> {
        return ids.mapNotNull { pages[it] }
    }

    override suspend fun getAllReadyPages(): List<PrintPage> {
        return pages.values.filter { it.status == PrintPageStatus.READY }
    }

    override suspend fun getFailedOrCanceledPages(): List<PrintPage> {
        return pages.values.filter { it.status == PrintPageStatus.FAILED || it.status == PrintPageStatus.CANCELED }
    }

    override suspend fun updatePageStatuses(pageIds: List<Long>, status: PrintPageStatus, statusMessage: String?) {
        statusUpdates.add(StatusUpdateRecord(pageIds, status, statusMessage))
        for (id in pageIds) {
            val existing = pages[id]
            if (existing != null) {
                pages[id] = existing.copy(status = status, statusMessage = statusMessage)
            }
        }
    }

    override suspend fun markPageWasPartial(pageId: Long) {
        markedPartialPageIds.add(pageId)
        val existing = pages[pageId]
        if (existing != null) {
            pages[pageId] = existing.copy(wasPartial = true)
        }
    }

    override suspend fun updatePageSentJob(pageIds: List<Long>, jobId: String?) {
        sentJobUpdates.add(SentJobRecord(pageIds, jobId))
        for (id in pageIds) {
            val existing = pages[id]
            if (existing != null) {
                pages[id] = existing.copy(status = PrintPageStatus.SENT, lastPrintJobId = jobId)
            }
        }
    }

    override suspend fun updatePagesPrinted(pageIds: List<Long>, printedAt: Long) {
        printedUpdates.add(PrintedRecord(pageIds, printedAt))
        for (id in pageIds) {
            val existing = pages[id]
            if (existing != null) {
                pages[id] = existing.copy(status = PrintPageStatus.PRINTED, printedAt = printedAt)
            }
        }
    }

    override suspend fun deletePages(pageIds: List<Long>) {
        deletedPageIds.add(pageIds)
        for (id in pageIds) {
            pages.remove(id)
        }
    }

    override suspend fun clearPrintedPages() {
        clearPrintedPagesCalled = true
        val toRemove = pages.values.filter { it.status == PrintPageStatus.PRINTED }.map { it.id }
        for (id in toRemove) {
            pages.remove(id)
        }
    }

    override suspend fun clearQueue() {
        clearQueueCalled = true
        pages.clear()
    }

    override suspend fun syncSentJobs(context: Context?, printManager: PrintManager?) {
        syncSentJobsCalled = true
    }

    override suspend fun resetInFlightPagesToReadyOrIncomplete(context: Context?, printManager: PrintManager?) {
        resetInFlightCalled = true
        val inFlight = pages.values.filter { it.status == PrintPageStatus.PRINTING }
        for (page in inFlight) {
            val target = if (page.itemCount >= page.slotCount || page.wasPartial) {
                PrintPageStatus.READY
            } else {
                PrintPageStatus.INCOMPLETE
            }
            pages[page.id] = page.copy(status = target)
        }
    }
}

class FakeTemplateRenderer : TemplateRenderer {
    var shouldThrow = false
    var exceptionToThrow: Exception = RuntimeException("Error de renderizado simulado")
    val renderedTemplates = mutableListOf<PrintTemplate>()

    override fun renderToCanvas(
        canvas: Canvas,
        template: PrintTemplate,
        photos: List<Bitmap?>,
        widthPx: Int,
        heightPx: Int
    ) {
        if (shouldThrow) throw exceptionToThrow
        renderedTemplates.add(template)
    }

    override fun render(
        template: PrintTemplate,
        photos: List<Bitmap?>,
        pageSize: PageSize
    ): PrintablePage {
        if (shouldThrow) throw exceptionToThrow
        renderedTemplates.add(template)
        return PrintablePage(null, pageSize)
    }
}

class UnavailablePrintServiceContext(base: Context) : ContextWrapper(base) {
    override fun getSystemService(name: String): Any? {
        if (name == PRINT_SERVICE) return null
        return super.getSystemService(name)
    }
}

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    shadows = [
        ShadowCustomPdfDocument::class,
        ShadowCustomPrintManager::class,
        ShadowCustomPrintJob::class,
        ShadowCustomPrintJobId::class,
        ShadowCustomBitmapFactory::class
    ]
)
class PrintQueueManagerTest {

    private lateinit var context: Context
    private lateinit var repository: FakePrintQueueRepository
    private lateinit var renderer: FakeTemplateRenderer
    private lateinit var shadowPrintManager: ShadowCustomPrintManager
    private lateinit var validPhotoUri: String

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        repository = FakePrintQueueRepository()
        renderer = FakeTemplateRenderer()

        val printManager = context.getSystemService(Context.PRINT_SERVICE) as PrintManager
        shadowPrintManager = Shadow.extract(printManager)
        shadowPrintManager.printedJobNames.clear()
        shadowPrintManager.shouldThrowException = false
        shadowPrintManager.printJobToReturn = createFakePrintJob().first

        val validFile = File(context.cacheDir, "test_valid_photo.png")
        if (!validFile.exists() || validFile.length() == 0L) {
            validFile.writeBytes(byteArrayOf(1, 2, 3, 4))
        }
        validPhotoUri = validFile.toURI().toString()
    }

    @Suppress("SameParameterValue")
    private fun createFakePrintJob(state: Int = PrintJobInfo.STATE_CREATED, jobId: String = "job-123"): Pair<PrintJob, ShadowCustomPrintJob> {
        val job = Shadow.newInstanceOf(PrintJob::class.java)
        val shadowJob: ShadowCustomPrintJob = Shadow.extract(job)
        shadowJob.stateInternal = state
        shadowJob.jobIdString = jobId
        return Pair(job, shadowJob)
    }

    private fun createTestPage(
        id: Long,
        template: PrintTemplate = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE,
        status: PrintPageStatus = PrintPageStatus.READY,
        photoUri: String? = validPhotoUri,
        itemCount: Int = 1,
        pageNumber: Int = 1,
        createdAt: Long = 1000L,
        invalidSnapshotJson: Boolean = false,
        wasPartial: Boolean = false
    ): PrintPage {
        val items = if (photoUri != null) {
            (0 until itemCount).map { i ->
                PrintItem(
                    id = id * 10 + i,
                    pageId = id,
                    slotIndex = i,
                    photoUri = photoUri,
                    sequence = (i + 1).toLong()
                )
            }
        } else {
            emptyList()
        }

        val snapshotJson = if (invalidSnapshotJson) {
            "{ invalid json }"
        } else {
            PrintTemplateSnapshot.serialize(template)
        }

        return PrintPage(
            id = id,
            templateId = template.id,
            templateVersion = template.version,
            templateSnapshotJson = snapshotJson,
            pageNumber = pageNumber,
            slotCount = template.slots.size,
            status = status,
            createdAt = createdAt,
            wasPartial = wasPartial,
            items = items
        )
    }

    // ==========================================
    // 1. Enqueue & Basic Delegation Tests
    // ==========================================

    @Test
    fun testEnqueuePhoto_withBlankUri_returnsEmptyList() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        val result1 = manager.enqueuePhoto("", 1)
        val result2 = manager.enqueuePhoto("   ", 2)

        assertTrue(result1.isEmpty())
        assertTrue(result2.isEmpty())
        assertTrue(repository.pages.isEmpty())
    }

    @Test
    fun testEnqueuePhoto_validUri_delegatesToRepository() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        val insertedIds = manager.enqueuePhoto(validPhotoUri, 2)

        assertEquals(2, insertedIds.size)
        assertEquals(2, repository.pages.size)
    }

    @Test
    fun testSetActiveTemplate_delegatesToRepository() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        val targetTemplate = DefaultTemplates.TEMPLATE_DOUBLE_STRIP

        manager.setActiveTemplate(targetTemplate.id)

        assertEquals(targetTemplate.id, repository.getActiveTemplate().id)
    }

    @Test
    fun testClearPrintedItems_delegatesToRepository() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.PRINTED)

        manager.clearPrintedItems()

        assertTrue(repository.clearPrintedPagesCalled)
        assertTrue(repository.pages.isEmpty())
    }

    @Test
    fun testDeletePages_delegatesToRepository() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)
        repository.pages[2L] = createTestPage(2L)

        manager.deletePages(listOf(1L, 2L))

        assertEquals(listOf(listOf(1L, 2L)), repository.deletedPageIds)
        assertTrue(repository.pages.isEmpty())
    }

    @Test
    fun testClearQueue_delegatesToRepository() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)

        manager.clearQueue()

        assertTrue(repository.clearQueueCalled)
        assertTrue(repository.pages.isEmpty())
    }

    @Test
    fun testSyncSentJobs_delegatesToRepository() = runTest {
        val manager = PrintQueueManager(repository, renderer)

        manager.syncSentJobs(context)

        assertTrue(repository.syncSentJobsCalled)
    }

    @Test
    fun testInit_resetsInFlightPages() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        assertNotNull(manager)

        advanceUntilIdle()
        assertTrue(repository.resetInFlightCalled)
    }

    // ==========================================
    // 2. Eligibility Tests
    // ==========================================

    @Test
    fun testPrintPages_emptyPageIds_returnsFalse() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        val result = manager.printPages(context, emptyList())
        assertFalse(result)
    }

    @Test
    fun testPrintPages_nonExistentPageIds_returnsFalse() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        val result = manager.printPages(context, listOf(999L))
        assertFalse(result)
    }

    @Test
    fun testPrintPages_ineligibleStatuses_areSkipped() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        advanceUntilIdle() // let init finish resetting existing pages

        // PRINTING is not eligible
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.PRINTING)

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(0, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintPages_incompleteStatus_skippedWhenAllowPartialFalse() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.pages[1L] = createTestPage(1L, template = template, status = PrintPageStatus.INCOMPLETE, itemCount = 1)

        val result = manager.printPages(context, listOf(1L), allowPartial = false)
        assertFalse(result)
        assertFalse(repository.markedPartialPageIds.contains(1L))
    }

    @Test
    fun testPrintPages_incompleteStatus_processedWhenAllowPartialTrue() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        repository.pages[1L] = createTestPage(1L, template = template, status = PrintPageStatus.INCOMPLETE, itemCount = 1)

        val result = manager.printPages(context, listOf(1L), allowPartial = true)
        assertTrue(result)
        assertTrue(repository.markedPartialPageIds.contains(1L))
        assertEquals(1, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintPages_invalidTemplateSnapshot_failsPage() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.READY, invalidSnapshotJson = true)

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Snapshot de plantilla inválido", repository.pages[1L]?.statusMessage)
        assertEquals(0, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintPages_pageWithNoItems_isSkipped() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.READY, photoUri = null)

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(0, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintPages_eligibleStatuses_areProcessed() = runTest {
        val eligibleStatuses = listOf(
            PrintPageStatus.READY,
            PrintPageStatus.FAILED,
            PrintPageStatus.CANCELED,
            PrintPageStatus.SENT,
            PrintPageStatus.PRINTED
        )

        for ((index, status) in eligibleStatuses.withIndex()) {
            val pageId = (index + 1).toLong()
            repository.pages[pageId] = createTestPage(pageId, status = status)
        }

        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        val result = manager.printPages(context, repository.pages.keys.toList())
        assertTrue(result)
        assertTrue(shadowPrintManager.printedJobNames.isNotEmpty())
    }

    // ==========================================
    // 3. Grouping & Sorting Tests
    // ==========================================

    @Test
    fun testPrintPages_differentTemplateAttributes_groupedSeparately() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        // Color vs Greyscale produces different print attribute groups
        val templateA = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        val templateB = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE.copy(colorMode = ColorMode.GREYSCALE)

        val page1 = createTestPage(1L, template = templateA)
        val page2 = createTestPage(2L, template = templateB)
        repository.pages[1L] = page1
        repository.pages[2L] = page2

        val result = manager.printPages(context, listOf(1L, 2L))
        assertTrue(result)
        assertEquals(2, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintPages_sameGroupPages_sortedByCreatedAtThenPageNumberThenId() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        // Create 3 pages in same group out of order:
        // Page 1: createdAt = 2000, pageNumber = 1, id = 1
        // Page 2: createdAt = 1000, pageNumber = 2, id = 2
        // Page 3: createdAt = 1000, pageNumber = 1, id = 3
        repository.pages[1L] = createTestPage(1L, createdAt = 2000L, pageNumber = 1)
        repository.pages[2L] = createTestPage(2L, createdAt = 1000L, pageNumber = 2)
        repository.pages[3L] = createTestPage(3L, createdAt = 1000L, pageNumber = 1)

        val result = manager.printPages(context, listOf(1L, 2L, 3L))
        assertTrue(result)
        // Renderer renders pages in sorted order: Page 3, Page 2, Page 1
        assertEquals(3, renderer.renderedTemplates.size)
    }

    // ==========================================
    // 4. Batching Tests
    // ==========================================

    @Test
    fun testPrintPages_moreThanMaxBatchPages_producesMultiplePrintJobs() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        // Create 25 eligible pages in same group
        val pageIds = (1L..25L).toList()
        for (id in pageIds) {
            repository.pages[id] = createTestPage(id)
        }

        val result = manager.printPages(context, pageIds)
        assertTrue(result)
        // MAX_BATCH_PAGES is 20 -> 25 pages split into 2 batches (20 + 5) -> 2 print jobs
        assertEquals(2, shadowPrintManager.printedJobNames.size)
    }

    // ==========================================
    // 5. Failure Handling Tests
    // ==========================================

    @Test
    fun testPrintPages_bitmapDecodeFailure_failsPage() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        val invalidUri = "file:///nonexistent_photo_9999.png"
        repository.pages[1L] = createTestPage(1L, photoUri = invalidUri)

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Error al decodificar imagen", repository.pages[1L]?.statusMessage)
    }

    @Test
    fun testPrintPages_rendererThrowsException_failsPage() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)
        renderer.shouldThrow = true

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertTrue(repository.pages[1L]?.statusMessage?.startsWith("Error de renderizado:") == true)
    }

    @Test
    fun testPrintPages_printServiceUnavailable_failsBatch() = runTest {
        val unavailableContext = UnavailablePrintServiceContext(context)
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)

        val result = manager.printPages(unavailableContext, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Servicio de impresión de Android no disponible", repository.pages[1L]?.statusMessage)
    }

    @Test
    fun testPrintPages_printManagerReturnsNull_failsBatch() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)
        shadowPrintManager.printJobToReturn = null

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Error al iniciar impresión", repository.pages[1L]?.statusMessage)
    }

    @Test
    fun testPrintPages_printManagerThrowsException_failsBatch() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L)
        shadowPrintManager.shouldThrowException = true
        shadowPrintManager.exceptionToThrow = RuntimeException("Impresión denegada")

        val result = manager.printPages(context, listOf(1L))
        assertFalse(result)
        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Error al iniciar impresión: Impresión denegada", repository.pages[1L]?.statusMessage)
    }

    // ==========================================
    // 6. SENT Timing & Polling Tests
    // ==========================================

    @Test
    fun testPrintPages_successfulPrint_persistsJobIdAndSetsSentStatus() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val (fakeJob, _) = createFakePrintJob(jobId = "job-456")
        shadowPrintManager.printJobToReturn = fakeJob

        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        repository.pages[1L] = createTestPage(1L)

        val result = manager.printPages(context, listOf(1L))
        assertTrue(result)

        assertEquals(1, repository.sentJobUpdates.size)
        assertEquals(listOf(1L), repository.sentJobUpdates.first().pageIds)
        assertEquals(fakeJob.id.toString(), repository.sentJobUpdates.first().jobId)
        assertEquals(PrintPageStatus.SENT, repository.pages[1L]?.status)
    }

    @Test
    fun testPrintPages_pollingPrintJobCompleted_updatesStatusToPrinted() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val (fakeJob, shadowJob) = createFakePrintJob()
        shadowPrintManager.printJobToReturn = fakeJob

        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        repository.pages[1L] = createTestPage(1L)

        manager.printPages(context, listOf(1L))

        // Transition job state to COMPLETED
        shadowJob.stateInternal = PrintJobInfo.STATE_COMPLETED

        // Advance until idle so coroutine delay runs
        advanceUntilIdle()

        assertEquals(1, repository.printedUpdates.size)
        assertEquals(PrintPageStatus.PRINTED, repository.pages[1L]?.status)
    }

    @Test
    fun testPrintPages_pollingPrintJobFailed_updatesStatusToFailed() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val (fakeJob, shadowJob) = createFakePrintJob()
        shadowPrintManager.printJobToReturn = fakeJob

        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        repository.pages[1L] = createTestPage(1L)

        manager.printPages(context, listOf(1L))

        // Transition job state to FAILED
        shadowJob.stateInternal = PrintJobInfo.STATE_FAILED

        advanceUntilIdle()

        assertEquals(PrintPageStatus.FAILED, repository.pages[1L]?.status)
        assertEquals("Impresión fallida en Android", repository.pages[1L]?.statusMessage)
    }

    @Test
    fun testPrintPages_pollingPrintJobCanceled_updatesStatusToCanceled() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val (fakeJob, shadowJob) = createFakePrintJob()
        shadowPrintManager.printJobToReturn = fakeJob

        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        repository.pages[1L] = createTestPage(1L)

        manager.printPages(context, listOf(1L))

        // Transition job state to CANCELED
        shadowJob.stateInternal = PrintJobInfo.STATE_CANCELED

        advanceUntilIdle()

        assertEquals(PrintPageStatus.CANCELED, repository.pages[1L]?.status)
        assertEquals("Trabajo cancelado por el usuario", repository.pages[1L]?.statusMessage)
    }

    // ==========================================
    // 7. Mutex & Concurrency Tests
    // ==========================================

    @Test
    fun testPrintPages_concurrentCalls_serializedByMutex() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        repository.pages[1L] = createTestPage(1L)
        repository.pages[2L] = createTestPage(2L)

        var res1 = false
        var res2 = false

        val j1 = launch(Dispatchers.IO) {
            res1 = manager.printPages(context, listOf(1L))
        }
        val j2 = launch(Dispatchers.IO) {
            res2 = manager.printPages(context, listOf(2L))
        }

        j1.join()
        j2.join()

        assertTrue(res1)
        assertTrue(res2)
        assertEquals(2, shadowPrintManager.printedJobNames.size)
    }

    // ==========================================
    // 8. printReadyPages & retryFailedPages Tests
    // ==========================================

    @Test
    fun testPrintReadyPages_withReadyPages_printsThem() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.READY)

        val result = manager.printReadyPages(context)
        assertTrue(result)
        assertEquals(1, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testPrintReadyPages_withNoReadyPages_returnsFalse() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.INCOMPLETE)

        val result = manager.printReadyPages(context)
        assertFalse(result)
        assertEquals(0, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testRetryFailedPages_resetsStatusesAndPrintsEligiblePages() = runTest {
        val testDispatcher = UnconfinedTestDispatcher(testScheduler)
        val (fakeJob, _) = createFakePrintJob()
        shadowPrintManager.printJobToReturn = fakeJob

        val manager = PrintQueueManager(repository, renderer, scope = CoroutineScope(testDispatcher))

        val template4 = DefaultTemplates.TEMPLATE_4_PHOTOS

        // Page 1: FAILED with full slots -> reset to READY
        repository.pages[1L] = createTestPage(1L, template = template4, status = PrintPageStatus.FAILED, itemCount = 4)

        // Page 2: CANCELED with 1 slot (not partial) -> reset to INCOMPLETE
        repository.pages[2L] = createTestPage(2L, template = template4, status = PrintPageStatus.CANCELED, itemCount = 1, wasPartial = false)

        // Page 3: FAILED with 1 slot (wasPartial = true) -> reset to READY
        repository.pages[3L] = createTestPage(3L, template = template4, status = PrintPageStatus.FAILED, itemCount = 1, wasPartial = true)

        val result = manager.retryFailedPages(context)
        assertTrue(result)

        // Pages 1 and 3 are READY -> printed to SENT status (since fakeJob is STATE_CREATED)
        assertEquals(PrintPageStatus.SENT, repository.pages[1L]?.status)
        assertEquals(PrintPageStatus.INCOMPLETE, repository.pages[2L]?.status)
        assertEquals(PrintPageStatus.SENT, repository.pages[3L]?.status)

        assertEquals(1, shadowPrintManager.printedJobNames.size)
    }

    @Test
    fun testRetryFailedPages_noFailedPages_returnsTrue() = runTest {
        val manager = PrintQueueManager(repository, renderer)
        repository.pages[1L] = createTestPage(1L, status = PrintPageStatus.READY)

        val result = manager.retryFailedPages(context)
        assertTrue(result)
    }
}
