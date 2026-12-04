package ar.mimbi.selfie.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Repository for accessing camera resolution information.
 * Offloads camera service binder calls to [Dispatchers.IO] and caches
 * the resulting [NativeSizes] in memory to prevent main-thread binder IPC calls.
 */
object CameraResolutionRepository {

    @Volatile
    private var cachedNativeSizes: NativeSizes? = null

    /**
     * Retrieves the front camera's native resolutions on [Dispatchers.IO].
     * Returns the cached value if already fetched.
     */
    suspend fun getNativeSizes(
        /**
         *
         */
        context: Context): NativeSizes = withContext(Dispatchers.IO) {
        cachedNativeSizes?.let { return@withContext it }
        val sizes = CameraResolutionHelper.getNativeSizes(context)
        cachedNativeSizes = sizes
        sizes
    }

    /**
     * Returns the in-memory cached [NativeSizes] if available, or null if not yet loaded.
     */
    fun getNativeSizesCached(): NativeSizes? = cachedNativeSizes

    /**
     * Retrieves the maximum supported camera resolution on [Dispatchers.IO].
     */
    suspend fun getMaxResolution(
        /**
         *
         */
        context: Context): CameraResolution? = withContext(Dispatchers.IO) {
        val native = getNativeSizes(context)
        native.sizes.firstOrNull() ?: CameraResolutionHelper.getDefaultResolution(context)
    }

    /**
     * Returns the max resolution using in-memory cached [NativeSizes] if available,
     * or null if not yet loaded.
     */
    fun getMaxResolutionCached(
        /**
         *
         */
        context: Context): CameraResolution? {
        return cachedNativeSizes?.sizes?.firstOrNull() ?: CameraResolutionHelper.getDefaultResolution(context)
    }

    /**
     * Clears the in-memory cache.
     */
    fun clearCache() {
        cachedNativeSizes = null
    }
}
