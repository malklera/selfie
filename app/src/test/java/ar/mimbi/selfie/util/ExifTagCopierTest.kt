package ar.mimbi.selfie.util

import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertTrue
import org.junit.Test

class ExifTagCopierTest {

    @Test
    fun testTagsToCopyContainsEssentialExifKeys() {
        val tags = ExifTagCopier.TAGS_TO_COPY.toSet()

        assertTrue(tags.contains(ExifInterface.TAG_DATETIME))
        assertTrue(tags.contains(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertTrue(tags.contains(ExifInterface.TAG_MAKE))
        assertTrue(tags.contains(ExifInterface.TAG_MODEL))
        assertTrue(tags.contains(ExifInterface.TAG_GPS_LATITUDE))
        assertTrue(tags.contains(ExifInterface.TAG_GPS_LONGITUDE))
    }
}
