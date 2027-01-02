package ar.mimbi.selfie

import android.content.Context
import android.content.ContextWrapper
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraAccessException
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraManager
import android.util.Size
import androidx.test.core.app.ApplicationProvider
import ar.mimbi.selfie.data.CameraFacing
import ar.mimbi.selfie.data.CameraResolution
import ar.mimbi.selfie.data.CameraResolutionHelper
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow

@RunWith(RobolectricTestRunner::class)
@Config(
    sdk = [34],
    shadows = [
        ShadowCustomCameraManager::class,
        ShadowCustomCameraCharacteristics::class,
        ShadowCustomStreamConfigurationMap::class
    ]
)
class CameraResolutionHelperTest {

    private lateinit var context: Context
    private lateinit var shadowCameraManager: ShadowCustomCameraManager

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val cameraManager = context.getSystemService(Context.CAMERA_SERVICE) as CameraManager
        shadowCameraManager = Shadow.extract(cameraManager)
        shadowCameraManager.cameraIdListToReturn = emptyArray()
        shadowCameraManager.characteristicsMap.clear()
        shadowCameraManager.shouldThrowException = false
    }

    private fun createFakeCameraCharacteristics(
        lensFacing: Int,
        jpegSizes: Array<Size>? = null,
        surfaceTextureSizes: Array<Size>? = null
    ): CameraCharacteristics {
        val chars = Shadow.newInstanceOf(CameraCharacteristics::class.java)
        val shadowChars = Shadow.extract<ShadowCustomCameraCharacteristics>(chars)
        shadowChars.set(CameraCharacteristics.LENS_FACING, lensFacing)

        if (jpegSizes != null || surfaceTextureSizes != null) {
            val streamMap = Shadow.newInstanceOf(android.hardware.camera2.params.StreamConfigurationMap::class.java)
            val shadowStreamMap = Shadow.extract<ShadowCustomStreamConfigurationMap>(streamMap)
            shadowStreamMap.jpegSizes = jpegSizes
            shadowStreamMap.surfaceTextureSizes = surfaceTextureSizes
            shadowChars.set(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP, streamMap)
        }

        return chars
    }

    @Test
    fun testParseResolution_valid() {
        val res = CameraResolutionHelper.parseResolution("1080x1920")
        assertNotNull(res)
        assertEquals(1080, (res ?: return).width)
        assertEquals(1920, res.height)
        assertEquals("1080 x 1920", res.displayText)
        assertEquals("1080x1920", res.key)
        assertTrue(res.is9To16)
        assertFalse(res.is3To4)
    }

    @Test
    fun testParseResolution_withUppercaseX() {
        val res = CameraResolutionHelper.parseResolution("1920X1080")
        assertNotNull(res)
        assertEquals(1080, (res ?: return).width)
        assertEquals(1920, res.height)
    }

    @Test
    fun testParseResolution_whitespace() {
        val res1 = CameraResolutionHelper.parseResolution("  1080  x  1920  ")
        assertNotNull(res1)
        assertEquals(1080, res1?.width)
        assertEquals(1920, res1?.height)

        val res2 = CameraResolutionHelper.parseResolution(" 1920 X 1080 ")
        assertNotNull(res2)
        assertEquals(1080, res2?.width)
        assertEquals(1920, res2?.height)

        val res3 = CameraResolutionHelper.parseResolution(" 720 \t x \n 1280 ")
        assertNotNull(res3)
        assertEquals(720, res3?.width)
        assertEquals(1280, res3?.height)
    }

    @Test
    fun testParseResolution_uppercaseAndMixedSeparators() {
        val res1 = CameraResolutionHelper.parseResolution("1080X1920")
        assertNotNull(res1)
        assertEquals(1080, res1?.width)
        assertEquals(1920, res1?.height)

        val res2 = CameraResolutionHelper.parseResolution("1920X1080")
        assertNotNull(res2)
        assertEquals(1080, res2?.width)
        assertEquals(1920, res2?.height)
    }

    @Test
    fun testParseResolution_extraSegments() {
        assertNull(CameraResolutionHelper.parseResolution("1080x1920x60"))
        assertNull(CameraResolutionHelper.parseResolution("1080x1920x"))
        assertNull(CameraResolutionHelper.parseResolution("x1080x1920"))
        assertNull(CameraResolutionHelper.parseResolution("1080x1920x30x40"))
    }

    @Test
    fun testParseResolution_negativeAndZeroValues() {
        assertNull(CameraResolutionHelper.parseResolution("-1080x1920"))
        assertNull(CameraResolutionHelper.parseResolution("1080x-1920"))
        assertNull(CameraResolutionHelper.parseResolution("-1080x-1920"))
        assertNull(CameraResolutionHelper.parseResolution("0x1920"))
        assertNull(CameraResolutionHelper.parseResolution("1080x0"))
        assertNull(CameraResolutionHelper.parseResolution("0x0"))
    }

    @Test
    fun testParseResolution_overflowValues() {
        assertNull(CameraResolutionHelper.parseResolution("99999999999999999999x1920"))
        assertNull(CameraResolutionHelper.parseResolution("1080x99999999999999999999"))
        assertNull(CameraResolutionHelper.parseResolution("99999999999999999999x99999999999999999999"))
    }

    @Test
    fun testParseResolution_invalid() {
        assertNull(CameraResolutionHelper.parseResolution(null))
        assertNull(CameraResolutionHelper.parseResolution(""))
        assertNull(CameraResolutionHelper.parseResolution("   "))
        assertNull(CameraResolutionHelper.parseResolution("   \t \n  "))
        assertNull(CameraResolutionHelper.parseResolution("invalid"))
        assertNull(CameraResolutionHelper.parseResolution("1080"))
        assertNull(CameraResolutionHelper.parseResolution("1080x"))
        assertNull(CameraResolutionHelper.parseResolution("x1920"))
        assertNull(CameraResolutionHelper.parseResolution("1080xabc"))
    }

    @Test
    fun testAspectRatioDetection() {
        val resFhd16to9 = CameraResolution(1080, 1920)
        assertTrue(resFhd16to9.is9To16)
        assertFalse(resFhd16to9.is3To4)

        val resHd16to9 = CameraResolution(720, 1280)
        assertTrue(resHd16to9.is9To16)
        assertFalse(resHd16to9.is3To4)

        val res4k16to9 = CameraResolution(2160, 3840)
        assertTrue(res4k16to9.is9To16)
        assertFalse(res4k16to9.is3To4)

        val res12Mp4to3 = CameraResolution(3000, 4000)
        assertTrue(res12Mp4to3.is3To4)
        assertFalse(res12Mp4to3.is9To16)

        val res4to3VGA = CameraResolution(480, 640)
        assertTrue(res4to3VGA.is3To4)
        assertFalse(res4to3VGA.is9To16)

        val res1to1 = CameraResolution(1080, 1080)
        assertFalse(res1to1.is9To16)
        assertFalse(res1to1.is3To4)
    }

    @Test
    fun testTotalPixelsCalculation() {
        val res = CameraResolution(1080, 1920)
        assertEquals(1080L * 1920L, res.totalPixels)
    }

    @Test
    fun testNativeAspectFiltering() {
        val sizes = listOf(
            CameraResolution(3024, 4032), // 12 MP (4:3) -> largest
            CameraResolution(2160, 3840), // 4K (16:9) -> non-native aspect
            CameraResolution(2448, 3264), // 8 MP (4:3)
            CameraResolution(1080, 1920), // FHD (16:9) -> non-native aspect
            CameraResolution(480, 640)    // VGA (4:3)
        )

        val nativeSizes = CameraResolutionHelper.filterNativeSizes(sizes)

        // Native aspect ratio should be 4032 / 3024 = 1.3333334
        assertEquals(4032.0f / 3024.0f, nativeSizes.aspect, 0.01f)

        // Only 4:3 resolutions should remain
        assertEquals(3, nativeSizes.sizes.size)
        assertEquals("3024x4032", nativeSizes.sizes[0].key)
        assertEquals("2448x3264", nativeSizes.sizes[1].key)
        assertEquals("480x640", nativeSizes.sizes[2].key)
    }

    @Test
    fun testEstimateFileSize() {
        val pixels = 12_192_768L // 4032 x 3024
        val estimatedMb = CameraResolutionHelper.estimateFileSize(pixels)
        assertEquals(4.069, estimatedMb, 0.01)

        assertEquals(0.0, CameraResolutionHelper.estimateFileSize(0), 0.001)
        assertEquals(0.0, CameraResolutionHelper.estimateFileSize(-100), 0.001)
    }

    @Test
    fun testGetNativeSizes_missingCameraManager() {
        val contextWithoutCameraService = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                if (Context.CAMERA_SERVICE == name) return null
                return super.getSystemService(name)
            }
        }
        val result = CameraResolutionHelper.getNativeSizes(contextWithoutCameraService, CameraFacing.FRONT)
        assertEquals(4.0f / 3.0f, result.aspect, 0.001f)
        assertTrue(result.sizes.isEmpty())
    }

    @Test
    fun testGetNativeSizes_emptyCameraList() {
        shadowCameraManager.cameraIdListToReturn = emptyArray()

        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(4.0f / 3.0f, result.aspect, 0.001f)
        assertTrue(result.sizes.isEmpty())
    }

    @Test
    fun testGetNativeSizes_matchingFacingPresent() {
        val frontChars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(4032, 3024), Size(1920, 1080), Size(3264, 2448))
        )
        val backChars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_BACK,
            jpegSizes = arrayOf(Size(3840, 2160), Size(1280, 720))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0", "1")
        shadowCameraManager.characteristicsMap["0"] = frontChars
        shadowCameraManager.characteristicsMap["1"] = backChars

        val frontResult = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(4032.0f / 3024.0f, frontResult.aspect, 0.01f)
        assertEquals(2, frontResult.sizes.size)
        assertEquals(CameraResolution(3024, 4032), frontResult.sizes[0])
        assertEquals(CameraResolution(2448, 3264), frontResult.sizes[1])

        val backResult = CameraResolutionHelper.getNativeSizes(context, CameraFacing.BACK)
        assertEquals(3840.0f / 2160.0f, backResult.aspect, 0.01f)
        assertEquals(2, backResult.sizes.size)
        assertEquals(CameraResolution(2160, 3840), backResult.sizes[0])
        assertEquals(CameraResolution(720, 1280), backResult.sizes[1])
    }

    @Test
    fun testGetNativeSizes_requestedFacingAbsent_fallsBackToFirstCamera() {
        val frontChars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(1920, 1080))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = frontChars

        // Request BACK facing when only FRONT camera exists
        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.BACK)
        assertEquals(1920.0f / 1080.0f, result.aspect, 0.01f)
        assertEquals(1, result.sizes.size)
        assertEquals(CameraResolution(1080, 1920), result.sizes[0])
    }

    @Test
    fun testGetNativeSizes_jpegNull_fallsBackToSurfaceTexture() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = null,
            surfaceTextureSizes = arrayOf(Size(1920, 1080), Size(1280, 720))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(1920.0f / 1080.0f, result.aspect, 0.01f)
        assertEquals(2, result.sizes.size)
        assertEquals(CameraResolution(1080, 1920), result.sizes[0])
        assertEquals(CameraResolution(720, 1280), result.sizes[1])
    }

    @Test
    fun testGetNativeSizes_bothJpegAndSurfaceTextureNull() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = null,
            surfaceTextureSizes = null
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(4.0f / 3.0f, result.aspect, 0.001f)
        assertTrue(result.sizes.isEmpty())
    }

    @Test
    fun testGetNativeSizes_duplicateSizesDeduplicated() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(1920, 1080), Size(1080, 1920), Size(1920, 1080))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(1, result.sizes.size)
        assertEquals(CameraResolution(1080, 1920), result.sizes[0])
    }

    @Test
    fun testGetNativeSizes_exceptionHandling() {
        shadowCameraManager.shouldThrowException = true

        val result = CameraResolutionHelper.getNativeSizes(context, CameraFacing.FRONT)
        assertEquals(4.0f / 3.0f, result.aspect, 0.001f)
        assertTrue(result.sizes.isEmpty())
    }

    @Test
    fun testGetDefaultResolution_prefers9To16Over3To4() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(1920, 1080), Size(1280, 720), Size(4000, 3000))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNotNull(defaultRes)
        assertEquals(CameraResolution(1080, 1920), defaultRes)
    }

    @Test
    fun testGetDefaultResolution_fallsBackTo3To4When9To16Absent() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(4000, 3000), Size(3264, 2448))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNotNull(defaultRes)
        assertEquals(CameraResolution(3000, 4000), defaultRes)
    }

    @Test
    fun testGetDefaultResolution_returnsNullWhenNo9To16Or3To4() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(1080, 1080))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNull(defaultRes)
    }

    @Test
    fun testGetDefaultResolution_missingCameraManager() {
        val contextWithoutCameraService = object : ContextWrapper(context) {
            override fun getSystemService(name: String): Any? {
                if (Context.CAMERA_SERVICE == name) return null
                return super.getSystemService(name)
            }
        }
        val defaultRes = CameraResolutionHelper.getDefaultResolution(contextWithoutCameraService, CameraFacing.FRONT)
        assertNull(defaultRes)
    }

    @Test
    fun testGetDefaultResolution_emptyCameraList() {
        shadowCameraManager.cameraIdListToReturn = emptyArray()

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNull(defaultRes)
    }

    @Test
    fun testGetDefaultResolution_requestedFacingAbsent_fallsBackToFirstCamera() {
        val frontChars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = arrayOf(Size(1920, 1080))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = frontChars

        // Request BACK facing when only FRONT camera exists
        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.BACK)
        assertNotNull(defaultRes)
        assertEquals(CameraResolution(1080, 1920), defaultRes)
    }

    @Test
    fun testGetDefaultResolution_jpegNull_fallsBackToSurfaceTexture() {
        val chars = createFakeCameraCharacteristics(
            lensFacing = CameraCharacteristics.LENS_FACING_FRONT,
            jpegSizes = null,
            surfaceTextureSizes = arrayOf(Size(1920, 1080))
        )

        shadowCameraManager.cameraIdListToReturn = arrayOf("0")
        shadowCameraManager.characteristicsMap["0"] = chars

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNotNull(defaultRes)
        assertEquals(CameraResolution(1080, 1920), defaultRes)
    }

    @Test
    fun testGetDefaultResolution_exceptionHandling() {
        shadowCameraManager.shouldThrowException = true

        val defaultRes = CameraResolutionHelper.getDefaultResolution(context, CameraFacing.FRONT)
        assertNull(defaultRes)
    }
}

