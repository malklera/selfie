package ar.mimbi.selfie.printing.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoSlotTest {

    @Test
    fun constructor_withValidBounds_createsPhotoSlot() {
        val slot = PhotoSlot(left = 0.0f, top = 0.0f, width = 1.0f, height = 1.0f)
        assertEquals(0.0f, slot.left, 0.0f)
        assertEquals(0.0f, slot.top, 0.0f)
        assertEquals(1.0f, slot.width, 0.0f)
        assertEquals(1.0f, slot.height, 0.0f)
    }

    @Test
    fun constructor_withExactMaxBoundaries_createsPhotoSlot() {
        // left + width == 1.001f (upper tolerance bound)
        val maxSlot = PhotoSlot(left = 0.5f, top = 0.5f, width = 0.501f, height = 0.501f)
        assertEquals(0.5f, maxSlot.left, 0.0f)
        assertEquals(0.5f, maxSlot.top, 0.0f)
        assertEquals(0.501f, maxSlot.width, 0.0f)
        assertEquals(0.501f, maxSlot.height, 0.0f)

        // left = 1.0f, top = 1.0f with tiny width/height within tolerance
        val cornerSlot = PhotoSlot(left = 1.0f, top = 1.0f, width = 0.001f, height = 0.001f)
        assertEquals(1.0f, cornerSlot.left, 0.0f)
        assertEquals(1.0f, cornerSlot.top, 0.0f)
    }

    @Test
    fun constructor_negativeLeft_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = -0.001f, top = 0.0f, width = 0.5f, height = 0.5f)
        }
        assertTrue(ex.message!!.contains("left must be in range"))
    }

    @Test
    fun constructor_leftGreaterThanOne_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 1.001f, top = 0.0f, width = 0.1f, height = 0.1f)
        }
        assertTrue(ex.message!!.contains("left must be in range"))
    }

    @Test
    fun constructor_negativeTop_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = -0.001f, width = 0.5f, height = 0.5f)
        }
        assertTrue(ex.message!!.contains("top must be in range"))
    }

    @Test
    fun constructor_topGreaterThanOne_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 1.001f, width = 0.1f, height = 0.1f)
        }
        assertTrue(ex.message!!.contains("top must be in range"))
    }

    @Test
    fun constructor_zeroOrNegativeWidth_throwsIllegalArgumentException() {
        val exZero = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 0.0f, width = 0.0f, height = 0.5f)
        }
        assertTrue(exZero.message!!.contains("width out of bounds"))

        val exNeg = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 0.0f, width = -0.5f, height = 0.5f)
        }
        assertTrue(exNeg.message!!.contains("width out of bounds"))
    }

    @Test
    fun constructor_zeroOrNegativeHeight_throwsIllegalArgumentException() {
        val exZero = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 0.0f, width = 0.5f, height = 0.0f)
        }
        assertTrue(exZero.message!!.contains("height out of bounds"))

        val exNeg = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 0.0f, width = 0.5f, height = -0.5f)
        }
        assertTrue(exNeg.message!!.contains("height out of bounds"))
    }

    @Test
    fun constructor_widthExceedingRightBoundary_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.6f, top = 0.0f, width = 0.5f, height = 0.5f)
        }
        assertTrue(ex.message!!.contains("width out of bounds"))
    }

    @Test
    fun constructor_heightExceedingBottomBoundary_throwsIllegalArgumentException() {
        val ex = assertThrows(IllegalArgumentException::class.java) {
            PhotoSlot(left = 0.0f, top = 0.6f, width = 0.5f, height = 0.5f)
        }
        assertTrue(ex.message!!.contains("height out of bounds"))
    }

    @Test
    fun dataClassProperties_equalsAndHashCodeAndCopyWork() {
        val slot1 = PhotoSlot(left = 0.1f, top = 0.2f, width = 0.3f, height = 0.4f)
        val slot2 = PhotoSlot(left = 0.1f, top = 0.2f, width = 0.3f, height = 0.4f)
        val slot3 = PhotoSlot(left = 0.2f, top = 0.2f, width = 0.3f, height = 0.4f)

        assertEquals(slot1, slot2)
        assertEquals(slot1.hashCode(), slot2.hashCode())
        assertNotEquals(slot1, slot3)

        val copied = slot1.copy(left = 0.5f)
        assertEquals(0.5f, copied.left, 0.0f)
        assertEquals(0.2f, copied.top, 0.0f)
    }
}
