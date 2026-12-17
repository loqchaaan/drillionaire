package com.dragon.drill.game.skill;

/** Which skills a player has (a bit per Skill). */
public final class SkillSet {
    private final long[] bits = new long[2];

    public boolean has(Skill s) {
        return (bits[s.ordinal() >> 6] & (1L << (s.ordinal() & 63))) != 0;
    }

    public void add(Skill s) {
        bits[s.ordinal() >> 6] |= 1L << (s.ordinal() & 63);
    }

    public void clear() {
        bits[0] = bits[1] = 0;
    }

    public int count() {
        return Long.bitCount(bits[0]) + Long.bitCount(bits[1]);
    }

    public int spent() {
        int sp = 0;
        for (Skill s : Skill.values()) if (has(s)) sp += s.cost();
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

    /** Can this be taken now (not taken yet, a prerequisite taken, enough collapses)? SP isn't checked here. */
    public boolean canTake(Skill s, int prestiges) {
        if (has(s) || prestiges < s.minPrestiges()) return false;
        Skill[] pre = s.prereqs();
        if (pre.length == 0) return true;
        for (Skill p : pre) if (has(p)) return true;
        return false;
    }

    public long[] toArray() {
        return bits.clone();
    }

    public void set(long[] a) {
        bits[0] = a.length > 0 ? a[0] : 0;
        bits[1] = a.length > 1 ? a[1] : 0;
    }
}
