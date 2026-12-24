package io.github.dwwlsm.ticktrim.separation;

import java.util.Arrays;

/**
 * Pure-math, zero-allocation Uniform Grid entity separation solver.
 * <p>
 * Designed to execute exclusively on the single dedicated worker thread (or in unit tests).
 * Touches only primitive arrays from {@link SeparationSnapshot} and writes into {@link SeparationResult}.
 * Never references any Minecraft {@code Level}, {@code Entity}, {@code ChunkMap}, or {@code EventBus}.
 */
public final class UniformGridSeparationSolver {
    // Exact float-promoted-to-double constants verified via javap on Entity.push(Entity)
    static final double VANILLA_MIN_DIST = 0.009999999776482582D;
    static final double VANILLA_PUSH_FACTOR = 0.05000000074505806D;

    // 2x2x2 block spatial cells (floor(coord) >> 1)
    private static final int CELL_SHIFT = 1;

    private int[] bucketHeads = new int[1024];
    private int[] bucketStamps = new int[1024];
    private int bucketMask = 1023;
    private int currentBucketStamp = 1;

    private long[] entryCellKeys = new long[2048];
    private int[] entryEntityIdx = new int[2048];
    private int[] entryNext = new int[2048];
    private int entryCount = 0;

    private int[] seenStamp = new int[256];
    private int currentQueryStamp = 1;

    public void solve(SeparationSnapshot snap, SeparationResult out) {
        long startNanos = System.nanoTime();
        int n = snap.count;
        out.prepareFor(snap.tickId, n);
        if (n < 2 || snap.managedCount == 0) {
            out.solveNanos = System.nanoTime() - startNanos;
            return;
        }

        prepareGrid(n);

        double[] minX = snap.minX;
        double[] minY = snap.minY;
        double[] minZ = snap.minZ;
        double[] maxX = snap.maxX;
        double[] maxY = snap.maxY;
        double[] maxZ = snap.maxZ;
        double[] px = snap.x;
        double[] pz = snap.z;
        boolean[] managed = snap.asyncManaged;
        boolean[] passenger = snap.isPassenger;
        int[] ids = snap.entityIds;

        // Pass 1: Insert every pushable entity into the 2x2x2 Uniform Grid
        for (int i = 0; i < n; i++) {
            int cx0 = floorInt(minX[i]) >> CELL_SHIFT;
            int cx1 = floorInt(maxX[i]) >> CELL_SHIFT;
            int cy0 = floorInt(minY[i]) >> CELL_SHIFT;
            int cy1 = floorInt(maxY[i]) >> CELL_SHIFT;
            int cz0 = floorInt(minZ[i]) >> CELL_SHIFT;
            int cz1 = floorInt(maxZ[i]) >> CELL_SHIFT;

            for (int cx = cx0; cx <= cx1; cx++) {
                for (int cy = cy0; cy <= cy1; cy++) {
                    for (int cz = cz0; cz <= cz1; cz++) {
                        insertEntry(packCellKey(cx, cy, cz), i);
                    }
                }
            }
        }

        // Pass 2: For each async-managed entity, query overlapping cells and accumulate exact vanilla pushes
        double[] outVx = out.dvx;
        double[] outVz = out.dvz;
        int[] outOverlaps = out.nonPassengerOverlaps;
        boolean[] outFallback = out.fallbackToVanilla;

        for (int i = 0; i < n; i++) {
            if (!managed[i]) {
                continue;
            }
            out.putEntityIndex(ids[i], i);

            int qStamp = nextQueryStamp();
            seenStamp[i] = qStamp;

            double iMinX = minX[i];
            double iMinY = minY[i];
            double iMinZ = minZ[i];
            double iMaxX = maxX[i];
            double iMaxY = maxY[i];
            double iMaxZ = maxZ[i];
            double ix = px[i];
            double iz = pz[i];

            int cx0 = floorInt(iMinX) >> CELL_SHIFT;
            int cx1 = floorInt(iMaxX) >> CELL_SHIFT;
            int cy0 = floorInt(iMinY) >> CELL_SHIFT;
            int cy1 = floorInt(iMaxY) >> CELL_SHIFT;
            int cz0 = floorInt(iMinZ) >> CELL_SHIFT;
            int cz1 = floorInt(iMaxZ) >> CELL_SHIFT;

            double accVx = 0.0D;
            double accVz = 0.0D;
            int nonPassengerCount = 0;
            boolean touchesNonManaged = false;

            cellLoop:
            for (int cx = cx0; cx <= cx1; cx++) {
                for (int cy = cy0; cy <= cy1; cy++) {
                    for (int cz = cz0; cz <= cz1; cz++) {
                        long cellKey = packCellKey(cx, cy, cz);
                        int bucket = hashCell(cellKey) & bucketMask;
                        if (bucketStamps[bucket] != currentBucketStamp) {
                            continue;
                        }
                        for (int e = bucketHeads[bucket]; e != -1; e = entryNext[e]) {
                            if (entryCellKeys[e] != cellKey) {
                                continue;
                            }
                            int j = entryEntityIdx[e];
                            if (seenStamp[j] == qStamp) {
                                continue;
                            }
                            seenStamp[j] = qStamp;

                            // Exact strict AABB intersection matching net.minecraft.world.phys.AABB.intersects
                            if (!(iMinX < maxX[j] && iMaxX > minX[j]
                                    && iMinY < maxY[j] && iMaxY > minY[j]
                                    && iMinZ < maxZ[j] && iMaxZ > minZ[j])) {
                                continue;
                            }

                            if (!managed[j]) {
                                // Touching a player, vehicle, Sable sub-level entity, or custom doPush mob:
                                // let this specific entity run vanilla pushEntities() for 100% parity.
                                touchesNonManaged = true;
                                break cellLoop;
                            }

                            if (!passenger[j]) {
                                nonPassengerCount++;
                            }

                            double dx = ix - px[j];
                            double dz = iz - pz[j];
                            double d = Math.max(Math.abs(dx), Math.abs(dz));
                            if (d >= VANILLA_MIN_DIST) {
                                d = Math.sqrt(d);
                                dx /= d;
                                dz /= d;
                                double inv = 1.0D / d;
                                if (inv > 1.0D) {
                                    inv = 1.0D;
                                }
                                dx *= inv;
                                dz *= inv;
                                dx *= VANILLA_PUSH_FACTOR;
                                dz *= VANILLA_PUSH_FACTOR;
                                // Both i and j are async-managed: combine i.pushEntities()->j.push(i)
                                // and j.pushEntities()->i.push(j) for exact 2x mutual separation.
                                accVx += dx * 2.0D;
                                accVz += dz * 2.0D;
                            }
                        }
                    }
                }
            }

            outFallback[i] = touchesNonManaged;
            if (touchesNonManaged) {
                outVx[i] = 0.0D;
                outVz[i] = 0.0D;
                outOverlaps[i] = 0;
            } else {
                outVx[i] = accVx;
                outVz[i] = accVz;
                outOverlaps[i] = nonPassengerCount;
            }
        }

        out.solveNanos = System.nanoTime() - startNanos;
    }

