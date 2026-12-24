package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.dab.DabThrottleLogic;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class DabThrottleLogicTest {

    @Test
    void tierBoundariesClassifyCorrectly() {
        double t1Sq = 48.0 * 48.0;
        double t2Sq = 96.0 * 96.0;

        assertEquals(1, DabThrottleLogic.computeInterval(0.0, t1Sq, 2, t2Sq, 3));
        assertEquals(1, DabThrottleLogic.computeInterval(t1Sq, t1Sq, 2, t2Sq, 3));
        assertEquals(2, DabThrottleLogic.computeInterval(t1Sq + 0.01, t1Sq, 2, t2Sq, 3));
        assertEquals(2, DabThrottleLogic.computeInterval(t2Sq, t1Sq, 2, t2Sq, 3));
        assertEquals(3, DabThrottleLogic.computeInterval(t2Sq + 0.01, t1Sq, 2, t2Sq, 3));
        assertEquals(3, DabThrottleLogic.computeInterval(Double.POSITIVE_INFINITY, t1Sq, 2, t2Sq, 3));
    }

    @Test
    void evenIntervalTwoHasUniformLoadAndBalancedParity() {
        // Across 400 sequential entity IDs, every single tick must run exactly 50% (200 entities).
        int entities = 400;
        for (long tick = 0; tick < 20; tick++) {
            int active = 0;
            for (int id = 1; id <= entities; id++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 2)) {
                    active++;
                }
            }
            assertEquals(200, active, "Uniform 50% load failed on tick " + tick);
        }

        // For every entity, across 40 ticks, both even and odd ticks must run equally (10 even, 10 odd).
        for (int id = 1; id <= 16; id++) {
            int evenRuns = 0;
            int oddRuns = 0;
            for (long tick = 0; tick < 40; tick++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 2)) {
                    if ((tick & 1L) == 0) {
                        evenRuns++;
                    } else {
                        oddRuns++;
                    }
                }
            }
            assertEquals(10, evenRuns, "Even tick parity mismatch for id " + id);
            assertEquals(10, oddRuns, "Odd tick parity mismatch for id " + id);
        }
    }

    @Test
    void evenIntervalFourHasUniformLoadAndBalancedParity() {
        int entities = 400;
        for (long tick = 0; tick < 16; tick++) {
            int active = 0;
            for (int id = 1; id <= entities; id++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 4)) {
                    active++;
                }
            }
            assertEquals(100, active, "Uniform 25% load failed on tick " + tick);
        }

        for (int id = 1; id <= 16; id++) {
            int evenRuns = 0;
            int oddRuns = 0;
            for (long tick = 0; tick < 80; tick++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 4)) {
                    if ((tick & 1L) == 0) {
                        evenRuns++;
                    } else {
                        oddRuns++;
                    }
                }
            }
            assertEquals(10, evenRuns);
            assertEquals(10, oddRuns);
        }
    }

    @Test
    void oddIntervalThreeHasUniformLoadAndBalancedParity() {
        int entities = 300;
        for (long tick = 0; tick < 15; tick++) {
            int active = 0;
            for (int id = 1; id <= entities; id++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 3)) {
                    active++;
                }
            }
            assertEquals(100, active, "Uniform 1/3 load failed on tick " + tick);
        }

        for (int id = 1; id <= 12; id++) {
            int evenRuns = 0;
            int oddRuns = 0;
            for (long tick = 0; tick < 60; tick++) {
                if (DabThrottleLogic.shouldRunOnTick(tick, id, 3)) {
                    if ((tick & 1L) == 0) {
                        evenRuns++;
                    } else {
                        oddRuns++;
                    }
                }
            }
            assertEquals(10, evenRuns);
            assertEquals(10, oddRuns);
        }
    }

    @Test
    void intervalOneOrLessAlwaysRuns() {
        for (long tick = 0; tick < 10; tick++) {
            assertTrue(DabThrottleLogic.shouldRunOnTick(tick, 42, 1));
            assertTrue(DabThrottleLogic.shouldRunOnTick(tick, 42, 0));
        }
    }
}
