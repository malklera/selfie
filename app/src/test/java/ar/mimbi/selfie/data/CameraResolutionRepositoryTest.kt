package ar.mimbi.selfie.data

import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

class CameraResolutionRepositoryTest {

    @Before
    fun setUp() {
        CameraResolutionRepository.clearCache()
    }

    @Test
    fun testCacheInitiallyNull() {
        assertNull(CameraResolutionRepository.getNativeSizesCached())
    }

    @Test
    fun testClearCacheResetsState() {
        assertNull(CameraResolutionRepository.getNativeSizesCached())
        CameraResolutionRepository.clearCache()
        assertNull(CameraResolutionRepository.getNativeSizesCached())
    }
}
