package com.dragon.drill.client;

import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.BuyPacket;
import com.dragon.drill.network.CollapsePacket;
import com.dragon.drill.network.HudSyncPacket;
import com.dragon.drill.network.Network;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/** Sneak + right-click with the pick: buy upgrades, go to the skill tree, start / vote the collapse. Client only. */
public class UpgradeScreen extends Screen {
    private static final int ROW_H = 24, PANEL_W = 340;
    private final List<Button[]> rows = new ArrayList<>();
    private Button collapseYes, collapseNo, tree, buyAll, toolsBtn;
    private int left, top;

    public UpgradeScreen() {
        super(Component.translatable("drillionaire.screen.title"));
    }

    @Override
    protected void init() {
        rows.clear();
        left = (width - PANEL_W) / 2;
        top = Math.max(30, (height - (Upgrade.values().length * ROW_H + 94)) / 2);
        for (Upgrade u : Upgrade.values()) {
            int y = top + 22 + u.ordinal() * ROW_H;
            int bx = left + PANEL_W - 3 * 34;
            Button one = addRenderableWidget(Button.builder(Component.literal("×1"), b -> buy(u, 1)).bounds(bx, y, 32, 20).build());
            Button ten = addRenderableWidget(Button.builder(Component.literal("×10"), b -> buy(u, 10)).bounds(bx + 34, y, 32, 20).build());
            Button max = addRenderableWidget(Button.builder(Component.literal("MAX"), b -> buy(u, -1)).bounds(bx + 68, y, 32, 20).build());
            rows.add(new Button[]{one, ten, max});
        }
        int by = top + 28 + Upgrade.values().length * ROW_H;
        collapseYes = addRenderableWidget(Button.builder(Component.empty(), b -> Network.sendToServer(new CollapsePacket(true)))
                .bounds(left, by, PANEL_W / 2 + 60, 20).build());
        collapseNo = addRenderableWidget(Button.builder(Component.translatable("drillionaire.screen.vote_no"),
                b -> Network.sendToServer(new CollapsePacket(false))).bounds(left + PANEL_W / 2 + 64, by, PANEL_W / 2 - 64, 20).build());
        buyAll = addRenderableWidget(Button.builder(Component.translatable("drillionaire.screen.buy_all"),
                b -> Network.sendToServer(new BuyPacket(-1, -1))).bounds(left + PANEL_W - 236, top - 24, 100, 20).build());
        tree = addRenderableWidget(Button.builder(Component.empty(), b -> minecraft.setScreen(SkillTreeScreen.forSkills()))
                .bounds(left + PANEL_W - 130, top - 24, 130, 20).build());
        toolsBtn = addRenderableWidget(Button.builder(Component.translatable("drillionaire.screen.tools"), b -> minecraft.setScreen(new ToolScreen()))
                .bounds(left, by + 24, PANEL_W / 2 - 2, 20).build());
        addRenderableWidget(Button.builder(Component.translatable("drillionaire.screen.pets"), b -> minecraft.setScreen(new PetScreen()))
                .bounds(left + PANEL_W / 2 + 2, by + 24, PANEL_W / 2 - 2, 20).build());
        refresh();
    }

    private static void buy(Upgrade u, int count) {
        Network.sendToServer(new BuyPacket(u.ordinal(), count));
    }

    @Override
    public void tick() {
        refresh();
    }

