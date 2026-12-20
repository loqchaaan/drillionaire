package com.dragon.drill.game.pet;

import com.dragon.drill.game.AbyssData;
import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.game.Layer;
import com.dragon.drill.game.Pit;
import com.dragon.drill.game.PlayerState;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.BannerPacket;
import com.dragon.drill.network.EffectBatchPacket;
import com.dragon.drill.network.FxPacket;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.PetSyncPacket;
import com.dragon.drill.network.PetVisualsPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;

import java.util.ArrayList;
import java.util.List;

import static com.dragon.drill.game.pet.PetNode.*;

/**
 * The pets on the server (PETS.md phase A): eggs drop, hatch from the blocks you break, pets out with you get exp,
 * level up, evolve, give their always-on effect and use their pet skill on their own. Kept through the collapse.
 * AbyssGame asks this class for the multipliers (see the "hooks" section).
 */
public final class Pets {
    public static final int MAX_EGGS = 12, MAX_PETS = 120;
    /** Egg chances: a layer break (each player in the pit), a diamond vein, a core (always). */
    private static final double EGG_LAYER = 0.05, EGG_DIAMOND = 0.15;

    /** Pets in the pit this tick (co-op effects), the best wolf, who has B2 / B8. */
    private static int petsInPit;
    private static double wolfBonus;
    private static boolean anyB2, anyB8;

    private Pets() {}

    // ------------------------------------------------------------ numbers

    public static int rank(PlayerState s, PetNode n) {
        return s.petTree[n.ordinal()];
    }

    public static boolean has(PlayerState s, PetNode n) {
        return s.petTree[n.ordinal()] > 0;
    }

    public static int evo1(PlayerState s) {
        return has(s, T8) ? 5 : has(s, T2) ? 8 : 10;
    }

    public static int evo2(PlayerState s) {
        return has(s, T8) ? 15 : has(s, T2) ? 25 : 30;
    }

    public static int maxLevel(PlayerState s) {
        return Pet.MAX_LEVEL + (has(s, T3) ? 10 : 0) + (has(s, T6) ? 10 : 0);
    }

    public static int slots(PlayerState s) {
        if (has(s, C8)) return 1;
        return 1 + (has(s, C1) ? 1 : 0) + (has(s, C6) ? 1 : 0);
    }

    public static int incubators(PlayerState s) {
        return has(s, H6) ? 2 : 1;
    }

    public static long eggNeed(PlayerState s, Pet.Egg e) {
        double m = (1 - (has(s, H2) ? 0.2 : 0)) * (1 - 0.08 * rank(s, H7)) * (has(s, H8) ? 2 : 1);
        return Math.max(20, (long) (Pet.Egg.NEED[e.kind] * m));
    }

    public static int bpAvailable(PlayerState s) {
        return s.bpEarned - PetNode.spent(s.petTree);
    }

    /** How strong a pet is, with the tree and the pit around it. */
    public static double power(PlayerState s, Pet p) {
        double m = p.power(evo1(s), evo2(s), has(s, G6) ? 1.5 : Pet.SHINY_MULT);
        m *= (1 + (has(s, B1) ? 0.1 : 0) + 0.04 * rank(s, B4) + 0.05 * rank(s, T7) + 0.05 * rank(s, W7));
        PetSpecies.Role r = p.species.role;
        if (has(s, W1) && (r == PetSpecies.Role.DIG || r == PetSpecies.Role.BOSS)) m *= 1.3;
        if (has(s, W2) && (r == PetSpecies.Role.EARN || r == PetSpecies.Role.JACKPOT)) m *= 1.3;
        if (has(s, W3) && (r == PetSpecies.Role.FEVER || r == PetSpecies.Role.TEAM)) m *= 1.3;
        if (r == PetSpecies.Role.CRIT || r == PetSpecies.Role.COMBO) m *= 1 + 0.1 * rank(s, W4);
        if (has(s, W6) && p.stage(evo1(s), evo2(s)) == 2) m *= 1.25;
        if (has(s, C8)) m *= 3;
        if (has(s, CENTER)) m *= 1.5;
        if (anyB8) m *= 1 + Math.min(0.3, 0.03 * petsInPit);
        return m;
    }

