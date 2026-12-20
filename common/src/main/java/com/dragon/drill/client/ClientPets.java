package com.dragon.drill.client;

import com.dragon.drill.game.pet.PetSpecies;
import com.dragon.drill.network.PetVisualsPacket;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Fox;
import net.minecraft.world.entity.monster.Slime;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

/**
 * The pets following their owners (client only: no server entities). Each pet is a vanilla mob made on the client,
 * never added to the world: we move it behind its owner, animate it and draw it smaller (bigger as it evolves).
 */
public final class ClientPets {
    /** One drawn pet: its fake mob, where it is (and was last tick), its key (owner, slot). */
    private static final class Shown {
        final Entity mob;
        final PetVisualsPacket.Entry info;
        double x, y, z, ox, oy, oz;
        float yaw, oyaw;
        boolean placed;

        Shown(Entity mob, PetVisualsPacket.Entry info) {
            this.mob = mob;
            this.info = info;
        }
    }

    private static final Map<String, Shown> SHOWN = new HashMap<>();
    private static final RandomSource RND = RandomSource.create();

    private ClientPets() {}

    public static void clear() {
        SHOWN.clear();
    }

    // ------------------------------------------------------------ looks

    static EntityType<?> type(PetSpecies s) {
        return switch (s) {
            case HANAHORI -> EntityType.SNIFFER;
            case ISHIMUSHI -> EntityType.SILVERFISH;
            case KINSURA -> EntityType.SLIME;
            case KANEHIROI -> EntityType.ALLAY;
            case HINOKO -> EntityType.BLAZE;
            case GINGITSUNE -> EntityType.FOX;
            case KIRITSUME -> EntityType.CAT;
            case HANEUSA -> EntityType.RABBIT;
            case TETSUKUMA -> EntityType.IRON_GOLEM;
            case NAKAMAINU -> EntityType.WOLF;
        };
    }

    /** The icon (spawn egg) in the pet screen. */
    public static Item icon(PetSpecies s) {
        return switch (s) {
            case HANAHORI -> Items.SNIFFER_SPAWN_EGG;
            case ISHIMUSHI -> Items.SILVERFISH_SPAWN_EGG;
            case KINSURA -> Items.SLIME_SPAWN_EGG;
            case KANEHIROI -> Items.ALLAY_SPAWN_EGG;
            case HINOKO -> Items.BLAZE_SPAWN_EGG;
            case GINGITSUNE -> Items.FOX_SPAWN_EGG;
            case KIRITSUME -> Items.CAT_SPAWN_EGG;
            case HANEUSA -> Items.RABBIT_SPAWN_EGG;
            case TETSUKUMA -> Items.IRON_GOLEM_SPAWN_EGG;
            case NAKAMAINU -> Items.WOLF_SPAWN_EGG;
        };
    }

    /** How big it is drawn, by stage (the mobs are scaled down to pet size). */
    private static float scale(PetSpecies s, int stage) {
        float[] k = switch (s) {
            case HANAHORI -> new float[]{0.3f, 0.42f, 0.55f};
            case ISHIMUSHI -> new float[]{0.9f, 1f, 1.1f};
            case KINSURA -> new float[]{1f, 1f, 1f};   // the slime's own size grows
            case KANEHIROI -> new float[]{0.8f, 1f, 1.2f};
            case HINOKO -> new float[]{0.35f, 0.48f, 0.62f};
            case GINGITSUNE, KIRITSUME, NAKAMAINU -> new float[]{0.6f, 0.8f, 1f};
            case HANEUSA -> new float[]{0.8f, 1f, 1.2f};
            case TETSUKUMA -> new float[]{0.28f, 0.38f, 0.5f};
        };
        return k[Math.max(0, Math.min(2, stage))];
    }

    private static boolean flies(PetSpecies s) {
        return s == PetSpecies.KANEHIROI || s == PetSpecies.HINOKO;
    }

    private static Entity make(ClientLevel level, PetVisualsPacket.Entry e) {
        PetSpecies sp = PetSpecies.byId(e.species());
        if (sp == null) return null;
        Entity m = type(sp).create(level);
        if (m == null) return null;
        if (m instanceof Slime slime) slime.setSize(1 + e.stage(), false);
        if (m instanceof Fox fox) fox.setVariant(Fox.Type.SNOW);   // the silver fox
        m.setSilent(true);
        return m;
    }

    // ------------------------------------------------------------ tick and draw

    /** Moves every pet behind its owner (a little line of followers). */
    public static void tick() {
        Minecraft mc = Minecraft.getInstance();
        ClientLevel level = mc.level;
        if (level == null || !ClientState.inAbyss()) {
            SHOWN.clear();
            return;
        }
        List<PetVisualsPacket.Entry> list = ClientState.petVisuals;
        Map<Integer, Integer> slotOf = new HashMap<>();
        java.util.Set<String> keep = new java.util.HashSet<>();
        for (PetVisualsPacket.Entry e : list) {
            int slot = slotOf.merge(e.owner(), 1, Integer::sum) - 1;
            String key = e.owner() + "/" + slot;
            keep.add(key);
            Shown sh = SHOWN.get(key);
            if (sh == null || !sh.info.equals(e)) {
                Entity m = make(level, e);
                if (m == null) continue;
                Shown fresh = new Shown(m, e);
                if (sh != null) {   // keep its place (an evolution, not a new pet)
                    fresh.x = sh.x;
                    fresh.y = sh.y;
                    fresh.z = sh.z;
                    fresh.placed = sh.placed;
                }
                sh = fresh;
                SHOWN.put(key, sh);
            }
            Entity owner = level.getEntity(e.owner());
            if (!(owner instanceof Player p)) continue;
            follow(sh, p, slot);
            animate(level, sh);
        }
        for (Iterator<String> it = SHOWN.keySet().iterator(); it.hasNext(); ) if (!keep.contains(it.next())) it.remove();
    }

