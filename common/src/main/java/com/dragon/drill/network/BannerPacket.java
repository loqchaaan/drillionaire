package com.dragon.drill.network;

import com.dragon.drill.math.BigNum;
import net.minecraft.network.FriendlyByteBuf;

/**
 * Server -> client: a big announcement in the middle of the screen (with its sound).
 * name: a player's name where it matters; arg: a number (relics, seconds, tier, depth).
 */
public record BannerPacket(int type, BigNum amount, String name, long arg) {
    public static final int DIAMOND = 0, VOID = 1, SHARE = 2, FEVER = 3, VOTE = 4, COLLAPSE = 5, PRESTIGE_READY = 6,
            OFFLINE = 7, LOOP = 8, VOTE_FAILED = 9, RANGE_UNLOCK = 10, LAYER_BREAK = 11, EXPAND = 12, ANCHOR = 13, CORE = 14,
            ACHIEVEMENT = 15, ENCORE = 16, SYNC = 17, COLLAPSE_NOW = 18, SKILL = 19, EVENT = 20, RELIC = 21, MINI_FEVER = 22,
            TRUE_CORE = 23, TOOL_RESULT = 24, TOOL_COMBO = 25, TOOL_NODE = 26, PET_EGG = 27, PET_HATCH = 28, PET_HATCH_OTHER = 29,
            PET_EVOLVE = 30, PET_NODE = 31;

    public static void encode(BannerPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.type);
        m.amount.write(buf);
        buf.writeUtf(m.name, 64);
        buf.writeVarLong(m.arg);
    }

    public static BannerPacket decode(FriendlyByteBuf buf) {
        return new BannerPacket(buf.readVarInt(), BigNum.read(buf), buf.readUtf(64), buf.readVarLong());
    }
}
