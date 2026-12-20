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
import java.util.TreeMap;

import static com.dragon.drill.game.Balance.*;

/**
 * The pit in the world: layer k's floor is at y = Y_TOP - (k mod SEGMENT). Layers are generated into AbyssData
 * (the truth) and copied into the world through a block queue (a limited number of block changes per tick), so big
 * breaks and new layers ripple out instead of freezing the server.
 */
public final class Pit {
    private record Change(long pos, BlockState state) {}

    private static final ArrayDeque<Change> QUEUE = new ArrayDeque<>();
    /** Background: the blocks of draft layers (by layer index, nearest first). Dropped when a layer is rolled again. */
    private static final TreeMap<Long, ArrayDeque<Change>> DRAFT = new TreeMap<>();
    /** Background: old layers being cleared (collapse), by y. A new layer at that y keeps only what is outside it. */
    private static final TreeMap<Integer, ArrayDeque<Change>> CLEAR = new TreeMap<>();

    private Pit() {}

    public static int yOf(long layer) {
        return Y_TOP - (int) (layer % SEGMENT);
    }

    // ------------------------------------------------------------ block queue

    public static void set(BlockPos pos, BlockState state) {
        QUEUE.add(new Change(pos.asLong(), state));
    }

    private static void setDraft(long layer, BlockPos pos, BlockState state) {
        DRAFT.computeIfAbsent(layer, k -> new ArrayDeque<>()).add(new Change(pos.asLong(), state));
    }

    private static void setClear(BlockPos pos, BlockState state) {
        CLEAR.computeIfAbsent(pos.getY(), k -> new ArrayDeque<>()).add(new Change(pos.asLong(), state));
    }

    public static int queued() {
        int n = QUEUE.size();
        for (ArrayDeque<Change> q : DRAFT.values()) n += q.size();
        for (ArrayDeque<Change> q : CLEAR.values()) n += q.size();
        return n;
    }

    public static void clearQueue() {
        QUEUE.clear();
        DRAFT.clear();
        CLEAR.clear();
    }

