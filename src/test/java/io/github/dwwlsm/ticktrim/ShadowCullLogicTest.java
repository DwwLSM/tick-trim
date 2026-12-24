package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.client.ShadowCullLogic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class ShadowCullLogicTest {

    @Test
    void sheepFurCullRespectsDistanceAndZeroAlwaysCull() {
        assertTrue(ShadowCullLogic.shouldCullSheepFur(0.0, 0.0, 0.0));
        assertFalse(ShadowCullLogic.shouldCullSheepFur(15.9, 4.0, 16.0));
        assertTrue(ShadowCullLogic.shouldCullSheepFur(16.0, 4.0, 16.0));
        assertTrue(ShadowCullLogic.shouldCullSheepFur(25.0, 4.0, 16.0));
    }

    @Test
    void passiveMobShadowCutoffRespectsZeroDisabledSemantics() {
        assertFalse(ShadowCullLogic.exceedsCutoff(10000.0, 0.0, 0.0));
        assertFalse(ShadowCullLogic.exceedsCutoff(1024.0, 32.0, 1024.0));
        assertTrue(ShadowCullLogic.exceedsCutoff(1024.1, 32.0, 1024.0));
    }
}
