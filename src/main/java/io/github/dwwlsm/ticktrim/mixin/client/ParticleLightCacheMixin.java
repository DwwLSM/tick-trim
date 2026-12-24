package io.github.dwwlsm.ticktrim.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import io.github.dwwlsm.ticktrim.client.ParticleLightCacheLogic;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientStats;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.particle.Particle;
import net.minecraft.client.particle.TerrainParticle;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

/**
 * Feature 3: Per-tick light-color cache for {@link Particle#getLightColor(float)}.
 * <p>
 * Applied at priority 1500 via {@link WrapMethod} so it cleanly wraps both vanilla and
 * mod injectors (such as Sable's priority-1000 {@code @Inject(HEAD)} on {@code getLightColor}):
 * cache hits avoid redundant intra-tick block/sub-level light lookups with zero {@link BlockPos}
 * allocations, while misses compute and cache the full mod-compatible result.
 */
@Mixin(value = Particle.class, priority = 1500)
public abstract class ParticleLightCacheMixin {
    @Shadow
    @Final
    protected ClientLevel level;

    @Shadow
    protected double x;

    @Shadow
    protected double y;

    @Shadow
    protected double z;

    @Unique
    private long ticktrim$lastLightTick = ParticleLightCacheLogic.UNSET_TICK;

    @Unique
    private long ticktrim$lastLightPos = Long.MIN_VALUE;

    @Unique
    private int ticktrim$cachedLightColor;

    @WrapMethod(method = "getLightColor")
    private int ticktrim$cacheLightColor(float partialTick, Operation<Integer> original) {
        if (!TickTrimClientConfig.enableParticleLightCache() || (Object) this instanceof TerrainParticle) {
            return original.call(partialTick);
        }
        ClientLevel lvl = this.level;
        if (lvl == null) {
            return original.call(partialTick);
        }
        long gameTime = lvl.getGameTime();
        long packedPos = BlockPos.asLong(Mth.floor(this.x), Mth.floor(this.y), Mth.floor(this.z));
        if (ParticleLightCacheLogic.isCacheHit(this.ticktrim$lastLightTick, this.ticktrim$lastLightPos, gameTime, packedPos)) {
            TickTrimClientStats.recordParticleLightHit();
            return this.ticktrim$cachedLightColor;
        }
        int light = original.call(partialTick);
        this.ticktrim$lastLightTick = gameTime;
        this.ticktrim$lastLightPos = packedPos;
        this.ticktrim$cachedLightColor = light;
        TickTrimClientStats.recordParticleLightMiss();
        return light;
    }
}
