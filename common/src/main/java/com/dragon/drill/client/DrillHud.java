package com.dragon.drill.client;

import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Upgrade;
import com.dragon.drill.network.HudSyncPacket;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;

/** The HUD in the abyss: G, income, depth, the floor, fever, combo, "almost there" gauges; banners everywhere. */
public final class DrillHud {
    private static final int PANEL_W = 160;

    private DrillHud() {}

    public static void render(GuiGraphics g, float pt, int w, int h) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.options.hideGui) return;
        HudSyncPacket hud = ClientState.hud;
        if (ClientState.inAbyss() && hud != null) {
            int fever = ClientState.feverTicks();
            if (fever > 0 && ClientConfig.effectIntensity >= 1) edges(g, w, h, pt, -1);
            else if (hud.fever() >= 0.9f && ClientConfig.effectIntensity >= 1) edges(g, w, h, pt, 0xFF3020);
            panel(g, mc.font, hud, fever, w);
            combo(g, mc.font, w, h, pt);
            collapseCountdown(g, mc.font, w, h, pt);
            ToolHud.render(g, w, h, pt);
            if (hud.glide()) {
                Component tip = Component.translatable("drillionaire.hud.glide");
                int c = DrillClient.ticks / 5 % 2 == 0 ? 0xFFFFFF : 0x80FFFF;
                g.drawString(mc.font, tip, w / 2 - mc.font.width(tip) / 2, h - 72, c, true);
            }
        }
        Banners.render(g, pt, w, h);
    }

    private static void bar(GuiGraphics g, int x, int y, int bw, float frac, int color) {
        g.fill(x, y, x + bw, y + 4, 0xFF202020);
        g.fill(x, y, x + (int) (bw * Mth.clamp(frac, 0, 1)), y + 4, 0xFF000000 | color);
    }

    private static void panel(GuiGraphics g, Font font, HudSyncPacket hud, int fever, int w) {
        int x = w - PANEL_W - 4, y = 4;
        boolean ready = hud.maxDepthRun() >= hud.prestigeReq();
        boolean vote = hud.voteSeconds() >= 0;
        int lines = 9 + (ready || vote ? 1 : 0) + (hud.event() > 0 ? 1 : 0);
        g.fill(x - 4, y - 3, w - 2, y + 15 + lines * 10 + 14, 0x90000000);
        int bw = PANEL_W - 4;

        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(1.5f, 1.5f, 1);
        g.drawString(font, hud.g().format() + " G", 0, 0, 0xFFD23F, true);
        g.pose().popPose();
        y += 15;
        g.drawString(font, "+" + hud.rate().format() + " /s", x, y, 0xA0FFA0, true);
        y += 10;
        // almost there: the next unit
        double l = hud.g().isZero() ? 0 : hud.g().log10();
        float unitFrac = (float) (l < 3 ? l / 3 : (l % 3) / 3);
        g.drawString(font, Component.translatable("drillionaire.hud.next_unit", (int) (unitFrac * 100)), x, y, 0xC0A060, false);
        bar(g, x + 100, y + 2, bw - 100, unitFrac, 0xFFD23F);
        y += 10;
        // almost there: the next x2
        Upgrade best = null;
        int left = Integer.MAX_VALUE;
        for (Upgrade u : new Upgrade[]{Upgrade.POWER, Upgrade.VALUE, Upgrade.DRILL}) {
            int lv = ClientState.level(u);
            if (u == Upgrade.DRILL && lv == 0) continue;
            int need = 25 - lv % 25;
            if (need < left) {
                left = need;
                best = u;
            }
        }
        if (best != null) {
            g.drawString(font, Component.translatable("drillionaire.hud.next_x2",
                    Component.translatable("drillionaire.upgrade." + best.id), left), x, y, 0xFF9090, false);
        }
        y += 10;
        g.drawString(font, Component.translatable("drillionaire.hud.depth", hud.depth(), hud.bestDepth(),
                Component.translatable("drillionaire.band." + Math.min(4, hud.depth() / 50))), x, y, 0xFFFFFF, true);
        y += 10;
        // the floor: how close it is to falling
        Component floor = hud.coreLeft() > 0 ? Component.translatable("drillionaire.hud.core", hud.coreLeft())
                : hud.anchorsTotal() > 0 ? Component.translatable("drillionaire.hud.floor_anchors", (int) (hud.layer() * 100),
                hud.anchorsTotal() - hud.anchorsLeft(), hud.anchorsTotal())
                : Component.translatable("drillionaire.hud.floor", (int) (hud.layer() * 100));
        g.drawString(font, floor, x, y, hud.coreLeft() > 0 ? 0x7FDBFF : 0xD0D0D0, true);
        y += 10;
        bar(g, x, y, bw, hud.coreLeft() > 0 ? 1 - hud.coreLeft() / (hud.coreLeft() > 9 ? 25f : 9f) : hud.layer(), hud.coreLeft() > 0 ? 0x7FDBFF : 0x80C0FF);
        if (hud.event() > 0) {
            y += 6;
            g.drawString(font, Component.translatable("drillionaire.event." + hud.event()), x, y, 0xFFB050, true);
            y += 4;
        }
        y += 6;
        g.drawString(font, Component.translatable("drillionaire.hud.players", hud.players(), hud.relics(),
                String.format(Locale.ROOT, "%.1f", Balance.relicMult(hud.relics()))), x, y, 0xC0C0FF, true);
        y += 10;
        boolean blink = DrillClient.ticks / 10 % 2 == 0;
        g.drawString(font, Component.translatable("drillionaire.hud.sp", hud.sp()), x, y,
                hud.sp() > 0 && blink ? 0x80FFFF : 0x60A0A0, true);
        y += 10;
        if (vote) {
            g.drawString(font, Component.translatable(hud.voted() ? "drillionaire.hud.vote" : "drillionaire.hud.vote_now",
                    hud.voteYes(), hud.voteNo(), hud.voteSeconds()), x, y, 0xFFAA00, true);
            y += 10;
        } else if (ready) {
            g.drawString(font, Component.translatable("drillionaire.hud.ready"), x, y, blink ? 0xFFD23F : 0xFF8000, true);
            y += 10;
        }
        y += 2;
        g.fill(x, y, x + bw, y + 6, 0xFF202020);
        if (fever > 0) {
            int fill = (int) (bw * Math.min(1, fever / (float) Balance.FEVER_TICKS));
            for (int i = 0; i < fill; i += 2) {
                int c = Mth.hsvToRgb(((DrillClient.ticks * 3 + i) % 60) / 60f, 0.8f, 1f);
                g.fill(x + i, y, x + Math.min(fill, i + 2), y + 6, 0xFF000000 | c);
            }
            g.drawString(font, Component.translatable("drillionaire.hud.fever_on", (int) hud.feverMult(),
                    String.format(Locale.ROOT, "%.1f", fever / 20f)), x, y + 8, 0xFFFFFF, true);
        } else {
            int c = hud.fever() >= 0.9f ? (blink ? 0xFFFF3020 : 0xFFFFC020) : 0xFFFF8C1A;
            g.fill(x, y, x + (int) (bw * hud.fever()), y + 6, c);
            g.drawString(font, Component.translatable("drillionaire.hud.fever", (int) (hud.fever() * 100)), x, y + 8, 0xFFB060, true);
        }
    }

    private static void combo(GuiGraphics g, Font font, int w, int h, float pt) {
        int since = DrillClient.ticks - ClientState.comboTick;
        if (ClientState.combo < 2 || since > Balance.COMBO_WINDOW_TICKS + 10) return;
        float t = since + pt;
        float pop = t < 5 ? 1 + (5 - t) * 0.08f : 1;
        float fade = since > Balance.COMBO_WINDOW_TICKS ? 1 - (t - Balance.COMBO_WINDOW_TICKS) / 10f : 1;
        int alpha = Mth.clamp((int) (fade * 255), 8, 255);
        int color = Mth.hsvToRgb(Math.min(ClientState.combo, 300) / 300f * 0.8f, 0.7f, 1f);
        String n = Integer.toString(ClientState.combo);
        float s = 2.2f * pop;
        g.pose().pushPose();
        g.pose().translate(w - 40, h / 2f - 10, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, n, -font.width(n), 0, (alpha << 24) | color, true);
        g.pose().popPose();
        Component label = Component.translatable("drillionaire.hud.combo");
        g.drawString(font, label, w - 40 - font.width(label), (int) (h / 2f + 12), (alpha << 24) | 0xFFFFFF, true);
    }

    private static void collapseCountdown(GuiGraphics g, Font font, int w, int h, float pt) {
        int t = ClientState.collapseTicks();
        if (t < 0) return;
        String n = Integer.toString(t / 20 + 1);
        float frac = (t % 20) / 20f;
        float s = 4 + 2 * frac;
        g.pose().pushPose();
        g.pose().translate(w / 2f, h / 2f - 30, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, n, -font.width(n) / 2, -4, 0xFFFF3030, true);
        g.pose().popPose();
    }

    /** Pulsing glow on the screen edges: rainbow in fever (color -1), red when the fever is about to start. */
    private static void edges(GuiGraphics g, int w, int h, float pt, int color) {
        float speed = color == -1 ? 0.4f : 0.25f;
        float pulse = 0.5f + 0.5f * Mth.sin((DrillClient.ticks + pt) * speed);
        int c = color == -1 ? Mth.hsvToRgb(((DrillClient.ticks + pt) % 80) / 80f, 0.7f, 1f) : color;
        int a = (int) ((ClientConfig.effectIntensity >= 2 ? 110 : 60) * pulse * (color == -1 ? 1 : 0.7f));
        int d = 28;
        g.fillGradient(0, 0, w, d, (a << 24) | c, c);
        g.fillGradient(0, h - d, w, h, c, (a << 24) | c);
        for (int i = 0; i < d; i += 2) {
            int ai = (int) (a * (1 - i / (float) d));
            int col = (ai << 24) | c;
            g.fill(i, 0, i + 2, h, col);
            g.fill(w - i - 2, 0, w - i, h, col);
        }
    }
}
