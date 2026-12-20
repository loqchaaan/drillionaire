package com.dragon.drill.game;

import com.dragon.drill.content.DrillContent;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.BannerPacket;
import com.dragon.drill.network.EffectBatchPacket;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.SkillPacket;
import com.dragon.drill.network.ToolFxPacket;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

import static com.dragon.drill.game.skill.Skill.*;

/**
 * The tool skills (DESIGN.md §0.8, §0.9): right-click a tool in the pit. Most skills play out over a few ticks (a wave,
 * a crack running forward, a fuse, arrows falling), so each cast is a list of steps run by {@link #tick}. Every block a
 * skill breaks pays like a normal break (with the cast's G bonus); the caster sees the cast's total at the end.
 * Each tool's own tree (ToolTree) changes its numbers and shape: see the "tree" comments.
 */
public final class ToolSkills {
    /** One cast: who, which tool, the damage per block, the G / vein / anchor / chain bonuses, the G earned so far. */
    static final class Cast {
        final ServerLevel lvl;
        final AbyssData d;
        final ServerPlayer sp;
        final PlayerState s;
        final Tool tool;
        final BigNum dmg;
        double gMult, veinMult = 1, anchorMult = 1, chainBonus;
        BigNum total = BigNum.ZERO;
        int stepsLeft, blocks;

        Cast(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, Tool tool, BigNum dmg, double gMult) {
            this.lvl = lvl;
            this.d = d;
            this.sp = sp;
            this.s = s;
            this.tool = tool;
            this.dmg = dmg;
            this.gMult = gMult;
        }

        int tr(int n) {
            return ToolSkills.tr(s, tool, n);
        }

        boolean has(int n) {
            return tr(n) > 0;
        }
    }

    private record Step(long at, Cast cast, Runnable run, double tntX, double tntZ) {}

    private static final List<Step> PENDING = new ArrayList<>();
    /** Layers the sword cuts through (it used to be "all the prepared layers", 4 when there were 3 below the floor). */
    private static final int SWORD_DEPTH = 4;
    /** The cast whose blocks are breaking right now (its bonuses and total). */
    static Cast current;

    private ToolSkills() {}

    // ------------------------------------------------------------ numbers

    /** The rank of a node of a tool's own tree. */
    static int tr(PlayerState s, Tool t, int n) {
        return s.toolTree[ToolTree.index(t, n)];
    }

    /** Cooldown in ticks after a use. */
    static int cooldown(PlayerState s, Tool t, boolean fever) {
        var k = s.skills;
        double c = t.cooldownSeconds * 20.0 * (1 - 0.05 * tr(s, t, ToolTree.COOLDOWN)) * (k.has(T02) ? 0.92 : 1) * (1 - 0.02 * k.rank(T14));
        if (t == Tool.SWORD && k.has(T11)) c *= 0.4;
        if (fever) c *= 0.5;
        return Math.max(20, (int) c);
    }

    static int tntMax(PlayerState s) {
        return Tool.TNT_CHARGES + (s.skills.has(T06) ? 1 : 0) + tr(s, Tool.TNT, 6);
    }

    /** Ticks of holding the sword needs (tree: 1.2 s). */
    public static int swordCharge(byte[] tree) {
        return ToolTree.rank(tree, Tool.SWORD, 5) > 0 ? 24 : Tool.SWORD_CHARGE;
    }

    /** Ticks of holding for the hammer's full charge (T07, tree: -1 s each). */
    public static int hammerFull(byte[] tree, boolean t07) {
        return Math.max(20, (t07 ? 40 : Tool.HAMMER_FULL) - (ToolTree.rank(tree, Tool.HAMMER, 5) > 0 ? 20 : 0));
    }

    /** Damage per block: one swing (power, combo, fever, relics...) times the tool's multiplier and its upgrades. */
    private static BigNum damage(PlayerState s, AbyssData d, Tool t, long now, boolean fever) {
        var k = s.skills;
        double m = t.mult * (1 + 0.25 * s.toolPower[t.ordinal()]) * (k.has(T01) ? 1.25 : 1) * (1 + 0.08 * k.rank(T13))
                * (fever ? 1 + 0.1 * k.rank(T16) : 1) * (t == Tool.SWORD && k.has(T11) ? 3 : 1)
                * (tr(s, t, ToolTree.ROOT) > 0 ? 1.2 : 1) * (1 + 0.1 * tr(s, t, ToolTree.POWER)) * (1 + 0.2 * tr(s, t, ToolTree.MASTERY));
        return Balance.power(s.level(Upgrade.POWER), AbyssGame.milestone(s)).mul(AbyssGame.swingMultiplier(s, d, now, fever)).mul(m);
    }

    private static double gBase(PlayerState s, Tool t) {
        var k = s.skills;
        return (k.has(T03) ? 1.2 : 1) * (1 + 0.06 * k.rank(T15)) * (tr(s, t, ToolTree.PROFIT) > 0 ? 1.25 : 1);
    }

    /** AbyssGame.gMult: the G bonus of the cast that is breaking blocks now. */
    static double gBonus(PlayerState s) {
        return current != null && current.s == s ? current.gMult : 1;
    }

    /** AbyssGame.breakCell: veins broken by the cast (tree). */
    static double veinBonus(PlayerState s) {
        return current != null && current.s == s ? current.veinMult : 1;
    }

