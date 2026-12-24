package io.github.dwwlsm.ticktrim.diagnostics;

import com.mojang.brigadier.CommandDispatcher;
import io.github.dwwlsm.ticktrim.TickTrimMod;
import io.github.dwwlsm.ticktrim.compat.SableCompatBridge;
import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.config.TickTrimConfig;
import io.github.dwwlsm.ticktrim.mixin.TickTrimMixinPlugin;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

import java.util.Locale;

public final class TickTrimCommand {
    private TickTrimCommand() {
    }

    public static void onRegisterCommands(RegisterCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("ticktrim")
                        .requires(source -> source.hasPermission(2))
                        .then(Commands.literal("status").executes(ctx -> sendStatus(ctx.getSource())))
                        .then(Commands.literal("reset").executes(ctx -> resetCounters(ctx.getSource())))
        );
    }

    private static int sendStatus(CommandSourceStack source) {
        long skips = TickTrimStats.dabSkips();
        long throttledRuns = TickTrimStats.dabThrottledRuns();
        long fullRate = TickTrimStats.dabFullRate();
        long excluded = TickTrimStats.dabExcluded();
        long dabTotal = skips + throttledRuns + fullRate + excluded;
        double skipPct = dabTotal > 0 ? (100.0 * skips) / dabTotal : 0.0;

        StringBuilder sb = new StringBuilder();
        sb.append("[TickTrim ").append(TickTrimMod.VERSION).append("] Status\n");
        sb.append(String.format(
                Locale.ROOT,
                "  Server DAB: enabled=%s | tiers: 0-%.0fm (1/1), %.0f-%.0fm (1/%d), >%.0fm (1/%d) | hostiles=%s villagers=%s sableBridge=%s\n",
                TickTrimConfig.enableDab(),
                TickTrimConfig.tier1Distance(),
                TickTrimConfig.tier1Distance(),
                TickTrimConfig.tier2Distance(),
                TickTrimConfig.tier1Interval(),
                TickTrimConfig.tier2Distance(),
                TickTrimConfig.tier2Interval(),
                TickTrimConfig.throttleDistantHostiles(),
                TickTrimConfig.throttleDistantVillagers(),
                SableCompatBridge.isActive()
        ));
        sb.append(String.format(
                Locale.ROOT,
                "  DAB Counters: skips=%d (%.1f%%), throttledRuns=%d, nearFullRate=%d, excluded=%d\n",
                skips, skipPct, throttledRuns, fullRate, excluded
        ));
        sb.append(String.format(
                Locale.ROOT,
                "  Async Separation: enabled=%s | applied=%d, fallback=%d, notReady=%d, snaps=%d (last=%d), avgSnap=%.1fus, avgWorker=%.1fus",
                TickTrimConfig.enableAsyncEntitySeparation(),
                TickTrimStats.asyncSepApplied(),
                TickTrimStats.asyncSepVanillaFallback(),
                TickTrimStats.asyncSepNotReady(),
                TickTrimStats.asyncSepSnapshots(),
                TickTrimStats.asyncSepLastSnapCount(),
                TickTrimStats.asyncSepAvgSnapUs(),
                TickTrimStats.asyncSepAvgWorkerUs()
        ));

        if (FMLEnvironment.dist.isClient()) {
            sb.append('\n').append(formatClientSummary());
        }

        source.sendSuccess(() -> Component.literal(sb.toString()), false);
        return 1;
    }

    private static int resetCounters(CommandSourceStack source) {
        TickTrimStats.reset();
        if (FMLEnvironment.dist.isClient()) {
            TickTrimClientStats.reset();
        }
        source.sendSuccess(() -> Component.literal("[TickTrim] Diagnostic counters reset."), false);
        return 1;
    }

    public static String formatClientSummary() {
        long furCulls = TickTrimClientStats.sheepFurShadowCulls();
        long tinyCulls = TickTrimClientStats.tinyEntityShadowCulls();
        long passiveCulls = TickTrimClientStats.passiveMobShadowCulls();
        long l1Hits = TickTrimClientStats.particleLightL1Hits();
        long l2Hits = TickTrimClientStats.particleLightL2Hits();
        long hits = l1Hits + l2Hits;
        long misses = TickTrimClientStats.particleLightMisses();
        long lightTotal = hits + misses;
        double hitPct = lightTotal > 0 ? (100.0 * hits) / lightTotal : 0.0;

        return String.format(
                Locale.ROOT,
                "  Client Iris Shadow Cull: mixins=%s enabled=%s | fur=%d (>%.1fm), tiny=%d, passive=%d (>%.0fm)\n"
                        + "  Client Particle Light Cache: enabled=%s ttl=%dt | hits=%d (%.1f%%: L1=%d, L2=%d), misses=%d",
                TickTrimMixinPlugin.isIrisShadowMixinsActive(),
                TickTrimClientConfig.enableIrisShadowCulling(),
                furCulls,
                TickTrimClientConfig.sheepFurShadowCullDistance(),
                tinyCulls,
                passiveCulls,
                TickTrimClientConfig.passiveMobShadowCutoffDistance(),
                TickTrimClientConfig.enableParticleLightCache(),
                TickTrimClientConfig.particleLightCacheTtlTicks(),
                hits,
                hitPct,
                l1Hits,
                l2Hits,
                misses
        );
    }
}
