package com.dragon.drill.network;

import net.minecraft.network.FriendlyByteBuf;

/**
 * Server -> client: a tool skill went off (the client plays its animation). x/y/z: where (the caster, or the target
 * point for TNT / bow / trident / rod), yaw: the direction (degrees), size: the shape's size in blocks, arg: per tool
 * (charge, a delay in ticks, the number of arrows...), seed: so every client draws the same random arrows.
 * tool = -1: the fishing line bit (to the caster only).
 */
public record ToolFxPacket(int tool, float x, float y, float z, float yaw, float size, int arg, long seed) {
    public static void encode(ToolFxPacket m, FriendlyByteBuf buf) {
        buf.writeVarInt(m.tool + 1);
        buf.writeFloat(m.x);
        buf.writeFloat(m.y);
        buf.writeFloat(m.z);
        buf.writeFloat(m.yaw);
        buf.writeFloat(m.size);
        buf.writeVarInt(m.arg);
        buf.writeLong(m.seed);
    }

    public static ToolFxPacket decode(FriendlyByteBuf buf) {
        return new ToolFxPacket(buf.readVarInt() - 1, buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(), buf.readFloat(),
                buf.readVarInt(), buf.readLong());
    }
}
