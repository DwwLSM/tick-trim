package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ParticleLightCacheLogicTest {

    @Test
    void cacheHitRequiresMatchingTickAndPosAndInitializedTick() {
        long posA = 123456789L;
        long posB = 987654321L;

        assertFalse(ParticleLightCacheLogic.isCacheHit(
                ParticleLightCacheLogic.UNSET_TICK, posA, ParticleLightCacheLogic.UNSET_TICK, posA));
        assertTrue(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posA));
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 101L, posA));
        assertFalse(ParticleLightCacheLogic.isCacheHit(100L, posA, 100L, posB));
    }
}
