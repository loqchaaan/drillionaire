package com.dragon.drill.test;

import com.dragon.drill.Drillionaire;
import com.dragon.drill.content.DrillContent;
import com.dragon.drill.content.PitBlock;
import com.dragon.drill.game.AbyssData;
import com.dragon.drill.game.AbyssGame;
import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Layer;
import com.dragon.drill.game.Lobby;
import com.dragon.drill.game.Pit;
import com.dragon.drill.game.PlayerState;
import com.dragon.drill.game.Tool;
import com.dragon.drill.game.ToolSkills;
import com.dragon.drill.game.ToolTree;
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.game.skill.SkillSet;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.SkillPacket;
import com.mojang.authlib.GameProfile;
import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Display;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.UUID;

/** Dev-only tests: gradlew :forge:runGameTestServer -Pgametest (also built for NeoForge and Fabric). */
@GameTestHolder(Drillionaire.MODID)
@PrefixGameTestTemplate(false)
public class DrillTests {

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) h.fail(what);
    }

    /** A fake player with a real (embedded) channel, standing in the abyss. */
    private static ServerPlayer abyssPlayer(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        ServerLevel abyss = AbyssGame.level(server);
        ServerPlayer p = new ServerPlayer(server, h.getLevel(), new GameProfile(UUID.randomUUID(), "drill-test"));
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        server.getPlayerList().placeNewPlayer(connection, p);
        p.setGameMode(GameType.SURVIVAL);
        AbyssGame.travel(p);
        if (p.level() != abyss) h.fail("travel didn't reach the abyss");
        return p;
    }

    /** Swings at every cell of the floor until it falls (or 3000 swings). */
    private static void digFloor(ServerLevel abyss, AbyssData d, ServerPlayer p, PlayerState s) {
        long start = d.depth;
        int swings = 0;
        while (d.depth == start && swings < 3000) {
            Layer f = d.floor();
            Pit.flushQueue(abyss);
            boolean any = false;
            for (int i = 0; i < f.cell.length && d.depth == start; i++) {
                if (f.cell[i] == Layer.AIR) continue;
                d.lastLayerBreak = -1000;
                AbyssGame.swing(abyss, d, p, s, new BlockPos(f.x(i), f.y, f.z(i)));
                swings++;
                any = true;
            }
            if (!any) break;
        }
        Pit.flushQueue(abyss);
    }

    @GameTest(template = "empty")
    public static void bigNum(GameTestHelper h) {
        check(h, BigNum.of(999).format().equals("999"), "999: " + BigNum.of(999).format());
        check(h, BigNum.of(1234).format().equals("1.23K"), "1234: " + BigNum.of(1234).format());
        check(h, BigNum.of(45_600_000).format().equals("45.6M"), "45.6M: " + BigNum.of(45_600_000).format());
        check(h, BigNum.ofLog10(36).format().equals("1.00aa"), "1e36: " + BigNum.ofLog10(36).format());
        check(h, BigNum.ofLog10(400).add(BigNum.ofLog10(400)).log10() > 400.29, "1e400 + 1e400");
        check(h, BigNum.of(5).sub(BigNum.of(7)).isZero(), "5 - 7 clamps to 0");
        check(h, BigNum.of(3).mul(BigNum.of(4)).equals(BigNum.of(12)), "3 * 4");
        check(h, BigNum.parse("2.5M").equals(BigNum.of(2_500_000)), "parse 2.5M");
        check(h, BigNum.parse("1e40").exponent() == 40, "parse 1e40");
        check(h, Upgrade.POWER.cost(10).compareTo(Upgrade.POWER.cost(9)) > 0, "costs grow");
        check(h, Balance.hp(0, 1).equals(BigNum.ONE), "hp(0) = 1");
        check(h, Balance.depthSkillPoints(100) == 35, "35 SP by depth 100: " + Balance.depthSkillPoints(100));
        for (Skill s : Skill.values()) check(h, s.prereqs().length > 0 || s.n == 1, "prereqs of " + s);
        h.succeed();
    }

    /** Dig, layer break, skills, the widening (anchors + core), collapse: the main loop on the server. */
    @GameTest(template = "empty", timeoutTicks = 600)
    public static void digLoop(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        AbyssGame.resetAll(server);
        ServerPlayer p = abyssPlayer(h);
        ServerLevel abyss = AbyssGame.level(server);
        AbyssData d = AbyssGame.data(server);
        PlayerState s = d.player(p.getUUID());
        Pit.flushQueue(abyss);
        check(h, d.depth == 0 && d.radius == Balance.RADIUS_START && d.layers.size() == Balance.LOOKAHEAD,
                "fresh pit: depth " + d.depth + " radius " + d.radius + " layers " + d.layers.size());
        int y = Pit.yOf(0);
        check(h, abyss.getBlockState(new BlockPos(0, y, 0)).getBlock() instanceof PitBlock, "floor block at depth 0");
        check(h, abyss.getBlockState(new BlockPos(Balance.RADIUS_START + 1, y, 0)).getBlock() == DrillContent.PIT_WALL.get(), "wall");

        // phase 4: you arrive in the lobby; the pad drops you onto the floor; the trophies stand around it
        check(h, Lobby.near(p) && d.lobbyBuilt, "arrived in the lobby: " + p.position());
        check(h, abyss.getBlockState(new BlockPos(Lobby.X, Lobby.Y, Lobby.Z)).getBlock() == Blocks.CRYING_OBSIDIAN, "dive pad built");
        p.teleportTo(abyss, Lobby.X + 0.5, Lobby.Y + 1, Lobby.Z + 0.5, 0, 0);
        Lobby.tick(abyss, d, 100);
        check(h, Math.abs(p.getY() - (y + 1)) < 0.01, "the pad drops you onto the floor: " + p.position());
        check(h, Balance.pickTier(0, 0) == 0 && Balance.pickTier(200, 0) == 4 && Balance.pickTier(0, 5) == 3, "pick tiers");

        // v0.6 pets: an egg hatches from the blocks you break, the pet comes out, gets exp, gives BP
        com.dragon.drill.game.pet.Pets.addEgg(p, s, com.dragon.drill.game.pet.Pet.Egg.SHALLOW);
        check(h, s.eggs.size() == 1 && s.pets.isEmpty(), "an egg to warm");
        // depth 0 blocks have 1 HP; the layer falls at 70%
        digFloor(abyss, d, p, s);
        check(h, s.eggs.isEmpty() && s.pets.size() == 1 && s.petsOut.size() == 1, "the egg hatched, the pet is out: pets " + s.pets.size());
        check(h, s.bpEarned >= 3 && com.dragon.drill.game.pet.Pets.bpAvailable(s) >= 3, "a new species gives BP: " + s.bpEarned);
        com.dragon.drill.network.PetPacket nodePkt = new com.dragon.drill.network.PetPacket(com.dragon.drill.network.PetPacket.NODE,
                com.dragon.drill.game.pet.PetNode.H2.ordinal());
        com.dragon.drill.game.pet.Pets.action(p, nodePkt.action(), nodePkt.arg());
        check(h, s.petTree[com.dragon.drill.game.pet.PetNode.H2.ordinal()] == 0, "H2 needs H1 first");
        com.dragon.drill.game.pet.Pets.action(p, com.dragon.drill.network.PetPacket.NODE, com.dragon.drill.game.pet.PetNode.H1.ordinal());
        check(h, s.petTree[com.dragon.drill.game.pet.PetNode.H1.ordinal()] == 1, "pet tree H1 taken");
        check(h, d.depth == 1, "the floor fell (depth " + d.depth + ")");
        check(h, !d.layers.get(d.depth + Balance.REAL_AHEAD - 1).draft && d.layers.get(d.depth + Balance.REAL_AHEAD).draft,
                "the draft that came near was rolled again");
        check(h, abyss.getBlockState(new BlockPos(0, Pit.yOf(d.depth + Balance.LOOKAHEAD - 1), 0)).getBlock() instanceof PitBlock,
                "the 20th layer down is real blocks");
        check(h, abyss.getBlockState(new BlockPos(0, y, 0)).isAir() || abyss.getBlockState(new BlockPos(1, y, 1)).isAir(),
                "the fallen layer is gone from the world");
        check(h, !s.g.isZero(), "breaking earns G");
        check(h, d.blocks > 0 && !d.bestHit.isZero() && !d.richest.isZero(), "records: blocks " + d.blocks);
        check(h, d.feverFill > 0, "swings fill the fever gauge");
        com.dragon.drill.game.pet.Pet firstPet = s.pets.get(0);
        long expBefore = firstPet.exp + firstPet.lv * 100000L;
        digFloor(abyss, d, p, s);
        check(h, firstPet.exp + firstPet.lv * 100000L > expBefore, "the pet out gets exp: Lv " + firstPet.lv);
        PlayerState rePets = PlayerState.reloadForTests(s);
        check(h, rePets.pets.size() == 1 && rePets.petsOut.size() == 1 && rePets.pets.get(0).species == firstPet.species
                && rePets.petTree[com.dragon.drill.game.pet.PetNode.H1.ordinal()] == 1, "pets survive save + load");

        // upgrades and skills
        s.g = BigNum.of(1e6);
        AbyssGame.buy(p, Upgrade.POWER.ordinal(), 10);
        check(h, s.level(Upgrade.POWER) == 10, "bought 10 power: " + s.level(Upgrade.POWER));
        AbyssGame.buy(p, Upgrade.RANGE.ordinal(), 1);
        check(h, s.level(Upgrade.RANGE) == 0, "range is locked before depth 20");
        s.spBonus += 10;
        int spStart = s.spAvailable(d.maxDepthRun);
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M02.ordinal());
        check(h, !s.skills.has(Skill.M02), "M02 needs M01 first");
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M01.ordinal());
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M02.ordinal());
        check(h, s.skills.has(Skill.M01) && s.skills.has(Skill.M02), "M01 then M02");
        check(h, s.spAvailable(d.maxDepthRun) == spStart - 2, "SP spent: " + spStart + " -> " + s.spAvailable(d.maxDepthRun));
        s.skills.add(Skill.M08);
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M11.ordinal());
        check(h, !s.skills.has(Skill.M11), "keystones only from the 2nd run");
        // v0.5: ranked nodes (0/5) and bridges to the next branch
        s.spBonus += 10;
        s.skills.add(Skill.M04);
        int spR = s.spAvailable(d.maxDepthRun);
        for (int i = 0; i < 6; i++) AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M13.ordinal());
        check(h, s.skills.rank(Skill.M13) == 5, "M13 stops at 5/5: " + s.skills.rank(Skill.M13));
        check(h, s.spAvailable(d.maxDepthRun) == spR - 5, "5 ranks cost 5 SP: " + spR + " -> " + s.spAvailable(d.maxDepthRun));
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M19.ordinal());
        check(h, !s.skills.has(Skill.M19), "the bridge M19 needs M07 or E04");
        s.skills.add(Skill.E04);
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M19.ordinal());
        check(h, s.skills.has(Skill.M19), "M19 from the next branch's side (E04)");
        // old saves (one bit per skill) still load
        SkillSet old = new SkillSet();
        old.setBits(new long[]{1L | 1L << 63, 1L << (Skill.C12.ordinal() - 64)});
        check(h, old.has(Skill.M01) && old.has(Skill.values()[63]) && old.has(Skill.C12) && old.count() == 3, "old skill bits load");

        // the widening at depth 20: 65x65, anchors, and a core on layer 20
        AbyssGame.setDepth(server, 19);
        Pit.flushQueue(abyss);
        s.levels[Upgrade.POWER.ordinal()] = 200;
        digFloor(abyss, d, p, s);
        check(h, d.depth == 20, "reached depth 20: " + d.depth);
        // v0.5.1: 20 layers under the floor; the first 5 real, the rest drafts (rolled again when they come near)
        check(h, d.layers.containsKey(d.depth + Balance.LOOKAHEAD - 1) && !d.layers.containsKey(d.depth + Balance.LOOKAHEAD),
                "20 layers ready: up to " + d.layers.lastKey());
        check(h, !d.layers.get(d.depth + Balance.REAL_AHEAD - 1).draft && d.layers.get(d.depth + Balance.REAL_AHEAD).draft,
                "the near 5 real, the rest drafts");
        check(h, d.radius == Balance.RADIUS_WIDE, "the pit widened: " + d.radius);
        Layer f = d.floor();
        check(h, f.radius == Balance.RADIUS_WIDE && f.anchorsTotal == 4 && f.coreLeft == 9,
                "layer 20: radius " + f.radius + " anchors " + f.anchorsTotal + " core " + f.coreLeft);
        check(h, abyss.getBlockState(new BlockPos(Balance.RADIUS_WIDE + 1, f.y, 0)).getBlock() == DrillContent.PIT_WALL.get(), "new wall");
        int spBefore = s.spBonus;
        AbyssGame.swing(abyss, d, p, s, new BlockPos(0, f.y, 0));
        check(h, f.coreLeft == 0, "one wide swing breaks the 3x3 core: " + f.coreLeft);
        check(h, s.spBonus > spBefore, "the core gives SP");
        // v0.5 tools: buy the shovel (unlocked at depth 5), use it, cooldown
        s.g = BigNum.of(1e40);
        AbyssGame.skillAction(p, SkillPacket.BUY_TOOL, Tool.SWORD.ordinal());
        check(h, !s.owns(Tool.SWORD), "the sword is locked until depth 80");
        AbyssGame.skillAction(p, SkillPacket.BUY_TOOL, Tool.SHOVEL.ordinal());
        check(h, s.owns(Tool.SHOVEL) && p.getInventory().contains(new net.minecraft.world.item.ItemStack(DrillContent.TOOLS[Tool.SHOVEL.ordinal()].get())),
                "bought the shovel and got the item");
        long blocksBefore = d.blocks;
        p.setYRot(0);
        ToolSkills.use(p, Tool.SHOVEL, 0);
        ToolSkills.runPendingForTests(abyss, d);
        check(h, d.blocks > blocksBefore + 20, "the shovel sweep broke blocks: " + (d.blocks - blocksBefore));
        check(h, s.toolReadyAt[Tool.SHOVEL.ordinal()] > abyss.getGameTime() && !s.lastCastTotal.isZero(), "cooldown set and G counted");
        long blocksMid = d.blocks;
        ToolSkills.use(p, Tool.SHOVEL, 0);
        ToolSkills.runPendingForTests(abyss, d);
        check(h, d.blocks == blocksMid, "no second use during the cooldown");
        AbyssGame.skillAction(p, SkillPacket.TOOL_POWER, Tool.SHOVEL.ordinal());
        check(h, s.toolPower[Tool.SHOVEL.ordinal()] == 1, "shovel power Lv 1");
        // the shovel's own tree: in order, the awakening needs all 3 branch ends, saved, kept through the collapse
        int sh = Tool.SHOVEL.ordinal() * 16;
        AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + ToolTree.AWAKEN);
        check(h, ToolTree.rank(s.toolTree, Tool.SHOVEL, ToolTree.AWAKEN) == 0, "the awakening is locked at first");
        for (int n : new int[]{0, 1, 2, 3, 4, 5, 6, 7, 8}) AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + n);
        AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + ToolTree.AWAKEN);
        check(h, ToolTree.rank(s.toolTree, Tool.SHOVEL, ToolTree.AWAKEN) == 0, "not without node 9");
        AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + 9);
        AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + ToolTree.AWAKEN);
        AbyssGame.skillAction(p, SkillPacket.TOOL_NODE, sh + 1);
        check(h, ToolTree.rank(s.toolTree, Tool.SHOVEL, ToolTree.AWAKEN) == 1 && ToolTree.rank(s.toolTree, Tool.SHOVEL, 1) == 2,
                "awakened, node 1 at rank 2");
        PlayerState re = PlayerState.reloadForTests(s);
        check(h, java.util.Arrays.equals(re.toolTree, s.toolTree) && re.owns(Tool.SHOVEL) && re.toolPower[Tool.SHOVEL.ordinal()] == 1,
                "tools and the tree survive save + load");
        // TNT: two throws at the same spot, the first blast sets off the second (crashed in v0.5 dev: list changed while iterating)
        long maxBefore = d.maxDepthRun;
        d.maxDepthRun = Math.max(d.maxDepthRun, 25);
        AbyssGame.skillAction(p, SkillPacket.BUY_TOOL, Tool.TNT.ordinal());
        check(h, s.owns(Tool.TNT) && s.tntCharges == 3, "TNT bought with 3 charges");
        long blocksTnt = d.blocks;
        ToolSkills.use(p, Tool.TNT, 0);
        ToolSkills.shiftForTests(-10);   // the first one goes off 10 ticks before the second
        ToolSkills.use(p, Tool.TNT, 0);
        check(h, s.tntCharges == 1, "two charges used: " + s.tntCharges);
        ToolSkills.runDueForTests(abyss, d, abyss.getGameTime() + 30);   // only the first is due: it sets off the second
        ToolSkills.runPendingForTests(abyss, d);
        check(h, d.blocks > blocksTnt, "the blasts broke blocks: " + (d.blocks - blocksTnt));
        d.maxDepthRun = maxBefore;

        // collapse: alone in the pit, one yes is a majority
        AbyssGame.setDepth(server, 100);
        AbyssGame.vote(p, true);
        check(h, d.collapseAt >= 0, "solo vote passes");
        AbyssGame.executeCollapse(abyss, d);
        check(h, d.relics == 4 && d.depth == 0 && d.prestiges == 1 && d.radius == Balance.RADIUS_START,
                "collapse: relics " + d.relics + " depth " + d.depth + " radius " + d.radius);
        check(h, s.level(Upgrade.POWER) == 0 && s.g.isZero() && s.skills.count() == 0, "collapse resets upgrades, G and skills");
        check(h, !s.owns(Tool.SHOVEL) && ToolTree.rank(s.toolTree, Tool.SHOVEL, ToolTree.AWAKEN) == 1, "tools reset, their trees stay");
        check(h, !s.pets.isEmpty() && s.petTree[com.dragon.drill.game.pet.PetNode.H1.ordinal()] == 1,
                "pets and the pet tree stay through the collapse: pets " + s.pets.size() + " eggs " + s.eggs.size());

        // phase 3: RP and relics
        check(h, d.rpTotal == 3 && s.rpAvailable(d.rpTotal) == 3, "RP after the first collapse: " + d.rpTotal);
        AbyssGame.skillAction(p, SkillPacket.TAKE_RELIC, Relic.W02.ordinal());
        check(h, !s.has(Relic.W02), "W02 needs W01");
        AbyssGame.skillAction(p, SkillPacket.TAKE_RELIC, Relic.W01.ordinal());
        check(h, s.has(Relic.W01) && s.rpAvailable(d.rpTotal) == 2, "relic W01 taken");
        // one keystone only
        for (Skill k : new Skill[]{Skill.M01, Skill.M02, Skill.M04, Skill.M08, Skill.D01, Skill.D02, Skill.D04, Skill.D08}) s.skills.add(k);
        s.spBonus += 20;
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.M11.ordinal());
        AbyssGame.skillAction(p, SkillPacket.TAKE, Skill.D11.ordinal());
        check(h, s.skills.has(Skill.M11) && !s.skills.has(Skill.D11), "only one keystone without X03");
        // the mega pit: W05 widens to 129x129 at depth 60
        s.relics |= Relic.W02.bit() | Relic.W03.bit() | Relic.W04.bit() | Relic.W05.bit();
        AbyssGame.refreshTeam(server);
        AbyssGame.setDepth(server, 59);
        Pit.flushQueue(abyss);
        check(h, d.radius == Balance.RADIUS_WIDE, "65x65 at depth 59 (W01): " + d.radius);
        s.levels[Upgrade.POWER.ordinal()] = 400;
        digFloor(abyss, d, p, s);
        check(h, d.depth == 60 && d.radius == Balance.RADIUS_MEGA, "129x129 at depth 60: depth " + d.depth + " radius " + d.radius);
        Layer mega = d.floor();
        check(h, mega.anchorsTotal == 8 && mega.coreLeft == 9, "mega layer: anchors " + mega.anchorsTotal + " core " + mega.coreLeft);
        check(h, abyss.getBlockState(new BlockPos(Balance.RADIUS_MEGA + 1, mega.y, 0)).getBlock() == DrillContent.PIT_WALL.get(), "mega wall");
        // glide: someone else's ping, then the pick's right-click glides instead of leaving
        d.pingPos = new BlockPos(20, mega.y, 20);
        d.pingUntil = abyss.getGameTime() + 60;
        d.pingBy = UUID.randomUUID();
        AbyssGame.travel(p);
        check(h, p.level() == abyss && Math.abs(p.getX() - 20.5) < 3 && Math.abs(p.getZ() - 20.5) < 3, "glided to the ping: " + p.position());

        AbyssGame.travel(p);
        check(h, p.level() != abyss, "travel back out of the abyss");
        // trophies: back in the lobby, wait for its chunk to load, then the holograms are made
        AbyssGame.travel(p);
        abyss.setChunkForced(Lobby.X >> 4, Lobby.Z >> 4, true);
        h.runAfterDelay(40, () -> {
            Lobby.tick(abyss, d, 100);
            int trophies = abyss.getEntitiesOfClass(Display.TextDisplay.class,
                    new AABB(Lobby.X - 16, Lobby.Y - 4, Lobby.Z - 16, Lobby.X + 16, Lobby.Y + 12, Lobby.Z + 16)).size();
            check(h, trophies == 7, "7 trophy holograms: " + trophies);
            Lobby.tick(abyss, d, 200);
            int again = abyss.getEntitiesOfClass(Display.TextDisplay.class,
                    new AABB(Lobby.X - 16, Lobby.Y - 4, Lobby.Z - 16, Lobby.X + 16, Lobby.Y + 12, Lobby.Z + 16)).size();
            check(h, again == 7, "no duplicate holograms: " + again);
            abyss.setChunkForced(Lobby.X >> 4, Lobby.Z >> 4, false);
            server.getPlayerList().remove(p);
            AbyssGame.resetAll(server);
            Pit.flushQueue(abyss);
            h.succeed();
        });
    }
}
