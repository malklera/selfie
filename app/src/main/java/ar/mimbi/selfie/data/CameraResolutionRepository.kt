package ar.mimbi.selfie.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Interface for resolving camera native sizes and default resolutions.
 */
interface CameraResolutionResolver {
    fun getNativeSizes(context: Context): NativeSizes
    fun getDefaultResolution(context: Context): CameraResolution?
}

typealias NativeSizeProvider = CameraResolutionResolver

/**
 * Default implementation of [CameraResolutionResolver] delegating to [CameraResolutionHelper].
 */
object DefaultCameraResolutionResolver : CameraResolutionResolver {
    override fun getNativeSizes(context: Context): NativeSizes {
        return CameraResolutionHelper.getNativeSizes(context)
    }

    override fun getDefaultResolution(context: Context): CameraResolution? {
        return CameraResolutionHelper.getDefaultResolution(context)
    }
}

/**
 * Repository for accessing camera resolution information.
 * Offloads camera service binder calls to [Dispatchers.IO] and caches
 * the resulting [NativeSizes] in memory to prevent main-thread binder IPC calls.
 */
object CameraResolutionRepository {

    @Volatile
    private var cachedNativeSizes: NativeSizes? = null

    @Volatile
    private var resolver: CameraResolutionResolver = DefaultCameraResolutionResolver

    /**
     * Sets a custom [CameraResolutionResolver] for testing or custom resolution provider logic.
     * Passing `null` resets the resolver to [DefaultCameraResolutionResolver].
     */
    fun setResolverForTesting(resolver: CameraResolutionResolver?) {
        this.resolver = resolver ?: DefaultCameraResolutionResolver
    }

    /**
     * Resets state and resolver back to defaults for testing.
     */
    fun resetForTesting() {
        cachedNativeSizes = null
        resolver = DefaultCameraResolutionResolver
    }

    /**
     * Retrieves the front camera's native resolutions on [Dispatchers.IO].
     * Returns the cached value if already fetched.
     */
    suspend fun getNativeSizes(
        context: Context
    ): NativeSizes = withContext(Dispatchers.IO) {
        cachedNativeSizes?.let { return@withContext it }
        val sizes = resolver.getNativeSizes(context)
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
        context: Context
    ): CameraResolution? = withContext(Dispatchers.IO) {
        val native = getNativeSizes(context)
        native.sizes.firstOrNull() ?: resolver.getDefaultResolution(context)
    }

    /**
     * Returns the max resolution using in-memory cached [NativeSizes] if available,
     * or null if not yet loaded.
     */
    fun getMaxResolutionCached(
        context: Context
    ): CameraResolution? {
        return cachedNativeSizes?.sizes?.firstOrNull() ?: resolver.getDefaultResolution(context)
    }

    /**
     * Clears the in-memory cache.
     */
    fun clearCache() {
        cachedNativeSizes = null
    }
}

