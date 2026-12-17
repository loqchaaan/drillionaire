package com.dragon.drill.forge.client;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.client.DrillClient;
import com.dragon.drill.client.DrillHud;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Forge / NeoForge client glue: turns Forge's client events into DrillClient calls. Never loaded on a server. */
public final class ForgeClient {
    private ForgeClient() {}

    /** From the mod constructor, client only. */
    public static void init() {
        Drillionaire.client = DrillClient.INSTANCE;
        DrillClient.init();
    }

    @Mod.EventBusSubscriber(modid = Drillionaire.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
    public static final class ModBus {
        private ModBus() {}

        @SubscribeEvent
        public static void overlays(RegisterGuiOverlaysEvent e) {
            e.registerAboveAll("hud", (gui, g, partialTick, w, h) -> DrillHud.render(g, partialTick, w, h));
        }
    }

    @Mod.EventBusSubscriber(modid = Drillionaire.MODID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.FORGE)
    public static final class ForgeBus {
        private ForgeBus() {}

        @SubscribeEvent
        public static void tick(TickEvent.ClientTickEvent e) {
            if (e.phase == TickEvent.Phase.END) DrillClient.tick();
        }

        @SubscribeEvent
        public static void logout(ClientPlayerNetworkEvent.LoggingOut e) {
            DrillClient.loggedOut();
        }

        @SubscribeEvent
        public static void renderLevel(RenderLevelStageEvent e) {
            if (e.getStage() == RenderLevelStageEvent.Stage.AFTER_PARTICLES) {
                DrillClient.renderLevel(e.getPoseStack(), e.getCamera(), e.getPartialTick());
            }
        }
    }
}
