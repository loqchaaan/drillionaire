package com.dragon.drill.client;

import com.dragon.drill.game.Tool;
import com.dragon.drill.network.ToolFxPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** The tool skills' animations (particles and sounds, played over a few ticks like the server's steps). Client only. */
final class ToolFx {
    private record Anim(ToolFxPacket p, int start) {}

    private static final List<Anim> ANIMS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();
    /** The fishing float. */
    private static float rodX, rodY, rodZ;

    private ToolFx() {}

    static void clear() {
        ANIMS.clear();
        ClientState.rodBiteTick = -1;
    }

    private static int amount(int base) {
        return switch (ClientConfig.effectIntensity) {
            case 0 -> Math.max(1, base / 6);
            case 1 -> Math.max(1, base / 2);
            case 3 -> base * 2;
            default -> base;
        };
    }

    static void on(ToolFxPacket p) {
        Tool t = p.tool() < 0 ? null : Tool.byId(p.tool());
        if (p.tool() < 0) {   // the catch
            ClientState.rodBiteTick = -1;
            ClientLevel level = Minecraft.getInstance().level;
            if (level != null) {
                burst(level, p.arg() == 2 ? ParticleTypes.TOTEM_OF_UNDYING : ParticleTypes.HAPPY_VILLAGER, rodX, rodY + 0.5, rodZ, amount(60), 1.5, 0.8);
            }
            DrillClient.play(SoundEvents.FISHING_BOBBER_RETRIEVE, 1f, 1f);
            if (p.arg() == 2) DrillClient.play(SoundEvents.PLAYER_LEVELUP, 1.6f, 0.8f);
            return;
        }
        if (t == null) return;
        switch (t) {
            case SHOVEL -> DrillClient.play(SoundEvents.ROOTED_DIRT_BREAK, 0.6f, 1f);
            case AXE -> {
                DrillClient.play(SoundEvents.ANVIL_LAND, 0.5f, 0.7f);
                DrillClient.play(SoundEvents.DEEPSLATE_BREAK, 0.5f, 1f);
            }
            case TNT -> {
                if (p.arg() > 0) DrillClient.play(SoundEvents.TNT_PRIMED, 1f, 0.8f);
                else {
                    DrillClient.play(SoundEvents.GENERIC_EXPLODE, p.arg() == -2 ? 0.6f : 0.9f, 1f);
                    Banners.flash(0xFFB040, p.arg() == -2 ? 10 : 5);
                }
            }
            case HAMMER -> {
                DrillClient.play(SoundEvents.ANVIL_LAND, 0.6f, 1f);
                DrillClient.play(SoundEvents.GENERIC_EXPLODE, 0.7f, 0.5f + p.arg() / 200f);
            }
            case BOW -> DrillClient.play(SoundEvents.CROSSBOW_SHOOT, 0.8f, 1f);
            case TRIDENT -> DrillClient.play(SoundEvents.TRIDENT_THUNDER, 1f, 0.8f);
            case ROD -> {
                rodX = p.x();
                rodY = p.y();
                rodZ = p.z();
                ClientState.rodBiteTick = DrillClient.ticks + p.arg();
                ClientState.rodWindow = (int) p.seed();
                DrillClient.play(SoundEvents.FISHING_BOBBER_THROW, 1f, 0.8f);
            }
            case SWORD -> {
                DrillClient.play(SoundEvents.BEACON_ACTIVATE, 1.6f, 1f);
                DrillClient.play(SoundEvents.WARDEN_SONIC_CHARGE, 1.2f, 0.6f);
            }
        }
        ANIMS.add(new Anim(p, DrillClient.ticks));
    }

