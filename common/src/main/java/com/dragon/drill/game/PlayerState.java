package com.dragon.drill.game;

import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.SkillSet;
import com.dragon.drill.math.BigNum;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;

import java.util.UUID;

/** One player's progress (saved in AbyssData, so it lives with the world, not the player file). */
public final class PlayerState {
    public final UUID id;
    public String name = "";
    public BigNum g = BigNum.ZERO;
    public final int[] levels = new int[Upgrade.values().length];
    /** Income per second without jackpots, averaged over ~30 s. */
    public BigNum rate = BigNum.ZERO;
    public BigNum offlineRate = BigNum.ZERO;
    public long lastSeenMs;
    public boolean gotPick;
    public String returnDim;
    public double rx, ry, rz;

    // this run's skills (the collapse resets them)
    public final SkillSet skills = new SkillSet();
    /** SP bought with G, SP from cores and achievements. */
    public int spBought, spBonus;
    /** Achievements done this run (bit per Achievement). */
    public int achievements;
    public int crits, golds, anchorsBroken, mvps, weakHits;
    public boolean respecUsed;

    // this run's tools (the collapse resets them): bits of Tool, power and cooldown levels
    public long tools;
    public final int[] toolPower = new int[Tool.values().length];
    /** Each tool's own tree (ToolTree), kept through the collapse: ranks, index = ToolTree.index. */
    public final byte[] toolTree = new byte[Tool.values().length * ToolTree.NODES];
    /** T21: +5% power per tool skill used this run (max 10). */
    public int toolStacks;

    // relics (kept forever): bits of Relic, RP from true cores
    public long relics;
    public int rpBonus;

    // pets (kept forever, v0.6): the pets, the eggs (the first ones are warmed), the ones out, the pet tree and its BP
    public final java.util.List<com.dragon.drill.game.pet.Pet> pets = new java.util.ArrayList<>();
    public final java.util.List<com.dragon.drill.game.pet.Pet.Egg> eggs = new java.util.ArrayList<>();
    public final java.util.List<Integer> petsOut = new java.util.ArrayList<>();
    public final byte[] petTree = new byte[com.dragon.drill.game.pet.PetNode.values().length];
    public int bpEarned, nextPetId = 1, eggsSinceHigh;
    public long speciesSeen;
    // pets, not saved
    public final java.util.Map<Integer, Long> petTechAt = new java.util.HashMap<>();
    public long petCritUntil, comboLockUntil, praiseUntil;
    public double petExpCarry;
    public boolean petDirty = true, petVisualsDirty = true;

    // not saved
    public BigNum earnedThisSecond = BigNum.ZERO;
    public int combo;
    public long lastHitTick = -1000, lastSwingTick = -1000;
    public double swingTokens = 1;
    public BlockPos[] drillTargets = new BlockPos[0];
    public int drillHits;
    public BlockPos lastHitPos;
    public BlockPos weakPos;
    public long weakUntil, nextWeak;
    /** Skill timers (game ticks). */
    public long critBoostUntil, gBoostUntil, unitBoostUntil, feverPenaltyUntil, handOfGodUntil, drillBoostUntil;
    public long lastUnit;
    public long glideReadyAt;
    /** Tools: when each is ready again (game ticks), TNT charges, the fishing line, the last cast (for the co-op bonus). */
    public final long[] toolReadyAt = new long[Tool.values().length];
    public int tntCharges = Tool.TNT_CHARGES;
    public long tntNextCharge, rodBiteAt = -1, toolCritUntil, toolSpeedUntil;
    public BigNum lastCastTotal = BigNum.ZERO;
    public long lastCastTick = -1000;
    public int lastCastTool = -1;

    public PlayerState(UUID id) {
        this.id = id;
    }

    public int level(Upgrade u) {
        return levels[u.ordinal()];
    }

    public int totalLevels() {
        int n = 0;
        for (int l : levels) n += l;
        return n;
    }

    /** SP left to spend. */
    public int spAvailable(long maxDepthRun) {
        return Balance.depthSkillPoints(maxDepthRun) + spBought + spBonus + (has(Relic.L01) ? 5 : 0) + (has(Relic.L04) ? 10 : 0)
                - skills.spent();
    }

    public com.dragon.drill.game.pet.Pet pet(int id) {
        for (com.dragon.drill.game.pet.Pet p : pets) if (p.id == id) return p;
        return null;
    }

    public boolean owns(Tool t) {
        return (tools & t.bit()) != 0;
    }

    public boolean has(Relic r) {
        return r.in(relics);
    }

    /** RP left to spend (everyone gets the same RP from collapses; cores can add more). */
    public int rpAvailable(int rpTotal) {
        return rpTotal + rpBonus - Relic.spent(relics);
    }

    /** Back to zero (collapse). */
    public void resetRun() {
        g = BigNum.ZERO;
        java.util.Arrays.fill(levels, 0);
        rate = BigNum.ZERO;
        offlineRate = BigNum.ZERO;
        earnedThisSecond = BigNum.ZERO;
        combo = 0;
        drillTargets = new BlockPos[0];
        skills.clear();
        spBought = spBonus = 0;
        achievements = 0;
        crits = golds = anchorsBroken = mvps = weakHits = 0;
        respecUsed = false;
        tools = 0;
        java.util.Arrays.fill(toolPower, 0);
        java.util.Arrays.fill(toolReadyAt, 0);
        toolStacks = 0;
        tntCharges = Tool.TNT_CHARGES;
        rodBiteAt = -1;
        if (has(Relic.L05)) levels[Upgrade.RANGE.ordinal()] = 1;
        critBoostUntil = gBoostUntil = unitBoostUntil = feverPenaltyUntil = handOfGodUntil = drillBoostUntil = 0;
        lastUnit = 0;
        weakPos = null;
    }

    CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putString("name", name);
        t.put("g", g.save());
        t.putIntArray("levels", levels);
        t.put("rate", rate.save());
        t.put("offlineRate", offlineRate.save());
        t.putLong("lastSeen", lastSeenMs);
        t.putBoolean("gotPick", gotPick);
        if (returnDim != null) {
            t.putString("returnDim", returnDim);
            t.putDouble("rx", rx);
            t.putDouble("ry", ry);
            t.putDouble("rz", rz);
        }
        t.putByteArray("skillRanks", skills.toArray());
        t.putInt("spBought", spBought);
        t.putInt("spBonus", spBonus);
        t.putInt("achievements", achievements);
        t.putIntArray("counters", new int[]{crits, golds, anchorsBroken, mvps, weakHits});
        t.putBoolean("respecUsed", respecUsed);
        t.putLong("relics", relics);
        t.putInt("rpBonus", rpBonus);
        t.putLong("tools", tools);
        t.putIntArray("toolPower", toolPower);
        t.putByteArray("toolTree", toolTree);
        t.putInt("toolStacks", toolStacks);
        net.minecraft.nbt.ListTag pl = new net.minecraft.nbt.ListTag();
        for (com.dragon.drill.game.pet.Pet p : pets) pl.add(p.save());
        t.put("pets", pl);
        net.minecraft.nbt.ListTag el = new net.minecraft.nbt.ListTag();
        for (com.dragon.drill.game.pet.Pet.Egg e : eggs) el.add(e.save());
        t.put("eggs", el);
        t.putIntArray("petsOut", petsOut.stream().mapToInt(Integer::intValue).toArray());
        t.putByteArray("petTree", petTree);
        t.putIntArray("petNums", new int[]{bpEarned, nextPetId, eggsSinceHigh});
        t.putLong("speciesSeen", speciesSeen);
        return t;
    }

    /** Tests: save and load again. */
    public static PlayerState reloadForTests(PlayerState s) {
        return load(s.id, s.save());
    }

    static PlayerState load(UUID id, CompoundTag t) {
        PlayerState s = new PlayerState(id);
        s.name = t.getString("name");
        s.g = BigNum.load(t.getCompound("g"));
        int[] lv = t.getIntArray("levels");
        System.arraycopy(lv, 0, s.levels, 0, Math.min(lv.length, s.levels.length));
        s.rate = BigNum.load(t.getCompound("rate"));
        s.offlineRate = BigNum.load(t.getCompound("offlineRate"));
        s.lastSeenMs = t.getLong("lastSeen");
        s.gotPick = t.getBoolean("gotPick");
        if (t.contains("returnDim")) {
            s.returnDim = t.getString("returnDim");
            s.rx = t.getDouble("rx");
            s.ry = t.getDouble("ry");
            s.rz = t.getDouble("rz");
        }
        if (t.contains("skillRanks")) s.skills.set(t.getByteArray("skillRanks"));
        else s.skills.setBits(t.getLongArray("skills"));
        s.spBought = t.getInt("spBought");
        s.spBonus = t.getInt("spBonus");
        s.achievements = t.getInt("achievements");
        int[] c = t.getIntArray("counters");
        if (c.length >= 4) {
            s.crits = c[0];
            s.golds = c[1];
            s.anchorsBroken = c[2];
            s.mvps = c[3];
            if (c.length >= 5) s.weakHits = c[4];
        }
        s.respecUsed = t.getBoolean("respecUsed");
        s.relics = t.getLong("relics");
        s.rpBonus = t.getInt("rpBonus");
        s.tools = t.getLong("tools");
        int[] tp = t.getIntArray("toolPower");
        System.arraycopy(tp, 0, s.toolPower, 0, Math.min(tp.length, s.toolPower.length));
        byte[] tt = t.getByteArray("toolTree");
        System.arraycopy(tt, 0, s.toolTree, 0, Math.min(tt.length, s.toolTree.length));
        s.toolStacks = t.getInt("toolStacks");
        for (net.minecraft.nbt.Tag x : t.getList("pets", 10)) {
            com.dragon.drill.game.pet.Pet p = com.dragon.drill.game.pet.Pet.load((CompoundTag) x);
            if (p != null) s.pets.add(p);
        }
        for (net.minecraft.nbt.Tag x : t.getList("eggs", 10)) s.eggs.add(com.dragon.drill.game.pet.Pet.Egg.load((CompoundTag) x));
        for (int pid : t.getIntArray("petsOut")) if (s.pet(pid) != null) s.petsOut.add(pid);
        byte[] ptr = t.getByteArray("petTree");
        System.arraycopy(ptr, 0, s.petTree, 0, Math.min(ptr.length, s.petTree.length));
        int[] pn = t.getIntArray("petNums");
        if (pn.length >= 3) {
            s.bpEarned = pn[0];
            s.nextPetId = Math.max(1, pn[1]);
            s.eggsSinceHigh = pn[2];
        }
        s.speciesSeen = t.getLong("speciesSeen");
        s.lastUnit = s.g.unitIndex();
        return s;
    }
}
