package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * One layer of the pit, as the server sees it: what is in every cell and how hurt it is. This is the truth; the real
 * blocks in the world follow it a few ticks later (the block queue), so a big area break costs nothing up front.
 * Cells are indexed (x + r) * size + (z + r).
 */
public final class Layer {
    public static final byte AIR = 0, STONE = 1, GOLD = 2, DIAMOND = 3, VOID = 4, ANCHOR = 5, CORE = 6, METEOR = 7;
    /** Layer events. */
    public static final byte EV_NONE = 0, EV_RUSH = 1, EV_METEOR = 2, EV_NEON = 3;

    public final long index;
    public final int y, radius, size;
    public final byte[] cell;
    /** Sector type of each of the 3x3 sectors. */
    public final byte[] sectors = new byte[9];
    public final Map<Integer, BigNum> damage = new HashMap<>();
    public int total, alive, anchorsTotal, anchorsLeft, coreLeft;
    public long firstAnchorBreak = -1;
    /** HP taken off the non-resonant cells by broken resonant cells (0..cap). */
    public double resonance;
    public byte event;
    /** The core is a true core (5x5, from depth 150 with the Endbreaker relic). */
    public boolean trueCore;
    /** Made ahead of time (deeper than REAL_AHEAD): its contents are rolled again, with the skills of that moment, when it comes near. */
    public boolean draft;
    /** Blocks broken by each player (the MVP; the layer break payout is split by it). */
    public final Map<UUID, Integer> contrib = new HashMap<>();

    // not saved
    /** Last player / tick that hit each sector (Duo Amp). */
    public final UUID[] sectorHitBy = new UUID[9];
    public final long[] sectorHitTick = new long[9];
    /** Players who hit the core recently: id -> tick. */
    public final Map<UUID, Long> coreHitters = new HashMap<>();

    public Layer(long index, int y, int radius) {
        this.index = index;
        this.y = y;
        this.radius = radius;
        this.size = 2 * radius + 1;
        this.cell = new byte[size * size];
    }

    public int idx(int x, int z) {
        return (x + radius) * size + (z + radius);
    }

    public int x(int i) {
        return i / size - radius;
    }

    public int z(int i) {
        return i % size - radius;
    }

    public boolean inside(int x, int z) {
        return Math.abs(x) <= radius && Math.abs(z) <= radius;
    }

    public int sectorIndex(int x, int z) {
        int sx = Math.min(2, (x + radius) * 3 / size), sz = Math.min(2, (z + radius) * 3 / size);
        return sx * 3 + sz;
    }

    public int sector(int x, int z) {
        return sectors[sectorIndex(x, z)];
    }

    public boolean hasCore() {
        return coreLeft > 0;
    }

    public double brokenFraction() {
        return total == 0 ? 1 : (total - alive) / (double) total;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putLong("index", index);
        t.putInt("y", y);
        t.putInt("radius", radius);
        t.putByteArray("cell", cell);
        t.putByteArray("sectors", sectors);
        t.putInt("total", total);
        t.putInt("alive", alive);
        t.putInt("anchorsTotal", anchorsTotal);
        t.putInt("anchorsLeft", anchorsLeft);
        t.putInt("coreLeft", coreLeft);
        t.putDouble("resonance", resonance);
        t.putByte("event", event);
        t.putBoolean("trueCore", trueCore);
        t.putBoolean("draft", draft);
        ListTag dl = new ListTag();
        damage.forEach((i, v) -> {
            CompoundTag c = v.save();
            c.putInt("i", i);
            dl.add(c);
        });
        t.put("damage", dl);
        CompoundTag con = new CompoundTag();
        contrib.forEach((id, n) -> con.putInt(id.toString(), n));
        t.put("contrib", con);
        return t;
    }

    static Layer load(CompoundTag t) {
        Layer l = new Layer(t.getLong("index"), t.getInt("y"), t.getInt("radius"));
        byte[] c = t.getByteArray("cell");
        System.arraycopy(c, 0, l.cell, 0, Math.min(c.length, l.cell.length));
        byte[] s = t.getByteArray("sectors");
        System.arraycopy(s, 0, l.sectors, 0, Math.min(s.length, 9));
        l.total = t.getInt("total");
        l.draft = t.getBoolean("draft");
        l.alive = t.getInt("alive");
        l.anchorsTotal = t.getInt("anchorsTotal");
        l.anchorsLeft = t.getInt("anchorsLeft");
        l.coreLeft = t.getInt("coreLeft");
        l.resonance = t.getDouble("resonance");
        l.event = t.getByte("event");
        l.trueCore = t.getBoolean("trueCore");
        for (Tag e : t.getList("damage", Tag.TAG_COMPOUND)) {
            CompoundTag d = (CompoundTag) e;
            l.damage.put(d.getInt("i"), BigNum.load(d));
        }
        CompoundTag con = t.getCompound("contrib");
        for (String k : con.getAllKeys()) {
            try {
                l.contrib.put(UUID.fromString(k), con.getInt(k));
            } catch (IllegalArgumentException ignored) {
            }
        }
        return l;
    }
}
