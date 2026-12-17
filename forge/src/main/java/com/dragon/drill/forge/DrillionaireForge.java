package com.dragon.drill.forge;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.platform.Platform;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.DistExecutor;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;

/** Forge / NeoForge entry point. Game events: ForgeEvents (both sides), client.ForgeClient (client only). */
@Mod(Drillionaire.MODID)
public class DrillionaireForge {
    public DrillionaireForge() {
        IEventBus modBus = FMLJavaModLoadingContext.get().getModEventBus();
        Drillionaire.init();
        Platform.registerAll(modBus);
        modBus.addListener(DrillionaireForge::commonSetup);
        DistExecutor.unsafeRunWhenOn(Dist.CLIENT, () -> com.dragon.drill.forge.client.ForgeClient::init);
    }

    private static void commonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(Platform::registerPackets);
    }
}
