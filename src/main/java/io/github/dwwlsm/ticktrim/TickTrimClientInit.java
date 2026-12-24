package io.github.dwwlsm.ticktrim;

import io.github.dwwlsm.ticktrim.config.TickTrimClientConfig;
import io.github.dwwlsm.ticktrim.diagnostics.TickTrimClientCommand;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.event.config.ModConfigEvent;
import net.neoforged.neoforge.common.NeoForge;

/**
 * Isolated client-only bootstrap so dedicated servers never load client classes.
 */
final class TickTrimClientInit {
    private TickTrimClientInit() {
    }

    static void init(IEventBus modEventBus, ModContainer modContainer) {
        modContainer.registerConfig(ModConfig.Type.CLIENT, TickTrimClientConfig.SPEC);
        modEventBus.addListener(TickTrimClientInit::onClientConfigLoading);
        modEventBus.addListener(TickTrimClientInit::onClientConfigReloading);
        NeoForge.EVENT_BUS.addListener(TickTrimClientCommand::onRegisterClientCommands);
    }

    private static void onClientConfigLoading(ModConfigEvent.Loading event) {
        if (event.getConfig().getSpec() == TickTrimClientConfig.SPEC) {
            TickTrimClientConfig.bake();
        }
    }

    private static void onClientConfigReloading(ModConfigEvent.Reloading event) {
        if (event.getConfig().getSpec() == TickTrimClientConfig.SPEC) {
            TickTrimClientConfig.bake();
        }
    }
}
