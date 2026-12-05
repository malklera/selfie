package ar.mimbi.selfie.ui.components

import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.os.Handler
import android.os.Looper
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat

/**
 * Displays an error toast with full text visibility (wrapping multi-line text if needed)
 * and an increased duration (5 seconds more than the original toast duration).
 *
 * @param context Android context
 * @param message Error message to display
 * @param isLongDuration If true, base duration is 3.5s + 5s = 8.5s (8500ms).
 *                       If false, base duration is 2s + 5s = 7s (7000ms).
 */
@Suppress("DEPRECATION")
fun showErrorToast(
    context: Context,
    message: String,
    isLongDuration: Boolean = true
) {
    val durationMs = if (isLongDuration) 8500L else 7000L
    ContextCompat.getMainExecutor(context).execute {
        try {
            val textView = TextView(context).apply {
                text = message
                setTextColor(Color.WHITE)
                setBackgroundColor(0xFFD32F2F.toInt())
                setPadding(32, 24, 32, 24)
                textSize = 16f
                typeface = Typeface.DEFAULT_BOLD
                maxLines = Int.MAX_VALUE
                isSingleLine = false
                setHorizontallyScrolling(false)
            }
            val toast = Toast(context.applicationContext).apply {
                duration = Toast.LENGTH_LONG
                view = textView
            }
            toast.show()
            repeatToastIfNeeded(toast, durationMs)
        } catch (_: Exception) {
            val fallbackToast = Toast.makeText(context, message, Toast.LENGTH_LONG).apply {
                try {
                    val tv = view?.findViewById<TextView>(android.R.id.message) ?: (view as? TextView)
                    tv?.apply {
                        maxLines = Int.MAX_VALUE
                        isSingleLine = false
                    }
                } catch (_: Exception) {}
            }
            fallbackToast.show()
            repeatToastIfNeeded(fallbackToast, durationMs)
        }
    }
}

private fun repeatToastIfNeeded(toast: Toast, durationMs: Long) {
    if (durationMs > 3500L) {
        val handler = Handler(Looper.getMainLooper())
        val startTime = System.currentTimeMillis()
        val runnable = object : Runnable {
            override fun run() {
                val elapsed = System.currentTimeMillis() - startTime
                if (elapsed < durationMs - 1000L) {
                    toast.show()
                    handler.postDelayed(this, 3000L)
                }
            }
        }
        handler.postDelayed(runnable, 3000L)
    }
}