    /** The pets that are out (in order). */
    public static List<Pet> out(PlayerState s) {
        List<Pet> list = new ArrayList<>();
        for (int id : s.petsOut) {
            Pet p = s.pet(id);
            if (p != null) list.add(p);
        }
        return list;
    }

    /** The always-on effect of a species: the sum of the power of those pets out, with the companion nodes. */
    public static double passive(PlayerState s, PetSpecies sp) {
        double sum = 0;
        for (int id : s.petsOut) {
            Pet p = s.pet(id);
            if (p != null && p.species == sp) sum += power(s, p);
        }
        return sum * (1 + (has(s, C3) ? 0.15 : 0) + 0.05 * rank(s, C4));
    }

    // ------------------------------------------------------------ hooks (AbyssGame)

    /** Added to the swing multiplier (power). */
    public static double powerAdd(PlayerState s) {
        return wolfBonus + 0.01 * rank(s, B7) * petsInPit;
    }

    /** Multiplies the swing (the howl). */
    public static double powerMult(AbyssData d, long now) {
        return now < d.howlUntil ? 1.5 : 1;
    }

    /** Added to the G multiplier. */
    public static double gAdd(PlayerState s, long now) {
        return 0.05 * passive(s, PetSpecies.KANEHIROI) + (anyB2 ? Math.min(0.2, 0.02 * petsInPit) : 0) + (now < s.praiseUntil ? 0.2 : 0);
    }

    public static double goldMult(PlayerState s) {
        return 1 + 0.15 * passive(s, PetSpecies.KINSURA);
    }

    public static double veinMult(PlayerState s) {
        return 1 + 0.08 * passive(s, PetSpecies.GINGITSUNE);
    }

    public static double feverGain(PlayerState s) {
        return 1 + Math.min(1, 0.1 * passive(s, PetSpecies.HINOKO));
    }

    public static double critAdd(PlayerState s, long now) {
        return Math.min(0.15, 0.01 * passive(s, PetSpecies.KIRITSUME)) + (now < s.petCritUntil ? 0.3 : 0);
    }

    public static double speedAdd(PlayerState s) {
        return Math.min(0.5, 0.03 * passive(s, PetSpecies.HANEUSA));
    }

    public static double bossMult(PlayerState s) {
        return 1 + 0.15 * passive(s, PetSpecies.TETSUKUMA);
    }

    public static boolean comboLocked(PlayerState s, long now) {
        return now < s.comboLockUntil;
    }

    // ------------------------------------------------------------ eggs

    private static double eggMult(PlayerState s) {
        return (1 + (has(s, H1) ? 0.25 : 0) + 0.1 * rank(s, H4));
    }

    private static int kindFor(PlayerState s, long depth, RandomSource r) {
        int kind = depth >= 50 ? Pet.Egg.DEEP : Pet.Egg.SHALLOW;
        if (has(s, G5) && r.nextDouble() < 0.25) kind = Math.min(Pet.Egg.VOID, kind + 1);
        return kind;
    }

    /** A layer fell: each player in the pit may find an egg. */
    public static void onLayerBreak(ServerPlayer sp, PlayerState s, long depth) {
        RandomSource r = sp.getRandom();
        if (r.nextDouble() < EGG_LAYER * eggMult(s)) addEgg(sp, s, kindFor(s, depth, r));
    }

    /** A diamond vein (deep egg) or a void crystal (void egg, always). */
    public static void onVein(ServerPlayer sp, PlayerState s, boolean voidCrystal) {
        RandomSource r = sp.getRandom();
        if (voidCrystal) addEgg(sp, s, Pet.Egg.VOID);
        else if (r.nextDouble() < EGG_DIAMOND * eggMult(s) * (has(s, G2) ? 2 : 1)) addEgg(sp, s, Pet.Egg.DEEP);
    }

    /** A core broke (everyone who hit it): an egg, maybe two (G7). */
    public static void onCore(ServerPlayer sp, PlayerState s, long depth) {
        RandomSource r = sp.getRandom();
        addEgg(sp, s, kindFor(s, depth, r));
        if (r.nextDouble() < 0.2 * rank(s, G7)) addEgg(sp, s, kindFor(s, depth, r));
    }

