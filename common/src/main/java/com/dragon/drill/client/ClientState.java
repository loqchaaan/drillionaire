package com.dragon.drill.client;

import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.game.skill.SkillSet;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.HudSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;

/** What the server told us (HUD numbers, upgrade levels, skills). Client only. */
public final class ClientState {
    public static HudSyncPacket hud;
    public static int hudTick;
    public static int[] levels = new int[Upgrade.values().length];
    public static final SkillSet skills = new SkillSet();
    public static int sp, spBought, achievements, rp;
    public static long relics;
    public static boolean respecUsed;
    /** Tools: bits of Tool, power / cooldown levels, TNT charges; the fishing bite (client ticks, -1 none). */
    public static long tools;
    public static int[] toolPower = new int[com.dragon.drill.game.Tool.values().length];
    public static byte[] toolTree = new byte[com.dragon.drill.game.Tool.values().length * com.dragon.drill.game.ToolTree.NODES];
    public static int tntCharges, rodBiteTick = -1, rodWindow = 4;
    /** Pets (PetSyncPacket): yours, the eggs, the ones out, the pet tree; and whose pets to draw (PetVisualsPacket). */
    public static com.dragon.drill.network.PetSyncPacket pets;
    public static java.util.List<com.dragon.drill.network.PetVisualsPacket.Entry> petVisuals = java.util.List.of();

    public static byte[] petTree() {
        return pets == null ? new byte[com.dragon.drill.game.pet.PetNode.values().length] : pets.tree();
    }
    public static int combo;
    public static int comboTick = -1000;
    /** The weak point shown to you, and until which client tick. */
    public static BlockPos weakPos;
    public static int weakUntil;

    private ClientState() {}

    public static void reset() {
        hud = null;
        levels = new int[Upgrade.values().length];
        skills.clear();
        sp = spBought = achievements = rp = 0;
        relics = 0;
        respecUsed = false;
        combo = 0;
        weakPos = null;
        pets = null;
        petVisuals = java.util.List.of();
    }

    public static boolean ja() {
        return Minecraft.getInstance().options.languageCode.startsWith("ja");
    }

    public static boolean inAbyss() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension() == AbyssGame.ABYSS;
    }

    public static boolean has(Skill s) {
        return skills.has(s);
    }

    public static boolean has(Relic r) {
        return r.in(relics);
    }

    public static int keystoneLimit() {
        return has(Relic.X03) ? 2 : 1;
    }

    public static int level(Upgrade u) {
        return u.ordinal() < levels.length ? levels[u.ordinal()] : 0;
    }

    public static BigNum g() {
        return hud == null ? BigNum.ZERO : hud.g();
    }

    public static long maxDepthRun() {
        return hud == null ? 0 : hud.maxDepthRun();
    }

    public static int prestiges() {
        return hud == null ? 0 : hud.prestiges();
    }

    public static int feverTicks() {
        if (hud == null || hud.feverTicks() <= 0) return 0;
        return Math.max(0, hud.feverTicks() - (DrillClient.ticks - hudTick));
    }

    public static double logPerSwing() {
        if (hud == null || hud.rate().isZero()) return 0;
        return Math.max(0, hud.rate().log10() - Math.log10(5));
    }

    /** Same discounts as the server (skills). */
    public static double costMult(Upgrade u) {
        return skills.costMult(u == Upgrade.DRILL);
    }

    public static int maxLevel(Upgrade u) {
        return u.maxLevel(maxDepthRun() + (has(Skill.D08) ? 10 : 0));
    }

    public static double milestone() {
        return skills.milestone();
    }

    public static int collapseTicks() {
        if (hud == null || hud.collapseTicks() < 0) return -1;
        return Math.max(0, hud.collapseTicks() - (DrillClient.ticks - hudTick));
    }

    static int radius() {
        return hud == null ? Balance.RADIUS_START : hud.radius();
    }
}
