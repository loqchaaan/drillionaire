package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Client -> server: buy an upgrade count times (-1 = as many as affordable). */
public record BuyPacket(int upgrade, int count) {
    public static void encode(BuyPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.upgrade);
        buf.writeVarInt(m.count);
    }

    public static BuyPacket decode(FriendlyByteBuf buf) {
        return new BuyPacket(buf.readVarInt(), buf.readVarInt());
    }
}
