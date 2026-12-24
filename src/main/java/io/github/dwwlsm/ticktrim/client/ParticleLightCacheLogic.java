package io.github.dwwlsm.ticktrim.client;

/**
 * Pure cache-key validation logic for multi-tick particle light caching.
 */
public final class ParticleLightCacheLogic {
    public static final long UNSET_TICK = Long.MIN_VALUE;
    public static final int DEFAULT_TTL_TICKS = 4;

    private ParticleLightCacheLogic() {
    }

    public static boolean isCacheHit(long cachedTick, long cachedPackedPos, long currentTick, long currentPackedPos) {
        return isCacheHit(cachedTick, cachedPackedPos, currentTick, currentPackedPos, 1);
    }

    public static boolean isCacheHit(
            long cachedTick,
            long cachedPackedPos,
            long currentTick,
            long currentPackedPos,
            int ttlTicks
    ) {
        return cachedPackedPos == currentPackedPos && isTickFresh(cachedTick, currentTick, ttlTicks);
    }

    public static boolean isTickFresh(long cachedTick, long currentTick, int ttlTicks) {
        if (cachedTick == UNSET_TICK) {
            return false;
        }
        long age = currentTick - cachedTick;
        int effectiveTtl = Math.max(1, ttlTicks);
        return age >= 0L && age < effectiveTtl;
    }
}
