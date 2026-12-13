package ar.mimbi.selfie.ui.screens

import android.content.Context
import android.provider.OpenableColumns
import androidx.core.net.toUri
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ConfigurationScreenPathTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @Test
    fun testNullAndEmptyPathReturnsNinguna() {
        assertEquals("Ninguna", formatPathForDisplay(context, null))
        assertEquals("Ninguna", formatPathForDisplay(context, ""))
    }

    @Test
    fun testDirectFilePathFormatted() {
        val path = "/storage/emulated/0/Pictures/selfie/cover.jpg"
        val result = formatPathForDisplay(context, path)
        assertEquals("Almacenamiento interno/Pictures/selfie/cover.jpg", result)
    }

    @Test
    fun testFileUriFormatted() {
        val uri = "file:///storage/emulated/0/Download/front.png"
        val result = formatPathForDisplay(context, uri)
        assertEquals("Almacenamiento interno/Download/front.png", result)
    }

    @Test
    fun testPrimarySafDocumentUriFormatted() {
        val uri = "content://com.android.externalstorage.documents/document/primary%3APictures%2Fparty%2Fcover.jpg"
        val result = formatPathForDisplay(context, uri)
        assertEquals("Almacenamiento interno/Pictures/party/cover.jpg", result)
    }

    @Test
    fun testPrimarySafTreeUriFormatted() {
        val uri = "content://com.android.externalstorage.documents/tree/primary%3APictures%2Fselfies"
        val result = formatPathForDisplay(context, uri)
        assertEquals("Almacenamiento interno/Pictures/selfies", result)
    }

    @Test
    fun testPrimaryRootSafUriFormatted() {
        val uri = "content://com.android.externalstorage.documents/document/primary%3A"
        val result = formatPathForDisplay(context, uri)
        assertEquals("Almacenamiento interno", result)
    }

    @Test
    fun testRawDownloadsDocumentUriFormatted() {
        val uri = "content://com.android.providers.downloads.documents/document/raw%3A%2Fstorage%2Femulated%2F0%2FDownload%2Ffront.png"
        val result = formatPathForDisplay(context, uri)
        assertEquals("Almacenamiento interno/Download/front.png", result)
    }

    @Test
    fun testMediaDocumentNumericIdDoesNotShowRandomNumber() {
        // A MediaProvider document URI with docId image:1000000034
        val uri = "content://com.android.providers.media.documents/document/image%3A1000000034"
        val result = formatPathForDisplay(context, uri)
        // Must not return "image/1000000034" or "1000000034"
        assertFalse("Result should not show provider random ID 'image/1000000034'", result == "image/1000000034")
        assertFalse("Result should not be pure random number '1000000034'", result == "1000000034")
    }

    @Test
    fun testPhotoPickerUriDoesNotShowRandomNumber() {
        val uri = "content://media/picker/0/com.android.providers.media.photopicker/media/1000000034"
        val result = formatPathForDisplay(context, uri)
        assertFalse("Result should not show raw photo picker numeric ID '1000000034'", result == "1000000034")
    }

    @Test
    fun testDisplayNameFromContentResolverReturned() {
        val uri = "content://com.example.provider/images/12345".toUri()
        val roboCursor = org.robolectric.fakes.RoboCursor().apply {
            setColumnNames(listOf(OpenableColumns.DISPLAY_NAME))
            setResults(arrayOf(arrayOf("mi_portada_favorita.png")))
        }
        Shadows.shadowOf(context.contentResolver).setCursor(uri, roboCursor)

        val result = formatPathForDisplay(context, uri.toString())
        assertEquals("mi_portada_favorita.png", result)
    }
}
