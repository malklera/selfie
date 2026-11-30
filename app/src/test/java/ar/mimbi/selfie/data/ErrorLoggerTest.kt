package ar.mimbi.selfie.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ErrorLoggerTest {

    @Test
    fun testMaxLogsConstant() {
        assertEquals(1000, ErrorLogger.MAX_LOGS)
    }

    @Test
    fun testLoggingUninitializedDoesNotCrash() {
        // Safe execution when database is null
        ErrorLogger.log("Test log message")
        ErrorLogger.prune()
    }
}
