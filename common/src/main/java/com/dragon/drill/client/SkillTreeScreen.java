package com.dragon.drill.client;

import com.dragon.drill.game.Achievement;
import com.dragon.drill.game.Balance;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.network.Network;
import com.dragon.drill.network.SkillPacket;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Two trees: the mining skill tree (SP, reset by the collapse) and the relic tree (RP, forever). Drag to move,
 * mouse wheel to zoom, click a glowing node to learn it. Client only.
 */
public class SkillTreeScreen extends Screen {
    private static final float UNIT = 34;
    /** Where each node of a mining branch sits: (distance from the root, sideways), in UNITs. */
    private static final float[][] LOCAL = {
            {1.3f, 0}, {2.3f, -0.75f}, {2.3f, 0.75f}, {3.3f, -1.25f}, {3.3f, -0.42f}, {3.3f, 0.42f}, {3.3f, 1.25f},
            {4.3f, -0.95f}, {4.5f, 0}, {4.3f, 0.95f}, {5.4f, -1.2f}, {5.7f, 0.25f}};

    private static float panX, panY, zoom = 1;
    private static boolean relicTab;
    private boolean dragging;
    private double dragDist;
    private Button buySp, tab, respec;

    public SkillTreeScreen() {
        super(Component.translatable("drillionaire.tree.title"));
    }

    @Override
    protected void init() {
        addRenderableWidget(Button.builder(Component.translatable("drillionaire.tree.back"), b -> minecraft.setScreen(new UpgradeScreen()))
                .bounds(8, 8, 90, 20).build());
        tab = addRenderableWidget(Button.builder(Component.empty(), b -> {
            relicTab = !relicTab;
            panX = panY = 0;
        }).bounds(102, 8, 110, 20).build());
        buySp = addRenderableWidget(Button.builder(Component.empty(), b -> Network.sendToServer(new SkillPacket(SkillPacket.BUY_SP, 0)))
                .bounds(width - 178, 8, 170, 20).build());
        respec = addRenderableWidget(Button.builder(Component.translatable("drillionaire.tree.respec"),
                b -> Network.sendToServer(new SkillPacket(SkillPacket.RESPEC, 0))).bounds(width - 178, 30, 170, 20).build());
        refresh();
    }

    @Override
    public void tick() {
        refresh();
    }

    private void refresh() {
        var cost = Balance.skillPointCost(ClientState.spBought);
        buySp.setMessage(Component.translatable("drillionaire.tree.buy_sp", cost.format()));
        buySp.active = ClientState.g().gte(cost);
        buySp.visible = !relicTab;
        respec.visible = !relicTab && ClientState.has(Relic.X05);
        respec.active = !ClientState.respecUsed && ClientState.skills.count() > 0;
        tab.setMessage(Component.translatable(relicTab ? "drillionaire.tree.to_mining" : "drillionaire.tree.to_relic"));
    }

    private static boolean ja() {
        return ClientState.ja();
    }

    private float rootX() {
        return width / 2f + panX;
    }

    private float rootY() {
        return height / 2f + 10 + panY;
    }

    private float[] at(double angle, float f, float s, float unit) {
        double wx = f * Math.cos(angle) - s * Math.sin(angle), wy = f * Math.sin(angle) + s * Math.cos(angle);
        return new float[]{(float) (rootX() + wx * unit * zoom), (float) (rootY() + wy * unit * zoom)};
    }

    private float[] pos(Skill s) {
        double angle = -Math.PI / 2 + s.branch.ordinal() * (2 * Math.PI / Skill.Branch.values().length);
        float[] l = LOCAL[s.n - 1];
        return at(angle, l[0], l[1], UNIT);
    }

    private float[] pos(Relic r) {
        double angle = -Math.PI / 2 + r.branch.ordinal() * (Math.PI / 2);
        return at(angle, r.f, r.s, UNIT * 1.2f);
    }

    private static int size(Skill s) {
        return s.ultimate() ? 22 : s.keystone() ? 20 : s.showcase() ? 17 : 14;
    }

    private enum State { TAKEN, AVAILABLE, AFFORDLESS, LOCKED }

