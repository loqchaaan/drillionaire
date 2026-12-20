package com.dragon.drill.network;

/**
 * What the client does with the server's packets (and the item's "open screen"). Implemented by client.DrillClient;
 * on a dedicated server it stays NONE, so the shared code never loads a client-only class.
 */
public interface ClientSink {
    ClientSink NONE = new ClientSink() {};

    default void onHud(HudSyncPacket msg) {}

    default void onLevels(PlayerSyncPacket msg) {}

    default void onEffects(EffectBatchPacket msg) {}

    default void onBanner(BannerPacket msg) {}

    default void onSkills(SkillSyncPacket msg) {}

    default void onFx(FxPacket msg) {}

    default void onToolFx(ToolFxPacket msg) {}

    default void onPets(PetSyncPacket msg) {}

    default void onPetVisuals(PetVisualsPacket msg) {}

    default void openPets() {}

    default void openSkillTree() {}

    default void openUpgradeScreen() {}
}
