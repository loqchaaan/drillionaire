package com.dragon.drill.platform;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientPacketListener;

/** Forge / NeoForge side of the client-only things the shared code needs (Fabric has its own version). */
public final class ClientPlatform {
    private ClientPlatform() {}

    /** Is the mod installed on the server we're connected to? */
    public static boolean serverHasMod() {
        ClientPacketListener conn = Minecraft.getInstance().getConnection();
        return conn != null && Platform.CHANNEL.isRemotePresent(conn.getConnection());
    }

    public static void sendToServer(Object msg) {
        Platform.CHANNEL.sendToServer(msg);
    }
}
