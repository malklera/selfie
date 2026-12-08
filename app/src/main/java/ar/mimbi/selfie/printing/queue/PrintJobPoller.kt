package ar.mimbi.selfie.printing.queue

import android.print.PrintJob
import android.print.PrintJobInfo
import kotlinx.coroutines.delay
import kotlin.time.Duration.Companion.milliseconds

/**
 * Interface for polling or monitoring the completion status of an Android [PrintJob].
 */
interface PrintJobPoller {
    suspend fun pollPrintJob(
        printJob: PrintJob,
        onCompleted: suspend () -> Unit,
        onFailed: suspend (reason: String) -> Unit,
        onCanceled: suspend (reason: String) -> Unit
    )
}

/**
 * Default implementation of [PrintJobPoller] executing exponential backoff polling.
 */
class DefaultPrintJobPoller : PrintJobPoller {
    override suspend fun pollPrintJob(
        printJob: PrintJob,
        onCompleted: suspend () -> Unit,
        onFailed: suspend (reason: String) -> Unit,
        onCanceled: suspend (reason: String) -> Unit
    ) {
        var waitedMs = 0L
        var delayMs = PrintJobPollingPolicy.INITIAL_DELAY_MS

        while (waitedMs < PrintJobPollingPolicy.MAX_WAIT_MS) {
            delay(delayMs.milliseconds)
            waitedMs += delayMs

            val info = try { printJob.info } catch (_: Exception) { null }
            val state = info?.state ?: -1

            if (state == PrintJobInfo.STATE_COMPLETED || printJob.isCompleted) {
                onCompleted()
                break
            } else if (state == PrintJobInfo.STATE_FAILED || printJob.isFailed) {
                onFailed("Impresión fallida en Android")
                break
            } else if (state == PrintJobInfo.STATE_CANCELED || printJob.isCancelled) {
                onCanceled("Trabajo cancelado por el usuario")
                break
            }

            delayMs = PrintJobPollingPolicy.nextDelay(delayMs)
        }
    }
}
