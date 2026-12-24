package io.github.dwwlsm.ticktrim.diagnostics;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Thread-safe server-side diagnostic counters for TickTrim.
 */
public final class TickTrimStats {
    private static final AtomicLong DAB_SKIPS = new AtomicLong();
    private static final AtomicLong DAB_THROTTLED_RUNS = new AtomicLong();
    private static final AtomicLong DAB_FULL_RATE = new AtomicLong();
    private static final AtomicLong DAB_EXCLUDED = new AtomicLong();

    private static final AtomicLong ASYNC_SEP_APPLIED = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_VANILLA_FALLBACK = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_NOT_READY = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_SNAPSHOTS = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_SNAP_NANOS = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_WORKER_NANOS = new AtomicLong();
    private static final AtomicLong ASYNC_SEP_WORKER_RUNS = new AtomicLong();
    private static volatile int asyncSepLastSnapCount = 0;

    private TickTrimStats() {
    }

    public static void recordDabSkip() {
        DAB_SKIPS.incrementAndGet();
    }

    public static void recordDabThrottledRun() {
        DAB_THROTTLED_RUNS.incrementAndGet();
    }

    public static void recordDabFullRate() {
        DAB_FULL_RATE.incrementAndGet();
    }

    public static void recordDabExcluded() {
        DAB_EXCLUDED.incrementAndGet();
    }

    public static void recordAsyncSepApplied() {
        ASYNC_SEP_APPLIED.incrementAndGet();
    }

    public static void recordAsyncSepVanillaFallback() {
        ASYNC_SEP_VANILLA_FALLBACK.incrementAndGet();
    }

    public static void recordAsyncSepNotReady() {
        ASYNC_SEP_NOT_READY.incrementAndGet();
    }

    public static void recordAsyncSepSnapshotSubmitted(long snapNanos) {
        ASYNC_SEP_SNAPSHOTS.incrementAndGet();
        ASYNC_SEP_SNAP_NANOS.addAndGet(snapNanos);
    }

    public static void recordAsyncSepWorkerSolve(long nanos, int snapCount) {
        ASYNC_SEP_WORKER_NANOS.addAndGet(nanos);
        ASYNC_SEP_WORKER_RUNS.incrementAndGet();
        asyncSepLastSnapCount = snapCount;
    }

    public static long dabSkips() {
        return DAB_SKIPS.get();
    }

    public static long dabThrottledRuns() {
        return DAB_THROTTLED_RUNS.get();
    }

    public static long dabFullRate() {
        return DAB_FULL_RATE.get();
    }

    public static long dabExcluded() {
        return DAB_EXCLUDED.get();
    }

    public static long asyncSepApplied() {
        return ASYNC_SEP_APPLIED.get();
    }

    public static long asyncSepVanillaFallback() {
        return ASYNC_SEP_VANILLA_FALLBACK.get();
    }

    public static long asyncSepNotReady() {
        return ASYNC_SEP_NOT_READY.get();
    }

    public static long asyncSepSnapshots() {
        return ASYNC_SEP_SNAPSHOTS.get();
    }

    public static int asyncSepLastSnapCount() {
        return asyncSepLastSnapCount;
    }

    public static double asyncSepAvgSnapUs() {
        long snaps = ASYNC_SEP_SNAPSHOTS.get();
        if (snaps <= 0) {
            return 0.0;
        }
        return (ASYNC_SEP_SNAP_NANOS.get() / (double) snaps) / 1000.0;
    }

    public static double asyncSepAvgWorkerUs() {
        long runs = ASYNC_SEP_WORKER_RUNS.get();
        if (runs <= 0) {
            return 0.0;
        }
        return (ASYNC_SEP_WORKER_NANOS.get() / (double) runs) / 1000.0;
    }

    public static void reset() {
        DAB_SKIPS.set(0);
        DAB_THROTTLED_RUNS.set(0);
        DAB_FULL_RATE.set(0);
        DAB_EXCLUDED.set(0);
        ASYNC_SEP_APPLIED.set(0);
        ASYNC_SEP_VANILLA_FALLBACK.set(0);
        ASYNC_SEP_NOT_READY.set(0);
        ASYNC_SEP_SNAPSHOTS.set(0);
        ASYNC_SEP_SNAP_NANOS.set(0);
        ASYNC_SEP_WORKER_NANOS.set(0);
        ASYNC_SEP_WORKER_RUNS.set(0);
        asyncSepLastSnapCount = 0;
    }
}
