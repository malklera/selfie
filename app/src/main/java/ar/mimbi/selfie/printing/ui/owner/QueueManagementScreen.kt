package ar.mimbi.selfie.printing.ui.owner

import android.widget.Toast
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import ar.mimbi.selfie.R
import ar.mimbi.selfie.ui.icons.AppIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.UserActionTracker
import ar.mimbi.selfie.printing.model.PrintItem
import ar.mimbi.selfie.printing.model.PrintPage
import ar.mimbi.selfie.printing.model.PrintPageStatus
import ar.mimbi.selfie.printing.model.PrintTemplate
import ar.mimbi.selfie.printing.model.QueueCounts
import ar.mimbi.selfie.printing.queue.PrintQueueManager
import ar.mimbi.selfie.ui.components.ConfigTopBar
import ar.mimbi.selfie.ui.components.EnforceAppOrientation
import coil.compose.AsyncImage
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private enum class PageStatusFilter(@param:StringRes val labelRes: Int) {
    ALL(R.string.filter_all),
    READY(R.string.filter_ready),
    INCOMPLETE(R.string.filter_incomplete),
    PRINTED(R.string.filter_printed),
    FAILED(R.string.filter_failed)
}

private sealed interface FloatingToastState {
    val message: String

    data class Running(override val message: String) : FloatingToastState
    data class Finished(override val message: String, val isError: Boolean = false) : FloatingToastState
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueManagementScreen(
    queueManager: PrintQueueManager,
    appOrientation: AppOrientation? = null,
    onBack: () -> Unit
) {
    EnforceAppOrientation(appOrientation)

    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    val msgSendingReady = stringResource(R.string.queue_mgmt_sending_ready)
    val msgSentAndroidService = stringResource(R.string.queue_mgmt_sent_android_service)
    val msgNoReadyPages = stringResource(R.string.queue_mgmt_no_ready_pages)
    val msgRetryingFailed = stringResource(R.string.queue_mgmt_retrying_failed)
    val msgFailedRetried = stringResource(R.string.queue_mgmt_failed_retried)
    val msgNoFailedPages = stringResource(R.string.queue_mgmt_no_failed_pages)
    val msgSendingSelectedFormat = stringResource(R.string.queue_mgmt_sending_selected)
    val msgPrintServiceError = stringResource(R.string.queue_mgmt_print_service_error)
    val msgRetryingSingle = stringResource(R.string.queue_mgmt_retrying_single)

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                coroutineScope.launch {
                    queueManager.syncSentJobs(context)
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var toastJob by remember { mutableStateOf<Job?>(null) }
    var toastState by remember { mutableStateOf<FloatingToastState?>(null) }

    fun runPrintAction(
        runningMessage: String,
        action: suspend () -> Pair<Boolean, String>
    ) {
        toastJob?.cancel()
        toastJob = coroutineScope.launch {
            toastState = FloatingToastState.Running(runningMessage)
            val (success, finishedMessage) = try {
                action()
            } catch (e: Exception) {
                Pair(false, "Error: ${e.message ?: "Desconocido"}")
            }
            toastState = FloatingToastState.Finished(finishedMessage, isError = !success)
            val duration = if (!success) 8000L.milliseconds else 3000L.milliseconds
            delay(duration)
            toastState = null
        }
    }

    var currentFilter by remember { mutableStateOf(PageStatusFilter.ALL) }

    val filterStatusParam = remember(currentFilter) {
        when (currentFilter) {
            PageStatusFilter.ALL -> null
            PageStatusFilter.READY -> "READY"
            PageStatusFilter.INCOMPLETE -> "INCOMPLETE"
            PageStatusFilter.PRINTED -> "PRINTED"
            PageStatusFilter.FAILED -> "FAILED"
        }
    }

    val displayedPages by remember(filterStatusParam) {
        queueManager.getPagesByFilterFlow(filterStatusParam)
    }.collectAsState(initial = emptyList())

    val queueCounts by queueManager.queueCountsFlow.collectAsState(initial = QueueCounts())
    val activeTemplate by queueManager.activeTemplateFlow.collectAsState(initial = null)

    var selectedPageIds by remember { mutableStateOf(setOf<Long>()) }
    var showMenu by remember { mutableStateOf(false) }

    var showDeleteConfirmDialog by remember { mutableStateOf(false) }
    var showClearConfirmDialog by remember { mutableStateOf(false) }
    var showClearPrintedConfirmDialog by remember { mutableStateOf(false) }

    val filteredPages = displayedPages

    val (eligibleSelectablePages, eligibleSelectableIds) = remember(displayedPages) {
        val eligible = PrintPageSelection.filterSelectAllEligible(displayedPages)
        val ids = eligible.mapTo(HashSet(eligible.size)) { it.id }
        eligible to ids
    }

    val hasSelectedPages = selectedPageIds.isNotEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        Scaffold(
            contentWindowInsets = WindowInsets(0, 0, 0, 0),
            topBar = {
                ConfigTopBar(
                    title = stringResource(R.string.queue_mgmt_title),
                    onBack = {
                        UserActionTracker.trackAction("Volver desde gestión de cola")
                        onBack()
                    },
                    actions = {
                        Box {
                            IconButton(
                                onClick = { showMenu = !showMenu },
                                modifier = Modifier.size(36.dp)
                            ) {
                                Icon(
                                    imageVector = AppIcons.MoreVert,
                                    contentDescription = stringResource(R.string.queue_mgmt_options),
                                    tint = Color.White,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showMenu,
                                onDismissRequest = { showMenu = false }
                            ) {
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.queue_mgmt_print_ready)) },
                                leadingIcon = { Icon(AppIcons.Print, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    runPrintAction(msgSendingReady) {
                                        val success = queueManager.printReadyPages(context)
                                        if (success) {
                                            Pair(true, msgSentAndroidService)
                                        } else {
                                            Pair(false, msgNoReadyPages)
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.queue_mgmt_retry_failed)) },
                                leadingIcon = { Icon(AppIcons.Refresh, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    runPrintAction(msgRetryingFailed) {
                                        val success = queueManager.retryFailedPages(context)
                                        if (success) {
                                            Pair(true, msgFailedRetried)
                                        } else {
                                            Pair(false, msgNoFailedPages)
                                        }
                                    }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.queue_mgmt_clear_printed)) },
                                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null) },
                                onClick = {
                                    showMenu = false
                                    showClearPrintedConfirmDialog = true
                                }
                            )
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(R.string.queue_mgmt_empty_queue), color = MaterialTheme.colorScheme.error) },
                                leadingIcon = { Icon(AppIcons.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    showMenu = false
                                    showClearConfirmDialog = true
                                }
                            )
                        }
                    }
                }
            )
        }
    ) { padding ->
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .navigationBarsPadding(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 32.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                // Active Template Banner
                item(key = "queue_banner") {
                    QueueStatusBanner(
                        activeTemplate = activeTemplate
                    )
                }

                // Selection Controls & Action Buttons (FlowRow without gray background card, transparent fill & gray border)
                item(key = "selection_controls") {
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedPageIds = if (hasSelectedPages) {
                                    emptySet()
                                } else {
                                    eligibleSelectableIds
                                }
                            },
                            enabled = hasSelectedPages || eligibleSelectablePages.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                disabledContainerColor = Color.Transparent,
                                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (hasSelectedPages || eligibleSelectablePages.isNotEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                            )
                        ) {
                            Text(
                                text = if (hasSelectedPages) stringResource(R.string.queue_mgmt_deselect_all) else stringResource(R.string.queue_mgmt_select_all),
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                val pageIdsToPrint = selectedPageIds.toList()
                                UserActionTracker.trackAction("Imprimir ${pageIdsToPrint.size} páginas seleccionadas")
                                runPrintAction(String.format(msgSendingSelectedFormat, pageIdsToPrint.size)) {
                                    val success = queueManager.printPages(context, pageIdsToPrint, allowPartial = true)
                                    if (success) {
                                        selectedPageIds = emptySet()
                                        Pair(true, msgSentAndroidService)
                                    } else {
                                        Pair(false, msgPrintServiceError)
                                    }
                                }
                            },
                            enabled = selectedPageIds.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                disabledContainerColor = Color.Transparent,
                                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (selectedPageIds.isNotEmpty()) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.queue_mgmt_print_count_format, selectedPageIds.size),
                                maxLines = 1
                            )
                        }

                        OutlinedButton(
                            onClick = {
                                showDeleteConfirmDialog = true
                            },
                            enabled = selectedPageIds.isNotEmpty(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.Transparent,
                                contentColor = MaterialTheme.colorScheme.error,
                                disabledContainerColor = Color.Transparent,
                                disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                            ),
                            border = BorderStroke(
                                1.dp,
                                if (selectedPageIds.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outline.copy(alpha = 0.38f)
                            )
                        ) {
                            Text(
                                text = stringResource(R.string.queue_mgmt_remove_count_format, selectedPageIds.size),
                                maxLines = 1
                            )
                        }
                    }
                }

                // Filter Chips Horizontal Scrollable Row
                item(key = "filter_chips") {
                    LazyRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(PageStatusFilter.entries, key = { it.name }) { filter ->
                            val count = when (filter) {
                                PageStatusFilter.ALL -> queueCounts.total
                                PageStatusFilter.READY -> queueCounts.ready
                                PageStatusFilter.INCOMPLETE -> queueCounts.incomplete
                                PageStatusFilter.PRINTED -> queueCounts.printed
                                PageStatusFilter.FAILED -> queueCounts.failed
                            }
                            val filterLabel = stringResource(filter.labelRes)
                            FilterChip(
                                selected = currentFilter == filter,
                                onClick = { currentFilter = filter },
                                label = { Text("$filterLabel ($count)", maxLines = 1, overflow = TextOverflow.Clip) }
                            )
                        }
                    }
                }

                // List of pages (no horizontal dividers between items)
                if (filteredPages.isEmpty()) {
                    item(key = "empty_state") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = stringResource(R.string.queue_mgmt_empty_filter),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                } else {
                    items(filteredPages, key = { it.id }) { page ->
                        PrintPageCard(
                            page = page,
                            isSelected = page.id in selectedPageIds,
                            onToggleSelect = {
                                if (page.status == PrintPageStatus.READY ||
                                    page.status == PrintPageStatus.FAILED ||
                                    page.status == PrintPageStatus.CANCELED ||
                                    page.status == PrintPageStatus.SENT ||
                                    page.status == PrintPageStatus.PRINTED ||
                                    (page.status == PrintPageStatus.INCOMPLETE && page.itemCount > 0)
                                ) {
                                    selectedPageIds = if (page.id in selectedPageIds) {
                                        selectedPageIds - page.id
                                    } else {
                                        selectedPageIds + page.id
                                    }
                                }
                            },
                            onRetryPage = {
                                runPrintAction(msgRetryingSingle) {
                                    val success = queueManager.printPages(context, listOf(page.id))
                                    if (success) {
                                        Pair(true, msgSentAndroidService)
                                    } else {
                                        Pair(false, msgPrintServiceError)
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }

        AnimatedVisibility(
            visible = toastState != null,
            enter = fadeIn() + slideInVertically(initialOffsetY = { it }),
            exit = fadeOut() + slideOutVertically(targetOffsetY = { it }),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = 16.dp)
        ) {
            toastState?.let { state ->
                FloatingToast(state = state)
            }
        }
    }

    // Confirmation dialog for deleting selected pages
    if (showDeleteConfirmDialog) {
        val deletedToastMsg = stringResource(R.string.queue_mgmt_deleted_toast)
        AlertDialog(
            onDismissRequest = { showDeleteConfirmDialog = false },
            title = { Text(stringResource(R.string.queue_mgmt_dialog_delete_title)) },
            text = { Text(stringResource(R.string.queue_mgmt_dialog_delete_text, selectedPageIds.size)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        val idsToRemove = selectedPageIds.toList()
                        showDeleteConfirmDialog = false
                        coroutineScope.launch {
                            queueManager.deletePages(idsToRemove)
                            selectedPageIds = emptySet()
                            Toast.makeText(context, deletedToastMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.btn_remove), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirmDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // Confirmation dialog for clearing queue
    if (showClearConfirmDialog) {
        val clearedToastMsg = stringResource(R.string.queue_mgmt_cleared_toast)
        AlertDialog(
            onDismissRequest = { showClearConfirmDialog = false },
            title = { Text(stringResource(R.string.queue_mgmt_dialog_clear_title)) },
            text = { Text(stringResource(R.string.queue_mgmt_dialog_clear_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearConfirmDialog = false
                        coroutineScope.launch {
                            queueManager.clearQueue()
                            selectedPageIds = emptySet()
                            Toast.makeText(context, clearedToastMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.queue_mgmt_empty_queue), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirmDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }

    // Confirmation dialog for clearing printed items
    if (showClearPrintedConfirmDialog) {
        val printedClearedToastMsg = stringResource(R.string.queue_mgmt_printed_cleared_toast)
        AlertDialog(
            onDismissRequest = { showClearPrintedConfirmDialog = false },
            title = { Text(stringResource(R.string.queue_mgmt_dialog_clear_printed_title)) },
            text = { Text(stringResource(R.string.queue_mgmt_dialog_clear_printed_text)) },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearPrintedConfirmDialog = false
                        coroutineScope.launch {
                            queueManager.clearPrintedItems()
                            Toast.makeText(context, printedClearedToastMsg, Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text(stringResource(R.string.queue_mgmt_clear_printed))
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearPrintedConfirmDialog = false }) {
                    Text(stringResource(R.string.btn_cancel))
                }
            }
        )
    }
}

@Composable
private fun QueueStatusBanner(
    activeTemplate: PrintTemplate?
) {
    Column(
        modifier = Modifier
            .padding(12.dp)
            .fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        activeTemplate?.let { template ->
            Text(
                text = stringResource(R.string.queue_mgmt_active_template, template.id),
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }
}

@Composable
private fun PrintPageCard(
    page: PrintPage,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    onRetryPage: () -> Unit
) {
    val context = LocalContext.current
    val isSelectable = PrintPageSelection.isSelectable(page)
    val requiresLongPressToSelect = PrintPageSelection.requiresLongPressToSelect(page)
    val longPressToastMsg = stringResource(R.string.queue_mgmt_long_press_hint)

    OutlinedCard(
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (isSelected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surface
            }
        ),
        border = if (isSelected) {
            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
        } else {
            CardDefaults.outlinedCardBorder()
        },
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                enabled = isSelectable,
                onClick = {
                    if (requiresLongPressToSelect) {
                        Toast.makeText(
                            context,
                            longPressToastMsg,
                            Toast.LENGTH_SHORT
                        ).show()
                    } else {
                        onToggleSelect()
                    }
                },
                onLongClick = { onToggleSelect() }
            )
    ) {
        Column(
            modifier = Modifier
                .padding(12.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Header: Página {n} - Plantilla {id} - {pictures}/{slots} fotos - {state}
            val pageStatusText = stringResource(page.status.labelRes)
            val pageHeaderText = stringResource(
                R.string.queue_mgmt_page_header_format,
                page.pageNumber,
                page.templateId,
                page.itemCount,
                page.slotCount,
                pageStatusText
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = pageHeaderText,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Spacer(modifier = Modifier.width(8.dp))
                PageStatusBadge(status = page.status)
            }

            page.statusMessage?.let { msg ->
                Text(
                    text = msg,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
            }

            // Photo Slots Grid / List
            val itemsBySlot = remember(page.items) {
                page.items.associateBy { it.slotIndex }
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (slotIndex in 0 until page.slotCount) {
                    val item = itemsBySlot[slotIndex]
                    SlotThumbnailBox(
                        slotIndex = slotIndex,
                        item = item,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Page Actions Row (if retry applies)
            if (page.status == PrintPageStatus.FAILED || page.status == PrintPageStatus.CANCELED) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = onRetryPage,
                        colors = ButtonDefaults.outlinedButtonColors(
                            containerColor = Color.Transparent,
                            contentColor = MaterialTheme.colorScheme.onSurface,
                            disabledContainerColor = Color.Transparent,
                            disabledContentColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                        ),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Text(stringResource(R.string.queue_mgmt_retry_page), maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
private fun SlotThumbnailBox(
    slotIndex: Int,
    item: PrintItem?,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .aspectRatio(0.75f)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant),
        contentAlignment = Alignment.Center
    ) {
        if (item != null) {
            AsyncImage(
                model = item.photoUri,
                contentDescription = stringResource(R.string.queue_mgmt_slot_n, slotIndex + 1),
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Fit
            )

            // Slot badge top-left
            Box(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(4.dp)
                    .background(Color.Black.copy(alpha = 0.6f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            ) {
                Text(
                    text = "${slotIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            }
        } else {
            // Empty placeholder
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Icon(
                    AppIcons.Add,
                    contentDescription = stringResource(R.string.queue_mgmt_slot_free),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(24.dp)
                )
                Text(
                    text = "${slotIndex + 1}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                )
            }
        }
    }
}

@Composable
private fun PageStatusBadge(status: PrintPageStatus) {
    val (backgroundColor, textColor) = when (status) {
        PrintPageStatus.INCOMPLETE -> Pair(Color(0xFFFFF3CD), Color(0xFF856404))
        PrintPageStatus.READY -> Pair(Color(0xFFD4EDDA), Color(0xFF155724))
        PrintPageStatus.SENT -> Pair(Color(0xFFD1ECF1), Color(0xFF0C5460))
        PrintPageStatus.PRINTING -> Pair(Color(0xFFCCE5FF), Color(0xFF004085))
        PrintPageStatus.BLOCKED -> Pair(Color(0xFFF8D7DA), Color(0xFF721C24))
        PrintPageStatus.PRINTED -> Pair(Color(0xFFD4EDDA), Color(0xFF155724))
        PrintPageStatus.FAILED -> Pair(Color(0xFFF8D7DA), Color(0xFF721C24))
        PrintPageStatus.CANCELED -> Pair(Color(0xFFE2E3E5), Color(0xFF383D41))
    }

    Surface(
        color = backgroundColor,
        shape = RoundedCornerShape(12.dp)
    ) {
        Text(
            text = stringResource(status.labelRes),
            color = textColor,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun FloatingToast(
    state: FloatingToastState,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.padding(horizontal = 16.dp),
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.inverseSurface,
        contentColor = MaterialTheme.colorScheme.inverseOnSurface,
        shadowElevation = 6.dp
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            when (state) {
                is FloatingToastState.Running -> {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MaterialTheme.colorScheme.inverseOnSurface,
                        strokeWidth = 2.dp
                    )
                }
                is FloatingToastState.Finished -> {
                    if (state.isError) {
                        Icon(
                            imageVector = AppIcons.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.error,
                            modifier = Modifier.size(20.dp)
                        )
                    } else {
                        Icon(
                            imageVector = AppIcons.CheckCircle,
                            contentDescription = null,
                            tint = Color(0xFF4CAF50),
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
            }
            Text(
                text = state.message,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
