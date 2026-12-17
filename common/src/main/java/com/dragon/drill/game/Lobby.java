package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The lobby: a floating platform next to the top of the pit where you arrive. Records of the server stand around
 * it as holograms (text displays); the dive pad in the middle drops you onto the pit floor.
 */
public final class Lobby {
    /** Centre of the platform (outside even the mega pit). */
    public static final int X = 0, Y = Balance.Y_TOP + 8, Z = -(Balance.RADIUS_MEGA + 26);
    private static final int HALF = 8;
    private static final String TAG = "drillionaire_trophy";

    private Lobby() {}

    public static boolean onPad(ServerPlayer p) {
        return Math.abs(p.getX() - (X + 0.5)) <= 1.6 && Math.abs(p.getZ() - (Z + 0.5)) <= 1.6 && p.getY() >= Y - 0.5 && p.getY() <= Y + 3;
    }

    public static boolean near(ServerPlayer p) {
        return Math.abs(p.getX() - X) < 48 && Math.abs(p.getZ() - Z) < 48 && Math.abs(p.getY() - Y) < 32;
    }

    /** Where you arrive: the south edge, looking at the trophies and the dive pad. */
    public static void arrive(ServerPlayer p, ServerLevel lvl, AbyssData d) {
        ensureBuilt(d);
        Pit.tickQueue(lvl);
        p.teleportTo(lvl, X + 0.5, Y + 1, Z + HALF - 1.5, 180f, 10f);
        p.fallDistance = 0;
    }

    public static void ensureBuilt(AbyssData d) {
        if (d.lobbyBuilt) return;
        d.lobbyBuilt = true;
        BlockState floor = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
        BlockState rim = Blocks.GILDED_BLACKSTONE.defaultBlockState();
        BlockState pad = Blocks.CRYING_OBSIDIAN.defaultBlockState();
        BlockState light = Blocks.SEA_LANTERN.defaultBlockState();
        for (int dx = -HALF; dx <= HALF; dx++) {
            for (int dz = -HALF; dz <= HALF; dz++) {
                boolean edge = Math.abs(dx) == HALF || Math.abs(dz) == HALF;
                boolean padCell = Math.abs(dx) <= 1 && Math.abs(dz) <= 1;
                boolean lamp = (Math.abs(dx) == HALF - 2 && Math.abs(dz) == HALF - 2);
                Pit.set(new BlockPos(X + dx, Y, Z + dz), padCell ? pad : edge ? rim : lamp ? light : floor);
                if (edge && (dx + dz) % 2 == 0) Pit.set(new BlockPos(X + dx, Y + 1, Z + dz), Blocks.POLISHED_BLACKSTONE_WALL.defaultBlockState());
            }
        }
    }

    public static void tick(ServerLevel lvl, AbyssData d, long now) {
        List<ServerPlayer> here = new ArrayList<>();
        for (ServerPlayer p : lvl.players()) if (near(p)) here.add(p);
        if (here.isEmpty()) return;
        ensureBuilt(d);
        if (now % 4 == 0) {
            lvl.sendParticles(ParticleTypes.REVERSE_PORTAL, X + 0.5, Y + 1.2, Z + 0.5, 6, 0.8, 0.3, 0.8, 0.02);
            for (ServerPlayer p : here) {
                if (!onPad(p)) continue;
                lvl.playSound(null, p.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.8f, 0.6f);
                AbyssGame.toFloor(p, d);
            }
        }
        if (now % 100 == 0) updateTrophies(lvl, d);
    }

    // ------------------------------------------------------------ trophies

    private record Spot(double x, double y, double z, float scale) {}

    private static final Spot[] SPOTS = {
            new Spot(X + 0.5, Y + 4.2, Z + 0.5, 2f),             // title
            new Spot(X - 5.5, Y + 2.2, Z - 4.5, 1f),             // best hit
            new Spot(X - 2, Y + 2.6, Z - 6.5, 1f),               // richest
            new Spot(X + 3, Y + 2.6, Z - 6.5, 1f),               // jackpots
            new Spot(X + 6.5, Y + 2.2, Z - 4.5, 1f),             // MVP ranking
            new Spot(X - 6.5, Y + 2.2, Z + 0.5, 1f),             // blocks
            new Spot(X + 0.5, Y + 1.6, Z + 0.5, 0.8f)};          // dive label

