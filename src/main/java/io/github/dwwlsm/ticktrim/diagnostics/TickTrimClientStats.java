package io.github.dwwlsm.ticktrim.diagnostics;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe client-side diagnostic counters (pure Java - safe to reference from shared commands).
 */
public final class TickTrimClientStats {
    private static final AtomicLong SHEEP_FUR_SHADOW_CULLS = new AtomicLong();
    private static final AtomicLong TINY_ENTITY_SHADOW_CULLS = new AtomicLong();
    private static final AtomicLong PASSIVE_MOB_SHADOW_CULLS = new AtomicLong();
    private static final AtomicLong PARTICLE_LIGHT_L1_HITS = new AtomicLong();
    private static final AtomicLong PARTICLE_LIGHT_L2_HITS = new AtomicLong();
    private static final AtomicLong PARTICLE_LIGHT_MISSES = new AtomicLong();

    private TickTrimClientStats() {
    }

    public static void recordSheepFurShadowCull() {
        SHEEP_FUR_SHADOW_CULLS.incrementAndGet();
    }

    public static void recordTinyEntityShadowCull() {
        TINY_ENTITY_SHADOW_CULLS.incrementAndGet();
    }

    public static void recordPassiveMobShadowCull() {
        PASSIVE_MOB_SHADOW_CULLS.incrementAndGet();
    }

    public static void recordParticleLightHit() {
        PARTICLE_LIGHT_L1_HITS.incrementAndGet();
    }

    public static void recordParticleLightL1Hit() {
        PARTICLE_LIGHT_L1_HITS.incrementAndGet();
    }

    public static void recordParticleLightL2Hit() {
        PARTICLE_LIGHT_L2_HITS.incrementAndGet();
    }

    public static void recordParticleLightMiss() {
        PARTICLE_LIGHT_MISSES.incrementAndGet();
    }

    public static long sheepFurShadowCulls() {
        return SHEEP_FUR_SHADOW_CULLS.get();
    }

    public static long tinyEntityShadowCulls() {
        return TINY_ENTITY_SHADOW_CULLS.get();
    }

    public static long passiveMobShadowCulls() {
        return PASSIVE_MOB_SHADOW_CULLS.get();
    }

    public static long particleLightL1Hits() {
        return PARTICLE_LIGHT_L1_HITS.get();
    }

    public static long particleLightL2Hits() {
        return PARTICLE_LIGHT_L2_HITS.get();
    }

    public static long particleLightHits() {
        return PARTICLE_LIGHT_L1_HITS.get() + PARTICLE_LIGHT_L2_HITS.get();
    }

    public static long particleLightMisses() {
        return PARTICLE_LIGHT_MISSES.get();
    }

    public static void reset() {
        SHEEP_FUR_SHADOW_CULLS.set(0);
        TINY_ENTITY_SHADOW_CULLS.set(0);
        PASSIVE_MOB_SHADOW_CULLS.set(0);
        PARTICLE_LIGHT_L1_HITS.set(0);
        PARTICLE_LIGHT_L2_HITS.set(0);
        PARTICLE_LIGHT_MISSES.set(0);
    }
}
