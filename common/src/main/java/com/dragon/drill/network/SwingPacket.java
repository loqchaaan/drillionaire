package com.dragon.drill.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/** Client -> server: one swing at this pit block (sent every few ticks while the attack key is held). */
public record SwingPacket(BlockPos pos) {
    public static void encode(SwingPacket m, FriendlyByteBuf buf) {
        buf.writeBlockPos(m.pos);
    }

    public static SwingPacket decode(FriendlyByteBuf buf) {
        return new SwingPacket(buf.readBlockPos());
    }
}
