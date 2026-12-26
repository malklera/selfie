package ar.mimbi.selfie.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CameraResolutionRepositoryTest {

    private lateinit var context: Context
    private lateinit var fakeResolver: FakeCameraResolutionResolver

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        fakeResolver = FakeCameraResolutionResolver()
        CameraResolutionRepository.setResolverForTesting(fakeResolver)
        CameraResolutionRepository.clearCache()
    }

    @After
    fun tearDown() {
        CameraResolutionRepository.resetForTesting()
    }

    @Test
    fun testCacheMissLoadAndCacheHit() = runBlocking {
        val expectedSizes = NativeSizes(
            aspect = 4.0f / 3.0f,
            sizes = listOf(
                CameraResolution(3024, 4032),
                CameraResolution(2448, 3264)
            )
        )
        fakeResolver.nativeSizesToReturn = expectedSizes

        // 1. Cache miss: initially getNativeSizesCached returns null and call count is 0
        assertNull(CameraResolutionRepository.getNativeSizesCached())
        assertEquals(0, fakeResolver.getNativeSizesCallCount)

        // 2. Load: getNativeSizes loads from resolver
        val loaded = CameraResolutionRepository.getNativeSizes(context)
        assertEquals(expectedSizes, loaded)
        assertEquals(1, fakeResolver.getNativeSizesCallCount)

        // 3. Cache hit: getNativeSizesCached returns loaded sizes
        assertEquals(CameraResolutionRepository.getNativeSizesCached(), expectedSizes)

        // 4. Cache hit: subsequent getNativeSizes call does not hit resolver again
        val cachedLoad = CameraResolutionRepository.getNativeSizes(context)
        assertEquals(expectedSizes, cachedLoad)
        assertEquals(1, fakeResolver.getNativeSizesCallCount)
    }

    @Test
    fun testGetMaxResolutionCachedFallback() {
        val fallbackResolution = CameraResolution(1080, 1920)
        fakeResolver.defaultResolutionToReturn = fallbackResolution

        // Cache miss: getMaxResolutionCached falls back to getDefaultResolution
        assertNull(CameraResolutionRepository.getNativeSizesCached())
        val cachedFallback = CameraResolutionRepository.getMaxResolutionCached(context)
        assertEquals(fallbackResolution, cachedFallback)
        assertEquals(1, fakeResolver.getDefaultResolutionCallCount)

        // Load cache with native sizes: getMaxResolutionCached returns first resolution
        val loadedSizes = NativeSizes(
            aspect = 4.0f / 3.0f,
            sizes = listOf(
                CameraResolution(3024, 4032),
                CameraResolution(2448, 3264)
            )
        )
        fakeResolver.nativeSizesToReturn = loadedSizes
        runBlocking { CameraResolutionRepository.getNativeSizes(context) }

        val cachedFromNative = CameraResolutionRepository.getMaxResolutionCached(context)
        assertEquals(CameraResolution(3024, 4032), cachedFromNative)
    }

    @Test
    fun testClearCacheResetsStateAndForcesReload() = runBlocking {
        val loadedSizes = NativeSizes(
            aspect = 4.0f / 3.0f,
            sizes = listOf(CameraResolution(3024, 4032))
        )
        fakeResolver.nativeSizesToReturn = loadedSizes

        // Initial load populates cache
        CameraResolutionRepository.getNativeSizes(context)
        assertNotNull(CameraResolutionRepository.getNativeSizesCached())
        assertEquals(1, fakeResolver.getNativeSizesCallCount)

        // Clear cache resets in-memory cache
        CameraResolutionRepository.clearCache()
        assertNull(CameraResolutionRepository.getNativeSizesCached())

        // Next load fetches from resolver again (cache miss)
        CameraResolutionRepository.getNativeSizes(context)
        assertEquals(2, fakeResolver.getNativeSizesCallCount)
    }

    @Test
    fun testGetMaxResolutionFallbackWhenSizesEmpty() = runBlocking {
        val fallbackResolution = CameraResolution(720, 1280)
        fakeResolver.nativeSizesToReturn = NativeSizes(4.0f / 3.0f, emptyList())
        fakeResolver.defaultResolutionToReturn = fallbackResolution

        val maxRes = CameraResolutionRepository.getMaxResolution(context)
        assertEquals(fallbackResolution, maxRes)
        assertEquals(1, fakeResolver.getDefaultResolutionCallCount)
    }

    @Test
    fun testCachePerCameraFacing() = runBlocking {
        val frontSizes = NativeSizes(4.0f / 3.0f, listOf(CameraResolution(1920, 1080)))
        val backSizes = NativeSizes(4.0f / 3.0f, listOf(CameraResolution(3840, 2160)))

        fakeResolver.frontNativeSizesToReturn = frontSizes
        fakeResolver.backNativeSizesToReturn = backSizes

        val loadedFront = CameraResolutionRepository.getNativeSizes(context, CameraFacing.FRONT)
        val loadedBack = CameraResolutionRepository.getNativeSizes(context, CameraFacing.BACK)

        assertEquals(frontSizes, loadedFront)
        assertEquals(backSizes, loadedBack)
        assertEquals(
            CameraResolutionRepository.getNativeSizesCached(CameraFacing.FRONT),
            frontSizes
        )
        assertEquals(CameraResolutionRepository.getNativeSizesCached(CameraFacing.BACK), backSizes)
    }

    private class FakeCameraResolutionResolver(
        var nativeSizesToReturn: NativeSizes = NativeSizes(4.0f / 3.0f, emptyList()),
        var frontNativeSizesToReturn: NativeSizes? = null,
        var backNativeSizesToReturn: NativeSizes? = null,
        var defaultResolutionToReturn: CameraResolution? = null
    ) : CameraResolutionResolver {

        var getNativeSizesCallCount: Int = 0
            private set

        var getDefaultResolutionCallCount: Int = 0
            private set

        override fun getNativeSizes(context: Context, facing: CameraFacing): NativeSizes {
            getNativeSizesCallCount++
            return when (facing) {
                CameraFacing.FRONT -> frontNativeSizesToReturn ?: nativeSizesToReturn
                CameraFacing.BACK -> backNativeSizesToReturn ?: nativeSizesToReturn
            }
        }

        override fun getDefaultResolution(context: Context, facing: CameraFacing): CameraResolution? {
            getDefaultResolutionCallCount++
            return defaultResolutionToReturn
        }
    }
}
