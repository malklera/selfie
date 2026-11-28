package ar.mimbi.selfie.printing.queue

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.pdf.PdfDocument
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintJobInfo
import android.print.PrintManager
import android.util.Log
import android.util.LruCache
import ar.mimbi.selfie.data.ErrorLogger
import ar.mimbi.selfie.printing.model.*
import ar.mimbi.selfie.printing.template.DefaultTemplateRenderer
import ar.mimbi.selfie.printing.template.DefaultTemplates
import ar.mimbi.selfie.printing.template.TemplateRenderer
import java.io.FileOutputStream
import kotlin.math.roundToInt
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ProcessLifecycleOwner

class PrintQueueManager(
    val repository: PrintQueueRepository,
    val renderer: TemplateRenderer = DefaultTemplateRenderer(),
    private val scope: CoroutineScope = CoroutineScope(Dispatchers.IO + SupervisorJob()),
    private val context: Context? = null
) {
    private val mutex = Mutex()

    companion object {
        private const val TAG = "PrintQueueManager"
        private const val MAX_BATCH_PAGES = 20
    }

    val allPagesFlow: Flow<List<PrintPage>> = repository.getAllPagesFlow()
    val queueCountsFlow: Flow<QueueCounts> = repository.getQueueCountsFlow()
    val activeTemplateFlow: Flow<PrintTemplate> = repository.getActiveTemplateFlow()

    fun getPagesByFilterFlow(filterStatus: String?, limit: Int = 100): Flow<List<PrintPage>> {
        return repository.getPagesByFilterFlow(filterStatus, limit)
    }

    init {
        scope.launch {
            repository.resetInFlightPagesToReadyOrIncomplete(context = context)
        }
    }

    /**
     * Enqueues photo copies assigned to the currently selected active template.
     * Does NOT trigger automatic printing or processQueue.
     */
    suspend fun enqueuePhoto(photoUri: String, copies: Int): List<Long> = withContext(Dispatchers.IO) {
        if (photoUri.isBlank()) {
            Log.w(TAG, "Refused to enqueue photo: photoUri is empty or blank")
            return@withContext emptyList()
        }
        val activeTemplate = repository.getActiveTemplate()
        val insertedIds = repository.enqueuePhotos(activeTemplate, photoUri, copies)
        Log.d(TAG, "Enqueued $copies copies for $photoUri with active template ${activeTemplate.id}")
        insertedIds
    }

    suspend fun setActiveTemplate(templateId: Int) {
        repository.setActiveTemplate(templateId)
    }

    suspend fun printReadyPages(context: Context): Boolean = withContext(Dispatchers.IO) {
        val readyPages = repository.getAllReadyPages()
        readyPages.isNotEmpty() && printPages(context, readyPages.map { it.id })
    }

    suspend fun retryFailedPages(context: Context): Boolean = withContext(Dispatchers.IO) {
        val failedPages = repository.getFailedOrCanceledPages()
        if (failedPages.isEmpty()) return@withContext true

        for (page in failedPages) {
            val targetStatus = if (page.itemCount >= page.slotCount || page.wasPartial) {
                PrintPageStatus.READY
            } else {
                PrintPageStatus.INCOMPLETE
            }
            repository.updatePageStatuses(listOf(page.id), targetStatus)
        }

        val pagesToPrint = repository.getAllReadyPages()
        pagesToPrint.isEmpty() || printPages(context, pagesToPrint.map { it.id })
    }

    suspend fun printPages(
        context: Context,
        pageIds: List<Long>,
        allowPartial: Boolean = false
    ): Boolean = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        if (pageIds.isEmpty()) return@withContext false

        mutex.withLock {
            val pagesToProcess = repository.getPagesByIds(pageIds)
            if (pagesToProcess.isEmpty()) return@withLock false

            val templateCache = mutableMapOf<Long, PrintTemplate>()
            val eligiblePages = mutableListOf<PrintPage>()

            for (page in pagesToProcess) {
                val isEligible = when (page.status) {
                    PrintPageStatus.READY, PrintPageStatus.FAILED, PrintPageStatus.CANCELED, PrintPageStatus.SENT, PrintPageStatus.PRINTED -> true
                    PrintPageStatus.INCOMPLETE -> allowPartial && page.items.isNotEmpty()
                    else -> false
                }

                if (!isEligible) continue

                if (page.status == PrintPageStatus.INCOMPLETE) {
                    repository.markPageWasPartial(page.id)
                }

                val template = page.getTemplateSnapshot()
                if (template == null) {
                    repository.updatePageStatuses(listOf(page.id), PrintPageStatus.FAILED, "Snapshot de plantilla inválido")
                    continue
                }

                if (page.items.isEmpty()) continue

                templateCache[page.id] = template
                eligiblePages.add(page)
            }

            if (eligiblePages.isEmpty()) return@withLock false

            // Group pages by compatible print attributes
            val groupedPages = eligiblePages.groupBy { page ->
                val template = templateCache[page.id] ?: page.getTemplateSnapshot()
                if (template != null) {
                    "${template.mediaSize.name}_${template.widthCm}_${template.heightCm}_${template.dpi}_${template.colorMode.name}"
                } else ""
            }

            var anyJobStarted = false

            // Byte-bounded cache for photos decoded during this print job
            val maxCacheMemory = (Runtime.getRuntime().maxMemory() / 4).toInt().coerceAtLeast(32 * 1024 * 1024)
            val bitmapCache = object : LruCache<String, Bitmap>(maxCacheMemory) {
                override fun sizeOf(key: String, value: Bitmap): Int {
                    return value.byteCount
                }
            }

            try {
                for ((_, groupPages) in groupedPages) {
                    if (groupPages.isEmpty()) continue

                    // Order deterministically: createdAt ASC, pageNumber ASC, id ASC
                    val sortedPages = groupPages.sortedWith(
                        compareBy<PrintPage> { it.createdAt }
                            .thenBy { it.pageNumber }
                            .thenBy { it.id }
                    )

                    // Process pages in bounded batches to bound PDF document memory footprint
                    val pageBatches = sortedPages.chunked(MAX_BATCH_PAGES)

                    for (pageBatch in pageBatches) {
                        val pdfDocument = PdfDocument()
                        val renderedPages = mutableListOf<PrintPage>()

                        for (page in pageBatch) {
                            val template = templateCache[page.id] ?: page.getTemplateSnapshot() ?: continue
                            val pdfWidth = (template.widthCm / 2.54f * 72f).roundToInt().coerceAtLeast(100)
                            val pdfHeight = (template.heightCm / 2.54f * 72f).roundToInt().coerceAtLeast(100)

                            val loadedBitmaps = mutableListOf<Bitmap?>()
                            var loadFailed = false

                            val sortedItems = page.items.sortedBy { it.slotIndex }

                            for ((_, _, slotIndex, photoUri) in sortedItems) {
                                val slot = template.slots.getOrNull(slotIndex)
                                val slotWidthPx = ((slot?.width ?: 1f) * PageSize().widthPx).roundToInt().coerceAtLeast(100)
                                val slotHeightPx = ((slot?.height ?: 1f) * PageSize().heightPx).roundToInt().coerceAtLeast(100)

                                val bitmap = decodeBitmapFromUri(appContext,
                                    photoUri, slotWidthPx, slotHeightPx, bitmapCache)
                                if (bitmap == null) {
                                    Log.e(TAG, "Failed to decode photo $photoUri for page ${page.id}")
                                    ErrorLogger.log("Failed to decode photo $photoUri for page ${page.id}")
                                    loadFailed = true
                                    break
                                }
                                loadedBitmaps.add(bitmap)
                            }

                            if (loadFailed) {
                                loadedBitmaps.clear()
                                repository.updatePageStatuses(listOf(page.id), PrintPageStatus.FAILED, "Error al decodificar imagen")
                                continue
                            }

                            try {
                                val pageInfo = PdfDocument.PageInfo.Builder(pdfWidth, pdfHeight, renderedPages.size + 1).create()
                                val pdfPage = pdfDocument.startPage(pageInfo)

                                renderer.renderToCanvas(pdfPage.canvas, template, loadedBitmaps, pdfWidth, pdfHeight)

                                pdfDocument.finishPage(pdfPage)
                                renderedPages.add(page)
                            } catch (e: Exception) {
                                Log.e(TAG, "Render failed for page ${page.id}: ${e.message}", e)
                                ErrorLogger.log("Render failed for page ${page.id}: ${e.message}")
                                repository.updatePageStatuses(listOf(page.id), PrintPageStatus.FAILED, "Error de renderizado: ${e.message}")
                            } finally {
                                loadedBitmaps.clear()
                            }
                        }

                        if (renderedPages.isEmpty()) {
                            try {
                                pdfDocument.close()
                            } catch (_: Exception) {}
                            continue
                        }

                        val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
                        if (printManager == null) {
                            try {
                                pdfDocument.close()
                            } catch (_: Exception) {}
                            repository.updatePageStatuses(renderedPages.map { it.id }, PrintPageStatus.FAILED, "Servicio de impresión de Android no disponible")
                            continue
                        }

                        val firstPage = renderedPages.firstOrNull()
                        val firstTemplate = (firstPage?.id?.let { templateCache[it] } ?: firstPage?.getTemplateSnapshot()) ?: DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
                        val isLandscape = firstTemplate.widthCm > firstTemplate.heightCm
                        val mediaSize = firstTemplate.mediaSize.toAndroidMediaSize(isLandscape)
                        val colorMode = firstTemplate.colorMode.toAndroidColorMode()

                        val resolutionDpi = firstTemplate.dpi
                        val printAttributes = PrintAttributes.Builder()
                            .setMediaSize(mediaSize)
                            .setColorMode(colorMode)
                            .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                            .setResolution(PrintAttributes.Resolution("res_id", "Default Resolution", resolutionDpi, resolutionDpi))
                            .build()

                        val jobName = "Impresión Selfie (${renderedPages.size} página(s))"
                        val adapter = PdfDocumentPrintAdapter(pdfDocument, renderedPages.size, jobName)

                        val renderedPageIds = renderedPages.map { it.id }

                        var printJobError: String? = null
                        val printJob = try {
                            printManager.print(jobName, adapter, printAttributes)
                        } catch (e: Exception) {
                            Log.e(TAG, "Error starting print job: ${e.message}", e)
                            ErrorLogger.log("Error starting print job: ${e.message}")
                            printJobError = "Error al iniciar impresión: ${e.message}"
                            null
                        }

                        if (printJob != null) {
                            anyJobStarted = true
                            val jobIdString = printJob.id.toString()
                            repository.updatePageSentJob(renderedPageIds, jobIdString)

                            scope.launch {
                                var waitedMs = 0L
                                var delayMs = 1000L
                                val maxWaitMs = 300_000L

                                while (waitedMs < maxWaitMs) {
                                    if (!isAppInForeground()) {
                                        Log.d(TAG, "Stopping print job polling for $jobIdString: app in background")
                                        break
                                    }

                                    delay(delayMs)
                                    waitedMs += delayMs

                                    if (!isAppInForeground()) {
                                        Log.d(TAG, "Stopping print job polling for $jobIdString: app went to background during delay")
                                        break
                                    }

                                    val info = printJob.info
                                    val state = info.state
                                    if (state == PrintJobInfo.STATE_COMPLETED) {
                                        repository.updatePagesPrinted(renderedPageIds)
                                        break
                                    } else if (state == PrintJobInfo.STATE_FAILED) {
                                        repository.updatePageStatuses(renderedPageIds, PrintPageStatus.FAILED, "Impresión fallida en Android")
                                        break
                                    } else if (state == PrintJobInfo.STATE_CANCELED) {
                                        repository.updatePageStatuses(renderedPageIds, PrintPageStatus.CANCELED, "Trabajo cancelado por el usuario")
                                        break
                                    }

                                    delayMs = (delayMs * 2).coerceAtMost(30_000L)
                                }
                            }
                        } else {
                            val failureMsg = printJobError ?: "Error al iniciar impresión"
                            repository.updatePageStatuses(renderedPageIds, PrintPageStatus.FAILED, failureMsg)
                            try {
                                pdfDocument.close()
                            } catch (_: Exception) {}
                        }
                    }
                }

                return@withLock anyJobStarted
            } finally {
                clearBitmapCache(bitmapCache)
            }
        }
    }

    private fun isAppInForeground(): Boolean {
        return try {
            ProcessLifecycleOwner.get().lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        } catch (_: Throwable) {
            true
        }
    }

    suspend fun clearPrintedItems() {
        repository.clearPrintedPages()
    }

    suspend fun deletePages(pageIds: List<Long>) {
        repository.deletePages(pageIds)
    }

    suspend fun clearQueue() {
        repository.clearQueue()
    }

    private fun clearBitmapCache(cache: LruCache<String, Bitmap>) {
        val snapshot = cache.snapshot()
        cache.evictAll()
        snapshot.values.forEach { bitmap ->
            if (!bitmap.isRecycled) {
                bitmap.recycle()
            }
        }
    }

    internal fun decodeBitmapFromUri(
        context: Context,
        uriString: String,
        reqWidth: Int,
        reqHeight: Int,
        cache: LruCache<String, Bitmap>? = null
    ): Bitmap? {
        val cacheKey = "${uriString}_${reqWidth}x$reqHeight"
        if (cache != null) {
            val cached = cache[cacheKey]
            if (cached != null && !cached.isRecycled) {
                return cached
            }
        }

        val bitmap = try {
            val uri = uriString.toUri()

            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                try {
                    val source = ImageDecoder.createSource(context.contentResolver, uri)
                    ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                        val sampleSize = calculateInSampleSizeFromSize(
                            info.size.width,
                            info.size.height,
                            reqWidth,
                            reqHeight
                        )
                        if (sampleSize > 1) {
                            decoder.setTargetSampleSize(sampleSize)
                        }
                        decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "ImageDecoder failed for $uriString, falling back to BitmapFactory: ${e.message}")
                    decodeWithBitmapFactory(context, uri, reqWidth, reqHeight)
                }
            } else {
                decodeWithBitmapFactory(context, uri, reqWidth, reqHeight)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error decoding bitmap from $uriString: ${e.message}")
            null
        }

        if (bitmap != null && cache != null) {
            cache.put(cacheKey, bitmap)
        }

        return bitmap
    }

    private fun decodeWithBitmapFactory(
        context: Context,
        uri: android.net.Uri,
        reqWidth: Int,
        reqHeight: Int
    ): Bitmap? {
        // Attempt 1: openFileDescriptor (opens single descriptor, seeks native side for 2nd pass)
        try {
            context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                val fd = pfd.fileDescriptor
                val options = BitmapFactory.Options().apply {
                    inJustDecodeBounds = true
                }
                BitmapFactory.decodeFileDescriptor(fd, null, options)
                if (options.outWidth > 0 && options.outHeight > 0) {
                    options.inSampleSize = calculateInSampleSizeFromSize(
                        options.outWidth,
                        options.outHeight,
                        reqWidth,
                        reqHeight
                    )
                    options.inJustDecodeBounds = false
                    return BitmapFactory.decodeFileDescriptor(fd, null, options)
                }
            }
        } catch (_: Exception) {
            // Fallback if openFileDescriptor is not supported for this URI
        }

        // Attempt 2: openInputStream (reads bytes once, decodes bounds + pixels from byte array in memory)
        return context.contentResolver.openInputStream(uri)?.use { input ->
            val bytes = input.readBytes()
            val options = BitmapFactory.Options().apply {
                inJustDecodeBounds = true
            }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
            options.inSampleSize = calculateInSampleSizeFromSize(
                options.outWidth,
                options.outHeight,
                reqWidth,
                reqHeight
            )
            options.inJustDecodeBounds = false
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        }
    }

    private fun calculateInSampleSizeFromSize(outWidth: Int, outHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        val photoMax = maxOf(outWidth, outHeight)
        val photoMin = minOf(outWidth, outHeight)
        val reqMax = maxOf(reqWidth, reqHeight)
        val reqMin = minOf(reqWidth, reqHeight)

        var inSampleSize = 1

        if (reqMax > 0 && reqMin > 0) {
            while ((photoMax / (inSampleSize * 2)) >= reqMax && (photoMin / (inSampleSize * 2)) >= reqMin) {
                inSampleSize *= 2
            }
        }

        return inSampleSize
    }
}