    public static void addEgg(ServerPlayer sp, PlayerState s, int kind) {
        if (s.eggs.size() >= MAX_EGGS) return;
        s.eggs.add(new Pet.Egg(kind));
        s.petDirty = true;
        Network.sendToPlayer(sp, new BannerPacket(BannerPacket.PET_EGG, BigNum.ZERO, "", kind));
    }

    // ------------------------------------------------------------ breaking: hatching and exp

    /** Every block the player breaks: warms the eggs, gives exp to the pets out. */
    public static void onBreak(ServerPlayer sp, PlayerState s, AbyssData d) {
        int inc = Math.min(incubators(s), s.eggs.size());
        for (int i = 0; i < inc; i++) {
            Pet.Egg e = s.eggs.get(i);
            e.progress++;
            if (e.progress >= eggNeed(s, e)) {
                s.eggs.remove(i);
                hatch(sp, s, d, e.kind);
                i--;
                inc = Math.min(incubators(s), s.eggs.size());
            }
        }
        if (s.petsOut.isEmpty()) return;
        double expMult = (1 + (has(s, T1) ? 0.25 : 0) + 0.1 * rank(s, T4)) * (has(s, B5) && AbyssGame.pitPlayers() > 1 ? 2 : 1);
        s.petExpCarry += expMult;
        int gain = (int) s.petExpCarry;
        if (gain <= 0) return;
        s.petExpCarry -= gain;
        for (Pet p : out(s)) addExp(sp, s, p, gain);
        s.petDirty = true;
    }

    private static void addExp(ServerPlayer sp, PlayerState s, Pet p, long gain) {
        int max = maxLevel(s);
        if (p.lv >= max) return;
        p.exp += gain;
        while (p.lv < max && p.exp >= Pet.expNeed(p.lv)) {
            p.exp -= Pet.expNeed(p.lv);
            int stageBefore = p.stage(evo1(s), evo2(s));
            p.lv++;
            s.bpEarned += 1 + (has(s, T5) && p.lv % 5 == 0 ? 1 : 0);
            if (p.stage(evo1(s), evo2(s)) > stageBefore) {
                s.bpEarned += 5;
                Network.sendToPlayer(sp, new BannerPacket(BannerPacket.PET_EVOLVE, BigNum.ZERO, "", (long) p.species.ordinal() * 10 + p.stage(evo1(s), evo2(s))));
                s.petVisualsDirty = true;
            }
        }
        if (p.lv >= max) p.exp = 0;
    }

    /** The egg hatches: species by the egg, stars (pity: 50 eggs without 4+ stars), shiny 1 in 100. */
    public static Pet hatch(ServerPlayer sp, PlayerState s, AbyssData d, int kind) {
        RandomSource r = sp.getRandom();
        PetSpecies[] all = PetSpecies.values();
        int total = 0;
        for (PetSpecies p : all) total += p.eggs[kind];
        int x = r.nextInt(Math.max(1, total));
        PetSpecies sp2 = all[0];
        for (PetSpecies p : all) {
            x -= p.eggs[kind];
            if (x < 0) {
                sp2 = p;
                break;
            }
        }
        double[] w = Pet.Egg.STARS[kind].clone();
        if (has(s, H3)) {   // luck: a bit from 1-2 stars to 3-5
            double moved = w[0] * 0.3;
            w[0] -= moved;
            w[2] += moved * 0.6;
            w[3] += moved * 0.3;
            w[4] += moved * 0.1;
        }
        double sum = 0;
        for (double v : w) sum += v;
        double y = r.nextDouble() * sum;
        int stars = 1;
        for (int i = 0; i < 5; i++) {
            y -= w[i];
            if (y < 0) {
                stars = i + 1;
                break;
            }
        }
        if (has(s, H8)) stars = Math.max(3, stars);
        s.eggsSinceHigh++;
        if (s.eggsSinceHigh >= 50 && stars < 4) stars = 4;   // pity
        if (stars >= 4) s.eggsSinceHigh = 0;
        boolean shiny = r.nextDouble() < 0.01 * (has(s, H5) ? 2 : 1);
        Pet p = new Pet(s.nextPetId++, sp2, stars, shiny);
        if (s.pets.size() < MAX_PETS) s.pets.add(p);
        if ((s.speciesSeen & (1L << sp2.ordinal())) == 0) {
            s.speciesSeen |= 1L << sp2.ordinal();
            s.bpEarned += 3;
        }
        if (s.petsOut.size() < slots(s)) {
            s.petsOut.add(p.id);
            s.petVisualsDirty = true;
        }
        if (has(s, G3)) AbyssGame.earnPublic(sp, s, s.rate.mul(30), true);
        s.petDirty = true;
        long arg = (long) sp2.ordinal() * 100 + stars * 10 + (shiny ? 1 : 0);
        Network.sendToPlayer(sp, new BannerPacket(BannerPacket.PET_HATCH, BigNum.ZERO, "", arg));
        if (stars >= 4 || shiny) {   // show it off
            ServerLevel lvl = sp.serverLevel();
            for (ServerPlayer o : lvl.players()) {
                if (o != sp) Network.sendToPlayer(o, new BannerPacket(BannerPacket.PET_HATCH_OTHER, BigNum.ZERO, s.name, arg));
            }
        }
        return p;
    }