    private static Component text(int i, AbyssData d) {
        MutableComponent gold = Component.empty().withStyle(ChatFormatting.GOLD);
        return switch (i) {
            case 0 -> Component.translatable("drillionaire.trophy.title", d.bestDepthEver, d.prestiges, d.relics)
                    .withStyle(ChatFormatting.LIGHT_PURPLE);
            case 1 -> Component.translatable("drillionaire.trophy.best_hit", d.bestHit.format(), d.bestHitBy).withStyle(ChatFormatting.RED);
            case 2 -> Component.translatable("drillionaire.trophy.richest", d.richest.format(), d.richestBy).withStyle(ChatFormatting.GOLD);
            case 3 -> Component.translatable("drillionaire.trophy.jackpots", d.voids, d.diamonds, d.eternal).withStyle(ChatFormatting.AQUA);
            case 4 -> {
                MutableComponent c = Component.translatable("drillionaire.trophy.mvp").withStyle(ChatFormatting.YELLOW);
                List<Map.Entry<String, Integer>> top = new ArrayList<>(d.mvpCounts.entrySet());
                top.sort((a, b) -> b.getValue() - a.getValue());
                for (int k = 0; k < Math.min(5, top.size()); k++) {
                    c.append("\n").append(Component.literal((k + 1) + ". " + top.get(k).getKey() + "  " + top.get(k).getValue())
                            .withStyle(k == 0 ? ChatFormatting.GOLD : ChatFormatting.WHITE));
                }
                yield c;
            }
            case 5 -> Component.translatable("drillionaire.trophy.blocks", BigNum.of(d.blocks).format()).withStyle(ChatFormatting.GREEN);
            default -> gold.append(Component.translatable("drillionaire.trophy.dive"));
        };
    }

    private static void updateTrophies(ServerLevel lvl, AbyssData d) {
        AABB box = new AABB(X - 16, Y - 4, Z - 16, X + 16, Y + 12, Z + 16);
        Map<Integer, Display.TextDisplay> found = new HashMap<>();
        for (Display.TextDisplay e : lvl.getEntitiesOfClass(Display.TextDisplay.class, box, e -> e.getTags().contains(TAG))) {
            int idx = -1;
            for (String t : e.getTags()) if (t.startsWith(TAG + "_")) idx = Integer.parseInt(t.substring(TAG.length() + 1));
            if (idx < 0 || idx >= SPOTS.length || found.containsKey(idx)) e.discard();
            else found.put(idx, e);
        }
        for (int i = 0; i < SPOTS.length; i++) {
            Display.TextDisplay e = found.get(i);
            if (e == null) {
                e = EntityType.TEXT_DISPLAY.create(lvl);
                if (e == null) continue;
                e.moveTo(SPOTS[i].x, SPOTS[i].y, SPOTS[i].z);
                e.addTag(TAG);
                e.addTag(TAG + "_" + i);
                setText(e, text(i, d), SPOTS[i].scale);
                lvl.addFreshEntity(e);
            } else {
                setText(e, text(i, d), SPOTS[i].scale);
            }
        }
    }

    /** Text displays only take their text from NBT in 1.20.1: save, change, load. */
    private static void setText(Display.TextDisplay e, Component text, float scale) {
        CompoundTag t = new CompoundTag();
        e.saveWithoutId(t);
        t.putString("text", Component.Serializer.toJson(text));
        t.putString("billboard", "center");
        t.putInt("line_width", 220);
        t.putInt("background", 0x90000000);
        CompoundTag tr = new CompoundTag();
        tr.put("left_rotation", floats(0, 0, 0, 1));
        tr.put("right_rotation", floats(0, 0, 0, 1));
        tr.put("translation", floats(0, 0, 0));
        tr.put("scale", floats(scale, scale, scale));
        t.put("transformation", tr);
        e.load(t);
    }

    private static ListTag floats(float... v) {
        ListTag l = new ListTag();
        for (float f : v) l.add(FloatTag.valueOf(f));
        return l;
    }
}
