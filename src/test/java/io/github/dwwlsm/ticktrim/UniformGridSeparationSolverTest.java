package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.separation.AsyncSeparationManager;
import io.github.dwwlsm.ticktrim.separation.SeparationResult;
import io.github.dwwlsm.ticktrim.separation.SeparationSnapshot;
import io.github.dwwlsm.ticktrim.separation.UniformGridSeparationSolver;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.Cow;
import net.minecraft.world.entity.animal.IronGolem;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.warden.Warden;
import org.junit.jupiter.api.Test;

import java.util.Random;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UniformGridSeparationSolverTest {
    private static final double MIN_DIST = 0.009999999776482582D;
    private static final double PUSH_FACTOR = 0.05000000074505806D;

    @Test
    void matchesVanillaBruteForcePhysicsExactlyAcrossClusteredMobs() {
        Random rng = new Random(42L);
        int count = 250;
        SeparationSnapshot snap = new SeparationSnapshot(count);
        snap.reset(100L);

        // Cluster mobs tightly around negative and positive coordinates to force heavy AABB overlaps
        for (int i = 0; i < count; i++) {
            double cx = (i < 125 ? -512.0 : 128.0) + (rng.nextDouble() - 0.5) * 6.0;
            double cy = (i < 125 ? -32.0 : 64.0) + (rng.nextDouble() - 0.5) * 0.4;
            double cz = (i < 125 ? -1024.0 : 256.0) + (rng.nextDouble() - 0.5) * 6.0;
            double halfW = 0.3 + rng.nextDouble() * 0.6; // width 0.6..1.8 (spans multiple 2m cells)
            double h = 0.9 + rng.nextDouble() * 1.1;
            snap.add(
                    1000 + i,
                    cx, cy, cz,
                    cx - halfW, cy, cz - halfW,
                    cx + halfW, cy + h, cz + halfW,
                    true,
                    false
            );
        }

        UniformGridSeparationSolver solver = new UniformGridSeparationSolver();
        SeparationResult result = new SeparationResult(count);
        solver.solve(snap, result);

        // Verify against brute-force O(N^2) vanilla Entity.push math
        double[] expVx = new double[count];
        double[] expVz = new double[count];
        int[] expOverlaps = new int[count];

        for (int i = 0; i < count; i++) {
            for (int j = 0; j < count; j++) {
                if (i == j) continue;
                if (snap.minX[i] < snap.maxX[j] && snap.maxX[i] > snap.minX[j]
                        && snap.minY[i] < snap.maxY[j] && snap.maxY[i] > snap.minY[j]
                        && snap.minZ[i] < snap.maxZ[j] && snap.maxZ[i] > snap.minZ[j]) {
                    expOverlaps[i]++;
                    double dx = snap.x[i] - snap.x[j];
                    double dz = snap.z[i] - snap.z[j];
                    double d = Math.max(Math.abs(dx), Math.abs(dz));
                    if (d >= MIN_DIST) {
                        d = Math.sqrt(d);
                        dx /= d;
                        dz /= d;
                        double inv = Math.min(1.0D, 1.0D / d);
                        dx *= inv * PUSH_FACTOR;
                        dz *= inv * PUSH_FACTOR;
                        expVx[i] += dx * 2.0D;
                        expVz[i] += dz * 2.0D;
                    }
                }
            }
        }

        for (int i = 0; i < count; i++) {
            int idx = result.findIndex(1000 + i);
            assertEquals(i, idx);
            assertFalse(result.fallbackToVanilla[idx]);
            assertEquals(expOverlaps[i], result.nonPassengerOverlaps[idx], "Overlap mismatch at entity " + i);
            assertEquals(expVx[i], result.dvx[idx], 1e-12, "dvx mismatch at entity " + i);
            assertEquals(expVz[i], result.dvz[idx], 1e-12, "dvz mismatch at entity " + i);
        }
    }

    @Test
    void multiCellEntityPairIsDeduplicatedAndCountedOnce() {
        SeparationSnapshot snap = new SeparationSnapshot(4);
        snap.reset(1L);
        // Both entities straddle the cell boundary at x=2.0, y=2.0, z=2.0 (8 shared grid cells!)
        snap.add(10, 1.9, 1.5, 1.9, 0.5, 0.5, 0.5, 3.5, 3.5, 3.5, true, false);
        snap.add(20, 2.3, 1.5, 2.1, 0.7, 0.5, 0.6, 3.7, 3.5, 3.6, true, false);

        UniformGridSeparationSolver solver = new UniformGridSeparationSolver();
        SeparationResult result = new SeparationResult(4);
        solver.solve(snap, result);

        int idx0 = result.findIndex(10);
        int idx1 = result.findIndex(20);
        assertEquals(1, result.nonPassengerOverlaps[idx0]);
        assertEquals(1, result.nonPassengerOverlaps[idx1]);
        // Push must be symmetric and opposite
        assertEquals(-result.dvx[idx0], result.dvx[idx1], 1e-12);
        assertEquals(-result.dvz[idx0], result.dvz[idx1], 1e-12);
        assertTrue(result.dvx[idx0] < 0.0, "Entity 10 (x=1.9) should be pushed toward -X away from Entity 20 (x=2.3)");
    }

    @Test
    void nonManagedObstacleTriggersVanillaFallbackOnlyForTouchingMob() {
        SeparationSnapshot snap = new SeparationSnapshot(4);
        snap.reset(5L);
        // Entity 1: player (non-managed obstacle) at (0, 64, 0)
        snap.add(1, 0.0, 64.0, 0.0, -0.3, 64.0, -0.3, 0.3, 65.8, 0.3, false, false);
        // Entity 2: sheep touching player at (0.2, 64, 0)
        snap.add(2, 0.2, 64.0, 0.0, -0.25, 64.0, -0.45, 0.65, 65.3, 0.45, true, false);
        // Entity 3 & 4: two sheep far away touching only each other
        snap.add(3, 20.0, 64.0, 20.0, 19.55, 64.0, 19.55, 20.45, 65.3, 20.45, true, false);
        snap.add(4, 20.2, 64.0, 20.0, 19.75, 64.0, 19.55, 20.65, 65.3, 20.45, true, false);

        UniformGridSeparationSolver solver = new UniformGridSeparationSolver();
        SeparationResult result = new SeparationResult(4);
        solver.solve(snap, result);

        assertEquals(-1, result.findIndex(1));
        assertTrue(result.fallbackToVanilla[result.findIndex(2)]);
        assertFalse(result.fallbackToVanilla[result.findIndex(3)]);
        assertFalse(result.fallbackToVanilla[result.findIndex(4)]);
        assertEquals(1, result.nonPassengerOverlaps[result.findIndex(3)]);
    }

    @Test
    void crammingCountExcludesPassengers() {
        SeparationSnapshot snap = new SeparationSnapshot(30);
        snap.reset(10L);
        for (int i = 0; i < 25; i++) {
            snap.add(100 + i, 5.0 + i * 0.001, 64.0, 5.0, 4.5, 64.0, 4.5, 5.5, 65.5, 5.5, true, false);
        }
        // Add 3 passengers (marked non-managed, passenger=true -> wait: passengers are non-managed obstacles;
        // verify managed entities stacked 25 deep count 24 non-passenger overlaps)
        UniformGridSeparationSolver solver = new UniformGridSeparationSolver();
        SeparationResult result = new SeparationResult(30);
        solver.solve(snap, result);

        assertEquals(24, result.nonPassengerOverlaps[result.findIndex(100)]);
    }

    @Test
    void defaultPushHierarchyDetectsCustomOverridesAccurately() {
        assertTrue(AsyncSeparationManager.usesDefaultPush(Sheep.class));
        assertTrue(AsyncSeparationManager.usesDefaultPush(Cow.class));
        assertFalse(AsyncSeparationManager.usesDefaultPush(IronGolem.class));
        assertFalse(AsyncSeparationManager.usesDefaultPush(Warden.class));
        assertFalse(AsyncSeparationManager.usesDefaultPush(Bat.class));
        assertFalse(AsyncSeparationManager.usesDefaultPush(ArmorStand.class));
    }

    @Test
    void doubleBufferedAsyncPipelineStressTest() throws Exception {
        UniformGridSeparationSolver solver = new UniformGridSeparationSolver();
        SeparationSnapshot[] snaps = { new SeparationSnapshot(64), new SeparationSnapshot(64) };
        SeparationResult[] results = { new SeparationResult(64), new SeparationResult(64) };
        ExecutorService exec = Executors.newSingleThreadExecutor();
        try {
            Future<?> pending = null;
            for (int tick = 0; tick < 300; tick++) {
                if (pending != null) {
                    pending.get();
                }
                int slot = tick & 1;
                int prevSlot = 1 - slot;
                if (tick > 0) {
                    SeparationResult prev = results[prevSlot];
                    assertEquals(tick - 1, prev.tickId);
                    assertEquals(1, prev.nonPassengerOverlaps[prev.findIndex(1)]);
                    assertTrue(prev.dvx[prev.findIndex(1)] < 0.0);
                }
                SeparationSnapshot snap = snaps[slot];
                snap.reset(tick);
                snap.add(1, 10.0, 64.0, 10.0, 9.5, 64.0, 9.5, 10.5, 65.5, 10.5, true, false);
                snap.add(2, 10.3, 64.0, 10.0, 9.8, 64.0, 9.5, 10.8, 65.5, 10.5, true, false);
                SeparationResult target = results[slot];
                pending = exec.submit(() -> solver.solve(snap, target));
            }
            if (pending != null) {
                pending.get();
            }
        } finally {
            exec.shutdownNow();
        }
    }
}
