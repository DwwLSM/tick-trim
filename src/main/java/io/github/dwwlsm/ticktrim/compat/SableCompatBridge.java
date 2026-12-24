package io.github.dwwlsm.ticktrim.compat;

import dev.ryanhcode.sable.ActiveSableCompanion;
import dev.ryanhcode.sable.Sable;
import io.github.dwwlsm.ticktrim.TickTrimMod;
import net.minecraft.world.entity.Entity;

import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Soft optional bridge to Sable 2.0.x so TickTrim never throttles entities tracked
 * by a Sable sub-level or residing in a Sable plot grid.
 * <p>
 * Direct references to Sable classes stay isolated inside {@link Impl} so this class
 * loads safely when Sable is not installed.
 */
public final class SableCompatBridge {
    private static volatile boolean active = false;
    private static final AtomicBoolean FAILED_ONCE = new AtomicBoolean(false);

    private SableCompatBridge() {
    }

    public static void init(boolean sableModLoaded) {
        if (!sableModLoaded) {
            active = false;
            return;
        }
        try {
            if (Impl.probe()) {
                active = true;
            } else {
                active = false;
                TickTrimMod.LOGGER.warn("Sable mod detected, but Sable.HELPER was unavailable; disabling Sable sub-level exclusion bridge.");
            }
        } catch (Throwable t) {
            active = false;
            if (FAILED_ONCE.compareAndSet(false, true)) {
                TickTrimMod.LOGGER.warn("Sable API mismatch during bridge init; disabling Sable exclusion bridge safely: {}", t.toString());
            }
        }
    }

    public static boolean isActive() {
        return active;
    }

    /**
     * Returns true if {@code entity} is currently tracked by (or riding a vehicle on) a Sable
     * sub-level, or lies within a Sable plot grid. Returns false if Sable is absent or inactive.
     */
    public static boolean isOnSableSubLevel(Entity entity) {
        if (!active) {
            return false;
        }
        try {
            return Impl.isOnSubLevel(entity);
        } catch (Throwable t) {
            active = false;
            if (FAILED_ONCE.compareAndSet(false, true)) {
                TickTrimMod.LOGGER.warn("Sable exclusion bridge encountered unexpected error and has been disabled: {}", t.toString());
            }
            return false;
        }
    }

    private static final class Impl {
        private static boolean probe() {
            return Sable.HELPER != null;
        }

        private static boolean isOnSubLevel(Entity entity) {
            ActiveSableCompanion helper = Sable.HELPER;
            if (helper == null) {
                return false;
            }
            return helper.getTrackingOrVehicleSubLevel(entity) != null || helper.isInPlotGrid(entity);
        }
    }
}
