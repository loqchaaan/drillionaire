package com.dragon.drill.game;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.content.DrillContent;
import com.dragon.drill.content.PitBlock;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.game.skill.SkillSet;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.BannerPacket;
import com.dragon.drill.network.EffectBatchPacket;
import com.dragon.drill.network.EffectBatchPacket.Effect;
import com.dragon.drill.network.FxPacket;
import com.dragon.drill.network.HudSyncPacket;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.PlayerSyncPacket;
import com.dragon.drill.network.SkillPacket;
import com.dragon.drill.network.SkillSyncPacket;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.dragon.drill.game.skill.Skill.*;

/**
 * The game on the server: swings, breaking, rewards, layer breaks, fever, drills, weak points, skills, upgrades,
 * the collapse vote, travel, login. Everything runs on the server thread (packet handlers are queued there).
 * The layers in AbyssData are the truth; the world's blocks follow through Pit's block queue.
 */
public final class AbyssGame {
    public static final ResourceKey<Level> ABYSS =
            ResourceKey.create(Registries.DIMENSION, new ResourceLocation(Drillionaire.MODID, "abyss"));
    private static final UUID SPEED_ID = UUID.fromString("6b0e3f7a-9d5c-4a8e-b1f2-0d1c2b3a4e5f");

    private static final List<Effect> EFFECTS = new ArrayList<>();
    private static final int MAX_EFFECTS = 56;
    private static int particleBudget;
    private static boolean wasFever, inShockwave;
    /** Skills of the players in the pit this tick. */
    static Team team = Team.EMPTY;

    private AbyssGame() {}

    // ------------------------------------------------------------ the players in the pit, by skill

    /** Who in the pit has which skill (team-wide skills: fever length, Heatwave, Lighthouse, ...). */
    static final class Team {
        static final Team EMPTY = new Team(0);
        final int n;
        final int[] count = new int[Skill.values().length];
        /** Ranked nodes: the highest rank in the pit and the sum of all ranks. */
        final int[] maxRank = new int[Skill.values().length], rankSum = new int[Skill.values().length];
        final int[] relicCount = new int[Relic.values().length];
        final List<Integer> catchUpLevels = new ArrayList<>();
        int minLevels = Integer.MAX_VALUE;

        Team(int n) {
            this.n = n;
        }

        boolean has(Skill s) {
            return count[s.ordinal()] > 0;
        }

        boolean has(Relic r) {
            return relicCount[r.ordinal()] > 0;
        }

        /** How many other players have it. */
        int others(Skill s, PlayerState self) {
            return count[s.ordinal()] - (self.skills.has(s) ? 1 : 0);
        }

        /** The highest rank anyone in the pit has. */
        int top(Skill s) {
            return maxRank[s.ordinal()];
        }

        /** The ranks the other players have, added up. */
        int othersRank(Skill s, PlayerState self) {
            return rankSum[s.ordinal()] - self.skills.rank(s);
        }

        static Team of(AbyssData d, List<ServerPlayer> pit) {
            Team t = new Team(pit.size());
            for (ServerPlayer p : pit) {
                PlayerState s = d.player(p.getUUID());
                for (Skill k : Skill.values()) {
                    int r = s.skills.rank(k);
                    if (r <= 0) continue;
                    t.count[k.ordinal()]++;
                    t.rankSum[k.ordinal()] += r;
                    t.maxRank[k.ordinal()] = Math.max(t.maxRank[k.ordinal()], r);
                }
                for (Relic r : Relic.values()) if (s.has(r)) t.relicCount[r.ordinal()]++;
                if (s.skills.has(C10)) t.catchUpLevels.add(s.totalLevels());
                t.minLevels = Math.min(t.minLevels, s.totalLevels());
            }
            return t;
        }

        Pit.Chances chances() {
            return new Pit.Chances((has(J01) ? 1.3 : 1) * (1 + 0.06 * top(J13)), has(J02) ? 1.0 / 30 : Balance.DIAMOND_LAYER_CHANCE,
                    has(J05) ? 1.0 / 12000 : Balance.VOID_LAYER_CHANCE, has(Relic.W02) ? 1.6 : 1, has(Relic.W03), has(Relic.X06));
        }

        int expandDepth() {
            return has(Relic.W01) ? 10 : Balance.EXPAND_DEPTH;
        }
    }

    // ------------------------------------------------------------ basics

    public static ServerLevel level(MinecraftServer server) {
        return server.getLevel(ABYSS);
    }

    public static AbyssData data(MinecraftServer server) {
        ServerLevel l = level(server);
        return l == null ? null : l.getDataStorage().computeIfAbsent(AbyssData::load, AbyssData::new, AbyssData.NAME);
    }

    public static boolean inAbyss(Player p) {
        return p.level().dimension() == ABYSS;
    }

    /** Pit blocks and walls can't be broken the normal way (creative players included). */
    public static boolean mayBreak(BlockState state) {
        return !(state.getBlock() instanceof PitBlock) && state.getBlock() != DrillContent.PIT_WALL.get();
    }

    static boolean feverOn(AbyssData d, long now) {
        return now < d.feverUntil;
    }

    static double feverMultFor(PlayerState s, AbyssData d) {
        SkillSet k = s.skills;
        double party = s.has(Relic.S05) ? (team.n >= 4 ? 15 : team.n >= 2 ? 5 : 0) : 0;
        return (k.has(F11) ? 25 : Balance.FEVER_MULT) + (k.has(F03) ? 3 : 0) + (k.has(F08) ? 5 : 0) + k.rank(F15) + d.feverBonusMult + party;
    }

    /** The relic multiplier for this player (X01 makes each relic count more). */
    static double relic(PlayerState s, AbyssData d) {
        return Balance.relicMult(d.relics, s.has(Relic.X01));
    }

    /** F10: the gauge is almost full. */
    private static boolean preIgnition(PlayerState s, AbyssData d, long now) {
        return s.skills.has(F10) && !feverOn(d, now) && d.feverFill >= 0.9 * Balance.feverNeed(team.n);
    }

    private static double swingMult(PlayerState s, AbyssData d, long now) {
        SkillSet k = s.skills;
        double m = 1 + (k.has(M02) ? 0.10 : 0) + 0.03 * k.rank(M18) + (feverOn(d, now) && k.has(F06) ? 0.25 : 0) + (now < s.toolSpeedUntil ? 0.2 : 0) + com.dragon.drill.game.pet.Pets.speedAdd(s)
                + 0.05 * team.others(C06, s);
        return k.has(D11) ? m * 0.3 : m;
    }

    static double milestone(PlayerState s) {
        return s.skills.milestone();
    }

    private static double costMult(PlayerState s, Upgrade u) {
        return s.skills.costMult(u == Upgrade.DRILL);
    }

    /** The combo still counts (you hit something in the last 2 s). */
    static int liveCombo(PlayerState s, long now) {
        return now - s.lastHitTick <= 40 ? s.combo : 0;
    }

    public static int maxLevel(PlayerState s, AbyssData d, Upgrade u) {
        return u.maxLevel(d.maxDepthRun + (s.skills.has(D08) ? 10 : 0));
    }

    /** Multiplier on the G you earn (everything except the block's own value). */
    static double gMult(PlayerState s, AbyssData d, long now, boolean drill, boolean range) {
        SkillSet k = s.skills;
        double add = 1;
        boolean fever = feverOn(d, now);
        if (k.has(E01)) add += 0.25;
        add += 0.06 * k.rank(E13) + 0.02 * team.othersRank(C16, s);
        if (k.has(E05)) add += 0.08 * (d.depth / 10);
        if (team.has(F07) && !fever && d.feverFill >= 0.8 * Balance.feverNeed(team.n)) add += 0.25;
        if (fever) add += (k.has(E19) ? 0.4 : 0) + 0.08 * k.rank(F16);
        if (k.has(M20) && liveCombo(s, now) >= 50) add += 0.3;
        if (team.has(C09)) add += 0.10;
        add += com.dragon.drill.game.pet.Pets.gAdd(s, now);
        int mine = s.totalLevels();
        for (int lv : team.catchUpLevels) if (lv > mine) add += 0.25;
        double m = add;
        if (k.has(E04) && now < s.gBoostUntil) m *= 1.5;
        if (k.has(E10) && now < s.unitBoostUntil) m *= 2;
        if (now < d.teamGUntil) m *= 1.3;
        if (preIgnition(s, d, now)) m *= 3;
        if (k.has(C11)) m *= 0.4;
        if (k.has(E12)) m *= Math.pow(1.15, s.totalLevels() / 100);
        if (k.has(M21)) m *= 1 + 0.1 * Math.min(5, liveCombo(s, now) / 100);
        m *= ToolSkills.gBonus(s);
        if (drill && k.has(A06)) m *= 1.3;
        if (drill) m *= 1 + 0.06 * k.rank(A15);
        if (range && k.has(D09)) m *= 1.15;
        if (range) m *= (1 + 0.05 * k.rank(D18)) * (k.has(D21) ? 1 + 0.08 * team.n : 1);
        // relics
        if (s.has(Relic.W06) && d.depth >= 100) m *= 1.5;
        if (s.has(Relic.S03) && team.n >= 2 && mine <= team.minLevels) m *= 2;
        if (s.has(Relic.S04)) m *= 1 + 0.15 * (team.n - 1);
        if (d.radius >= Balance.RADIUS_MEGA) m *= Balance.MEGA_VALUE;
        m *= Math.pow(1.5, Math.min(3, d.eternal));
        return m;
    }

    // ------------------------------------------------------------ tick

