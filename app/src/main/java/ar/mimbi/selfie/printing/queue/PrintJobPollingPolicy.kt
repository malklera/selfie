package ar.mimbi.selfie.printing.queue

/**
 * Policy governing the exponential backoff delay sequence and maximum wait time
 * when polling Android [android.print.PrintJob] status.
 *
 * Backoff starts at 1 second, doubles with each attempt, and is capped at 3 seconds.
 * Total polling duration is capped at 5 minutes (300,000 ms).
 */
object PrintJobPollingPolicy {
    const val INITIAL_DELAY_MS: Long = 1000L
    const val MAX_DELAY_MS: Long = 3000L
    const val MAX_WAIT_MS: Long = 300_000L // 5 minutes

    val initialDelayMs: Long get() = INITIAL_DELAY_MS
    val maxDelayMs: Long get() = MAX_DELAY_MS
    val maxWaitMs: Long get() = MAX_WAIT_MS

    /**
     * Calculates the next delay in milliseconds using exponential backoff (doubling),
     * capped at [MAX_DELAY_MS] (3 seconds).
     */
    fun nextDelay(currentDelayMs: Long): Long {
        return (currentDelayMs * 2).coerceAtMost(MAX_DELAY_MS)
    }

    /**
     * Generates a sequence of [count] backoff delay values starting from [initialDelayMs].
     */
    fun sequence(count: Int, initialDelayMs: Long = INITIAL_DELAY_MS): List<Long> {
        val delays = ArrayList<Long>(count)
        var delay = initialDelayMs
        repeat(count) {
            delays.add(delay)
            delay = nextDelay(delay)
        }
        return delays
    }
}
