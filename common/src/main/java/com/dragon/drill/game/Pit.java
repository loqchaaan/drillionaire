package com.dragon.drill.game;

import com.dragon.drill.content.DrillContent;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import static com.dragon.drill.game.Balance.*;

/**
 * The pit in the world: layer k's floor is at y = Y_TOP - (k mod SEGMENT). Layers are generated into AbyssData
 * (the truth) and copied into the world through a block queue (a limited number of block changes per tick), so big
 * breaks and new layers ripple out instead of freezing the server.
 */
public final class Pit {
    private record Change(long pos, BlockState state) {}

    private static final ArrayDeque<Change> QUEUE = new ArrayDeque<>();

    private Pit() {}

    public static int yOf(long layer) {
        return Y_TOP - (int) (layer % SEGMENT);
    }

    // ------------------------------------------------------------ block queue

    public static void set(BlockPos pos, BlockState state) {
        QUEUE.add(new Change(pos.asLong(), state));
    }

    public static int queued() {
        return QUEUE.size();
    }

    public static void clearQueue() {
        QUEUE.clear();
    }

    /** Applies the queued block changes (no neighbour updates, no drops, no light work worth mentioning: fullbright). */
    public static void tickQueue(ServerLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < BLOCKS_PER_TICK && !QUEUE.isEmpty(); i++) {
            Change c = QUEUE.poll();
            p.set(BlockPos.getX(c.pos), BlockPos.getY(c.pos), BlockPos.getZ(c.pos));
            if (level.getBlockState(p) != c.state) level.setBlock(p, c.state, 2 | 16);
        }
    }

    /** Applies everything queued now (tests). */
    public static void flushQueue(ServerLevel level) {
        while (!QUEUE.isEmpty()) tickQueue(level);
    }

    /** Puts a cell (and the pillar above anchors and cores) into the world. */
    public static void placeCell(Layer l, int i) {
        int x = l.x(i), z = l.z(i);
        byte c = l.cell[i];
        set(new BlockPos(x, l.y, z), DrillContent.blockFor(l.index, c, l.sector(x, z)));
        if (c == Layer.ANCHOR || c == Layer.CORE) {
            BlockState pillar = (c == Layer.ANCHOR ? DrillContent.ANCHOR_PILLAR : DrillContent.CORE_PILLAR).get().defaultBlockState();
            set(new BlockPos(x, l.y + 1, z), pillar);
            set(new BlockPos(x, l.y + 2, z), pillar);
        }
    }

    /** Removes a cell from the world (with its pillar). */
    public static void removeCell(Layer l, int i, byte was) {
        int x = l.x(i), z = l.z(i);
        BlockState air = Blocks.AIR.defaultBlockState();
        set(new BlockPos(x, l.y, z), air);
        if (was == Layer.ANCHOR || was == Layer.CORE) {
            set(new BlockPos(x, l.y + 1, z), air);
            set(new BlockPos(x, l.y + 2, z), air);
        }
    }

    // ------------------------------------------------------------ generation

    /** Chances that depend on the players' skills (best of the players in the pit). */
    public record Chances(double goldMult, double diamond, double voidChance, double eventMult, boolean fertile, boolean trueCore) {
        public static final Chances BASE = new Chances(1, DIAMOND_LAYER_CHANCE, VOID_LAYER_CHANCE, 1, false, false);
    }

    /** Makes the layers [depth, depth + LOOKAHEAD) exist. */
    public static void ensureGenerated(ServerLevel level, AbyssData d, Chances ch) {
        long to = d.generatedTo();
        while (to < d.depth + LOOKAHEAD) generate(level, d, to++, ch);
    }

    private static int pickSector(RandomSource r) {
        double total = 0;
        for (double w : SECTOR_WEIGHT) total += w;
        double x = r.nextDouble() * total;
        for (int i = 0; i < SECTOR_WEIGHT.length; i++) {
            x -= SECTOR_WEIGHT[i];
            if (x < 0) return i;
        }
        return 0;
    }

    static Layer generate(ServerLevel level, AbyssData d, long k, Chances ch) {
        RandomSource r = level.random;
        Layer l = new Layer(k, yOf(k), d.radius);
        for (int s = 0; s < 9; s++) l.sectors[s] = (byte) pickSector(r);
        if (k < 3) java.util.Arrays.fill(l.sectors, (byte) S_NORMAL);   // the first layers: plain, to learn
        else if (ch.fertile()) {   // W03: always a rich or resonant sector
            boolean any = false;
            for (byte s : l.sectors) any |= s == S_RICH || s == S_RESONANT;
            if (!any) l.sectors[r.nextInt(9)] = (byte) (r.nextBoolean() ? S_RICH : S_RESONANT);
        }
        boolean voidZone = false;
        for (byte s : l.sectors) voidZone |= s == S_VOIDZONE;
        boolean coreLayer = k > 0 && k % 10 == 0;
        // layer events
        if (k >= EV_MIN_DEPTH && !coreLayer) {
            double em = ch.eventMult();
            if (r.nextDouble() < EV_RUSH * em) l.event = Layer.EV_RUSH;
            else if (l.radius >= RADIUS_WIDE && r.nextDouble() < EV_METEOR * em) l.event = Layer.EV_METEOR;
            else if (r.nextDouble() < EV_NEON * em) l.event = Layer.EV_NEON;
        }
        int n = l.size * l.size;
        for (int i = 0; i < n; i++) {
            int sec = l.sector(l.x(i), l.z(i));
            double gold = l.event == Layer.EV_RUSH ? RUSH_GOLD
                    : GOLD_CHANCE * ch.goldMult() * (sec == S_RICH ? 2 : 1) * (l.event == Layer.EV_NEON ? NEON_GOLD : 1);
            l.cell[i] = r.nextDouble() < gold ? Layer.GOLD : Layer.STONE;
        }
        // the core (boss rock): every 10th layer, the 3x3 in the middle; a 5x5 true core every 50 from 150 (X06)
        if (coreLayer) {
            int c = ch.trueCore() && k >= TRUE_CORE_FROM && k % TRUE_CORE_EVERY == 0 ? 2 : 1;
            for (int x = -c; x <= c; x++) for (int z = -c; z <= c; z++) l.cell[l.idx(x, z)] = Layer.CORE;
            l.coreLeft = (2 * c + 1) * (2 * c + 1);
            l.trueCore = c == 2;
        }
        // anchors: corners of the middle (and the sides on the mega pit)
        int a = anchors(l.radius), h = l.radius / 2;
        int[][] spots = {{h, h}, {-h, h}, {h, -h}, {-h, -h}, {0, h}, {0, -h}, {h, 0}, {-h, 0}};
        for (int i = 0; i < a; i++) l.cell[l.idx(spots[i][0], spots[i][1])] = Layer.ANCHOR;
        l.anchorsTotal = l.anchorsLeft = a;
        // jackpots
        long now = level.getGameTime();
        double dChance = ch.diamond() * (voidZone ? 2 : 1);
        boolean diamond = (!d.firstDiamondPlaced && k >= DIAMOND_PITY_DEPTH)
                || (d.firstDiamondPlaced && now - d.lastDiamondTick > DIAMOND_PITY_TICKS) || r.nextDouble() < dChance;
        if (diamond) {
            placeRandom(l, r, Layer.DIAMOND);
            d.firstDiamondPlaced = true;
            d.lastDiamondTick = now;
        }
        if (r.nextDouble() < ch.voidChance() * (voidZone ? 2 : 1)) placeRandom(l, r, Layer.VOID);
        if (l.event == Layer.EV_RUSH) for (int i = 0; i < RUSH_DIAMONDS; i++) placeRandom(l, r, Layer.DIAMOND);
        l.total = l.alive = n;
        d.layers.put(k, l);
        for (int i = 0; i < n; i++) placeCell(l, i);
        placeWalls(l.y, l.radius);
        return l;
    }

    private static void placeRandom(Layer l, RandomSource r, byte type) {
        for (int t = 0; t < 50; t++) {
            int i = r.nextInt(l.cell.length);
            if (l.cell[i] == Layer.STONE || l.cell[i] == Layer.GOLD) {
                l.cell[i] = type;
                return;
            }
        }
    }

    private static void placeWalls(int y, int radius) {
        BlockState wall = DrillContent.PIT_WALL.get().defaultBlockState();
        int w = radius + 1;
        for (int i = -w; i <= w; i++) {
            set(new BlockPos(i, y, -w), wall);
            set(new BlockPos(i, y, w), wall);
            set(new BlockPos(-w, y, i), wall);
            set(new BlockPos(w, y, i), wall);
        }
    }

    /** Removes all existing layers from the world and the data (collapse, admin depth change). */
    public static void clearAll(ServerLevel level, AbyssData d) {
        BlockState air = Blocks.AIR.defaultBlockState();
        for (Layer l : d.layers.values()) {
            for (int i = 0; i < l.cell.length; i++) if (l.cell[i] != Layer.AIR) removeCell(l, i, l.cell[i]);
        }
        d.layers.clear();
        // what is left of a layer whose blocks were still being removed
        int y = yOf(d.depth);
        for (int dy = 1; dy <= 3; dy++) {
            for (int x = -RADIUS_MEGA; x <= RADIUS_MEGA; x += 1) {
                if (Math.abs(x) > d.radius) continue;
                for (int z = -d.radius; z <= d.radius; z++) set(new BlockPos(x, y + dy, z), air);
            }
        }
    }

    /**
     * The pit gets wider: the old walls above the floor blow away, the existing layers are made again at the new
     * size, and the new walls rise a few layers above the floor.
     */
    public static void expand(ServerLevel level, AbyssData d, int newRadius, Chances ch) {
        int oldW = d.radius + 1;
        int floorY = yOf(d.depth);
        List<Long> keys = new ArrayList<>(d.layers.keySet());
        d.layers.clear();
        d.radius = newRadius;
        for (long k : keys) generate(level, d, k, ch);
        BlockState air = Blocks.AIR.defaultBlockState();
        int top = Math.min(Y_TOP + 3, floorY + (int) (d.depth % SEGMENT) + 3);
        for (int y = floorY + 1; y <= top; y++) {
            for (int i = -oldW; i <= oldW; i++) {
                set(new BlockPos(i, y, -oldW), air);
                set(new BlockPos(i, y, oldW), air);
                set(new BlockPos(-oldW, y, i), air);
                set(new BlockPos(oldW, y, i), air);
            }
        }
        for (int dy = 1; dy <= 4; dy++) placeWalls(floorY + dy, newRadius);
    }

    /** After loading: the queue was lost, so the world is made to match the layers again. */
    public static void resync(ServerLevel level, AbyssData d) {
        clearQueue();
        BlockState air = Blocks.AIR.defaultBlockState();
        int y = yOf(d.depth);
        for (int dy = 1; dy <= 2; dy++) {
            for (int x = -d.radius; x <= d.radius; x++) for (int z = -d.radius; z <= d.radius; z++) set(new BlockPos(x, y + dy, z), air);
        }
        for (Layer l : d.layers.values()) {
            for (int i = 0; i < l.cell.length; i++) {
                if (l.cell[i] == Layer.AIR) set(new BlockPos(l.x(i), l.y, l.z(i)), air);
                else placeCell(l, i);
            }
            placeWalls(l.y, l.radius);
        }
    }

    /** Removes everything left of a layer that fell, nearest to origin first (a ripple). */
    public static void ripple(Layer l, int ox, int oz) {
        List<Integer> left = new ArrayList<>();
        for (int i = 0; i < l.cell.length; i++) if (l.cell[i] != Layer.AIR) left.add(i);
        left.sort(Comparator.comparingInt(i -> {
            int dx = l.x(i) - ox, dz = l.z(i) - oz;
            return dx * dx + dz * dz;
        }));
        for (int i : left) {
            byte was = l.cell[i];
            l.cell[i] = Layer.AIR;
            removeCell(l, i, was);
        }
        l.alive = 0;
    }
}
