package io.github.dwwlsm.ticktrim.dab;

import io.github.dwwlsm.ticktrim.compat.SableCompatBridge;
import io.github.dwwlsm.ticktrim.config.TickTrimConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimStats;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.FlyingAnimal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.neoforge.common.Tags;

import java.util.List;

/**
 * Pure server-thread Distance-Based Passive Mob Throttling (DAB) logic.
 */
public final class DabThrottleLogic {
    private static final int RECENT_HURT_TICKS = 100;

    private DabThrottleLogic() {
    }

    /**
     * Determines the active tick interval for a mob at squared distance {@code minPlayerDistSq}.
     * Returns {@code 1} for full rate, or {@code >= 2} when eligible for staggered throttling.
     */
    public static int computeInterval(
            double minPlayerDistSq,
            double tier1DistSq,
            int tier1Interval,
            double tier2DistSq,
            int tier2Interval
    ) {
        if (minPlayerDistSq <= tier1DistSq) {
            return 1;
        }
        if (minPlayerDistSq <= tier2DistSq) {
            return Math.max(1, tier1Interval);
        }
        return Math.max(1, tier2Interval);
    }

    /**
     * Parity-balanced entity-ID-staggered scheduler.
     * <p>
     * Vanilla {@code Mob.serverAiStep()} only runs full {@code goalSelector.tick()} when
     * {@code (tickCount + entityId) % 2 == 0}. Because {@code tickCount} increments every tick
     * even when {@code aiStep()} is skipped, a naive even-interval stagger {@code (gameTime + id) % 2 == 0}
     * locks half of all mobs to odd {@code tickCount + id} indefinitely.
     * <p>
     * For odd intervals ({@code gcd(interval, 2) == 1}), {@code floorMod(gameTime + id, interval) == 0}
     * naturally visits even and odd ticks equally. For even intervals, using period {@code 2 * interval}
     * and running on {@code phase == 0 || phase == interval + 1} achieves:
     * <ul>
     *   <li>Exact {@code 1 / interval} uniform fraction of entities active on every single tick</li>
     *   <li>Exact 50/50 even/odd {@code tickCount} parity per entity</li>
     *   <li>At most {@code interval} consecutive skipped ticks for {@code interval == 2}</li>
     * </ul>
     */
    public static boolean shouldRunOnTick(long gameTime, int entityId, int interval) {
        if (interval <= 1) {
            return true;
        }
        long key = gameTime + (long) entityId;
        if ((interval & 1) == 1) {
            return Math.floorMod(key, interval) == 0;
        }
        int period = interval << 1;
        int phase = Math.floorMod(key, period);
        return phase == 0 || phase == interval + 1;
    }

    /**
     * Evaluates whether {@code mob.aiStep()} should run on this server tick.
     *
     * @return {@code true} to execute {@code aiStep()}, {@code false} to skip it for this tick.
     */
    public static boolean shouldRunAiStep(Mob mob, ServerLevel level) {
        if (!TickTrimConfig.enableDab()) {
            return true;
        }

        if (isExcludedFromThrottling(mob)) {
            TickTrimStats.recordDabExcluded();
            return true;
        }

        double minDistSq = nearestPlayerDistSq(mob, level.players());
        int interval = computeInterval(
                minDistSq,
                TickTrimConfig.tier1DistanceSq(),
                TickTrimConfig.tier1Interval(),
                TickTrimConfig.tier2DistanceSq(),
                TickTrimConfig.tier2Interval()
        );

        if (interval <= 1) {
            TickTrimStats.recordDabFullRate();
            return true;
        }

        if (shouldRunOnTick(level.getGameTime(), mob.getId(), interval)) {
            TickTrimStats.recordDabThrottledRun();
            return true;
        }

        TickTrimStats.recordDabSkip();
        return false;
    }

    private static boolean isExcludedFromThrottling(Mob mob) {
        if (!mob.isAlive() || mob.deathTime > 0) {
            return true;
        }

        // Never throttle bosses
        if (mob.getType().is(Tags.EntityTypes.BOSSES)) {
            return true;
        }

        // Combat / hostile / villager gates
        if (mob instanceof Enemy) {
            if (!TickTrimConfig.throttleDistantHostiles()) {
                return true;
            }
        } else if (mob instanceof AbstractVillager) {
            if (!TickTrimConfig.throttleDistantVillagers()) {
                return true;
            }
        }

        // Never throttle mobs engaged in combat, panicking, hurt, burning, freezing, or in lava
        if (mob.getTarget() != null
                || mob.getLastHurtByMob() != null
                || mob.hurtTime > 0
                || mob.isOnFire()
                || mob.isInLava()
                || mob.getTicksFrozen() > 0) {
            return true;
        }
        int lastHurtTs = mob.getLastHurtByMobTimestamp();
        if (lastHurtTs > 0 && (mob.tickCount - lastHurtTs) <= RECENT_HURT_TICKS) {
            return true;
        }

        // Never throttle named, tamed, leashed, breeding, or riding/ridden entities
        if (mob.hasCustomName() || mob.isLeashed() || mob.isVehicle() || mob.isPassenger()) {
            return true;
        }
        if (mob instanceof Animal animal && animal.isInLove()) {
            return true;
        }
        if (mob instanceof TamableAnimal tamable && tamable.isTame()) {
            return true;
        }
        if (mob instanceof AbstractHorse horse && horse.isTamed()) {
            return true;
        }

        // Keep falling land mobs at full gravity rate until grounded
        if (!mob.onGround()
                && !mob.isNoGravity()
                && !mob.isInWater()
                && !(mob instanceof FlyingAnimal)
                && !(mob instanceof WaterAnimal)
                && !(mob instanceof AmbientCreature)
                && mob.getDeltaMovement().y < -0.08) {
            return true;
        }

        // Optional Sable sub-level exclusion
        if (TickTrimConfig.excludeSableSublevels() && SableCompatBridge.isOnSableSubLevel(mob)) {
            return true;
        }

        return false;
    }

    private static double nearestPlayerDistSq(Mob mob, List<ServerPlayer> players) {
        int count = players.size();
        if (count == 0) {
            return Double.POSITIVE_INFINITY;
        }
        double mx = mob.getX();
        double my = mob.getY();
        double mz = mob.getZ();
        double minSq = Double.POSITIVE_INFINITY;
        for (int i = 0; i < count; i++) {
            ServerPlayer player = players.get(i);
            double dx = player.getX() - mx;
            double dy = player.getY() - my;
            double dz = player.getZ() - mz;
            double dSq = dx * dx + dy * dy + dz * dz;
            if (dSq < minSq) {
                minSq = dSq;
            }
        }
        return minSq;
    }
}
