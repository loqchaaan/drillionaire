package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Client -> server: start the collapse vote / vote yes (true), or vote no (false). */
public record CollapsePacket(boolean yes) {
    public static void encode(CollapsePacket m, FriendlyByteBuf buf) {
        buf.writeBoolean(m.yes);
    }

    public static CollapsePacket decode(FriendlyByteBuf buf) {
        return new CollapsePacket(buf.readBoolean());
    }
}
