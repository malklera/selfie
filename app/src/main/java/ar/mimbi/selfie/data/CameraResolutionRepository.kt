package ar.mimbi.selfie.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Interface for resolving camera native sizes and default resolutions.
 */
interface CameraResolutionResolver {
    fun getNativeSizes(context: Context, facing: CameraFacing = CameraFacing.FRONT): NativeSizes
    fun getDefaultResolution(context: Context, facing: CameraFacing = CameraFacing.FRONT): CameraResolution?
}

/**
 * Default implementation of [CameraResolutionResolver] delegating to [CameraResolutionHelper].
 */
object DefaultCameraResolutionResolver : CameraResolutionResolver {
    override fun getNativeSizes(context: Context, facing: CameraFacing): NativeSizes {
        return CameraResolutionHelper.getNativeSizes(context, facing)
    }

    override fun getDefaultResolution(context: Context, facing: CameraFacing): CameraResolution? {
        return CameraResolutionHelper.getDefaultResolution(context, facing)
    }
}

/**
 * Repository for accessing camera resolution information.
 * Offloads camera service binder calls to [Dispatchers.IO] and caches
 * the resulting [NativeSizes] per camera facing in memory to prevent main-thread binder IPC calls.
 */
object CameraResolutionRepository {

    @Volatile
    private var cachedNativeSizesMap: MutableMap<CameraFacing, NativeSizes> = java.util.concurrent.ConcurrentHashMap()

    private val mutex = Mutex()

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
        cachedNativeSizesMap.clear()
        resolver = DefaultCameraResolutionResolver
    }

    /**
     * Retrieves the specified camera's native resolutions on [Dispatchers.IO].
     * Returns the cached value if already fetched.
     */
    suspend fun getNativeSizes(
        context: Context,
        facing: CameraFacing = CameraFacing.FRONT
    ): NativeSizes = withContext(Dispatchers.IO) {
        cachedNativeSizesMap[facing]?.let { return@withContext it }
        mutex.withLock {
            cachedNativeSizesMap[facing]?.let { return@withLock it }
            val sizes = resolver.getNativeSizes(context, facing)
            cachedNativeSizesMap[facing] = sizes
            sizes
        }
    }

    /**
     * Returns the in-memory cached [NativeSizes] if available, or null if not yet loaded.
     */
    fun getNativeSizesCached(facing: CameraFacing = CameraFacing.FRONT): NativeSizes? = cachedNativeSizesMap[facing]

    /**
     * Retrieves the maximum supported camera resolution on [Dispatchers.IO].
     */
    suspend fun getMaxResolution(
        context: Context,
        facing: CameraFacing = CameraFacing.FRONT
    ): CameraResolution? = withContext(Dispatchers.IO) {
        val native = getNativeSizes(context, facing)
        native.sizes.firstOrNull() ?: resolver.getDefaultResolution(context, facing)
    }

    /**
     * Returns the max resolution using in-memory cached [NativeSizes] if available,
     * or null if not yet loaded into cache.
     */
    fun getMaxResolutionCached(
        facing: CameraFacing = CameraFacing.FRONT
    ): CameraResolution? {
        return cachedNativeSizesMap[facing]?.sizes?.firstOrNull()
    }

    /**
     * Overload accepting optional [Context] for backwards compatibility.
     */
    @Suppress("UNUSED_PARAMETER")
    fun getMaxResolutionCached(
        context: Context?,
        facing: CameraFacing = CameraFacing.FRONT
    ): CameraResolution? = getMaxResolutionCached(facing)

    /**
     * Clears the in-memory cache.
     */
    fun clearCache() {
        cachedNativeSizesMap.clear()
    }
}


