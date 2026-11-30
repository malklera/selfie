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
    const val MAX_LOGS = 1000

    private var database: AppDatabase? = null
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    fun init(context: Context) {
        database = AppDatabase.getDatabase(context)
        prune()
    }

    fun prune(maxEntries: Int = MAX_LOGS) {
        scope.launch {
            database?.errorLogDao()?.prune(maxEntries)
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
            database?.errorLogDao()?.insert(logEntry)
        }
    }
}
