package com.dragon.drill.client;

import com.dragon.drill.game.pet.Pet;
import com.dragon.drill.game.pet.PetSpecies;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.PetPacket;
import com.dragon.drill.network.PetSyncPacket;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The pets: eggs being warmed, your pets (out first), the selected pet's details, out / back. Client only. */
public class PetScreen extends Screen {
    private static final int W = 440, H = 250, CELL = 24, LEFT_W = 132, DETAIL_H = 74;
    private static final int[] STAR_COLOR = {0xE0E0E0, 0x80FF80, 0x60B0FF, 0xC070FF, 0xFFD23F};
    private static final String[] EGG_JA = {"浅層の卵", "深層の卵", "虚空の卵"}, EGG_EN = {"Shallow Egg", "Deep Egg", "Void Egg"};

    private int left, top, scroll, selectedId = -1;
    private Button toggle;

    public PetScreen() {
        super(Component.translatable("drillionaire.pets.title"));
    }

    @Override
    protected void init() {
        left = (width - W) / 2;
        top = Math.max(20, (height - H) / 2);
        addRenderableWidget(Button.builder(Component.translatable("drillionaire.tree.back"), b -> minecraft.setScreen(new UpgradeScreen()))
                .bounds(left, top - 22, 70, 18).build());
        addRenderableWidget(Button.builder(Component.translatable("drillionaire.pets.tree"), b -> minecraft.setScreen(SkillTreeScreen.forPets()))
                .bounds(left + W - 110, top - 22, 110, 18).build());
        toggle = addRenderableWidget(Button.builder(Component.empty(), b -> toggleOut()).bounds(left + W - 96, top + H - 26, 90, 20).build());
        refresh();
    }

    private static boolean ja() {
        return ClientState.ja();
    }

    private static List<PetSyncPacket.Entry> sorted() {
        PetSyncPacket d = ClientState.pets;
        List<PetSyncPacket.Entry> list = new ArrayList<>(d == null ? List.of() : d.pets());
        list.sort(Comparator.comparingInt((PetSyncPacket.Entry e) -> isOut(e.id()) ? 0 : 1)
                .thenComparingInt(e -> -e.stars()).thenComparingInt(e -> -e.lv()).thenComparingInt(PetSyncPacket.Entry::id));
        return list;
    }

    private static boolean isOut(int id) {
        PetSyncPacket d = ClientState.pets;
        if (d == null) return false;
        for (int o : d.out()) if (o == id) return true;
        return false;
    }

    private PetSyncPacket.Entry selected() {
        for (PetSyncPacket.Entry e : sorted()) if (e.id() == selectedId) return e;
        return null;
    }

    private void toggleOut() {
        PetSyncPacket.Entry e = selected();
        if (e == null) return;
        Network.sendToServer(new PetPacket(isOut(e.id()) ? PetPacket.IN : PetPacket.OUT, e.id()));
    }

    @Override
    public void tick() {
        refresh();
    }

    private void refresh() {
        PetSyncPacket.Entry e = selected();
        toggle.visible = e != null;
        if (e != null) toggle.setMessage(Component.translatable(isOut(e.id()) ? "drillionaire.pets.in" : "drillionaire.pets.out"));
    }

    // ------------------------------------------------------------ layout

    private int gridX() {
        return left + LEFT_W + 8;
    }

    private int gridY() {
        return top + 20;
    }

    private int cols() {
        return (W - LEFT_W - 12) / CELL;
    }

    private int rows() {
        return (H - DETAIL_H - 28) / CELL;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        renderBackground(g);
        g.fill(left - 6, top - 28, left + W + 6, top + H + 6, 0xD0101018);
        g.drawCenteredString(font, title, width / 2, top - 17, 0xFF7A9C);
        PetSyncPacket d = ClientState.pets;
        if (d == null) {
            g.drawCenteredString(font, Component.translatable("drillionaire.pets.loading"), width / 2, top + H / 2, 0xA0A0A0);
            super.render(g, mx, my, pt);
            return;
        }
        // header
        g.drawString(font, Component.translatable("drillionaire.pets.header", d.out().length, d.slots(), d.pets().size(), d.bp()), left,
                top + 4, 0xFFFFFF, true);
        eggs(g, d, mx, my);
        grid(g, mx, my);
        detail(g, d);
        super.render(g, mx, my, pt);
    }

