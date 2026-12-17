package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Client -> server: take a skill node / buy a skill point with G / take a relic node / reset the skill tree. */
public record SkillPacket(int action, int skill) {
    public static final int TAKE = 0, BUY_SP = 1, TAKE_RELIC = 2, RESPEC = 3;

    public static void encode(SkillPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.action);
        buf.writeVarInt(m.skill);
    }

    public static SkillPacket decode(FriendlyByteBuf buf) {
        return new SkillPacket(buf.readVarInt(), buf.readVarInt());
    }
}