@Implements(CameraManager::class)
class ShadowCustomCameraManager {
    var cameraIdListToReturn: Array<String> = emptyArray()
    var characteristicsMap: MutableMap<String, CameraCharacteristics> = mutableMapOf()
    var shouldThrowException: Boolean = false

    @Implementation
    fun getCameraIdList(): Array<String> {
        if (shouldThrowException) {
            throw CameraAccessException(CameraAccessException.CAMERA_ERROR, "Simulated camera error")
        }
        return cameraIdListToReturn
    }

    @Implementation
    fun getCameraCharacteristics(cameraId: String): CameraCharacteristics {
        if (shouldThrowException) {
            throw CameraAccessException(CameraAccessException.CAMERA_ERROR, "Simulated camera error")
        }
        return characteristicsMap[cameraId]
            ?: throw IllegalArgumentException("Unknown camera $cameraId")
    }
}

@Implements(CameraCharacteristics::class)
class ShadowCustomCameraCharacteristics {
    private val values = mutableMapOf<CameraCharacteristics.Key<*>, Any?>()

    fun <T> set(key: CameraCharacteristics.Key<T>, value: T?) {
        values[key] = value
    }

    @Implementation
    fun <T> get(key: CameraCharacteristics.Key<T>): T? {
        @Suppress("UNCHECKED_CAST")
        return values[key] as T?
    }
}

@Implements(android.hardware.camera2.params.StreamConfigurationMap::class)
class ShadowCustomStreamConfigurationMap {
    var jpegSizes: Array<Size>? = null
    var surfaceTextureSizes: Array<Size>? = null

    @Implementation
    fun getOutputSizes(format: Int): Array<Size>? {
        if (format == ImageFormat.JPEG) {
            return jpegSizes
        }
        return null
    }

    @Implementation
    fun <T> getOutputSizes(klass: Class<T>): Array<Size>? {
        if (klass == SurfaceTexture::class.java) {
            return surfaceTextureSizes
        }
        return null
    }
}