    /** AbyssGame.hitCell: anchors and cores hit by the cast (tree). */
    static double anchorBonus(PlayerState s) {
        return current != null && current.s == s ? current.anchorMult : 1;
    }

    /** AbyssGame.chain: extra chain chance for blocks the cast breaks (tree). */
    static double chainBonus(PlayerState s) {
        return current != null && current.s == s ? current.chainBonus : 0;
    }

    /** AbyssGame.earn: adds to the cast's total. */
    static void onEarn(PlayerState s, BigNum v) {
        if (current != null && current.s == s) current.total = current.total.add(v);
    }

    private static double feverNeed() {
        return Balance.feverNeed(Math.max(1, AbyssGame.team.n));
    }

    // ------------------------------------------------------------ use

    /** Right-click (or release, for the hammer and the sword: charge = ticks held). */
    public static void use(ServerPlayer sp, Tool t, int charge) {
        if (!AbyssGame.inAbyss(sp) || sp.isSpectator()) {
            sp.displayClientMessage(Component.translatable("drillionaire.tool.only_abyss"), true);
            return;
        }
        ServerLevel lvl = sp.serverLevel();
        AbyssData d = AbyssGame.data(sp.server);
        PlayerState s = d.player(sp.getUUID());
        long now = lvl.getGameTime();
        if (!s.owns(t)) {
            sp.displayClientMessage(Component.translatable("drillionaire.tool.not_owned"), true);
            return;
        }
        if (s.skills.has(T11) && t != Tool.SWORD) {
            sp.displayClientMessage(Component.translatable("drillionaire.tool.single_mind"), true);
            return;
        }
        Layer floor = d.floor();
        if (floor == null) return;
        if (AbyssGame.team == AbyssGame.Team.EMPTY) AbyssGame.team = AbyssGame.Team.of(d, lvl.players());
        if (t == Tool.TNT) {
            if (s.tntCharges <= 0) return;
        } else if (t == Tool.ROD) {
            if (s.rodBiteAt >= 0 && now <= s.rodBiteAt + 60) {
                reel(lvl, d, sp, s, now);
                return;
            }
            if (now < s.toolReadyAt[t.ordinal()]) return;
        } else if (now < s.toolReadyAt[t.ordinal()]) {
            return;
        }
        if (t == Tool.SWORD && charge < swordCharge(s.toolTree)) {
            sp.displayClientMessage(Component.translatable("drillionaire.tool.need_charge"), true);
            return;
        }
        if (t == Tool.ROD) {
            cast(lvl, d, sp, s, now);
            return;
        }
        boolean fever = AbyssGame.feverOn(d, now);
        Cast c = new Cast(lvl, d, sp, s, t, damage(s, d, t, now, fever), gBase(s, t));
        switch (t) {
            case SHOVEL -> c.veinMult = c.has(7) ? 2 : 1;
            case AXE -> {
                c.anchorMult = c.has(7) ? 3 : 1;
                c.chainBonus = c.has(8) ? 0.2 : 0;
            }
            case HAMMER -> c.anchorMult = c.has(8) ? 2 : 1;
            case BOW -> c.veinMult = c.has(8) ? 3 : 1;
            case TRIDENT -> c.veinMult = c.has(7) ? 2 : 1;
            case SWORD -> c.gMult *= c.has(7) ? 1.5 : 1;
            default -> {}
        }
        coop(lvl, d, c, now);
        switch (t) {
            case SHOVEL -> shovel(lvl, d, c, now);
            case AXE -> axe(lvl, d, c, now);
            case TNT -> tnt(lvl, d, c, now);
            case HAMMER -> hammer(lvl, d, c, now, charge);
            case BOW -> bow(lvl, d, c, now);
            case TRIDENT -> trident(lvl, d, c, now);
            case SWORD -> sword(lvl, d, c, now, fever);
            default -> {}
        }
        afterUse(lvl, d, sp, s, t, now, fever);
    }

    /** Cooldowns, TNT charges and the "on use" skills. */
    private static void afterUse(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, Tool t, long now, boolean fever) {
        var k = s.skills;
        if (t == Tool.TNT) {
            if (s.tntCharges >= tntMax(s)) s.tntNextCharge = now + cooldown(s, t, fever);
            s.tntCharges--;
            if (s.tntCharges <= 0) setCooldown(sp, s, t, (int) Math.max(1, s.tntNextCharge - now), now);
        } else if (!(t == Tool.ROD && now < s.toolReadyAt[t.ordinal()])) {   // the rod may have set its own (feeding frenzy)
            setCooldown(sp, s, t, cooldown(s, t, fever), now);
        }
        if (k.has(T12)) {
            for (Tool o : Tool.values()) {
                if (o != t && o != Tool.TNT && s.toolReadyAt[o.ordinal()] > now) {
                    setCooldown(sp, s, o, (int) Math.max(1, s.toolReadyAt[o.ordinal()] - now - 60), now);
                }
            }
        }
        if (k.has(T17)) AbyssGame.addFever(lvl, d, 0.02 * k.rank(T17) * feverNeed(), now);
        if (k.has(T19)) s.toolCritUntil = now + 100;
        if (k.has(T21) && s.toolStacks < 10) s.toolStacks++;
        AbyssGame.sendLevels(sp, s);
    }

