package com.dragon.drill.client;

import com.dragon.drill.content.PitBlock;
import com.dragon.drill.game.Achievement;
import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.BannerPacket;
import com.dragon.drill.network.ClientSink;
import com.dragon.drill.network.EffectBatchPacket;
import com.dragon.drill.network.FxPacket;
import com.dragon.drill.network.HudSyncPacket;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.PlayerSyncPacket;
import com.dragon.drill.network.SkillSyncPacket;
import com.dragon.drill.network.SwingPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Client side of the game: sends swings while the attack key is held on a pit block, turns the server's packets
 * into numbers, sounds, banners and particles. Only ever loaded on the client (installed as Drillionaire.client).
 */
public final class DrillClient implements ClientSink {
    public static final DrillClient INSTANCE = new DrillClient();
    public static int ticks;
    private static double swingAcc;
    private static int lastCollapseSecond = -1;

    /** Things to do a few ticks later (the hit-stop before a big jackpot). */
    private record Later(int at, Runnable run) {}

    private static final List<Later> LATER = new ArrayList<>();

    private DrillClient() {}

    // ------------------------------------------------------------ hooks from the loaders

    public static void init() {
        ClientConfig.load();
    }

    public static void tick() {
        ticks++;
        Pops.tick();
        Banners.tick();
        Fx.tick();
        ToolFx.tick();
        ClientPets.tick();
        for (Iterator<Later> it = LATER.iterator(); it.hasNext(); ) {
            Later l = it.next();
            if (ticks >= l.at) {
                it.remove();
                l.run.run();
            }
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || !ClientState.inAbyss()) return;
        HudSyncPacket hud = ClientState.hud;
        // swings: 5 a second times your skills' speed
        double rate = Balance.SWINGS_PER_TICK * (hud == null ? 1 : hud.swingMult());
        HitResult hit = mc.hitResult;
        boolean aiming = mc.screen == null && mc.options.keyAttack.isDown() && hit instanceof BlockHitResult bhr
                && hit.getType() == HitResult.Type.BLOCK && mc.level.getBlockState(bhr.getBlockPos()).getBlock() instanceof PitBlock;
        swingAcc = Math.min(1, swingAcc + rate);
        if (aiming && swingAcc >= 1) {
            swingAcc -= 1;
            Network.sendToServer(new SwingPacket(((BlockHitResult) hit).getBlockPos()));
            mc.player.swing(InteractionHand.MAIN_HAND);
        }
        int fever = ClientState.feverTicks();
        if (fever > 0) {
            // fever "music": a rising arpeggio (Rainbow Overdrive: faster, brighter)
            boolean over = ClientState.has(Skill.F08);
            int step = over ? 2 : 3;
            if (ticks % step == 0) {
                int[] steps = over ? new int[]{0, 4, 7, 11, 12, 16, 19, 16, 12, 7} : new int[]{0, 4, 7, 12, 7, 4};
                int st = steps[(ticks / step) % steps.length];
                play((over ? SoundEvents.NOTE_BLOCK_CHIME : SoundEvents.NOTE_BLOCK_BIT).value(), (float) (0.75 * Math.pow(2, st / 12.0)), 0.25f);
            }
        } else if (hud != null && hud.fever() >= 0.9f && ticks % 16 == 0) {
            play(SoundEvents.WARDEN_HEARTBEAT, 1f, 0.9f);   // "here it comes"
        }
        int collapse = ClientState.collapseTicks();
        if (collapse >= 0) {
            int sec = collapse / 20;
            if (sec != lastCollapseSecond) {
                lastCollapseSecond = sec;
                play(SoundEvents.NOTE_BLOCK_HAT.value(), 0.6f + 0.1f * (10 - sec), 1f);
            }
        } else {
            lastCollapseSecond = -1;
        }
    }

