package ar.mimbi.selfie.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
import java.util.concurrent.atomic.AtomicInteger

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
    fun testGetMaxResolutionCachedReturnsNullOnMissAndCachedResolutionOnHit() {
        val fallbackResolution = CameraResolution(1080, 1920)
        fakeResolver.defaultResolutionToReturn = fallbackResolution

        // Cache miss: getMaxResolutionCached returns null without calling default resolution resolver
        assertNull(CameraResolutionRepository.getNativeSizesCached())
        val cachedFallback = CameraResolutionRepository.getMaxResolutionCached(context)
        assertNull(cachedFallback)
        assertEquals(0, fakeResolver.getDefaultResolutionCallCount)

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

    @Test
    fun testConcurrentGetNativeSizesCacheMissesSingleFlight() = runBlocking {
        val expectedSizes = NativeSizes(
            aspect = 4.0f / 3.0f,
            sizes = listOf(CameraResolution(3024, 4032))
        )
        fakeResolver.nativeSizesToReturn = expectedSizes

        // Launch multiple concurrent coroutines on cache miss
        val coroutinesCount = 20
        val jobs = List(coroutinesCount) {
            async(Dispatchers.IO) {
                CameraResolutionRepository.getNativeSizes(context)
            }
        }

        val results = jobs.awaitAll()

        // All coroutines get the exact same native sizes
        results.forEach { assertEquals(expectedSizes, it) }

        // Exactly 1 resolver call occurred despite 20 concurrent invocations
        assertEquals(1, fakeResolver.getNativeSizesCallCount)
    }

    private class FakeCameraResolutionResolver(
        var nativeSizesToReturn: NativeSizes = NativeSizes(4.0f / 3.0f, emptyList()),
        var frontNativeSizesToReturn: NativeSizes? = null,
        var backNativeSizesToReturn: NativeSizes? = null,
        var defaultResolutionToReturn: CameraResolution? = null
    ) : CameraResolutionResolver {

        private val _getNativeSizesCallCount = AtomicInteger(0)
        val getNativeSizesCallCount: Int get() = _getNativeSizesCallCount.get()

        private val _getDefaultResolutionCallCount = AtomicInteger(0)
        val getDefaultResolutionCallCount: Int get() = _getDefaultResolutionCallCount.get()

        override fun getNativeSizes(context: Context, facing: CameraFacing): NativeSizes {
            _getNativeSizesCallCount.incrementAndGet()
            return when (facing) {
                CameraFacing.FRONT -> frontNativeSizesToReturn ?: nativeSizesToReturn
                CameraFacing.BACK -> backNativeSizesToReturn ?: nativeSizesToReturn
            }
        }

        override fun getDefaultResolution(context: Context, facing: CameraFacing): CameraResolution? {
            _getDefaultResolutionCallCount.incrementAndGet()
            return defaultResolutionToReturn
        }
    }
}
