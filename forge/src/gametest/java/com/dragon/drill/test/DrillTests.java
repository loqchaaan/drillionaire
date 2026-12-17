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
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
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

        // depth 0 blocks have 1 HP; the layer falls at 70%
        digFloor(abyss, d, p, s);
        check(h, d.depth == 1, "the floor fell (depth " + d.depth + ")");
        check(h, abyss.getBlockState(new BlockPos(0, y, 0)).isAir() || abyss.getBlockState(new BlockPos(1, y, 1)).isAir(),
                "the fallen layer is gone from the world");
        check(h, !s.g.isZero(), "breaking earns G");
        check(h, d.blocks > 0 && !d.bestHit.isZero() && !d.richest.isZero(), "records: blocks " + d.blocks);
        check(h, d.feverFill > 0, "swings fill the fever gauge");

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

        // the widening at depth 20: 65x65, anchors, and a core on layer 20
        AbyssGame.setDepth(server, 19);
        Pit.flushQueue(abyss);
        s.levels[Upgrade.POWER.ordinal()] = 200;
        digFloor(abyss, d, p, s);
        check(h, d.depth == 20, "reached depth 20: " + d.depth);
        check(h, d.radius == Balance.RADIUS_WIDE, "the pit widened: " + d.radius);
        Layer f = d.floor();
        check(h, f.radius == Balance.RADIUS_WIDE && f.anchorsTotal == 4 && f.coreLeft == 9,
                "layer 20: radius " + f.radius + " anchors " + f.anchorsTotal + " core " + f.coreLeft);
        check(h, abyss.getBlockState(new BlockPos(Balance.RADIUS_WIDE + 1, f.y, 0)).getBlock() == DrillContent.PIT_WALL.get(), "new wall");
        int spBefore = s.spBonus;
        AbyssGame.swing(abyss, d, p, s, new BlockPos(0, f.y, 0));
        check(h, f.coreLeft == 0, "one wide swing breaks the 3x3 core: " + f.coreLeft);
        check(h, s.spBonus > spBefore, "the core gives SP");

        // collapse: alone in the pit, one yes is a majority
        AbyssGame.setDepth(server, 100);
        AbyssGame.vote(p, true);
        check(h, d.collapseAt >= 0, "solo vote passes");
        AbyssGame.executeCollapse(abyss, d);
        check(h, d.relics == 4 && d.depth == 0 && d.prestiges == 1 && d.radius == Balance.RADIUS_START,
                "collapse: relics " + d.relics + " depth " + d.depth + " radius " + d.radius);
        check(h, s.level(Upgrade.POWER) == 0 && s.g.isZero() && s.skills.count() == 0, "collapse resets upgrades, G and skills");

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
