package ar.mimbi.selfie.printing.queue

import org.junit.Assert.assertEquals
import org.junit.Test

class PrintJobPollingPolicyTest {

    @Test
    fun testPolicyConstants() {
        assertEquals(1000L, PrintJobPollingPolicy.INITIAL_DELAY_MS)
        assertEquals(3000L, PrintJobPollingPolicy.MAX_DELAY_MS)
        assertEquals(300_000L, PrintJobPollingPolicy.MAX_WAIT_MS) // 5 minutes max wait

        assertEquals(PrintJobPollingPolicy.INITIAL_DELAY_MS, PrintJobPollingPolicy.initialDelayMs)
        assertEquals(PrintJobPollingPolicy.MAX_DELAY_MS, PrintJobPollingPolicy.maxDelayMs)
        assertEquals(PrintJobPollingPolicy.MAX_WAIT_MS, PrintJobPollingPolicy.maxWaitMs)
    }

    @Test
    fun testNextDelayDoublesUntilCap() {
        assertEquals(2000L, PrintJobPollingPolicy.nextDelay(1000L))
        assertEquals(3000L, PrintJobPollingPolicy.nextDelay(2000L)) // capped at 3000ms
        assertEquals(3000L, PrintJobPollingPolicy.nextDelay(3000L))
        assertEquals(3000L, PrintJobPollingPolicy.nextDelay(4000L))
    }

    @Test
    fun testPollingBackoffSequenceWithRealThreeSecondCap() {
        val expectedDelays = listOf(1000L, 2000L, 3000L, 3000L, 3000L, 3000L, 3000L)
        val actualDelays = PrintJobPollingPolicy.sequence(7)

        assertEquals(expectedDelays, actualDelays)
    }
}
