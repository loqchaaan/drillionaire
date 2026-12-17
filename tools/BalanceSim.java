import java.util.*;

/**
 * Drillionaire balance simulator v0.2 (not part of the mod).
 *   java tools/BalanceSim.java [players] [minutes]        one detailed run (3 collapses)
 *   java tools/BalanceSim.java grid [players]             search block HP / value growth for the pacing goals
 * N identical players dig the shared pit, greedily buying the cheapest upgrade, and print when the dopamine events
 * happen. v0.2 pit: 33x33, 65x65 from depth 20; a layer breaks at 70% / 65% broken (the rest is paid out x1.25);
 * the base range grows with the pit (3x3 at 33, 5x5 at 65). Skill points: +1 per 5 depth, +1 more per 10, +5 at 50,
 * each spent point counted as +12% power and +12% value (a rough average of the tree).
 * Numbers use double here (the sim stays far below 1e308); the mod itself uses BigNum.
 *
 * Keep the constants in sync with common/.../Balance.java.
 */
public class BalanceSim {
    static final double SWINGS_PER_SEC = 5;
    static double HP_GROWTH = 1.21, VALUE_GROWTH = 1.15, GROWTH_ADD = 0.10, SKILL_STEP = 0.06;
    static final double LAYER_BREAK_BONUS = 1.25;
    static double crowd = 1;
    /** Curve exponent: d^P scaled so depth 100 is the same as growth^100. P below 1: steep early, gentler later. */
    static double P = 0.6;
    static double curve(int d) { return Math.pow(d, P) * Math.pow(100, 1 - P); }
    static double hp(int d) { return crowd * Math.pow(HP_GROWTH, curve(d)) * (has("L02") && d >= 1 && d <= 25 ? 0.6 : 1); }
    static double value(int d) {
        return crowd * Math.pow(VALUE_GROWTH, curve(d)) * (has("W06") && d >= 100 ? 1.5 : 1) * (radius() >= 64 ? 2 : 1);
    }

    // ---- relics owned (names of Relic nodes); see campaign()
    static Set<String> relicsOwned = new HashSet<>();
    static boolean has(String r) { return relicsOwned.contains(r); }
    static double RELIC_STEP = 0.5, RELIC_POW = 1.0;
    static int REQ_CAP = 1000;
    static boolean smart;
    static int lastSmartDepth;
    static double bestRate;
    static int startDepth = 0;

    // ---- pit size
    static int radius() { return has("W05") && maxDepth >= 60 ? 64 : maxDepth >= (has("W01") ? 10 : 20) ? 32 : 16; }
    static int layerBlocks() { int s = 2 * radius() + 1; return s * s; }
    static double breakRatio() { return radius() >= 64 ? 0.55 : radius() >= 32 ? 0.65 : 0.70; }
    static int baseTier() { return radius() >= 64 ? 4 : radius() >= 32 ? 3 : 2; }

    enum Up {
        POWER(5, 1.15), VALUE(20, 1.18), RANGE(500, 30), DRILL(40, 1.17), COMBO(500, 1.6), CRIT(300, 1.7), CHAIN(800, 1.8);
        double base, growth;
        Up(double b, double g) { base = b; growth = g; }
        double cost(int lv) {
            double g = growth + (this == POWER || this == VALUE || this == DRILL ? GROWTH_ADD : 0);
            return base * Math.pow(g, lv);
        }
    }
    /** Blocks hit by range tiers 0..7: 1, 3x1, 3x3, 5x5, 9x9, 17x17, whole layer, 2 layers. */
    static final int[] TIER_SIZE = {1, 3, 9, 25, 81, 289, 1 << 30, 1 << 30};
    static final int[] RANGE_UNLOCK = {20, 40, 70, 100, 150, 200};
    static int maxLv(Up u) {
        if (u == Up.RANGE) { int n = 0; for (int d : RANGE_UNLOCK) if (maxDepth >= d) n++; return n; }
        return u == Up.CRIT ? 15 : u == Up.CHAIN ? 10 : 100000;
    }

