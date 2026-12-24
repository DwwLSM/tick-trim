package io.github.dwwlsm.ticktrim.mixin.server;

import io.github.dwwlsm.ticktrim.separation.AsyncSeparationManager;
import net.minecraft.world.entity.LivingEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Phase 2 (Experimental, default-off): Short-circuits synchronous {@link LivingEntity#pushEntities()}
 * when a previous-tick async Uniform Grid separation result is available for this entity.
 * <p>
 * Composes cleanly with Lithium's {@code @Redirect} on {@code Level.getEntities} inside
 * {@code pushEntities()}: when disabled or for non-managed entities, returns immediately.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityPushMixin {

    @Inject(method = "pushEntities", at = @At("HEAD"), cancellable = true)
    private void ticktrim$applyAsyncSeparation(CallbackInfo ci) {
        if (AsyncSeparationManager.tryApplyAndShortCircuit((LivingEntity) (Object) this)) {
            ci.cancel();
        }
    }
}
