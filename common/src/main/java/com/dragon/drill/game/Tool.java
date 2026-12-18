package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;

/**
 * The tools (v0.5): digging skills with a cooldown, held like the pick (left-click still digs, right-click is the
 * skill). Unlocked by the depth of this run, bought with G, reset by the collapse like the upgrades (DESIGN.md §0.8).
 * mult: damage per block as a multiple of one swing (with the swing's combo / fever / relic multipliers).
 */
public enum Tool {
    SHOVEL("shovel", 5, 20, 15, "大地ならし", "Earthsweep"),
    AXE("axe", 15, 30, 40, "大断層", "Great Fault"),
    TNT("tnt", 25, 15, 30, "発破", "Blasting"),
    HAMMER("hammer", 35, 40, 25, "震天撃", "Skyquake"),
    BOW("bow", 45, 45, 50, "流星の矢", "Meteor Arrows"),
    TRIDENT("trident", 55, 50, 70, "雷霆", "Thunderclap"),
    ROD("rod", 65, 60, 0, "深淵釣り", "Abyss Fishing"),
    SWORD("sword", 80, 90, 200, "聖剣", "Dawnblade");

    public final String id;
    public final int unlockDepth, cooldownSeconds;
    public final double mult;
    public final String skillJa, skillEn;

    /** The G upgrade: power +25% a level (no cap). The cooldown and the rest are in the tool's own tree (ToolTree). */
    public static final int TNT_CHARGES = 3;
    /** Hammer / sword: ticks of holding for the full charge (the sword needs it, the hammer grows with it). */
    public static final int HAMMER_FULL = 60, SWORD_CHARGE = 40;
    /** Look tiers by power level (like the pick's 6 looks). */
    public static final int[] LOOK_TIERS = {0, 5, 12, 20, 32, 50};

    Tool(String id, int unlockDepth, int cooldownSeconds, double mult, String skillJa, String skillEn) {
        this.id = id;
        this.unlockDepth = unlockDepth;
        this.cooldownSeconds = cooldownSeconds;
        this.mult = mult;
        this.skillJa = skillJa;
        this.skillEn = skillEn;
    }

    public long bit() {
        return 1L << ordinal();
    }

    /** About 40 minutes of blocks at the depth it unlocks (one block's value x 4000). */
    public BigNum price() {
        return Balance.value(unlockDepth, 1).mul(4000);
    }

    public BigNum powerCost(int lv) {
        return price().mul(Math.pow(1.45, lv + 1) * 0.5);
    }

    public static int lookTier(int powerLv, int prestiges) {
        int t = 0;
        for (int i = 0; i < LOOK_TIERS.length; i++) if (powerLv >= LOOK_TIERS[i]) t = i;
        return Math.max(t, Math.min(2, prestiges));
    }

    public static Tool byId(int ordinal) {
        Tool[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