    /**
     * Applies the queued block changes (no neighbour updates, no drops, no light work worth mentioning: fullbright).
     * The near work first (breaks, the floor and the layers just under it), then the background with what is left.
     */
    public static void tickQueue(ServerLevel level) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int used = apply(level, QUEUE, BLOCKS_PER_TICK, p);
        int spare = Math.max(BACKGROUND_MIN, BLOCKS_TOTAL_PER_TICK - used);
        while (spare > 0 && !CLEAR.isEmpty()) {
            var e = CLEAR.firstEntry();
            spare -= apply(level, e.getValue(), spare, p);
            if (e.getValue().isEmpty()) CLEAR.remove(e.getKey());
        }
        while (spare > 0 && !DRAFT.isEmpty()) {
            var e = DRAFT.firstEntry();
            spare -= apply(level, e.getValue(), spare, p);
            if (e.getValue().isEmpty()) DRAFT.remove(e.getKey());
        }
    }

    private static int apply(ServerLevel level, ArrayDeque<Change> q, int max, BlockPos.MutableBlockPos p) {
        int n = 0;
        for (; n < max && !q.isEmpty(); n++) {
            Change c = q.poll();
            p.set(BlockPos.getX(c.pos), BlockPos.getY(c.pos), BlockPos.getZ(c.pos));
            if (level.getBlockState(p) != c.state) level.setBlock(p, c.state, 2 | 16);
        }
        return n;
    }

    /** Applies everything queued now (tests). */
    public static void flushQueue(ServerLevel level) {
        while (queued() > 0) tickQueue(level);
    }

    /** Puts a cell (and the pillar above anchors and cores) into the world (drafts: in the background). */
    public static void placeCell(Layer l, int i) {
        int x = l.x(i), z = l.z(i);
        byte c = l.cell[i];
        put(l, new BlockPos(x, l.y, z), DrillContent.blockFor(l.index, c, l.sector(x, z)));
        if (c == Layer.ANCHOR || c == Layer.CORE) {
            BlockState pillar = (c == Layer.ANCHOR ? DrillContent.ANCHOR_PILLAR : DrillContent.CORE_PILLAR).get().defaultBlockState();
            put(l, new BlockPos(x, l.y + 1, z), pillar);
            put(l, new BlockPos(x, l.y + 2, z), pillar);
        }
    }

    private static void put(Layer l, BlockPos pos, BlockState state) {
        if (l.draft) setDraft(l.index, pos, state);
        else set(pos, state);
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

    /**
     * Makes the layers [depth, depth + LOOKAHEAD) exist. The first REAL_AHEAD are real; a draft that comes this near is
     * rolled again with the chances of now (so new skills show within a few layers, not 20).
     */
    public static void ensureGenerated(ServerLevel level, AbyssData d, Chances ch) {
        for (long k = d.depth; k < d.depth + REAL_AHEAD; k++) {
            Layer l = d.layers.get(k);
            if (l != null && l.draft) {
                DRAFT.remove(k);
                generate(level, d, k, ch, false);
            }
        }
        long to = d.generatedTo();
        for (; to < d.depth + LOOKAHEAD; to++) generate(level, d, to, ch, to >= d.depth + REAL_AHEAD);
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

    static Layer generate(ServerLevel level, AbyssData d, long k, Chances ch, boolean draft) {
        RandomSource r = level.random;
        Layer l = new Layer(k, yOf(k), d.radius);
        l.draft = draft;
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
        // the pity diamond only for real layers (drafts are rolled again when they come near)
        boolean pity = !draft && ((!d.firstDiamondPlaced && k >= DIAMOND_PITY_DEPTH)
                || (d.firstDiamondPlaced && now - d.lastDiamondTick > DIAMOND_PITY_TICKS));
        if (pity || r.nextDouble() < dChance) {
            placeRandom(l, r, Layer.DIAMOND);
            if (!draft) {
                d.firstDiamondPlaced = true;
                d.lastDiamondTick = now;
            }
        }
        if (r.nextDouble() < ch.voidChance() * (voidZone ? 2 : 1)) placeRandom(l, r, Layer.VOID);
        if (l.event == Layer.EV_RUSH) for (int i = 0; i < RUSH_DIAMONDS; i++) placeRandom(l, r, Layer.DIAMOND);
        l.total = l.alive = n;
        d.layers.put(k, l);
        keepClearOutside(l);
        for (int i = 0; i < n; i++) placeCell(l, i);
        placeWalls(l, l.y, l.radius);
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

    /** The walls of a layer (drafts: in the background). */
    private static void placeWalls(Layer l, int y, int radius) {
        BlockState wall = DrillContent.PIT_WALL.get().defaultBlockState();
        int w = radius + 1;
        for (int i = -w; i <= w; i++) {
            put(l, new BlockPos(i, y, -w), wall);
            put(l, new BlockPos(i, y, w), wall);
            put(l, new BlockPos(-w, y, i), wall);
            put(l, new BlockPos(w, y, i), wall);
        }
    }

    /** An old layer being cleared at this y: keep clearing only what is outside the new layer (and its walls). */
    private static void keepClearOutside(Layer l) {
        ArrayDeque<Change> q = CLEAR.get(l.y);
        if (q == null) return;
        int w = l.radius + 1;
        q.removeIf(c -> Math.abs(BlockPos.getX(c.pos)) <= w && Math.abs(BlockPos.getZ(c.pos)) <= w);
        if (q.isEmpty()) CLEAR.remove(l.y);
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
        DRAFT.clear();
        // in the background (21 layers can be 350 000 blocks): the new floor comes first
        for (Layer l : d.layers.values()) {
            for (int i = 0; i < l.cell.length; i++) {
                byte c = l.cell[i];
                if (c == Layer.AIR) continue;
                setClear(new BlockPos(l.x(i), l.y, l.z(i)), air);
                if (c == Layer.ANCHOR || c == Layer.CORE) {
                    setClear(new BlockPos(l.x(i), l.y + 1, l.z(i)), air);
                    setClear(new BlockPos(l.x(i), l.y + 2, l.z(i)), air);
                }
            }
            int w = l.radius + 1;
            for (int i = -w; i <= w; i++) {
                setClear(new BlockPos(i, l.y, -w), air);
                setClear(new BlockPos(i, l.y, w), air);
                setClear(new BlockPos(-w, l.y, i), air);
                setClear(new BlockPos(w, l.y, i), air);
            }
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
        DRAFT.clear();
        for (long k : keys) generate(level, d, k, ch, k >= d.depth + REAL_AHEAD);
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
            placeWalls(l, l.y, l.radius);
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