    private void eggs(GuiGraphics g, PetSyncPacket d, int mx, int my) {
        int x = left, y = top + 20;
        g.fill(x, y, x + LEFT_W, top + H - DETAIL_H - 6, 0x60000000);
        g.drawString(font, Component.translatable("drillionaire.pets.eggs", d.eggKind().length, com.dragon.drill.game.pet.Pets.MAX_EGGS), x + 4, y + 4,
                0xE8E0C8, false);
        y += 16;
        if (d.eggKind().length == 0) {
            for (FormattedCharSequence line : font.split(Component.translatable("drillionaire.pets.no_eggs"), LEFT_W - 8)) {
                g.drawString(font, line, x + 4, y, 0x8890A0, false);
                y += 10;
            }
            return;
        }
        for (int i = 0; i < d.eggKind().length; i++) {
            int k = d.eggKind()[i];
            boolean warm = i < d.incubators();
            ItemStack icon = new ItemStack(k == 0 ? Items.TURTLE_EGG : k == 1 ? Items.SNIFFER_EGG : Items.DRAGON_EGG);
            if (warm) {
                g.renderItem(icon, x + 4, y);
                g.drawString(font, ja() ? EGG_JA[k] : EGG_EN[k], x + 24, y, 0xFFFFFF, false);
                long need = Math.max(1, d.eggNeed()[i]), prog = d.eggProgress()[i];
                int bw = LEFT_W - 30;
                g.fill(x + 24, y + 11, x + 24 + bw, y + 14, 0xFF303040);
                g.fill(x + 24, y + 11, x + 24 + (int) (bw * Math.min(1, prog / (double) need)), y + 14, 0xFFFFB86B);
                y += 20;
            } else {
                int idx = i - d.incubators();
                g.renderItem(icon, x + 4 + (idx % 6) * 20, y + (idx / 6) * 18);
            }
        }
        int pityLeft = Math.max(0, 50 - d.pity());
        g.drawString(font, Component.translatable("drillionaire.pets.pity", pityLeft), x + 4, top + H - DETAIL_H - 18, 0x9AA3B8, false);
    }

    private void grid(GuiGraphics g, int mx, int my) {
        List<PetSyncPacket.Entry> list = sorted();
        int cols = cols(), rows = rows();
        int maxScroll = Math.max(0, (list.size() + cols - 1) / cols - rows);
        scroll = Math.max(0, Math.min(scroll, maxScroll));
        int gx = gridX(), gy = gridY();
        g.fill(gx - 2, gy - 2, gx + cols * CELL + 2, gy + rows * CELL + 2, 0x60000000);
        if (list.isEmpty()) {
            g.drawCenteredString(font, Component.translatable("drillionaire.pets.none"), gx + cols * CELL / 2, gy + rows * CELL / 2 - 4, 0x8890A0);
            return;
        }
        PetSyncPacket.Entry hover = null;
        for (int i = scroll * cols; i < list.size() && i < (scroll + rows) * cols; i++) {
            PetSyncPacket.Entry e = list.get(i);
            int c = (i - scroll * cols) % cols, r = (i - scroll * cols) / cols;
            int x = gx + c * CELL, y = gy + r * CELL;
            int edge = e.id() == selectedId ? 0xFFFFFFFF : isOut(e.id()) ? 0xFFFF7A9C : 0xFF000000 | STAR_COLOR[e.stars() - 1] & 0x7F7F7F;
            g.fill(x, y, x + CELL - 2, y + CELL - 2, edge);
            g.fill(x + 1, y + 1, x + CELL - 3, y + CELL - 3, e.shiny() ? 0xFF3A2A48 : 0xFF181C28);
            PetSpecies sp = PetSpecies.byId(e.species());
            if (sp != null) g.renderItem(new ItemStack(ClientPets.icon(sp)), x + 3, y + 2);
            g.pose().pushPose();
            g.pose().translate(0, 0, 200);
            g.drawString(font, String.valueOf(e.stars()), x + CELL - 8, y + CELL - 11, STAR_COLOR[e.stars() - 1], true);
            if (isOut(e.id())) g.drawString(font, "♥", x + 2, y + CELL - 11, 0xFF7A9C, true);
            g.pose().popPose();
            if (mx >= x && mx < x + CELL - 2 && my >= y && my < y + CELL - 2) hover = e;
        }
        if (hover != null) {
            PetSpecies sp = PetSpecies.byId(hover.species());
            if (sp != null) g.renderTooltip(font, Component.literal(stageName(sp, hover) + "  " + "★".repeat(hover.stars()) + "  Lv " + hover.lv()), mx, my);
        }
    }

