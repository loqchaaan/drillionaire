package com.dragon.drill.network;

import com.dragon.drill.math.BigNum;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server -> client, twice a second: the numbers of the HUD and the upgrade / skill screens.
 * fever: gauge 0..1; feverTicks: ticks of fever left (0 = none). voteSeconds -1 = no vote.
 * layer: how close the floor is to falling (0..1); swingMult: your swing speed multiplier (skills).
 */
public record HudSyncPacket(BigNum g, BigNum rate, long depth, long maxDepthRun, long bestDepth, float fever, int feverTicks,
                            int players, int prestiges, int relics, long prestigeReq, int voteYes, int voteNo, int voteSeconds,
                            boolean voted, int radius, float layer, int anchorsLeft, int anchorsTotal, int coreLeft, int sp,
                            float swingMult, float feverMult, int collapseTicks, int event, boolean glide) {
    public static void encode(HudSyncPacket m, FriendlyByteBuf buf) {
        m.g.write(buf);
        m.rate.write(buf);
        buf.writeVarLong(m.depth);
        buf.writeVarLong(m.maxDepthRun);
        buf.writeVarLong(m.bestDepth);
        buf.writeFloat(m.fever);
        buf.writeVarInt(m.feverTicks);
        buf.writeVarInt(m.players);
        buf.writeVarInt(m.prestiges);
        buf.writeVarInt(m.relics);
        buf.writeVarLong(m.prestigeReq);
        buf.writeVarInt(m.voteYes);
        buf.writeVarInt(m.voteNo);
        buf.writeInt(m.voteSeconds);
        buf.writeBoolean(m.voted);
        buf.writeVarInt(m.radius);
        buf.writeFloat(m.layer);
        buf.writeVarInt(m.anchorsLeft);
        buf.writeVarInt(m.anchorsTotal);
        buf.writeVarInt(m.coreLeft);
        buf.writeInt(m.sp);
        buf.writeFloat(m.swingMult);
        buf.writeFloat(m.feverMult);
        buf.writeInt(m.collapseTicks);
        buf.writeVarInt(m.event);
        buf.writeBoolean(m.glide);
    }

    public static HudSyncPacket decode(FriendlyByteBuf buf) {
        return new HudSyncPacket(BigNum.read(buf), BigNum.read(buf), buf.readVarLong(), buf.readVarLong(), buf.readVarLong(),
                buf.readFloat(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarLong(),
                buf.readVarInt(), buf.readVarInt(), buf.readInt(), buf.readBoolean(), buf.readVarInt(), buf.readFloat(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readInt(), buf.readFloat(), buf.readFloat(), buf.readInt(),
                buf.readVarInt(), buf.readBoolean());
    }
}