    static final class Player {
        int[] lv = new int[Up.values().length];
        double g, rate, earnedStep;
        int lastUnit = -1;
        double power() { int n = lv[Up.POWER.ordinal()]; return (1 + n) * Math.pow(2, n / 25) * skill(); }
        double valueMult() { int n = lv[Up.VALUE.ordinal()]; return (1 + 0.1 * n) * Math.pow(2, n / 25) * skill(); }
        int range() { int t = Math.min(TIER_SIZE.length - 1, baseTier() + lv[Up.RANGE.ordinal()]); return Math.min(TIER_SIZE[t], layerBlocks()); }
        double drillDps() { int n = lv[Up.DRILL.ordinal()]; return n == 0 ? 0 : 0.5 * n * Math.pow(2, n / 25); }
        double comboMult() { return 1 + 0.02 * (50 + 10 * lv[Up.COMBO.ordinal()]); }
        double critChance() { return 0.05 + 0.02 * lv[Up.CRIT.ordinal()]; }
        double chainChance() { return 0.10 + 0.04 * lv[Up.CHAIN.ordinal()]; }
    }

    static double skill() { return 1 + SKILL_STEP * skillPoints(); }
    static int skillPoints() { return maxDepth / 5 + maxDepth / 10 + (maxDepth >= 50 ? 5 : 0) + (has("L01") ? 5 : 0) + (has("L04") ? 10 : 0); }

    // ---- shared state
    static int depth, maxDepth, toBreak, brokenInLayer;
    static double groupDamage, feverFill, feverUntil, lastDiamond;
    static int fevers, diamondAt, voidAt;
    static boolean firstDiamond;
    static double relicMult = 1;
    static Random rnd;
    static List<String> log = new ArrayList<>();
    static List<Double> eventTimes = new ArrayList<>();
    static double[] reached = new double[1000];
    static boolean verbose = true;

    static void newLayer(double t) {
        toBreak = (int) Math.ceil(layerBlocks() * breakRatio());
        brokenInLayer = 0;
        boolean forced = (!firstDiamond && depth >= 12) || (firstDiamond && t - lastDiamond > 600);
        diamondAt = forced || rnd.nextDouble() < 1.0 / 40 ? 1 + rnd.nextInt(toBreak) : -1;
        voidAt = rnd.nextDouble() < 1.0 / 20000 ? 1 + rnd.nextInt(toBreak) : -1;
        if (diamondAt > 0) { firstDiamond = true; lastDiamond = t; }
    }

    static final String[] UNITS = {"", "K", "M", "B", "T", "Qa", "Qi", "Sx", "Sp", "Oc", "No", "Dc"};

    static String fmt(double v) {
        if (v < 1000) return String.format("%.0f", v);
        int u = (int) (Math.log10(v) / 3);
        if (u < UNITS.length) return String.format("%.2f%s", v / Math.pow(1000, u), UNITS[u]);
        return String.format("%.2fe%d", v / Math.pow(10, (int) Math.log10(v)), (int) Math.log10(v));
    }

    static void event(double t, String what, boolean loud) {
        if (!what.startsWith("SERVER FEVER") && !what.equals("gold")) eventTimes.add(t);
        if (loud && verbose) log.add(String.format("%7.1fs (%5.1f min)  %s", t, t / 60, what));
    }

    static void pay(double t, Player p, int pi, double v, double base) {
        p.g += v;
        p.earnedStep += base;
        int unit = p.g < 1000 ? 0 : (int) (Math.log10(p.g) / 3);
        if (unit > p.lastUnit) {
            if (p.lastUnit >= 0 && pi == 0) event(t, "unit -> " + (unit < UNITS.length ? UNITS[unit] : "e" + unit * 3), true);
            p.lastUnit = unit;
        }
    }

    static void share(double v, Player finder, List<Player> all) {
        for (Player o : all) if (o != finder) o.g += v * 0.10;
    }

