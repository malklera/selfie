package ar.mimbi.selfie.data

import ar.mimbi.selfie.data.db.ErrorLog
import ar.mimbi.selfie.data.db.ErrorLogDao
import kotlinx.coroutines.flow.firstOrNull

/**
 * Interface defining error log persistence operations.
 */
interface ErrorLogRepository {
    suspend fun insert(errorLog: ErrorLog): Long
    suspend fun prune(maxEntries: Int): Int
    suspend fun getAllLogs(): List<ErrorLog>
    suspend fun clearAll(): Int
}

/**
 * Default implementation of [ErrorLogRepository] delegating to [ErrorLogDao].
 */
class DefaultErrorLogRepository(
    private val daoProvider: () -> ErrorLogDao?
) : ErrorLogRepository {

    override suspend fun insert(errorLog: ErrorLog): Long {
        return daoProvider()?.insert(errorLog) ?: -1L
    }

    override suspend fun prune(maxEntries: Int): Int {
        return daoProvider()?.prune(maxEntries) ?: 0
    }

    override suspend fun getAllLogs(): List<ErrorLog> {
        val flow = daoProvider()?.getAllLogs() ?: return emptyList()
        return flow.firstOrNull() ?: emptyList()
    }

    override suspend fun clearAll(): Int {
        return daoProvider()?.clearAll() ?: 0
    }
}
