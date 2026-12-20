package com.dragon.drill.client;

import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.network.FxPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Particles and markers in the world: layer breaks, the widening, anchors, cores, prism pillars, weak points. */
public final class Fx {
    /** kind: 0 prism (end rods), 1 neon (glow), 2 ping (fireworks), 3 meteor warning (flame ring). */
    private record Pillar(BlockPos pos, int until, int kind, int radius) {}

    private static final List<Pillar> PILLARS = new ArrayList<>();
    private static final RandomSource RND = RandomSource.create();

    private Fx() {}

    public static void clear() {
        PILLARS.clear();
    }

    private static int amount(int base) {
        return switch (ClientConfig.effectIntensity) {
            case 0 -> base / 6;
            case 1 -> base / 2;
            case 3 -> base * 2;
            default -> base;
        };
    }

    private static void burst(ClientLevel level, ParticleOptions p, double x, double y, double z, int n, double spread, double up) {
        for (int i = 0; i < n; i++) {
            level.addParticle(p, x + (RND.nextDouble() - 0.5) * spread, y + RND.nextDouble() * 0.5, z + (RND.nextDouble() - 0.5) * spread,
                    (RND.nextDouble() - 0.5) * 0.3, RND.nextDouble() * up, (RND.nextDouble() - 0.5) * 0.3);
        }
    }

