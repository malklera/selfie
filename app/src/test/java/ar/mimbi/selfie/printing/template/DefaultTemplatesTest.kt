package ar.mimbi.selfie.printing.template

import ar.mimbi.selfie.printing.model.ColorMode
import ar.mimbi.selfie.printing.model.MediaSize
import ar.mimbi.selfie.printing.model.PhotoSlot
import ar.mimbi.selfie.printing.model.PrintTemplate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefaultTemplatesTest {

    @Test
    fun allTemplates_isNotEmptyAndHasUniqueIds() {
        val templates = DefaultTemplates.ALL_TEMPLATES
        assertTrue(templates.isNotEmpty())

        val ids = templates.map(PrintTemplate::id)
        assertEquals(ids.size, ids.distinct().size)
    }

    @Test
    fun allTemplates_containsExpectedDefaultTemplates() {
        val templates = DefaultTemplates.ALL_TEMPLATES
        assertTrue(templates.contains(DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE))
        assertTrue(templates.contains(DefaultTemplates.TEMPLATE_DOUBLE_STRIP))
        assertTrue(templates.contains(DefaultTemplates.TEMPLATE_4_PHOTOS))
    }

    @Test
    fun getById_withValidId_returnsCorrectTemplate() {
        val expected1 = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        val expected2 = DefaultTemplates.TEMPLATE_DOUBLE_STRIP
        val expected3 = DefaultTemplates.TEMPLATE_4_PHOTOS

        assertEquals(expected1, DefaultTemplates.getById(1))
        assertEquals(expected2, DefaultTemplates.getById(2))
        assertEquals(expected3, DefaultTemplates.getById(3))
    }

    @Test
    fun getById_withNullOrUnknownId_returnsFallbackSinglePhotoTemplate() {
        val fallback = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE

        assertEquals(fallback, DefaultTemplates.getById(null))
        assertEquals(fallback, DefaultTemplates.getById(-1))
        assertEquals(fallback, DefaultTemplates.getById(0))
        assertEquals(fallback, DefaultTemplates.getById(999))
    }

    @Test
    fun allTemplates_satisfyDefaultAttributeInvariants() {
        for (template in DefaultTemplates.ALL_TEMPLATES) {
            assertTrue("Template ID must be positive", template.id > 0)
            assertTrue("Description must not be blank", template.description.isNotBlank())
            assertTrue("Template must contain at least one slot", template.slotCount > 0)
            assertEquals("slotCount property must equal slots.size", template.slots.size, template.slotCount)

            assertEquals(MediaSize.ISO_A4, template.mediaSize)
            assertEquals(ColorMode.COLOR, template.colorMode)
            assertEquals(300, template.dpi)
            assertEquals("Alta (300 DPI)", template.quality)
            assertEquals(1, template.version)
            assertEquals(21.0f, template.widthCm, 0.001f)
            assertEquals(29.7f, template.heightCm, 0.001f)
            assertEquals("A4", template.pageType)
        }
    }

    @Test
    fun allTemplates_slotsSatisfyBoundaryAndNonOverlapInvariants() {
        for (template in DefaultTemplates.ALL_TEMPLATES) {
            for (slot in template.slots) {
                assertTrue("Slot left in 0..1", (slot.left in 0.0f..1.0f))
                assertTrue("Slot top in 0..1", (slot.top in 0.0f..1.0f))
                assertTrue("Slot width > 0", slot.width > 0.0f)
                assertTrue("Slot height > 0", slot.height > 0.0f)
                assertTrue("Slot left + width <= 1.001", slot.left + slot.width <= 1.001f)
                assertTrue("Slot top + height <= 1.001", slot.top + slot.height <= 1.001f)
            }

            // Check no pair of slots within the same template overlap
            val slots = template.slots
            for (i in slots.indices) {
                for (j in i + 1 until slots.size) {
                    assertFalse(
                        "Slots at index $i and $j in template '${template.description}' must not overlap",
                        slotsOverlap(slots[i], slots[j]),
                    )
                }
            }
        }
    }

    @Test
    fun templateFullWidthSingle_geometryInvariants() {
        val template = DefaultTemplates.TEMPLATE_FULL_WIDTH_SINGLE
        assertEquals(1, template.id)
        assertEquals(1, template.slotCount)

        val slot = template.slots[0]
        assertEquals(0.0f, slot.left, 0.001f)
        assertEquals(0.0f, slot.top, 0.001f)
        assertEquals(1.0f, slot.width, 0.001f)
        assertEquals(1.0f, slot.height, 0.001f)
    }

    @Test
    fun templateDoubleStrip_geometryAndGapInvariants() {
        val template = DefaultTemplates.TEMPLATE_DOUBLE_STRIP
        assertEquals(2, template.id)
        assertEquals(2, template.slotCount)

        val topSlot = template.slots[0]
        val bottomSlot = template.slots[1]

        assertEquals(0.0f, topSlot.left, 0.001f)
        assertEquals(0.0f, topSlot.top, 0.001f)
        assertEquals(1.0f, topSlot.width, 0.001f)

        assertEquals(0.0f, bottomSlot.left, 0.001f)
        assertEquals(1.0f, bottomSlot.width, 0.001f)
        assertEquals(1.0f, bottomSlot.top + bottomSlot.height, 0.001f) // touches bottom edge

        // 2mm vertical gap on A4 height (297 mm)
        val gapMm = (bottomSlot.top - (topSlot.top + topSlot.height)) * 297.0f
        assertEquals(2.0f, gapMm, 0.01f)
    }

    @Test
    fun template4Photos_geometryAndGapInvariants() {
        val template = DefaultTemplates.TEMPLATE_4_PHOTOS
        assertEquals(3, template.id)
        assertEquals(4, template.slotCount)

        val topLeft = template.slots[0]
        val topRight = template.slots[1]
        val bottomLeft = template.slots[2]
        val bottomRight = template.slots[3]

        // Outer edges touch page boundaries (0mm margins)
        assertEquals(0.0f, topLeft.left, 0.001f)
        assertEquals(0.0f, topLeft.top, 0.001f)

        assertEquals(0.0f, topRight.top, 0.001f)
        assertEquals(1.0f, topRight.left + topRight.width, 0.001f) // touches right edge

        assertEquals(0.0f, bottomLeft.left, 0.001f)
        assertEquals(1.0f, bottomLeft.top + bottomLeft.height, 0.001f) // touches bottom edge

        assertEquals(1.0f, bottomRight.left + bottomRight.width, 0.001f) // touches right edge
        assertEquals(1.0f, bottomRight.top + bottomRight.height, 0.001f) // touches bottom edge

        // 2mm horizontal gap between columns on A4 width (210 mm)
        val horizontalGapMm = (topRight.left - (topLeft.left + topLeft.width)) * 210.0f
        assertEquals(2.0f, horizontalGapMm, 0.01f)

        // 2mm vertical gap between rows on A4 height (297 mm)
        val verticalGapMm = (bottomLeft.top - (topLeft.top + topLeft.height)) * 297.0f
        assertEquals(2.0f, verticalGapMm, 0.01f)
    }

    /**
     * Checks if two PhotoSlots overlap in 2D space.
     * Touching edges (where boundary difference is practically 0) is allowed and not considered an overlap.
     */
    private fun slotsOverlap(a: PhotoSlot, b: PhotoSlot): Boolean {
        val epsilon = 0.0001f
        val aRight = a.left + a.width
        val aBottom = a.top + a.height
        val bRight = b.left + b.width
        val bBottom = b.top + b.height

        val horizontalOverlap = a.left < bRight - epsilon && b.left < aRight - epsilon
        val verticalOverlap = a.top < bBottom - epsilon && b.top < aBottom - epsilon

        return horizontalOverlap && verticalOverlap
    }
}