    private static void follow(Shown sh, Player p, int slot) {
        double yaw = Math.toRadians(p.getYRot());
        double side = (slot - 1) * 1.2, back = 1.6 + 0.5 * slot;
        double tx = p.getX() + Math.sin(yaw) * back - Math.cos(yaw) * side;
        double tz = p.getZ() - Math.cos(yaw) * back - Math.sin(yaw) * side;
        double ty = p.getY() + (flies(PetSpecies.byId(sh.info.species())) ? 1.2 : 0);
        if (!sh.placed || Math.abs(sh.y - ty) > 6 || (sh.x - tx) * (sh.x - tx) + (sh.z - tz) * (sh.z - tz) > 400) {
            sh.x = tx;
            sh.y = ty;
            sh.z = tz;
            sh.placed = true;
        }
        sh.ox = sh.x;
        sh.oy = sh.y;
        sh.oz = sh.z;
        sh.oyaw = sh.yaw;
        double dx = tx - sh.x, dz = tz - sh.z;
        double dist = Math.sqrt(dx * dx + dz * dz);
        if (dist > 0.3) {
            double step = Math.min(dist, Math.max(0.15, dist * 0.25));
            sh.x += dx / dist * step;
            sh.z += dz / dist * step;
            sh.yaw = (float) Math.toDegrees(Math.atan2(-dx, dz));
        } else {
            sh.yaw = Mth.approachDegrees(sh.yaw, p.getYRot(), 10);
        }
        sh.y += (ty - sh.y) * 0.3;
        if (sh.mob instanceof LivingEntity le) le.walkAnimation.update((float) Math.min(1, dist * 2), 0.4f);
    }

    private static void animate(ClientLevel level, Shown sh) {
        Entity m = sh.mob;
        m.tickCount++;
        m.setPos(sh.x, sh.y, sh.z);
        m.setYRot(sh.yaw);
        if (m instanceof LivingEntity le) {
            le.yBodyRot = le.yBodyRotO = sh.yaw;
            le.yHeadRot = le.yHeadRotO = sh.yaw;
        }
        // stars and shiny: a little sparkle
        int stars = sh.info.stars();
        if (sh.info.shiny() && m.tickCount % 3 == 0) {
            level.addParticle(ParticleTypes.WAX_ON, sh.x + (RND.nextDouble() - 0.5) * 0.6, sh.y + 0.3 + RND.nextDouble() * 0.6,
                    sh.z + (RND.nextDouble() - 0.5) * 0.6, 0, 0.02, 0);
        }
        if (stars >= 4 && m.tickCount % (stars == 5 ? 4 : 8) == 0) {
            level.addParticle(stars == 5 ? ParticleTypes.END_ROD : ParticleTypes.ENCHANT, sh.x, sh.y + 0.8, sh.z,
                    (RND.nextDouble() - 0.5) * 0.1, 0.05, (RND.nextDouble() - 0.5) * 0.1);
        }
        if (sh.info.stage() == 2 && m.tickCount % 10 == 0) {   // fully evolved: an aura
            level.addParticle(ParticleTypes.GLOW, sh.x + (RND.nextDouble() - 0.5), sh.y + 0.2, sh.z + (RND.nextDouble() - 0.5), 0, 0.03, 0);
        }
    }

    /** Draws the pets (after the particles, with the level's pose stack). */
    public static void render(PoseStack ps, Camera camera, float pt) {
        if (SHOWN.isEmpty()) return;
        Minecraft mc = Minecraft.getInstance();
        Vec3 cam = camera.getPosition();
        MultiBufferSource.BufferSource buf = mc.renderBuffers().bufferSource();
        var dispatcher = mc.getEntityRenderDispatcher();
        for (Shown sh : SHOWN.values()) {
            PetSpecies sp = PetSpecies.byId(sh.info.species());
            if (sp == null) continue;
            double x = Mth.lerp(pt, sh.ox, sh.x), y = Mth.lerp(pt, sh.oy, sh.y), z = Mth.lerp(pt, sh.oz, sh.z);
            float bob = flies(sp) ? Mth.sin((sh.mob.tickCount + pt) * 0.15f) * 0.15f : 0;
            float s = scale(sp, sh.info.stage());
            int copies = sp == PetSpecies.ISHIMUSHI ? 1 << sh.info.stage() : 1;   // the swarm
            for (int c = 0; c < copies; c++) {
                double ax = c == 0 ? 0 : Math.cos(c * 2.1) * 0.6, az = c == 0 ? 0 : Math.sin(c * 2.1) * 0.6;
                ps.pushPose();
                ps.translate(x + ax - cam.x, y + bob - cam.y, z + az - cam.z);
                ps.scale(s, s, s);
                dispatcher.render(sh.mob, 0, 0, 0, Mth.lerp(pt, sh.oyaw, sh.yaw), pt, ps, buf, 0xF000F0);
                ps.popPose();
            }
        }
        buf.endBatch();
    }
}