    public static void renderLevel(PoseStack ps, Camera camera, float partialTick) {
        ClientPets.render(ps, camera, partialTick);
        Fx.render(ps, camera, partialTick);
        Pops.render(ps, camera, partialTick);
    }

    public static void loggedOut() {
        ClientState.reset();
        Pops.clear();
        Banners.clear();
        Fx.clear();
        ToolFx.clear();
        ClientPets.clear();
        LATER.clear();
    }

    static void play(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(sound, pitch, volume));
    }

    private static void later(int ticksFromNow, Runnable r) {
        LATER.add(new Later(ticks + ticksFromNow, r));
    }

    /** Silence, then the boom: the hit-stop before a big moment. */
    private static void hitStop(Runnable boom) {
        if (ClientConfig.effectIntensity == 0) {
            boom.run();
            return;
        }
        Minecraft.getInstance().getSoundManager().stop();
        play(SoundEvents.WARDEN_SONIC_CHARGE, 1.6f, 0.6f);
        later(8, boom);
    }

    private static Component t(String ja, String en) {
        return Component.literal(ClientState.ja() ? ja : en);
    }

    // ------------------------------------------------------------ packets

    @Override
    public void onHud(HudSyncPacket msg) {
        HudSyncPacket old = ClientState.hud;
        ClientState.hud = msg;
        ClientState.hudTick = ticks;
        if (old == null) return;
        long unit = msg.g().unitIndex();
        if (unit > old.g().unitIndex() && unit >= 1) {
            String name = BigNum.ofLog10(unit * 3.0).format().replaceAll("[0-9.]", "");
            Banners.show(Component.translatable("drillionaire.banner.unit", name), null, 0xFFD23F, 2.2f, 45);
            play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.2f, 0.6f);
        }
        if (msg.depth() / 50 > old.depth() / 50 && msg.depth() > old.depth()) {
            Banners.show(Component.translatable("drillionaire.banner.band", msg.depth(),
                    Component.translatable("drillionaire.band." + Math.min(4, msg.depth() / 50))), null, 0xC080FF, 2.4f, 60);
            play(SoundEvents.BEACON_POWER_SELECT, 0.8f, 0.8f);
            play(SoundEvents.NOTE_BLOCK_BELL.value(), 0.7f, 0.8f);
            Banners.flash(0xC080FF, 10);
        }
    }

    @Override
    public void onLevels(PlayerSyncPacket msg) {
        int[] old = ClientState.levels;
        ClientState.tools = msg.tools();
        ClientState.toolPower = msg.toolPower();
        ClientState.toolTree = msg.toolTree();
        ClientState.tntCharges = msg.tntCharges();
        ClientState.levels = msg.levels();
        if (ClientState.hud == null) return;
        for (Upgrade u : Upgrade.values()) {
            int i = u.ordinal();
            if (!u.hasMilestones() || i >= old.length || i >= msg.levels().length) continue;
            if (msg.levels()[i] / 25 > old[i] / 25 && msg.levels()[i] > old[i]) {
                String x = u != Upgrade.DRILL ? "×" + java.math.BigDecimal.valueOf(Math.round(ClientState.milestone() * 100) / 100.0).stripTrailingZeros().toPlainString() + "!" : "×2!";
                Banners.show(Component.literal(x), Component.translatable("drillionaire.banner.x2",
                        Component.translatable("drillionaire.upgrade." + u.id), msg.levels()[i] / 25 * 25), 0xFF5555, 3f, 40);
                play(SoundEvents.PLAYER_LEVELUP, 1.5f, 0.7f);
            }
        }
    }

    @Override
    public void onSkills(SkillSyncPacket msg) {
        ClientState.skills.set(msg.skills());
        ClientState.sp = msg.sp();
        ClientState.spBought = msg.spBought();
        ClientState.achievements = msg.achievements();
        ClientState.relics = msg.relics();
        ClientState.rp = msg.rp();
        ClientState.respecUsed = msg.respecUsed();
    }

    @Override
    public void onFx(FxPacket msg) {
        Fx.on(msg);
    }

    @Override
    public void onToolFx(com.dragon.drill.network.ToolFxPacket msg) {
        ToolFx.on(msg);
    }

    @Override
    public void onPets(com.dragon.drill.network.PetSyncPacket msg) {
        ClientState.pets = msg;
    }

    @Override
    public void onPetVisuals(com.dragon.drill.network.PetVisualsPacket msg) {
        ClientState.petVisuals = msg.pets();
    }

    @Override
    public void openPets() {
        Minecraft.getInstance().setScreen(new PetScreen());
    }

    @Override
    public void onEffects(EffectBatchPacket msg) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int me = mc.player.getId();
        boolean broke = false, crit = false, sup = false, gold = false, damage = false, weak = false, triple = false;
        int mineBreaks = 0;
        double sx = 0, sy = 0, sz = 0;
        for (EffectBatchPacket.Effect e : msg.effects()) {
            boolean mine = e.owner() == me;
            Pops.add(e, mine);
            if (!mine) continue;
            BlockPos p = BlockPos.of(e.pos());
            switch (e.kind()) {
                case EffectBatchPacket.DAMAGE -> damage = true;
                case EffectBatchPacket.CRIT -> crit = true;
                case EffectBatchPacket.SUPER -> sup = true;
                case EffectBatchPacket.GOLD -> gold = true;
                case EffectBatchPacket.WEAK -> weak = true;
                case EffectBatchPacket.TRIPLE -> triple = true;
                case EffectBatchPacket.DRILL -> {
                    if (ClientState.has(Skill.A09)) Fx.beam(p);
                }
                default -> broke = true;
            }
            if (e.kind() != EffectBatchPacket.DRILL && e.kind() != EffectBatchPacket.DAMAGE) {
                mineBreaks++;
                sx += p.getX();
                sy += p.getY();
                sz += p.getZ();
            }
        }
        if (broke || crit || sup) play(SoundEvents.ITEM_PICKUP, 0.9f + mc.player.getRandom().nextFloat() * 0.7f, 0.3f);
        else if (damage) play(SoundEvents.STONE_HIT, 1f, 0.4f);
        if (crit) play(SoundEvents.PLAYER_ATTACK_CRIT, 1.1f, 0.6f);
        if (sup) {
            play(SoundEvents.PLAYER_ATTACK_CRIT, 0.8f, 0.8f);
            play(SoundEvents.ANVIL_LAND, 1.7f, 0.25f);
        }
        if (gold) play(SoundEvents.EXPERIENCE_ORB_PICKUP, 1.2f + mc.player.getRandom().nextFloat() * 0.3f, 0.5f);
        if (weak) {
            play(SoundEvents.NOTE_BLOCK_PLING.value(), 2f, 0.9f);
            play(SoundEvents.AMETHYST_CLUSTER_BREAK, 1.5f, 0.8f);
            ClientState.weakPos = null;
        }
        if (triple) {
            for (int i = 0; i < 3; i++) later(i * 2, () -> play(SoundEvents.PLAYER_ATTACK_SWEEP, 1.4f, 0.6f));
        }
        if (mineBreaks > 0 && ClientState.has(com.dragon.drill.game.skill.Relic.X02) && mc.level != null) {   // X02: light trail
            for (int i = 0; i < Math.min(12, mineBreaks); i++) {
                mc.level.addParticle(ParticleTypes.ENCHANTED_HIT, sx / mineBreaks + 0.5 + mc.player.getRandom().nextGaussian() * 0.6,
                        sy / mineBreaks + 1.2, sz / mineBreaks + 0.5 + mc.player.getRandom().nextGaussian() * 0.6, 0, 0.2, 0);
            }
        }
        // the pick's tier: heavier hits and its own sparks
        int tier = Balance.pickTier(ClientState.level(Upgrade.POWER), ClientState.prestiges());
        if (mineBreaks > 0 && tier >= 3) {
            play(SoundEvents.PLAYER_ATTACK_STRONG, tier >= 5 ? 0.5f : 0.7f, 0.25f);
            if (tier >= 5) play(SoundEvents.AMETHYST_CLUSTER_HIT, 0.6f, 0.4f);
            if (mc.level != null && ClientConfig.effectIntensity > 0) {
                var particle = tier == 3 ? ParticleTypes.END_ROD : tier == 4 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.REVERSE_PORTAL;
                for (int i = 0; i < 4; i++) {
                    mc.level.addParticle(particle, sx / mineBreaks + 0.5 + mc.player.getRandom().nextGaussian() * 0.4, sy / mineBreaks + 1.1,
                            sz / mineBreaks + 0.5 + mc.player.getRandom().nextGaussian() * 0.4, 0, 0.08, 0);
                }
            }
        }
        if (mineBreaks >= 9 && ClientState.has(Skill.D09)) {
            Fx.ring(sx / mineBreaks + 0.5, sy / mineBreaks + 1.1, sz / mineBreaks + 0.5, Math.sqrt(mineBreaks) * 0.6);
        }

        // combo: a note every 5 hits, a semitone higher each time; a bell each octave
        int combo = msg.combo();
        if (combo != ClientState.combo) {
            if (combo > ClientState.combo && combo >= 5 && combo / 5 > ClientState.combo / 5) {
                int step = (combo / 5) % 24;
                if (step % 12 == 0) play(SoundEvents.NOTE_BLOCK_BELL.value(), 1f, 0.7f);
                else play(SoundEvents.NOTE_BLOCK_PLING.value(), (float) (0.5 * Math.pow(2, step / 12.0)), 0.5f);
            }
            if (ClientState.has(Skill.M09) && combo / 50 > ClientState.combo / 50 && combo > ClientState.combo) {
                play(SoundEvents.PLAYER_ATTACK_SWEEP, 0.7f, 1f);
                play(SoundEvents.NOTE_BLOCK_BELL.value(), 2f, 1f);
                if (mc.level != null) {
                    for (int i = 0; i < 12; i++) {
                        mc.level.addParticle(ParticleTypes.SWEEP_ATTACK, mc.player.getX() + (i % 4 - 1.5), mc.player.getY() + 1,
                                mc.player.getZ() + (i / 4 - 1), 0, 0, 0);
                    }
                }
            }
            ClientState.combo = combo;
            ClientState.comboTick = ticks;
        }
    }

    @Override
    public void onBanner(BannerPacket b) {
        String amount = b.amount().format();
        switch (b.type()) {
            case BannerPacket.DIAMOND -> {
                Banners.show(Component.translatable("drillionaire.banner.diamond", b.name()), Component.literal("+" + amount + " G"),
                        0x55FFFF, 2.6f, 70);
                play(SoundEvents.PLAYER_LEVELUP, 1.2f, 1f);
                play(SoundEvents.AMETHYST_CLUSTER_BREAK, 1f, 1f);
                Banners.flash(0x55FFFF, 12);
            }
            case BannerPacket.VOID -> hitStop(() -> {
                Banners.show(Component.translatable("drillionaire.banner.void", b.name()), Component.literal("+" + amount + " G"),
                        -1, 3.4f, 120);
                play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1f, 1f);
                play(SoundEvents.FIREWORK_ROCKET_LARGE_BLAST, 1f, 1f);
                play(SoundEvents.FIREWORK_ROCKET_TWINKLE, 1f, 1f);
                play(SoundEvents.GENERIC_EXPLODE, 0.6f, 0.8f);
                Banners.flash(0xFFFFFF, 25);
            });
            case BannerPacket.SHARE -> {
                Banners.show(Component.translatable("drillionaire.banner.share", "+" + amount),
                        Component.translatable("drillionaire.banner.share_from", b.name()), 0x80FF80, 1.5f, 45);
                play(SoundEvents.EXPERIENCE_ORB_PICKUP, 0.8f, 0.6f);
            }
            case BannerPacket.FEVER -> {
                Banners.show(Component.translatable("drillionaire.banner.fever"), Component.translatable("drillionaire.banner.fever_sub",
                        ClientState.hud == null ? 10 : (int) ClientState.hud.feverMult(), b.arg() / 20), -1, 3.2f, 60);
                play(SoundEvents.BEACON_ACTIVATE, 1.2f, 1f);
                play(SoundEvents.PLAYER_LEVELUP, 0.8f, 0.8f);
                Banners.flash(0xFF8000, 15);
            }
            case BannerPacket.ENCORE -> {
                Banners.show(Component.translatable("drillionaire.banner.encore"), null, 0xFF8C1A, 2.4f, 50);
                play(SoundEvents.NOTE_BLOCK_BELL.value(), 1.5f, 1f);
            }
            case BannerPacket.VOTE -> {
                Banners.show(Component.translatable("drillionaire.banner.vote"), Component.translatable("drillionaire.banner.vote_sub",
                        b.name(), b.arg()), 0xFFAA00, 2.2f, 100);
                play(SoundEvents.BELL_BLOCK, 1f, 1f);
            }
            case BannerPacket.VOTE_FAILED -> {
                Banners.show(Component.translatable("drillionaire.banner.vote_failed"), null, 0xA0A0A0, 2f, 50);
                play(SoundEvents.VILLAGER_NO, 1f, 0.7f);
            }
            case BannerPacket.COLLAPSE -> {
                Banners.show(Component.translatable("drillionaire.banner.collapse_soon"), Component.translatable("drillionaire.banner.collapse_sub",
                        b.arg()), 0xFF3030, 3f, 80);
                play(SoundEvents.WITHER_SPAWN, 0.8f, 0.6f);
            }
            case BannerPacket.COLLAPSE_NOW -> hitStop(() -> {
                Banners.show(Component.translatable("drillionaire.banner.collapse"), Component.translatable("drillionaire.banner.collapse_sub",
                        b.arg()).append(Component.translatable("drillionaire.banner.collapse_rp", amount)), 0xFF3030, 4f, 100);
                play(SoundEvents.GENERIC_EXPLODE, 0.5f, 1f);
                play(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.8f, 0.8f);
                play(SoundEvents.WITHER_DEATH, 0.6f, 0.5f);
                Banners.flash(0xFFFFFF, 40);
            });
            case BannerPacket.PRESTIGE_READY -> {
                Banners.show(Component.translatable("drillionaire.banner.ready"), Component.translatable("drillionaire.banner.ready_sub",
                        b.arg()), 0xFFD23F, 2.6f, 90);
                play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 0.8f);
            }
            case BannerPacket.OFFLINE -> {
                long s = b.arg();
                Banners.show(Component.translatable("drillionaire.banner.offline"), Component.translatable("drillionaire.banner.offline_sub",
                        "+" + amount, s / 3600, s / 60 % 60), 0x80FF80, 2.4f, 100);
                play(SoundEvents.PLAYER_LEVELUP, 1f, 0.8f);
            }
            case BannerPacket.LOOP -> {
                Banners.show(Component.translatable("drillionaire.banner.loop"), Component.translatable("drillionaire.banner.loop_sub",
                        b.arg()), 0xC080FF, 2.6f, 70);
                play(SoundEvents.END_PORTAL_SPAWN, 1.4f, 0.5f);
                Banners.flash(0x8000FF, 20);
            }
            case BannerPacket.RANGE_UNLOCK -> {
                Banners.show(Component.translatable("drillionaire.banner.range"), Component.translatable("drillionaire.banner.range_sub",
                        b.arg()), 0x55FFFF, 2.4f, 70);
                play(SoundEvents.ENCHANTMENT_TABLE_USE, 1f, 1f);
            }
            case BannerPacket.LAYER_BREAK -> {
                long layer = b.arg() / 1000, pct = b.arg() % 1000;
                Component sub = b.name().isEmpty() ? null : Component.translatable("drillionaire.banner.layer_mvp", b.name(), pct);
                Banners.show(Component.translatable("drillionaire.banner.layer", layer, "+" + amount), sub, 0xFFFFFF, 1.6f, 40);
                if (ClientState.has(Skill.E09)) {
                    Fx.goldenRain();
                    play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2f, 1f);
                }
            }
            case BannerPacket.EXPAND -> Banners.show(Component.translatable("drillionaire.banner.expand"),
                    Component.translatable("drillionaire.banner.expand_sub", b.arg(), b.arg()), -1, 3.2f, 90);
            case BannerPacket.ANCHOR -> Banners.show(Component.translatable("drillionaire.banner.anchor", b.arg() / 100, b.arg() % 100),
                    Component.literal(b.name()), 0x40E0D0, 1.6f, 35);
            case BannerPacket.SYNC -> {
                Banners.show(Component.translatable("drillionaire.banner.sync"), Component.translatable("drillionaire.banner.sync_sub"),
                        -1, 3f, 70);
                play(SoundEvents.TOTEM_USE, 1.2f, 0.7f);
                Banners.flash(0x40E0D0, 15);
            }
            case BannerPacket.CORE -> hitStop(() -> {
                Banners.show(Component.translatable("drillionaire.banner.core"), Component.translatable("drillionaire.banner.core_sub",
                        "+" + amount, b.arg()), 0x7FDBFF, 3f, 80);
                play(SoundEvents.GENERIC_EXPLODE, 0.7f, 1f);
                play(SoundEvents.PLAYER_LEVELUP, 1f, 1f);
                Banners.flash(0x7FDBFF, 20);
            });
            case BannerPacket.ACHIEVEMENT -> {
                Achievement a = Achievement.values()[(int) Math.min(Achievement.values().length - 1, b.arg())];
                Banners.show(Component.translatable("drillionaire.banner.achievement", ClientState.ja() ? a.nameJa : a.nameEn),
                        Component.translatable("drillionaire.banner.achievement_sub"), 0xFFD23F, 2f, 60);
                play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 1.4f, 0.6f);
            }
            case BannerPacket.EVENT -> {
                int e = (int) b.arg();
                Banners.show(Component.translatable("drillionaire.event." + e), Component.translatable("drillionaire.event." + e + ".sub"),
                        e == 1 ? 0xFFD23F : e == 2 ? 0xFF5020 : 0xB060FF, 2.6f, 70);
                play(e == 2 ? SoundEvents.BLAZE_SHOOT : e == 3 ? SoundEvents.AMBIENT_CAVE.value() : SoundEvents.PLAYER_LEVELUP, 0.8f, 1f);
            }
            case BannerPacket.MINI_FEVER -> {
                Banners.show(Component.translatable("drillionaire.banner.mini_fever"), Component.literal(b.name()), -1, 2f, 40);
                play(SoundEvents.BEACON_ACTIVATE, 1.6f, 0.7f);
            }
            case BannerPacket.TRUE_CORE -> hitStop(() -> {
                Banners.show(Component.translatable("drillionaire.banner.true_core"), Component.translatable("drillionaire.banner.true_core_sub",
                        b.arg()), -1, 4f, 120);
                play(SoundEvents.ENDER_DRAGON_DEATH, 1.2f, 0.6f);
                play(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, 0.8f, 1f);
                Banners.flash(0xFFFFFF, 40);
            });
            case BannerPacket.RELIC -> {
                com.dragon.drill.game.skill.Relic r = com.dragon.drill.game.skill.Relic.byId((int) b.arg());
                if (r != null) {
                    Banners.show(t("遺物の力: " + r.nameJa, "Relic: " + r.nameEn), null, r.branch.color, 2f, 45);
                    play(SoundEvents.END_PORTAL_FRAME_FILL, 0.8f, 1f);
                }
            }
            case BannerPacket.TOOL_RESULT -> {
                com.dragon.drill.game.Tool tool = com.dragon.drill.game.Tool.byId((int) (b.arg() % 100));
                if (tool != null) {
                    Banners.show(Component.literal("+" + b.amount().format() + " G").withStyle(s -> s.withColor(0xFFD23F)),
                            Component.translatable("drillionaire.banner.tool_result", Component.translatable("drillionaire.tool." + tool.id + ".skill"),
                                    b.arg() / 100), 0xFF7AD9, 2.2f, 45);
                    play(SoundEvents.PLAYER_LEVELUP, 1.4f, 0.6f);
                }
            }
            case BannerPacket.PET_EGG -> {
                String[] ja = {"浅層の卵", "深層の卵", "虚空の卵"}, en = {"Shallow Egg", "Deep Egg", "Void Egg"};
                int k = (int) Math.max(0, Math.min(2, b.arg()));
                Banners.show(t("卵を見つけた！", "Found an egg!"), t(ja[k] + "（ペット画面で温める）", en[k] + " (warm it in the pet screen)"),
                        new int[]{0xE8E0C8, 0x8FB8FF, 0xC060FF}[k], 1.6f, 35);
                play(SoundEvents.CHICKEN_EGG, 0.8f, 1f);
            }
            case BannerPacket.PET_HATCH -> hatchShow(b.arg(), null);
            case BannerPacket.PET_HATCH_OTHER -> hatchShow(b.arg(), b.name());
            case BannerPacket.PET_EVOLVE -> {
                com.dragon.drill.game.pet.PetSpecies sp = com.dragon.drill.game.pet.PetSpecies.byId((int) (b.arg() / 10));
                int stage = (int) (b.arg() % 10);
                if (sp != null) {
                    hitStop(() -> {
                        Banners.flash(0xFFFFFF, 14);
                        Banners.show(t("進化！", "Evolved!"), t(sp.stageJa[stage], sp.stageEn[stage]), 0x9AE66E, 2.6f, 50);
                        play(SoundEvents.PLAYER_LEVELUP, 0.7f, 1f);
                        play(SoundEvents.AMETHYST_BLOCK_RESONATE, 1f, 1f);
                    });
                }
            }
            case BannerPacket.PET_NODE -> {
                com.dragon.drill.game.pet.PetNode n = com.dragon.drill.game.pet.PetNode.byId((int) b.arg());
                if (n != null) {
                    Banners.show(t("習得: " + n.nameJa, "Learned: " + n.nameEn), null, 0xFF7A9C, 1.8f, 35);
                    play(SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, 0.8f);
                }
            }
            case BannerPacket.TOOL_NODE -> {
                int idx = (int) b.arg();
                com.dragon.drill.game.Tool tool = com.dragon.drill.game.Tool.byId(idx / com.dragon.drill.game.ToolTree.NODES);
                if (tool != null) {
                    var node = com.dragon.drill.game.ToolTree.node(tool, idx % com.dragon.drill.game.ToolTree.NODES);
                    Banners.show(t("習得: " + node.nameJa(), "Learned: " + node.nameEn()), null, 0xFF7AD9, 1.8f, 35);
                    play(node.n() == com.dragon.drill.game.ToolTree.AWAKEN ? SoundEvents.END_PORTAL_FRAME_FILL : SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, 0.8f);
                }
            }
            case BannerPacket.TOOL_COMBO -> {
                Banners.show(t("連携！", "Combo!"), Component.literal(b.name()), 0xFF7AD9, 2.6f, 40);
                play(SoundEvents.TOTEM_USE, 1.5f, 0.6f);
            }
            case BannerPacket.SKILL -> {
                Skill s = Skill.byId((int) b.arg());
                if (s != null) {
                    Banners.show(t("習得: " + s.nameJa, "Learned: " + s.nameEn), null, s.branch.color, 1.8f, 35);
                    play(s.keystone() || s.ultimate() ? SoundEvents.END_PORTAL_FRAME_FILL : SoundEvents.ENCHANTMENT_TABLE_USE, 1.2f, 0.8f);
                }
            }
            default -> {}
        }
    }

    private static final int[] STAR_COLOR = {0xE0E0E0, 0x80FF80, 0x60B0FF, 0xC070FF, 0xFFD23F};

    /** The egg cracks three times, then the reveal: stars by colour, the shiny sparkle (owner null: yours). */
    private static void hatchShow(long arg, String owner) {
        com.dragon.drill.game.pet.PetSpecies sp = com.dragon.drill.game.pet.PetSpecies.byId((int) (arg / 100));
        int stars = (int) (arg / 10 % 10);
        boolean shiny = arg % 10 == 1;
        if (sp == null || stars < 1 || stars > 5) return;
        String starText = "★".repeat(stars) + "☆".repeat(5 - stars);
        Component name = t((shiny ? "✦色違い✦ " : "") + sp.nameJa, (shiny ? "✦Shiny✦ " : "") + sp.nameEn);
        if (owner != null) {   // someone else's big hatch: a short banner
            Banners.show(Component.literal(starText).withStyle(s -> s.withColor(STAR_COLOR[stars - 1])),
                    Component.literal(owner + ": ").append(name), STAR_COLOR[stars - 1], 1.6f, 40);
            play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.6f, 0.6f);
            return;
        }
        for (int i = 0; i < 3; i++) {
            int k = i;
            later(i * 8, () -> {
                Banners.show(t("……ピキッ", "...crack"), null, 0xE8E0C8, 1.2f + 0.3f * k, 10);
                play(SoundEvents.TURTLE_EGG_CRACK, 0.9f + 0.15f * k, 1f);
            });
        }
        later(26, () -> {
            Runnable reveal = () -> {
                if (stars >= 4 || shiny) Banners.flash(shiny ? 0xFFC0FF : STAR_COLOR[stars - 1], 16);
                Banners.show(Component.literal(starText).withStyle(s -> s.withColor(STAR_COLOR[stars - 1])), name, STAR_COLOR[stars - 1],
                        2.4f + 0.2f * stars, 60);
                play(SoundEvents.TURTLE_EGG_HATCH, 1f, 1f);
                if (stars >= 3) play(SoundEvents.PLAYER_LEVELUP, 0.8f + 0.1f * stars, 0.8f);
                if (stars >= 5 || shiny) play(SoundEvents.TOTEM_USE, 1.2f, 0.7f);
                Minecraft mc = Minecraft.getInstance();
                if (mc.level != null && mc.player != null) {
                    var particle = shiny ? net.minecraft.core.particles.ParticleTypes.WAX_ON
                            : stars >= 4 ? net.minecraft.core.particles.ParticleTypes.END_ROD : net.minecraft.core.particles.ParticleTypes.POOF;
                    for (int i = 0; i < 30 + stars * 15; i++) {
                        double a = i * 0.7, r = 0.5 + (i % 10) * 0.15;
                        mc.level.addParticle(particle, mc.player.getX() + Math.cos(a) * r, mc.player.getY() + 1 + (i % 7) * 0.15,
                                mc.player.getZ() + Math.sin(a) * r, Math.cos(a) * 0.05, 0.08, Math.sin(a) * 0.05);
                    }
                }
            };
            if (stars >= 4 || shiny) hitStop(reveal);
            else reveal.run();
        });
    }

    @Override
    public void openUpgradeScreen() {
        Minecraft.getInstance().setScreen(new UpgradeScreen());
    }

    @Override
    public void openSkillTree() {
        Minecraft.getInstance().setScreen(new SkillTreeScreen());
    }
}