    public static void serverTick(MinecraftServer server) {
        ServerLevel lvl = level(server);
        if (lvl == null) return;
        AbyssData d = data(server);
        long now = lvl.getGameTime();
        if (d.needsResync) {
            d.needsResync = false;
            Pit.resync(lvl, d);
        }
        Pit.tickQueue(lvl);
        List<ServerPlayer> pit = lvl.players();
        team = Team.of(d, pit);
        com.dragon.drill.game.pet.Pets.tickTeam(d, pit);
        if (d.collapseAt >= 0 && now >= d.collapseAt) executeCollapse(lvl, d);
        if (d.voteActive()) resolveVote(lvl, d);
        if (now % 10 == 0) for (ServerPlayer p : server.getPlayerList().getPlayers()) sendHud(p, d);
        if (now % 40 == 0) {
            for (ServerPlayer p : server.getPlayerList().getPlayers()) updatePickLook(p, d.player(p.getUUID()), d);
        }
        Lobby.tick(lvl, d, now);
        ToolSkills.tick(lvl, d, now);
        boolean fever = feverOn(d, now);
        if (wasFever && !fever) onFeverEnd(lvl, d, now);
        wasFever = fever;
        if (pit.isEmpty()) {
            EFFECTS.clear();
            return;
        }
        Pit.ensureGenerated(lvl, d, team.chances());
        particleBudget = 24;
        int floorY = Pit.yOf(d.depth);
        for (ServerPlayer p : List.copyOf(pit)) {
            PlayerState s = d.player(p.getUUID());
            p.fallDistance = 0;
            if (p.getY() < floorY - Balance.LOOKAHEAD - 4 && !p.isSpectator()) toFloor(p, d);
            moveSpeed(p, (s.skills.has(D02) ? 0.2 : 0) + 0.04 * s.skills.rank(D16));
            if (now % 20 == 0) ToolSkills.rechargeTnt(p, s, now, fever);
            com.dragon.drill.game.pet.Pets.tick(lvl, d, p, s, now);
            if (now % 4 == 0 && s.level(Upgrade.DRILL) > 0) drill(lvl, d, p, s, now);
            weakPoint(p, s, d, now);
            if (fever && now % 20 == 0 && s.skills.has(F12)) earn(p, s, s.rate, false, now);
            Layer f = d.floor();
            if (f != null && f.event == Layer.EV_NEON && now % 20 == 0) {
                p.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 60, 0, false, false));
            }
        }
        meteors(lvl, d, now);
        if (now % 20 == 0) {
            double keep = 1 - 1 / Balance.RATE_SECONDS;
            for (ServerPlayer p : pit) {
                PlayerState s = d.player(p.getUUID());
                s.rate = s.rate.mul(keep).add(s.earnedThisSecond.mul(1 / Balance.RATE_SECONDS));
                s.earnedThisSecond = BigNum.ZERO;
            }
        }
        if (now % 40 == 0 || com.dragon.drill.game.pet.Pets.visualsDirty(d, pit)) com.dragon.drill.game.pet.Pets.broadcastVisuals(lvl, d);
        checkLayerBreak(lvl, d);
        flushEffects(pit, d);
    }

    /** The pick evolves: CustomModelData picks one of the 6 looks (models/item/abyss_pick.json). */
    private static void updatePickLook(ServerPlayer p, PlayerState s, AbyssData d) {
        int tier = Balance.pickTier(s.level(Upgrade.POWER), d.prestiges);
        var inv = p.getInventory();
        for (int i = 0; i < inv.getContainerSize(); i++) {
            ItemStack st = inv.getItem(i);
            if (st.getItem() != DrillContent.ABYSS_PICK.get()) continue;
            int now = st.hasTag() ? st.getTag().getInt("CustomModelData") : 0;
            if (now == tier) continue;
            if (tier == 0) st.removeTagKey("CustomModelData");
            else st.getOrCreateTag().putInt("CustomModelData", tier);
        }
        for (Tool t : Tool.values()) {
            int tt = Tool.lookTier(s.toolPower[t.ordinal()], d.prestiges);
            for (int i = 0; i < inv.getContainerSize(); i++) {
                ItemStack st = inv.getItem(i);
                if (st.getItem() != DrillContent.TOOLS[t.ordinal()].get()) continue;
                int now = st.hasTag() ? st.getTag().getInt("CustomModelData") : 0;
                if (now == tt) continue;
                if (tt == 0) st.removeTagKey("CustomModelData");
                else st.getOrCreateTag().putInt("CustomModelData", tt);
            }
        }
    }

    /** D02 / D16: faster in the pit (0: off). */
    private static void moveSpeed(ServerPlayer p, double amount) {
        AttributeInstance a = p.getAttribute(Attributes.MOVEMENT_SPEED);
        if (a == null) return;
        AttributeModifier cur = a.getModifier(SPEED_ID);
        if (cur != null && Math.abs(cur.getAmount() - amount) < 1e-6) return;
        if (cur != null) a.removeModifier(SPEED_ID);
        if (amount > 0) a.addTransientModifier(new AttributeModifier(SPEED_ID, "drillionaire light step", amount,
                AttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    static void toFloor(ServerPlayer p, AbyssData d) {
        ServerLevel lvl = level(p.server);
        int r = Math.max(2, d.radius - 3);
        double x = p.getRandom().nextInt(2 * r + 1) - r + 0.5, z = p.getRandom().nextInt(2 * r + 1) - r + 0.5;
        p.teleportTo(lvl, x, Pit.yOf(d.depth) + 1, z, p.getYRot(), p.getXRot());
        p.fallDistance = 0;
    }

    // ------------------------------------------------------------ fever

    static void addFever(ServerLevel lvl, AbyssData d, double amount, long now) {
        if (feverOn(d, now) || amount <= 0) return;
        d.feverFill += amount;
        if (d.feverFill >= Balance.feverNeed(Math.max(1, team.n))) startFever(lvl, d, now);
    }

    private static void startFever(ServerLevel lvl, AbyssData d, long now) {
        int ticks = Balance.FEVER_TICKS + (team.has(F02) ? 40 : 0) + (team.has(F11) ? 100 : 0) + 8 * team.top(F14);
        d.feverFill = 0;
        d.feverUntil = now + ticks;
        d.feverExtended = 0;
        d.feverBonusMult = 0;
        d.feverBoosts = 0;
        bannerToPit(lvl, new BannerPacket(BannerPacket.FEVER, BigNum.ZERO, "", ticks));
    }

    private static void onFeverEnd(ServerLevel lvl, AbyssData d, long now) {
        d.feverBonusMult = 0;
        for (ServerPlayer p : lvl.players()) {
            PlayerState s = d.player(p.getUUID());
            if (s.skills.has(F11)) s.feverPenaltyUntil = now + 300;
        }
        d.feverFill = Math.max(d.feverFill, 0.04 * team.top(F17) * Balance.feverNeed(Math.max(1, team.n)));   // F17 embers
        if (team.has(F09) && lvl.random.nextDouble() < 0.15) {
            d.feverFill = 0.4 * Balance.feverNeed(Math.max(1, team.n));
            bannerToPit(lvl, new BannerPacket(BannerPacket.ENCORE, BigNum.ZERO, "", 0));
        }
    }

    /** F05 / C12: a bit more fever (capped per fever). */
    static void extendFever(AbyssData d, int ticks, int cap) {
        if (d.feverExtended >= cap) return;
        int add = (int) Math.min(ticks, cap - d.feverExtended);
        d.feverUntil += add;
        d.feverExtended += add;
    }

    // ------------------------------------------------------------ swinging

    /** Swing packet: rate limit (skills change the rate) + reach, then swing. */
    public static void onSwingPacket(ServerPlayer sp, BlockPos pos) {
        if (!inAbyss(sp) || sp.isSpectator()) return;
        ServerLevel lvl = sp.serverLevel();
        AbyssData d = data(sp.server);
        PlayerState s = d.player(sp.getUUID());
        long now = lvl.getGameTime();
        double rate = Balance.SWINGS_PER_TICK * swingMult(s, d, now) * 1.3;   // a little slack for lag
        s.swingTokens = Math.min(2, s.swingTokens + Math.max(0, now - s.lastSwingTick) * rate);
        s.lastSwingTick = now;
        if (s.swingTokens < 1) return;
        if (sp.getEyePosition().distanceToSqr(Vec3.atCenterOf(pos)) > 7.5 * 7.5) return;
        s.swingTokens -= 1;
        swing(lvl, d, sp, s, pos);
    }

    private static Layer layerAtY(AbyssData d, int y) {
        for (Layer l : d.layers.values()) if (l.y == y) return l;
        return null;
    }

    /** One swing at a pit block (no rate limit: tests call this directly). False if it wasn't a pit cell. */
    public static boolean swing(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, BlockPos pos) {
        if (!(lvl.getBlockState(pos).getBlock() instanceof PitBlock pb)) return false;
        int y = pos.getY();
        if (pb.pillar) {
            for (int dy = 1; dy <= 2; dy++) {
                Layer l = layerAtY(d, y - dy);
                if (l != null && l.inside(pos.getX(), pos.getZ())) {
                    byte c = l.cell[l.idx(pos.getX(), pos.getZ())];
                    if (c == Layer.ANCHOR || c == Layer.CORE) {
                        y -= dy;
                        break;
                    }
                }
            }
        }
        Layer l = layerAtY(d, y);
        if (l == null || !l.inside(pos.getX(), pos.getZ())) return false;
        int center = l.idx(pos.getX(), pos.getZ());
        if (l.cell[center] == Layer.AIR) return false;
        if (team == Team.EMPTY) team = Team.of(d, lvl.players());
        long now = lvl.getGameTime();
        SkillSet k = s.skills;
        int sector = l.sector(pos.getX(), pos.getZ());
        boolean voidZone = sector == Balance.S_VOIDZONE;
        // combo
        int window = Balance.COMBO_WINDOW_TICKS + (k.has(M03) ? 5 : 0);
        if (k.has(M11)) window = 8;
        if (voidZone && !k.has(D10)) window = Math.min(window, Balance.VOIDZONE_COMBO_TICKS);
        if (now - s.lastHitTick <= window || com.dragon.drill.game.pet.Pets.comboLocked(s, now)) s.combo++;
        else s.combo = Math.max(k.has(M07) ? s.combo / 2 : 0, k.has(C20) ? Math.min(s.combo, 10 * team.n) : 0) + 1;
        s.lastHitTick = now;
        s.lastHitPos = new BlockPos(pos.getX(), l.y, pos.getZ());
        if (s.combo >= 150) achieve(sp, s, d, Achievement.COMBO_150);
        boolean fever = feverOn(d, now);
        // damage
        BigNum dmg = Balance.power(s.level(Upgrade.POWER), milestone(s)).mul(swingMultiplier(s, d, now, fever));
        double cc = Balance.critChance(s.level(Upgrade.CRIT)) + (k.has(M05) ? 0.04 : 0) + 0.02 * team.others(C06, s)
                + (now < s.critBoostUntil ? 0.2 : 0) + (fever && k.has(F12) ? 0.2 : 0)
                + (voidZone ? Balance.VOIDZONE_CRIT + (k.has(D10) ? 0.1 : 0) : 0)
                + 0.01 * k.rank(M14) + (fever ? 0.02 * k.rank(F18) : 0) + (now < s.toolCritUntil ? 0.15 : 0) + com.dragon.drill.game.pet.Pets.critAdd(s, now) + (k.has(C19) ? Math.min(0.05, 0.01 * (team.n - 1)) : 0);
        double sc = (k.has(M08) ? 0.015 : Balance.SUPER_CRIT_CHANCE) + 0.001 * k.rank(M17);
        if (now < s.handOfGodUntil) {
            cc *= 2;
            sc *= 2;
        }
        byte kind = EffectBatchPacket.BREAK;
        boolean crit = false;
        RandomSource rnd = lvl.random;
        if (s.weakPos != null && now <= s.weakUntil && s.weakPos.getX() == pos.getX() && s.weakPos.getZ() == pos.getZ()
                && s.weakPos.getY() == l.y) {
            dmg = dmg.mul(Balance.WEAK_MULT);
            kind = EffectBatchPacket.WEAK;
            crit = true;
            s.weakPos = null;
            s.weakHits++;
            if (s.weakHits >= 20) achieve(sp, s, d, Achievement.WEAK_20);
            addFever(lvl, d, Balance.WEAK_FEVER * Balance.feverNeed(Math.max(1, team.n)), now);
        } else {
            double r = rnd.nextDouble();
            if (r < sc) {
                dmg = dmg.mul(Balance.SUPER_CRIT_MULT);
                kind = EffectBatchPacket.SUPER;
                crit = true;
            } else if (r < sc + cc) {
                dmg = dmg.mul((k.has(M05) ? 6 : Balance.CRIT_MULT) + 0.3 * k.rank(M16));
                kind = EffectBatchPacket.CRIT;
                crit = true;
            }
        }
        if (crit) {
            s.crits++;
            if (s.crits >= 200) achieve(sp, s, d, Achievement.CRITS_200);
        }
        if (k.has(M12) && s.combo >= 100 && rnd.nextDouble() < 0.10) {
            dmg = dmg.mul(3);
            kind = EffectBatchPacket.TRIPLE;
        }
        // fever gauge
        double gain = (1 + (k.has(F01) ? 0.2 : 0) + (k.has(C05) ? 0.35 : 0) + 0.06 * k.rank(F13)
                + 0.03 * k.rank(C18) * (team.n - 1)) * (k.has(C11) ? 3 : 1) * com.dragon.drill.game.pet.Pets.feverGain(s)
                * (now < s.feverPenaltyUntil ? 0.25 : 1) * (sector == Balance.S_HARD ? Balance.HARD_FEVER : 1)
                * (crit && k.has(F04) ? 2 : 1);
        addFever(lvl, d, gain, now);
        // targets
        int tier = Math.min(Balance.TIER_MAX, Balance.baseTier(l.radius) + s.level(Upgrade.RANGE) + (k.has(D11) ? 1 : 0));
        List<long[]> broken = new ArrayList<>();
        int hitCount = 0;
        for (long[] t : targets(d, l, pos.getX(), pos.getZ(), tier, sp)) {
            Layer tl = d.layers.get(t[0]);
            if (tl == null) continue;
            int i = (int) t[1];
            boolean isCenter = tl == l && i == center;
            if (hitCell(lvl, d, sp, s, tl, i, dmg, kind, isCenter, false, !isCenter, now)) broken.add(t);
            hitCount++;
        }
        if (broken.size() >= 50) achieve(sp, s, d, Achievement.BIG_SWING);
        chain(lvl, d, sp, s, broken, false, now);
        checkLayerBreak(lvl, d);
        return hitCount > 0;
    }

    /** Everything that multiplies a swing (not the crit / weak point). */
    static double swingMultiplier(PlayerState s, AbyssData d, long now, boolean fever) {
        SkillSet k = s.skills;
        double add = 1 + (k.has(M01) ? 0.25 : 0) + (k.has(M06) ? Math.min(1, 0.02 * (s.combo / 5)) : 0)
                + (k.has(C01) ? Math.min(0.8, 0.1 * (team.n - 1)) : 0)
                + 0.06 * k.rank(M13) + Math.min(0.6, 0.03 * k.rank(C13) * (team.n - 1)) + 0.02 * team.othersRank(C15, s)
                + (team.has(C21) ? 0.1 : 0) + (now < d.rallyUntil ? 0.3 : 0)
                + (k.has(T21) ? 0.05 * Math.min(10, s.toolStacks) : 0)
                + com.dragon.drill.game.pet.Pets.powerAdd(s);
        double perHit = k.has(M11) ? 0.06 : 0.02;
        int cap = (Balance.comboCap(s.level(Upgrade.COMBO)) + (k.has(M09) ? 50 : 0) + 10 * k.rank(M15)) * (k.has(M11) ? 2 : 1);
        double m = add * (1 + perHit * Math.min(s.combo, cap)) * relic(s, d);
        if (fever) m *= feverMultFor(s, d);
        if (preIgnition(s, d, now)) m *= 3;
        if (k.has(A11)) m *= 0.1;
        if (k.has(C11)) m *= 0.4;
        m *= Math.pow(1.6, team.others(C11, s));
        m *= com.dragon.drill.game.pet.Pets.powerMult(d, now);
        if (k.has(D11)) m *= 5;
        return m;
    }

    /** {layer index, cell index} of everything a swing hits. */
    private static List<long[]> targets(AbyssData d, Layer l, int x, int z, int tier, ServerPlayer sp) {
        List<long[]> out = new ArrayList<>();
        if (tier >= 6) {
            int layers = tier == 6 ? 1 : 2;
            for (long k = l.index; k < l.index + layers; k++) {
                Layer tl = d.layers.get(k);
                if (tl == null) continue;
                for (int i = 0; i < tl.cell.length; i++) if (tl.cell[i] != Layer.AIR) out.add(new long[]{k, i});
            }
            return out;
        }
        if (tier == 1) {
            boolean alongX = sp.getDirection().getAxis() == net.minecraft.core.Direction.Axis.Z;
            for (int o = -1; o <= 1; o++) {
                int tx = alongX ? x + o : x, tz = alongX ? z : z + o;
                if (l.inside(tx, tz)) out.add(new long[]{l.index, l.idx(tx, tz)});
            }
            return out;
        }
        int r = switch (tier) {
            case 0 -> 0;
            case 2 -> 1;
            case 3 -> 2;
            case 4 -> 4;
            default -> 8;
        };
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (l.inside(x + dx, z + dz) && l.cell[l.idx(x + dx, z + dz)] != Layer.AIR) out.add(new long[]{l.index, l.idx(x + dx, z + dz)});
            }
        }
        return out;
    }

    private static BigNum cellHp(Layer l, byte c, int sector, double crowd) {
        double m = Balance.SECTOR_HP[sector];
        if (c == Layer.ANCHOR) m *= Balance.ANCHOR_HP * (team.has(Relic.W04) ? 0.5 : 1);
        if (c == Layer.METEOR) m *= Balance.METEOR_HP;
        if (c == Layer.CORE) m *= l.trueCore ? Balance.TRUE_CORE_HP : Balance.CORE_HP;
        else if (l.hasCore()) m *= Balance.CORE_LAYER_HP;
        if (sector != Balance.S_RESONANT) m *= 1 - l.resonance;
        if (team.has(Relic.L02) && l.index >= 1 && l.index <= 25) m *= 0.6;
        return Balance.hp(l.index, crowd).mul(m);
    }

    /** Someone is hitting something big: the others can glide there for a few seconds (pick right-click). */
    private static void ping(ServerLevel lvl, AbyssData d, ServerPlayer by, BlockPos pos, long now) {
        if (now < d.pingUntil - 20 && pos.equals(d.pingPos)) return;
        d.pingPos = pos;
        d.pingUntil = now + Balance.PING_TICKS;
        d.pingBy = by.getUUID();
        for (ServerPlayer p : lvl.players()) {
            if (p != by) Network.sendToPlayer(p, new FxPacket(FxPacket.PING, pos, 0, Balance.PING_TICKS));
        }
    }

    /** Damages one cell; true if it broke. */
    static boolean hitCell(ServerLevel lvl, AbyssData d, ServerPlayer owner, PlayerState s, Layer l, int i, BigNum dmg,
                                   byte kind, boolean isCenter, boolean drill, boolean range, long now) {
        byte c = l.cell[i];
        if (c == Layer.AIR) return false;
        SkillSet k = s.skills;
        int x = l.x(i), z = l.z(i);
        int sector = l.sector(x, z);
        double m = 1;
        if (range && k.has(D03)) m *= 1.25;
        if (range) m *= 1 + 0.06 * k.rank(D14);
        if ((sector == Balance.S_HARD || c == Layer.ANCHOR || c == Layer.CORE) && k.has(M04)) m *= 1.4;
        if (c == Layer.ANCHOR && k.has(D04)) m *= 1.6;
        if (c == Layer.ANCHOR) m *= 1 + 0.1 * k.rank(D15);
        if ((c == Layer.ANCHOR || c == Layer.CORE) && drill && k.has(A08)) m *= 2.5;
        if ((c == Layer.ANCHOR || c == Layer.CORE) && drill) m *= 1 + 0.15 * k.rank(A16);
        if (c == Layer.ANCHOR || c == Layer.CORE) m *= ToolSkills.anchorBonus(s);
        if (c == Layer.ANCHOR || c == Layer.CORE) m *= com.dragon.drill.game.pet.Pets.bossMult(s);
        if (!drill) {
            int si = l.sectorIndex(x, z);
            if (k.has(C08) && l.sectorHitBy[si] != null && !l.sectorHitBy[si].equals(s.id) && now - l.sectorHitTick[si] <= 40) m *= 1.4;
            l.sectorHitBy[si] = s.id;
            l.sectorHitTick[si] = now;
        }
        if (c == Layer.CORE) {
            l.coreHitters.put(s.id, now);
            long n = l.coreHitters.values().stream().filter(t -> now - t <= 60).count();
            m *= 1 + 0.5 * (n - 1);
        }
        if (!drill && (c == Layer.DIAMOND || c == Layer.VOID || c == Layer.ANCHOR || c == Layer.CORE || c == Layer.METEOR)) {
            ping(lvl, d, owner, new BlockPos(x, l.y, z), now);
        }
        double crowd = Balance.crowd(Math.max(1, team.n));
        BigNum acc = l.damage.getOrDefault(i, BigNum.ZERO).add(m == 1 ? dmg : dmg.mul(m));
        if (acc.gte(cellHp(l, c, sector, crowd))) {
            breakCell(lvl, d, owner, s, l, i, kind, drill, range, now);
            return true;
        }
        l.damage.put(i, acc);
        if (isCenter) effect(new BlockPos(x, l.y, z), m == 1 ? dmg : dmg.mul(m), EffectBatchPacket.DAMAGE, owner);
        return false;
    }

    private static void breakCell(ServerLevel lvl, AbyssData d, ServerPlayer owner, PlayerState s, Layer l, int i, byte kind,
                                  boolean drill, boolean range, long now) {
        byte c = l.cell[i];
        int x = l.x(i), z = l.z(i);
        int sector = l.sector(x, z);
        BlockPos pos = new BlockPos(x, l.y, z);
        l.cell[i] = Layer.AIR;
        l.alive--;
        l.damage.remove(i);
        l.contrib.merge(s.id, 1, Integer::sum);
        d.blocks++;
        Pit.removeCell(l, i, c);
        if (particleBudget-- > 0) lvl.levelEvent(2001, pos, Block.getId(DrillContent.blockFor(l.index, c, sector)));
        SkillSet k = s.skills;
        boolean fever = feverOn(d, now);
        double crowd = Balance.crowd(Math.max(1, team.n));
        double sectorValue = sector == Balance.S_RICH ? (k.has(E08) ? 4.5 : 3) : Balance.SECTOR_VALUE[sector];
        BigNum base = Balance.value(l.index, crowd).mul(Balance.valueMult(s.level(Upgrade.VALUE), milestone(s)))
                .mul(relic(s, d) * gMult(s, d, now, drill, range) * (fever ? feverMultFor(s, d) : 1) * sectorValue);
        if (k.has(M19) && (kind == EffectBatchPacket.CRIT || kind == EffectBatchPacket.SUPER || kind == EffectBatchPacket.WEAK)) {
            base = base.mul(1.5);
        }
        double vein = (k.has(J10) ? 1.35 : 1) * (l.event == Layer.EV_NEON ? Balance.NEON_VALUE : 1) * (1 + 0.04 * k.rank(J16))
                * (fever && k.has(F19) ? 1.3 : 1) * (drill && k.has(J19) ? 1.5 : 1) * ToolSkills.veinBonus(s) * com.dragon.drill.game.pet.Pets.veinMult(s);
        double goldMult = (k.has(J03) ? 45 : Balance.GOLD_MULT) + 3 * k.rank(J14);
        double replay = (k.has(J09) ? 0.05 : 0) + 0.01 * k.rank(J18);
        double hotJackpot = fever && k.has(F21) ? 2 : 1;
        switch (c) {
            case Layer.METEOR -> {
                pay(owner, s, base.mul(Balance.METEOR_VALUE), false, pos, EffectBatchPacket.GOLD, 0, now);
                if (fever) extendFever(d, 40, 120);
                else addFever(lvl, d, Balance.METEOR_FEVER * Balance.feverNeed(Math.max(1, team.n)), now);
            }
            case Layer.GOLD -> {
                BigNum v = base.mul(goldMult * (k.has(J11) ? 0.2 : 1) * vein * com.dragon.drill.game.pet.Pets.goldMult(s));
                pay(owner, s, v, false, pos, EffectBatchPacket.GOLD, replay, now);
                if (k.has(F20)) addFever(lvl, d, 0.02 * Balance.feverNeed(Math.max(1, team.n)), now);
                s.golds++;
                if (s.golds >= 50) achieve(owner, s, d, Achievement.GOLD_50);
                if (k.has(C07)) d.teamGUntil = now + 100;
                if (k.has(J04) && lvl.random.nextDouble() < 0.15) {
                    int n = randomNeighbor(l, i, lvl.random);
                    if (n >= 0 && l.cell[n] == Layer.STONE) {
                        l.cell[n] = Layer.GOLD;
                        Pit.placeCell(l, n);
                    }
                }
            }
            case Layer.DIAMOND -> {
                BigNum v = base.mul(Balance.DIAMOND_MIN_MULT).max(s.rate.mul(k.has(J06) ? 45 : Balance.DIAMOND_SECONDS))
                        .mul((k.has(J11) ? 3 : 1) * vein * (1 + 0.08 * k.rank(J15)) * hotJackpot);
                pay(owner, s, v, true, pos, EffectBatchPacket.DIAMOND, replay, now);
                jackpot(lvl, d, owner, s, v, BannerPacket.DIAMOND);
                d.diamonds++;
                com.dragon.drill.game.pet.Pets.onVein(owner, s, false);
                if (fever) achieve(owner, s, d, Achievement.FEVER_DIAMOND);
                if (k.has(J08)) addFever(lvl, d, 0.25 * Balance.feverNeed(Math.max(1, team.n)), now);
                if (k.has(C07)) d.teamGUntil = now + 100;
            }
            case Layer.VOID -> {
                BigNum v = base.mul(Balance.VOID_MIN_MULT).max(s.rate.mul(k.has(J12) ? 3600 : Balance.VOID_SECONDS))
                        .mul((k.has(J11) ? 5 : 1) * vein * hotJackpot);
                pay(owner, s, v, true, pos, EffectBatchPacket.VOID, replay, now);
                jackpot(lvl, d, owner, s, v, BannerPacket.VOID);
                d.voids++;
                com.dragon.drill.game.pet.Pets.onVein(owner, s, true);
                achieve(owner, s, d, Achievement.VOID);
                if (k.has(J08)) addFever(lvl, d, Balance.feverNeed(Math.max(1, team.n)), now);
                if (k.has(J12)) s.handOfGodUntil = now + 600;
                if (k.has(C07)) d.teamGUntil = now + 100;
                resound(lvl, d, now);
            }
            case Layer.ANCHOR -> {
                pay(owner, s, base.mul(Balance.ANCHOR_VALUE * (k.has(E11) ? 0.2 : 1)), false, pos, EffectBatchPacket.ANCHOR, 0, now);
                if (k.has(D20)) d.rallyUntil = now + 100;
                l.anchorsLeft--;
                if (l.firstAnchorBreak < 0) l.firstAnchorBreak = now;
                s.anchorsBroken++;
                if (s.anchorsBroken >= 3) achieve(owner, s, d, Achievement.ANCHORS_3);
                if (fever && k.has(F05)) extendFever(d, 30, 120);
                bannerToPit(lvl, new BannerPacket(BannerPacket.ANCHOR, BigNum.ZERO, owner.getGameProfile().getName(),
                        (long) (l.anchorsTotal - l.anchorsLeft) * 100 + l.anchorsTotal));
                fxToPit(lvl, new FxPacket(FxPacket.ANCHOR, pos, 3, 20));
                if (k.has(D12) && !inShockwave) shockwave(lvl, d, owner, s, l, now);
            }
            case Layer.CORE -> {
                pay(owner, s, base.mul(Balance.CORE_HP * (k.has(E11) ? 0.2 : 1)), false, pos, EffectBatchPacket.CORE, 0, now);
                l.coreLeft--;
                if (l.coreLeft <= 0) coreDown(lvl, d, l, pos, now);
            }
            default -> {
                double m = (k.has(E11) ? 0.2 : 1) * (k.has(J11) ? 0.2 : 1);
                boolean lucky = kind == EffectBatchPacket.SUPER && k.has(J07) && lvl.random.nextDouble() < 0.01
                        || drill && k.has(J21) && lvl.random.nextDouble() < 0.005;
                if (lucky) m *= goldMult;
                pay(owner, s, m == 1 ? base : base.mul(m), false, pos, lucky ? EffectBatchPacket.GOLD : kind, 0, now);
            }
        }
        if (sector == Balance.S_RESONANT) {
            l.resonance = Math.min(Balance.RESONANCE_CAP, l.resonance + Balance.RESONANCE_STEP * (k.has(D07) ? 1.8 : 1));
        }
        com.dragon.drill.game.pet.Pets.onBreak(owner, s, d);
    }

    /** Pays G (replay: the chance to pay twice, J09 / J18) and shows the number. */
    private static void pay(ServerPlayer owner, PlayerState s, BigNum v, boolean jackpot, BlockPos pos, byte kind, double replay,
                            long now) {
        earn(owner, s, v, jackpot, now);
        AbyssData rd = data(owner.server);
        if (v.compareTo(rd.bestHit) > 0) {
            rd.bestHit = v;
            rd.bestHitBy = s.name;
        }
        effect(pos, v, kind, owner);
        if (replay > 0 && owner.getRandom().nextDouble() < replay) {
            earn(owner, s, v, jackpot, now);
            effect(pos.above(), v, kind, owner);
        }
    }

    static void earn(ServerPlayer p, PlayerState s, BigNum v, boolean jackpot, long now) {
        ToolSkills.onEarn(s, v);
        s.g = s.g.add(v);
        if (!jackpot) s.earnedThisSecond = s.earnedThisSecond.add(v);
        AbyssData rd = data(p.server);
        if (s.g.compareTo(rd.richest) > 0) {
            rd.richest = s.g;
            rd.richestBy = s.name;
        }
        long unit = s.g.unitIndex();
        if (unit > s.lastUnit) {
            s.lastUnit = unit;
            if (s.skills.has(E10)) s.unitBoostUntil = now + 200;
            AbyssData d = data(p.server);
            if (s.skills.has(E21) && feverOn(d, now)) extendFever(d, 40, 120);
            if (unit >= 4) achieve(p, s, d, Achievement.UNIT_T);
            // X04: a new unit gives everyone 3 s of fever (at most every 20 s)
            if (s.has(Relic.X04) && !feverOn(d, now) && now >= d.x04Until) {
                d.feverUntil = now + 60;
                d.feverExtended = d.feverBonusMult = d.feverBoosts = 0;
                d.x04Until = now + 400;
                bannerToPit(p.serverLevel(), new BannerPacket(BannerPacket.MINI_FEVER, BigNum.ZERO, s.name, 0));
            }
        }
    }

    /** C12: in fever, a void crystal or a core gives everyone +5 s and +5 multiplier (3 times a fever). */
    private static void resound(ServerLevel lvl, AbyssData d, long now) {
        if (!team.has(C12) || !feverOn(d, now) || d.feverBoosts >= 3) return;
        d.feverBoosts++;
        d.feverBonusMult += 5;
        d.feverUntil += 100;
    }

    /** D12: breaking an anchor hits every block of the layer for 5% of its HP. */
    private static void shockwave(ServerLevel lvl, AbyssData d, ServerPlayer owner, PlayerState s, Layer l, long now) {
        inShockwave = true;
        double crowd = Balance.crowd(Math.max(1, team.n));
        for (int i = 0; i < l.cell.length; i++) {
            byte c = l.cell[i];
            if (c == Layer.AIR) continue;
            BigNum hp = cellHp(l, c, l.sector(l.x(i), l.z(i)), crowd);
            BigNum acc = l.damage.getOrDefault(i, BigNum.ZERO).add(hp.mul(0.05));
            if (acc.gte(hp)) breakCell(lvl, d, owner, s, l, i, EffectBatchPacket.CHAIN, false, true, now);
            else l.damage.put(i, acc);
        }
        inShockwave = false;
    }

    /** The core (boss rock) broke: everyone who hit it gets a diamond's worth and SP. */
    private static void coreDown(ServerLevel lvl, AbyssData d, Layer l, BlockPos pos, long now) {
        fxToPit(lvl, new FxPacket(FxPacket.CORE, pos, l.trueCore ? 8 : 4, 30));
        resound(lvl, d, now);
        if (l.trueCore) {   // X06: RP for everyone who hit it, and the whole server's G x1.5 (3 times at most)
            if (d.eternal < 3) d.eternal++;
            for (ServerPlayer p : lvl.players()) {
                PlayerState s = d.player(p.getUUID());
                if (l.coreHitters.containsKey(p.getUUID())) s.rpBonus++;
                Network.sendToPlayer(p, new BannerPacket(BannerPacket.TRUE_CORE, BigNum.ZERO, "", d.eternal));
            }
        }
        for (ServerPlayer p : lvl.players()) {
            if (!l.coreHitters.containsKey(p.getUUID())) continue;
            PlayerState s = d.player(p.getUUID());
            SkillSet k = s.skills;
            double crowd = Balance.crowd(Math.max(1, team.n));
            BigNum base = Balance.value(l.index, crowd).mul(Balance.valueMult(s.level(Upgrade.VALUE), milestone(s)))
                    .mul(relic(s, d) * gMult(s, d, now, false, false));
            BigNum v = base.mul(Balance.DIAMOND_MIN_MULT).max(s.rate.mul(Balance.DIAMOND_SECONDS))
                    .mul((k.has(E06) ? 2.5 : 1) * (k.has(E11) ? 5 : 1) * (1 + 0.15 * k.rank(E16)));
            earn(p, s, v, true, now);
            s.spBonus += k.has(E06) ? 2 : 1;
            com.dragon.drill.game.pet.Pets.onCore(p, s, l.index);
            if (feverOn(d, now) && k.has(F05)) extendFever(d, 30, 120);
            achieve(p, s, d, Achievement.CORE);
            sendSkills(p, s, d);
            Network.sendToPlayer(p, new BannerPacket(BannerPacket.CORE, v, "", k.has(E06) ? 2 : 1));
        }
    }

    private static int randomNeighbor(Layer l, int i, RandomSource r) {
        int x = l.x(i), z = l.z(i);
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int start = r.nextInt(4);
        for (int t = 0; t < 4; t++) {
            int[] dd = dirs[(start + t) % 4];
            int nx = x + dd[0], nz = z + dd[1];
            if (l.inside(nx, nz) && l.cell[l.idx(nx, nz)] != Layer.AIR) return l.idx(nx, nz);
        }
        return -1;
    }

    /** Chain breaks: each broken block may take a neighbour with it (no HP check), several steps deep. */
    static void chain(ServerLevel lvl, AbyssData d, ServerPlayer owner, PlayerState s, List<long[]> broken, boolean drill,
                              long now) {
        if (broken.isEmpty()) return;
        SkillSet k = s.skills;
        double c = Balance.chainChance(s.level(Upgrade.CHAIN)) + (k.has(D01) ? 0.05 : 0) + 0.01 * k.rank(D13)
                + (k.has(D19) && team.n > 1 ? 0.05 : 0);
        if (k.has(D11)) c = 1;
        if (now < s.handOfGodUntil) c *= 2;
        if (drill) c = (k.has(A05) ? c * 0.5 : 0) + 0.04 * k.rank(A18);
        else c += ToolSkills.chainBonus(s);
        if (c <= 0) return;
        int depth = k.has(D06) ? 5 : Balance.CHAIN_MAX;
        int budget = 2000;
        RandomSource r = lvl.random;
        for (long[] b : broken) {
            Layer l = d.layers.get(b[0]);
            if (l == null) continue;
            int cur = (int) b[1];
            for (int step = 0; step < depth && r.nextDouble() < c && budget-- > 0; step++) {
                int n = randomNeighbor(l, cur, r);
                if (n < 0 || l.cell[n] == Layer.CORE) break;
                breakCell(lvl, d, owner, s, l, n, EffectBatchPacket.CHAIN, drill, true, now);
                cur = n;
            }
        }
    }

    // ------------------------------------------------------------ drill / weak points

    private static void drill(ServerLevel lvl, AbyssData d, ServerPlayer p, PlayerState s, long now) {
        Layer f = d.floor();
        if (f == null || f.alive <= 0) return;
        SkillSet k = s.skills;
        int targets = 1 + (k.has(A02) ? 1 : 0) + (k.has(A09) ? 2 : 0) + (k.has(A19) ? 1 : 0);
        if (s.drillTargets.length != targets) s.drillTargets = new BlockPos[targets];
        boolean fever = feverOn(d, now);
        double m = (1 + (k.has(A01) ? 0.4 : 0) + (k.has(A07) && now - s.lastHitTick <= 20 ? 0.4 : 0) + 0.1 * k.rank(A13)
                + (k.has(A20) ? 0.1 * s.level(Upgrade.RANGE) : 0)) * (k.has(A11) ? 6 : 1) * (now < s.drillBoostUntil ? 3 : 1)
                * Math.pow(1.3, k.has(A12) ? team.n - 1 : 0) * relic(s, d) * (fever ? feverMultFor(s, d) : 1)
                * (preIgnition(s, d, now) ? 3 : 1) * 4 / 20.0;
        BigNum dmg = Balance.drillBase(s.level(Upgrade.DRILL)).mul(Balance.power(s.level(Upgrade.POWER), milestone(s))).mul(m);
        List<long[]> broken = new ArrayList<>();
        for (int t = 0; t < targets; t++) {
            int i = -1;
            BlockPos cur = s.drillTargets[t];
            if (cur != null && cur.getY() == f.y && f.inside(cur.getX(), cur.getZ()) && f.cell[f.idx(cur.getX(), cur.getZ())] != Layer.AIR) {
                i = f.idx(cur.getX(), cur.getZ());
            }
            if (i < 0) i = pickDrillTarget(f, k.has(A04), lvl.random);
            if (i < 0) return;
            s.drillTargets[t] = new BlockPos(f.x(i), f.y, f.z(i));
            BigNum hit = dmg;
            byte kind = EffectBatchPacket.DRILL;
            double drillCrit = (k.has(A11) ? Balance.critChance(s.level(Upgrade.CRIT)) : 0) + (k.has(J20) ? 0.03 : 0);
            if (drillCrit > 0 && lvl.random.nextDouble() < drillCrit) {
                hit = hit.mul(Balance.CRIT_MULT);
                kind = EffectBatchPacket.CRIT;
            }
            if (hitCell(lvl, d, p, s, f, i, hit, kind, false, true, false, now)) {
                broken.add(new long[]{f.index, i});
                s.drillTargets[t] = null;
            }
            s.drillHits++;
            if (k.has(A10) && s.drillHits % 10 == 0) addFever(lvl, d, 1, now);
            if (k.has(A17)) addFever(lvl, d, 0.03 * k.rank(A17), now);
        }
        chain(lvl, d, p, s, broken, true, now);
    }

    private static int pickDrillTarget(Layer f, boolean seeker, RandomSource r) {
        int n = f.cell.length;
        if (seeker) {
            int start = r.nextInt(n);
            for (int t = 0; t < n; t++) {
                int i = (start + t) % n;
                byte c = f.cell[i];
                if (c == Layer.GOLD || c == Layer.DIAMOND || c == Layer.VOID || c == Layer.ANCHOR || c == Layer.CORE) return i;
            }
        }
        for (int t = 0; t < 40; t++) {
            int i = r.nextInt(n);
            if (f.cell[i] != Layer.AIR) return i;
        }
        for (int i = 0; i < n; i++) if (f.cell[i] != Layer.AIR) return i;
        return -1;
    }

    /** Every 3-5 s while digging: a glowing block near where you dig. Hit it within 1.5 s for x10. */
    private static void weakPoint(ServerPlayer p, PlayerState s, AbyssData d, long now) {
        if (now < s.nextWeak) return;
        RandomSource r = p.getRandom();
        s.nextWeak = now + Balance.WEAK_MIN_TICKS + r.nextInt(Balance.WEAK_MAX_TICKS - Balance.WEAK_MIN_TICKS + 1);
        Layer f = d.floor();
        if (f == null || s.lastHitPos == null || now - s.lastHitTick > 60) return;
        for (int t = 0; t < 15; t++) {
            int x = s.lastHitPos.getX() + r.nextInt(11) - 5, z = s.lastHitPos.getZ() + r.nextInt(11) - 5;
            if (!f.inside(x, z)) continue;
            byte c = f.cell[f.idx(x, z)];
            if (c == Layer.STONE || c == Layer.GOLD) {
                s.weakPos = new BlockPos(x, f.y, z);
                s.weakUntil = now + Balance.WEAK_LIFE_TICKS;
                Network.sendToPlayer(p, new FxPacket(FxPacket.WEAK_POINT, s.weakPos, 0, Balance.WEAK_LIFE_TICKS));
                return;
            }
        }
    }

    // ------------------------------------------------------------ layer break

    private static double breakThreshold(Layer l) {
        return Balance.breakRatio(l.radius) - (team.has(D12) ? 0.15 : 0) - 0.01 * team.top(D17);
    }

    static void checkLayerBreak(ServerLevel lvl, AbyssData d) {
        Layer l = d.floor();
        if (l == null || l.hasCore()) return;
        long now = lvl.getGameTime();
        if (now - d.lastLayerBreak < Balance.LAYER_BREAK_COOLDOWN_TICKS) return;
        boolean anchorsDone = l.anchorsTotal > 0 && l.anchorsLeft <= 0;
        if (l.brokenFraction() >= breakThreshold(l) || anchorsDone || l.alive <= 0) layerBreak(lvl, d, l, now);
    }

    /** The floor falls: the rest of it is paid out (split by who dug it), the next layer becomes the floor. */
    private static void layerBreak(ServerLevel lvl, AbyssData d, Layer l, long now) {
        d.lastLayerBreak = now;
        List<ServerPlayer> pit = lvl.players();
        int rest = l.alive;
        // sync collapse: all anchors broken within a few seconds
        double sync = 1;
        if (l.anchorsTotal > 0 && l.anchorsLeft <= 0 && l.firstAnchorBreak >= 0
                && now - l.firstAnchorBreak <= (team.has(C04) ? 180 : Balance.SYNC_TICKS) + (team.has(Relic.W04) ? 60 : 0)
                + 10 * team.top(C17)) {
            sync = Balance.SYNC_MULT * (team.has(C04) ? 1.5 : 1);
            bannerToPit(lvl, new BannerPacket(BannerPacket.SYNC, BigNum.ZERO, "", 0));
            addFever(lvl, d, 0.3 * Balance.feverNeed(Math.max(1, team.n)), now);
        }
        int totalContrib = 0;
        UUID mvp = null;
        int best = -1;
        for (Map.Entry<UUID, Integer> e : l.contrib.entrySet()) {
            totalContrib += e.getValue();
            if (e.getValue() > best) {
                best = e.getValue();
                mvp = e.getKey();
            }
        }
        String mvpName = mvp == null ? "" : d.player(mvp).name;
        int mvpPct = totalContrib == 0 ? 0 : (int) Math.round(100.0 * best / totalContrib);
        double crowd = Balance.crowd(Math.max(1, team.n));
        boolean fever = feverOn(d, now);
        int n = Math.max(1, pit.size());
        BigNum paid = BigNum.ZERO;
        for (ServerPlayer p : pit) {
            PlayerState s = d.player(p.getUUID());
            SkillSet k = s.skills;
            double share = 0.2 / n + (totalContrib == 0 ? 0.8 / n : 0.8 * l.contrib.getOrDefault(s.id, 0) / totalContrib);
            double bonus = (k.has(E02) ? 1.5 : Balance.LAYER_BREAK_BONUS) * (k.has(E09) ? 1.6 : 1) * (k.has(E11) ? 12 : 1)
                    * (1 + 0.08 * k.rank(E15));
            BigNum v = Balance.value(l.index, crowd).mul(Balance.valueMult(s.level(Upgrade.VALUE), milestone(s)))
                    .mul(relic(s, d) * gMult(s, d, now, false, false) * (fever ? feverMultFor(s, d) : 1)
                            * rest * bonus * sync * share);
            earn(p, s, v, false, now);
            paid = paid.add(v);
            com.dragon.drill.game.pet.Pets.onLayerBreak(p, s, l.index);
            if (sync > 1 && l.contrib.containsKey(s.id)) achieve(p, s, d, Achievement.SYNC);
            if (s.id.equals(mvp)) {
                s.mvps++;
                d.mvpCounts.merge(s.name, 1, Integer::sum);
                if (s.mvps >= 5) achieve(p, s, d, Achievement.MVP_5);
            }
            if (k.has(M10)) s.critBoostUntil = now + 60;
            if (k.has(E04)) s.gBoostUntil = now + 100;
            if (k.has(A21)) s.drillBoostUntil = now + 100;
            Network.sendToPlayer(p, new BannerPacket(BannerPacket.LAYER_BREAK, v, mvpName, (l.index + 1) * 1000 + mvpPct));
        }
        // S01: offline players with the Shared Vault get 5% of an average share
        BigNum vault = paid.mul(0.05 / n);
        Set<UUID> online = new HashSet<>();
        for (ServerPlayer p : lvl.getServer().getPlayerList().getPlayers()) online.add(p.getUUID());
        for (PlayerState s : d.players.values()) if (s.has(Relic.S01) && !online.contains(s.id)) s.g = s.g.add(vault);
        BlockPos origin = BlockPos.ZERO;
        for (ServerPlayer p : pit) {
            PlayerState s = d.player(p.getUUID());
            if (s.lastHitPos != null && now - s.lastHitTick < 40) origin = s.lastHitPos;
        }
        Pit.ripple(l, origin.getX(), origin.getZ());
        fxToPit(lvl, new FxPacket(FxPacket.LAYER_BREAK, new BlockPos(origin.getX(), l.y, origin.getZ()), l.radius, 20));
        d.layers.remove(l.index);
        advance(lvl, d, l.index + 1, now);
        if (team.has(E20)) addFever(lvl, d, 0.08 * team.count[E20.ordinal()] * Balance.feverNeed(Math.max(1, team.n)), now);
        for (ServerPlayer p : List.copyOf(pit)) {
            if (d.player(p.getUUID()).skills.has(D05)) landingBlast(lvl, d, p, d.player(p.getUUID()), p.getBlockX(), p.getBlockZ(), now);
        }
    }

    /** D05: a blast where you land (after a layer break or a glide). */
    private static void landingBlast(ServerLevel lvl, AbyssData d, ServerPlayer p, PlayerState s, int px, int pz, long now) {
        Layer next = d.floor();
        if (next == null) return;
        BigNum dmg = Balance.power(s.level(Upgrade.POWER), milestone(s)).mul(3 * relic(s, d));
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz <= 9 && next.inside(px + dx, pz + dz)) {
                    hitCell(lvl, d, p, s, next, next.idx(px + dx, pz + dz), dmg, EffectBatchPacket.CHAIN, false, false, true, now);
                }
            }
        }
        Network.sendToPlayer(p, new FxPacket(FxPacket.LANDING, new BlockPos(px, next.y, pz), 3, 10));
    }

    /** Meteor layers: every few seconds a meteor is announced (red ring), then hits and leaves a meteor core. */
    private static void meteors(ServerLevel lvl, AbyssData d, long now) {
        Layer f = d.floor();
        if (f == null) return;
        if (f.event == Layer.EV_METEOR && now >= d.nextMeteor && f.alive > 0) {
            d.nextMeteor = now + Balance.METEOR_INTERVAL;
            for (int t = 0; t < 20; t++) {
                int i = lvl.random.nextInt(f.cell.length);
                if (f.cell[i] == Layer.STONE || f.cell[i] == Layer.GOLD) {
                    d.meteors.add(new long[]{f.index, f.x(i), f.z(i), now + Balance.METEOR_DELAY});
                    fxToPit(lvl, new FxPacket(FxPacket.METEOR_WARN, new BlockPos(f.x(i), f.y, f.z(i)), Balance.METEOR_RADIUS,
                            Balance.METEOR_DELAY));
                    break;
                }
            }
        }
        for (java.util.Iterator<long[]> it = d.meteors.iterator(); it.hasNext(); ) {
            long[] m = it.next();
            if (now < m[3]) continue;
            it.remove();
            Layer l = d.layers.get(m[0]);
            if (l == null) continue;
            int cx = (int) m[1], cz = (int) m[2], r = Balance.METEOR_RADIUS;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    if (dx * dx + dz * dz > r * r || !l.inside(cx + dx, cz + dz)) continue;
                    int i = l.idx(cx + dx, cz + dz);
                    byte c = l.cell[i];
                    if (c == Layer.AIR || c == Layer.ANCHOR || c == Layer.CORE || c == Layer.DIAMOND || c == Layer.VOID) continue;
                    l.cell[i] = Layer.AIR;
                    l.alive--;
                    l.damage.remove(i);
                    Pit.removeCell(l, i, c);
                }
            }
            int ci = l.idx(cx, cz);
            if (l.cell[ci] == Layer.AIR) {
                l.cell[ci] = Layer.METEOR;
                l.alive++;
                Pit.placeCell(l, ci);
            }
            fxToPit(lvl, new FxPacket(FxPacket.METEOR_IMPACT, new BlockPos(cx, l.y, cz), r, 0));
        }
    }

    /** Pick right-click in the pit while someone's ping is up: glide there. */
    private static boolean glide(ServerPlayer sp, AbyssData d, PlayerState s, long now) {
        if (d.pingPos == null || now >= d.pingUntil || sp.getUUID().equals(d.pingBy) || now < s.glideReadyAt) return false;
        Layer f = d.floor();
        if (f == null) return false;
        ServerLevel lvl = sp.serverLevel();
        BlockPos to = d.pingPos;
        double x = to.getX() + 0.5 + (sp.getRandom().nextBoolean() ? 1.5 : -1.5), z = to.getZ() + 0.5;
        Network.sendToPlayer(sp, new FxPacket(FxPacket.GLIDE, new BlockPos((int) Math.floor(x), f.y + 1, (int) Math.floor(z)), 0, 0));
        sp.teleportTo(lvl, x, f.y + 1, z, sp.getYRot(), sp.getXRot());
        sp.fallDistance = 0;
        s.glideReadyAt = now + (s.skills.has(D02) ? 56 : Balance.GLIDE_COOLDOWN);
        lvl.playSound(null, sp.blockPosition(), SoundEvents.ELYTRA_FLYING, SoundSource.PLAYERS, 0.6f, 2f);
        if (s.skills.has(D05)) landingBlast(lvl, d, sp, s, (int) Math.floor(x), (int) Math.floor(z), now);
        return true;
    }

    /** How wide the pit should be at this depth (W01: earlier; W05: the 129x129 mega pit from depth 60). */
    private static int targetRadius(AbyssData d) {
        if (team.has(Relic.W05) && d.maxDepthRun >= Balance.MEGA_DEPTH) return Balance.RADIUS_MEGA;
        if (d.maxDepthRun >= team.expandDepth()) return Math.max(d.radius, Balance.RADIUS_WIDE);
        return d.radius;
    }

    /** The floor is now layer `depth`: records, range unlocks, widening, looping, the prism scan, collapse ready. */
    private static void advance(ServerLevel lvl, AbyssData d, long depth, long now) {
        long before = d.depth;
        d.depth = depth;
        if (d.depth > d.maxDepthRun) {
            int tiersBefore = Balance.rangeTiersUnlocked(d.maxDepthRun);
            d.maxDepthRun = d.depth;
            int tiers = Balance.rangeTiersUnlocked(d.maxDepthRun);
            if (tiers > tiersBefore) bannerToPit(lvl, new BannerPacket(BannerPacket.RANGE_UNLOCK, BigNum.ZERO, "", tiers));
            // skill points come with the depth: tell everyone online
            if (Balance.depthSkillPoints(d.maxDepthRun) > Balance.depthSkillPoints(d.maxDepthRun - 1)) {
                for (ServerPlayer p : lvl.getServer().getPlayerList().getPlayers()) sendSkills(p, d.player(p.getUUID()), d);
            }
        }
        d.bestDepthEver = Math.max(d.bestDepthEver, d.depth);
        int wantRadius = targetRadius(d);
        if (wantRadius > d.radius) {
            Pit.ensureGenerated(lvl, d, team.chances());
            Pit.expand(lvl, d, wantRadius, team.chances());
            bannerToPit(lvl, new BannerPacket(BannerPacket.EXPAND, BigNum.ZERO, "", 2 * wantRadius + 1));
            fxToPit(lvl, new FxPacket(FxPacket.EXPAND, new BlockPos(0, Pit.yOf(d.depth), 0), wantRadius, 40));
        }
        Pit.ensureGenerated(lvl, d, team.chances());
        Layer floor = d.floor();
        if (floor != null && floor.event != Layer.EV_NONE) {
            bannerToPit(lvl, new BannerPacket(BannerPacket.EVENT, BigNum.ZERO, "", floor.event));
            d.meteors.clear();
            d.nextMeteor = now + 40;
            if (floor.event == Layer.EV_NEON) {   // treasure hunt: the jackpots and anchors glow in the dark
                for (int i = 0; i < floor.cell.length; i++) {
                    byte c = floor.cell[i];
                    if (c == Layer.GOLD || c == Layer.DIAMOND || c == Layer.VOID || c == Layer.ANCHOR) {
                        fxToPit(lvl, new FxPacket(FxPacket.NEON, new BlockPos(floor.x(i), floor.y, floor.z(i)), c, 400));
                    }
                }
            }
        }
        if (d.depth / Balance.SEGMENT > before / Balance.SEGMENT) {
            for (ServerPlayer p : List.copyOf(lvl.players())) toFloor(p, d);
            bannerToPit(lvl, new BannerPacket(BannerPacket.LOOP, BigNum.ZERO, "", d.depth));
        }
        if (!d.prestigeAnnounced && d.maxDepthRun >= Balance.prestigeRequirement(d.prestiges)) {
            d.prestigeAnnounced = true;
            bannerToPit(lvl, new BannerPacket(BannerPacket.PRESTIGE_READY, BigNum.ZERO, "", Balance.relicsFor(d.maxDepthRun)));
        }
        // J10: light pillars over the jackpots of the new floor
        Layer f = d.floor();
        if (f != null) {
            for (ServerPlayer p : lvl.players()) {
                if (!d.player(p.getUUID()).skills.has(J10)) continue;
                for (int i = 0; i < f.cell.length; i++) {
                    if (f.cell[i] == Layer.DIAMOND || f.cell[i] == Layer.VOID) {
                        Network.sendToPlayer(p, new FxPacket(FxPacket.PRISM, new BlockPos(f.x(i), f.y, f.z(i)), 0, 40));
                    }
                }
            }
        }
    }

    // ------------------------------------------------------------ jackpots / achievements

    static void jackpot(ServerLevel lvl, AbyssData d, ServerPlayer finder, PlayerState fs, BigNum v, int type) {
        String name = finder.getGameProfile().getName();
        bannerToPit(lvl, new BannerPacket(type, v, name, 0));
        double give = (fs.skills.has(C11) ? 0.25 : fs.skills.has(C02) ? 0.16 : Balance.SHARE) + 0.01 * fs.skills.rank(J17);
        for (ServerPlayer p : lvl.players()) {
            if (p == finder) continue;
            PlayerState o = d.player(p.getUUID());
            BigNum share = v.mul(give * (o.skills.has(C03) ? 1.25 : 1) * (1 + 0.08 * o.skills.rank(C14)));
            o.g = o.g.add(share);
            Network.sendToPlayer(p, new BannerPacket(BannerPacket.SHARE, share, name, 0));
        }
    }

    private static void achieve(ServerPlayer p, PlayerState s, AbyssData d, Achievement a) {
        if ((s.achievements & a.bit()) != 0) return;
        s.achievements |= a.bit();
        s.spBonus++;
        Network.sendToPlayer(p, new BannerPacket(BannerPacket.ACHIEVEMENT, BigNum.ZERO, "", a.ordinal()));
        sendSkills(p, s, d);
    }

    // ------------------------------------------------------------ effects / sync

    static void effect(BlockPos pos, BigNum amount, byte kind, ServerPlayer owner) {
        EFFECTS.add(new Effect(pos.asLong(), amount, kind, owner.getId()));
    }

    private static void flushEffects(List<ServerPlayer> pit, AbyssData d) {
        if (EFFECTS.isEmpty()) return;
        List<Effect> list;
        if (EFFECTS.size() <= MAX_EFFECTS) {
            list = List.copyOf(EFFECTS);
        } else {   // keep the jackpots and the first ones; the rest becomes one "+ more" number per player
            list = new ArrayList<>();
            Map<Integer, BigNum> rest = new java.util.HashMap<>();
            Map<Integer, Effect> last = new java.util.HashMap<>();
            for (Effect e : EFFECTS) {
                boolean special = e.kind() >= EffectBatchPacket.DIAMOND && e.kind() <= EffectBatchPacket.VOID
                        || e.kind() == EffectBatchPacket.ANCHOR || e.kind() == EffectBatchPacket.WEAK;
                if (special || list.size() < MAX_EFFECTS - 4) list.add(e);
                else {
                    rest.merge(e.owner(), e.amount(), BigNum::add);
                    last.put(e.owner(), e);
                }
            }
            rest.forEach((owner, sum) -> list.add(new Effect(last.get(owner).pos(), sum, EffectBatchPacket.MORE, owner)));
        }
        EFFECTS.clear();
        for (ServerPlayer p : pit) Network.sendToPlayer(p, new EffectBatchPacket(list, d.player(p.getUUID()).combo));
    }

    public static void sendHud(ServerPlayer p, AbyssData d) {
        ServerLevel lvl = level(p.server);
        long now = lvl.getGameTime();
        int n = Math.max(1, lvl.players().size());
        PlayerState s = d.player(p.getUUID());
        int feverTicks = (int) Math.max(0, d.feverUntil - now);
        float fever = feverTicks > 0 ? 1f : (float) Math.min(1, d.feverFill / Balance.feverNeed(n));
        int voteSeconds = d.voteActive() ? (int) Math.max(0, (d.voteEnds - now) / 20) : -1;
        boolean voted = d.voteYes.contains(p.getUUID()) || d.voteNo.contains(p.getUUID());
        Layer f = d.floor();
        float layer = f == null ? 0 : (float) Math.min(1, f.brokenFraction() / breakThreshold(f));
        Network.sendToPlayer(p, new HudSyncPacket(s.g, s.rate, d.depth, d.maxDepthRun, d.bestDepthEver, fever, feverTicks,
                lvl.players().size(), d.prestiges, d.relics, Balance.prestigeRequirement(d.prestiges), d.voteYes.size(),
                d.voteNo.size(), voteSeconds, voted, d.radius, layer, f == null ? 0 : f.anchorsLeft, f == null ? 0 : f.anchorsTotal,
                f == null ? 0 : f.coreLeft, s.spAvailable(d.maxDepthRun), (float) swingMult(s, d, now), (float) feverMultFor(s, d),
                d.collapseAt >= 0 ? (int) (d.collapseAt - now) : -1, f == null ? 0 : f.event,
                d.pingPos != null && now < d.pingUntil && !p.getUUID().equals(d.pingBy) && now >= s.glideReadyAt));
    }

    public static void sendLevels(ServerPlayer p, PlayerState s) {
        Network.sendToPlayer(p, new PlayerSyncPacket(s.levels.clone(), s.tools, s.toolPower.clone(), s.toolTree.clone(), s.tntCharges));
    }

    public static void sendSkills(ServerPlayer p, PlayerState s, AbyssData d) {
        Network.sendToPlayer(p, new SkillSyncPacket(s.skills.toArray(), s.spAvailable(d.maxDepthRun), s.spBought, s.achievements,
                s.relics, s.rpAvailable(d.rpTotal), s.respecUsed));
    }

    static void bannerToPit(ServerLevel lvl, BannerPacket b) {
        for (ServerPlayer p : lvl.players()) Network.sendToPlayer(p, b);
    }

    static void fxToPit(ServerLevel lvl, FxPacket f) {
        for (ServerPlayer p : lvl.players()) Network.sendToPlayer(p, f);
    }

    // ------------------------------------------------------------ for the pets (another package)

    public static int pitPlayers() {
        return team.n;
    }

    public static void earnPublic(ServerPlayer p, PlayerState s, BigNum v, boolean jackpot) {
        earn(p, s, v, jackpot, p.serverLevel().getGameTime());
    }

    /** A pet hits a cell (like the drill: no combo, no ping). */
    public static boolean hitCellPublic(ServerLevel lvl, AbyssData d, ServerPlayer owner, PlayerState s, Layer l, int i, BigNum dmg, byte kind,
                                        long now) {
        return hitCell(lvl, d, owner, s, l, i, dmg, kind, false, true, false, now);
    }

    /** One swing of this player (power, combo, fever, relics, skills). */
    public static BigNum swingDamage(PlayerState s, AbyssData d, long now) {
        return Balance.power(s.level(Upgrade.POWER), milestone(s)).mul(swingMultiplier(s, d, now, feverOn(d, now)));
    }

    /** fraction: of the gauge. */
    public static void addFeverPublic(ServerLevel lvl, AbyssData d, double fraction, long now) {
        addFever(lvl, d, fraction * Balance.feverNeed(Math.max(1, team.n)), now);
    }

    /** What a diamond vein on the floor would pay this player now. */
    public static BigNum diamondWorth(PlayerState s, AbyssData d, long now) {
        Layer f = d.floor();
        double crowd = Balance.crowd(Math.max(1, team.n));
        BigNum base = Balance.value(f == null ? d.depth : f.index, crowd).mul(Balance.valueMult(s.level(Upgrade.VALUE), milestone(s)))
                .mul(relic(s, d) * gMult(s, d, now, false, false));
        return base.mul(Balance.DIAMOND_MIN_MULT).max(s.rate.mul(Balance.DIAMOND_SECONDS));
    }

    public static void jackpotPublic(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, BigNum v) {
        jackpot(lvl, d, sp, s, v, BannerPacket.DIAMOND);
    }

    // ------------------------------------------------------------ upgrades / skills

    public static void buy(ServerPlayer sp, int upgrade, int count) {
        AbyssData d = data(sp.server);
        if (d == null) return;
        if (upgrade == -1) {   // L03: everything, cheapest first, as long as the G lasts
            PlayerState s = d.player(sp.getUUID());
            if (!s.has(Relic.L03)) return;
            int bought = 0;
            while (bought < 100000) {
                Upgrade best = null;
                BigNum bestCost = null;
                for (Upgrade u : Upgrade.values()) {
                    if (s.level(u) >= maxLevel(s, d, u)) continue;
                    BigNum c = u.cost(s.level(u), costMult(s, u));
                    if (bestCost == null || c.compareTo(bestCost) < 0) {
                        best = u;
                        bestCost = c;
                    }
                }
                if (best == null || !s.g.gte(bestCost)) break;
                s.g = s.g.sub(bestCost);
                s.levels[best.ordinal()]++;
                bought++;
            }
            if (bought > 0) {
                sendLevels(sp, s);
                sendHud(sp, d);
            }
            return;
        }
        Upgrade u = Upgrade.byId(upgrade);
        if (u == null) return;
        PlayerState s = d.player(sp.getUUID());
        int max = maxLevel(s, d, u);
        double cm = costMult(s, u);
        int bought = 0;
        while ((count < 0 || bought < count) && s.level(u) < max && bought < 100000) {
            BigNum c = u.cost(s.level(u), cm);
            if (!s.g.gte(c)) break;
            s.g = s.g.sub(c);
            s.levels[u.ordinal()]++;
            bought++;
        }
        if (bought > 0) {
            sendLevels(sp, s);
            sendHud(sp, d);
        }
    }

    public static void skillAction(ServerPlayer sp, int action, int skillId) {
        AbyssData d = data(sp.server);
        if (d == null) return;
        PlayerState s = d.player(sp.getUUID());
        if (action == SkillPacket.TAKE) {
            Skill k = Skill.byId(skillId);
            if (k == null || !s.skills.canTake(k, d.prestiges, s.has(Relic.X03) ? 2 : 1) || s.spAvailable(d.maxDepthRun) < k.cost()) return;
            s.skills.add(k);
            Network.sendToPlayer(sp, new BannerPacket(BannerPacket.SKILL, BigNum.ZERO, "", k.ordinal()));
        } else if (action == SkillPacket.TAKE_RELIC) {
            Relic r = Relic.byId(skillId);
            if (r == null || !r.canTake(s.relics, d.prestiges) || s.rpAvailable(d.rpTotal) < r.cost) return;
            s.relics |= r.bit();
            if (r == Relic.L05 && s.level(Upgrade.RANGE) == 0) s.levels[Upgrade.RANGE.ordinal()] = 1;
            sendLevels(sp, s);
            Network.sendToPlayer(sp, new BannerPacket(BannerPacket.RELIC, BigNum.ZERO, "", r.ordinal()));
        } else if (action == SkillPacket.RESPEC) {
            if (!s.has(Relic.X05) || s.respecUsed) return;
            s.skills.clear();
            s.respecUsed = true;
        } else if (action >= SkillPacket.BUY_TOOL && action <= SkillPacket.TOOL_NODE) {            Tool t = Tool.byId(action == SkillPacket.TOOL_NODE ? skillId / 16 : skillId);
            if (t != null) ToolSkills.shop(sp, d, s, action, t, skillId % 16);
        } else if (action == SkillPacket.BUY_SP) {
            BigNum c = Balance.skillPointCost(s.spBought);
            if (!s.g.gte(c)) return;
            s.g = s.g.sub(c);
            s.spBought++;
        }
        sendSkills(sp, s, d);
        sendHud(sp, d);
    }

    // ------------------------------------------------------------ collapse (prestige)

    public static void vote(ServerPlayer sp, boolean yes) {
        ServerLevel lvl = level(sp.server);
        AbyssData d = data(sp.server);
        if (lvl == null || d.collapseAt >= 0) return;
        UUID id = sp.getUUID();
        if (!d.voteActive()) {
            if (!yes) return;
            long req = Balance.prestigeRequirement(d.prestiges);
            if (d.maxDepthRun < req) {
                sp.sendSystemMessage(Component.translatable("drillionaire.chat.not_deep", req).withStyle(ChatFormatting.RED));
                return;
            }
            d.voteEnds = lvl.getGameTime() + Balance.VOTE_TICKS;
            d.voteYes.add(id);
            String name = sp.getGameProfile().getName();
            int gain = Balance.relicsFor(d.maxDepthRun);
            MutableComponent msg = Component.translatable("drillionaire.chat.vote", name, gain).withStyle(ChatFormatting.GOLD)
                    .append(" ")
                    .append(Component.translatable("drillionaire.chat.yes").withStyle(st -> st.withColor(ChatFormatting.GREEN)
                            .withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/drillionaire vote yes"))))
                    .append(" ")
                    .append(Component.translatable("drillionaire.chat.no").withStyle(st -> st.withColor(ChatFormatting.RED)
                            .withBold(true).withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/drillionaire vote no"))));
            for (ServerPlayer p : lvl.players()) {
                p.sendSystemMessage(msg);
                Network.sendToPlayer(p, new BannerPacket(BannerPacket.VOTE, BigNum.ZERO, name, gain));
            }
        } else if (yes) {
            d.voteNo.remove(id);
            d.voteYes.add(id);
        } else {
            d.voteYes.remove(id);
            d.voteNo.add(id);
        }
        resolveVote(lvl, d);
    }

    /** Majority of the pit decides; when the time is up, whoever didn't answer abstains (more yes than no wins). */
    private static void resolveVote(ServerLevel lvl, AbyssData d) {
        Set<UUID> eligible = new HashSet<>();
        for (ServerPlayer p : lvl.players()) eligible.add(p.getUUID());
        if (eligible.isEmpty()) eligible.addAll(d.voteYes);
        long yes = d.voteYes.stream().filter(eligible::contains).count();
        long no = d.voteNo.stream().filter(eligible::contains).count();
        int n = Math.max(1, eligible.size());
        boolean timeUp = lvl.getGameTime() >= d.voteEnds;
        if (yes * 2 > n || (timeUp && yes > no)) {
            d.clearVote();
            d.collapseAt = lvl.getGameTime() + Balance.COLLAPSE_DELAY_TICKS;
            bannerToPit(lvl, new BannerPacket(BannerPacket.COLLAPSE, BigNum.ZERO, "", Balance.relicsFor(d.maxDepthRun)));
        } else if (no * 2 >= n || timeUp) {
            d.clearVote();
            bannerToPit(lvl, new BannerPacket(BannerPacket.VOTE_FAILED, BigNum.ZERO, "", 0));
        }
    }

    /** The collapse: relics for everyone, the run starts over at the top (33x33 again). */
    public static void executeCollapse(ServerLevel lvl, AbyssData d) {
        ToolSkills.clear();
        int gain = Balance.relicsFor(d.maxDepthRun);
        int rp = Balance.rpFor(d.maxDepthRun);
        Pit.clearAll(lvl, d);
        d.relics += gain;
        d.rpTotal += rp;
        d.prestiges++;
        // L06: start at 25% of the best depth
        long start = team.has(Relic.L06) ? d.bestDepthEver / 4 : 0;
        d.depth = start;
        d.maxDepthRun = start;
        d.radius = Balance.RADIUS_START;
        d.radius = targetRadius(d);
        d.meteors.clear();
        d.pingPos = null;
        d.firstDiamondPlaced = false;
        d.lastDiamondTick = lvl.getGameTime();
        d.feverFill = 0;
        d.feverUntil = 0;
        d.prestigeAnnounced = false;
        d.collapseAt = -1;
        d.clearVote();
        for (PlayerState s : d.players.values()) s.resetRun();
        Pit.ensureGenerated(lvl, d, Pit.Chances.BASE);
        for (ServerPlayer p : List.copyOf(lvl.players())) {
            toFloor(p, d);
            lvl.playSound(null, p.blockPosition(), SoundEvents.GENERIC_EXPLODE, SoundSource.PLAYERS, 1f, 0.6f);
            Network.sendToPlayer(p, new BannerPacket(BannerPacket.COLLAPSE_NOW, BigNum.of(rp), "", gain));
        }
        for (ServerPlayer p : lvl.getServer().getPlayerList().getPlayers()) {
            PlayerState s = d.player(p.getUUID());
            sendLevels(p, s);
            sendSkills(p, s, d);
        }
    }

    // ------------------------------------------------------------ admin

    /** Recomputes who in the pit has which skill / relic now (normally once a tick; tests call it). */
    public static void refreshTeam(MinecraftServer server) {
        ServerLevel lvl = level(server);
        if (lvl != null) team = Team.of(data(server), lvl.players());
    }

    public static void setDepth(MinecraftServer server, long depth) {
        ServerLevel lvl = level(server);
        AbyssData d = data(server);
        Pit.clearAll(lvl, d);
        d.depth = depth;
        d.maxDepthRun = Math.max(d.maxDepthRun, depth);
        d.bestDepthEver = Math.max(d.bestDepthEver, depth);
        d.radius = targetRadius(d);
        Pit.ensureGenerated(lvl, d, team.chances());
        for (ServerPlayer p : List.copyOf(lvl.players())) toFloor(p, d);
        for (ServerPlayer p : server.getPlayerList().getPlayers()) sendSkills(p, d.player(p.getUUID()), d);
    }

    public static void resetAll(MinecraftServer server) {
        ServerLevel lvl = level(server);
        AbyssData d = data(server);
        executeCollapse(lvl, d);
        d.relics = 0;
        d.prestiges = 0;
        d.bestDepthEver = 0;
        d.rpTotal = 0;
        d.eternal = 0;
        for (PlayerState s : d.players.values()) {
            s.relics = 0;
            s.rpBonus = 0;
        }
        for (ServerPlayer p : server.getPlayerList().getPlayers()) {
            sendLevels(p, d.player(p.getUUID()));
            sendSkills(p, d.player(p.getUUID()), d);
        }
    }

    // ------------------------------------------------------------ travel / login

    public static void travel(ServerPlayer sp) {
        MinecraftServer server = sp.server;
        ServerLevel abyss = level(server);
        AbyssData d = data(server);
        if (abyss == null) return;
        PlayerState s = d.player(sp.getUUID());
        if (inAbyss(sp) && glide(sp, d, s, abyss.getGameTime())) return;
        if (inAbyss(sp)) {
            ServerLevel back = null;
            if (s.returnDim != null) {
                ResourceLocation rl = ResourceLocation.tryParse(s.returnDim);
                if (rl != null) back = server.getLevel(ResourceKey.create(Registries.DIMENSION, rl));
            }
            if (back == null || back == abyss) {
                back = server.overworld();
                BlockPos spawn = back.getSharedSpawnPos();
                s.rx = spawn.getX() + 0.5;
                s.rz = spawn.getZ() + 0.5;
                s.ry = back.getHeight(Heightmap.Types.MOTION_BLOCKING, spawn.getX(), spawn.getZ());
            }
            moveSpeed(sp, 0);
            sp.teleportTo(back, s.rx, s.ry, s.rz, sp.getYRot(), sp.getXRot());
            back.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 0.8f);
        } else {
            s.returnDim = sp.level().dimension().location().toString();
            s.rx = sp.getX();
            s.ry = sp.getY();
            s.rz = sp.getZ();
            Pit.ensureGenerated(abyss, d, team.chances());
            Lobby.arrive(sp, abyss, d);   // the lobby first: records, then the dive pad down to the floor
            abyss.playSound(null, sp.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 1f, 1.2f);
            sendLevels(sp, s);
            sendSkills(sp, s, d);
        }
    }

    public static void onLogin(ServerPlayer sp) {
        AbyssData d = data(sp.server);
        if (d == null) return;
        PlayerState s = d.player(sp.getUUID());
        s.name = sp.getGameProfile().getName();
        if (!s.gotPick) {
            s.gotPick = true;
            ItemStack pick = new ItemStack(DrillContent.ABYSS_PICK.get());
            if (!sp.getInventory().add(pick)) sp.drop(pick, false);
            sp.sendSystemMessage(Component.translatable("drillionaire.chat.welcome").withStyle(ChatFormatting.GOLD));
        }
        if (s.lastSeenMs > 0 && !s.offlineRate.isZero()) {
            long cap = s.has(Relic.S06) ? 48L * 3600 * 1000 : s.has(Relic.S02) ? 24L * 3600 * 1000 : Balance.OFFLINE_CAP_MS;
            long ms = Math.min(System.currentTimeMillis() - s.lastSeenMs, cap);
            if (ms > 0) {
                BigNum gain = s.offlineRate.mul(ms / 1000.0);
                s.g = s.g.add(gain);
                Network.sendToPlayer(sp, new BannerPacket(BannerPacket.OFFLINE, gain, "", ms / 1000));
            }
        }
        s.offlineRate = BigNum.ZERO;
        s.lastUnit = s.g.unitIndex();
        sendLevels(sp, s);
        sendSkills(sp, s, d);
        s.petVisualsDirty = true;
        com.dragon.drill.game.pet.Pets.sync(sp, s);
    }

    public static void onLogout(ServerPlayer sp) {
        AbyssData d = data(sp.server);
        if (d == null) return;
        PlayerState s = d.player(sp.getUUID());
        s.lastSeenMs = System.currentTimeMillis();
        d.voteYes.remove(sp.getUUID());
        d.voteNo.remove(sp.getUUID());
        moveSpeed(sp, 0);
        BigNum dps = Balance.drillDps(s.level(Upgrade.DRILL), s.level(Upgrade.POWER)).mul(relic(s, d));
        if (dps.isZero()) {
            s.offlineRate = BigNum.ZERO;
            return;
        }
        double blocksPerSecond = Math.min(5, dps.div(Balance.hp(d.depth, 1)).toDouble());
        BigNum perBlock = Balance.value(d.depth, 1).mul(Balance.valueMult(s.level(Upgrade.VALUE))).mul(relic(s, d));
        s.offlineRate = perBlock.mul(blocksPerSecond * (s.has(Relic.S06) ? 1 : Balance.OFFLINE_FRACTION) * (1 + 0.15 * s.skills.rank(E17)));
    }
}