    static void tick() {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null) return;
        // the fishing float: bubbles while waiting, a splash at the bite
        if (ClientState.rodBiteTick >= 0) {
            int left = ClientState.rodBiteTick - DrillClient.ticks;
            if (left > 0 && DrillClient.ticks % 4 == 0) level.addParticle(ParticleTypes.FISHING, rodX, rodY + 0.1, rodZ, 0, 0.05, 0);
            if (left == 0) {
                burst(level, ParticleTypes.SPLASH, rodX, rodY + 0.2, rodZ, amount(30), 1, 0.4);
                DrillClient.play(SoundEvents.FISHING_BOBBER_SPLASH, 1f, 1f);
                DrillClient.play(SoundEvents.NOTE_BLOCK_BELL.value(), 2f, 0.8f);
            }
            if (left < -60) ClientState.rodBiteTick = -1;
        }
        for (Iterator<Anim> it = ANIMS.iterator(); it.hasNext(); ) {
            Anim a = it.next();
            int age = DrillClient.ticks - a.start;
            if (!step(level, a.p, age)) it.remove();
        }
    }

    /** One tick of an animation; false when it is over. */
    private static boolean step(ClientLevel level, ToolFxPacket p, int age) {
        Tool t = Tool.byId(p.tool());
        double yaw = Math.toRadians(p.yaw());
        double fx = -Math.sin(yaw), fz = Math.cos(yaw);
        double x = p.x(), y = p.y(), z = p.z();
        switch (t) {
            case SHOVEL -> {   // a dirt wave rolling out
                boolean back = p.arg() < 0;   // the awakened wave rolling back
                double r = back ? p.size() - age * 2 : age * 2, half = Math.toRadians(Math.abs(p.arg()));
                if (age * 2 > p.size()) return false;
                ParticleOptions dirt = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.ROOTED_DIRT.defaultBlockState());
                int n = amount(24 + age * 6);
                for (int i = 0; i < n; i++) {
                    double a = Math.atan2(fz, fx) + (RND.nextDouble() * 2 - 1) * half;
                    level.addParticle(dirt, x + Math.cos(a) * r, y + 0.2, z + Math.sin(a) * r, Math.cos(a) * 0.3, 0.4, Math.sin(a) * 0.3);
                }
                if (age % 2 == 0) DrillClient.play(SoundEvents.GRAVEL_BREAK, 0.7f + age * 0.05f, 0.5f);
            }
            case AXE -> {   // the fault running forward
                double d0 = age * 4;
                if (d0 > p.size() + 2) return false;
                for (double d = d0; d < d0 + 4; d += 0.5) {
                    double px = x + fx * d, pz = z + fz * d;
                    level.addParticle(ParticleTypes.CRIT, px, y + 0.1, pz, 0, 0.3, 0);
                    if (RND.nextInt(3) == 0) {
                        level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.DEEPSLATE.defaultBlockState()), px, y + 0.2, pz,
                                (RND.nextDouble() - 0.5) * 0.4, 0.5, (RND.nextDouble() - 0.5) * 0.4);
                    }
                }
                level.addParticle(ParticleTypes.SWEEP_ATTACK, x + fx * d0, y + 0.5, z + fz * d0, 0, 0, 0);
                if (age % 2 == 0) DrillClient.play(SoundEvents.DEEPSLATE_BREAK, 0.6f, 0.6f);
            }
            case TNT -> {
                if (p.arg() > 0) {   // fuse: sparks and a warning ring
                    if (age > p.arg()) return false;
                    level.addParticle(ParticleTypes.SMOKE, x, y + 0.5, z, 0, 0.1, 0);
                    level.addParticle(ParticleTypes.FLAME, x, y + 0.8, z, 0, 0.05, 0);
                    if (age % 4 == 0) ring(level, ParticleTypes.FLAME, x, y + 0.1, z, p.size(), 40);
                } else {   // the blast
                    if (age > 6) return false;
                    if (age == 0) {
                        level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y + 1, z, 0, 0, 0);
                        burst(level, ParticleTypes.LAVA, x, y, z, amount(30), p.size(), 0.8);
                    }
                    ring(level, ParticleTypes.CLOUD, x, y + 0.3, z, p.size() * (age + 1) / 7.0, 48);
                }
            }
            case HAMMER -> {   // three shockwave rings
                double r = age * 2;
                if (r > p.size() + 6) return false;
                for (int k = 0; k < 3; k++) {
                    double rr = r - k * 3;
                    if (rr > 0 && rr <= p.size()) ring(level, k == 0 ? ParticleTypes.SWEEP_ATTACK : ParticleTypes.CLOUD, x, y + 0.2, z, rr, 24 + (int) rr * 6);
                }
                if (age == 0) level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y + 0.5, z, 0, 0, 0);
            }
            case BOW -> {   // the same random arrows as the server (same seed)
                int n = p.arg() % 10000;
                boolean fast = p.arg() >= 10000;
                if (age > (fast ? 10 + n / 2 : 20 + n) + 2) return false;
                if (age < 6) {
                    var me = Minecraft.getInstance().player;
                    if (me != null) level.addParticle(ParticleTypes.CRIT, me.getX(), me.getY() + 1.5 + age, me.getZ(), 0, 1.2, 0);
                }
                RandomSource r = RandomSource.create(p.seed());
                for (int i = 0; i < n; i++) {
                    double a = r.nextDouble() * Math.PI * 2, dist = Math.sqrt(r.nextDouble()) * p.size();
                    double ax = Math.floor(x + Math.cos(a) * dist) + 0.5, az = Math.floor(z + Math.sin(a) * dist) + 0.5;
                    int land = fast ? 10 + i / 2 : 20 + i;
                    if (age >= land - 5 && age < land) {   // falling streak
                        double h = (land - age) * 3;
                        level.addParticle(ParticleTypes.CRIT, ax, y + h, az, 0, -1.5, 0);
                        level.addParticle(ParticleTypes.END_ROD, ax, y + h + 1, az, 0, -1.5, 0);
                    } else if (age == land) {
                        burst(level, ParticleTypes.CRIT, ax, y, az, amount(8), 1, 0.4);
                        if (i % 3 == 0) DrillClient.play(SoundEvents.ARROW_HIT, 0.8f + RND.nextFloat() * 0.4f, 0.4f);
                    }
                }
            }
            case TRIDENT -> {   // sparks under the bolts (the bolts themselves are real lightning)
                if (age > 6 + p.arg() * 4 + 4) return false;
                ParticleOptions spark = p.seed() == 1 ? ParticleTypes.WAX_ON : ParticleTypes.ELECTRIC_SPARK;
                burst(level, spark, x, y + 0.5, z, amount(6), 6, 0.6);
            }
            case ROD -> {
                return false;
            }
            case SWORD -> {   // light gathers for 10 ticks, then the blade of light sweeps out
                if (age < 10) {
                    for (int i = 0; i < amount(6); i++) level.addParticle(ParticleTypes.END_ROD, x, y + RND.nextDouble() * 12, z, 0, 0.3, 0);
                    return true;
                }
                if (age == 10) {
                    Banners.flash(0xFFFFFF, 18);
                    DrillClient.play(SoundEvents.WARDEN_SONIC_BOOM, 0.8f, 1f);
                    DrillClient.play(SoundEvents.LIGHTNING_BOLT_THUNDER, 1.4f, 0.8f);
                }
                int k = age - 10;
                if (k * 8 > p.size() + 8) return false;
                double width = p.arg() >= 10 ? 11 : 7;
                beam(level, x, y, z, fx, fz, k, width);
                if (p.arg() % 10 == 2 && k >= 4) beam(level, x, y, z, -fz, fx, k - 4, width);
            }
        }
        return true;
    }

    private static void beam(ClientLevel level, double x, double y, double z, double fx, double fz, int k, double width) {
        for (int sign = -1; sign <= 1; sign += 2) {
            for (double a = k * 8; a < k * 8 + 8; a += 1) {
                double px = x + fx * a * sign, pz = z + fz * a * sign;
                for (int j = 0; j < amount(3); j++) {
                    double side = (RND.nextDouble() - 0.5) * width;
                    level.addParticle(ParticleTypes.END_ROD, px - fz * side, y + RND.nextDouble() * 8, pz + fx * side, 0, 0.05, 0);
                }
                level.addParticle(ParticleTypes.FLASH, px, y + 1, pz, 0, 0, 0);
            }
        }
    }

    private static void ring(ClientLevel level, ParticleOptions p, double x, double y, double z, double r, int n) {
        int m = amount(n);
        for (int i = 0; i < m; i++) {
            double a = i * Math.PI * 2 / m;
            level.addParticle(p, x + Math.cos(a) * r, y, z + Math.sin(a) * r, Math.cos(a) * 0.05, 0.05, Math.sin(a) * 0.05);
        }
    }

    private static void burst(ClientLevel level, ParticleOptions p, double x, double y, double z, int n, double spread, double up) {
        for (int i = 0; i < n; i++) {
            level.addParticle(p, x + (RND.nextDouble() - 0.5) * spread, y + RND.nextDouble() * 0.5, z + (RND.nextDouble() - 0.5) * spread,
                    (RND.nextDouble() - 0.5) * 0.3, RND.nextDouble() * up, (RND.nextDouble() - 0.5) * 0.3);
        }
    }
}
