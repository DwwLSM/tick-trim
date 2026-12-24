package io.github.dwwlsm.ticktrim.mixin.client.iris;

import io.github.dwwlsm.ticktrim.client.ShadowCullLogic;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientStats;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderDispatcher;
import net.minecraft.world.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Feature 2B (Iris-Optional): Skip shadow-pass rendering of tiny non-living entities and
 * distant passive mobs in {@link EntityRenderDispatcher#shouldRender}.
 * <p>
 * Verified against Iris 1.8.14-beta.1: {@code ShadowRenderer.renderEntities} passes
 * {@code CameraUniforms.getUnshiftedCameraPosition()} as {@code (camX, camY, camZ)}, so
 * distance checks require zero allocations or extra lookups. Main render pass is untouched.
 */
@Mixin(EntityRenderDispatcher.class)
public abstract class EntityRenderDispatcherShadowMixin {

    @Inject(method = "shouldRender", at = @At("HEAD"), cancellable = true)
    private <E extends Entity> void ticktrim$cullShadowEntities(
            E entity,
            Frustum frustum,
            double camX,
            double camY,
            double camZ,
            CallbackInfoReturnable<Boolean> cir
    ) {
        if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            return;
        }
        if (!TickTrimClientConfig.enableIrisShadowCulling()) {
            return;
        }

        if (TickTrimClientConfig.cullTinyEntitiesInShadows() && ShadowCullLogic.isTinyShadowCullable(entity)) {
            TickTrimClientStats.recordTinyEntityShadowCull();
            cir.setReturnValue(false);
            return;
        }

        double passiveCutoff = TickTrimClientConfig.passiveMobShadowCutoffDistance();
        if (passiveCutoff > 0.0 && ShadowCullLogic.isPassiveShadowCullable(entity)) {
            double dx = entity.getX() - camX;
            double dy = entity.getY() - camY;
            double dz = entity.getZ() - camZ;
            double distSq = dx * dx + dy * dy + dz * dz;
            if (ShadowCullLogic.exceedsCutoff(distSq, passiveCutoff, TickTrimClientConfig.passiveMobShadowCutoffDistanceSq())) {
                TickTrimClientStats.recordPassiveMobShadowCull();
                cir.setReturnValue(false);
            }
        }
    }
}
