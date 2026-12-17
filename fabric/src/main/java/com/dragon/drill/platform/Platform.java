package com.dragon.drill.platform;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.network.Network;
import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.ItemLike;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Fabric side of everything the shared code needs from the loader (Forge / NeoForge have their own class with the
 * same name and methods).
 */
public final class Platform {
    private static final Map<Class<?>, Network.Packet<?>> PACKETS_BY_TYPE = new HashMap<>();

    static {
        for (Network.Packet<?> p : Network.PACKETS) PACKETS_BY_TYPE.put(p.type(), p);
    }

    private Platform() {}

    /** Registration is immediate on Fabric. */
    @SuppressWarnings("unchecked")
    public static <R, T extends R> Supplier<T> register(ResourceKey<? extends Registry<R>> registry, String name, Supplier<T> factory) {
        Registry<R> reg = (Registry<R>) BuiltInRegistries.REGISTRY.get(registry.location());
        if (reg == null) throw new IllegalStateException("Unknown registry " + registry.location());
        T obj = Registry.register(reg, new ResourceLocation(Drillionaire.MODID, name), factory.get());
        return () -> obj;
    }

    public static void addToCreativeTab(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item) {
        ItemGroupEvents.modifyEntriesEvent(tab).register(entries -> entries.accept(item.get()));
    }

    /** Fabric only: the packet description of a message. */
    @SuppressWarnings("unchecked")
    public static <T> Network.Packet<T> packetOf(T msg) {
        Network.Packet<T> p = (Network.Packet<T>) PACKETS_BY_TYPE.get(msg.getClass());
        if (p == null) throw new IllegalArgumentException("Not a packet: " + msg.getClass());
        return p;
    }

    public static <T> FriendlyByteBuf encode(Network.Packet<T> p, T msg) {
        FriendlyByteBuf buf = PacketByteBufs.create();
        p.encoder().accept(msg, buf);
        return buf;
    }

    /** Fabric only: server-side receivers (main entry point). */
    public static void registerServerReceivers() {
        for (Network.Packet<?> p : Network.PACKETS) if (p.serverbound()) registerServerReceiver(p);
    }

    private static <T> void registerServerReceiver(Network.Packet<T> p) {
        ServerPlayNetworking.registerGlobalReceiver(p.channel(), (server, player, handler, buf, sender) -> {
            T msg = p.decoder().apply(buf);
            server.execute(() -> p.toServer().accept(msg, player));
        });
    }

    public static void sendToPlayer(ServerPlayer player, Object msg) {
        Network.Packet<Object> p = packetOf(msg);
        if (ServerPlayNetworking.canSend(player, p.channel())) ServerPlayNetworking.send(player, p.channel(), encode(p, msg));
    }
}
