package ar.mimbi.selfie.printing.ui.owner

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.provider.Settings
import ar.mimbi.selfie.R
import ar.mimbi.selfie.ui.components.showErrorToast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.UserActionTracker
import ar.mimbi.selfie.printing.printer.PrinterInfoHelper
import ar.mimbi.selfie.ui.components.ConfigTopBar
import ar.mimbi.selfie.ui.components.EnforceAppOrientation
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun PrinterConfigScreen(
    appOrientation: AppOrientation? = null,
    onBack: () -> Unit
) {
    EnforceAppOrientation(appOrientation)

    val context = LocalContext.current
    val scrollState = rememberScrollState()

    val printManager = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager
    val isPrintServiceAvailable = printManager != null

    val openSettingsFailedMsg = stringResource(R.string.printer_config_open_settings_failed)
    val testJobErrorFormat = stringResource(R.string.printer_config_test_job_error)
    val serviceUnavailableMsg = stringResource(R.string.printer_config_test_service_unavailable)

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            ConfigTopBar(
                title = stringResource(R.string.printing_printer_config_title),
                onBack = {
                    UserActionTracker.trackAction("Volver desde configuración de impresora")
                    onBack()
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(scrollState)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            OutlinedCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            UserActionTracker.trackAction("Abrir ajustes de impresión de Android")
                            try {
                                val intent = Intent(Settings.ACTION_PRINT_SETTINGS)
                                context.startActivity(intent)
                            } catch (_: Exception) {
                                showErrorToast(
                                    context,
                                    openSettingsFailedMsg,
                                    isLongDuration = false
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.printer_config_open_android_settings))
                    }
                }
            }

            // Test Print Card
            OutlinedCard(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .padding(16.dp)
                        .fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = stringResource(R.string.printer_config_test_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text(
                        text = stringResource(R.string.printer_config_test_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Button(
                        onClick = {
                            UserActionTracker.trackAction("Imprimir página de prueba")
                            if (printManager != null) {
                                try {
                                    printManager.print(
                                        "Prueba de Impresora Selfie",
                                        TestPagePrintAdapter(),
                                        null
                                    )
                                } catch (e: Exception) {
                                    showErrorToast(
                                        context,
                                        String.format(testJobErrorFormat, e.message ?: ""),
                                        isLongDuration = false
                                    )
                                }
                            } else {
                                showErrorToast(
                                    context,
                                    serviceUnavailableMsg,
                                    isLongDuration = false
                                )
                            }
                        },
                        enabled = isPrintServiceAvailable,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(stringResource(R.string.printer_config_test_print_btn))
                    }
                }
            }

            // Real time printer query
            RealtimePrinterQuerySection()
        }
    }
}

@Composable
fun RealtimePrinterQuerySection() {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var queryResult by remember {
        mutableStateOf(PrinterInfoHelper.queryFullPrinterDetails(context))
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                queryResult = PrinterInfoHelper.queryFullPrinterDetails(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    OutlinedCard(
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .padding(16.dp)
                .fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = stringResource(R.string.printer_config_query_title),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = queryResult.rawFormattedOutput,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private class TestPagePrintAdapter : PrintDocumentAdapter() {
    private var pdfDocument: PdfDocument? = null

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

        try {
            pdfDocument?.close()
        } catch (_: Exception) {}

        val newDoc = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(595, 842, 1).create() // Standard A4 size in points
        val page = newDoc.startPage(pageInfo)

        val canvas: Canvas = page.canvas
        val titlePaint = Paint().apply {
            color = Color.BLACK
            textSize = 24f
            isAntiAlias = true
            isFakeBoldText = true
        }
        val bodyPaint = Paint().apply {
            color = Color.DKGRAY
            textSize = 14f
            isAntiAlias = true
        }

        canvas.drawText("Página de Prueba - Selfie App", 50f, 80f, titlePaint)
        canvas.drawText("Configuración de Impresora en Android", 50f, 120f, bodyPaint)
        canvas.drawText("Estado: Impresora conectada y funcionando.", 50f, 160f, bodyPaint)

        val dateFormat = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault())
        val dateStr = dateFormat.format(Date())
        canvas.drawText("Fecha y hora: $dateStr", 50f, 200f, bodyPaint)

        newDoc.finishPage(page)
        pdfDocument = newDoc

        val info = PrintDocumentInfo.Builder("Pagina_Prueba_Selfie.pdf")
            .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
            .setPageCount(1)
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

        val doc = pdfDocument
        if (doc == null) {
            callback.onWriteFailed("Document is null")
            return
        }

        try {
            doc.writeTo(FileOutputStream(destination.fileDescriptor))
            callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
        } catch (e: Exception) {
            callback.onWriteFailed(e.message)
        }
    }

    override fun onFinish() {
        super.onFinish()
        try {
            pdfDocument?.close()
        } catch (_: Exception) {}
        pdfDocument = null
    }
}