    private static void setCooldown(ServerPlayer sp, PlayerState s, Tool t, int ticks, long now) {
        s.toolReadyAt[t.ordinal()] = now + ticks;
        Item item = DrillContent.TOOLS[t.ordinal()].get();
        sp.getCooldowns().removeCooldown(item);
        sp.getCooldowns().addCooldown(item, ticks);
    }

    /** Co-op: someone else used a different tool in the last 3 s: this cast's G x2, and theirs again. */
    private static void coop(ServerLevel lvl, AbyssData d, Cast c, long now) {
        double mult = 2 + 0.2 * c.s.skills.rank(T18);
        for (ServerPlayer p : lvl.players()) {
            if (p == c.sp) continue;
            PlayerState o = d.player(p.getUUID());
            if (now - o.lastCastTick > 60 || now < o.lastCastTick || o.lastCastTool == c.tool.ordinal() || o.lastCastTool < 0) continue;
            c.gMult *= mult;
            BigNum again = o.lastCastTotal.mul(mult - 1);
            if (!again.isZero()) AbyssGame.earn(p, o, again, true, now);
            o.lastCastTick = -1000;   // once per cast
            AbyssGame.bannerToPit(lvl, new BannerPacket(BannerPacket.TOOL_COMBO, again, c.s.name + " & " + o.name,
                    (long) c.tool.ordinal() * 100 + o.lastCastTool));
            return;
        }
    }

    // ------------------------------------------------------------ steps

    private static void schedule(long at, Cast c, Runnable r) {
        c.stepsLeft++;
        PENDING.add(new Step(at, c, r, Double.NaN, 0));
    }

    /** Runs the steps that are due. From AbyssGame.serverTick. */
    static void tick(ServerLevel lvl, AbyssData d, long now) {
        if (PENDING.isEmpty()) return;
        List<Step> due = new ArrayList<>();
        for (Iterator<Step> it = PENDING.iterator(); it.hasNext(); ) {
            Step st = it.next();
            if (st.at <= now) {
                due.add(st);
                it.remove();
            }
        }
        for (Step st : due) {
            Cast c = st.cast;
            if (!c.sp.isRemoved() && AbyssGame.inAbyss(c.sp)) {
                current = c;
                try {
                    st.run.run();
                } finally {
                    current = null;
                }
            }
            if (--c.stepsLeft <= 0) finish(c, lvl.getGameTime());
        }
        AbyssGame.checkLayerBreak(lvl, d);
    }

    /** Tests: run every pending step now (chained TNT included). */
    public static void runPendingForTests(ServerLevel lvl, AbyssData d) {
        for (int i = 0; i < 20 && !PENDING.isEmpty(); i++) tick(lvl, d, Long.MAX_VALUE);
    }

    /** Tests: run the steps due at this time. */
    public static void runDueForTests(ServerLevel lvl, AbyssData d, long now) {
        tick(lvl, d, now);
    }

    /** Tests: move every pending step by dt ticks. */
    public static void shiftForTests(long dt) {
        PENDING.replaceAll(st -> new Step(st.at + dt, st.cast, st.run, st.tntX, st.tntZ));
    }

    /** The collapse / a reset: forget everything in flight. */
    static void clear() {
        PENDING.clear();
        current = null;
    }

    private static void finish(Cast c, long now) {
        c.s.lastCastTotal = c.total;
        c.s.lastCastTick = now;
        c.s.lastCastTool = c.tool.ordinal();
        if (c.tool == Tool.SHOVEL && c.has(9) && c.blocks >= 50) {   // tree: fever per 50 blocks
            AbyssGame.addFever(c.lvl, c.d, 0.03 * (c.blocks / 50) * feverNeed(), now);
        }
        if (!c.total.isZero()) {
            Network.sendToPlayer(c.sp, new BannerPacket(BannerPacket.TOOL_RESULT, c.total, "", (long) c.blocks * 100 + c.tool.ordinal()));
        }
    }

    /** Hits a list of cells on a layer with the cast's damage x mult; chains and combo (T20) after. */
    private static void hitAll(ServerLevel lvl, AbyssData d, Cast c, List<int[]> cells, long layerIndex, double mult, byte kind) {
        long now = lvl.getGameTime();
        Layer l = d.layers.get(layerIndex);
        if (l == null) return;
        BigNum dmg = mult == 1 ? c.dmg : c.dmg.mul(mult);
        List<long[]> broken = new ArrayList<>();
        for (int[] xz : cells) {
            if (!l.inside(xz[0], xz[1])) continue;
            int i = l.idx(xz[0], xz[1]);
            if (l.cell[i] == Layer.AIR) continue;
            if (AbyssGame.hitCell(lvl, d, c.sp, c.s, l, i, dmg, kind, false, false, true, now)) broken.add(new long[]{l.index, i});
        }
        c.blocks += broken.size();
        AbyssGame.chain(lvl, d, c.sp, c.s, broken, false, now);
        if (c.s.skills.has(T20) && broken.size() >= 10) {
            c.s.combo += broken.size() / 10;
            c.s.lastHitTick = now;
        }
    }