    // ------------------------------------------------------------ tick

    /** Once a tick, before the players: who is in the pit with which pets (co-op effects). */
    public static void tickTeam(AbyssData d, List<ServerPlayer> pit) {
        petsInPit = 0;
        wolfBonus = 0;
        anyB2 = anyB8 = false;
        for (ServerPlayer p : pit) {
            PlayerState s = d.player(p.getUUID());
            petsInPit += s.petsOut.size();
            anyB2 |= has(s, B2);
            anyB8 |= has(s, B8);
        }
        for (ServerPlayer p : pit) {
            PlayerState s = d.player(p.getUUID());
            wolfBonus = Math.max(wolfBonus, Math.min(0.6, 0.03 * passive(s, PetSpecies.NAKAMAINU)));
        }
    }

    /** Every tick for each player in the pit: digging pets, pet skills, syncing. */
    public static void tick(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, long now) {
        if (now % 10 == 0) dig(lvl, d, sp, s, now);
        for (Pet p : out(s)) {
            long ready = s.petTechAt.getOrDefault(p.id, now + 100L);
            if (!s.petTechAt.containsKey(p.id)) s.petTechAt.put(p.id, ready);
            if (now < ready) continue;
            double cd = p.species.techSeconds * 20.0 * (1 - (has(s, C2) ? 0.15 : 0)) * (1 - (has(s, C5) ? 0.15 : 0)) * (has(s, CENTER) ? 0.8 : 1);
            s.petTechAt.put(p.id, now + Math.max(60, (long) cd));
            tech(lvl, d, sp, s, p, now);
            if (has(s, W5) && sp.getRandom().nextDouble() < 0.15) tech(lvl, d, sp, s, p, now);
        }
        if (now % 20 == 0 && s.petDirty) sync(sp, s);
    }

    /** Digging pets nibble the floor near you (every half second). */
    private static void dig(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, long now) {
        Layer f = d.floor();
        if (f == null) return;
        RandomSource r = sp.getRandom();
        for (Pet p : out(s)) {
            int hits = switch (p.species) {
                case HANAHORI -> 1;
                case ISHIMUSHI -> 1 << p.stage(evo1(s), evo2(s));
                default -> 0;
            };
            if (hits == 0) continue;
            BigNum dmg = swing(s, d, now).mul(0.5 * power(s, p) * (1 + (has(s, C3) ? 0.15 : 0) + 0.05 * rank(s, C4)));
            for (int i = 0; i < hits; i++) {
                int x = sp.getBlockX() + r.nextInt(13) - 6, z = sp.getBlockZ() + r.nextInt(13) - 6;
                if (!f.inside(x, z)) continue;
                int idx = f.idx(x, z);
                if (f.cell[idx] == Layer.AIR) continue;
                AbyssGame.hitCellPublic(lvl, d, sp, s, f, idx, dmg, EffectBatchPacket.DRILL, now);
            }
        }
    }

