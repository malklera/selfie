package ar.mimbi.selfie.data

import java.util.concurrent.Executor
import java.util.concurrent.Executors

/**
 * App-scoped single-thread executor for camera operations and photo capture callbacks.
 * Reused across the entire application lifecycle to avoid thread creation overhead and prevent
 * task interruption during screen rotations or recompositions.
 */
object CameraExecutor : Executor {
    private val executor = Executors.newSingleThreadExecutor { /**
                                                                *
                                                                */
                                                               runnable ->
        Thread(runnable, "selfie-camera-executor").apply {
            isDaemon = true
        }
    }

    /**
     *
     */
    override fun execute(
        /**
         *
         */
        command: Runnable) {
        executor.execute(command)
    }
}