    private void prepareGrid(int entityCount) {
        entryCount = 0;
        int desiredBuckets = nextPowerOfTwo(Math.max(256, entityCount * 4));
        if (bucketHeads.length < desiredBuckets) {
            bucketHeads = new int[desiredBuckets];
            bucketStamps = new int[desiredBuckets];
            bucketMask = desiredBuckets - 1;
            currentBucketStamp = 1;
        } else {
            currentBucketStamp++;
            if (currentBucketStamp == Integer.MAX_VALUE) {
                Arrays.fill(bucketStamps, 0);
                currentBucketStamp = 1;
            }
        }
        if (seenStamp.length < entityCount) {
            seenStamp = new int[Math.max(entityCount, seenStamp.length << 1)];
            currentQueryStamp = 1;
        }
    }

    private int nextQueryStamp() {
        currentQueryStamp++;
        if (currentQueryStamp == Integer.MAX_VALUE) {
            Arrays.fill(seenStamp, 0);
            currentQueryStamp = 1;
        }
        return currentQueryStamp;
    }

    private void insertEntry(long cellKey, int entityIndex) {
        int idx = entryCount++;
        if (idx >= entryCellKeys.length) {
            int newCap = entryCellKeys.length << 1;
            entryCellKeys = Arrays.copyOf(entryCellKeys, newCap);
            entryEntityIdx = Arrays.copyOf(entryEntityIdx, newCap);
            entryNext = Arrays.copyOf(entryNext, newCap);
        }
        int bucket = hashCell(cellKey) & bucketMask;
        int prevHead = (bucketStamps[bucket] == currentBucketStamp) ? bucketHeads[bucket] : -1;
        entryCellKeys[idx] = cellKey;
        entryEntityIdx[idx] = entityIndex;
        entryNext[idx] = prevHead;
        bucketHeads[bucket] = idx;
        bucketStamps[bucket] = currentBucketStamp;
    }

    /**
     * Packs 3D cell coordinates (26 bits cx, 26 bits cz, 12 bits cy) with zero collision
     * across +/-67M blocks X/Z and -4096..+4095 Y.
     */
    static long packCellKey(int cx, int cy, int cz) {
        return (((long) cx & 0x3FFFFFFL) << 38)
                | (((long) cz & 0x3FFFFFFL) << 12)
                | ((long) cy & 0xFFFL);
    }

    private static int hashCell(long key) {
        long h = key ^ (key >>> 33);
        h *= 0xff51afd7ed558ccdL;
        h ^= (h >>> 33);
        return (int) h;
    }

    private static int floorInt(double v) {
        int i = (int) v;
        return v < (double) i ? i - 1 : i;
    }

    private static int nextPowerOfTwo(int v) {
        int n = v - 1;
        n |= n >>> 1;
        n |= n >>> 2;
        n |= n >>> 4;
        n |= n >>> 8;
        n |= n >>> 16;
        return (n < 16) ? 16 : (n >= (1 << 30) ? (1 << 30) : n + 1);
    }
}
