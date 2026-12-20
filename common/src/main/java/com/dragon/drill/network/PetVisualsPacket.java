package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

import java.util.ArrayList;
import java.util.List;

/** Server -> everyone in the pit: whose pets to draw (owner's entity id, species, stage, stars, shiny). */
public record PetVisualsPacket(List<Entry> pets) {
    public record Entry(int owner, int species, int stage, int stars, boolean shiny) {}

    public static void encode(PetVisualsPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.pets.size());
        for (Entry e : m.pets) {
            buf.writeVarInt(e.owner);
            buf.writeVarInt(e.species);
            buf.writeVarInt(e.stage);
            buf.writeVarInt(e.stars);
            buf.writeBoolean(e.shiny);
        }
    }

    public static PetVisualsPacket decode(FriendlyByteBuf buf) {
        int n = buf.readVarInt();
        List<Entry> list = new ArrayList<>();
        for (int i = 0; i < n; i++) list.add(new Entry(buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readVarInt(), buf.readBoolean()));
        return new PetVisualsPacket(list);
    }
}
