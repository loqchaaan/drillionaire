package com.dragon.drill.client;

import com.dragon.drill.content.DrillContent;
import com.dragon.drill.game.Tool;
import com.dragon.drill.math.BigNum;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.SkillPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** The tool shop (from the upgrade screen): buy a tool when its depth is reached, then its power and cooldown. Client only. */
public class ToolScreen extends Screen {
    private static final int ROW_H = 28, PANEL_W = 400;
    private final List<Button[]> rows = new ArrayList<>();
    private int left, top;

    public ToolScreen() {
        super(Component.translatable("drillionaire.tools.title"));
    }

    @Override
    protected void init() {
        rows.clear();
        left = (width - PANEL_W) / 2;
        top = Math.max(28, (height - (Tool.values().length * ROW_H + 20)) / 2);
        for (Tool t : Tool.values()) {
            int y = top + 16 + t.ordinal() * ROW_H;
            Button buy = addRenderableWidget(Button.builder(Component.empty(), b -> send(SkillPacket.BUY_TOOL, t))
                    .bounds(left + PANEL_W - 228, y + 2, 228, 20).build());
            Button power = addRenderableWidget(Button.builder(Component.empty(), b -> send(SkillPacket.TOOL_POWER, t))
                    .bounds(left + PANEL_W - 228, y + 2, 112, 20).build());
            Button cd = addRenderableWidget(Button.builder(Component.translatable("drillionaire.tools.tree"), b -> minecraft.setScreen(SkillTreeScreen.forTool(t)))
                    .bounds(left + PANEL_W - 112, y + 2, 112, 20).build());
            rows.add(new Button[]{buy, power, cd});
        }
        addRenderableWidget(Button.builder(Component.translatable("drillionaire.tree.back"), b -> minecraft.setScreen(new UpgradeScreen()))
                .bounds(left, top - 22, 80, 18).build());
        refresh();
    }

    /** Nodes with at least one rank in this tool's tree. */
    private static int treeCount(Tool t) {
        int n = 0;
        for (int i = 0; i < com.dragon.drill.game.ToolTree.NODES; i++) if (com.dragon.drill.game.ToolTree.rank(ClientState.toolTree, t, i) > 0) n++;
        return n;
    }

    private static void send(int action, Tool t) {
        Network.sendToServer(new SkillPacket(action, t.ordinal()));
    }

    @Override
    public void tick() {
        refresh();
    }

    private void refresh() {
        BigNum g = ClientState.g();
        for (Tool t : Tool.values()) {
            Button[] b = rows.get(t.ordinal());
            boolean owned = (ClientState.tools & t.bit()) != 0;
            boolean unlocked = ClientState.maxDepthRun() >= t.unlockDepth;
            b[0].visible = !owned;
            b[1].visible = b[2].visible = owned;
            if (!owned) {
                b[0].active = unlocked && g.gte(t.price());
                b[0].setMessage(unlocked ? Component.translatable("drillionaire.tools.buy", t.price().format())
                        : Component.translatable("drillionaire.tools.locked", t.unlockDepth));
            } else {
                int pl = ClientState.toolPower[t.ordinal()];
                BigNum pc = t.powerCost(pl);
                b[1].active = g.gte(pc);
                b[1].setMessage(Component.translatable("drillionaire.tools.power", pc.format()));
                b[2].active = true;
            }
        }
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        renderBackground(g);
        g.fill(left - 6, top - 28, left + PANEL_W + 6, top + 22 + Tool.values().length * ROW_H, 0xC0101018);
        g.drawCenteredString(font, title, width / 2, top - 18, 0xFF7AD9);
        g.drawString(font, ClientState.g().format() + " G", left + PANEL_W - font.width(ClientState.g().format() + " G"), top - 18, 0xFFD23F, true);
        for (Tool t : Tool.values()) {
            int y = top + 16 + t.ordinal() * ROW_H;
            boolean owned = (ClientState.tools & t.bit()) != 0;
            boolean unlocked = ClientState.maxDepthRun() >= t.unlockDepth;
            g.renderItem(new ItemStack(DrillContent.TOOLS[t.ordinal()].get()), left, y + 4);
            int nameColor = owned ? 0xFFFFFF : unlocked ? 0xE0E0E0 : 0x707070;
            g.drawString(font, Component.translatable("item.drillionaire.abyss_" + t.id).append("  ")
                    .append(Component.translatable("drillionaire.tool." + t.id + ".skill")), left + 20, y + 2, nameColor, true);
            Component info = owned
                    ? Component.translatable("drillionaire.tools.levels", ClientState.toolPower[t.ordinal()], treeCount(t))
                    : Component.translatable("drillionaire.tool." + t.id + ".desc");
            g.drawString(font, font.substrByWidth(info, PANEL_W - 250).getString(), left + 20, y + 13, 0x9AA3B8, false);
        }
        super.render(g, mouseX, mouseY, pt);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
