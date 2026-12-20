package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Client -> server: take a pet out / put it back (arg: the pet's id), take a pet tree node (arg: PetNode ordinal). */
public record PetPacket(int action, int arg) {
    public static final int OUT = 0, IN = 1, NODE = 2;

    public static void encode(PetPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.action);
        buf.writeVarInt(m.arg);
    }

    public static PetPacket decode(FriendlyByteBuf buf) {
        return new PetPacket(buf.readVarInt(), buf.readVarInt());
    }
}
