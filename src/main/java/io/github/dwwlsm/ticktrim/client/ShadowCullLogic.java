package io.github.dwwlsm.ticktrim.client;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.ambient.AmbientCreature;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.animal.WaterAnimal;
import net.minecraft.world.entity.decoration.ItemFrame;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.SpectralArrow;

/**
 * Pure decision logic for Iris shadow-pass entity and cosmetic culling.
 */
public final class ShadowCullLogic {
    private ShadowCullLogic() {
    }

    public static boolean shouldCullSheepFur(double distSqToCamera, double cullDistance, double cullDistanceSq) {
        if (cullDistance <= 0.0) {
            return true;
        }
        return distSqToCamera >= cullDistanceSq;
    }

    public static boolean isTinyShadowCullable(Entity entity) {
        return entity instanceof ItemEntity
                || entity instanceof ItemFrame
                || entity instanceof Arrow
                || entity instanceof SpectralArrow
                || entity instanceof ExperienceOrb;
    }

    public static boolean isPassiveShadowCullable(Entity entity) {
        if (entity.isVehicle()) {
            return false;
        }
        return entity instanceof Animal
                || entity instanceof WaterAnimal
                || entity instanceof AmbientCreature;
    }

    public static boolean exceedsCutoff(double distSqToCamera, double cutoffDistance, double cutoffDistanceSq) {
        if (cutoffDistance <= 0.0) {
            return false;
        }
        return distSqToCamera > cutoffDistanceSq;
    }
}
