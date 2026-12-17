package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;

/** The upgrades bought with G (per player, reset by the collapse). cost = base * growth^level. */
public enum Upgrade {
    POWER("power", 5, 1.25, Integer.MAX_VALUE),
    VALUE("value", 20, 1.28, Integer.MAX_VALUE),
    DRILL("drill", 40, 1.27, Integer.MAX_VALUE),
    RANGE("range", 500, 30, Balance.RANGE_TIERS),
    CRIT("crit", 300, 1.7, 15),
    COMBO("combo", 500, 1.6, Integer.MAX_VALUE),
    CHAIN("chain", 800, 1.8, 10);

    public final String id;
    private final double logBase, logGrowth;
    private final int cap;

    Upgrade(String id, double base, double growth, int cap) {
        this.id = id;
        this.logBase = Math.log10(base);
        this.logGrowth = Math.log10(growth);
        this.cap = cap;
    }

    public BigNum cost(int level) {
        return BigNum.ofLog10(logBase + level * logGrowth);
    }

    /** With a skill discount (costMult &lt; 1). */
    public BigNum cost(int level, double costMult) {
        return cost(level).mul(costMult);
    }

    /** Highest level that can be bought now (the range tiers unlock with the depth of this run). */
    public int maxLevel(long maxDepthThisRun) {
        return this == RANGE ? Math.min(cap, Balance.rangeTiersUnlocked(maxDepthThisRun)) : cap;
    }

    public boolean hasMilestones() {
        return this == POWER || this == VALUE || this == DRILL;
    }

    public static Upgrade byId(int ordinal) {
        Upgrade[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
