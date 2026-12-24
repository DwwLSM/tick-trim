package io.github.dwwlsm.ticktrim.separation;

import io.github.dwwlsm.ticktrim.TickTrimMod;
import io.github.dwwlsm.ticktrim.compat.SableCompatBridge;
import io.github.dwwlsm.ticktrim.config.TickTrimConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimStats;
import io.github.dwwlsm.ticktrim.mixin.server.ServerLevelAccessor;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Coordinates the lock-free, 1-tick-delayed async entity separation pipeline:
 * <ol>
 *   <li>{@code LevelTickEvent.Pre}: promotes any completed previous-tick result (never blocks).</li>
 *   <li>{@code LivingEntityPushMixin}: applies precomputed {@code (dvx, dvz)} + cramming in O(1) and cancels vanilla scan.</li>
 *   <li>{@code LevelTickEvent.Post}: copies pushable entities into the idle snapshot buffer and dispatches to the single worker thread.</li>
 * </ol>
 * When {@code enable_async_entity_separation} is {@code false}, zero worker threads or buffers are created.
 */
public final class AsyncSeparationManager {
    private static final double MAX_MANAGED_HITBOX_EXTENT = 4.0D;
    private static final int MIN_MANAGED_FOR_ASYNC = 8;
    private static final long DEBUG_FALLBACK_LOG_INTERVAL_TICKS = 600L;

    /**
     * Caches whether a LivingEntity subclass inherits vanilla {@code LivingEntity.pushEntities()},
     * {@code LivingEntity.doPush(Entity)}, and {@code Entity.push(Entity)} without custom overrides
     * (automatically excluding Warden, IronGolem, Parrot, ArmorStand, Bat, and modded touch-trigger mobs).
     */
    private static final ClassValue<Boolean> USES_DEFAULT_PUSH = new ClassValue<>() {
        @Override
        protected Boolean computeValue(Class<?> type) {
            try {
                Method pushEntities = findMethodInHierarchy(type, "pushEntities");
                Method doPush = findMethodInHierarchy(type, "doPush", Entity.class);
                Method push = findMethodInHierarchy(type, "push", Entity.class);
                return pushEntities != null && pushEntities.getDeclaringClass() == LivingEntity.class
                        && doPush != null && doPush.getDeclaringClass() == LivingEntity.class
                        && push != null && (push.getDeclaringClass() == LivingEntity.class || push.getDeclaringClass() == Entity.class);
            } catch (Throwable t) {
                return Boolean.FALSE;
            }
        }
    };

    private static final Map<ResourceKey<Level>, DimensionState> DIMENSIONS = new HashMap<>();

    // Lazily created single daemon worker thread (never started while feature is disabled)
    private static volatile ExecutorService workerExecutor;
    private static final UniformGridSeparationSolver WORKER_SOLVER = new UniformGridSeparationSolver();

    private AsyncSeparationManager() {
    }

    public static void onLevelTickPre(LevelTickEvent.Pre event) {
        if (!TickTrimConfig.enableAsyncEntitySeparation()) {
            if (!DIMENSIONS.isEmpty()) {
                DIMENSIONS.clear();
            }
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }
        DimensionState state = DIMENSIONS.get(level.dimension());
        if (state == null) {
            return;
        }

        state.maxEntityCramming = level.getGameRules().getInt(GameRules.RULE_MAX_ENTITY_CRAMMING);

        if (TickTrimConfig.debugLog()) {
            long now = level.getGameTime();
            if (state.lastDebugLogTick == Long.MIN_VALUE) {
                state.lastDebugLogTick = now;
            } else if ((now - state.lastDebugLogTick) >= DEBUG_FALLBACK_LOG_INTERVAL_TICKS) {
                if (state.debugFallbackMissing > 0L || state.debugFallbackObstacle > 0L) {
                    TickTrimMod.LOGGER.info(
                            "[TickTrim] Async separation fallbacks in {} over last {}t: missingFromSnap={}, obstacleOrSpecial={}",
                            level.dimension().location(),
                            now - state.lastDebugLogTick,
                            state.debugFallbackMissing,
                            state.debugFallbackObstacle
                    );
                    state.debugFallbackMissing = 0L;
                    state.debugFallbackObstacle = 0L;
                }
                state.lastDebugLogTick = now;
            }
        }

        if (state.inFlightSlot >= 0) {
            if (!state.jobRunning.get()) {
                int readySlot = state.inFlightSlot;
                state.inFlightSlot = -1;
                SeparationResult res = state.results[readySlot];
                if (res.tickId == state.lastSubmittedTick && res.count >= 2) {
                    state.activeSlot = readySlot;
                    state.activeResult = res;
                    TickTrimStats.recordAsyncSepWorkerSolve(res.solveNanos, res.count);
                } else {
                    state.activeResult = null;
                }
            } else {
                // Worker still running; never block the main server thread.
                state.activeResult = null;
                TickTrimStats.recordAsyncSepNotReady();
            }
        } else {
            state.activeResult = null;
        }
    }