    /** One swing of the player (power, combo, fever, relics). */
    private static BigNum swing(PlayerState s, AbyssData d, long now) {
        return AbyssGame.swingDamage(s, d, now);
    }

    private static double techMult(PlayerState s) {
        return 1 + 0.1 * rank(s, C7);
    }

    private static double gTech(PlayerState s) {
        return (1 + (has(s, G1) ? 0.3 : 0) + 0.1 * rank(s, G4)) * techMult(s);
    }

    /** The pet skill. */
    private static void tech(ServerLevel lvl, AbyssData d, ServerPlayer sp, PlayerState s, Pet p, long now) {
        double pw = power(s, p);
        RandomSource r = sp.getRandom();
        Layer f = d.floor();
        boolean w8 = has(s, W8);
        switch (p.species) {
            case HANAHORI -> {
                if (f == null) break;
                int n = 1 + p.stage(evo1(s), evo2(s));
                for (int k = 0; k < n; k++) {
                    for (int t = 0; t < 30; t++) {
                        int x = sp.getBlockX() + r.nextInt(17) - 8, z = sp.getBlockZ() + r.nextInt(17) - 8;
                        if (!f.inside(x, z)) continue;
                        int idx = f.idx(x, z);
                        if (f.cell[idx] == Layer.STONE) {
                            f.cell[idx] = Layer.GOLD;
                            Pit.placeCell(f, idx);
                            break;
                        }
                    }
                }
            }
            case ISHIMUSHI -> {
                if (f == null) break;
                BigNum dmg = swing(s, d, now).mul(5 * pw * techMult(s));
                for (int dx = -2; dx <= 2; dx++) {
                    for (int dz = -2; dz <= 2; dz++) {
                        int x = sp.getBlockX() + dx, z = sp.getBlockZ() + dz;
                        if (f.inside(x, z) && f.cell[f.idx(x, z)] != Layer.AIR) {
                            AbyssGame.hitCellPublic(lvl, d, sp, s, f, f.idx(x, z), dmg, EffectBatchPacket.CHAIN, now);
                        }
                    }
                }
            }
            case KINSURA -> AbyssGame.earnPublic(sp, s, s.rate.mul(10 * (1 + 0.1 * pw) * gTech(s) * (w8 ? 2 : 1)), true);
            case KANEHIROI -> AbyssGame.earnPublic(sp, s, s.rate.mul(20 * (1 + 0.1 * pw) * gTech(s) * (w8 ? 2 : 1)), true);
            case HINOKO -> AbyssGame.addFeverPublic(lvl, d, 0.08 * (1 + 0.05 * pw) * techMult(s), now);
            case GINGITSUNE -> {
                if (r.nextDouble() < (w8 ? 0.5 : 0.25)) {
                    BigNum v = AbyssGame.diamondWorth(s, d, now).mul((1 + 0.1 * pw) * gTech(s));
                    AbyssGame.earnPublic(sp, s, v, true);
                    AbyssGame.jackpotPublic(lvl, d, sp, s, v);
                }
            }
            case KIRITSUME -> s.petCritUntil = now + 100;
            case HANEUSA -> s.comboLockUntil = now + 200;
            case TETSUKUMA -> {
                if (f == null) break;
                int best = -1;
                double bd = Double.MAX_VALUE;
                for (int i = 0; i < f.cell.length; i++) {
                    byte c = f.cell[i];
                    if (c != Layer.ANCHOR && c != Layer.CORE) continue;
                    double dx = f.x(i) - sp.getX(), dz = f.z(i) - sp.getZ(), dd = dx * dx + dz * dz;
                    if (dd < bd) {
                        bd = dd;
                        best = i;
                    }
                }
                if (best >= 0) {
                    AbyssGame.hitCellPublic(lvl, d, sp, s, f, best, swing(s, d, now).mul(30 * (1 + 0.1 * pw) * techMult(s)), EffectBatchPacket.CRIT, now);
                }
            }
            case NAKAMAINU -> d.howlUntil = now + 200;
        }
        if (has(s, B3)) s.praiseUntil = now + 100;
        if (has(s, B6)) AbyssGame.addFeverPublic(lvl, d, 0.02, now);
        if (has(s, G8)) AbyssGame.earnPublic(sp, s, s.rate.mul(5 * gTech(s)), true);
        FxPacket fx = new FxPacket(FxPacket.PET_TECH, sp.blockPosition(), p.species.ordinal(), sp.getId());
        for (ServerPlayer o : lvl.players()) Network.sendToPlayer(o, fx);
    }

