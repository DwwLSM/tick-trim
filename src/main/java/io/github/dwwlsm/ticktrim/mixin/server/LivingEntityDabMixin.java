package io.github.dwwlsm.ticktrim.mixin.server;

import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;
import io.github.dwwlsm.ticktrim.dab.DabThrottleLogic;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.Level;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

/**
 * Feature 1: Distance-Based Passive Mob Throttling (DAB).
 * <p>
 * Wraps the {@code this.aiStep()} call inside {@link LivingEntity#tick()} on the server thread
 * so distant, non-critical mobs skip redundant AI, movement, and entity-push work on skipped ticks
 * while {@code Entity.baseTick()}, status effects, {@code Mob.checkDespawn()}, and real-time
 * {@link AgeableMob} growth/breeding timers continue untouched.
 */
@Mixin(LivingEntity.class)
public abstract class LivingEntityDabMixin {

    @WrapWithCondition(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/LivingEntity;aiStep()V"
            )
    )
    private boolean ticktrim$shouldRunAiStep(LivingEntity instance) {
        if (!(instance instanceof Mob mob)) {
            return true;
        }
        Level level = mob.level();
        if (level.isClientSide || !(level instanceof ServerLevel serverLevel)) {
            return true;
        }
        if (DabThrottleLogic.shouldRunAiStep(mob, serverLevel)) {
            return true;
        }
        // Preserve exact real-time baby growth & breeding cooldowns when AgeableMob.aiStep() is skipped
        if (mob instanceof AgeableMob ageable && ageable.isAlive()) {
            int age = ageable.getAge();
            if (age < 0) {
                ageable.setAge(age + 1);
            } else if (age > 0) {
                ageable.setAge(age - 1);
            }
        }
        return false;
    }
}
