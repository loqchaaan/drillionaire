package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Server -> client: your upgrade levels and tools (bought, power levels, tool trees, TNT charges). */
public record PlayerSyncPacket(int[] levels, long tools, int[] toolPower, byte[] toolTree, int tntCharges) {
    public static void encode(PlayerSyncPacket m, FriendlyByteBuf buf) {
        buf.writeVarIntArray(m.levels);
        buf.writeLong(m.tools);
        buf.writeVarIntArray(m.toolPower);
        buf.writeByteArray(m.toolTree);
        buf.writeVarInt(m.tntCharges);
    }

    public static PlayerSyncPacket decode(FriendlyByteBuf buf) {
        return new PlayerSyncPacket(buf.readVarIntArray(), buf.readLong(), buf.readVarIntArray(), buf.readByteArray(), buf.readVarInt());
    }
}
