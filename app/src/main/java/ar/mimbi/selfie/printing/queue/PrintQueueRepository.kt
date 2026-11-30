package ar.mimbi.selfie.printing.queue

import android.content.Context
import android.print.PrintJobInfo
import android.print.PrintManager
import androidx.room.withTransaction
import ar.mimbi.selfie.data.ConfigDataStore
import ar.mimbi.selfie.data.ErrorLogger
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.printing.model.*
import ar.mimbi.selfie.printing.persistence.*
import ar.mimbi.selfie.printing.template.DefaultTemplates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

open class PrintQueueRepository(
    private val database: AppDatabase? = null,
    private val configDataStore: ConfigDataStore? = null
) {

    private val pageDao get() = database?.printPageDao()
    private val itemDao get() = database?.printItemDao()

    open suspend fun getActiveTemplate(): PrintTemplate = withContext(Dispatchers.IO) {
        val activeId = configDataStore?.getActiveTemplateId()
        DefaultTemplates.getById(activeId)
    }

    open suspend fun setActiveTemplate(templateId: Int) {
        if (DefaultTemplates.ALL_TEMPLATES.none { it.id == templateId }) return
        configDataStore?.setActiveTemplateId(templateId)
    }

    open fun getActiveTemplateFlow(): Flow<PrintTemplate> {
        val ids = configDataStore?.activeTemplateIdFlow ?: flowOf(null)
        return ids.map { DefaultTemplates.getById(it) }
    }

    open suspend fun enqueuePhotos(template: PrintTemplate, photoUri: String, copies: Int): List<Long> = withContext(Dispatchers.IO) {
        val db = database ?: return@withContext emptyList()
        val pDao = pageDao ?: return@withContext emptyList()
        val iDao = itemDao ?: return@withContext emptyList()

        try {
            db.withTransaction {
                val insertedItemIds = mutableListOf<Long>()
                val lastGlobalItem = iDao.getLastItem()
                var currentSeq = (lastGlobalItem?.sequence ?: 0) + 1

                val snapshotJson = PrintTemplateSnapshot.serialize(template)

                repeat(copies) {
                    val incompletePage = pDao.getLatestIncompletePage(template.id, template.version)
                    var currentItemsInIncompletePage = if (incompletePage != null) iDao.getItemsByPageId(incompletePage.id) else emptyList()

                    val pageId: Long
                    val slotIndex: Int

                    if (incompletePage == null || currentItemsInIncompletePage.size >= template.slotCount) {
                        val maxPageNum = pDao.getMaxPageNumber(template.id, template.version) ?: 0
                        val newPageEntity = PrintPageEntity(
                            templateId = template.id,
                            templateVersion = template.version,
                            templateSnapshotJson = snapshotJson,
                            pageNumber = maxPageNum + 1,
                            slotCount = template.slotCount,
                            createdAt = System.currentTimeMillis(),
                            status = PrintPageStatus.INCOMPLETE.name
                        )
                        pageId = pDao.insertPage(newPageEntity)
                        slotIndex = 0
                        currentItemsInIncompletePage = emptyList()
                    } else {
                        pageId = incompletePage.id
                        val occupiedSlots = currentItemsInIncompletePage.map { it.slotIndex }.toSet()
                        slotIndex = (0 until template.slotCount).firstOrNull { it !in occupiedSlots } ?: currentItemsInIncompletePage.size
                    }

                    val itemEntity = PrintItemEntity(
                        pageId = pageId,
                        slotIndex = slotIndex,
                        photoUri = photoUri,
                        sequence = currentSeq++,
                        status = PrintItemStatus.PENDING.name
                    )
                    val insertedId = iDao.insertItem(itemEntity)
                    insertedItemIds.add(insertedId)

                    val totalItemsNow = currentItemsInIncompletePage.size + 1
                    if (totalItemsNow >= template.slotCount) {
                        pDao.updatePageStatus(pageId, PrintPageStatus.READY.name)
                        val readyTime = System.currentTimeMillis()
                        val existingPage = pDao.getPageById(pageId)
                        if (existingPage != null) {
                            pDao.updatePage(existingPage.copy(readyAt = readyTime, status = PrintPageStatus.READY.name))
                        }
                    }
                }

                insertedItemIds
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al encolar fotos: ${e.message}")
            emptyList()
        }
    }

    open fun getQueueCountsFlow(): Flow<QueueCounts> {
        val pDao = pageDao ?: return flowOf(QueueCounts())
        return pDao.getStatusCountsFlow()
            .map { list ->
                var total = 0
                var ready = 0
                var incomplete = 0
                var printed = 0
                var failed = 0
                for (item in list) {
                    total += item.count
                    when (item.status) {
                        "READY" -> ready += item.count
                        "INCOMPLETE" -> incomplete += item.count
                        "PRINTED" -> printed += item.count
                        "FAILED", "CANCELED" -> failed += item.count
                    }
                }
                QueueCounts(total = total, ready = ready, incomplete = incomplete, printed = printed, failed = failed)
            }
            .distinctUntilChanged()
            .catch { emit(QueueCounts()) }
            .flowOn(Dispatchers.Default)
    }

    open fun getPagesByFilterFlow(filterStatus: String?, limit: Int = 100): Flow<List<PrintPage>> {
        val pDao = pageDao ?: return flowOf(emptyList())
        val sourceFlow = when (filterStatus) {
            "READY" -> pDao.getPagesWithItemsByStatusFlow("READY", limit)
            "INCOMPLETE" -> pDao.getPagesWithItemsByStatusFlow("INCOMPLETE", limit)
            "PRINTED" -> pDao.getPagesWithItemsByStatusFlow("PRINTED", limit)
            "FAILED" -> pDao.getFailedOrCanceledPagesWithItemsFlow(limit)
            else -> pDao.getAllPagesWithItemsFlow(limit)
        }
        return sourceFlow
            .distinctUntilChanged()
            .map { list -> list.map { mapToDomainPage(it) } }
            .catch { emit(emptyList()) }
            .flowOn(Dispatchers.Default)
    }

    open fun getAllPagesFlow(): Flow<List<PrintPage>> {
        return getPagesByFilterFlow(filterStatus = null)
    }

    open suspend fun getPagesByIds(ids: List<Long>): List<PrintPage> {
        if (ids.isEmpty()) return emptyList()
        val pDao = pageDao ?: return emptyList()
        return try {
            pDao.getPagesWithItemsByIds(ids).map { mapToDomainPage(it) }
        } catch (e: Exception) {
            ErrorLogger.log("Error al obtener páginas por IDs: ${e.message}")
            emptyList()
        }
    }

    open suspend fun getAllReadyPages(): List<PrintPage> {
        val pDao = pageDao ?: return emptyList()
        return try {
            pDao.getPagesWithItemsByStatus(PrintPageStatus.READY.name).map { mapToDomainPage(it) }
        } catch (e: Exception) {
            ErrorLogger.log("Error al obtener páginas listas: ${e.message}")
            emptyList()
        }
    }

    open suspend fun getFailedOrCanceledPages(): List<PrintPage> {
        val pDao = pageDao ?: return emptyList()
        return try {
            pDao.getFailedOrCanceledPagesWithItems().map { mapToDomainPage(it) }
        } catch (e: Exception) {
            ErrorLogger.log("Error al obtener páginas fallidas/canceladas: ${e.message}")
            emptyList()
        }
    }

    open suspend fun updatePageStatuses(pageIds: List<Long>, status: PrintPageStatus, statusMessage: String? = null) {
        if (pageIds.isEmpty()) return
        try {
            val itemStatus = when (status) {
                PrintPageStatus.INCOMPLETE, PrintPageStatus.READY -> PrintItemStatus.PENDING
                PrintPageStatus.SENT -> PrintItemStatus.SENT
                PrintPageStatus.PRINTING -> PrintItemStatus.PRINTING
                PrintPageStatus.BLOCKED -> PrintItemStatus.BLOCKED
                PrintPageStatus.PRINTED -> PrintItemStatus.PRINTED
                PrintPageStatus.FAILED -> PrintItemStatus.FAILED
                PrintPageStatus.CANCELED -> PrintItemStatus.CANCELED
            }
            val db = database ?: run {
                pageDao?.updatePageStatuses(pageIds, status.name, statusMessage)
                itemDao?.updateItemStatusesForPages(pageIds, itemStatus.name)
                return
            }

            db.withTransaction {
                pageDao?.updatePageStatuses(pageIds, status.name, statusMessage)
                itemDao?.updateItemStatusesForPages(pageIds, itemStatus.name)
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al actualizar estados de páginas: ${e.message}")
        }
    }

    open suspend fun markPageWasPartial(pageId: Long) {
        val pDao = pageDao ?: return
        try {
            val existing = pDao.getPageById(pageId) ?: return
            pDao.updatePage(existing.copy(wasPartial = true, status = PrintPageStatus.READY.name))
        } catch (e: Exception) {
            ErrorLogger.log("Error al marcar página parcial: ${e.message}")
        }
    }

    open suspend fun updatePageSentJob(pageIds: List<Long>, jobId: String?) {
        if (pageIds.isEmpty()) return
        try {
            val db = database ?: run {
                pageDao?.updatePageSentJob(pageIds, PrintPageStatus.SENT.name, jobId)
                itemDao?.updateItemStatusesForPages(pageIds, PrintItemStatus.SENT.name)
                return
            }
            db.withTransaction {
                pageDao?.updatePageSentJob(pageIds, PrintPageStatus.SENT.name, jobId)
                itemDao?.updateItemStatusesForPages(pageIds, PrintItemStatus.SENT.name)
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al actualizar trabajo enviado de páginas: ${e.message}")
        }
    }

    open suspend fun updatePagesPrinted(pageIds: List<Long>, printedAt: Long = System.currentTimeMillis()) {
        if (pageIds.isEmpty()) return
        try {
            val db = database ?: run {
                pageDao?.updatePagesPrintedInfo(pageIds, printedAt, PrintPageStatus.PRINTED.name)
                itemDao?.updateItemStatusesForPages(pageIds, PrintItemStatus.PRINTED.name)
                return
            }
            db.withTransaction {
                pageDao?.updatePagesPrintedInfo(pageIds, printedAt, PrintPageStatus.PRINTED.name)
                itemDao?.updateItemStatusesForPages(pageIds, PrintItemStatus.PRINTED.name)
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al actualizar páginas impresas: ${e.message}")
        }
    }

    open suspend fun deletePages(pageIds: List<Long>) {
        if (pageIds.isEmpty()) return
        try {
            val db = database ?: run {
                itemDao?.deleteItemsByPageIds(pageIds)
                pageDao?.deletePages(pageIds)
                return
            }
            db.withTransaction {
                itemDao?.deleteItemsByPageIds(pageIds)
                pageDao?.deletePages(pageIds)
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al eliminar páginas: ${e.message}")
        }
    }

    open suspend fun clearPrintedPages() {
        try {
            val db = database ?: run {
                itemDao?.deletePrintedItems()
                pageDao?.deletePrintedPages()
                return
            }
            db.withTransaction {
                itemDao?.deletePrintedItems()
                pageDao?.deletePrintedPages()
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al limpiar páginas impresas: ${e.message}")
        }
    }

    open suspend fun clearQueue() {
        try {
            val db = database ?: run {
                itemDao?.deleteAllItems()
                pageDao?.deleteAllPages()
                return
            }
            db.withTransaction {
                itemDao?.deleteAllItems()
                pageDao?.deleteAllPages()
            }
        } catch (e: Exception) {
            ErrorLogger.log("Error al limpiar la cola de impresión: ${e.message}")
        }
    }

    open suspend fun syncSentJobs(context: Context? = null, printManager: PrintManager? = null) {
        val pDao = pageDao ?: return
        val pm = printManager ?: (context?.getSystemService(Context.PRINT_SERVICE) as? PrintManager)

        val sentPages = pDao.getPagesWithItemsByStatus(PrintPageStatus.SENT.name)
        if (sentPages.isEmpty()) return

        val printJobs = try {
            pm?.printJobs ?: emptyList()
        } catch (_: Exception) {
            emptyList()
        }

        val jobsById = printJobs.associateBy { it.id.toString() }

        for ((page, items) in sentPages) {
            val jobId = page.lastPrintJobId
            val matchingJob = if (jobId != null) jobsById[jobId] else null

            if (matchingJob != null) {
                when {
                    matchingJob.info.state == PrintJobInfo.STATE_COMPLETED || matchingJob.isCompleted -> {
                        updatePagesPrinted(listOf(page.id))
                    }
                    matchingJob.info.state == PrintJobInfo.STATE_FAILED || matchingJob.isFailed -> {
                        updatePageStatuses(listOf(page.id), PrintPageStatus.FAILED, "Impresión fallida en Android")
                    }
                    matchingJob.info.state == PrintJobInfo.STATE_CANCELED || matchingJob.isCancelled -> {
                        updatePageStatuses(listOf(page.id), PrintPageStatus.CANCELED, "Trabajo cancelado por el usuario")
                    }
                    else -> {
                        // Retain SENT state while job is active in Android PrintManager
                    }
                }
            } else if (jobId != null) {
                // Job was submitted to Android PrintManager and is no longer active in printJobs list
                // (Android PrintManager purges completed jobs after finishing)
                updatePagesPrinted(listOf(page.id))
            } else {
                val itemsCount = items.size
                val newStatus = if (itemsCount >= page.slotCount || page.wasPartial) {
                    PrintPageStatus.READY
                } else {
                    PrintPageStatus.INCOMPLETE
                }
                updatePageStatuses(listOf(page.id), newStatus)
            }
        }
    }

    open suspend fun resetInFlightPagesToReadyOrIncomplete(context: Context? = null, printManager: PrintManager? = null) {
        val pDao = pageDao ?: return

        val printingPages = pDao.getPagesWithItemsByStatus(PrintPageStatus.PRINTING.name)
        for ((page, items) in printingPages) {
            val itemsCount = items.size
            val newStatus = if (itemsCount >= page.slotCount || page.wasPartial) {
                PrintPageStatus.READY
            } else {
                PrintPageStatus.INCOMPLETE
            }
            updatePageStatuses(listOf(page.id), newStatus)
        }

        syncSentJobs(context = context, printManager = printManager)
    }

    private fun mapToDomainPage(withItems: PrintPageWithItems): PrintPage {
        val pageEntity = withItems.page
        val itemEntities = withItems.items.sortedBy { it.slotIndex }

        val pageStatus = runCatching { PrintPageStatus.valueOf(pageEntity.status) }
            .getOrDefault(PrintPageStatus.INCOMPLETE)

        val items = itemEntities.map { item ->
            val itemStatus = runCatching { PrintItemStatus.valueOf(item.status) }
                .getOrDefault(PrintItemStatus.PENDING)

            PrintItem(
                id = item.id,
                pageId = item.pageId,
                slotIndex = item.slotIndex,
                photoUri = item.photoUri,
                sequence = item.sequence,
                status = itemStatus
            )
        }

        return PrintPage(
            id = pageEntity.id,
            templateId = pageEntity.templateId,
            templateVersion = pageEntity.templateVersion,
            templateSnapshotJson = pageEntity.templateSnapshotJson,
            pageNumber = pageEntity.pageNumber,
            slotCount = pageEntity.slotCount,
            createdAt = pageEntity.createdAt,
            readyAt = pageEntity.readyAt,
            status = pageStatus,
            wasPartial = pageEntity.wasPartial,
            statusMessage = pageEntity.statusMessage,
            lastPrintJobId = pageEntity.lastPrintJobId,
            printedAt = pageEntity.printedAt,
            items = items
        )
    }
}