    private static State state(Skill s) {
        if (ClientState.has(s)) return State.TAKEN;
        if (!ClientState.skills.canTake(s, ClientState.prestiges(), ClientState.keystoneLimit())) return State.LOCKED;
        return ClientState.sp >= s.cost() ? State.AVAILABLE : State.AFFORDLESS;
    }

    private static State state(Relic r) {
        if (ClientState.has(r)) return State.TAKEN;
        if (!r.canTake(ClientState.relics, ClientState.prestiges())) return State.LOCKED;
        return ClientState.rp >= r.cost ? State.AVAILABLE : State.AFFORDLESS;
    }

    private Skill hoveredSkill(double mx, double my) {
        for (Skill s : Skill.values()) {
            float[] p = pos(s);
            float h = size(s) * zoom / 2 + 2;
            if (Math.abs(mx - p[0]) <= h && Math.abs(my - p[1]) <= h) return s;
        }
        return null;
    }

    private Relic hoveredRelic(double mx, double my) {
        for (Relic r : Relic.values()) {
            float[] p = pos(r);
            float h = 20 * zoom / 2 + 2;
            if (Math.abs(mx - p[0]) <= h && Math.abs(my - p[1]) <= h) return r;
        }
        return null;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float pt) {
        renderBackground(g);
        g.fill(0, 0, width, height, relicTab ? 0xB0100808 : 0xB0080810);
        if (relicTab) renderRelics(g);
        else renderSkills(g);
        // header
        g.drawCenteredString(font, relicTab ? Component.translatable("drillionaire.tree.relic_title") : title, width / 2, 10, 0xFFD23F);
        g.drawCenteredString(font, relicTab ? Component.translatable("drillionaire.tree.rp", ClientState.rp)
                : Component.translatable("drillionaire.tree.sp", ClientState.sp), width / 2, 22, relicTab ? 0xFFB0FF : 0x80FFFF);
        int done = Integer.bitCount(ClientState.achievements);
        Component ach = Component.translatable("drillionaire.tree.achievements", done, Achievement.values().length);
        if (!relicTab) g.drawString(font, ach, 8, height - 14, 0xFFD23F, true);
        g.drawString(font, Component.translatable(relicTab ? "drillionaire.tree.relic_help" : "drillionaire.tree.help"), 8, 32, 0x909090, false);
        super.render(g, mouseX, mouseY, pt);

        if (relicTab) {
            Relic r = hoveredRelic(mouseX, mouseY);
            if (r != null) relicTooltip(g, r, mouseX, mouseY);
        } else {
            Skill hov = hoveredSkill(mouseX, mouseY);
            if (hov != null) tooltip(g, hov, mouseX, mouseY);
            else if (mouseX < 8 + font.width(ach) && mouseY > height - 16) achievementsTooltip(g, mouseX, mouseY);
        }
    }

