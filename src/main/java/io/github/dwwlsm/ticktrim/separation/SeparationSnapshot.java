package io.github.dwwlsm.ticktrim.separation;

import java.util.Arrays;

/**
 * Reusable primitive-array snapshot of pushable entities in a single ServerLevel tick.
 * Owned exclusively by the server thread during capture, then read-only on the worker
 * thread during solve. Holds zero references to Minecraft {@code Entity} or {@code Level} objects.
 */
public final class SeparationSnapshot {
    public long tickId;
    public int count;
    public int managedCount;

    public int[] entityIds;
    public double[] x;
    public double[] y;
    public double[] z;
    public double[] minX;
    public double[] minY;
    public double[] minZ;
    public double[] maxX;
    public double[] maxY;
    public double[] maxZ;
    public boolean[] asyncManaged;
    public boolean[] isPassenger;

    public SeparationSnapshot(int initialCapacity) {
        int cap = Math.max(16, initialCapacity);
        allocate(cap);
    }

    private void allocate(int cap) {
        entityIds = new int[cap];
        x = new double[cap];
        y = new double[cap];
        z = new double[cap];
        minX = new double[cap];
        minY = new double[cap];
        minZ = new double[cap];
        maxX = new double[cap];
        maxY = new double[cap];
        maxZ = new double[cap];
        asyncManaged = new boolean[cap];
        isPassenger = new boolean[cap];
    }

    public void reset(long tickId) {
        this.tickId = tickId;
        this.count = 0;
        this.managedCount = 0;
    }

    public void add(
            int entityId,
            double px,
            double py,
            double pz,
            double aMinX,
            double aMinY,
            double aMinZ,
            double aMaxX,
            double aMaxY,
            double aMaxZ,
            boolean managed,
            boolean passenger
    ) {
        int idx = this.count;
        if (idx >= entityIds.length) {
            grow(entityIds.length << 1);
        }
        entityIds[idx] = entityId;
        x[idx] = px;
        y[idx] = py;
        z[idx] = pz;
        minX[idx] = aMinX;
        minY[idx] = aMinY;
        minZ[idx] = aMinZ;
        maxX[idx] = aMaxX;
        maxY[idx] = aMaxY;
        maxZ[idx] = aMaxZ;
        asyncManaged[idx] = managed;
        isPassenger[idx] = passenger;
        this.count = idx + 1;
        if (managed) {
            this.managedCount++;
        }
    }

    private void grow(int newCap) {
        entityIds = Arrays.copyOf(entityIds, newCap);
        x = Arrays.copyOf(x, newCap);
        y = Arrays.copyOf(y, newCap);
        z = Arrays.copyOf(z, newCap);
        minX = Arrays.copyOf(minX, newCap);
        minY = Arrays.copyOf(minY, newCap);
        minZ = Arrays.copyOf(minZ, newCap);
        maxX = Arrays.copyOf(maxX, newCap);
        maxY = Arrays.copyOf(maxY, newCap);
        maxZ = Arrays.copyOf(maxZ, newCap);
        asyncManaged = Arrays.copyOf(asyncManaged, newCap);
        isPassenger = Arrays.copyOf(isPassenger, newCap);
    }
}
