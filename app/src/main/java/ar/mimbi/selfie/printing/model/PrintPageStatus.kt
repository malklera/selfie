package ar.mimbi.selfie.printing.model

import android.content.Context
import androidx.annotation.StringRes
import ar.mimbi.selfie.R

enum class PrintPageStatus(@param:StringRes val labelRes: Int) {
    INCOMPLETE(R.string.status_incomplete), // Accepts more photos; itemCount < slotCount
    READY(R.string.status_ready),        // Full; eligible for normal print
    SENT(R.string.status_sent),       // Included in an Android print job
    PRINTING(R.string.status_printing),   // Optional, for Android job in progress
    BLOCKED(R.string.status_blocked),   // Optional, printer blocked
    PRINTED(R.string.status_printed),     // Job completed successfully
    FAILED(R.string.status_failed),      // Render or print failure; retryable
    CANCELED(R.string.status_canceled);   // Job canceled; retryable

    fun getLabel(context: Context): String = context.getString(labelRes)

    val labelSpanish: String
        get() = when (this) {
            INCOMPLETE -> "Incompleta"
            READY -> "Lista"
            SENT -> "Enviada"
            PRINTING -> "Imprimiendo"
            BLOCKED -> "Bloqueada"
            PRINTED -> "Impresa"
            FAILED -> "Fallida"
            CANCELED -> "Cancelada"
        }
}
