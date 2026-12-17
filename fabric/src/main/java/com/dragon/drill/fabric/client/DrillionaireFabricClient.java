package com.dragon.drill.fabric.client;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.client.DrillClient;
import com.dragon.drill.client.DrillHud;
import com.dragon.drill.network.Network;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.HudRenderCallback;
import net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents;

/** Fabric client glue: turns Fabric's client callbacks into DrillClient calls. */
public class DrillionaireFabricClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        Drillionaire.client = DrillClient.INSTANCE;
        DrillClient.init();
        for (Network.Packet<?> p : Network.PACKETS) if (!p.serverbound()) registerClientReceiver(p);
        ClientTickEvents.END_CLIENT_TICK.register(mc -> DrillClient.tick());
        ClientPlayConnectionEvents.DISCONNECT.register((handler, mc) -> DrillClient.loggedOut());
        HudRenderCallback.EVENT.register((g, partialTick) -> DrillHud.render(g, partialTick, g.guiWidth(), g.guiHeight()));
        WorldRenderEvents.AFTER_TRANSLUCENT.register(ctx -> DrillClient.renderLevel(ctx.matrixStack(), ctx.camera(), ctx.tickDelta()));
    }

    private static <T> void registerClientReceiver(Network.Packet<T> p) {
        ClientPlayNetworking.registerGlobalReceiver(p.channel(), (client, handler, buf, sender) -> {
            T msg = p.decoder().apply(buf);
            client.execute(() -> p.toClient().accept(msg));
        });
    }
}
