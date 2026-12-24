package io.github.dwwlsm.ticktrim.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class TickTrimClientConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue ENABLE_IRIS_SHADOW_CULLING;
    private static final ModConfigSpec.BooleanValue CULL_SHEEP_FUR_IN_SHADOWS;
    private static final ModConfigSpec.DoubleValue SHEEP_FUR_SHADOW_CULL_DISTANCE;
    private static final ModConfigSpec.BooleanValue CULL_TINY_ENTITIES_IN_SHADOWS;
    private static final ModConfigSpec.DoubleValue PASSIVE_MOB_SHADOW_CUTOFF_DISTANCE;
    private static final ModConfigSpec.BooleanValue ENABLE_PARTICLE_LIGHT_CACHE;
    private static final ModConfigSpec.IntValue PARTICLE_LIGHT_CACHE_TTL_TICKS;

    // Hot-path volatile cache (avoids NightConfig lookups per entity/particle render)
    private static volatile boolean enableIrisShadowCulling = true;
    private static volatile boolean cullSheepFurInShadows = true;
    private static volatile double sheepFurShadowCullDistance = 4.0;
    private static volatile double sheepFurShadowCullDistanceSq = 16.0;
    private static volatile boolean cullTinyEntitiesInShadows = true;
    private static volatile double passiveMobShadowCutoffDistance = 32.0;
    private static volatile double passiveMobShadowCutoffDistanceSq = 32.0 * 32.0;
    private static volatile boolean enableParticleLightCache = true;
    private static volatile int particleLightCacheTtlTicks = 4;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Feature 2: Iris Shadow-Pass Cosmetic & Entity Culling (main render pass is never modified; auto-disabled when Iris is absent)")
                .push("iris_shadow_culling");

        ENABLE_IRIS_SHADOW_CULLING = builder
                .comment("Master toggle for Iris shadow-pass entity & cosmetic culling.")
                .define("enable_iris_shadow_culling", true);

        CULL_SHEEP_FUR_IN_SHADOWS = builder
                .comment("Skip SheepFurLayer rendering during the Iris shadow pass beyond sheep_fur_shadow_cull_distance.")
                .define("cull_sheep_fur_in_shadows", true);

        SHEEP_FUR_SHADOW_CULL_DISTANCE = builder
                .comment("Minimum distance (blocks) from camera to cull SheepFurLayer during the shadow pass (0.0 = always cull in shadow pass).")
                .defineInRange("sheep_fur_shadow_cull_distance", 4.0, 0.0, 128.0);

        CULL_TINY_ENTITIES_IN_SHADOWS = builder
                .comment("Skip shadow-pass rendering for tiny non-living entities (ItemEntity, ItemFrame, Arrow, SpectralArrow, ExperienceOrb).")
                .define("cull_tiny_entities_in_shadows", true);

        PASSIVE_MOB_SHADOW_CUTOFF_DISTANCE = builder
                .comment("Skip shadow-pass rendering for distant passive animals beyond this radius in blocks (0.0 = disable passive-mob shadow cutoff).")
                .defineInRange("passive_mob_shadow_cutoff_distance", 32.0, 0.0, 256.0);

        builder.pop();

        builder.comment("Feature 3: Two-Level Multi-Tick Particle Light-Color Cache")
                .push("particle_light_cache");

        ENABLE_PARTICLE_LIGHT_CACHE = builder
                .comment("Cache Particle.getLightColor(partialTick) per packed block position using a per-particle L1 cache and shared bounded L2 block cache.")
                .define("enable_particle_light_cache", true);

        PARTICLE_LIGHT_CACHE_TTL_TICKS = builder
                .comment("Maximum lifetime in client game ticks before a cached block-position light value refreshes (4 ticks = 200 ms; moving across blocks always refreshes immediately).")
                .defineInRange("particle_light_cache_ttl_ticks", 4, 1, 20);

        builder.pop();

        SPEC = builder.build();
    }

    private TickTrimClientConfig() {
    }

    public static void bake() {
        enableIrisShadowCulling = ENABLE_IRIS_SHADOW_CULLING.get();
        cullSheepFurInShadows = CULL_SHEEP_FUR_IN_SHADOWS.get();
        double furDist = SHEEP_FUR_SHADOW_CULL_DISTANCE.get();
        sheepFurShadowCullDistance = furDist;
        sheepFurShadowCullDistanceSq = furDist * furDist;
        cullTinyEntitiesInShadows = CULL_TINY_ENTITIES_IN_SHADOWS.get();
        double mobDist = PASSIVE_MOB_SHADOW_CUTOFF_DISTANCE.get();
        passiveMobShadowCutoffDistance = mobDist;
        passiveMobShadowCutoffDistanceSq = mobDist * mobDist;
        enableParticleLightCache = ENABLE_PARTICLE_LIGHT_CACHE.get();
        particleLightCacheTtlTicks = PARTICLE_LIGHT_CACHE_TTL_TICKS.get();
    }

    public static boolean enableIrisShadowCulling() {
        return enableIrisShadowCulling;
    }

    public static boolean cullSheepFurInShadows() {
        return cullSheepFurInShadows;
    }

    public static double sheepFurShadowCullDistance() {
        return sheepFurShadowCullDistance;
    }

    public static double sheepFurShadowCullDistanceSq() {
        return sheepFurShadowCullDistanceSq;
    }

    public static boolean cullTinyEntitiesInShadows() {
        return cullTinyEntitiesInShadows;
    }

    public static double passiveMobShadowCutoffDistance() {
        return passiveMobShadowCutoffDistance;
    }

    public static double passiveMobShadowCutoffDistanceSq() {
        return passiveMobShadowCutoffDistanceSq;
    }

    public static boolean enableParticleLightCache() {
        return enableParticleLightCache;
    }

    public static int particleLightCacheTtlTicks() {
        return particleLightCacheTtlTicks;
    }
}