    /** The floor and the layers under it (k = 0 floor, 1 the next one...). */
    private static long layer(AbyssData d, int k) {
        Layer f = d.floor();
        return f == null ? -1 : f.index + k;
    }

    private static float floorTop(AbyssData d) {
        Layer f = d.floor();
        return f == null ? 0 : f.y + 1;
    }

    private static void fx(ServerLevel lvl, Tool t, double x, double y, double z, float yaw, float size, int arg, long seed) {
        ToolFxPacket p = new ToolFxPacket(t.ordinal(), (float) x, (float) y, (float) z, yaw, size, arg, seed);
        for (ServerPlayer o : lvl.players()) Network.sendToPlayer(o, p);
    }

    /** Where the player looks on the floor (or 12 blocks ahead), kept inside the pit. */
    private static double[] target(ServerPlayer sp, AbyssData d) {
        Layer f = d.floor();
        Vec3 eye = sp.getEyePosition(), look = sp.getLookAngle();
        double top = f.y + 1;
        Vec3 at;
        if (look.y < -0.05) at = eye.add(look.scale(Math.min(48, (eye.y - top) / -look.y)));
        else at = eye.add(new Vec3(look.x, 0, look.z).normalize().scale(12));
        int r = f.radius;
        return new double[]{Math.max(-r, Math.min(r, at.x)), top, Math.max(-r, Math.min(r, at.z))};
    }

    private static double[] dir(double yawDeg) {
        double yaw = Math.toRadians(yawDeg);
        return new double[]{-Math.sin(yaw), Math.cos(yaw)};
    }

    private static List<int[]> disc(int cx, int cz, int r) {
        List<int[]> cells = new ArrayList<>();
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (dx * dx + dz * dz <= r * r + (r <= 2 ? 1 : 0)) cells.add(new int[]{cx + dx, cz + dz});
        return cells;
    }

    // ------------------------------------------------------------ the skills

