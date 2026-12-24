package io.github.dwwlsm.ticktrim.mixin.client.iris;

import com.mojang.blaze3d.vertex.PoseStack;
import io.github.dwwlsm.ticktrim.client.ShadowCullLogic;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientStats;
import net.irisshaders.iris.shadows.ShadowRenderingState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.layers.SheepFurLayer;
import net.minecraft.world.entity.animal.Sheep;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Feature 2A (Iris-Optional): Skip {@link SheepFurLayer} geometry during the Iris shadow pass
 * beyond the configured camera distance. The main render pass is never modified.
 */
@Mixin(SheepFurLayer.class)
public abstract class SheepFurLayerShadowMixin {

    @Inject(
            method = "render(Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;ILnet/minecraft/world/entity/animal/Sheep;FFFFFF)V",
            at = @At("HEAD"),
            cancellable = true
    )
    private void ticktrim$cullSheepFurInShadowPass(
            PoseStack poseStack,
            MultiBufferSource buffer,
            int packedLight,
            Sheep sheep,
            float limbSwing,
            float limbSwingAmount,
            float partialTick,
            float ageInTicks,
            float netHeadYaw,
            float headPitch,
            CallbackInfo ci
    ) {
        if (!ShadowRenderingState.areShadowsCurrentlyBeingRendered()) {
            return;
        }
        if (!TickTrimClientConfig.enableIrisShadowCulling() || !TickTrimClientConfig.cullSheepFurInShadows()) {
            return;
        }
        double cullDist = TickTrimClientConfig.sheepFurShadowCullDistance();
        double distSq;
        if (cullDist <= 0.0) {
            distSq = Double.POSITIVE_INFINITY;
        } else {
            Vec3 camPos = Minecraft.getInstance().gameRenderer.getMainCamera().getPosition();
            distSq = sheep.distanceToSqr(camPos);
        }
        if (ShadowCullLogic.shouldCullSheepFur(distSq, cullDist, TickTrimClientConfig.sheepFurShadowCullDistanceSq())) {
            TickTrimClientStats.recordSheepFurShadowCull();
            ci.cancel();
        }
    }
}
