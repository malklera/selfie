package ar.mimbi.selfie.printing.queue

/**
 * Pure helper for calculating downsampling factors when decoding bitmaps.
 */
object BitmapSampling {
    /**
     * Calculates the power-of-two sample size for decoding bitmaps based on original image
     * dimensions and requested target bounds.
     */
    @JvmStatic
    fun calculateInSampleSize(outWidth: Int, outHeight: Int, reqWidth: Int, reqHeight: Int): Int {
        val photoMax = maxOf(outWidth, outHeight)
        val photoMin = minOf(outWidth, outHeight)
        val reqMax = maxOf(reqWidth, reqHeight)
        val reqMin = minOf(reqWidth, reqHeight)

        var inSampleSize = 1

        if (reqMax > 0 && reqMin > 0) {
            while ((photoMax / (inSampleSize * 2)) >= reqMax && (photoMin / (inSampleSize * 2)) >= reqMin) {
                inSampleSize *= 2
            }
        }

        return inSampleSize
    }
}
