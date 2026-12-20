package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;

/**
 * All the numbers of the game in one place (tuned with tools/BalanceSim.java: keep both in sync; DESIGN.md §4, §10).
 * Used on both sides: the client shows costs and effects with the same formulas.
 */
public final class Balance {
    private Balance() {}

    // ------------------------------------------------------------ pit geometry
    /** Pit radius: 33x33 at the start of a run, 65x65 from depth 20, 129x129 with the relic (later). */
    public static final int RADIUS_START = 16, RADIUS_WIDE = 32, RADIUS_MEGA = 64;
    public static final int EXPAND_DEPTH = 20;
    /**
     * Layers below the current floor that already exist as real blocks (v0.5.1: 3 -> 20, so wide / deep hits and tools
     * no longer leave you falling through to nothing).
     */
    public static final int LOOKAHEAD = 20;
    /** The first layers under the floor are real; deeper ones are drafts (rolled again when they come this near). */
    public static final int REAL_AHEAD = 5;
    /** Floor of depth 0; the pit loops back here after SEGMENT layers (the world isn't infinitely deep). */
    public static final int Y_TOP = 250;
    public static final int SEGMENT = 290;   // floors at y 250 .. -39
    /** At most this many layers break per second (the blocks have to keep up). */
    public static final int LAYER_BREAK_COOLDOWN_TICKS = 10;
    /** Real block changes per tick (the logic is instant; the world follows like a ripple). */
    public static final int BLOCKS_PER_TICK = 1500;
    /** Block changes a tick for the background work (draft layers far below, clearing old layers), at least BACKGROUND_MIN. */
    public static final int BLOCKS_TOTAL_PER_TICK = 2000, BACKGROUND_MIN = 400;

    /** A layer falls when this share of it is broken (the rest crumbles at once and is paid out). */
    public static double breakRatio(int radius) {
        return radius >= RADIUS_MEGA ? 0.55 : radius >= RADIUS_WIDE ? 0.65 : 0.70;
    }

    public static final double LAYER_BREAK_BONUS = 1.25;
    /** Anchors (seal pillars) per layer; breaking them all also drops the layer. */
    public static int anchors(int radius) {
        return radius >= RADIUS_MEGA ? 8 : radius >= RADIUS_WIDE ? 4 : 0;
    }

    public static final double ANCHOR_HP = 10, ANCHOR_VALUE = 10;
    /** All anchors broken within this many ticks: "sync collapse" (layer payout x3). */
    public static final int SYNC_TICKS = 100;
    public static final double SYNC_MULT = 3;
    /** Every 10th layer has a 3x3 core (boss rock) in the middle that must be broken before the layer falls. */
    public static final double CORE_HP = 25, CORE_LAYER_HP = 0.5;

    // ------------------------------------------------------------ sectors (3x3 grid per layer)
    public static final int S_NORMAL = 0, S_RICH = 1, S_HARD = 2, S_RESONANT = 3, S_UNSTABLE = 4, S_VOIDZONE = 5;
    static final double[] SECTOR_WEIGHT = {50, 12, 12, 8, 10, 8};
    public static final double[] SECTOR_HP = {1, 1, 4, 1, 0.25, 1};
    public static final double[] SECTOR_VALUE = {1, 3, 8, 1, 1, 1};
    /** Each broken resonant block lowers the HP of the rest of the layer by this much (up to the cap). */
    public static final double RESONANCE_STEP = 0.015, RESONANCE_CAP = 0.40;
    public static final int VOIDZONE_COMBO_TICKS = 9;
    public static final double VOIDZONE_CRIT = 0.25, HARD_FEVER = 2.5;

    // ------------------------------------------------------------ mining
    /** 5 swings a second (one every 4 ticks) while the attack key is held; skills change the rate. */
    public static final double SWINGS_PER_TICK = 0.25;
    public static final int COMBO_WINDOW_TICKS = 15;
    public static final double CRIT_MULT = 5, SUPER_CRIT_CHANCE = 0.005, SUPER_CRIT_MULT = 25;
    public static final int CHAIN_MAX = 3;
    /**
     * Range tiers: 1, 3x1, 3x3, 5x5, 9x9, 17x17, the whole layer, 2 layers. The pit size gives a base tier
     * (3x3 at 33x33, 5x5 at 65x65, 9x9 at 129x129); the range upgrade adds to it.
     */
    public static final int TIER_MAX = 7;
    public static final int RANGE_TIERS = 6;
    public static final int[] RANGE_UNLOCK = {20, 40, 70, 100, 150, 200};

    public static int baseTier(int radius) {
        return radius >= RADIUS_MEGA ? 4 : radius >= RADIUS_WIDE ? 3 : 2;
    }

    /** Weak point: a glowing block near you every few seconds; hit it in time for a sure x10. */
    public static final int WEAK_MIN_TICKS = 60, WEAK_MAX_TICKS = 100, WEAK_LIFE_TICKS = 30;
    public static final double WEAK_MULT = 10, WEAK_FEVER = 0.03;

    // curve: d^0.6 scaled so that depth 100 is growth^100 (steep early, gentler later)
    private static final double LOG_HP = Math.log10(1.21), LOG_VALUE = Math.log10(1.15);
    private static final double LOG2 = Math.log10(2);

    public static double curve(long depth) {
        return Math.pow(depth, 0.6) * Math.pow(100, 0.4);
    }

    /** max(1, players in the pit)^0.95: more players are a bit faster, not n times faster. */
    public static double crowd(int players) {
        return Math.pow(Math.max(1, players), 0.95);
    }

    public static BigNum hp(long depth, double crowd) {
        return BigNum.ofLog10(curve(depth) * LOG_HP + Math.log10(crowd));
    }

