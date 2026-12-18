package com.dragon.drill.game.skill;

import static com.dragon.drill.game.skill.Skill.*;

/** Which skills a player has, and how many ranks of each (most nodes have 1 rank, ranked nodes 5). */
public final class SkillSet {
    private final byte[] ranks = new byte[Skill.values().length];

    public boolean has(Skill s) {
        return ranks[s.ordinal()] > 0;
    }

    public int rank(Skill s) {
        return ranks[s.ordinal()];
    }

    /** One more rank (no checks). */
    public void add(Skill s) {
        if (ranks[s.ordinal()] < s.maxRank()) ranks[s.ordinal()]++;
    }

    public void clear() {
        java.util.Arrays.fill(ranks, (byte) 0);
    }

    /** Nodes with at least one rank. */
    public int count() {
        int n = 0;
        for (byte r : ranks) if (r > 0) n++;
        return n;
    }

    public int spent() {
        int sp = 0;
        for (Skill s : Skill.values()) sp += s.cost() * ranks[s.ordinal()];
        return sp;
    }

    public int keystones() {
        int n = 0;
        for (Skill s : Skill.values()) if (s.keystone() && has(s)) n++;
        return n;
    }

    /** keystoneLimit: 1 (2 with the Dual Keystone relic). */
    public boolean canTake(Skill s, int prestiges, int keystoneLimit) {
        if (s.keystone() && keystones() >= keystoneLimit) return false;
        return canTake(s, prestiges);
    }

    /** Can one more rank be taken now (not maxed, a prerequisite taken, enough collapses)? SP isn't checked here. */
    public boolean canTake(Skill s, int prestiges) {
        if (rank(s) >= s.maxRank() || prestiges < s.minPrestiges()) return false;
        if (has(s)) return true;   // more ranks of a node you have
        Skill[] pre = s.prereqs();
        if (pre.length == 0) return true;
        for (Skill p : pre) if (has(p)) return true;
        return false;
    }

    public byte[] toArray() {
        return ranks.clone();
    }

    public void set(byte[] a) {
        clear();
        System.arraycopy(a, 0, ranks, 0, Math.min(a.length, ranks.length));
    }

    /** Old saves (v0.4 and before): one bit per skill. */
    public void setBits(long[] a) {
        clear();
        for (int i = 0; i < Math.min(128, ranks.length); i++) {
            if (i >> 6 < a.length && (a[i >> 6] & (1L << (i & 63))) != 0) ranks[i] = 1;
        }
    }

    // ------------------------------------------------------------ shared by the server and the client (upgrade screen)

    /** The x2 every 25 levels (E07, E18). */
    public double milestone() {
        return (has(E07) ? 2.4 : 2) + 0.04 * rank(E18);
    }

    /** Discount on G upgrades (E03, E14; drill: A03, A14). */
    public double costMult(boolean drill) {
        double m = (has(E03) ? 0.92 : 1) * (1 - 0.015 * rank(E14));
        if (drill) m *= (has(A03) ? 0.88 : 1) * (1 - 0.015 * rank(A14));
        return m;
    }
}