    private void renderSkills(GuiGraphics g) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (Skill s : Skill.values()) {
            float[] to = pos(s);
            Skill[] pre = s.prereqs();
            if (pre.length == 0) line(vc, m, rootX(), rootY(), to[0], to[1], ClientState.has(s) ? 0xFF000000 | s.branch.color : 0x60FFFFFF, 2f * zoom);
            for (Skill p : pre) {
                float[] from = pos(p);
                boolean lit = ClientState.has(p) && ClientState.has(s);
                int c = lit ? 0xFF000000 | s.branch.color : ClientState.has(p) ? 0xA0FFFFFF : 0x40FFFFFF;
                line(vc, m, from[0], from[1], to[0], to[1], c, (lit ? 2.5f : 1.5f) * zoom);
            }
        }
        g.flush();
        root(g, ja() ? "深淵" : "Abyss", 0xFF301848, 0xE0C0FF);
        for (Skill.Branch b : Skill.Branch.values()) {
            double angle = -Math.PI / 2 + b.ordinal() * (2 * Math.PI / Skill.Branch.values().length);
            float[] p = at(angle, 6.6f, 0, UNIT);
            g.drawCenteredString(font, ja() ? b.nameJa : b.nameEn, (int) p[0], (int) p[1] - 4, b.color);
        }
        for (Skill s : Skill.values()) {
            String label = s.ultimate() ? "★" : s.keystone() ? "◆" : Integer.toString(s.cost());
            node(g, pos(s), size(s), state(s), s.branch.color, s.keystone() || s.ultimate(), label);
        }
    }

    private void renderRelics(GuiGraphics g) {
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        for (Relic r : Relic.values()) {
            float[] to = pos(r);
            Relic[] pre = r.prereqs();
            if (pre.length == 0) line(vc, m, rootX(), rootY(), to[0], to[1], ClientState.has(r) ? 0xFF000000 | r.branch.color : 0x60FFFFFF, 2f * zoom);
            for (Relic p : pre) {
                float[] from = pos(p);
                boolean lit = ClientState.has(p) && ClientState.has(r);
                int c = lit ? 0xFF000000 | r.branch.color : ClientState.has(p) ? 0xA0FFFFFF : 0x40FFFFFF;
                line(vc, m, from[0], from[1], to[0], to[1], c, (lit ? 2.5f : 1.5f) * zoom);
            }
        }
        g.flush();
        root(g, ja() ? "遺物" : "Relics", 0xFF483018, 0xFFE0A0);
        for (Relic.Branch b : Relic.Branch.values()) {
            float[] p = at(-Math.PI / 2 + b.ordinal() * (Math.PI / 2), 6.6f, 0, UNIT * 1.2f);
            g.drawCenteredString(font, ja() ? b.nameJa : b.nameEn, (int) p[0], (int) p[1] - 4, b.color);
        }
        for (Relic r : Relic.values()) node(g, pos(r), 20, state(r), r.branch.color, r.cost >= 5, Integer.toString(r.cost));
    }

    private void root(GuiGraphics g, String text, int bg, int fg) {
        int rr = (int) (14 * zoom);
        g.fill((int) rootX() - rr, (int) rootY() - rr, (int) rootX() + rr, (int) rootY() + rr, bg);
        g.drawCenteredString(font, text, (int) rootX(), (int) rootY() - 4, fg);
    }

    private void node(GuiGraphics g, float[] p, int size, State st, int color, boolean special, String label) {
        float blink = 0.5f + 0.5f * Mth.sin(DrillClient.ticks * 0.3f);
        int h = (int) (size * zoom / 2);
        int x = (int) p[0], y = (int) p[1];
        int border = switch (st) {
            case TAKEN -> special ? 0xFFFFD23F : 0xFFFFFFFF;
            case AVAILABLE -> 0xFF000000 | lerp(0x806020, 0xFFE060, blink);
            case AFFORDLESS -> 0xFF808060;
            default -> special ? 0xFF604020 : 0xFF404040;
        };
        int fill = switch (st) {
            case TAKEN -> 0xFF000000 | color;
            case AVAILABLE, AFFORDLESS -> 0xFF000000 | darken(color, 0.35f);
            default -> 0xFF1A1A1A;
        };
        g.fill(x - h - 1, y - h - 1, x + h + 1, y + h + 1, border);
        g.fill(x - h, y - h, x + h, y + h, fill);
        if (zoom >= 0.8f) g.drawCenteredString(font, label, x, y - 4, st == State.TAKEN ? 0x202020 : 0xFFFFFF);
    }

    private void tooltip(GuiGraphics g, Skill s, int mx, int my) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        String name = (ja() ? s.nameJa : s.nameEn) + (s.keystone() ? " [KS]" : s.ultimate() ? (ja() ? " [奥義]" : " [Ult]") : "");
        lines.add(Component.literal(name).withStyle(st -> st.withColor(s.branch.color)).getVisualOrderText());
        lines.addAll(font.split(Component.literal(ja() ? s.descJa : s.descEn), 220));
        lines.add(Component.literal("SP " + s.cost()).withStyle(st -> st.withColor(0x80FFFF)).getVisualOrderText());
        Component status = switch (state(s)) {
            case TAKEN -> Component.translatable("drillionaire.tree.taken");
            case AVAILABLE -> Component.translatable("drillionaire.tree.click");
            case AFFORDLESS -> Component.translatable("drillionaire.tree.need_sp", s.cost() - ClientState.sp);
            default -> ClientState.prestiges() < s.minPrestiges() ? Component.translatable("drillionaire.tree.second_run")
                    : s.keystone() && ClientState.skills.keystones() >= ClientState.keystoneLimit()
                    ? Component.translatable("drillionaire.tree.one_keystone") : Component.translatable("drillionaire.tree.need_prev");
        };
        lines.add(status.getVisualOrderText());
        g.renderTooltip(font, lines, mx, my);
    }

    private void relicTooltip(GuiGraphics g, Relic r, int mx, int my) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        lines.add(Component.literal(ja() ? r.nameJa : r.nameEn).withStyle(st -> st.withColor(r.branch.color)).getVisualOrderText());
        lines.addAll(font.split(Component.literal(ja() ? r.descJa : r.descEn), 220));
        lines.add(Component.literal("RP " + r.cost).withStyle(st -> st.withColor(0xFFB0FF)).getVisualOrderText());
        Component status = switch (state(r)) {
            case TAKEN -> Component.translatable("drillionaire.tree.taken");
            case AVAILABLE -> Component.translatable("drillionaire.tree.click");
            case AFFORDLESS -> Component.translatable("drillionaire.tree.need_rp", r.cost - ClientState.rp);
            default -> ClientState.prestiges() < r.minPrestiges ? Component.translatable("drillionaire.tree.need_runs", r.minPrestiges + 1)
                    : Component.translatable("drillionaire.tree.need_prev_all");
        };
        lines.add(status.getVisualOrderText());
        g.renderTooltip(font, lines, mx, my);
    }

    private void achievementsTooltip(GuiGraphics g, int mx, int my) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Achievement a : Achievement.values()) {
            boolean done = (ClientState.achievements & a.bit()) != 0;
            lines.add(Component.literal((done ? "✔ " : "・ ") + (ja() ? a.nameJa : a.nameEn))
                    .withStyle(st -> st.withColor(done ? 0x80FF80 : 0xA0A0A0)).getVisualOrderText());
        }
        g.renderTooltip(font, lines, mx, my);
    }

    /** A line as one quad (thick). */
    private static void line(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, int argb, float w) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        int a = argb >>> 24, r = argb >> 16 & 255, gg = argb >> 8 & 255, b = argb & 255;
        vc.vertex(m, x1 + nx, y1 + ny, 0).color(r, gg, b, a).endVertex();
        vc.vertex(m, x1 - nx, y1 - ny, 0).color(r, gg, b, a).endVertex();
        vc.vertex(m, x2 - nx, y2 - ny, 0).color(r, gg, b, a).endVertex();
        vc.vertex(m, x2 + nx, y2 + ny, 0).color(r, gg, b, a).endVertex();
    }

    private static int darken(int rgb, float f) {
        int r = (int) ((rgb >> 16 & 255) * f), g = (int) ((rgb >> 8 & 255) * f), b = (int) ((rgb & 255) * f);
        return r << 16 | g << 8 | b;
    }

    private static int lerp(int a, int b, float t) {
        int r = (int) Mth.lerp(t, a >> 16 & 255, b >> 16 & 255), g = (int) Mth.lerp(t, a >> 8 & 255, b >> 8 & 255),
                bl = (int) Mth.lerp(t, a & 255, b & 255);
        return r << 16 | g << 8 | bl;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (super.mouseClicked(mx, my, button)) return true;
        if (button == 0) {
            dragging = true;
            dragDist = 0;
            return true;
        }
        return false;
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (dragging && button == 0) {
            panX += (float) dx;
            panY += (float) dy;
            dragDist += Math.abs(dx) + Math.abs(dy);
            return true;
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (dragging && button == 0) {
            dragging = false;
            if (dragDist < 4) {
                if (relicTab) {
                    Relic r = hoveredRelic(mx, my);
                    if (r != null && state(r) == State.AVAILABLE) Network.sendToServer(new SkillPacket(SkillPacket.TAKE_RELIC, r.ordinal()));
                } else {
                    Skill s = hoveredSkill(mx, my);
                    if (s != null && state(s) == State.AVAILABLE) Network.sendToServer(new SkillPacket(SkillPacket.TAKE, s.ordinal()));
                }
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        float old = zoom;
        zoom = Mth.clamp(zoom * (delta > 0 ? 1.15f : 1 / 1.15f), 0.45f, 2.5f);
        float cx = rootX(), cy = rootY();
        panX += (float) ((mx - cx) * (1 - zoom / old));
        panY += (float) ((my - cy) * (1 - zoom / old));
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
