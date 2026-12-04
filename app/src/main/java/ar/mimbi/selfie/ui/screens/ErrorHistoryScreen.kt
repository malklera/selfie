package ar.mimbi.selfie.ui.screens

import android.content.ClipData
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.selection.SelectionContainer
import ar.mimbi.selfie.ui.icons.AppIcons
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import ar.mimbi.selfie.data.AppOrientation
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.data.db.ErrorLog
import ar.mimbi.selfie.ui.components.EnforceAppOrientation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.*

/**
 *
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ErrorHistoryScreen(
    /**
     *
     */
    appOrientation: AppOrientation? = null,
    /**
     *
     */
    onBack: () -> Unit,
) {
    EnforceAppOrientation(appOrientation)

    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }
    val logsFlow = remember(database) {
        database.errorLogDao().getAllLogs().catch { emit(emptyList()) }
    }
    val logs by logsFlow.collectAsState(initial = emptyList())
    var showClearConfirmDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Historial de Errores") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(AppIcons.ArrowBack, contentDescription = "Atrás")
                    }
                },
                actions = {
                    if (logs.isNotEmpty()) {
                        TextButton(
                            onClick = { showClearConfirmDialog = true }
                        ) {
                            Icon(
                                imageVector = AppIcons.Delete,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Borrar logs")
                        }
                    }
                }
            )
        }
    ) { /**
                     *
                     */
                    padding ->
        if (showClearConfirmDialog) {
            AlertDialog(
                onDismissRequest = { showClearConfirmDialog = false },
                title = { Text("Borrar historial de errores") },
                text = { Text("¿Está seguro de que desea eliminar todos los registros de error?") },
                confirmButton = {
                    TextButton(
                        onClick = {
                            showClearConfirmDialog = false
                            scope.launch {
                                try {
                                    withContext(Dispatchers.IO) {
                                        database.errorLogDao().clearAll()
                                    }
                                    Toast.makeText(context, "Historial borrado", Toast.LENGTH_SHORT).show()
                                } catch (_: Exception) {
                                    Toast.makeText(context, "Error al borrar historial", Toast.LENGTH_SHORT).show()
                                }
                            }
                        }
                    ) {
                        Text("Borrar", color = MaterialTheme.colorScheme.error)
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showClearConfirmDialog = false }) {
                        Text("Cancelar")
                    }
                }
            )
        }
        if (logs.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                Text("No hay errores registrados", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            LazyColumn(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                items(logs) { /**
                               *
                               */
                              log ->
                    ErrorLogItem(log = log)
                }
            }
        }
    }
}

/**
 *
 */
@Composable
fun ErrorLogItem(
    /**
     *
     */
    log: ErrorLog) {
    val context = LocalContext.current
    val clipboard = androidx.compose.ui.platform.LocalClipboard.current
    val scope = rememberCoroutineScope()
    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()) }
    val dateString = remember(log.timestamp) { dateFormat.format(Date(log.timestamp)) }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = dateString,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
                IconButton(
                    onClick = {
                        scope.launch {
                            val clip = ClipData.newPlainText("Error Log", formatLogForCopy(log, dateString))
                            clipboard.setClipEntry(androidx.compose.ui.platform.ClipEntry(clip))
                            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                                Toast.makeText(context, "Copiado al portapapeles", Toast.LENGTH_SHORT).show()
                            }
                        }
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Icon(
                        AppIcons.ContentCopy,
                        contentDescription = "Copiar",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
            
            Spacer(modifier = Modifier.height(4.dp))
            
            SelectionContainer {
                Column {
                    Text(
                        text = log.errorMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.error
                    )
                    
                    Spacer(modifier = Modifier.height(8.dp))
                    
                    DetailLine("Commit:", log.buildCommit)
                    DetailLine("Pantalla:", log.screen)
                    DetailLine("Última Acción:", log.lastAction)
                }
            }
        }
    }
}

/**
 *
 */
@Composable
fun DetailLine(
    /**
     *
     */
    label: String,/**
 *
 */
value: String) {
    Row {
        Text(
            text = "$label ",
            style = MaterialTheme.typography.labelMedium.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall.copy(fontSize = 10.sp),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatLogForCopy(
    /**
     *
     */
    log: ErrorLog,/**
 *
 */
date: String): String {
    return """
        Error Log [$date]
        Message: ${log.errorMessage}
        Commit: ${log.buildCommit}
        Screen: ${log.screen}
        Last Action: ${log.lastAction}
    """.trimIndent()
}


