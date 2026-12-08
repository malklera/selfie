package ar.mimbi.selfie.printing.queue

import android.print.PrintJob
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrintJobPollerTest {

    private class FakePrintJobPoller : PrintJobPoller {
        var completedCalled = false

        override suspend fun pollPrintJob(
            printJob: PrintJob,
            onCompleted: suspend () -> Unit,
            onFailed: suspend (reason: String) -> Unit,
            onCanceled: suspend (reason: String) -> Unit
        ) {
            completedCalled = true
            onCompleted()
        }
    }

    @Test
    fun testFakePrintJobPollerInvocations() = runTest {
        val fakePoller = FakePrintJobPoller()
        val dummyPrintJob = Shadow.newInstanceOf(PrintJob::class.java)

        fakePoller.pollPrintJob(
            printJob = dummyPrintJob,
            onCompleted = {},
            onFailed = {},
            onCanceled = {}
        )

        assertTrue(fakePoller.completedCalled)
    }
}
