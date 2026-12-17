package com.dragon.drill.platform;

import com.dragon.drill.network.Network;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;

/** Fabric side of the client-only things the shared code needs (Forge / NeoForge have their own version). */
public final class ClientPlatform {
    private static final ResourceLocation PROBE = Network.PACKETS.get(0).channel();

    private ClientPlatform() {}

    /** Is the mod installed on the server we're connected to? */
    public static boolean serverHasMod() {
        return Minecraft.getInstance().getConnection() != null && ClientPlayNetworking.canSend(PROBE);
    }

    public static void sendToServer(Object msg) {
        Network.Packet<Object> p = Platform.packetOf(msg);
        ClientPlayNetworking.send(p.channel(), Platform.encode(p, msg));
    }
}
