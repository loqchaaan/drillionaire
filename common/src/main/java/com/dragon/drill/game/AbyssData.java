package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;

/** Everything about the shared pit and every player's progress. Saved with the abyss level. */
public final class AbyssData extends SavedData {
    public static final String NAME = "drillionaire_abyss";

    /** Index of the current floor layer (0 = top). */
    public long depth;
    public long maxDepthRun, bestDepthEver;
    public int prestiges;
    /** Shared by the whole server. */
    public int relics;
    /** RP handed out by all collapses so far (each player spends the same pool on their own relic tree). */
    public int rpTotal;
    /** True cores broken (G x1.5 each for everyone, up to 3). */
    public int eternal;
    /** Pit radius of this run (16, 32 from depth 20). */
    public int radius = Balance.RADIUS_START;
    public boolean firstDiamondPlaced;
    public long lastDiamondTick;
    public boolean prestigeAnnounced;
    public double feverFill;
    // records for the lobby trophies
    public BigNum bestHit = BigNum.ZERO, richest = BigNum.ZERO;
    public String bestHitBy = "", richestBy = "";
    public int voids, diamonds;
    public long blocks;
    public final Map<String, Integer> mvpCounts = new java.util.HashMap<>();
    public boolean lobbyBuilt;
    public final Map<UUID, PlayerState> players = new LinkedHashMap<>();
    /** The existing layers: the floor (index = depth) and the ones below it. */
    public final TreeMap<Long, Layer> layers = new TreeMap<>();

    // not saved
    public long feverUntil, feverExtended, lastLayerBreak = -1000, teamGUntil, rallyUntil, howlUntil;
    public int feverBonusMult, feverBoosts;
    /** Meteors on their way: {x, z, impact tick}. */
    public final java.util.List<long[]> meteors = new java.util.ArrayList<>();
    public long nextMeteor, x04Until;
    /** The latest ping (a jackpot / anchor / core being hit): others can glide there. */
    public net.minecraft.core.BlockPos pingPos;
    public long pingUntil;
    public UUID pingBy;
    public final Set<UUID> voteYes = new HashSet<>(), voteNo = new HashSet<>();
    public long voteEnds = -1, collapseAt = -1;
    /** The world's blocks have to be rebuilt from the layers (after loading). */
    public boolean needsResync = true;

    public AbyssData() {}

    public PlayerState player(UUID id) {
        return players.computeIfAbsent(id, PlayerState::new);
    }

    public Layer floor() {
        return layers.get(depth);
    }

    public long generatedTo() {
        return layers.isEmpty() ? depth : Math.max(depth, layers.lastKey() + 1);
    }

    public boolean voteActive() {
        return voteEnds >= 0;
    }

    public void clearVote() {
        voteYes.clear();
        voteNo.clear();
        voteEnds = -1;
    }

    public static AbyssData load(CompoundTag t) {
        AbyssData d = new AbyssData();
        d.depth = t.getLong("depth");
        d.maxDepthRun = t.getLong("maxDepthRun");
        d.bestDepthEver = t.getLong("bestDepthEver");
        d.prestiges = t.getInt("prestiges");
        d.relics = t.getInt("relics");
        d.rpTotal = t.getInt("rpTotal");
        d.eternal = t.getInt("eternal");
        if (t.contains("radius")) d.radius = t.getInt("radius");
        d.firstDiamondPlaced = t.getBoolean("firstDiamondPlaced");
        d.lastDiamondTick = t.getLong("lastDiamondTick");
        d.prestigeAnnounced = t.getBoolean("prestigeAnnounced");
        d.feverFill = t.getDouble("feverFill");
        CompoundTag rec = t.getCompound("records");
        d.bestHit = BigNum.load(rec.getCompound("bestHit"));
        d.richest = BigNum.load(rec.getCompound("richest"));
        d.bestHitBy = rec.getString("bestHitBy");
        d.richestBy = rec.getString("richestBy");
        d.voids = rec.getInt("voids");
        d.diamonds = rec.getInt("diamonds");
        d.blocks = rec.getLong("blocks");
        d.lobbyBuilt = rec.getBoolean("lobbyBuilt");
        CompoundTag mvp = rec.getCompound("mvp");
        for (String k : mvp.getAllKeys()) d.mvpCounts.put(k, mvp.getInt(k));
        CompoundTag ps = t.getCompound("players");
        for (String k : ps.getAllKeys()) {
            try {
                UUID id = UUID.fromString(k);
                d.players.put(id, PlayerState.load(id, ps.getCompound(k)));
            } catch (IllegalArgumentException ignored) {
            }
        }
        for (Tag e : t.getList("layers", Tag.TAG_COMPOUND)) {
            Layer l = Layer.load((CompoundTag) e);
            d.layers.put(l.index, l);
        }
        return d;
    }

    @Override
    public CompoundTag save(CompoundTag t) {
        t.putLong("depth", depth);
        t.putLong("maxDepthRun", maxDepthRun);
        t.putLong("bestDepthEver", bestDepthEver);
        t.putInt("prestiges", prestiges);
        t.putInt("relics", relics);
        t.putInt("rpTotal", rpTotal);
        t.putInt("eternal", eternal);
        t.putInt("radius", radius);
        t.putBoolean("firstDiamondPlaced", firstDiamondPlaced);
        t.putLong("lastDiamondTick", lastDiamondTick);
        t.putBoolean("prestigeAnnounced", prestigeAnnounced);
        t.putDouble("feverFill", feverFill);
        CompoundTag rec = new CompoundTag();
        rec.put("bestHit", bestHit.save());
        rec.put("richest", richest.save());
        rec.putString("bestHitBy", bestHitBy);
        rec.putString("richestBy", richestBy);
        rec.putInt("voids", voids);
        rec.putInt("diamonds", diamonds);
        rec.putLong("blocks", blocks);
        rec.putBoolean("lobbyBuilt", lobbyBuilt);
        CompoundTag mvp = new CompoundTag();
        mvpCounts.forEach(mvp::putInt);
        rec.put("mvp", mvp);
        t.put("records", rec);
        CompoundTag ps = new CompoundTag();
        players.forEach((id, s) -> ps.put(id.toString(), s.save()));
        t.put("players", ps);
        ListTag ls = new ListTag();
        for (Layer l : layers.values()) ls.add(l.save());
        t.put("layers", ls);
        return t;
    }

    /** Always saved (it changes every few ticks while anyone digs). */
    @Override
    public boolean isDirty() {
        return true;
    }
}
