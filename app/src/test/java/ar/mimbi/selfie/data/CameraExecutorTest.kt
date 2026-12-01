package ar.mimbi.selfie.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

class CameraExecutorTest {

    @Test
    fun testExecuteRunsOnSingleCameraThread() {
        val latch = CountDownLatch(1)
        var threadName = ""

        CameraExecutor.execute {
            threadName = Thread.currentThread().name
            latch.countDown()
        }

        val completed = latch.await(2, TimeUnit.SECONDS)
        assertTrue(completed)
        assertEquals("selfie-camera-executor", threadName)
    }
}
