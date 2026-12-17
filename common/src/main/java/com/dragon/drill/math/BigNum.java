package com.dragon.drill.math;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

import java.util.Locale;

/**
 * Huge non-negative number: mantissa (1 &lt;= m &lt; 10, or 0) times 10^exponent. Like break_infinity: plenty of
 * precision for an incremental game and no 1e308 ceiling. Immutable. Results below zero are clamped to zero.
 */
public final class BigNum implements Comparable<BigNum> {
    public static final BigNum ZERO = new BigNum(0, 0);
    public static final BigNum ONE = new BigNum(1, 0);

    /** Names of 1e3, 1e6, ...; after them come aa, ab, ... zz, then scientific notation. */
    private static final String[] UNITS = {"", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc"};

    private final double m;
    private final long e;

    private BigNum(double m, long e) {
        this.m = m;
        this.e = e;
    }

    private static BigNum norm(double m, long e) {
        if (!(m > 0) || Double.isNaN(m)) return ZERO;   // also clamps negatives
        if (Double.isInfinite(m)) return ofLog10(Double.MAX_VALUE);
        int k = (int) Math.floor(Math.log10(m));
        m /= Math.pow(10, k);
        e += k;
        if (m >= 10) { m /= 10; e++; }      // rounding at the edges
        if (m < 1) { m *= 10; e--; }
        return new BigNum(m, e);
    }

    public static BigNum of(double v) {
        return norm(v, 0);
    }

    /** 10^l. */
    public static BigNum ofLog10(double l) {
        if (Double.isNaN(l) || l == Double.NEGATIVE_INFINITY) return ZERO;
        double f = Math.floor(l);
        return norm(Math.pow(10, l - f), (long) f);
    }

    /** Parses "123", "1.5e40" or "2.5M"-style text (commands). */
    public static BigNum parse(String s) {
        s = s.trim();
        int i = s.toLowerCase(Locale.ROOT).indexOf('e');
        if (i > 0) return norm(Double.parseDouble(s.substring(0, i)), Long.parseLong(s.substring(i + 1)));
        for (int u = UNITS.length - 1; u > 0; u--) {
            if (s.endsWith(UNITS[u])) return of(Double.parseDouble(s.substring(0, s.length() - UNITS[u].length()))).mul(ofLog10(3.0 * u));
        }
        return of(Double.parseDouble(s));
    }

    public boolean isZero() {
        return m == 0;
    }

    public double mantissa() {
        return m;
    }

    public long exponent() {
        return e;
    }

    public BigNum add(BigNum o) {
        if (o.m == 0) return this;
        if (m == 0) return o;
        if (e >= o.e) {
            long d = e - o.e;
            return d > 17 ? this : norm(m + o.m / Math.pow(10, d), e);
        }
        long d = o.e - e;
        return d > 17 ? o : norm(o.m + m / Math.pow(10, d), o.e);
    }

    /** this - o, never below zero. */
    public BigNum sub(BigNum o) {
        if (o.m == 0) return this;
        if (compareTo(o) <= 0) return ZERO;
        long d = e - o.e;
        return d > 17 ? this : norm(m - o.m / Math.pow(10, d), e);
    }

    public BigNum mul(BigNum o) {
        if (m == 0 || o.m == 0) return ZERO;
        return norm(m * o.m, e + o.e);
    }

    public BigNum mul(double d) {
        if (m == 0 || !(d > 0)) return ZERO;
        return norm(m * d, e);
    }

    public BigNum div(BigNum o) {
        if (o.m == 0) return ZERO;
        if (m == 0) return ZERO;
        return norm(m / o.m, e - o.e);
    }

    public BigNum max(BigNum o) {
        return compareTo(o) >= 0 ? this : o;
    }

    public BigNum min(BigNum o) {
        return compareTo(o) <= 0 ? this : o;
    }

    /** log10 of the value (-infinity for zero). */
    public double log10() {
        return m == 0 ? Double.NEGATIVE_INFINITY : e + Math.log10(m);
    }

    /** As a double (infinity when it doesn't fit). */
    public double toDouble() {
        if (m == 0) return 0;
        if (e > 308) return Double.POSITIVE_INFINITY;
        if (e < -320) return 0;
        return m * Math.pow(10, e);
    }

    public boolean gte(BigNum o) {
        return compareTo(o) >= 0;
    }

    @Override
    public int compareTo(BigNum o) {
        if (m == 0) return o.m == 0 ? 0 : -1;
        if (o.m == 0) return 1;
        if (e != o.e) return e < o.e ? -1 : 1;
        return Double.compare(m, o.m);
    }

    /** Index of the unit (0 = below 1000, 1 = K, 2 = M, ...). Used for "new unit" fanfares. */
    public long unitIndex() {
        return m == 0 || e < 3 ? 0 : e / 3;
    }

    /** "999", "1.23K", "45.6M", "789aa", "1.23e2100". */
    public String format() {
        if (m == 0) return "0";
        if (e < 3) {
            double v = toDouble();
            if (v < 100 && v != Math.floor(v)) return String.format(Locale.ROOT, "%.1f", v);
            return Long.toString((long) Math.floor(v));
        }
        long u = e / 3;
        double mant = m * Math.pow(10, e % 3);
        String unit = unitName(u);
        if (unit == null) return String.format(Locale.ROOT, "%.2fe%d", m, e);
        String num = mant < 10 ? String.format(Locale.ROOT, "%.2f", mant)
                : mant < 100 ? String.format(Locale.ROOT, "%.1f", mant) : String.format(Locale.ROOT, "%.0f", Math.floor(mant));
        return num + unit;
    }

    private static String unitName(long u) {
        if (u < UNITS.length) return UNITS[(int) u];
        long k = u - UNITS.length;
        if (k >= 26 * 26) return null;
        return "" + (char) ('a' + k / 26) + (char) ('a' + k % 26);
    }

    // ------------------------------------------------------------ saving / network

    public void write(FriendlyByteBuf buf) {
        buf.writeDouble(m);
        buf.writeVarLong(e);
    }

    public static BigNum read(FriendlyByteBuf buf) {
        double m = buf.readDouble();
        long e = buf.readVarLong();
        return m == 0 ? ZERO : new BigNum(m, e);
    }

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        t.putDouble("m", m);
        t.putLong("e", e);
        return t;
    }

    public static BigNum load(CompoundTag t) {
        return norm(t.getDouble("m"), t.getLong("e"));
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof BigNum b && b.m == m && (m == 0 || b.e == e);
    }

    @Override
    public int hashCode() {
        return m == 0 ? 0 : Double.hashCode(m) * 31 + Long.hashCode(e);
    }

    @Override
    public String toString() {
        return format();
    }
}