    public static BigNum value(long depth, double crowd) {
        return BigNum.ofLog10(curve(depth) * LOG_VALUE + Math.log10(crowd));
    }

    /** x2 (or more with a skill) every 25 levels. */
    private static double milestones(int lv, double mult) {
        return (lv / 25) * Math.log10(mult);
    }

    public static BigNum power(int lv, double milestone) {
        return BigNum.ofLog10(Math.log10(1 + lv) + milestones(lv, milestone));
    }

    public static BigNum power(int lv) {
        return power(lv, 2);
    }

    public static BigNum valueMult(int lv, double milestone) {
        return BigNum.ofLog10(Math.log10(1 + 0.1 * lv) + milestones(lv, milestone));
    }

    public static BigNum valueMult(int lv) {
        return valueMult(lv, 2);
    }

    /** Drill damage per second, before the power upgrade. */
    public static BigNum drillBase(int drillLv) {
        if (drillLv <= 0) return BigNum.ZERO;
        return BigNum.ofLog10(Math.log10(0.5 * drillLv) + milestones(drillLv, 2));
    }

    public static BigNum drillDps(int drillLv, int powerLv) {
        return drillBase(drillLv).mul(power(powerLv));
    }

    public static int comboCap(int lv) {
        return 50 + 10 * lv;
    }

    public static double critChance(int lv) {
        return 0.05 + 0.02 * lv;
    }

    public static double chainChance(int lv) {
        return 0.10 + 0.04 * lv;
    }

    public static int rangeTiersUnlocked(long maxDepthThisRun) {
        int n = 0;
        for (int d : RANGE_UNLOCK) if (maxDepthThisRun >= d) n++;
        return n;
    }

    // ------------------------------------------------------------ fever
    public static final int FEVER_TICKS = 200;
    public static final double FEVER_MULT = 10;

    public static double feverNeed(int players) {
        return 300 * Math.pow(Math.max(1, players), 0.95);
    }

    // ------------------------------------------------------------ jackpots
    public static final double GOLD_CHANCE = 1.0 / 300, GOLD_MULT = 30;
    public static final double DIAMOND_LAYER_CHANCE = 1.0 / 40, DIAMOND_SECONDS = 30, DIAMOND_MIN_MULT = 200;
    public static final double VOID_LAYER_CHANCE = 1.0 / 20000, VOID_SECONDS = 1800, VOID_MIN_MULT = 1e5;
    public static final int DIAMOND_PITY_DEPTH = 12;
    public static final long DIAMOND_PITY_TICKS = 20 * 60 * 10;
    public static final double SHARE = 0.10;
    public static final double RATE_SECONDS = 30;

    // ------------------------------------------------------------ skill points
    /** +1 per 5 depth, +1 more per 10, +5 at depth 50 (35 by depth 100). */
    public static int depthSkillPoints(long maxDepthRun) {
        return (int) (maxDepthRun / 5 + maxDepthRun / 10 + (maxDepthRun >= 50 ? 5 : 0));
    }

    /** G cost of the k-th skill point bought this run. */
    public static BigNum skillPointCost(int k) {
        return BigNum.ofLog10(4 + k * Math.log10(4.5));
    }

    // ------------------------------------------------------------ prestige / offline
    public static long prestigeRequirement(int prestiges) {
        return Math.min(150, 100 + 25L * prestiges);
    }

    public static int relicsFor(long maxDepth) {
        return (int) Math.floor(Math.pow(maxDepth / 50.0, 2));
    }

    public static double relicMult(int relics) {
        return relicMult(relics, false);
    }

    /** With the Relic Resonance relic: +0.6 per relic. */
    public static double relicMult(int relics, boolean resonance) {
        return (1 + (resonance ? 0.6 : 0.5) * relics) * Math.pow(1.06, relics);
    }

    /** RP for a collapse: 3, +1 per 25 depth past 100. */
    public static int rpFor(long maxDepth) {
        return 3 + (int) Math.max(0, (maxDepth - 100) / 25);
    }

    // ------------------------------------------------------------ phase 3: events, mega pit, true cores, glide
    public static final double EV_RUSH = 0.12, EV_METEOR = 0.10, EV_NEON = 0.08;
    public static final int EV_MIN_DEPTH = 5;
    public static final double RUSH_GOLD = 0.30;
    public static final int RUSH_DIAMONDS = 2;
    public static final int METEOR_INTERVAL = 80, METEOR_DELAY = 40, METEOR_RADIUS = 2;
    public static final double METEOR_HP = 3, METEOR_VALUE = 20, METEOR_FEVER = 0.2;
    public static final double NEON_GOLD = 3, NEON_VALUE = 1.5;
    public static final int MEGA_DEPTH = 60;
    public static final double MEGA_VALUE = 2;
    public static final int TRUE_CORE_FROM = 150, TRUE_CORE_EVERY = 50;
    public static final double TRUE_CORE_HP = 100;
    public static final int GLIDE_COOLDOWN = 80, PING_TICKS = 60;

    /** The pick's look (0 iron .. 5 void scythe): by the pickaxe upgrade, and never below what the collapses earned. */
    public static final int[] PICK_TIERS = {0, 30, 70, 120, 180, 250};

    public static int pickTier(int powerLv, int prestiges) {
        int t = 0;
        for (int i = 0; i < PICK_TIERS.length; i++) if (powerLv >= PICK_TIERS[i]) t = i;
        return Math.max(t, Math.min(3, prestiges));
    }

    public static final int VOTE_TICKS = 20 * 30;
    public static final int COLLAPSE_DELAY_TICKS = 200;
    public static final double OFFLINE_FRACTION = 0.5;
    public static final long OFFLINE_CAP_MS = 8L * 3600 * 1000;
}
