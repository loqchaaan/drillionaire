package com.dragon.drill.platform;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.network.Network;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.level.ItemLike;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.network.NetworkDirection;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.PacketDistributor;
import net.minecraftforge.network.simple.SimpleChannel;
import net.minecraftforge.registries.DeferredRegister;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/**
 * Forge / NeoForge side of everything the shared code needs from the loader (Fabric has its own class with the
 * same name and methods).
 */
public final class Platform {
    private static final Map<ResourceKey<?>, DeferredRegister<?>> REGISTERS = new LinkedHashMap<>();
    private static final List<TabEntry> TAB_ITEMS = new ArrayList<>();

    static final SimpleChannel CHANNEL = NetworkRegistry.newSimpleChannel(Network.CHANNEL,
            () -> Network.VERSION,
            NetworkRegistry.acceptMissingOr(Network.VERSION),
            NetworkRegistry.acceptMissingOr(Network.VERSION));

    private record TabEntry(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item) {}

    private Platform() {}

    @SuppressWarnings("unchecked")
    public static <R, T extends R> Supplier<T> register(ResourceKey<? extends Registry<R>> registry, String name, Supplier<T> factory) {
        DeferredRegister<R> reg = (DeferredRegister<R>) REGISTERS.computeIfAbsent(registry,
                k -> DeferredRegister.create(registry, Drillionaire.MODID));
        return reg.register(name, factory);
    }

    public static void addToCreativeTab(ResourceKey<CreativeModeTab> tab, Supplier<? extends ItemLike> item) {
        TAB_ITEMS.add(new TabEntry(tab, item));
    }

    /** Forge only: hands everything registered so far to the mod event bus. */
    public static void registerAll(IEventBus modBus) {
        REGISTERS.values().forEach(r -> r.register(modBus));
        modBus.addListener(Platform::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent e) {
        for (TabEntry t : TAB_ITEMS) if (e.getTabKey() == t.tab()) e.accept(t.item().get());
    }

    /** Forge only: registers the packets (common setup). */
    public static void registerPackets() {
        for (Network.Packet<?> p : Network.PACKETS) registerPacket(p);
    }

    private static <T> void registerPacket(Network.Packet<T> p) {
        CHANNEL.messageBuilder(p.type(), p.id(), p.serverbound() ? NetworkDirection.PLAY_TO_SERVER : NetworkDirection.PLAY_TO_CLIENT)
                .encoder(p.encoder())
                .decoder(p.decoder())
                .consumerMainThread((msg, ctx) -> {
                    if (p.serverbound()) {
                        ServerPlayer sender = ctx.get().getSender();
                        if (sender != null) p.toServer().accept(msg, sender);
                    } else {
                        p.toClient().accept(msg);
                    }
                    ctx.get().setPacketHandled(true);
                })
                .add();
    }

    public static void sendToPlayer(ServerPlayer player, Object msg) {
        if (CHANNEL.isRemotePresent(player.connection.connection)) CHANNEL.send(PacketDistributor.PLAYER.with(() -> player), msg);
    }
}
