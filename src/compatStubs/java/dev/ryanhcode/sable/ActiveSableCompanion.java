package dev.ryanhcode.sable;

import dev.ryanhcode.sable.sublevel.SubLevel;
import net.minecraft.world.entity.Entity;

/**
 * Compile-only stub matching Sable 2.0.7 ActiveSableCompanion methods used by TickTrim.
 */
public abstract class ActiveSableCompanion {
    public abstract SubLevel getTrackingOrVehicleSubLevel(Entity entity);

    public abstract boolean isInPlotGrid(Entity entity);
}
