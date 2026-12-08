package ar.mimbi.selfie.ui.screens

import android.os.Environment
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CaptureScreenPathTest {

    @Test
    fun testDestinationRelativePathWithPicturesSubfolder() {
        val result = destinationRelativePath("Pictures/my_events/party")
        assertEquals("${Environment.DIRECTORY_PICTURES}/my_events/party", result)
    }

    @Test
    fun testDestinationRelativePathWithPicturesRootOnly() {
        val result = destinationRelativePath("Pictures/")
        assertEquals(Environment.DIRECTORY_PICTURES, result)
    }

    @Test
    fun testDestinationRelativePathStartingWithPicturesDirectory() {
        val path = "${Environment.DIRECTORY_PICTURES}/custom"
        val result = destinationRelativePath(path)
        assertEquals(path, result)
    }

    @Test
    fun testDestinationRelativePathFallbackToSelfie() {
        val result = destinationRelativePath("DCIM/Camera")
        assertEquals("${Environment.DIRECTORY_PICTURES}/selfie", result)
    }
}
