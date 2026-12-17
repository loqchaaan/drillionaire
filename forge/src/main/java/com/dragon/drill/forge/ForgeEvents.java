package com.dragon.drill.forge;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.game.DrillCommands;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.event.RegisterCommandsEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;

/** Forge / NeoForge game events (both sides) -> AbyssGame. */
@Mod.EventBusSubscriber(modid = Drillionaire.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ForgeEvents {
    private ForgeEvents() {}

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent e) {
        if (e.phase != TickEvent.Phase.END) return;
        var server = ServerLifecycleHooks.getCurrentServer();
        if (server != null) AbyssGame.serverTick(server);
    }

    @SubscribeEvent
    public static void login(PlayerEvent.PlayerLoggedInEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) AbyssGame.onLogin(p);
    }

    @SubscribeEvent
    public static void logout(PlayerEvent.PlayerLoggedOutEvent e) {
        if (e.getEntity() instanceof ServerPlayer p) AbyssGame.onLogout(p);
    }

    @SubscribeEvent
    public static void breakBlock(BlockEvent.BreakEvent e) {
        if (!AbyssGame.mayBreak(e.getState())) e.setCanceled(true);
    }

    @SubscribeEvent
    public static void commands(RegisterCommandsEvent e) {
        DrillCommands.register(e.getDispatcher());
    }
}
