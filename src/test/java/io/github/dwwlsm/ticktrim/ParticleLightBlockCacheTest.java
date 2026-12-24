package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.client.ParticleLightBlockCache;
import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParticleLightBlockCacheTest {

    @BeforeEach
    void resetCache() {
        ParticleLightBlockCache.invalidateAll();
    }

    @Test
    void sharedBaseL2HitsAcrossParticlesAndPreservesOriginalCreationTick() {
        Object level = new Object();
        long pos = 42_000_123L;
        int ttl = 4;

        assertFalse(ParticleLightBlockCache.lookupBase(level, 100L, pos, ttl));
        ParticleLightBlockCache.storeBase(level, 100L, pos, 0x00F000A0);

        // Particle B queries 3 ticks later: L2 hit returns original creation tick 100 (no TTL extension)
        assertTrue(ParticleLightBlockCache.lookupBase(level, 103L, pos, ttl));
        assertEquals(0x00F000A0, ParticleLightBlockCache.lastHitLight());
        assertEquals(100L, ParticleLightBlockCache.lastHitTick());

        // Promoted into L1 with creation tick 100 -> still expires at tick 104
        assertTrue(ParticleLightCacheLogic.isCacheHit(
                ParticleLightBlockCache.lastHitTick(), pos, 103L, pos, ttl));
        assertFalse(ParticleLightCacheLogic.isCacheHit(
                ParticleLightBlockCache.lastHitTick(), pos, 104L, pos, ttl));

        // L2 also expires at tick 104
        assertFalse(ParticleLightBlockCache.lookupBase(level, 104L, pos, ttl));
    }

    @Test
    void terrainCompositeCacheIsolatesFallbackSourcePositions() {
        Object level = new Object();
        long pos = 1001L;
        long srcA = 2001L;
        long srcB = 2002L;
        int ttl = 4;

        ParticleLightBlockCache.storeBase(level, 50L, pos, 0);
        ParticleLightBlockCache.storeTerrain(level, 50L, pos, srcA, 240);
        ParticleLightBlockCache.storeTerrain(level, 50L, pos, srcB, 128);

        // Base cache stays 0 (no solid-block bleed from TerrainParticle fallback)
        assertTrue(ParticleLightBlockCache.lookupBase(level, 51L, pos, ttl));
        assertEquals(0, ParticleLightBlockCache.lastHitLight());

        assertTrue(ParticleLightBlockCache.lookupTerrain(level, 51L, pos, srcA, ttl));
        assertEquals(240, ParticleLightBlockCache.lastHitLight());
        assertTrue(ParticleLightBlockCache.lookupTerrain(level, 52L, pos, srcB, ttl));
        assertEquals(128, ParticleLightBlockCache.lastHitLight());
    }

    @Test
    void invalidatesOnLevelChangeBackwardsClockAndExplicitSignal() {
        Object overworld = new Object();
        Object nether = new Object();
        long pos = 7777L;

        ParticleLightBlockCache.storeBase(overworld, 500L, pos, 0x00F000F0);
        assertTrue(ParticleLightBlockCache.lookupBase(overworld, 501L, pos, 4));

        // Dimension switch invalidates immediately
        assertFalse(ParticleLightBlockCache.lookupBase(nether, 501L, pos, 4));
        // Switching back also misses (generation advanced)
        assertFalse(ParticleLightBlockCache.lookupBase(overworld, 502L, pos, 4));

        // Backwards gameTime jump invalidates immediately
        ParticleLightBlockCache.storeBase(overworld, 600L, pos, 0x00800080);
        assertTrue(ParticleLightBlockCache.lookupBase(overworld, 601L, pos, 4));
        assertFalse(ParticleLightBlockCache.lookupBase(overworld, 599L, pos, 4));

        // Explicit invalidateAll() signal (e.g., level unload / logout) invalidates immediately
        ParticleLightBlockCache.storeBase(overworld, 610L, pos, 0x00400040);
        assertTrue(ParticleLightBlockCache.lookupBase(overworld, 611L, pos, 4));
        ParticleLightBlockCache.invalidateAll();
        assertFalse(ParticleLightBlockCache.lookupBase(overworld, 611L, pos, 4));
    }

    @Test
    void supportsAllIntLightValuesIncludingZeroAndMinValue() {
        Object level = new Object();
        long posA = 1L;
        long posB = 2L;

        ParticleLightBlockCache.storeBase(level, 10L, posA, 0);
        ParticleLightBlockCache.storeBase(level, 10L, posB, Integer.MIN_VALUE);

        assertTrue(ParticleLightBlockCache.lookupBase(level, 10L, posA, 4));
        assertEquals(0, ParticleLightBlockCache.lastHitLight());
        assertTrue(ParticleLightBlockCache.lookupBase(level, 10L, posB, 4));
        assertEquals(Integer.MIN_VALUE, ParticleLightBlockCache.lastHitLight());
    }
}
