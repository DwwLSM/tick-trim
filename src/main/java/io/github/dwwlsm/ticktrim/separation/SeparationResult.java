package io.github.dwwlsm.ticktrim.separation;

import java.util.Arrays;

/**
 * Reusable primitive-array output from {@link UniformGridSeparationSolver}.
 * Written exclusively on the worker thread, then read-only on the main server thread
 * during the next tick. Includes a flat open-addressed {@code entityId -> index} table
 * built off-thread for zero-allocation O(1) main-thread lookups.
 */
public final class SeparationResult {
    private static final int EMPTY_KEY = Integer.MIN_VALUE;

    public long tickId = Long.MIN_VALUE;
    public int count;
    public long solveNanos;

    public double[] dvx;
    public double[] dvz;
    public int[] nonPassengerOverlaps;
    public boolean[] fallbackToVanilla;

    private int[] tableKeys;
    private int[] tableValues;
    private int tableMask;

    public SeparationResult(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        dvx = new double[cap];
        dvz = new double[cap];
        nonPassengerOverlaps = new int[cap];
        fallbackToVanilla = new boolean[cap];
        int tableSize = nextPowerOfTwo(cap << 1);
        tableKeys = new int[tableSize];
        tableValues = new int[tableSize];
        tableMask = tableSize - 1;
        Arrays.fill(tableKeys, EMPTY_KEY);
    }

    public void prepareFor(long tickId, int entityCount) {
        this.tickId = tickId;
        this.count = entityCount;
        this.solveNanos = 0L;
        if (dvx.length < entityCount) {
            int newCap = Math.max(entityCount, dvx.length << 1);
            dvx = new double[newCap];
            dvz = new double[newCap];
            nonPassengerOverlaps = new int[newCap];
            fallbackToVanilla = new boolean[newCap];
        }
        int neededTable = nextPowerOfTwo(Math.max(16, entityCount * 2 + 4));
        if (tableKeys.length < neededTable) {
            tableKeys = new int[neededTable];
            tableValues = new int[neededTable];
        }
        tableMask = tableKeys.length - 1;
        Arrays.fill(tableKeys, EMPTY_KEY);
    }

    public void putEntityIndex(int entityId, int index) {
        if (entityId == EMPTY_KEY) {
            return;
        }
        int mask = tableMask;
        int slot = mix32(entityId) & mask;
        while (true) {
            int existing = tableKeys[slot];
            if (existing == EMPTY_KEY || existing == entityId) {
                tableKeys[slot] = entityId;
                tableValues[slot] = index;
                return;
            }
            slot = (slot + 1) & mask;
        }
    }

    /**
     * Returns the array index for {@code entityId}, or {@code -1} if not present.
     */
    public int findIndex(int entityId) {
        if (count == 0 || entityId == EMPTY_KEY) {
            return -1;
        }
        int mask = tableMask;
        int slot = mix32(entityId) & mask;
        while (true) {
            int key = tableKeys[slot];
            if (key == entityId) {
                return tableValues[slot];
            }
            if (key == EMPTY_KEY) {
                return -1;
            }
            slot = (slot + 1) & mask;
        }
    }

    private static int mix32(int x) {
        x ^= (x >>> 16);
        x *= 0x7feb352d;
        x ^= (x >>> 15);
        x *= 0x846ca68b;
        x ^= (x >>> 16);
        return x;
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
