package ar.mimbi.selfie.util

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.util.TimeZone

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExifTagCopierTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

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

    @Test
    fun formatExifDateTime_formatsAsStrict24HourISO() {
        // Timestamp corresponding to 2025-02-25 21:43:20 UTC -> 18:43:20 GMT-03:00
        val timestamp = 1740519800000L
        val tz = TimeZone.getTimeZone("GMT-03:00")

        val formattedDateTime = ExifTagCopier.formatExifDateTime(timestamp, tz)
        assertEquals("2025:02:25 18:43:20", formattedDateTime)

        val formattedOffset = ExifTagCopier.formatExifOffset(timestamp, tz)
        assertEquals("-03:00", formattedOffset)
    }

    @Test
    fun applyExifAttributes_setsRequiredMetadataOnJpeg() {
        val imageFile = createJpegFile(width = 20, height = 30)

        val exif = ExifInterface(imageFile.absolutePath)
        val timestamp = 1740519800000L
        val fixedTimeZone = TimeZone.getTimeZone("GMT-03:00")

        ExifTagCopier.applyExifAttributes(
            exif = exif,
            bitmapWidth = 20,
            bitmapHeight = 30,
            originalExif = null,
            timestampMillis = timestamp,
            timeZone = fixedTimeZone,
            manufacturer = "TestBrand",
            model = "TestModel",
            software = "Selfie by Malklera v1.0.0"
        )
        exif.saveAttributes()

        // Read back attributes
        val readExif = ExifInterface(imageFile.absolutePath)
        assertEquals("Selfie by Malklera v1.0.0", readExif.getAttribute(ExifInterface.TAG_SOFTWARE))
        assertEquals("TestBrand", readExif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals("TestModel", readExif.getAttribute(ExifInterface.TAG_MODEL))
        assertEquals("20", readExif.getAttribute(ExifInterface.TAG_IMAGE_WIDTH))
        assertEquals("30", readExif.getAttribute(ExifInterface.TAG_IMAGE_LENGTH))
        assertEquals("2025:02:25 18:43:20", readExif.getAttribute(ExifInterface.TAG_DATETIME))
        assertEquals("2025:02:25 18:43:20", readExif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL))
        assertEquals("2025:02:25 18:43:20", readExif.getAttribute(ExifInterface.TAG_DATETIME_DIGITIZED))
        assertEquals("-03:00", readExif.getAttribute(ExifInterface.TAG_OFFSET_TIME_ORIGINAL))
    }

    private fun createJpegFile(width: Int, height: Int): File {
        val file = tempFolder.newFile("test_photo.jpg")
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, 90, out)
        }
        return file
    }
}
