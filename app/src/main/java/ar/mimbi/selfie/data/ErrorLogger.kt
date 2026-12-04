package ar.mimbi.selfie.data

import android.content.Context
import ar.mimbi.selfie.BuildConfig
import ar.mimbi.selfie.data.db.AppDatabase
import ar.mimbi.selfie.data.db.ErrorLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object ErrorLogger {
    const val MAX_LOGS: Int = 1000

    private var database: AppDatabase? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun init(context: Context) {
        database = AppDatabase.getDatabase(context)
        prune()
    }

    fun prune(maxEntries: Int = MAX_LOGS) {
        scope.launch {
            try {
                database?.errorLogDao()?.prune(maxEntries)
            } catch (_: Exception) {
                // Prevent DB errors from interrupting pruning
            }
        }
    }

    fun log(message: String) {
        val logEntry = ErrorLog(
            timestamp = System.currentTimeMillis(),
            buildCommit = BuildConfig.GIT_COMMIT,
            lastAction = UserActionTracker.lastAction,
            screen = UserActionTracker.currentScreen,
            errorMessage = message,
        )
        
        scope.launch {
            try {
                database?.errorLogDao()?.insert(logEntry)
            } catch (_: Exception) {
                // Prevent DB errors from crashing app or stopping future logs
            }
        }
    }
}
