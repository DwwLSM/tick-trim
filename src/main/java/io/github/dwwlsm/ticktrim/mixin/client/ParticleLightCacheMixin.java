package io.github.dwwlsm.ticktrim.mixin.client;

import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.mojang.blaze3d.systems.RenderSystem;
import io.github.dwwlsm.ticktrim.client.ParticleLightBlockCache;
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
 * Feature 3: Two-level multi-tick light-color cache for {@link Particle#getLightColor(float)}.
 * <p>
 * L1 caches per-particle {@code (cachedTick, packedPos)} with configurable multi-tick TTL;
 * L2 shares packed block-position light lookups across co-located particles on the render thread
 * (also accelerating subclasses such as {@code FlameParticle}, {@code PortalParticle}, and modded
 * particles that call {@code super.getLightColor(partialTick)}).
 * <p>
 * Applied at priority 1500 via {@link WrapMethod} so it composes cleanly with mod injectors
 * (such as Sable's priority-1000 {@code @Inject(HEAD)} on {@code getLightColor}).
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
        int ttl = TickTrimClientConfig.particleLightCacheTtlTicks();

        if (ParticleLightCacheLogic.isCacheHit(
                this.ticktrim$lastLightTick,
                this.ticktrim$lastLightPos,
                gameTime,
                packedPos,
                ttl
        )) {
            TickTrimClientStats.recordParticleLightL1Hit();
            return this.ticktrim$cachedLightColor;
        }

        boolean onRenderThread = RenderSystem.isOnRenderThread();
        if (onRenderThread && ParticleLightBlockCache.lookupBase(lvl, gameTime, packedPos, ttl)) {
            int light = ParticleLightBlockCache.lastHitLight();
            this.ticktrim$lastLightTick = ParticleLightBlockCache.lastHitTick();
            this.ticktrim$lastLightPos = packedPos;
            this.ticktrim$cachedLightColor = light;
            TickTrimClientStats.recordParticleLightL2Hit();
            return light;
        }

        int light = original.call(partialTick);
        this.ticktrim$lastLightTick = gameTime;
        this.ticktrim$lastLightPos = packedPos;
        this.ticktrim$cachedLightColor = light;
        if (onRenderThread) {
            ParticleLightBlockCache.storeBase(lvl, gameTime, packedPos, light);
        }
        TickTrimClientStats.recordParticleLightMiss();
        return light;
    }
}
