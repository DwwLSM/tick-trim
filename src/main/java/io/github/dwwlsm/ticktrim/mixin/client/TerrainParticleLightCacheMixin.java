package io.github.dwwlsm.ticktrim.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.dwwlsm.ticktrim.client.ParticleLightBlockCache;
import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Feature 3 (TerrainParticle override): Two-level multi-tick light-color cache for
 * {@link TerrainParticle#getLightColor(float)}.
 * <p>
 * {@link TerrainParticle} falls back to {@code this.pos} whenever {@code super.getLightColor}
 * returns 0. When the shared base L2 cache holds a non-zero value for {@code packedPos},
 * {@code super.getLightColor} is guaranteed non-zero so the base entry can be reused directly;
 * otherwise a dedicated {@code (packedPos, packedSourcePos)} L2 table preserves exact vanilla
 * and Sable fallback parity without polluting base particle entries.
 */
@Mixin(value = TerrainParticle.class, priority = 1500)
public abstract class TerrainParticleLightCacheMixin extends TextureSheetParticle {
    @Shadow
    private BlockPos pos;

    @Unique
    private long ticktrim$lastTerrainLightTick = ParticleLightCacheLogic.UNSET_TICK;

    @Unique
    private long ticktrim$lastTerrainLightPos = Long.MIN_VALUE;

    @Unique
    private int ticktrim$cachedTerrainLightColor;

    protected TerrainParticleLightCacheMixin(ClientLevel level, double x, double y, double z) {
        super(level, x, y, z);
    }

    @WrapMethod(method = "getLightColor")
    private int ticktrim$cacheTerrainLightColor(float partialTick, Operation<Integer> original) {
        if (!TickTrimClientConfig.enableParticleLightCache()) {
            return original.call(partialTick);
        }
        ClientLevel lvl = this.level;
        if (lvl == null) {
            return original.call(partialTick);
        }
        long gameTime = lvl.getGameTime();
        long packedPos = BlockPos.asLong(Mth.floor(this.x), Mth.floor(this.y), Mth.floor(this.z));
        int ttl = TickTrimClientConfig.particleLightCacheTtlTicks();

        if (ParticleLightCacheLogic.isCacheHit(
                this.ticktrim$lastTerrainLightTick,
                this.ticktrim$lastTerrainLightPos,
                gameTime,
                packedPos,
                ttl
        )) {
            TickTrimClientStats.recordParticleLightL1Hit();
            return this.ticktrim$cachedTerrainLightColor;
        }

        BlockPos sourcePos = this.pos;
        long packedSourcePos = (sourcePos != null) ? sourcePos.asLong() : packedPos;
        boolean onRenderThread = RenderSystem.isOnRenderThread();

        if (onRenderThread) {
            if (ParticleLightBlockCache.lookupBase(lvl, gameTime, packedPos, ttl)) {
                int baseLight = ParticleLightBlockCache.lastHitLight();
                if (baseLight != 0 || packedSourcePos == packedPos) {
                    this.ticktrim$lastTerrainLightTick = ParticleLightBlockCache.lastHitTick();
                    this.ticktrim$lastTerrainLightPos = packedPos;
                    this.ticktrim$cachedTerrainLightColor = baseLight;
                    TickTrimClientStats.recordParticleLightL2Hit();
                    return baseLight;
                }
            }
            if (ParticleLightBlockCache.lookupTerrain(lvl, gameTime, packedPos, packedSourcePos, ttl)) {
                int terrainLight = ParticleLightBlockCache.lastHitLight();
                this.ticktrim$lastTerrainLightTick = ParticleLightBlockCache.lastHitTick();
                this.ticktrim$lastTerrainLightPos = packedPos;
                this.ticktrim$cachedTerrainLightColor = terrainLight;
                TickTrimClientStats.recordParticleLightL2Hit();
                return terrainLight;
            }
        }

        int light = original.call(partialTick);
        this.ticktrim$lastTerrainLightTick = gameTime;
        this.ticktrim$lastTerrainLightPos = packedPos;
        this.ticktrim$cachedTerrainLightColor = light;
        if (onRenderThread) {
            ParticleLightBlockCache.storeTerrain(lvl, gameTime, packedPos, packedSourcePos, light);
            if (packedPos == packedSourcePos) {
                ParticleLightBlockCache.storeBase(lvl, gameTime, packedPos, light);
            }
        }
        TickTrimClientStats.recordParticleLightMiss();
        return light;
    }
}
