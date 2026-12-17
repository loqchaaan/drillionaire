package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;
import com.mojang.brigadier.CommandDispatcher;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.LongArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;

/**
 * /drillionaire vote yes|no, /drillionaire collapse (start the vote),
 * /drillionaire admin give &lt;amount&gt; | depth &lt;n&gt; | sp &lt;n&gt; | rp &lt;n&gt; | reset (op level 2).
 */
public final class DrillCommands {
    private DrillCommands() {}

    public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
        dispatcher.register(Commands.literal("drillionaire")
                .then(Commands.literal("vote")
                        .then(Commands.literal("yes").executes(c -> vote(c.getSource().getPlayerOrException(), true)))
                        .then(Commands.literal("no").executes(c -> vote(c.getSource().getPlayerOrException(), false))))
                .then(Commands.literal("collapse").executes(c -> vote(c.getSource().getPlayerOrException(), true)))
                .then(Commands.literal("admin").requires(src -> src.hasPermission(2))
                        .then(Commands.literal("give").then(Commands.argument("amount", StringArgumentType.word()).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            BigNum amount;
                            try {
                                amount = BigNum.parse(StringArgumentType.getString(c, "amount"));
                            } catch (NumberFormatException e) {
                                c.getSource().sendFailure(Component.literal("Bad number (examples: 1000, 2.5M, 1e40)"));
                                return 0;
                            }
                            PlayerState s = AbyssGame.data(p.server).player(p.getUUID());
                            s.g = s.g.add(amount);
                            c.getSource().sendSuccess(() -> Component.literal("+" + amount.format() + " G"), false);
                            return 1;
                        })))
                        .then(Commands.literal("depth").then(Commands.argument("depth", LongArgumentType.longArg(0, 1_000_000_000L))
                                .executes(c -> {
                                    long depth = LongArgumentType.getLong(c, "depth");
                                    AbyssGame.setDepth(c.getSource().getServer(), depth);
                                    c.getSource().sendSuccess(() -> Component.literal("Depth " + depth), true);
                                    return 1;
                                })))
                        .then(Commands.literal("sp").then(Commands.argument("points", IntegerArgumentType.integer(1, 10000)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            AbyssData d = AbyssGame.data(p.server);
                            PlayerState s = d.player(p.getUUID());
                            s.spBonus += IntegerArgumentType.getInteger(c, "points");
                            AbyssGame.sendSkills(p, s, d);
                            c.getSource().sendSuccess(() -> Component.literal("SP " + s.spAvailable(d.maxDepthRun)), false);
                            return 1;
                        })))
                        .then(Commands.literal("rp").then(Commands.argument("points", IntegerArgumentType.integer(1, 10000)).executes(c -> {
                            ServerPlayer p = c.getSource().getPlayerOrException();
                            AbyssData d = AbyssGame.data(p.server);
                            PlayerState s = d.player(p.getUUID());
                            s.rpBonus += IntegerArgumentType.getInteger(c, "points");
                            AbyssGame.sendSkills(p, s, d);
                            c.getSource().sendSuccess(() -> Component.literal("RP " + s.rpAvailable(d.rpTotal)), false);
                            return 1;
                        })))
                        .then(Commands.literal("reset").executes(c -> {
                            AbyssGame.resetAll(c.getSource().getServer());
                            c.getSource().sendSuccess(() -> Component.literal("Drillionaire reset"), true);
                            return 1;
                        }))));
    }

    private static int vote(ServerPlayer p, boolean yes) {
        AbyssGame.vote(p, yes);
        return 1;
    }
}
