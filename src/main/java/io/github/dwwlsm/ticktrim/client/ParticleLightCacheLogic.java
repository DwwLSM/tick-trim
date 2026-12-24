package io.github.dwwlsm.ticktrim.client;

/**
 * Pure cache-key validation logic for per-tick particle light caching.
 */
public final class ParticleLightCacheLogic {
    public static final long UNSET_TICK = Long.MIN_VALUE;

    private ParticleLightCacheLogic() {
    }

    public static boolean isCacheHit(long cachedTick, long cachedPackedPos, long currentTick, long currentPackedPos) {
        return cachedTick == currentTick && cachedPackedPos == currentPackedPos && cachedTick != UNSET_TICK;
    }
}
