package ar.mimbi.selfie.data

import android.content.Context
import ar.mimbi.selfie.BuildConfig
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.data.db.ErrorLog
import ar.mimbi.selfie.data.db.ErrorLogDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object ErrorLogger {
    const val MAX_LOGS: Int = 1000

    private var database: AppDatabase? = null
    private var customDao: ErrorLogDao? = null
    private var repositoryOverride: ErrorLogRepository? = null

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    private val dao: ErrorLogDao?
        get() = customDao ?: database?.errorLogDao()

    val repository: ErrorLogRepository
        get() = repositoryOverride ?: DefaultErrorLogRepository { dao }

    fun setRepositoryForTesting(repository: ErrorLogRepository?) {
        repositoryOverride = repository
    }

    fun init(context: Context) {
        init(AppDatabase.getDatabase(context))
    }

    fun init(db: AppDatabase) {
        database = db
        customDao = null
        repositoryOverride = null
        prune()
    }

    fun setDaoForTesting(dao: ErrorLogDao?) {
        customDao = dao
    }

    fun resetForTesting() {
        database = null
        customDao = null
        repositoryOverride = null
    }

    fun prune(maxEntries: Int = MAX_LOGS): Job {
        return scope.launch {
            try {
                repository.prune(maxEntries)
            } catch (_: Exception) {
                // Prevent DB errors from interrupting pruning
            }
        }
    }

    fun log(message: String): Job {
        val logEntry = ErrorLog(
            timestamp = System.currentTimeMillis(),
            buildCommit = BuildConfig.GIT_COMMIT,
            lastAction = UserActionTracker.lastAction,
            screen = UserActionTracker.currentScreen,
            errorMessage = message,
        )

        return scope.launch {
            try {
                repository.insert(logEntry)
            } catch (_: Exception) {
                // Prevent DB errors from crashing app or stopping future logs
            }
        }
    }
}
