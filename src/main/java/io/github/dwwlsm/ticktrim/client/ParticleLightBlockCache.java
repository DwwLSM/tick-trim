package io.github.dwwlsm.ticktrim.client;

import java.lang.ref.WeakReference;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Bounded, zero-allocation L2 shared block-position light cache for client particles.
 * <p>
 * Designed strictly for single-threaded Render-thread access (callers guard via
 * {@code RenderSystem.isOnRenderThread()}; off-thread callers safely bypass L2 and use L1 only).
 * Cross-thread invalidation (e.g. level unload / disconnect) is communicated lock-free via
 * {@link #EXTERNAL_INVALIDATIONS}, and level identity is held through a {@link WeakReference}
 * so unloaded levels are never retained in memory.
 */
public final class ParticleLightBlockCache {
    public static final int BASE_CAPACITY = 2048;
    private static final int BASE_MASK = BASE_CAPACITY - 1;

    public static final int TERRAIN_CAPACITY = 512;
    private static final int TERRAIN_MASK = TERRAIN_CAPACITY - 1;

    private static final AtomicInteger EXTERNAL_INVALIDATIONS = new AtomicInteger();

    // Base Particle L2 table keyed by packed BlockPos
    private static final long[] BASE_KEYS = new long[BASE_CAPACITY];
    private static final long[] BASE_TICKS = new long[BASE_CAPACITY];
    private static final int[] BASE_VALUES = new int[BASE_CAPACITY];
    private static final int[] BASE_GENS = new int[BASE_CAPACITY];

    // TerrainParticle L2 table keyed by (packedPos, packedSourcePos) to preserve fallback parity
    private static final long[] TERRAIN_POS_KEYS = new long[TERRAIN_CAPACITY];
    private static final long[] TERRAIN_SRC_KEYS = new long[TERRAIN_CAPACITY];
    private static final long[] TERRAIN_TICKS = new long[TERRAIN_CAPACITY];
    private static final int[] TERRAIN_VALUES = new int[TERRAIN_CAPACITY];
    private static final int[] TERRAIN_GENS = new int[TERRAIN_CAPACITY];

    private static WeakReference<Object> activeLevelRef = new WeakReference<>(null);
    private static long lastSeenGameTime = Long.MIN_VALUE;
    private static int generation = 1;
    private static int seenExternalInvalidations = 0;

    // Out-parameters for the most recent L2 hit on the render thread (zero allocation, no sentinel collision)
    private static int lastHitLight;
    private static long lastHitTick = ParticleLightCacheLogic.UNSET_TICK;

    private ParticleLightBlockCache() {
    }

    /**
     * Thread-safe invalidation signal (safe to call from unload/disconnect/config-reload events).
     */
    public static void invalidateAll() {
        EXTERNAL_INVALIDATIONS.incrementAndGet();
    }

    public static boolean lookupBase(Object levelIdentity, long currentTick, long packedPos, int ttlTicks) {
        if (levelIdentity == null) {
            return false;
        }
        prepareLevelAndTime(levelIdentity, currentTick);
        int slot = mix64(packedPos) & BASE_MASK;
        if (BASE_GENS[slot] == generation && BASE_KEYS[slot] == packedPos) {
            long entryTick = BASE_TICKS[slot];
            if (ParticleLightCacheLogic.isTickFresh(entryTick, currentTick, ttlTicks)) {
                lastHitLight = BASE_VALUES[slot];
                lastHitTick = entryTick;
                return true;
            }
        }
        return false;
    }

    public static void storeBase(Object levelIdentity, long currentTick, long packedPos, int light) {
        if (levelIdentity == null) {
            return;
        }
        prepareLevelAndTime(levelIdentity, currentTick);
        int slot = mix64(packedPos) & BASE_MASK;
        BASE_KEYS[slot] = packedPos;
        BASE_TICKS[slot] = currentTick;
        BASE_VALUES[slot] = light;
        BASE_GENS[slot] = generation;
    }

    public static boolean lookupTerrain(
            Object levelIdentity,
            long currentTick,
            long packedPos,
            long packedSourcePos,
            int ttlTicks
    ) {
        if (levelIdentity == null) {
            return false;
        }
        prepareLevelAndTime(levelIdentity, currentTick);
        int slot = mixPair(packedPos, packedSourcePos) & TERRAIN_MASK;
        if (TERRAIN_GENS[slot] == generation
                && TERRAIN_POS_KEYS[slot] == packedPos
                && TERRAIN_SRC_KEYS[slot] == packedSourcePos) {
            long entryTick = TERRAIN_TICKS[slot];
            if (ParticleLightCacheLogic.isTickFresh(entryTick, currentTick, ttlTicks)) {
                lastHitLight = TERRAIN_VALUES[slot];
                lastHitTick = entryTick;
                return true;
            }
        }
        return false;
    }

    public static void storeTerrain(
            Object levelIdentity,
            long currentTick,
            long packedPos,
            long packedSourcePos,
            int light
    ) {
        if (levelIdentity == null) {
            return;
        }
        prepareLevelAndTime(levelIdentity, currentTick);
        int slot = mixPair(packedPos, packedSourcePos) & TERRAIN_MASK;
        TERRAIN_POS_KEYS[slot] = packedPos;
        TERRAIN_SRC_KEYS[slot] = packedSourcePos;
        TERRAIN_TICKS[slot] = currentTick;
        TERRAIN_VALUES[slot] = light;
        TERRAIN_GENS[slot] = generation;
    }

    public static int lastHitLight() {
        return lastHitLight;
    }

    public static long lastHitTick() {
        return lastHitTick;
    }

    private static void prepareLevelAndTime(Object levelIdentity, long currentTick) {
        int ext = EXTERNAL_INVALIDATIONS.get();
        Object active = activeLevelRef.get();
        if (ext != seenExternalInvalidations || active != levelIdentity || currentTick < lastSeenGameTime) {
            seenExternalInvalidations = ext;
            activeLevelRef = new WeakReference<>(levelIdentity);
            advanceGeneration();
        }
        lastSeenGameTime = currentTick;
    }

    private static void advanceGeneration() {
        generation++;
        if (generation == 0) {
            Arrays.fill(BASE_GENS, 0);
            Arrays.fill(TERRAIN_GENS, 0);
            generation = 1;
        }
    }

    private static int mix64(long z) {
        z = (z ^ (z >>> 30)) * 0xbf58476d1ce4e5b9L;
        z = (z ^ (z >>> 27)) * 0x94d049bb133111ebL;
        z = z ^ (z >>> 31);
        return (int) (z ^ (z >>> 32));
    }

    private static int mixPair(long a, long b) {
        return mix64(a ^ Long.rotateLeft(b, 21) ^ 0x9e3779b97f4a7c15L);
    }
}
