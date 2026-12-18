package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/** Server -> client: your skill ranks, SP, SP bought with G this run, achievements done; relics, RP, respec used. */
public record SkillSyncPacket(byte[] skills, int sp, int spBought, int achievements, long relics, int rp, boolean respecUsed) {
    public static void encode(SkillSyncPacket m, FriendlyByteBuf buf) {
        buf.writeByteArray(m.skills);
        buf.writeInt(m.sp);
        buf.writeVarInt(m.spBought);
        buf.writeVarInt(m.achievements);
        buf.writeLong(m.relics);
        buf.writeInt(m.rp);
        buf.writeBoolean(m.respecUsed);
    }

    public static SkillSyncPacket decode(FriendlyByteBuf buf) {
        return new SkillSyncPacket(buf.readByteArray(), buf.readInt(), buf.readVarInt(), buf.readVarInt(), buf.readLong(), buf.readInt(),
                buf.readBoolean());
    }
}