    static void breakBlocks(double t, int n, Player p, int pi, List<Player> all, double mult) {
        for (int i = 0; i < n && toBreak > 0; i++) {
            double base = value(depth) * p.valueMult() * mult * relicMult;
            double v = base;
            if (toBreak == voidAt) { v = Math.max(base * 1e5, p.rate * 1800); event(t, "VOID CRYSTAL " + fmt(v), true); share(v, p, all); }
            else if (toBreak == diamondAt) { v = Math.max(base * 200, p.rate * 30); event(t, "DIAMOND VEIN " + fmt(v), pi == 0); share(v, p, all); }
            else if (rnd.nextDouble() < 1.0 / 300) { v *= 30; event(t, "gold", false); }
            toBreak--;
            brokenInLayer++;
            pay(t, p, pi, v, base);
        }
        if (toBreak <= 0) {
            // layer break: the rest falls at once, paid x1.25 (split by contribution; identical players: evenly)
            int rest = layerBlocks() - brokenInLayer;
            for (int i = 0; i < all.size(); i++) {
                Player q = all.get(i);
                double base = value(depth) * q.valueMult() * mult * relicMult * rest * LAYER_BREAK_BONUS / all.size();
                pay(t, q, i, base, base);
            }
            int rBefore = radius();
            depth++;
            if (depth > maxDepth) { maxDepth = depth; if (depth < reached.length) reached[depth] = t; }
            if (radius() > rBefore) event(t, "*** PIT EXPANDS to " + layerBlocks() + " blocks ***", true);
            newLayer(t);
            groupDamage = 0;
            if (depth % 50 == 0) event(t, "== depth band " + depth + " ==", true);
            else if (depth % 10 == 0) event(t, "depth " + depth, true);
            else if (depth % 5 == 0) event(t, "skill point (depth " + depth + ")", false);
        }
    }

    /** One swing (or drill hit) of damage dmg on up to `range` blocks (each target takes the full damage). */
    static void hit(double t, Player p, int pi, List<Player> all, double dmg, int range, double mult) {
        int remaining = range, guard = 0;
        while (remaining > 0 && guard++ < 64) {
            double h = hp(depth);
            int targets = Math.min(remaining, toBreak);
            groupDamage += dmg;
            if (groupDamage < h) return;
            groupDamage = 0;
            int extra = 0;
            double c = p.chainChance();
            for (int i = 0; i < Math.min(targets, 400); i++) for (int k = 0; k < 3 && rnd.nextDouble() < c; k++) extra++;
            breakBlocks(t, targets + extra, p, pi, all, mult);
            remaining -= targets;
        }
    }

    static void buy(double t, Player p, int pi) {
        boolean bought = true;
        while (bought) {
            bought = false;
            Up best = null;
            double bestCost = Double.MAX_VALUE;
            for (Up u : Up.values()) {
                int l = p.lv[u.ordinal()];
                if (l >= maxLv(u)) continue;
                double c = u.cost(l);
                if (c < bestCost) { bestCost = c; best = u; }
            }
            if (best != null && p.g >= bestCost) {
                p.g -= bestCost;
                int l = ++p.lv[best.ordinal()];
                bought = true;
                if (pi == 0) {
                    boolean milestone = (best == Up.POWER || best == Up.VALUE || best == Up.DRILL) && l % 25 == 0;
                    event(t, "buy " + best + " " + l + (milestone ? "  *** x2! ***" : ""), milestone || best == Up.RANGE || l == 1);
                }
            }
        }
    }

    static double run(int players, double seconds, int prestigeDepth) {
        depth = startDepth; maxDepth = startDepth; groupDamage = 0; feverFill = 0; feverUntil = -1; fevers = 0;
        firstDiamond = false; lastDiamond = 0;
        newLayer(0);
        Arrays.fill(reached, -1);
        List<Player> all = new ArrayList<>();
        for (int i = 0; i < players; i++) all.add(new Player());
        double dt = 1 / SWINGS_PER_SEC;
        double feverNeed = 300 * Math.pow(players, 0.95);
        crowd = Math.pow(players, 0.95);
        double t = 0, nextReport = 600;
        for (; t < seconds; t += dt) {
            boolean fever = t < feverUntil;
            double mult = fever ? 10 : 1;
            for (int pi = 0; pi < players; pi++) {
                Player p = all.get(pi);
                double dmg = p.power() * p.comboMult() * mult * relicMult;
                double r = rnd.nextDouble();
                if (r < 0.005) dmg *= 25;
                else if (r < p.critChance()) dmg *= 5;
                hit(t, p, pi, all, dmg, p.range(), mult);
                feverFill++;
                double drill = p.drillDps() * p.power() * dt * mult * relicMult;
                if (drill > 0) hit(t, p, pi, all, drill, 1, mult);
                buy(t, p, pi);
                p.rate += (p.earnedStep / dt - p.rate) * dt / 30;
                p.earnedStep = 0;
            }
            if (!fever && feverFill >= feverNeed) {
                feverFill = 0;
                feverUntil = t + 10;
                fevers++;
                event(t, "SERVER FEVER #" + fevers, fevers <= 3 || fevers % 10 == 0);
            }
            if (t >= nextReport && verbose) {
                Player p = all.get(0);
                log.add(String.format("   -- %3.0f min: depth %d, G %s, power %s, range %d, SP %d, fevers %d",
                        t / 60, depth, fmt(p.g), fmt(p.power()), p.range(), skillPoints(), fevers));
                nextReport += 600;
            }
            if (prestigeDepth > 0 && depth >= prestigeDepth) {
                if (!smart) {
                    event(t, "PRESTIGE available (depth " + depth + ")", true);
                    return t;
                }
                // smart: keep digging while the relics per minute still go up; stop when they drop 15% below the best
                if (depth != lastSmartDepth) {
                    lastSmartDepth = depth;
                    double r = (relics(maxDepth) + 2.0 * rpFor(maxDepth)) / Math.max(60, t);
                    bestRate = Math.max(bestRate, r);
                    if (r < 0.85 * bestRate) return t;
                }
            }
        }
        return t;
    }

