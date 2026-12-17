package com.dragon.drill.fabric;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.game.DrillCommands;
import com.dragon.drill.platform.Platform;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;

/** Fabric entry point (both sides); the client side is client.DrillionaireFabricClient. */
public class DrillionaireFabric implements ModInitializer {
    @Override
    public void onInitialize() {
        Drillionaire.init();
        Platform.registerServerReceivers();
        ServerTickEvents.END_SERVER_TICK.register(AbyssGame::serverTick);
        ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> AbyssGame.onLogin(handler.player));
        ServerPlayConnectionEvents.DISCONNECT.register((handler, server) -> AbyssGame.onLogout(handler.player));
        PlayerBlockBreakEvents.BEFORE.register((level, player, pos, state, be) -> AbyssGame.mayBreak(state));
        CommandRegistrationCallback.EVENT.register((dispatcher, ctx, env) -> DrillCommands.register(dispatcher));
    }
}