    // ------------------------------------------------------------ actions and sync

    /** PetPacket from the client. */
    public static void action(ServerPlayer sp, int action, int arg) {
        AbyssData d = AbyssGame.data(sp.server);
        if (d == null) return;
        PlayerState s = d.player(sp.getUUID());
        switch (action) {
            case com.dragon.drill.network.PetPacket.OUT -> {
                Pet p = s.pet(arg);
                if (p == null || s.petsOut.contains(arg)) return;
                if (s.petsOut.size() >= slots(s)) s.petsOut.remove(0);
                s.petsOut.add(arg);
                s.petVisualsDirty = true;
            }
            case com.dragon.drill.network.PetPacket.IN -> {
                s.petsOut.remove((Integer) arg);
                s.petVisualsDirty = true;
            }
            case com.dragon.drill.network.PetPacket.NODE -> {
                PetNode n = PetNode.byId(arg);
                if (n == null || !n.canTake(s.petTree) || bpAvailable(s) < n.cost()) return;
                s.petTree[n.ordinal()]++;
                while (s.petsOut.size() > slots(s)) s.petsOut.remove(s.petsOut.size() - 1);   // C8
                Network.sendToPlayer(sp, new BannerPacket(BannerPacket.PET_NODE, BigNum.ZERO, "", n.ordinal()));
                s.petVisualsDirty = true;
            }
            default -> {
                return;
            }
        }
        sync(sp, s);
    }

    public static void sync(ServerPlayer sp, PlayerState s) {
        s.petDirty = false;
        List<PetSyncPacket.Entry> pets = new ArrayList<>();
        for (Pet p : s.pets) pets.add(new PetSyncPacket.Entry(p.id, p.species.ordinal(), p.stars, p.shiny, p.lv, p.exp));
        int[] eggKind = new int[s.eggs.size()];
        long[] eggProgress = new long[s.eggs.size()], eggNeed = new long[s.eggs.size()];
        for (int i = 0; i < s.eggs.size(); i++) {
            eggKind[i] = s.eggs.get(i).kind;
            eggProgress[i] = s.eggs.get(i).progress;
            eggNeed[i] = eggNeed(s, s.eggs.get(i));
        }
        int[] out = s.petsOut.stream().mapToInt(Integer::intValue).toArray();
        Network.sendToPlayer(sp, new PetSyncPacket(pets, eggKind, eggProgress, eggNeed, out, s.petTree.clone(), bpAvailable(s),
                slots(s), incubators(s), evo1(s), evo2(s), maxLevel(s), s.eggsSinceHigh));
    }

    /** Everyone in the pit: whose pets to draw (every 2 s, or when something changed). */
    public static void broadcastVisuals(ServerLevel lvl, AbyssData d) {
        List<PetVisualsPacket.Entry> list = new ArrayList<>();
        for (ServerPlayer p : lvl.players()) {
            PlayerState s = d.player(p.getUUID());
            s.petVisualsDirty = false;
            for (Pet pet : out(s)) list.add(new PetVisualsPacket.Entry(p.getId(), pet.species.ordinal(), pet.stage(evo1(s), evo2(s)),
                    pet.stars, pet.shiny));
        }
        PetVisualsPacket pkt = new PetVisualsPacket(list);
        for (ServerPlayer p : lvl.players()) Network.sendToPlayer(p, pkt);
    }

    public static boolean visualsDirty(AbyssData d, List<ServerPlayer> pit) {
        for (ServerPlayer p : pit) if (d.player(p.getUUID()).petVisualsDirty) return true;
        return false;
    }

    /** Tests: the egg kind's need with this player's tree. */
    public static long needForTests(PlayerState s, int kind) {
        return eggNeed(s, new Pet.Egg(kind));
    }
}
