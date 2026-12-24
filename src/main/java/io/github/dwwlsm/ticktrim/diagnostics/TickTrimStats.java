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

    public static void reset() {
        DAB_SKIPS.set(0);
        DAB_THROTTLED_RUNS.set(0);
        DAB_FULL_RATE.set(0);
        DAB_EXCLUDED.set(0);
    }
}
