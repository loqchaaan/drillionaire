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

    // relics (kept forever): bits of Relic, RP from true cores
    public long relics;
    public int rpBonus;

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
    public long critBoostUntil, gBoostUntil, unitBoostUntil, feverPenaltyUntil, handOfGodUntil;
    public long lastUnit;
    public long glideReadyAt;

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
        if (has(Relic.L05)) levels[Upgrade.RANGE.ordinal()] = 1;
        critBoostUntil = gBoostUntil = unitBoostUntil = feverPenaltyUntil = handOfGodUntil = 0;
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
        t.putLongArray("skills", skills.toArray());
        t.putInt("spBought", spBought);
        t.putInt("spBonus", spBonus);
        t.putInt("achievements", achievements);
        t.putIntArray("counters", new int[]{crits, golds, anchorsBroken, mvps, weakHits});
        t.putBoolean("respecUsed", respecUsed);
        t.putLong("relics", relics);
        t.putInt("rpBonus", rpBonus);
        return t;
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
        s.skills.set(t.getLongArray("skills"));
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
        s.lastUnit = s.g.unitIndex();
        return s;
    }
}