    private static String stageName(PetSpecies sp, PetSyncPacket.Entry e) {
        PetSyncPacket d = ClientState.pets;
        int stage = d == null ? 0 : e.lv() >= d.evo2() ? 2 : e.lv() >= d.evo1() ? 1 : 0;
        return (e.shiny() ? (ja() ? "✦色違い✦ " : "✦Shiny✦ ") : "") + (ja() ? sp.stageJa[stage] : sp.stageEn[stage]);
    }

    private void detail(GuiGraphics g, PetSyncPacket d) {
        int x = left, y = top + H - DETAIL_H;
        g.fill(x, y, x + W, y + DETAIL_H, 0x80000000);
        PetSyncPacket.Entry e = selected();
        if (e == null) {
            g.drawCenteredString(font, Component.translatable("drillionaire.pets.pick"), left + W / 2, y + DETAIL_H / 2 - 4, 0x9AA3B8);
            return;
        }
        PetSpecies sp = PetSpecies.byId(e.species());
        if (sp == null) return;
        g.pose().pushPose();
        g.pose().translate(x + 6, y + 8, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(new ItemStack(ClientPets.icon(sp)), 0, 0);
        g.pose().popPose();
        int tx = x + 44;
        g.drawString(font, Component.literal(stageName(sp, e)).withStyle(s -> s.withBold(true)), tx, y + 5, STAR_COLOR[e.stars() - 1], true);
        String role = ja() ? sp.role.nameJa : sp.role.nameEn;
        g.drawString(font, "★".repeat(e.stars()) + "☆".repeat(5 - e.stars()) + "  [" + role + "]", tx + 150, y + 5, STAR_COLOR[e.stars() - 1], false);
        boolean max = e.lv() >= d.maxLevel();
        g.drawString(font, "Lv " + e.lv() + " / " + d.maxLevel(), tx, y + 17, 0xFFFFFF, false);
        int bw = 120;
        long need = Pet.expNeed(e.lv());
        g.fill(tx + 60, y + 19, tx + 60 + bw, y + 22, 0xFF303040);
        g.fill(tx + 60, y + 19, tx + 60 + (max ? bw : (int) (bw * Math.min(1, e.exp() / (double) need))), y + 22, 0xFF9AE66E);
        String evo = e.lv() < d.evo1() ? (ja() ? "次の進化 Lv " : "Evolves at Lv ") + d.evo1()
                : e.lv() < d.evo2() ? (ja() ? "次の進化 Lv " : "Evolves at Lv ") + d.evo2() : (ja() ? "最終進化" : "Fully evolved");
        g.drawString(font, evo, tx + 190, y + 17, 0x9AA3B8, false);
        g.drawString(font, (ja() ? "効果: " : "Effect: ") + (ja() ? sp.effectJa : sp.effectEn), tx, y + 31, 0xE0E4EE, false);
        g.drawString(font, (ja() ? "ペット技（" : "Skill (every ") + sp.techSeconds + (ja() ? "秒ごと）: " : "s): ") + (ja() ? sp.techJa : sp.techEn),
                tx, y + 43, 0xFFB0D8, false);
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        int gx = gridX(), gy = gridY(), cols = cols();
        if (mx >= gx && my >= gy && mx < gx + cols * CELL && my < gy + rows() * CELL) {
            int i = (int) ((my - gy) / CELL + scroll) * cols + (int) ((mx - gx) / CELL);
            List<PetSyncPacket.Entry> list = sorted();
            if (i >= 0 && i < list.size()) {
                int id = list.get(i).id();
                if (id == selectedId) Network.sendToServer(new PetPacket(isOut(id) ? PetPacket.IN : PetPacket.OUT, id));   // double click
                selectedId = id;
                refresh();
                return true;
            }
        }
        return false;
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        scroll -= (int) Math.signum(delta);
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
