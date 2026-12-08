package ar.mimbi.selfie.printing.queue

import org.junit.Assert.assertEquals
import org.junit.Test

class BitmapSamplingTest {

    @Test
    fun testExactMatchReturnsSampleSizeOne() {
        val sampleSize = BitmapSampling.calculateInSampleSize(1000, 1000, 1000, 1000)
        assertEquals(1, sampleSize)
    }

    @Test
    fun testSmallerImageReturnsSampleSizeOne() {
        val sampleSize = BitmapSampling.calculateInSampleSize(500, 500, 1000, 1000)
        assertEquals(1, sampleSize)
    }

    @Test
    fun testDoubleSizeReturnsSampleSizeTwo() {
        val sampleSize = BitmapSampling.calculateInSampleSize(2000, 2000, 1000, 1000)
        assertEquals(2, sampleSize)
    }

    @Test
    fun testQuadrupleSizeReturnsSampleSizeFour() {
        val sampleSize = BitmapSampling.calculateInSampleSize(4000, 4000, 1000, 1000)
        assertEquals(4, sampleSize)
    }

    @Test
    fun testAsymmetricDimensionsPreservesMinAndMax() {
        val sampleSize = BitmapSampling.calculateInSampleSize(4000, 2000, 1000, 500)
        assertEquals(4, sampleSize)
    }

    @Test
    fun testZeroOrNegativeRequiredDimensionsReturnsOne() {
        assertEquals(1, BitmapSampling.calculateInSampleSize(1000, 1000, 0, 0))
        assertEquals(1, BitmapSampling.calculateInSampleSize(1000, 1000, -10, 500))
    }
}
