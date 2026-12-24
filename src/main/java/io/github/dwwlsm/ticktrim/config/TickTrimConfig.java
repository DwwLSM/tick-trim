package io.github.dwwlsm.ticktrim.config;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class TickTrimConfig {
    public static final ModConfigSpec SPEC;

    private static final ModConfigSpec.BooleanValue ENABLE_DAB;
    private static final ModConfigSpec.DoubleValue DAB_TIER1_DISTANCE;
    private static final ModConfigSpec.IntValue DAB_TIER1_INTERVAL;
    private static final ModConfigSpec.DoubleValue DAB_TIER2_DISTANCE;
    private static final ModConfigSpec.IntValue DAB_TIER2_INTERVAL;
    private static final ModConfigSpec.BooleanValue DAB_THROTTLE_DISTANT_HOSTILES;
    private static final ModConfigSpec.BooleanValue DAB_THROTTLE_DISTANT_VILLAGERS;
    private static final ModConfigSpec.BooleanValue DAB_EXCLUDE_SABLE_SUBLEVELS;
    private static final ModConfigSpec.BooleanValue ENABLE_ASYNC_ENTITY_SEPARATION;
    private static final ModConfigSpec.BooleanValue DEBUG_LOG;

    // Hot-path volatile cache (avoids NightConfig lookups per entity tick)
    private static volatile boolean enableDab = true;
    private static volatile double tier1Distance = 48.0;
    private static volatile double tier1DistanceSq = 48.0 * 48.0;
    private static volatile int tier1Interval = 2;
    private static volatile double tier2Distance = 96.0;
    private static volatile double tier2DistanceSq = 96.0 * 96.0;
    private static volatile int tier2Interval = 3;
    private static volatile boolean throttleDistantHostiles = false;
    private static volatile boolean throttleDistantVillagers = false;
    private static volatile boolean excludeSableSublevels = true;
    private static volatile boolean enableAsyncEntitySeparation = true;
    private static volatile boolean debugLog = false;

    static {
        ModConfigSpec.Builder builder = new ModConfigSpec.Builder();

        builder.comment("Feature 1: Distance-Based Passive Mob Throttling (DAB) - server-side only")
                .push("dab");

        ENABLE_DAB = builder
                .comment("Enable distance-based passive mob aiStep throttling on the server thread.")
                .define("enable_dab", true);

        DAB_TIER1_DISTANCE = builder
                .comment("Distance in blocks within which mobs always tick at full rate (1/1). Beyond this radius, tier1_interval applies.")
                .defineInRange("dab_tier1_distance", 48.0, 8.0, 256.0);

        DAB_TIER1_INTERVAL = builder
                .comment("Tick interval for mobs between tier1_distance and tier2_distance (2 = run 1 of every 2 ticks, parity-balanced).")
                .defineInRange("dab_tier1_interval", 2, 1, 10);

        DAB_TIER2_DISTANCE = builder
                .comment("Distance in blocks beyond which tier2_interval applies (must be >= tier1_distance).")
                .defineInRange("dab_tier2_distance", 96.0, 16.0, 512.0);

        DAB_TIER2_INTERVAL = builder
                .comment("Tick interval for mobs beyond tier2_distance or in dimensions with no players (3 = run 1 of every 3 ticks).")
                .defineInRange("dab_tier2_interval", 3, 1, 20);

        DAB_THROTTLE_DISTANT_HOSTILES = builder
                .comment("Optional: also throttle distant hostile mobs beyond tier1_distance when they have no active target and are not bosses.")
                .define("dab_throttle_distant_hostiles", false);

        DAB_THROTTLE_DISTANT_VILLAGERS = builder
                .comment("Optional: also throttle distant villagers / wandering traders beyond tier1_distance.")
                .define("dab_throttle_distant_villagers", false);

        DAB_EXCLUDE_SABLE_SUBLEVELS = builder
                .comment("When Sable is installed, never throttle entities tracked by a Sable sub-level or inside a Sable plot grid.")
                .define("dab_exclude_sable_sublevels", true);

        builder.pop();

        builder.comment("Feature 4: Lock-Free Async Snapshot Entity Separation (LivingEntity.pushEntities)")
                .push("async_separation");

        ENABLE_ASYNC_ENTITY_SEPARATION = builder
                .comment("Enable 1-tick-delayed off-thread Uniform Grid entity separation for pushable mobs (default true; set to false to fall back to vanilla pushEntities). When false, zero worker threads or snapshot buffers are used.")
                .define("enable_async_entity_separation", true);

        builder.pop();

        builder.comment("Diagnostic and debug logging options")
                .push("diagnostics");
        DEBUG_LOG = builder
                .comment("Enable verbose diagnostic logging for config reloads and optional compat bridges.")
                .define("debug_log", false);
        builder.pop();

        SPEC = builder.build();
    }

    private TickTrimConfig() {
    }

    public static void bake() {
        enableDab = ENABLE_DAB.get();
        double d1 = DAB_TIER1_DISTANCE.get();
        double d2 = Math.max(d1, DAB_TIER2_DISTANCE.get());
        tier1Distance = d1;
        tier1DistanceSq = d1 * d1;
        tier2Distance = d2;
        tier2DistanceSq = d2 * d2;
        tier1Interval = DAB_TIER1_INTERVAL.get();
        tier2Interval = Math.max(tier1Interval, DAB_TIER2_INTERVAL.get());
        throttleDistantHostiles = DAB_THROTTLE_DISTANT_HOSTILES.get();
        throttleDistantVillagers = DAB_THROTTLE_DISTANT_VILLAGERS.get();
        excludeSableSublevels = DAB_EXCLUDE_SABLE_SUBLEVELS.get();
        enableAsyncEntitySeparation = ENABLE_ASYNC_ENTITY_SEPARATION.get();
        debugLog = DEBUG_LOG.get();
    }

    public static boolean enableDab() {
        return enableDab;
    }

    public static double tier1Distance() {
        return tier1Distance;
    }

    public static double tier1DistanceSq() {
        return tier1DistanceSq;
    }

    public static int tier1Interval() {
        return tier1Interval;
    }

    public static double tier2Distance() {
        return tier2Distance;
    }

    public static double tier2DistanceSq() {
        return tier2DistanceSq;
    }

    public static int tier2Interval() {
        return tier2Interval;
    }

    public static boolean throttleDistantHostiles() {
        return throttleDistantHostiles;
    }

    public static boolean throttleDistantVillagers() {
        return throttleDistantVillagers;
    }

    public static boolean excludeSableSublevels() {
        return excludeSableSublevels;
    }

    public static boolean enableAsyncEntitySeparation() {
        return enableAsyncEntitySeparation;
    }

    public static boolean debugLog() {
        return debugLog;
    }
}
