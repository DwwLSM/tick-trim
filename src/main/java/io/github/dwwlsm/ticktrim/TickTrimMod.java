package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.compat.SableCompatBridge;
import io.github.dwwlsm.ticktrim.config.TickTrimConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimCommand;
import io.github.dwwlsm.ticktrim.mixin.TickTrimMixinPlugin;
import io.github.dwwlsm.ticktrim.separation.AsyncSeparationManager;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.common.NeoForge;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Mod(TickTrimMod.MOD_ID)
public final class TickTrimMod {
    public static final String MOD_ID = "ticktrim";
    public static final String VERSION = "0.2.1";
    public static final Logger LOGGER = LoggerFactory.getLogger("TickTrim");

    public TickTrimMod(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.COMMON, TickTrimConfig.SPEC);
        modEventBus.addListener(this::onCommonConfigLoading);
        modEventBus.addListener(this::onCommonConfigReloading);

        NeoForge.EVENT_BUS.addListener(TickTrimCommand::onRegisterCommands);
        NeoForge.EVENT_BUS.addListener(AsyncSeparationManager::onLevelTickPre);
        NeoForge.EVENT_BUS.addListener(AsyncSeparationManager::onLevelTickPost);
        NeoForge.EVENT_BUS.addListener(AsyncSeparationManager::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(AsyncSeparationManager::onServerStopping);

        SableCompatBridge.init(ModList.get().isLoaded("sable"));

        if (FMLEnvironment.dist.isClient()) {
            TickTrimClientInit.init(modEventBus, modContainer);
        }

        LOGGER.info(
                "TickTrim {} initialized (dist={}, irisShadowMixins={}, sableBridge={})",
                VERSION,
                FMLEnvironment.dist,
                TickTrimMixinPlugin.isIrisShadowMixinsActive(),
                SableCompatBridge.isActive()
        );
    }

    private void onCommonConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == TickTrimConfig.SPEC) {
            TickTrimConfig.bake();
        }
    }

    private void onCommonConfigReloading(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == TickTrimConfig.SPEC) {
            TickTrimConfig.bake();
            if (TickTrimConfig.debugLog()) {
                LOGGER.info("Reloaded ticktrim-common.toml");
            }
        }
    }
}
