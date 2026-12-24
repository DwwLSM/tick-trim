package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParticleLightCacheLogicTest {

    @Test
    void singleTickCacheHitRequiresMatchingTickAndPosAndInitializedTick() {
        long posA = 123456789L;
        long posB = 987654321L;

        assertFalse(ParticleLightCacheLogic.isCacheHit(
                ParticleLightCacheLogic.UNSET_TICK, posA, ParticleLightCacheLogic.UNSET_TICK, posA));
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posA));
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 101L, posA));
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posB));
    }

    @Test
    void multiTickTtlExpiresAtExactBoundaryAndInvalidatesOnMoveOrTimeRewind() {
        long posA = 111L;
        long posB = 222L;
        int ttl = 4;

        // Ticks 100, 101, 102, 103 are within [0, 4) -> hit
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posA, ttl));
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 101L, posA, ttl));
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 102L, posA, ttl));
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 103L, posA, ttl));

        // Tick 104 (age == ttl) -> expired miss
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 104L, posA, ttl));
        // Block movement -> immediate miss even on same tick
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 101L, posB, ttl));
        // Backwards gameTime jump -> immediate miss
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 99L, posA, ttl));
        // Non-positive TTL clamps safely to 1 tick
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posA, 0));
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 101L, posA, 0));
    }
}
