package com.dragon.drill.client;

import com.dragon.drill.content.AbyssToolItem;
import com.dragon.drill.game.Tool;
import com.dragon.drill.game.skill.Skill;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;

/** Above the hotbar while you hold a tool: ready / cooling down / TNT charges / the charge bar / the fishing bite. */
final class ToolHud {
    private ToolHud() {}

    static void render(GuiGraphics g, int w, int h, float pt) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        ItemStack held = mc.player.getMainHandItem();
        if (!(held.getItem() instanceof AbyssToolItem item)) return;
        Tool t = item.tool;
        Font font = mc.font;
        int y = h - 62;
        boolean owned = (ClientState.tools & t.bit()) != 0;
        Component name = Component.translatable("drillionaire.tool." + t.id + ".skill");
        Component status;
        int color;
        float frac = -1;
        if (!owned) {
            status = Component.translatable("drillionaire.hud.tool_not_owned");
            color = 0xFF8080;
        } else if (t == Tool.ROD && ClientState.rodBiteTick >= 0) {
            int left = ClientState.rodBiteTick - DrillClient.ticks;
            if (left > 0) {
                status = Component.translatable("drillionaire.hud.rod_wait");
                color = 0x80C0FF;
            } else {
                status = Component.translatable("drillionaire.hud.rod_now");
                color = DrillClient.ticks / 2 % 2 == 0 ? 0xFFFF40 : 0xFF6040;
                Component big = Component.translatable("drillionaire.hud.rod_now");
                g.pose().pushPose();
                g.pose().translate(w / 2f, h / 2f - 40, 0);
                g.pose().scale(2.5f, 2.5f, 1);
                g.drawString(font, big, -font.width(big) / 2, 0, color, true);
                g.pose().popPose();
            }
        } else if (mc.player.isUsingItem() && mc.player.getUseItem() == held) {
            int full = t == Tool.SWORD ? com.dragon.drill.game.ToolSkills.swordCharge(ClientState.toolTree)
                    : com.dragon.drill.game.ToolSkills.hammerFull(ClientState.toolTree, ClientState.has(Skill.T07));
            frac = Math.min(1, mc.player.getTicksUsingItem() / (float) full);
            status = Component.translatable(frac >= 1 ? "drillionaire.hud.charged" : "drillionaire.hud.charging");
            color = frac >= 1 ? 0xFFFF80 : 0xFFFFFF;
        } else if (mc.player.getCooldowns().isOnCooldown(item)) {
            frac = 1 - mc.player.getCooldowns().getCooldownPercent(item, pt);
            status = Component.translatable("drillionaire.hud.cooling");
            color = 0xA0A0A0;
        } else {
            status = Component.translatable(t == Tool.HAMMER || t == Tool.SWORD ? "drillionaire.hud.ready_hold" : "drillionaire.hud.ready");
            color = 0x80FF80;
        }
        Component line = Component.empty().append(name).append("  ").append(status);
        if (t == Tool.TNT && owned) line = Component.empty().append(line).append("  ×" + ClientState.tntCharges);
        g.drawString(font, line, w / 2 - font.width(line) / 2, y, color, true);
        if (frac >= 0) {
            int bw = 100, bx = w / 2 - bw / 2, by = y + 10;
            g.fill(bx - 1, by - 1, bx + bw + 1, by + 4, 0xA0000000);
            g.fill(bx, by, bx + (int) (bw * frac), by + 3, frac >= 1 ? 0xFFFFE060 : 0xFFFF7AD9);
        }
    }
}
