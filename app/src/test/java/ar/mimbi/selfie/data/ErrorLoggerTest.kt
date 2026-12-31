package ar.mimbi.selfie.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.BuildConfig
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.data.db.ErrorLog
import ar.mimbi.selfie.data.db.ErrorLogDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ErrorLoggerTest {

    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        ErrorLogger.resetForTesting()
    }

    @After
    fun tearDown() {
        ErrorLogger.resetForTesting()
        database.close()
    }

    @Test
    fun testMaxLogsConstant() {
        assertEquals(1000, ErrorLogger.MAX_LOGS)
    }

    @Test
    fun testLoggingUninitializedDoesNotCrash() = runBlocking {
        ErrorLogger.resetForTesting()
        ErrorLogger.log("Test log message").join()
        ErrorLogger.prune().join()
    }

    @Test
    fun testLogInsertsWithAllFields() = runBlocking {
        UserActionTracker.updateScreen("CaptureScreen")
        UserActionTracker.trackAction("TakePhoto")

        ErrorLogger.init(database)

        val beforeTime = System.currentTimeMillis()
        ErrorLogger.log("Camera hardware error").join()
        val afterTime = System.currentTimeMillis()

        val logs = database.errorLogDao().getAllLogs().first()
        assertEquals(1, logs.size)

        val logEntry = logs[0]
        assertEquals("Camera hardware error", logEntry.errorMessage)
        assertEquals("CaptureScreen", logEntry.screen)
        assertEquals("TakePhoto", logEntry.lastAction)
        assertEquals(BuildConfig.GIT_COMMIT, logEntry.buildCommit)
        assertTrue(logEntry.timestamp in beforeTime..afterTime)
    }

    @Test
    fun testPruneToN() = runBlocking {
        ErrorLogger.init(database)

        for (i in 1..5) {
            ErrorLogger.log("Log message $i").join()
        }

        var logs = database.errorLogDao().getAllLogs().first()
        assertEquals(5, logs.size)

        ErrorLogger.prune(3).join()

        logs = database.errorLogDao().getAllLogs().first()
        assertEquals(3, logs.size)

        val logMessages = logs.map { it.errorMessage }
        assertTrue(logMessages.contains("Log message 3"))
        assertTrue(logMessages.contains("Log message 4"))
        assertTrue(logMessages.contains("Log message 5"))
    }

    @Test
    fun testInitPrunesOnStartup() = runBlocking {
        val totalRows = ErrorLogger.MAX_LOGS + 10
        val baseTime = System.currentTimeMillis()
        for (i in 1..totalRows) {
            database.errorLogDao().insert(
                ErrorLog(
                    timestamp = baseTime + i,
                    buildCommit = "test",
                    lastAction = "action",
                    screen = "screen",
                    errorMessage = "Startup log $i",
                ),
            )
        }

        var logs = database.errorLogDao().getAllLogs().first()
        assertEquals(totalRows, logs.size)

        ErrorLogger.init(database).join()

        logs = database.errorLogDao().getAllLogs().first()
        assertEquals(ErrorLogger.MAX_LOGS, logs.size)

        val logMessages = logs.map { it.errorMessage }
        assertTrue(logMessages.contains("Startup log 11"))
        assertTrue(logMessages.contains("Startup log 1010"))
        assertTrue(!logMessages.contains("Startup log 1"))
        assertTrue(!logMessages.contains("Startup log 10"))
    }

    @Test
    fun testInitFailingPruneDoesNotThrow() = runBlocking {
        val realDao = database.errorLogDao()
        val failingDao = FailingErrorLogDao(realDao)
        failingDao.shouldFail = true

        ErrorLogger.setDaoForTesting(failingDao)

        ErrorLogger.init(database).join()
    }

    @Test
    fun testFailingDaoDoesNotCancelSubsequentLogging() = runBlocking {
        val realDao = database.errorLogDao()
        val failingDao = FailingErrorLogDao(realDao)

        ErrorLogger.init(database)
        ErrorLogger.setDaoForTesting(failingDao)

        failingDao.shouldFail = true
        ErrorLogger.log("Log while failing").join()

        var logs = realDao.getAllLogs().first()
        assertEquals(0, logs.size)

        failingDao.shouldFail = false
        ErrorLogger.log("Successful log after failure").join()

        logs = realDao.getAllLogs().first()
        assertEquals(1, logs.size)
        assertEquals("Successful log after failure", logs[0].errorMessage)
    }

    @Test
    fun testConcurrentLogsDoNotLoseRows() = runBlocking {
        ErrorLogger.init(database)
        val logCount = 20

        val jobs = (1..logCount).map { i ->
            launch {
                ErrorLogger.log("Concurrent log $i").join()
            }
        }
        jobs.joinAll()

        val logs = database.errorLogDao().getAllLogs().first()
        assertEquals(logCount, logs.size)
    }

    private class FailingErrorLogDao(private val delegate: ErrorLogDao) : ErrorLogDao {
        var shouldFail: Boolean = false

        override suspend fun insert(errorLog: ErrorLog): Long {
            if (shouldFail) {
                throw RuntimeException("Simulated database failure during insert")
            }
            return delegate.insert(errorLog)
        }

        override fun getAllLogs(): Flow<List<ErrorLog>> {
            return delegate.getAllLogs()
        }

        override suspend fun clearAll(): Int {
            if (shouldFail) {
                throw RuntimeException("Simulated database failure during clearAll")
            }
            return delegate.clearAll()
        }

        override suspend fun prune(maxEntries: Int): Int {
            if (shouldFail) {
                throw RuntimeException("Simulated database failure during prune")
            }
            return delegate.prune(maxEntries)
        }
    }
}