    static String gaps(double end) {
        double[] edges = {0, 60, 300, 900, 1800, 3600, 7200};
        StringBuilder sb = new StringBuilder("gap(s):");
        for (int i = 0; i + 1 < edges.length; i++) {
            if (edges[i] >= end) break;
            double a = edges[i], b = Math.min(edges[i + 1], end);
            long n = eventTimes.stream().filter(x -> x >= a && x < b).count();
            sb.append(String.format(" %d-%dm=%s", (int) (a / 60), (int) (b / 60), n == 0 ? "-" : String.format("%.1f", (b - a) / n)));
        }
        return sb.toString();
    }

    static int relics(int maxDepth) { return (int) Math.floor(Math.pow(maxDepth / 50.0, 2)); }

    static String m(double s) { return s < 0 ? "  -  " : String.format("%5.1f", s / 60); }

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("grid")) { grid(args.length > 1 ? Integer.parseInt(args[1]) : 1); return; }
        if (args.length > 3) { RELIC_POW = Double.parseDouble(args[3]); }
        if (args.length > 4) { REQ_CAP = Integer.parseInt(args[4]); }
        if (args.length > 0 && args[0].equals("campaign")) { campaign(args.length > 1 ? Integer.parseInt(args[1]) : 1, args.length > 2 ? Integer.parseInt(args[2]) : 8); return; }
        int players = args.length > 0 ? Integer.parseInt(args[0]) : 1;
        double minutes = args.length > 1 ? Double.parseDouble(args[1]) : 180;
        System.out.println("=== " + players + " player(s), HP x" + HP_GROWTH + ", value x" + VALUE_GROWTH + ", +" + GROWTH_ADD + " ===");
        double total = 0;
        relicMult = 1;
        for (int run = 1; run <= 3; run++) {
            rnd = new Random(42 + run);
            log.clear();
            eventTimes.clear();
            double t = run(players, minutes * 60, 100 + 25 * (run - 1));
            boolean done = depth >= 100 + 25 * (run - 1);
            log.stream().limit(run == 1 ? 90 : 30).forEach(System.out::println);
            System.out.println("   " + gaps(t));
            int r = relics(maxDepth);
            total += r;
            System.out.printf("run %d: %s after %.1f min (depth 10/25/50 at %s/%s/%s min), relics +%d (total %.0f)%n%n",
                    run, done ? "PRESTIGE" : "timeout", t / 60, m(reached[10]), m(reached[25]), m(reached[50]), r, total);
            relicMult = 1 + 0.5 * total;
            if (!done) break;
        }
    }

    static void grid(int players) {
        verbose = false;
        double[] target = {3, 8, 18, 50, 35};   // (silence counts most: no long plateaus)   // minutes: depth 10, 25, 50, 100, then run 2 to depth 125
        record Row(double score, String line) {}
        List<Row> rows = new ArrayList<>();
        for (double hg = 1.18; hg <= 1.401; hg += 0.02) {
            for (double vg = hg - 0.08; vg <= hg + 0.001; vg += 0.02) {
                for (double ga : new double[]{0, 0.03, 0.06, 0.10}) for (double pp : new double[]{1, 0.9, 0.8, 0.7, 0.6}) {
                    P = pp;
                    GROWTH_ADD = ga; HP_GROWTH = hg; VALUE_GROWTH = vg;
                    relicMult = 1;
                    rnd = new Random(7);
                    eventTimes.clear();
                    double t1 = run(players, 3 * 3600, 100);
                    double[] r1 = reached.clone();
                    int md = maxDepth;
                    double silence = 0, prev = 0;
                    for (double x : eventTimes) { silence = Math.max(silence, x - prev); prev = x; }
                    silence = Math.max(silence, t1 - prev);
                    long early = eventTimes.stream().filter(x -> x < 900).count();
                    double gap = 900.0 / Math.max(1, early);
                    double t2 = -1;
                    if (md >= 100) {
                        relicMult = 1 + 0.5 * relics(md);
                        rnd = new Random(8);
                        double t = run(players, 3 * 3600, 125);
                        if (depth >= 125) t2 = t;
                    }
                    double[] got = {r1[10], r1[25], r1[50], r1[100], t2};
                    double score = 0;
                    for (int i = 0; i < 5; i++) {
                        double a = got[i] < 0 ? 400 * 60 : got[i];
                        double l = Math.log(a / 60 / target[i]);
                        score += l * l;
                    }
                    if (gap > 15) score += Math.pow(Math.log(gap / 15), 2);
                    if (silence > 90) score += 2 * Math.pow(Math.log(silence / 90), 2);
                    rows.add(new Row(score, String.format("%.2f %.2f +%.2f p%.1f | %s %s %s %s | %s | gap %.1fs silence %4.0fs | score %.3f",
                            hg, vg, ga, pp, m(r1[10]), m(r1[25]), m(r1[50]), m(r1[100]), m(t2), gap, silence, score)));
                }
            }
        }
        rows.sort(Comparator.comparingDouble(Row::score));
        System.out.println("players " + players + "  hpG  valG  grow  |  d10   d25   d50  d100 | run2(125)");
        rows.stream().limit(15).forEach(r -> System.out.println("  " + r.line()));
    }

    // ---- campaign: several collapses in a row, buying relics with RP in a sensible order
    static final String[][] RELIC_ORDER = {
            {"L01", "1"}, {"X01", "1"}, {"W01", "1"}, {"L02", "2"}, {"W02", "2"}, {"L03", "2"}, {"X02", "2"}, {"L04", "3"},
            {"X03", "3"}, {"W03", "2"}, {"W04", "3"}, {"L05", "4"}, {"X04", "4"}, {"X05", "3"}, {"W05", "4"}, {"W06", "5"},
            {"L06", "6"}, {"X06", "6"}};
    static int RP_BASE = 3, RP_PER = 25, REQ_STEP = 25;

    static int rpFor(int maxDepth) { return RP_BASE + Math.max(0, (maxDepth - 100) / RP_PER); }

    static void campaign(int players, int runs) {
        relicsOwned.clear();
        int total = 0, rp = 0, best = 0, next = 0;
        relicMult = 1;
        double sum = 0;
        System.out.printf("=== campaign: %d player(s), relic +%.2f each, RP %d+1/%d, req +%d ===%n", players, RELIC_STEP, RP_BASE, RP_PER, REQ_STEP);
        for (int run = 1; run <= runs; run++) {
            int req = Math.min(REQ_CAP, 100 + REQ_STEP * (run - 1));
            startDepth = has("L06") ? best / 4 : 0;
            rnd = new Random(100 + run);
            log.clear();
            eventTimes.clear();
            verbose = false;
            smart = true;
            lastSmartDepth = -1;
            bestRate = 0;
            double t = run(players, 4 * 3600, req);
            smart = false;
            boolean done = depth >= req;
            System.out.printf("run %d: %s %5.1f min  (start %d, req %d, radius %d)  relics %d  owned %s%n", run,
                    done ? "collapse" : "TIMEOUT ", t / 60, startDepth, req, radius(), total, relicsOwned + " depth " + maxDepth);
            if (!done) break;
            sum += t;
            best = Math.max(best, maxDepth);
            total += relics(maxDepth);
            rp += rpFor(maxDepth);
            while (next < RELIC_ORDER.length && rp >= Integer.parseInt(RELIC_ORDER[next][1])) {
                rp -= Integer.parseInt(RELIC_ORDER[next][1]);
                relicsOwned.add(RELIC_ORDER[next][0]);
                next++;
            }
            relicMult = (1 + (has("X01") ? RELIC_STEP + 0.1 : RELIC_STEP) * total) * Math.pow(RELIC_POW, total);
        }
        System.out.printf("total %.0f min%n", sum / 60);
    }
}
