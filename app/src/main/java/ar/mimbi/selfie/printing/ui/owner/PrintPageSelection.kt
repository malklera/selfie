package ar.mimbi.selfie.printing.ui.owner

import ar.mimbi.selfie.printing.model.PrintPage
import ar.mimbi.selfie.printing.model.PrintPageStatus

/**
 * Pure predicates governing selection states and eligibility rules for queue items.
 */
object PrintPageSelection {

    /**
     * Returns true if the page can be selected by the user.
     */
    fun isSelectable(page: PrintPage): Boolean {
        return isSelectable(page.status, page.itemCount)
    }

    /**
     * Returns true if a page with [status] and [itemCount] is selectable.
     */
    fun isSelectable(status: PrintPageStatus, itemCount: Int): Boolean {
        return status == PrintPageStatus.READY ||
                status == PrintPageStatus.FAILED ||
                status == PrintPageStatus.CANCELED ||
                status == PrintPageStatus.SENT ||
                status == PrintPageStatus.PRINTED ||
                (status == PrintPageStatus.INCOMPLETE && itemCount > 0)
    }

    /**
     * Returns true if the page requires a long-press gesture to select.
     */
    fun requiresLongPressToSelect(page: PrintPage): Boolean {
        return requiresLongPressToSelect(page.status)
    }

    /**
     * Returns true if a page with [status] requires a long-press gesture to select.
     */
    fun requiresLongPressToSelect(status: PrintPageStatus): Boolean {
        return status == PrintPageStatus.SENT ||
                status == PrintPageStatus.PRINTED ||
                status == PrintPageStatus.CANCELED ||
                status == PrintPageStatus.INCOMPLETE
    }

    /**
     * Returns true if the page is eligible to be included when using "Select All".
     */
    fun isEligibleForSelectAll(page: PrintPage): Boolean {
        return page.status == PrintPageStatus.READY
    }

    /**
     * Filters a list of pages to return only those eligible for "Select All".
     */
    fun filterSelectAllEligible(pages: List<PrintPage>): List<PrintPage> {
        return pages.filter { isEligibleForSelectAll(it) }
    }
}