    public static void onLevelTickPost(LevelTickEvent.Post event) {
        if (!TickTrimConfig.enableAsyncEntitySeparation()) {
            if (!DIMENSIONS.isEmpty()) {
                DIMENSIONS.clear();
            }
            return;
        }
        if (!(event.getLevel() instanceof ServerLevel level)) {
            return;
        }

        DimensionState state = DIMENSIONS.computeIfAbsent(level.dimension(), k -> new DimensionState());
        // Main thread is done reading activeResult for this tick
        state.activeResult = null;

        if (state.jobRunning.get()) {
            // Previous worker job still owns inFlightSlot; skip snapshot submission this tick
            return;
        }

        int writeSlot = (state.activeSlot == 0) ? 1 : 0;
        SeparationSnapshot snap = state.snapshots[writeSlot];
        long gameTime = level.getGameTime();
        long snapStartNanos = System.nanoTime();
        snap.reset(gameTime);

        boolean excludeSable = TickTrimConfig.excludeSableSublevels() && SableCompatBridge.isActive();
        boolean hasAnyTeams = !level.getScoreboard().getPlayerTeams().isEmpty();

        ((ServerLevelAccessor) level).ticktrim$getEntityTickList().forEach(entity -> {
            if (!entity.isAlive() || entity.noPhysics || entity.isSpectator() || !entity.isPushable()) {
                return;
            }
            AABB bb = entity.getBoundingBox();
            boolean managed = isAsyncManagedEligible(entity, bb, excludeSable, hasAnyTeams);
            snap.add(
                    entity.getId(),
                    entity.getX(),
                    entity.getY(),
                    entity.getZ(),
                    bb.minX,
                    bb.minY,
                    bb.minZ,
                    bb.maxX,
                    bb.maxY,
                    bb.maxZ,
                    managed,
                    entity.isPassenger()
            );
        });
        long snapElapsedNanos = System.nanoTime() - snapStartNanos;

        if (snap.managedCount < MIN_MANAGED_FOR_ASYNC || snap.count < 2) {
            state.inFlightSlot = -1;
            return;
        }

        ExecutorService exec = getOrCreateWorker();
        SeparationResult targetResult = state.results[writeSlot];
        state.inFlightSlot = writeSlot;
        state.lastSubmittedTick = gameTime;
        state.jobRunning.set(true);
        TickTrimStats.recordAsyncSepSnapshotSubmitted(snapElapsedNanos);

        try {
            exec.execute(() -> {
                try {
                    WORKER_SOLVER.solve(snap, targetResult);
                } catch (Throwable t) {
                    targetResult.count = 0;
                    TickTrimMod.LOGGER.error("TickTrim async separation worker error", t);
                } finally {
                    state.jobRunning.set(false);
                }
            });
        } catch (Throwable rejected) {
            state.jobRunning.set(false);
            state.inFlightSlot = -1;
        }
    }

    /**
     * Called at {@code HEAD} of {@link LivingEntity#pushEntities()}.
     *
     * @return {@code true} if the async separation result was applied and vanilla {@code pushEntities()}
     * should be cancelled; {@code false} to fall back cleanly to vanilla {@code pushEntities()}.
     */
    public static boolean tryApplyAndShortCircuit(LivingEntity entity) {
        if (!TickTrimConfig.enableAsyncEntitySeparation()) {
            return false;
        }
        Level level = entity.level();
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return false;
        }
        DimensionState state = DIMENSIONS.get(serverLevel.dimension());
        if (state == null) {
            return false;
        }
        SeparationResult result = state.activeResult;
        if (result == null) {
            return false;
        }

