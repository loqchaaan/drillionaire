package com.dragon.drill.network;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;

/** Server -> client: a visual effect at a place (the client draws particles / markers). */
public record FxPacket(int type, BlockPos pos, int radius, int ticks) {
    public static final int LAYER_BREAK = 0, EXPAND = 1, ANCHOR = 2, CORE = 3, PRISM = 4, WEAK_POINT = 5, LANDING = 6,
            METEOR_WARN = 7, METEOR_IMPACT = 8, NEON = 9, PING = 10, GLIDE = 11,
    /** A pet used its skill: radius = species, ticks = the owner's entity id. */
    PET_TECH = 12;

    public static void encode(FxPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.type);
        buf.writeBlockPos(m.pos);
        buf.writeVarInt(m.radius);
        buf.writeVarInt(m.ticks);
    }

    public static FxPacket decode(FriendlyByteBuf buf) {
        return new FxPacket(buf.readVarInt(), buf.readBlockPos(), buf.readVarInt(), buf.readVarInt());
    }
}