    /** A fan of dirt rolling forward: wide and shallow (2 blocks of reach a tick). Tree: wider, longer, deeper, rolls back. */
    private static void shovel(ServerLevel lvl, AbyssData d, Cast c, long now) {
        int reach = (c.s.skills.has(T04) ? 14 : 10) + (c.has(5) ? 4 : 0);
        double half = Math.toRadians((c.s.skills.has(T04) ? 65 : 50) + (c.has(4) ? 15 : 0));
        double[] fw = dir(c.sp.getYRot());
        int ox = c.sp.getBlockX(), oz = c.sp.getBlockZ();
        List<List<int[]>> rings = new ArrayList<>();
        for (int i = 0; i <= reach / 2; i++) rings.add(new ArrayList<>());
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist > reach) continue;
                double dot = dist < 1 ? 1 : (dx * fw[0] + dz * fw[1]) / dist;
                if (dot < Math.cos(half)) continue;
                rings.get((int) (dist / 2)).add(new int[]{ox + dx, oz + dz});
            }
        }
        boolean deep = c.has(6), back = c.has(ToolTree.AWAKEN);
        int n = rings.size();
        for (int i = 0; i < n; i++) {
            List<int[]> ring = rings.get(i);
            Runnable hit = () -> {
                hitAll(lvl, d, c, ring, layer(d, 0), 1, EffectBatchPacket.CHAIN);
                if (deep) hitAll(lvl, d, c, ring, layer(d, 1), 0.5, EffectBatchPacket.CHAIN);
            };
            schedule(now + i, c, hit);
            if (back) schedule(now + n + (n - 1 - i), c, hit);   // awakening: the wave rolls back
        }
        float y = floorTop(d), yaw = c.sp.getYRot();
        int deg = (int) Math.toDegrees(half);
        fx(lvl, Tool.SHOVEL, c.sp.getX(), y, c.sp.getZ(), yaw, reach, deg, 0);
        if (back) schedule(now + n, c, () -> fx(lvl, Tool.SHOVEL, c.sp.getX(), y, c.sp.getZ(), yaw, reach, -deg, 0));
        if (c.has(8)) c.s.toolSpeedUntil = now + 60;
    }

    /** A straight fault running forward, 3 layers deep. Tree: longer, wider, deeper, a second chop, three ways. */
    private static void axe(ServerLevel lvl, AbyssData d, Cast c, long now) {
        boolean wood = c.s.skills.has(T05);
        int len = (wood ? 36 : 24) + (c.has(4) ? 12 : 0), w = (wood ? 2 : 1) + (c.has(5) ? 1 : 0), depth = c.has(6) ? 4 : 3;
        double ox = c.sp.getX(), oz = c.sp.getZ();
        float yaw = c.sp.getYRot();
        float[] yaws = c.has(ToolTree.AWAKEN) ? new float[]{yaw, yaw - 30, yaw + 30} : new float[]{yaw};
        fault(lvl, d, c, now, ox, oz, yaws, len, w, depth);
        if (c.has(9) && lvl.random.nextDouble() < 0.15) fault(lvl, d, c, now + 20, ox, oz, yaws, len, w, depth);
    }

    private static void fault(ServerLevel lvl, AbyssData d, Cast c, long start, double ox, double oz, float[] yaws, int len, int w, int depth) {
        for (float yaw : yaws) {
            double[] fw = dir(yaw);
            for (int i = 1; i <= len; i += 2) {
                List<int[]> cells = new ArrayList<>();
                Set<Long> seen = new HashSet<>();
                for (int a = i; a < i + 2; a++) {
                    for (int j = -w; j <= w; j++) {
                        int x = (int) Math.floor(ox + fw[0] * a - fw[1] * j), z = (int) Math.floor(oz + fw[1] * a + fw[0] * j);
                        if (seen.add((long) x << 32 | (z & 0xFFFFFFFFL))) cells.add(new int[]{x, z});
                    }
                }
                schedule(start + i / 2, c, () -> {
                    for (int k = 0; k < depth; k++) hitAll(lvl, d, c, cells, layer(d, k), k == 0 ? 1 : 0.7, EffectBatchPacket.CHAIN);
                });
            }
            schedule(start, c, () -> fx(lvl, Tool.AXE, ox, floorTop(d), oz, yaw, len, w, 0));
        }
    }

    private static int tntRadius(Cast c) {
        return 6 + (c.s.skills.has(T06) ? 2 : 0) + (c.has(4) ? 2 : 0);
    }

    /** Thrown: 2 s later a blast. A blast sets off other TNT nearby at once. Tree: bigger, deeper, quicker, bomblets. */
    private static void tnt(ServerLevel lvl, AbyssData d, Cast c, long now) {
        double[] at = target(c.sp, d);
        int r = tntRadius(c), fuse = c.has(7) ? 20 : 40;
        c.stepsLeft++;
        PENDING.add(new Step(now + fuse, c, () -> blast(lvl, d, c, at[0], at[2], r, 1, true), at[0], at[2]));
        fx(lvl, Tool.TNT, at[0], at[1], at[2], c.sp.getYRot(), r, fuse, 0);
    }

    private static void blast(ServerLevel lvl, AbyssData d, Cast c, double x, double z, int r, double mult, boolean main) {
        long now = lvl.getGameTime();
        // sympathetic detonation: other TNT within reach go off now, stronger (added after the loop: no change while iterating)
        List<Step> chained = new ArrayList<>();
        for (Iterator<Step> it = PENDING.iterator(); it.hasNext(); ) {
            Step st = it.next();
            if (Double.isNaN(st.tntX) || st.at <= now) continue;
            double dx = st.tntX - x, dz = st.tntZ - z;
            if (dx * dx + dz * dz <= (r + 3) * (r + 3)) {
                it.remove();
                Cast oc = st.cast;
                double om = oc.has(8) ? 2.5 : 1.5;
                chained.add(new Step(now + 2, oc, () -> blast(lvl, d, oc, st.tntX, st.tntZ, tntRadius(oc), om, true), Double.NaN, 0));
            }
        }
        PENDING.addAll(chained);
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        hitAll(lvl, d, c, disc(cx, cz, r), layer(d, 0), mult, EffectBatchPacket.CHAIN);
        hitAll(lvl, d, c, disc(cx, cz, c.has(5) ? r : Math.max(1, r - 2)), layer(d, 1), mult * 0.6, EffectBatchPacket.CHAIN);
        fx(lvl, Tool.TNT, x, floorTop(d), z, 0, r, mult > 1 ? -2 : -1, 0);
        if (!main) return;
        if (c.has(9)) AbyssGame.addFever(lvl, d, 0.03 * feverNeed(), now);
        if (c.has(ToolTree.AWAKEN)) {   // awakening: 6 bomblets
            for (int i = 0; i < 6; i++) {
                double a = i * Math.PI / 3 + lvl.random.nextDouble() * 0.5, dist = r + 1 + lvl.random.nextDouble() * 3;
                double bx = x + Math.cos(a) * dist, bz = z + Math.sin(a) * dist;
                schedule(now + 6 + i * 2, c, () -> blast(lvl, d, c, bx, bz, 3, mult * 0.5, false));
            }
        }
    }

    /** Charged slam: a shockwave ring spreading out. Tree: bigger, quicker, deeper, a hard middle, aftershocks. */
    private static void hammer(ServerLevel lvl, AbyssData d, Cast c, long now, int charge) {
        int full = hammerFull(c.s.toolTree, c.s.skills.has(T07));
        double f = Math.min(1, charge / (double) full);
        int r = (int) Math.round(4 + (12 + (c.has(4) ? 4 : 0)) * f);
        double mult = 1 + f;
        int ox = c.sp.getBlockX(), oz = c.sp.getBlockZ();
        shock(lvl, d, c, now, ox, oz, r, mult, (int) (f * 100));
        if (c.has(9) && f >= 1) AbyssGame.addFever(lvl, d, 0.05 * feverNeed(), now);
        if (c.has(ToolTree.AWAKEN)) {   // awakening: two half-size aftershocks
            int rr = Math.max(2, r / 2);
            schedule(now + 20, c, () -> shock(lvl, d, c, lvl.getGameTime(), ox, oz, rr, mult * 0.5, 0));
            schedule(now + 40, c, () -> shock(lvl, d, c, lvl.getGameTime(), ox, oz, rr, mult * 0.5, 0));
        }
    }

    private static void shock(ServerLevel lvl, AbyssData d, Cast c, long now, int ox, int oz, int r, double mult, int pct) {
        List<List<int[]>> rings = new ArrayList<>();
        for (int i = 0; i <= r; i++) rings.add(new ArrayList<>());
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                double dist = Math.sqrt(dx * dx + dz * dz);
                if (dist <= r) rings.get((int) dist).add(new int[]{ox + dx, oz + dz});
            }
        }
        boolean deep = c.has(6), smash = c.has(7);
        for (int i = 0; i < rings.size(); i++) {
            List<int[]> ring = rings.get(i);
            int ii = i;
            double m = mult * (smash && i <= 3 ? 3 : 1);
            schedule(now + i / 2, c, () -> {
                hitAll(lvl, d, c, ring, layer(d, 0), m, EffectBatchPacket.CHAIN);
                if (deep || ii <= r / 2) hitAll(lvl, d, c, ring, layer(d, 1), m * 0.5, EffectBatchPacket.CHAIN);
            });
        }
        fx(lvl, Tool.HAMMER, ox + 0.5, floorTop(d), oz + 0.5, 0, r, pct, 0);
    }

    /** Arrows rain around the point you look at; each goes through 3 layers. Tree: more, wider, deeper, faster, bursting. */
    private static void bow(ServerLevel lvl, AbyssData d, Cast c, long now) {
        double[] at = target(c.sp, d);
        int n = 30 + (c.s.skills.has(T08) ? 15 : 0) + (c.has(4) ? 10 : 0);
        int radius = 7 + (c.has(5) ? 3 : 0), depth = c.has(6) ? 4 : 3;
        boolean fast = c.has(9), burst = c.has(ToolTree.AWAKEN);
        long seed = lvl.random.nextLong();
        RandomSource r = RandomSource.create(seed);
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, dist = Math.sqrt(r.nextDouble()) * radius;
            boolean snipe = i == 0 && c.has(7);
            int x = (int) Math.floor(snipe ? at[0] : at[0] + Math.cos(a) * dist), z = (int) Math.floor(snipe ? at[2] : at[2] + Math.sin(a) * dist);
            List<int[]> center = List.of(new int[]{x, z});
            List<int[]> around = burst ? disc(x, z, 2) : List.of(new int[]{x + 1, z}, new int[]{x - 1, z}, new int[]{x, z + 1}, new int[]{x, z - 1});
            double m = snipe ? 10 : 1;
            schedule(now + (fast ? 10 + i / 2 : 20 + i), c, () -> {
                for (int k = 0; k < depth; k++) hitAll(lvl, d, c, center, layer(d, k), m, EffectBatchPacket.CHAIN);
                hitAll(lvl, d, c, around, layer(d, 0), burst ? 0.5 : 0.4, EffectBatchPacket.CHAIN);
            });
        }
        fx(lvl, Tool.BOW, at[0], at[1], at[2], 0, radius, n + (fast ? 10000 : 0), seed);
    }

    /** A big bolt where you look, then it jumps to veins, anchors and cores nearby. Tree: more, further, thicker, forks. */
    private static void trident(ServerLevel lvl, AbyssData d, Cast c, long now) {
        double[] at = target(c.sp, d);
        int bounces = 10 + (c.s.skills.has(T09) ? 5 : 0) + (c.has(4) ? 5 : 0);
        int reach = c.has(5) ? 22 : 14, br = c.has(6) ? 2 : 1, first = c.has(9) ? 5 : 3;
        boolean fork = c.has(ToolTree.AWAKEN);
        Set<Long> hit = new HashSet<>();
        double[] cur = {at[0], at[2]};
        schedule(now + 6, c, () -> strike(lvl, d, c, cur[0], cur[1], first, hit));
        for (int b = 1; b <= bounces; b++) {
            schedule(now + 6 + b * 4L, c, () -> {
                double[] next = nextBounce(d, cur[0], cur[1], hit, lvl.random, reach);
                if (next == null) return;
                cur[0] = next[0];
                cur[1] = next[1];
                strike(lvl, d, c, cur[0], cur[1], br, hit);
                if (fork) strike(lvl, d, c, cur[0] + lvl.random.nextInt(9) - 4, cur[1] + lvl.random.nextInt(9) - 4, br, hit);
            });
        }
        if (c.has(8)) c.s.toolCritUntil = now + 100;
        fx(lvl, Tool.TRIDENT, at[0], at[1], at[2], 0, first, bounces, c.s.skills.has(T09) ? 1 : 0);
    }

    private static void strike(ServerLevel lvl, AbyssData d, Cast c, double x, double z, int r, Set<Long> hit) {
        Layer f = d.floor();
        if (f == null) return;
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        hit.add((long) cx << 32 | (cz & 0xFFFFFFFFL));
        hitAll(lvl, d, c, disc(cx, cz, r), f.index, 1, EffectBatchPacket.CHAIN);
        LightningBolt bolt = EntityType.LIGHTNING_BOLT.create(lvl);
        if (bolt != null) {
            bolt.moveTo(cx + 0.5, f.y + 1, cz + 0.5);
            bolt.setVisualOnly(true);
            lvl.addFreshEntity(bolt);
        }
    }

    /** The nearest vein / anchor / core / meteor within reach, else a random block within 10. */
    private static double[] nextBounce(AbyssData d, double x, double z, Set<Long> hit, RandomSource r, int reach) {
        Layer f = d.floor();
        if (f == null) return null;
        double best = reach * reach;
        double[] out = null;
        int cx = (int) Math.floor(x), cz = (int) Math.floor(z);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                int px = cx + dx, pz = cz + dz;
                if (!f.inside(px, pz) || hit.contains((long) px << 32 | (pz & 0xFFFFFFFFL))) continue;
                byte c = f.cell[f.idx(px, pz)];
                if (c != Layer.GOLD && c != Layer.DIAMOND && c != Layer.VOID && c != Layer.ANCHOR && c != Layer.CORE && c != Layer.METEOR) continue;
                double dd = dx * dx + dz * dz;
                if (dd < best && dd > 0) {
                    best = dd;
                    out = new double[]{px, pz};
                }
            }
        }
        if (out != null) return out;
        for (int t = 0; t < 20; t++) {
            int px = cx + r.nextInt(21) - 10, pz = cz + r.nextInt(21) - 10;
            if (f.inside(px, pz) && f.cell[f.idx(px, pz)] != Layer.AIR) return new double[]{px, pz};
        }
        return null;
    }

    /** The holy blade: a wide beam of light across the whole pit, through every layer below (fever: a cross). */
    private static void sword(ServerLevel lvl, AbyssData d, Cast c, long now, boolean fever) {
        float yaw = c.sp.getYRot();
        double ox = c.sp.getX(), oz = c.sp.getZ();
        int len = d.radius * 2 + 4, half = c.has(4) ? 5 : 3;
        boolean cross = fever || c.has(9) && lvl.random.nextDouble() < 0.25;
        double falloff = c.has(6) ? 1 : 0.8;
        slash(lvl, d, c, now, ox, oz, yaw, len, half, cross, falloff);
        if (c.has(ToolTree.AWAKEN)) schedule(now + 20, c, () -> slash(lvl, d, c, lvl.getGameTime(), ox, oz, yaw + 180, len, half, cross, falloff));
        if (c.has(8)) AbyssGame.addFever(lvl, d, 0.2 * feverNeed(), now);
    }

    private static void slash(ServerLevel lvl, AbyssData d, Cast c, long now, double ox, double oz, float yaw, int len, int half, boolean cross,
                              double falloff) {
        double[] fw = dir(yaw);
        beam(lvl, d, c, now, ox, oz, fw[0], fw[1], len, half, falloff);
        if (cross) beam(lvl, d, c, now + 4, ox, oz, -fw[1], fw[0], len, half, falloff);
        fx(lvl, Tool.SWORD, ox, floorTop(d), oz, yaw, len, (cross ? 2 : 1) + (half > 3 ? 10 : 0), 0);
    }

    private static void beam(ServerLevel lvl, AbyssData d, Cast c, long start, double ox, double oz, double fx, double fz, int len, int half,
                             double falloff) {
        // from one wall to the other through the caster, sweeping 8 blocks a tick from the caster outwards
        for (int i = 0; i <= len; i += 8) {
            List<int[]> cells = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            for (int a = i; a < i + 8; a++) {
                for (int sign = -1; sign <= 1; sign += 2) {
                    if (a == 0 && sign > 0) continue;
                    for (int j = -half; j <= half; j++) {
                        int x = (int) Math.floor(ox + fx * a * sign - fz * j), z = (int) Math.floor(oz + fz * a * sign + fx * j);
                        if (seen.add((long) x << 32 | (z & 0xFFFFFFFFL))) cells.add(new int[]{x, z});
                    }
                }
            }
            schedule(start + 10 + i / 8, c, () -> {
                for (int k = 0; k < SWORD_DEPTH; k++) hitAll(lvl, d, c, cells, layer(d, k), k == 0 ? 1 : falloff, EffectBatchPacket.SUPER);
            });
        }
    }

    // ------------------------------------------------------------ fishing

    /** The perfect window in ticks (T10, tree). */
    private static int rodWindow(PlayerState s) {
        return 4 + (s.skills.has(T10) ? 4 : 0) + (tr(s, Tool.ROD, 4) > 0 ? 2 : 0);
    }

    /** Cast the line: a bite comes in 1.5-4.5 s (tree: 1-2.5 s). */
    private static void cast(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, long now) {
        double[] at = target(sp, d);
        boolean bait = tr(s, Tool.ROD, 6) > 0;
        int wait = bait ? 20 + lvl.random.nextInt(31) : 30 + lvl.random.nextInt(61);
        s.rodBiteAt = now + wait;
        Network.sendToPlayer(sp, new ToolFxPacket(Tool.ROD.ordinal(), (float) at[0], (float) at[1], (float) at[2], 0, 0, wait, rodWindow(s)));
    }

    /** Pull: at the bite (perfect: within the window) a big catch; too early / late: nothing. */
    private static void reel(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, long now) {
        long delta = now - s.rodBiteAt;
        s.rodBiteAt = -1;
        boolean fever = AbyssGame.feverOn(d, now);
        Tool t = Tool.ROD;
        if (delta < 0 || delta > 20) {
            sp.displayClientMessage(Component.translatable(delta < 0 ? "drillionaire.tool.rod_early" : "drillionaire.tool.rod_late"), true);
            setCooldown(sp, s, t, 200, now);
            return;
        }
        boolean perfect = delta <= rodWindow(s);
        Layer f = d.floor();
        double crowd = Balance.crowd(Math.max(1, AbyssGame.team.n));
        Cast c = new Cast(lvl, d, sp, s, t, BigNum.ZERO, gBase(s, t));
        coop(lvl, d, c, now);
        boolean twin = c.has(ToolTree.AWAKEN) && lvl.random.nextDouble() < 0.3;
        BigNum base = Balance.value(f == null ? d.depth : f.index, crowd)
                .mul(Balance.valueMult(s.level(Upgrade.VALUE), AbyssGame.milestone(s)))
                .mul(AbyssGame.relic(s, d) * AbyssGame.gMult(s, d, now, false, false) * c.gMult);
        BigNum v = base.mul(Balance.DIAMOND_MIN_MULT).max(s.rate.mul(perfect ? Balance.DIAMOND_SECONDS : 15))
                .mul((perfect ? 3 : 1) * (s.skills.has(T10) ? 1.5 : 1) * (1 + 0.25 * s.toolPower[t.ordinal()])
                        * (c.has(ToolTree.ROOT) ? 1.2 : 1) * (1 + 0.1 * c.tr(ToolTree.POWER)) * (1 + 0.2 * c.tr(ToolTree.MASTERY))
                        * (c.has(5) ? 1.5 : 1) * (twin ? 2 : 1));
        current = c;
        try {
            AbyssGame.earn(sp, s, v, true, now);
        } finally {
            current = null;
        }
        if (perfect) AbyssGame.jackpot(lvl, d, sp, s, v, BannerPacket.DIAMOND);
        if (c.has(8)) {   // tree: 10% to everyone else in the pit
            for (ServerPlayer p : lvl.players()) if (p != sp) AbyssGame.earn(p, d.player(p.getUUID()), v.mul(0.1), true, now);
        }
        if (perfect && c.has(7) && f != null) {   // tree: a diamond vein appears in the floor
            for (int i = 0; i < 40; i++) {
                int idx = lvl.random.nextInt(f.cell.length);
                if (f.cell[idx] == Layer.STONE) {
                    f.cell[idx] = Layer.DIAMOND;
                    Pit.placeCell(f, idx);
                    break;
                }
            }
        }
        if (perfect && c.has(9) && lvl.random.nextBoolean()) setCooldown(sp, s, t, 20, now);   // tree: feeding frenzy
        finish(c, now);
        Network.sendToPlayer(sp, new ToolFxPacket(-1, sp.getBlockX(), f == null ? 0 : f.y + 1, sp.getBlockZ(), 0, 0, perfect ? 2 : 1, 0));
        afterUse(lvl, d, sp, s, t, now, fever);
    }

    // ------------------------------------------------------------ TNT charges, shop

    /** Every second for players in the pit: TNT charges come back. */
    static void rechargeTnt(ServerPlayer sp, PlayerState s, long now, boolean fever) {
        if (!s.owns(Tool.TNT) || s.tntCharges >= tntMax(s) || now < s.tntNextCharge) return;
        s.tntCharges++;
        if (s.tntCharges < tntMax(s)) s.tntNextCharge = now + cooldown(s, Tool.TNT, fever);
        Item item = DrillContent.TOOLS[Tool.TNT.ordinal()].get();
        sp.getCooldowns().removeCooldown(item);
        AbyssGame.sendLevels(sp, s);
    }

    /** SkillPacket BUY_TOOL / TOOL_POWER / TOOL_NODE (node: the tree node for TOOL_NODE). */
    static void shop(ServerPlayer sp, AbyssData d, PlayerState s, int action, Tool t, int node) {
        BigNum cost;
        if (action == SkillPacket.BUY_TOOL) {
            if (s.owns(t) || d.maxDepthRun < t.unlockDepth) return;
            cost = t.price();
        } else if (action == SkillPacket.TOOL_POWER) {
            if (!s.owns(t)) return;
            cost = t.powerCost(s.toolPower[t.ordinal()]);
        } else {
            if (!s.owns(t) || node < 0 || node >= ToolTree.NODES || !ToolTree.canTake(s.toolTree, t, node)) return;
            cost = ToolTree.cost(t, node, ToolTree.rank(s.toolTree, t, node));
        }
        if (!s.g.gte(cost)) return;
        s.g = s.g.sub(cost);
        if (action == SkillPacket.BUY_TOOL) {
            s.tools |= t.bit();
            if (t == Tool.TNT) s.tntCharges = tntMax(s);
            give(sp, t);
        } else if (action == SkillPacket.TOOL_POWER) {
            s.toolPower[t.ordinal()]++;
        } else {
            s.toolTree[ToolTree.index(t, node)]++;
            if (t == Tool.TNT && node == 6) s.tntCharges++;   // the new charge comes full
            Network.sendToPlayer(sp, new BannerPacket(BannerPacket.TOOL_NODE, BigNum.ZERO, "", ToolTree.index(t, node)));
        }
        AbyssGame.sendLevels(sp, s);
    }

    /** Puts the tool in the inventory if it isn't there yet. */
    static void give(ServerPlayer sp, Tool t) {
        Item item = DrillContent.TOOLS[t.ordinal()].get();
        if (sp.getInventory().contains(new ItemStack(item))) return;
        ItemStack st = new ItemStack(item);
        if (!sp.getInventory().add(st)) sp.drop(st, false);
    }
}
