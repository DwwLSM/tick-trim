package io.github.dwwlsm.ticktrim.diagnostics;

import com.mojang.brigadier.CommandDispatcher;
import io.github.dwwlsm.ticktrim.TickTrimMod;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;

/**
 * Client-side command (/ticktrim-client status | reset) for inspecting local shadow-cull
 * and particle light-cache counters even when connected to a remote dedicated server.
 */
public final class TickTrimClientCommand {
    private TickTrimClientCommand() {
    }

    public static void onRegisterClientCommands(RegisterClientCommandsEvent event) {
        CommandDispatcher<CommandSourceStack> dispatcher = event.getDispatcher();
        dispatcher.register(
                Commands.literal("ticktrim-client")
                        .then(Commands.literal("status").executes(ctx -> {
                            String msg = "[TickTrim " + TickTrimMod.VERSION + "] Client Status\n"
                                    + TickTrimCommand.formatClientSummary();
                            ctx.getSource().sendSuccess(() -> Component.literal(msg), false);
                            return 1;
                        }))
                        .then(Commands.literal("reset").executes(ctx -> {
                            TickTrimClientStats.reset();
                            ctx.getSource().sendSuccess(() -> Component.literal("[TickTrim] Client counters reset."), false);
                            return 1;
                        }))
        );
    }
}