        int idx = result.findIndex(entity.getId());
        if (idx < 0) {
            TickTrimStats.recordAsyncSepVanillaFallback();
            if (TickTrimConfig.debugLog()) {
                state.debugFallbackMissing++;
            }
            return false;
        }
        if (result.fallbackToVanilla[idx]) {
            TickTrimStats.recordAsyncSepVanillaFallback();
            if (TickTrimConfig.debugLog()) {
                state.debugFallbackObstacle++;
            }
            return false;
        }

        // Exact vanilla cramming damage check
        int maxCramming = state.maxEntityCramming;
        if (maxCramming > 0
                && result.nonPassengerOverlaps[idx] > maxCramming - 1
                && entity.getRandom().nextInt(4) == 0) {
            entity.hurt(entity.damageSources().cramming(), 6.0F);
        }

        double dvx = result.dvx[idx];
        double dvz = result.dvz[idx];
        if (dvx != 0.0D || dvz != 0.0D) {
            entity.push(dvx, 0.0D, dvz);
        }

        TickTrimStats.recordAsyncSepApplied();
        return true;
    }

    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            DIMENSIONS.remove(level.dimension());
        }
    }

    public static void onServerStopping(ServerStoppingEvent event) {
        DIMENSIONS.clear();
        ExecutorService exec = workerExecutor;
        workerExecutor = null;
        if (exec != null) {
            exec.shutdownNow();
            try {
                exec.awaitTermination(2, TimeUnit.SECONDS);
            } catch (InterruptedException ignored) {
                Thread.currentThread().interrupt();
            }
        }
    }

    public static boolean usesDefaultPush(Class<?> entityClass) {
        return USES_DEFAULT_PUSH.get(entityClass);
    }

    private static boolean isAsyncManagedEligible(Entity entity, AABB bb, boolean excludeSable, boolean hasAnyTeams) {
        if (!(entity instanceof LivingEntity living)) {
            return false;
        }
        if (entity instanceof Player || living.isSleeping()) {
            return false;
        }
        if (entity.isVehicle() || entity.isPassenger()) {
            return false;
        }
        if (hasAnyTeams && entity.getTeam() != null) {
            return false;
        }
        if ((bb.maxX - bb.minX) > MAX_MANAGED_HITBOX_EXTENT
                || (bb.maxY - bb.minY) > MAX_MANAGED_HITBOX_EXTENT
                || (bb.maxZ - bb.minZ) > MAX_MANAGED_HITBOX_EXTENT) {
            return false;
        }
        if (!USES_DEFAULT_PUSH.get(entity.getClass())) {
            return false;
        }
        if (excludeSable && SableCompatBridge.isOnSableSubLevel(entity)) {
            return false;
        }
        return true;
    }

    private static ExecutorService getOrCreateWorker() {
        ExecutorService exec = workerExecutor;
        if (exec != null && !exec.isShutdown()) {
            return exec;
        }
        synchronized (AsyncSeparationManager.class) {
            exec = workerExecutor;
            if (exec == null || exec.isShutdown()) {
                exec = Executors.newSingleThreadExecutor(r -> {
                    Thread t = new Thread(r, "TickTrim-Separation-Worker");
                    t.setDaemon(true);
                    return t;
                });
                workerExecutor = exec;
            }
            return exec;
        }
    }

    private static Method findMethodInHierarchy(Class<?> type, String name, Class<?>... params) {
        Class<?> current = type;
        while (current != null && current != Object.class) {
            try {
                return current.getDeclaredMethod(name, params);
            } catch (NoSuchMethodException ignored) {
                current = current.getSuperclass();
            }
        }
        return null;
    }

    private static final class DimensionState {
        final SeparationSnapshot[] snapshots = new SeparationSnapshot[] {
                new SeparationSnapshot(128),
                new SeparationSnapshot(128)
        };
        final SeparationResult[] results = new SeparationResult[] {
                new SeparationResult(128),
                new SeparationResult(128)
        };
        final AtomicBoolean jobRunning = new AtomicBoolean(false);
        int activeSlot = 0;
        int inFlightSlot = -1;
        long lastSubmittedTick = Long.MIN_VALUE;
        int maxEntityCramming = 24;
        SeparationResult activeResult;
        long lastDebugLogTick = Long.MIN_VALUE;
        long debugFallbackMissing = 0L;
        long debugFallbackObstacle = 0L;
    }
}
