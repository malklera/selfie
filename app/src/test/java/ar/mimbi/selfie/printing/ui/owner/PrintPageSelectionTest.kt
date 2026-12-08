package ar.mimbi.selfie.printing.ui.owner

import ar.mimbi.selfie.printing.model.PrintPage
import ar.mimbi.selfie.printing.model.PrintPageStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrintPageSelectionTest {

    private fun createDummyPage(id: Long, status: PrintPageStatus): PrintPage {
        return PrintPage(
            id = id,
            templateId = 1,
            templateVersion = 1,
            templateSnapshotJson = "",
            pageNumber = 1,
            slotCount = 1,
            status = status
        )
    }

    @Test
    fun testIsSelectableStatuses() {
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.READY, 0))
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.FAILED, 0))
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.CANCELED, 0))
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.SENT, 0))
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.PRINTED, 0))

        // INCOMPLETE status only selectable if itemCount > 0
        assertTrue(PrintPageSelection.isSelectable(PrintPageStatus.INCOMPLETE, 1))
        assertFalse(PrintPageSelection.isSelectable(PrintPageStatus.INCOMPLETE, 0))
    }

    @Test
    fun testRequiresLongPressToSelect() {
        assertTrue(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.SENT))
        assertTrue(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.PRINTED))
        assertTrue(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.CANCELED))
        assertTrue(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.INCOMPLETE))

        assertFalse(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.READY))
        assertFalse(PrintPageSelection.requiresLongPressToSelect(PrintPageStatus.FAILED))
    }

    @Test
    fun testFilterSelectAllEligibleOnlyKeepsReadyPages() {
        val readyPage = createDummyPage(1, PrintPageStatus.READY)
        val failedPage = createDummyPage(2, PrintPageStatus.FAILED)
        val printedPage = createDummyPage(3, PrintPageStatus.PRINTED)

        val pages = listOf(readyPage, failedPage, printedPage)
        val filtered = PrintPageSelection.filterSelectAllEligible(pages)

        assertEquals(1, filtered.size)
        assertEquals(readyPage.id, filtered[0].id)
    }
}