private class PdfDocumentPrintAdapter(
    private val pdfDocument: PdfDocument,
    private val pageCount: Int,
    private val documentName: String
) : PrintDocumentAdapter() {

    private var isClosed = false

    override fun onLayout(
        oldAttributes: PrintAttributes?,
        newAttributes: PrintAttributes,
        cancellationSignal: CancellationSignal?,
        callback: LayoutResultCallback,
        extras: Bundle?
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onLayoutCancelled()
            return
        }

        val info = PrintDocumentInfo.Builder(documentName)
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(pageCount)
            .build()

        callback.onLayoutFinished(info, true)
    }

    override fun onWrite(
        pages: Array<out PageRange>?,
        destination: ParcelFileDescriptor,
        cancellationSignal: CancellationSignal?,
        callback: WriteResultCallback
    ) {
        if (cancellationSignal?.isCanceled == true) {
            callback.onWriteCancelled()
            return
        }

        try {
            pdfDocument.writeTo(FileOutputStream(destination.fileDescriptor))
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            Log.e("PdfPrintAdapter", "Error writing PDF: ${e.message}", e)
            callback.onWriteFailed(e.message)
        }
    }

    override fun onFinish() {
        super.onFinish()
        closeDocument()
    }

    private fun closeDocument() {
        if (!isClosed) {
            isClosed = true
            try {
                pdfDocument.close()
            } catch (e: Exception) {
                Log.e("PdfPrintAdapter", "Error closing PdfDocument: ${e.message}")
            }
        }
    }
}