    public static void on(FxPacket f) {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        BlockPos p = f.pos();
        double x = p.getX() + 0.5, y = p.getY() + 1, z = p.getZ() + 0.5;
        switch (f.type()) {
            case FxPacket.LAYER_BREAK -> {
                int n = amount(120);
                for (int i = 0; i < n; i++) {
                    double a = RND.nextDouble() * Math.PI * 2, r = RND.nextDouble() * f.radius();
                    level.addParticle(i % 3 == 0 ? ParticleTypes.CRIT : ParticleTypes.POOF, x + Math.cos(a) * r, y, z + Math.sin(a) * r,
                            Math.cos(a) * 0.2, 0.25 + RND.nextDouble() * 0.3, Math.sin(a) * 0.2);
                }
                DrillClient.play(SoundEvents.GENERIC_EXPLODE, 1.6f, 0.35f);
                DrillClient.play(SoundEvents.DEEPSLATE_BREAK, 0.6f, 1f);
            }
            case FxPacket.EXPAND -> {
                int r = f.radius();
                for (int[] c : new int[][]{{0, -r / 2}, {0, r / 2}, {-r / 2, 0}, {r / 2, 0}}) {
                    level.addParticle(ParticleTypes.EXPLOSION_EMITTER, c[0], y + 1, c[1], 0, 0, 0);
                }
                burst(level, ParticleTypes.CLOUD, 0, y, 0, amount(200), r, 0.6);
                DrillClient.play(SoundEvents.DRAGON_FIREBALL_EXPLODE, 0.6f, 1f);
                DrillClient.play(SoundEvents.GENERIC_EXPLODE, 0.5f, 1f);
                Banners.flash(0xFFFFFF, 30);
            }
            case FxPacket.ANCHOR -> {
                level.addParticle(ParticleTypes.SONIC_BOOM, x, y + 1, z, 0, 0, 0);
                burst(level, ParticleTypes.END_ROD, x, y, z, amount(40), 2, 0.5);
                DrillClient.play(SoundEvents.WARDEN_SONIC_BOOM, 1.4f, 0.4f);
            }
            case FxPacket.CORE -> {
                level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y + 1, z, 0, 0, 0);
                burst(level, ParticleTypes.FIREWORK, x, y + 1, z, amount(150), 4, 0.8);
            }
            case FxPacket.PRISM -> PILLARS.add(new Pillar(p, DrillClient.ticks + f.ticks(), 0, 0));
            case FxPacket.NEON -> PILLARS.add(new Pillar(p, DrillClient.ticks + f.ticks(), 1, 0));
            case FxPacket.PING -> {
                PILLARS.add(new Pillar(p, DrillClient.ticks + f.ticks(), 2, 0));
                DrillClient.play(SoundEvents.NOTE_BLOCK_CHIME.value(), 1.8f, 0.5f);
            }
            case FxPacket.METEOR_WARN -> {
                PILLARS.add(new Pillar(p, DrillClient.ticks + f.ticks(), 3, f.radius()));
                DrillClient.play(SoundEvents.FIRECHARGE_USE, 0.6f, 0.8f);
            }
            case FxPacket.METEOR_IMPACT -> {
                level.addParticle(ParticleTypes.EXPLOSION_EMITTER, x, y, z, 0, 0, 0);
                burst(level, ParticleTypes.LAVA, x, y, z, amount(40), f.radius() * 2, 0.6);
                burst(level, ParticleTypes.LARGE_SMOKE, x, y, z, amount(30), f.radius() * 2, 0.3);
                DrillClient.play(SoundEvents.GENERIC_EXPLODE, 0.8f, 0.7f);
            }
            case FxPacket.GLIDE -> {
                if (mc.player != null) {
                    Vec3 from = mc.player.position().add(0, 1, 0), to = new Vec3(x, y + 0.5, z);
                    for (int i = 0; i <= 40; i++) {
                        Vec3 at = from.lerp(to, i / 40.0);
                        level.addParticle(ParticleTypes.END_ROD, at.x, at.y + Math.sin(i / 40.0 * Math.PI) * 2, at.z, 0, 0, 0);
                    }
                }
                DrillClient.play(SoundEvents.ELYTRA_FLYING, 2f, 0.4f);
            }
            case FxPacket.WEAK_POINT -> {
                ClientState.weakPos = p;
                ClientState.weakUntil = DrillClient.ticks + f.ticks();
                DrillClient.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.6f, 0.6f);
            }
            case FxPacket.LANDING -> {
                for (int i = 0; i < amount(60); i++) {
                    double a = i / 60.0 * Math.PI * 2;
                    level.addParticle(ParticleTypes.SWEEP_ATTACK, x + Math.cos(a) * 3, y, z + Math.sin(a) * 3, 0, 0, 0);
                }
                DrillClient.play(SoundEvents.ANVIL_LAND, 0.6f, 0.5f);
            }
            case FxPacket.PET_TECH -> {
                com.dragon.drill.game.pet.PetSpecies sp = com.dragon.drill.game.pet.PetSpecies.byId(f.radius());
                if (sp == null) break;
                net.minecraft.world.entity.Entity owner = level.getEntity(f.ticks());
                double ox = owner == null ? x : owner.getX(), oy = owner == null ? y : owner.getY(), oz = owner == null ? z : owner.getZ();
                burst(level, ParticleTypes.HAPPY_VILLAGER, ox, oy + 0.5, oz, amount(12), 2.5, 0.4);
                burst(level, ParticleTypes.NOTE, ox, oy + 1.2, oz, amount(4), 1.5, 0.2);
                if (mc.player != null && owner == mc.player) {
                    mc.gui.setOverlayMessage(net.minecraft.network.chat.Component.literal(ClientState.ja() ? sp.nameJa + ": " + sp.techJa : sp.nameEn + ": " + sp.techEn)
                            .withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), false);
                    DrillClient.play(SoundEvents.AMETHYST_BLOCK_CHIME, 1.8f, 0.5f);
                }
            }
            default -> {}
        }
    }

    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null) return;
        for (Iterator<Pillar> it = PILLARS.iterator(); it.hasNext(); ) {
            Pillar pl = it.next();
            if (DrillClient.ticks > pl.until) {
                it.remove();
                continue;
            }
            BlockPos p = pl.pos;
            switch (pl.kind) {
                case 1 -> {   // neon: a short glowing column
                    if (DrillClient.ticks % 4 == 0) level.addParticle(ParticleTypes.GLOW, p.getX() + 0.5, p.getY() + 1.2 + RND.nextDouble() * 2, p.getZ() + 0.5, 0, 0.02, 0);
                }
                case 2 -> {   // ping: fireworks rising
                    level.addParticle(ParticleTypes.FIREWORK, p.getX() + 0.5, p.getY() + 1 + RND.nextDouble() * 10, p.getZ() + 0.5, 0, 0.1, 0);
                }
                case 3 -> {   // meteor warning: a flame ring
                    for (int i = 0; i < 6; i++) {
                        double a = RND.nextDouble() * Math.PI * 2;
                        level.addParticle(ParticleTypes.FLAME, p.getX() + 0.5 + Math.cos(a) * (pl.radius + 0.5), p.getY() + 1.05,
                                p.getZ() + 0.5 + Math.sin(a) * (pl.radius + 0.5), 0, 0.02, 0);
                    }
                    if (pl.until - DrillClient.ticks < 12) {   // falling
                        double h = (pl.until - DrillClient.ticks) * 2.5;
                        level.addParticle(ParticleTypes.FLAME, p.getX() + 0.5, p.getY() + 1 + h, p.getZ() + 0.5, 0, -1, 0);
                        level.addParticle(ParticleTypes.LARGE_SMOKE, p.getX() + 0.5, p.getY() + 1 + h, p.getZ() + 0.5, 0, 0, 0);
                    }
                }
                default -> {
                    for (int i = 0; i < 3; i++) {
                        level.addParticle(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 1 + RND.nextDouble() * 12, p.getZ() + 0.5, 0, 0.05, 0);
                    }
                }
            }
        }
        if (ClientState.weakPos != null && DrillClient.ticks > ClientState.weakUntil) ClientState.weakPos = null;
        if (ClientState.weakPos != null && DrillClient.ticks % 3 == 0) {
            BlockPos p = ClientState.weakPos;
            level.addParticle(ParticleTypes.ELECTRIC_SPARK, p.getX() + RND.nextDouble(), p.getY() + 1.05, p.getZ() + RND.nextDouble(), 0, 0.05, 0);
        }
    }

    /** A drill hit with the Orbital Laser skill: a beam from the sky. */
    public static void beam(BlockPos p) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || ClientConfig.effectIntensity == 0) return;
        for (int i = 0; i < 8; i++) level.addParticle(ParticleTypes.END_ROD, p.getX() + 0.5, p.getY() + 1 + i * 1.5, p.getZ() + 0.5, 0, -0.4, 0);
    }

    /** Golden rain (E09) around you. */
    public static void goldenRain() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) return;
        Vec3 c = mc.player.position();
        for (int i = 0; i < amount(80); i++) {
            mc.level.addParticle(ParticleTypes.WAX_ON, c.x + (RND.nextDouble() - 0.5) * 16, c.y + 4 + RND.nextDouble() * 6,
                    c.z + (RND.nextDouble() - 0.5) * 16, 0, -0.3, 0);
        }
    }

    /** Shockwave ring (D09) at the middle of a range hit. */
    public static void ring(double x, double y, double z, double r) {
        ClientLevel level = Minecraft.getInstance().level;
        if (level == null || ClientConfig.effectIntensity == 0) return;
        for (int i = 0; i < 36; i++) {
            double a = i / 36.0 * Math.PI * 2;
            level.addParticle(ParticleTypes.GLOW, x + Math.cos(a) * r, y, z + Math.sin(a) * r, Math.cos(a) * 0.1, 0, Math.sin(a) * 0.1);
        }
    }

    /** The weak point box and the co-op tethers (C09). poseStack: the level's (camera rotation in it). */
    public static void render(PoseStack ps, Camera camera, float pt) {
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = camera.getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        boolean any = false;
        if (ClientState.weakPos != null) {
            VertexConsumer vc = buf.getBuffer(RenderType.lines());
            float pulse = 0.5f + 0.5f * Mth.sin((DrillClient.ticks + pt) * 0.8f);
            AABB box = new AABB(ClientState.weakPos).move(-cam.x, -cam.y, -cam.z).inflate(0.02 + 0.06 * pulse);
            LevelRenderer.renderLineBox(ps, vc, box, 1f, 0.85f, 0.2f, 1f);
            any = true;
        }
        if (ClientState.has(Skill.C09) && mc.level != null && mc.player != null) {
            VertexConsumer vc = buf.getBuffer(RenderType.lines());
            Matrix4f m = ps.last().pose();
            Matrix3f nm = ps.last().normal();
            Vec3 me = mc.player.getPosition(pt).add(0, 1, 0).subtract(cam);
            for (Player o : mc.level.players()) {
                if (o == mc.player) continue;
                Vec3 them = o.getPosition(pt).add(0, 1, 0).subtract(cam);
                Vec3 dir = them.subtract(me).normalize();
                int c = Mth.hsvToRgb((DrillClient.ticks + pt) % 60 / 60f, 0.6f, 1f);
                float r = (c >> 16 & 255) / 255f, g = (c >> 8 & 255) / 255f, b = (c & 255) / 255f;
                vc.vertex(m, (float) me.x, (float) me.y, (float) me.z).color(r, g, b, 0.8f).normal(nm, (float) dir.x, (float) dir.y, (float) dir.z).endVertex();
                vc.vertex(m, (float) them.x, (float) them.y, (float) them.z).color(r, g, b, 0.8f).normal(nm, (float) dir.x, (float) dir.y, (float) dir.z).endVertex();
            }
            any = true;
        }
        if (any) buf.endBatch(RenderType.lines());
    }
}
