package com.dragon.drill.network;

import com.dragon.drill.math.BigNum;
import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client, every tick something happened in the pit: what was hit / broken and for how much (the client
 * draws the numbers and plays the sounds). combo: the receiver's own combo.
 */
public record EffectBatchPacket(List<Effect> effects, int combo) {
    /** Kinds of effects. */
    public static final byte DAMAGE = 0, BREAK = 1, CRIT = 2, SUPER = 3, GOLD = 4, DIAMOND = 5, VOID = 6, CHAIN = 7, DRILL = 8, MORE = 9,
            WEAK = 10, ANCHOR = 11, CORE = 12, TRIPLE = 13;

    /** pos: BlockPos.asLong; owner: entity id of the player who did it. */
    public record Effect(long pos, BigNum amount, byte kind, int owner) {}

    public static void encode(EffectBatchPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.effects.size());
        for (Effect e : m.effects) {
            buf.writeLong(e.pos);
            e.amount.write(buf);
            buf.writeByte(e.kind);
            buf.writeVarInt(e.owner);
        }
        buf.writeVarInt(m.combo);
    }

    public static EffectBatchPacket decode(FriendlyByteBuf buf) {
        int n = Math.min(buf.readVarInt(), 512);
        List<Effect> list = new ArrayList<>(n);
        for (int i = 0; i < n; i++) list.add(new Effect(buf.readLong(), BigNum.read(buf), buf.readByte(), buf.readVarInt()));
        return new EffectBatchPacket(list, buf.readVarInt());
    }
}
