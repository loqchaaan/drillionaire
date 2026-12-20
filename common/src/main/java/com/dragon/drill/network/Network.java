package com.dragon.drill.network;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.platform.ClientPlatform;
import com.dragon.drill.platform.Platform;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Function;

/**
 * All packets of the mod. Each loader sends them its own way (Forge / NeoForge: one SimpleChannel
 * "drillionaire:main" with these ids; Fabric: one channel per packet, "drillionaire:&lt;name&gt;").
 * Handlers always run on the main thread.
 */
public final class Network {
    public static final String VERSION = "5";
    public static final ResourceLocation CHANNEL = new ResourceLocation(Drillionaire.MODID, "main");

    /** toServer: handler on the server (with the sender); toClient: handler on the client. Exactly one is set. */
    public record Packet<T>(int id, String name, Class<T> type, BiConsumer<T, FriendlyByteBuf> encoder,
                            Function<FriendlyByteBuf, T> decoder, BiConsumer<T, ServerPlayer> toServer,
                            Consumer<T> toClient) {
        public boolean serverbound() {
            return toServer != null;
        }

        public ResourceLocation channel() {
            return new ResourceLocation(Drillionaire.MODID, name);
        }
    }

    public static final List<Packet<?>> PACKETS = List.of(
            toServer(0, "swing", SwingPacket.class, SwingPacket::encode, SwingPacket::decode,
                    (m, p) -> AbyssGame.onSwingPacket(p, m.pos())),
            toServer(1, "buy", BuyPacket.class, BuyPacket::encode, BuyPacket::decode,
                    (m, p) -> AbyssGame.buy(p, m.upgrade(), m.count())),
            toServer(2, "collapse", CollapsePacket.class, CollapsePacket::encode, CollapsePacket::decode,
                    (m, p) -> AbyssGame.vote(p, m.yes())),
            toClient(3, "hud", HudSyncPacket.class, HudSyncPacket::encode, HudSyncPacket::decode, m -> Drillionaire.client.onHud(m)),
            toClient(4, "levels", PlayerSyncPacket.class, PlayerSyncPacket::encode, PlayerSyncPacket::decode,
                    m -> Drillionaire.client.onLevels(m)),
            toClient(5, "effects", EffectBatchPacket.class, EffectBatchPacket::encode, EffectBatchPacket::decode,
                    m -> Drillionaire.client.onEffects(m)),
            toClient(6, "banner", BannerPacket.class, BannerPacket::encode, BannerPacket::decode, m -> Drillionaire.client.onBanner(m)),
            toServer(7, "skill", SkillPacket.class, SkillPacket::encode, SkillPacket::decode,
                    (m, p) -> AbyssGame.skillAction(p, m.action(), m.skill())),
            toClient(8, "skills", SkillSyncPacket.class, SkillSyncPacket::encode, SkillSyncPacket::decode,
                    m -> Drillionaire.client.onSkills(m)),
            toClient(9, "fx", FxPacket.class, FxPacket::encode, FxPacket::decode, m -> Drillionaire.client.onFx(m)),
            toClient(10, "toolfx", ToolFxPacket.class, ToolFxPacket::encode, ToolFxPacket::decode, m -> Drillionaire.client.onToolFx(m)),
            toClient(11, "pets", PetSyncPacket.class, PetSyncPacket::encode, PetSyncPacket::decode, m -> Drillionaire.client.onPets(m)),
            toClient(12, "petvisuals", PetVisualsPacket.class, PetVisualsPacket::encode, PetVisualsPacket::decode,
                    m -> Drillionaire.client.onPetVisuals(m)),
            toServer(13, "pet", PetPacket.class, PetPacket::encode, PetPacket::decode,
                    (m, p) -> com.dragon.drill.game.pet.Pets.action(p, m.action(), m.arg())));

    private Network() {}

    private static <T> Packet<T> toServer(int id, String name, Class<T> type, BiConsumer<T, FriendlyByteBuf> enc,
                                          Function<FriendlyByteBuf, T> dec, BiConsumer<T, ServerPlayer> handler) {
        return new Packet<>(id, name, type, enc, dec, handler, null);
    }

    private static <T> Packet<T> toClient(int id, String name, Class<T> type, BiConsumer<T, FriendlyByteBuf> enc,
                                          Function<FriendlyByteBuf, T> dec, Consumer<T> handler) {
        return new Packet<>(id, name, type, enc, dec, null, handler);
    }

    /** Client only. Does nothing if the server doesn't have the mod. */
    public static void sendToServer(Object msg) {
        if (ClientPlatform.serverHasMod()) ClientPlatform.sendToServer(msg);
    }

    public static void sendToPlayer(ServerPlayer player, Object msg) {
        Platform.sendToPlayer(player, msg);
    }
}
