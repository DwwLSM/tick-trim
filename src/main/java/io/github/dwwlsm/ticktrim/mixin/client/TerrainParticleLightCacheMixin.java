package io.github.dwwlsm.ticktrim.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.client.particle.TextureSheetParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

/**
 * Feature 3 (TerrainParticle override): Per-tick light-color cache for {@link TerrainParticle#getLightColor(float)}.
 * <p>
 * {@link TerrainParticle} overrides {@code getLightColor(float)} with a fallback light lookup on
 * {@code this.pos} whenever {@code super.getLightColor} returns 0 (common for block-break/sprint particles).
 * Wrapping at the subclass level caches both the superclass and fallback lookups in one pass and
 * composes cleanly with Sable's {@code @Redirect} on {@code LevelRenderer.getLightColor}.
 */
@Mixin(value = TerrainParticle.class, priority = 1500)
public abstract class TerrainParticleLightCacheMixin extends TextureSheetParticle {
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
        if (ParticleLightCacheLogic.isCacheHit(this.ticktrim$lastTerrainLightTick, this.ticktrim$lastTerrainLightPos, gameTime, packedPos)) {
            TickTrimClientStats.recordParticleLightHit();
            return this.ticktrim$cachedTerrainLightColor;
        }
        int light = original.call(partialTick);
        this.ticktrim$lastTerrainLightTick = gameTime;
        this.ticktrim$lastTerrainLightPos = packedPos;
        this.ticktrim$cachedTerrainLightColor = light;
        TickTrimClientStats.recordParticleLightMiss();
        return light;
    }
}
