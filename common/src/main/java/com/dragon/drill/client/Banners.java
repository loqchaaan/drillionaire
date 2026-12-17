package com.dragon.drill.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/** Big announcements in the middle of the screen (jackpots, fever, x2, new unit...) and screen flashes. Client only. */
public final class Banners {
    private static final class Banner {
        Component title, sub;
        int color;
        boolean rainbow;
        float scale;
        int age, life;
    }

    private static final List<Banner> ACTIVE = new ArrayList<>();
    private static final List<Banner> QUEUE = new ArrayList<>();
    private static int flashColor, flashTicks, flashLength;

    private Banners() {}

    public static void clear() {
        ACTIVE.clear();
        QUEUE.clear();
        flashTicks = 0;
    }

    /** color -1 = rainbow. */
    public static void show(Component title, Component sub, int color, float scale, int life) {
        Banner b = new Banner();
        b.title = title;
        b.sub = sub;
        b.rainbow = color == -1;
        b.color = color;
        b.scale = scale;
        b.life = life;
        QUEUE.add(b);
        while (QUEUE.size() > 6) QUEUE.remove(0);   // don't fall minutes behind
    }

    public static void flash(int rgb, int ticks) {
        if (ClientConfig.effectIntensity == 0) return;
        if (ClientConfig.effectIntensity == 1) ticks /= 2;
        flashColor = rgb;
        flashTicks = flashLength = Math.max(1, ticks);
    }

    public static void tick() {
        for (Iterator<Banner> it = ACTIVE.iterator(); it.hasNext(); ) {
            Banner b = it.next();
            if (++b.age > b.life) it.remove();
        }
        while (ACTIVE.size() < 3 && !QUEUE.isEmpty()) ACTIVE.add(QUEUE.remove(0));
        if (flashTicks > 0) flashTicks--;
    }

    public static void render(GuiGraphics g, float pt, int w, int h) {
        if (flashTicks > 0) {
            float a = (flashTicks - pt) / flashLength * 0.45f;
            g.fill(0, 0, w, h, ((int) (Mth.clamp(a, 0, 1) * 255) << 24) | flashColor);
        }
        Font font = Minecraft.getInstance().font;
        int y = (int) (h * 0.2f);
        for (Banner b : ACTIVE) {
            float t = b.age + pt;
            float pop = t < 6 ? 1 + (6 - t) * 0.12f : 1;
            float fade = t > b.life - 10 ? (b.life - t) / 10f : 1;
            int alpha = Mth.clamp((int) (fade * 255), 8, 255);
            int color = b.rainbow ? Mth.hsvToRgb((DrillClient.ticks + t) % 30 / 30f, 0.65f, 1f) : b.color;
            float s = b.scale * pop;
            g.pose().pushPose();
            g.pose().translate(w / 2f, y, 0);
            g.pose().scale(s, s, 1);
            g.drawString(font, b.title, -font.width(b.title) / 2, 0, (alpha << 24) | (color & 0xFFFFFF), true);
            g.pose().popPose();
            int titleH = (int) (font.lineHeight * b.scale) + 3;
            if (b.sub != null) {
                g.drawString(font, b.sub, w / 2 - font.width(b.sub) / 2, y + titleH, (alpha << 24) | 0xFFFFFF, true);
                titleH += font.lineHeight + 2;
            }
            y += titleH + 6;
        }
    }
}