    private void refresh() {
        BigNum g = ClientState.g();
        for (Upgrade u : Upgrade.values()) {
            Button[] b = rows.get(u.ordinal());
            int lv = ClientState.level(u);
            boolean afford = lv < ClientState.maxLevel(u) && g.gte(u.cost(lv, ClientState.costMult(u)));
            for (Button x : b) x.active = afford;
        }
        tree.setMessage(Component.translatable("drillionaire.screen.tree", ClientState.sp));
        buyAll.visible = ClientState.has(com.dragon.drill.game.skill.Relic.L03);
        HudSyncPacket hud = ClientState.hud;
        if (hud == null) {
            collapseYes.active = collapseNo.active = false;
            collapseNo.visible = false;
            collapseYes.setMessage(Component.translatable("drillionaire.screen.collapse_far"));
            return;
        }
        int gain = Balance.relicsFor(hud.maxDepthRun());
        if (hud.voteSeconds() >= 0) {
            collapseYes.setMessage(Component.translatable("drillionaire.screen.vote_yes", hud.voteYes(), hud.voteNo(), hud.voteSeconds()));
            collapseYes.active = true;
            collapseNo.visible = true;
            collapseNo.active = true;
        } else {
            collapseNo.visible = false;
            boolean ready = hud.maxDepthRun() >= hud.prestigeReq() && hud.collapseTicks() < 0;
            collapseYes.active = ready;
            collapseYes.setMessage(ready ? Component.translatable("drillionaire.screen.collapse", gain)
                    : Component.translatable("drillionaire.screen.collapse_need", hud.prestigeReq()));
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        renderBackground(g);
        g.fill(left - 6, top - 6, left + PANEL_W + 6, top + 78 + Upgrade.values().length * ROW_H, 0xC0101018);
        g.drawString(font, title, left, top - 18, 0xFFD23F, true);
        g.drawString(font, ClientState.g().format() + " G", left, top + 6, 0xFFD23F, true);
        HudSyncPacket hud = ClientState.hud;
        if (hud != null) {
            Component info = Component.translatable("drillionaire.screen.info", hud.depth(), hud.relics(),
                    String.format(Locale.ROOT, "%.1f", Balance.relicMult(hud.relics())));
            g.drawString(font, info, left + PANEL_W - font.width(info), top + 6, 0xC0C0FF, true);
        }
        for (Upgrade u : Upgrade.values()) {
            int y = top + 22 + u.ordinal() * ROW_H;
            int lv = ClientState.level(u);
            g.drawString(font, Component.translatable("drillionaire.upgrade." + u.id).append(" Lv " + lv), left, y + 1, 0xFFFFFF, true);
            g.drawString(font, effect(u, lv), left, y + 11, 0xA0A0A0, false);
            Component cost;
            int color;
            if (lv >= ClientState.maxLevel(u)) {
                if (u == Upgrade.RANGE && lv < Balance.RANGE_TIERS) {
                    int at = Balance.RANGE_UNLOCK[lv] - (ClientState.has(Skill.D08) ? 10 : 0);
                    cost = Component.translatable("drillionaire.screen.unlock_at", at);
                } else {
                    cost = Component.translatable("drillionaire.screen.max");
                }
                color = 0x808080;
            } else {
                BigNum c = u.cost(lv, ClientState.costMult(u));
                cost = Component.literal(c.format() + " G");
                color = ClientState.g().gte(c) ? 0x80FF80 : 0xFF8080;
            }
            int cx = left + PANEL_W - 3 * 34 - 6 - font.width(cost);
            g.drawString(font, cost, cx, y + 6, color, true);
        }
        super.render(g, mouseX, mouseY, pt);
    }

    private static Component effect(Upgrade u, int lv) {
        String k = "drillionaire.effect." + u.id;
        double ms = ClientState.milestone();
        return switch (u) {
            case POWER -> Component.translatable(k, Balance.power(lv, ms).format(), Balance.power(lv + 1, ms).format());
            case VALUE -> Component.translatable(k, Balance.valueMult(lv, ms).format(), Balance.valueMult(lv + 1, ms).format());
            case DRILL -> {
                int p = ClientState.level(Upgrade.POWER);
                yield Component.translatable(k, Balance.drillDps(lv, p).format(), Balance.drillDps(lv + 1, p).format());
            }
            case RANGE -> {
                int base = Balance.baseTier(ClientState.radius());
                yield Component.translatable(k, Component.translatable("drillionaire.range." + Math.min(Balance.TIER_MAX, base + lv)),
                        Component.translatable("drillionaire.range." + Math.min(Balance.TIER_MAX, base + lv + 1)));
            }
            case CRIT -> Component.translatable(k, pct(Balance.critChance(lv)), pct(Balance.critChance(lv + 1)));
            case COMBO -> Component.translatable(k, Balance.comboCap(lv), Balance.comboCap(lv + 1));
            case CHAIN -> Component.translatable(k, pct(Balance.chainChance(lv)), pct(Balance.chainChance(lv + 1)));
        };
    }

    private static String pct(double v) {
        return Math.round(v * 100) + "%";
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
