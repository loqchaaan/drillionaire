package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/**
 * Server -> client: your pets, eggs (kind, progress, need), the ones out, the pet tree, BP left, slots, incubators,
 * the evolution levels, the max level and the eggs since the last 4+ stars (pity).
 */
public record PetSyncPacket(List<Entry> pets, int[] eggKind, long[] eggProgress, long[] eggNeed, int[] out, byte[] tree, int bp,
                            int slots, int incubators, int evo1, int evo2, int maxLevel, int pity) {
    public record Entry(int id, int species, int stars, boolean shiny, int lv, long exp) {}

    public static void encode(PetSyncPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.pets.size());
        for (Entry e : m.pets) {
            buf.writeVarInt(e.id);
            buf.writeVarInt(e.species);
            buf.writeVarInt(e.stars);
            buf.writeBoolean(e.shiny);
            buf.writeVarInt(e.lv);
            buf.writeVarLong(e.exp);
        }
        buf.writeVarIntArray(m.eggKind);
        buf.writeLongArray(m.eggProgress);
        buf.writeLongArray(m.eggNeed);
        buf.writeVarIntArray(m.out);
        buf.writeByteArray(m.tree);
        buf.writeVarInt(m.bp);
        buf.writeVarInt(m.slots);
        buf.writeVarInt(m.incubators);
        buf.writeVarInt(m.evo1);
        buf.writeVarInt(m.evo2);
        buf.writeVarInt(m.maxLevel);
        buf.writeVarInt(m.pity);
    }

    public static PetSyncPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Entry> pets = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            pets.add(new Entry(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean(), buf.readVarInt(), buf.readVarLong()));
        }
        return new PetSyncPacket(pets, buf.readVarIntArray(), buf.readLongArray(), buf.readLongArray(), buf.readVarIntArray(), buf.readByteArray(),
                buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt());
    }
}
