package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Server -> client: your upgrade levels (after buying, logging in, a collapse). */
public record PlayerSyncPacket(int[] levels) {
    public static void encode(PlayerSyncPacket m, FriendlyByteBuf buf) {
        buf.writeVarIntArray(m.levels);
    }

    public static PlayerSyncPacket decode(FriendlyByteBuf buf) {
        return new PlayerSyncPacket(buf.readVarIntArray());
    }
}
