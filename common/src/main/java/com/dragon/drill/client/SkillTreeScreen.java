package com.dragon.drill.client;

import com.dragon.drill.game.Achievement;
import com.dragon.drill.game.Balance;
import com.dragon.drill.game.Tool;
import com.dragon.drill.game.ToolTree;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import com.dragon.drill.math.BigNum;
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
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * The skill tree (SP, reset by the collapse) and the relic tree (RP, forever), drawn like a constellation:
 * hexagon frames with item icons, glowing golden links, branch tags, a hub in the middle and a detail panel at the
 * bottom. Drag to move, wheel to zoom, click a node to select it, click again (or the button) to learn it.
 */
public class SkillTreeScreen extends Screen {
    private static final float UNIT = 44;
    /** Both trees are drawn 1.15x wider than UNIT (8 skill branches need the room; checked for overlaps). */
    private static final float SPREAD = 1.15f;
    /**
     * Where each node of a mining branch sits (n = 1..21): distance from the hub in UNITs, and the angle in half
     * branch-sectors (-1..1; bridges sit at +1, on the border with the next branch). Checked for overlaps
     * (every pair at least ~8 px apart at zoom 1).
     */
    private static final float[][] POLAR = {
            {1.8f, 0}, {3.0f, -0.4f}, {3.0f, 0.4f}, {4.3f, -0.6f}, {4.3f, -0.2f}, {4.3f, 0.2f}, {4.3f, 0.6f},
            {5.6f, -0.36f}, {5.75f, 0}, {5.6f, 0.36f}, {7.0f, -0.5f}, {8.5f, 0},
            {5.6f, -0.72f}, {5.6f, 0.72f}, {7.0f, 0}, {7.0f, 0.5f}, {8.3f, -0.55f}, {8.3f, 0.55f},
            {4.95f, 1.0f}, {6.5f, 1.0f}, {9.0f, 1.0f}};
    private static final int GOLD = 0xFFE7B04A, TOP_H = 30, PANEL_H = 66;
    /** Node kinds. */
    private static final int NORMAL = 0, SHOWCASE = 1, KEYSTONE = 2, ULTIMATE = 3, RANKED = 4, BRIDGE = 5;

    private static float panX, panY, zoom = 0.7f;
    private static boolean relicTab;
    /** The tool tab: which tool's tree (-1: not the tool tab). */
    private static int toolTab = -1;
    /** The pet tree tab. */
    private static boolean petTab;
    private final List<Node> petNodes = new ArrayList<>();

    /** A node of the pet tree. */
    private record PetKey(com.dragon.drill.game.pet.PetNode node) {}

    /** Where each node of a pet branch sits (n = 1..8): distance, angle in half-sectors (6 branches). */
    private static final float[][] PET_POLAR = {{1.9f, 0}, {3.1f, -0.42f}, {3.1f, 0.42f}, {4.3f, -0.5f}, {4.3f, 0.5f}, {5.4f, 0}, {6.5f, 0}, {7.7f, 0}};

    /** Opens the tree on the pet tab. */
    public static SkillTreeScreen forPets() {
        if (!petTab) panX = panY = 0;
        relicTab = false;
        petTab = true;
        return new SkillTreeScreen();
    }
    private final List<Node> skillNodes = new ArrayList<>(), relicNodes = new ArrayList<>();
    @SuppressWarnings("unchecked")
    private final List<Node>[] toolNodes = new List[Tool.values().length];
    private final List<Flat> toolButtons = new ArrayList<>();

    /** A node of a tool's own tree. */
    private record ToolKey(Tool tool, int n) {}

    /** Opens the tree on the mining skills tab (from the upgrade screen). */
    public static SkillTreeScreen forSkills() {
        if (relicTab || toolTab >= 0 || petTab) panX = panY = 0;
        relicTab = false;
        petTab = false;
        toolTab = -1;
        return new SkillTreeScreen();
    }

    /** Opens the tree on a tool's tab. */
    public static SkillTreeScreen forTool(Tool t) {
        relicTab = false;
        petTab = false;
        toolTab = t.ordinal();
        panX = 0;
        panY = toolPan();
        return new SkillTreeScreen();
    }

    /** The tool trees grow upwards from the hub: keep them on the screen. */
    private static float toolPan() {
        return 4.4f * UNIT * SPREAD * zoom;
    }

    private static boolean toolMode() {
        return !relicTab && !petTab && toolTab >= 0;
    }
    private Node selected, hovered;
    private boolean dragging;
    private double dragDist;
    private Flat tabMining, tabRelic, tabTools, tabPets, buySp, respec, learn;
    private final float[][] stars = new float[140][3];

    private enum State { TAKEN, AVAILABLE, AFFORDLESS, LOCKED }

    /** kind: NORMAL .. BRIDGE. */
    private record Node(Object key, float wx, float wy, int color, int kind, ItemStack icon, List<Node> pre, boolean allPre) {}

    public SkillTreeScreen() {
        super(Component.translatable("drillionaire.tree.title"));
        RandomSource rnd = RandomSource.create(7);
        for (float[] s : stars) {
            s[0] = rnd.nextFloat();
            s[1] = rnd.nextFloat();
            s[2] = rnd.nextFloat();
        }
        double half = Math.PI / Skill.Branch.values().length;
        for (Skill s : Skill.values()) {
            float[] p = POLAR[s.n - 1];
            double a = -Math.PI / 2 + s.branch.ordinal() * 2 * half + p[1] * half;
            float wx = (float) (Math.cos(a) * p[0] * UNIT * SPREAD), wy = (float) (Math.sin(a) * p[0] * UNIT * SPREAD);
            int kind = s.ultimate() ? ULTIMATE : s.keystone() ? KEYSTONE : s.showcase() ? SHOWCASE : s.ranked() ? RANKED
                    : s.bridge() ? BRIDGE : NORMAL;
            int color = s.bridge() ? blend(s.branch.color, s.next().color) : s.branch.color;
            skillNodes.add(new Node(s, wx, wy, color, kind, TreeIcons.of(s), new ArrayList<>(), false));
        }
        for (Node n : skillNodes) for (Skill p : ((Skill) n.key).prereqs()) n.pre.add(skillNodes.get(p.ordinal()));
        for (Relic r : Relic.values()) {
            double a = -Math.PI / 2 + r.branch.ordinal() * (Math.PI / 2);
            float[] w = rot(a, r.f, r.s, UNIT * 1.15f);
            int kind = r.cost >= 6 ? ULTIMATE : r.cost >= 4 ? KEYSTONE : r.cost >= 3 ? SHOWCASE : NORMAL;
            relicNodes.add(new Node(r, w[0], w[1], r.branch.color, kind, TreeIcons.of(r), new ArrayList<>(), true));
        }
        for (Node n : relicNodes) for (Relic p : ((Relic) n.key).prereqs()) n.pre.add(relicNodes.get(p.ordinal()));
        int[] colors = {0xFF6B6B, 0xFF6B6B, 0xFF6B6B, 0xFF6B6B, 0x55D0FF, 0x55D0FF, 0x55D0FF, 0xFFD23F, 0xFFD23F, 0xFFD23F, 0xFF7AD9, 0xFF7AD9};
        for (Tool t : Tool.values()) {
            List<Node> list = new ArrayList<>();
            for (int i = 0; i < ToolTree.NODES; i++) {
                ToolTree.Node tn = ToolTree.node(t, i);
                float[] p = ToolTree.POS[i];
                int kind = i == ToolTree.AWAKEN ? ULTIMATE : tn.maxRank() > 1 ? RANKED : i == ToolTree.ROOT ? SHOWCASE : NORMAL;
                list.add(new Node(new ToolKey(t, i), p[0] * UNIT * SPREAD, p[1] * UNIT * SPREAD, colors[i], kind, TreeIcons.of(t, i),
                        new ArrayList<>(), i == ToolTree.AWAKEN));
            }
            for (Node n : list) for (int p : ToolTree.prereqs(((ToolKey) n.key).n())) n.pre.add(list.get(p));
            toolNodes[t.ordinal()] = list;
        }
        double petHalf = Math.PI / com.dragon.drill.game.pet.PetNode.Branch.values().length;
        for (com.dragon.drill.game.pet.PetNode pn : com.dragon.drill.game.pet.PetNode.values()) {
            float wx = 0, wy = 0;
            int color = 0xFF7A9C;
            if (pn.branch != null) {
                float[] p = PET_POLAR[pn.n - 1];
                double a = -Math.PI / 2 + pn.branch.ordinal() * 2 * petHalf + p[1] * petHalf;
                wx = (float) (Math.cos(a) * p[0] * UNIT * SPREAD);
                wy = (float) (Math.sin(a) * p[0] * UNIT * SPREAD);
                color = pn.branch.color;
            }
            int kind = pn == com.dragon.drill.game.pet.PetNode.CENTER ? ULTIMATE : pn.keystone() ? KEYSTONE : pn.ranked() ? RANKED : pn.n == 8 ? SHOWCASE : NORMAL;
            petNodes.add(new Node(new PetKey(pn), wx, wy, color, kind, TreeIcons.of(pn), new ArrayList<>(), false));
        }
        for (Node n : petNodes) for (com.dragon.drill.game.pet.PetNode p : ((PetKey) n.key).node().prereqs()) n.pre.add(petNodes.get(p.ordinal()));
    }

    private static float[] rot(double a, float f, float s, float unit) {
        return new float[]{(float) ((f * Math.cos(a) - s * Math.sin(a)) * unit), (float) ((f * Math.sin(a) + s * Math.cos(a)) * unit)};
    }

    // ------------------------------------------------------------ widgets

    /** A flat dark button with a coloured edge (the tree's own look instead of the stone buttons). */
    private static class Flat extends Button {
        int accent;
        boolean on;

        Flat(int x, int y, int w, int h, Component msg, int accent, OnPress press) {
            super(x, y, w, h, msg, press, DEFAULT_NARRATION);
            this.accent = accent;
        }

        @Override
        protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
            boolean hot = isHoveredOrFocused() && active;
            int edge = !active ? 0xFF3A3F4C : on || hot ? 0xFF000000 | accent : 0xFF000000 | darken(accent, 0.6f);
            int fill = !active ? 0xE0141820 : on ? 0xF0000000 | darken(accent, 0.35f) : hot ? 0xF01E2638 : 0xE0141A28;
            round(g, getX(), getY(), width, height, edge);
            round(g, getX() + 1, getY() + 1, width - 2, height - 2, fill);
            var font = net.minecraft.client.Minecraft.getInstance().font;
            int c = !active ? 0xFF707480 : on ? 0xFFFFFFFF : 0xFF000000 | lighten(accent, 0.35f);
            g.drawCenteredString(font, getMessage(), getX() + width / 2, getY() + (height - 8) / 2, c);
        }
    }

    @Override
    protected void init() {
        addRenderableWidget(new Flat(8, 6, 84, 18, Component.translatable("drillionaire.tree.back"), 0xA0A0B0,
                b -> minecraft.setScreen(new UpgradeScreen())));
        tabMining = addRenderableWidget(new Flat(width / 2 - 164, 6, 80, 18, Component.translatable("drillionaire.tree.tab_mining"),
                0x55D0FF, b -> switchTab(0)));
        tabRelic = addRenderableWidget(new Flat(width / 2 - 82, 6, 80, 18, Component.translatable("drillionaire.tree.tab_relic"),
                0xE070FF, b -> switchTab(1)));
        tabTools = addRenderableWidget(new Flat(width / 2, 6, 80, 18, Component.translatable("drillionaire.tree.tab_tools"),
                0xFF7AD9, b -> switchTab(2)));
        tabPets = addRenderableWidget(new Flat(width / 2 + 82, 6, 80, 18, Component.translatable("drillionaire.tree.tab_pets"),
                0xFF7A9C, b -> switchTab(3)));
        toolButtons.clear();
        for (Tool t : Tool.values()) {
            ItemStack icon = new ItemStack(com.dragon.drill.content.DrillContent.TOOLS[t.ordinal()].get());
            Flat f = addRenderableWidget(new Flat(8, TOP_H + 6 + t.ordinal() * 24, 22, 22, Component.empty(), 0xFF7AD9, b -> {
                toolTab = t.ordinal();
                selected = null;
            }) {
                @Override
                protected void renderWidget(GuiGraphics g, int mx, int my, float pt) {
                    super.renderWidget(g, mx, my, pt);
                    g.renderItem(icon, getX() + 3, getY() + 3);
                }
            });
            f.setTooltip(net.minecraft.client.gui.components.Tooltip.create(Component.translatable("item.drillionaire.abyss_" + t.id)));
            toolButtons.add(f);
        }
        buySp = addRenderableWidget(new Flat(width - 176, TOP_H + 6, 168, 18, Component.empty(), 0x55D0FF,
                b -> Network.sendToServer(new SkillPacket(SkillPacket.BUY_SP, 0))));
        respec = addRenderableWidget(new Flat(width - 176, TOP_H + 28, 168, 18, Component.translatable("drillionaire.tree.respec"), 0xFF8080,
                b -> Network.sendToServer(new SkillPacket(SkillPacket.RESPEC, 0))));
        learn = addRenderableWidget(new Flat(0, 0, 96, 20, Component.empty(), GOLD & 0xFFFFFF, b -> learnSelected()));
        refresh();
    }

    /** 0 skills, 1 relics, 2 tools. */
    private void switchTab(int tab) {
        int now = relicTab ? 1 : petTab ? 3 : toolMode() ? 2 : 0;
        if (now == tab) return;
        relicTab = tab == 1;
        petTab = tab == 3;
        if (tab == 2 && toolTab < 0) toolTab = 0;
        if (tab == 0) toolTab = -1;
        panX = 0;
        panY = tab == 2 ? toolPan() : 0;
        selected = null;
    }

    @Override
    public void tick() {
        refresh();
    }

    private void refresh() {
        BigNum cost = Balance.skillPointCost(ClientState.spBought);
        buySp.setMessage(Component.translatable("drillionaire.tree.buy_sp", cost.format()));
        buySp.active = ClientState.g().gte(cost);
        buySp.visible = !relicTab && !toolMode() && !petTab;
        respec.visible = !relicTab && !toolMode() && !petTab && ClientState.has(Relic.X05);
        tabPets.on = petTab;
        for (int i = 0; i < toolButtons.size(); i++) {
            Flat f = toolButtons.get(i);
            f.visible = toolMode();
            f.on = toolTab == i;
        }
        tabTools.on = toolMode();
        respec.active = !ClientState.respecUsed && ClientState.skills.count() > 0;
        tabMining.on = !relicTab && !toolMode() && !petTab;
        tabRelic.on = relicTab;
        Node focus = selected != null ? selected : null;
        learn.visible = focus != null;
        if (focus != null) {
            State st = state(focus);
            learn.active = st == State.AVAILABLE;
            learn.setMessage(st == State.TAKEN ? Component.translatable("drillionaire.tree.taken")
                    : Component.translatable(rank(focus) > 0 ? "drillionaire.tree.rank_up" : "drillionaire.tree.learn", costText(focus)));
            int px = width / 2 - 220;
            learn.setX(px + 440 - 104);
            learn.setY(height - PANEL_H - 6 + PANEL_H - 28);
        }
    }

    private void learnSelected() {
        if (selected == null || state(selected) != State.AVAILABLE) return;
        if (selected.key instanceof Skill s) Network.sendToServer(new SkillPacket(SkillPacket.TAKE, s.ordinal()));
        else if (selected.key instanceof Relic r) Network.sendToServer(new SkillPacket(SkillPacket.TAKE_RELIC, r.ordinal()));
        else if (selected.key instanceof PetKey pk) Network.sendToServer(new com.dragon.drill.network.PetPacket(com.dragon.drill.network.PetPacket.NODE, pk.node().ordinal()));
        else if (selected.key instanceof ToolKey k) Network.sendToServer(new SkillPacket(SkillPacket.TOOL_NODE, k.tool().ordinal() * 16 + k.n()));
    }

    // ------------------------------------------------------------ state

    private static int petBp() {
        return ClientState.pets == null ? 0 : ClientState.pets.bp();
    }

    private static boolean owns(Tool t) {
        return (ClientState.tools & t.bit()) != 0;
    }

    private static State state(Node n) {
        if (n.key instanceof Skill s) {
            if (ClientState.skills.rank(s) >= s.maxRank()) return State.TAKEN;
            if (!ClientState.skills.canTake(s, ClientState.prestiges(), ClientState.keystoneLimit())) return State.LOCKED;
            return ClientState.sp >= s.cost() ? State.AVAILABLE : State.AFFORDLESS;
        }
        if (n.key instanceof PetKey pk) {
            if (rank(n) >= maxRank(n)) return State.TAKEN;
            if (!pk.node().canTake(ClientState.petTree())) return State.LOCKED;
            return petBp() >= pk.node().cost() ? State.AVAILABLE : State.AFFORDLESS;
        }
        if (n.key instanceof ToolKey k) {
            if (rank(n) >= maxRank(n)) return State.TAKEN;
            if (!owns(k.tool()) || !ToolTree.canTake(ClientState.toolTree, k.tool(), k.n())) return State.LOCKED;
            return ClientState.g().gte(toolCost(k)) ? State.AVAILABLE : State.AFFORDLESS;
        }
        Relic r = (Relic) n.key;
        if (ClientState.has(r)) return State.TAKEN;
        if (!r.canTake(ClientState.relics, ClientState.prestiges())) return State.LOCKED;
        return ClientState.rp >= r.cost ? State.AVAILABLE : State.AFFORDLESS;
    }

    private static BigNum toolCost(ToolKey k) {
        return ToolTree.cost(k.tool(), k.n(), ToolTree.rank(ClientState.toolTree, k.tool(), k.n()));
    }

    private static int cost(Node n) {
        return n.key instanceof Skill s ? s.cost() : n.key instanceof Relic r ? r.cost : n.key instanceof PetKey pk ? pk.node().cost() : 0;
    }

    /** "SP 2", "RP 3", "1.2万 G". */
    private static String costText(Node n) {
        if (n.key instanceof ToolKey k) return toolCost(k).format() + " G";
        if (n.key instanceof PetKey) return "BP " + cost(n);
        return (n.key instanceof Relic ? "RP " : "SP ") + cost(n);
    }

    /** At least one rank taken (lights the links). */
    private static boolean taken(Node n) {
        return rank(n) > 0;
    }

    private static int rank(Node n) {
        if (n.key instanceof Skill s) return ClientState.skills.rank(s);
        if (n.key instanceof ToolKey k) return ToolTree.rank(ClientState.toolTree, k.tool(), k.n());
        if (n.key instanceof PetKey pk) return ClientState.petTree()[pk.node().ordinal()];
        return ClientState.has((Relic) n.key) ? 1 : 0;
    }

    private static int maxRank(Node n) {
        if (n.key instanceof Skill s) return s.maxRank();
        if (n.key instanceof ToolKey k) return ToolTree.node(k.tool(), k.n()).maxRank();
        if (n.key instanceof PetKey pk) return pk.node().maxRank();
        return 1;
    }

    private static String name(Node n) {
        boolean ja = ClientState.ja();
        if (n.key instanceof ToolKey k) return ja ? ToolTree.node(k.tool(), k.n()).nameJa() : ToolTree.node(k.tool(), k.n()).nameEn();
        if (n.key instanceof PetKey pk) return ja ? pk.node().nameJa : pk.node().nameEn;
        return n.key instanceof Skill s ? (ja ? s.nameJa : s.nameEn) : ja ? ((Relic) n.key).nameJa : ((Relic) n.key).nameEn;
    }

    private static String desc(Node n) {
        boolean ja = ClientState.ja();
        if (n.key instanceof ToolKey k) return ja ? ToolTree.node(k.tool(), k.n()).descJa() : ToolTree.node(k.tool(), k.n()).descEn();
        if (n.key instanceof PetKey pk) return ja ? pk.node().descJa : pk.node().descEn;
        return n.key instanceof Skill s ? (ja ? s.descJa : s.descEn) : ja ? ((Relic) n.key).descJa : ((Relic) n.key).descEn;
    }

    private List<Node> nodes() {
        return relicTab ? relicNodes : petTab ? petNodes : toolMode() ? toolNodes[toolTab] : skillNodes;
    }

    private float sx(Node n) {
        return width / 2f + panX + n.wx * zoom;
    }

    private float sy(Node n) {
        return hubY() + n.wy * zoom;
    }

    private float hubX() {
        return width / 2f + panX;
    }

    private float hubY() {
        return (TOP_H + height - PANEL_H) / 2f + panY;
    }

    private static float radius(Node n) {
        return switch (n.kind) {
            case ULTIMATE -> 18;
            case KEYSTONE -> 17;
            case SHOWCASE -> 15;
            case BRIDGE -> 14;
            case RANKED -> 11;
            default -> 13;
        };
    }

    private Node hit(double mx, double my) {
        if (my < TOP_H || my > height - PANEL_H - 8) return null;
        for (Node n : nodes()) {
            float r = radius(n) * zoom + 2;
            if (Math.abs(mx - sx(n)) <= r && Math.abs(my - sy(n)) <= r) return n;
        }
        return null;
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void render(GuiGraphics g, int mx, int my, float pt) {
        hovered = hit(mx, my);
        float t = DrillClient.ticks + pt;
        background(g, t);
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        links(vc, m, t);
        for (Node n : nodes()) frame(vc, m, n, t);
        if (!petTab) hub(vc, m);   // the pet tree has its center node there
        g.flush();
        for (Node n : nodes()) icon(g, n);
        labels(g);
        topBar(g);
        panel(g);
        g.pose().pushPose();
        g.pose().translate(0, 0, 400);   // the buttons above the top bar and the panel (they are drawn at z 330)
        super.render(g, mx, my, pt);
        g.pose().popPose();
        Component ach = Component.translatable("drillionaire.tree.achievements", Integer.bitCount(ClientState.achievements),
                Achievement.values().length);
        if (!relicTab && !toolMode() && !petTab) {
            g.drawString(font, ach, 8, height - 12, 0xFFD23F, true);
            if (mx < 8 + font.width(ach) && my > height - 14) achievementsTooltip(g, mx, my);
        }
        if (hovered != null && hovered != selected) {
            g.renderTooltip(font, Component.literal(name(hovered)).withStyle(s -> s.withColor(hovered.color)), mx, my);
        }
    }

    private void background(GuiGraphics g, float t) {
        g.fillGradient(0, 0, width, height, 0xFF0A0E19, 0xFF121A2B);
        for (float[] s : stars) {
            float tw = 0.5f + 0.5f * Mth.sin(t * 0.05f + s[2] * 20);
            int a = (int) (40 + 120 * s[2] * tw);
            int x = (int) (s[0] * width + panX * 0.15f) % width, y = (int) (s[1] * height + panY * 0.15f) % height;
            if (x < 0) x += width;
            if (y < 0) y += height;
            int size = s[2] > 0.85f ? 2 : 1;
            g.fill(x, y, x + size, y + size, (a << 24) | 0xC8D8FF);
        }
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        float u = UNIT * zoom * SPREAD;
        // rings and spokes: the "chart" behind the constellation
        if (toolMode()) {   // the tool trees: just a glow under the hub
            disc(vc, m, hubX(), hubY(), 1.3f * u, 0x60201838, 48);
            g.flush();
            return;
        }
        float[] rings = relicTab ? new float[]{1.9f, 3.0f, 4.1f, 5.2f, 6.2f} : petTab ? new float[]{2.5f, 3.7f, 4.9f, 6.0f, 7.1f, 8.3f} : new float[]{2.4f, 3.65f, 4.95f, 6.3f, 7.7f, 9.6f};
        for (int i = 0; i < rings.length; i++) ring(vc, m, hubX(), hubY(), rings[i] * u, 1.2f, i % 2 == 0 ? 0x22A8B8FF : 0x14A8B8FF, 128);
        int branches = relicTab ? 4 : petTab ? com.dragon.drill.game.pet.PetNode.Branch.values().length : Skill.Branch.values().length;
        float spoke = relicTab ? 7.2f : petTab ? 9.2f : 10.6f;
        for (int b = 0; b < branches; b++) {
            double a = -Math.PI / 2 + b * (2 * Math.PI / branches);
            line(vc, m, hubX(), hubY(), hubX() + (float) Math.cos(a) * spoke * u, hubY() + (float) Math.sin(a) * spoke * u, 1f, 0x10A8B8FF);
        }
        disc(vc, m, hubX(), hubY(), 1.3f * u, 0x60201838, 48);
        g.flush();
    }

    private void links(VertexConsumer vc, Matrix4f m, float t) {
        for (Node n : nodes()) {
            float x2 = sx(n), y2 = sy(n);
            List<float[]> from = new ArrayList<>();
            List<Node> src = new ArrayList<>(n.pre);
            if (src.isEmpty()) from.add(new float[]{hubX(), hubY(), 1});
            for (Node p : src) from.add(new float[]{sx(p), sy(p), taken(p) ? 1 : 0});
            for (float[] f : from) {
                boolean lit = f[2] == 1 && taken(n);
                boolean open = f[2] == 1 && !taken(n);
                if (lit) {
                    line(vc, m, f[0], f[1], x2, y2, 7 * zoom, 0x30E7B04A);
                    line(vc, m, f[0], f[1], x2, y2, 2.6f * zoom, GOLD);
                    // light running along the link
                    float k = ((t * 0.02f + (n.wx + n.wy) * 0.013f) % 1 + 1) % 1;
                    float px = Mth.lerp(k, f[0], x2), py = Mth.lerp(k, f[1], y2);
                    disc(vc, m, px, py, 2.2f * zoom, 0xFFFFF4C8, 8);
                } else if (open) {
                    line(vc, m, f[0], f[1], x2, y2, 1.6f * zoom, 0x90FFFFFF);
                } else {
                    line(vc, m, f[0], f[1], x2, y2, 1.2f * zoom, 0x30A0A8C0);
                }
            }
        }
    }

    private void frame(VertexConsumer vc, Matrix4f m, Node n, float t) {
        float x = sx(n), y = sy(n), r = radius(n) * zoom;
        State st = state(n);
        float pulse = 0.5f + 0.5f * Mth.sin(t * 0.25f + n.wx * 0.05f);
        if (st == State.AVAILABLE) shape(vc, m, n, x, y, r + (4 + 3 * pulse) * zoom, ((int) (60 + 80 * pulse) << 24) | n.color);
        if (st == State.TAKEN) shape(vc, m, n, x, y, r + 5 * zoom, 0x50E7B04A);
        if (n == selected) shape(vc, m, n, x, y, r + 4.5f * zoom, 0xFFFFFFFF);
        int edge = switch (st) {
            case TAKEN -> GOLD;
            case AVAILABLE -> 0xFF000000 | lighten(n.color, 0.25f * pulse);
            case AFFORDLESS -> 0xFF000000 | darken(n.color, 0.55f);
            default -> 0xFF363B48;
        };
        if (n.kind == KEYSTONE && st != State.LOCKED && st != State.TAKEN) edge = 0xFFB070FF;
        int fill = switch (st) {
            case TAKEN -> 0xFF000000 | darken(n.color, 0.42f);
            case AVAILABLE -> 0xFF1C2436;
            case AFFORDLESS -> 0xFF161C2A;
            default -> 0xFF0E1118;
        };
        if (st != State.TAKEN && rank(n) > 0) fill = 0xFF000000 | darken(n.color, 0.3f);   // some ranks taken
        shape(vc, m, n, x, y, r, edge);
        shape(vc, m, n, x, y, r - 2.2f * zoom, n.kind == ULTIMATE && st == State.TAKEN ? 0xFF4A3410 : fill);
        if (n.kind == ULTIMATE) shape(vc, m, n, x, y, r - 4.2f * zoom, st == State.TAKEN ? 0xFF000000 | darken(n.color, 0.5f) : fill);
        if (n.kind == RANKED && rank(n) > 0) {   // a gold arc that fills up with the ranks
            int seg = 40, upTo = seg * rank(n) / maxRank(n);
            for (int i = 0; i < upTo; i++) {
                double a0 = -Math.PI / 2 + 2 * Math.PI * i / seg, a1 = -Math.PI / 2 + 2 * Math.PI * (i + 1) / seg;
                float ro = r + 3 * zoom, ri = r + 1 * zoom;
                quad(vc, m, x + (float) Math.cos(a0) * ri, y + (float) Math.sin(a0) * ri, x + (float) Math.cos(a0) * ro,
                        y + (float) Math.sin(a0) * ro, x + (float) Math.cos(a1) * ro, y + (float) Math.sin(a1) * ro,
                        x + (float) Math.cos(a1) * ri, y + (float) Math.sin(a1) * ri, GOLD);
            }
        }
    }

    /** Hexagon for most nodes, a diamond for keystones, a circle for ranked nodes, a flat hexagon for bridges. */
    private static void shape(VertexConsumer vc, Matrix4f m, Node n, float x, float y, float r, int argb) {
        switch (n.kind) {
            case KEYSTONE -> quad(vc, m, x, y - r, x + r, y, x, y + r, x - r, y, argb);
            case RANKED -> disc(vc, m, x, y, r, argb, 24);
            case BRIDGE -> hex(vc, m, x, y, r, argb, 0);
            default -> hex(vc, m, x, y, r, argb);
        }
    }

    private void hub(VertexConsumer vc, Matrix4f m) {
        float r = Math.max(16, 26 * zoom);
        hex(vc, m, hubX(), hubY(), r + 5, 0x40E7B04A);
        hex(vc, m, hubX(), hubY(), r, GOLD);
        hex(vc, m, hubX(), hubY(), r - 2.5f, 0xFF2A1A40);
    }

    private void icon(GuiGraphics g, Node n) {
        float x = sx(n), y = sy(n);
        if (x < -30 || y < -30 || x > width + 30 || y > height + 30) return;
        float s = zoom * switch (n.kind) {
            case ULTIMATE -> 1.25f;
            case NORMAL -> 0.95f;
            case RANKED -> 0.8f;
            default -> 1.05f;
        };
        g.pose().pushPose();
        g.pose().translate(x - 8 * s, y - 8 * s, 0);
        g.pose().scale(s, s, 1);
        g.renderItem(n.icon, 0, 0);
        g.pose().popPose();
        State st = state(n);
        if (st == State.LOCKED || st == State.AFFORDLESS) {
            g.pose().pushPose();
            g.pose().translate(0, 0, 300);
            float r = (radius(n) - 2.2f) * zoom;
            Matrix4f m = g.pose().last().pose();
            VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
            shape(vc, m, n, x, y, r, st == State.LOCKED ? 0xB00E1118 : 0x60161C2A);
            g.flush();
            g.pose().popPose();
        }
    }

    private void labels(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 320);
        // hub text
        ItemStack pick = toolMode() ? TreeIcons.of(Tool.values()[toolTab], 0) : TreeIcons.root();
        float hs = Math.max(1.2f, 1.9f * zoom);
        g.pose().pushPose();
        g.pose().translate(hubX() - 8 * hs, hubY() - 8 * hs - 3 * zoom, -20);
        g.pose().scale(hs, hs, 1);
        if (!petTab) g.renderItem(pick, 0, 0);
        g.pose().popPose();
        String hubText = relicTab ? "RP " + ClientState.rp : petTab ? "BP " + petBp() : toolMode() ? ClientState.g().format() + " G" : "SP " + ClientState.sp;
        chip(g, (int) hubX(), (int) (hubY() + Math.max(16, 26 * zoom) - 4), hubText, relicTab ? 0xE070FF : toolMode() ? 0xFFD23F : 0x55D0FF, true);
        // branch tags
        if (toolMode()) {
            Tool t = Tool.values()[toolTab];
            tag(g, hubX(), hubY() + (ToolTree.POS[ToolTree.MASTERY][1] - 1.1f) * UNIT * SPREAD * zoom,
                    Component.translatable("item.drillionaire.abyss_" + t.id).getString() + (owns(t) ? "" : ClientState.ja() ? "（未購入）" : " (not bought)"), 0xFF7AD9);
        } else if (petTab) {
            for (com.dragon.drill.game.pet.PetNode.Branch b : com.dragon.drill.game.pet.PetNode.Branch.values()) {
                float[] w = rot(-Math.PI / 2 + b.ordinal() * (2 * Math.PI / com.dragon.drill.game.pet.PetNode.Branch.values().length), 8.9f, 0, UNIT * SPREAD);
                tag(g, hubX() + w[0] * zoom, hubY() + w[1] * zoom, ClientState.ja() ? b.nameJa : b.nameEn, b.color);
            }
        } else if (relicTab) {
            for (Relic.Branch b : Relic.Branch.values()) {
                float[] w = rot(-Math.PI / 2 + b.ordinal() * (Math.PI / 2), 6.7f, 0, UNIT * 1.15f);
                tag(g, hubX() + w[0] * zoom, hubY() + w[1] * zoom, ClientState.ja() ? b.nameJa : b.nameEn, b.color);
            }
        } else {
            for (Skill.Branch b : Skill.Branch.values()) {
                float[] w = rot(-Math.PI / 2 + b.ordinal() * (2 * Math.PI / Skill.Branch.values().length), 10.1f, 0, UNIT * SPREAD);
                tag(g, hubX() + w[0] * zoom, hubY() + w[1] * zoom, ClientState.ja() ? b.nameJa : b.nameEn, b.color);
            }
        }
        // cost / MAX chips under the nodes
        if (zoom >= 0.7f) {
            for (Node n : nodes()) {
                State st = state(n);
                String text = maxRank(n) > 1 ? rank(n) + "/" + maxRank(n)
                        : st == State.TAKEN ? "MAX" : costText(n);
                int c = st == State.TAKEN ? 0xFFD23F : st == State.AVAILABLE ? 0xFFFFFF : 0x8890A0;
                chip(g, (int) sx(n), (int) (sy(n) + radius(n) * zoom + 1), text, c, false);
            }
        }
        g.pose().popPose();
    }

    private void chip(GuiGraphics g, int cx, int y, String text, int color, boolean big) {
        float s = big ? 1f : 0.72f;
        int w = (int) (font.width(text) * s) + 6, h = (int) (8 * s) + 4;
        round(g, cx - w / 2, y, w, h, 0xE0080A12);
        g.pose().pushPose();
        g.pose().translate(cx - font.width(text) * s / 2, y + 2, 0);
        g.pose().scale(s, s, 1);
        g.drawString(font, text, 0, 0, 0xFF000000 | color, false);
        g.pose().popPose();
    }

    private void tag(GuiGraphics g, float x, float y, String text, int color) {
        int w = font.width(text) + 14, h = 15;
        int x0 = (int) (x - w / 2f), y0 = (int) (y - h / 2f);
        round(g, x0, y0, w, h, 0xFF000000 | color);
        round(g, x0 + 1, y0 + 1, w - 2, h - 2, 0xF0000000 | darken(color, 0.22f));
        g.drawCenteredString(font, text, (int) x, y0 + 4, 0xFF000000 | lighten(color, 0.3f));
    }

    private void topBar(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 330);
        g.fillGradient(0, 0, width, TOP_H, 0xF0060910, 0xE00A0E18);
        g.fill(0, TOP_H - 1, width, TOP_H, 0x60E7B04A);
        // currencies at the right of the tabs
        int x = width / 2 + 172;
        x = currency(g, x, "◆ SP " + ClientState.sp, 0x55D0FF);
        x = currency(g, x, "✦ RP " + ClientState.rp, 0xE070FF);
        currency(g, x, "● " + ClientState.g().format() + " G", 0xFFD23F);
        g.pose().popPose();
    }

    private int currency(GuiGraphics g, int x, String text, int color) {
        if (x + font.width(text) + 12 > width - 4) return x;
        int w = font.width(text) + 10;
        round(g, x, 7, w, 16, 0xFF000000 | darken(color, 0.5f));
        round(g, x + 1, 8, w - 2, 14, 0xF00C101A);
        g.drawString(font, text, x + 5, 11, 0xFF000000 | color, false);
        return x + w + 4;
    }

    private void panel(GuiGraphics g) {
        g.pose().pushPose();
        g.pose().translate(0, 0, 330);
        int pw = 440, px = width / 2 - pw / 2, py = height - PANEL_H - 6;
        Node n = selected;
        int edge = n == null ? 0xFF3A4256 : 0xFF000000 | n.color;
        round(g, px, py, pw, PANEL_H, edge);
        round(g, px + 1, py + 1, pw - 2, PANEL_H - 2, 0xF20A0E18);
        if (n == null) {
            g.drawCenteredString(font, Component.translatable(relicTab ? "drillionaire.tree.pick_relic" : petTab ? "drillionaire.tree.pick_pet" : toolMode() ? "drillionaire.tree.pick_tool" : "drillionaire.tree.pick"),
                    width / 2, py + PANEL_H / 2 - 4, 0xFF9AA3B8);
            g.pose().popPose();
            return;
        }
        // icon in a hexagon
        Matrix4f m = g.pose().last().pose();
        VertexConsumer vc = g.bufferSource().getBuffer(RenderType.gui());
        hex(vc, m, px + 30, py + PANEL_H / 2f, 22, 0xFF000000 | n.color);
        hex(vc, m, px + 30, py + PANEL_H / 2f, 19.5f, 0xFF161C2A);
        g.flush();
        g.pose().pushPose();
        g.pose().translate(px + 30 - 16, py + PANEL_H / 2f - 16, 0);
        g.pose().scale(2, 2, 1);
        g.renderItem(n.icon, 0, 0);
        g.pose().popPose();
        g.pose().pushPose();
        g.pose().translate(0, 0, 200);
        boolean ja = ClientState.ja();
        String kind = n.kind == ULTIMATE ? (relicTab ? "" : toolMode() ? "" : ja ? "  [奥義]" : "  [Ultimate]")
                : relicTab ? "" : toolMode() && n.kind != RANKED ? "" : switch (n.kind) {
                    case KEYSTONE -> "  [KS]";
                    case SHOWCASE -> ja ? "  [演出]" : "  [Show]";
                    case RANKED -> "  " + rank(n) + "/" + maxRank(n);
                    default -> "";
                };
        g.drawString(font, Component.literal(name(n) + kind).withStyle(s -> s.withBold(true)), px + 60, py + 7, 0xFF000000 | n.color, true);
        int ty = py + 20;
        String d = desc(n);
        if (n.kind == RANKED) d = (ja ? "1段ごとに " : "Per rank: ") + d + (ja ? "（今 " : " (now ×") + rank(n) + (ja ? "段）" : ")");
        for (FormattedCharSequence line : font.split(Component.literal(d), pw - 60 - 112)) {
            g.drawString(font, line, px + 60, ty, 0xFFE0E4EE, false);
            ty += 10;
        }
        Component status = switch (state(n)) {
            case TAKEN -> Component.translatable("drillionaire.tree.taken");
            case AVAILABLE -> Component.translatable("drillionaire.tree.click");
            case AFFORDLESS -> n.key instanceof PetKey ? Component.translatable("drillionaire.tree.need_bp", cost(n) - petBp())
                    : n.key instanceof ToolKey k ? Component.translatable("drillionaire.tree.need_g", toolCost(k).format())
                    : Component.translatable(relicTab ? "drillionaire.tree.need_rp" : "drillionaire.tree.need_sp",
                    cost(n) - (relicTab ? ClientState.rp : ClientState.sp));
            default -> lockedReason(n);
        };
        g.drawString(font, status, px + 60, py + PANEL_H - 12, state(n) == State.AVAILABLE ? 0xFF80FF80 : 0xFFA0A8B8, false);
        g.pose().popPose();
        g.pose().popPose();
    }

    private Component lockedReason(Node n) {
        if (n.key instanceof PetKey pk) {
            return Component.translatable(pk.node() == com.dragon.drill.game.pet.PetNode.CENTER ? "drillionaire.tree.need_30" : "drillionaire.tree.need_prev",
                    com.dragon.drill.game.pet.PetNode.CENTER_NEEDS);
        }
        if (n.key instanceof ToolKey k) {
            if (!owns(k.tool())) return Component.translatable("drillionaire.tree.tool_not_owned");
            return Component.translatable(k.n() == ToolTree.AWAKEN ? "drillionaire.tree.need_all3" : "drillionaire.tree.need_prev");
        }
        if (n.key instanceof Skill s) {
            if (ClientState.prestiges() < s.minPrestiges()) return Component.translatable("drillionaire.tree.second_run");
            if (s.keystone() && ClientState.skills.keystones() >= ClientState.keystoneLimit()) {
                return Component.translatable("drillionaire.tree.one_keystone");
            }
            return Component.translatable("drillionaire.tree.need_prev");
        }
        Relic r = (Relic) n.key;
        return ClientState.prestiges() < r.minPrestiges ? Component.translatable("drillionaire.tree.need_runs", r.minPrestiges + 1)
                : Component.translatable("drillionaire.tree.need_prev_all");
    }

    private void achievementsTooltip(GuiGraphics g, int mx, int my) {
        List<FormattedCharSequence> lines = new ArrayList<>();
        for (Achievement a : Achievement.values()) {
            boolean done = (ClientState.achievements & a.bit()) != 0;
            lines.add(Component.literal((done ? "✔ " : "・ ") + (ClientState.ja() ? a.nameJa : a.nameEn))
                    .withStyle(st -> st.withColor(done ? 0x80FF80 : 0xA0A0A0)).getVisualOrderText());
        }
        g.renderTooltip(font, lines, mx, my);
    }

    // ------------------------------------------------------------ shapes

    private static void vertex(VertexConsumer vc, Matrix4f m, float x, float y, int argb) {
        vc.vertex(m, x, y, 0).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, argb >>> 24).endVertex();
    }

    /**
     * GUI quads are back-face culled: they must wind like GuiGraphics.fill (top-left, bottom-left, bottom-right,
     * top-right: negative signed area in screen coordinates). Quads that come the other way round are flipped.
     */
    private static void quad(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, float x3, float y3, float x4, float y4,
                             int argb) {
        float area = (x1 * y2 - x2 * y1) + (x2 * y3 - x3 * y2) + (x3 * y4 - x4 * y3) + (x4 * y1 - x1 * y4);
        if (area > 0) {
            vertex(vc, m, x4, y4, argb);
            vertex(vc, m, x3, y3, argb);
            vertex(vc, m, x2, y2, argb);
            vertex(vc, m, x1, y1, argb);
        } else {
            vertex(vc, m, x1, y1, argb);
            vertex(vc, m, x2, y2, argb);
            vertex(vc, m, x3, y3, argb);
            vertex(vc, m, x4, y4, argb);
        }
    }

    /** Pointy-top hexagon as a fan of 3 quads. */
    private static void hex(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb) {
        hex(vc, m, cx, cy, r, argb, -90);
    }

    /** Hexagon whose first corner is at startDeg (-90: pointy top, 0: flat top). */
    private static void hex(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb, int startDeg) {
        float[] px = new float[6], py = new float[6];
        for (int i = 0; i < 6; i++) {
            double a = Math.toRadians(startDeg + 60 * i);
            px[i] = cx + (float) Math.cos(a) * r;
            py[i] = cy + (float) Math.sin(a) * r;
        }
        quad(vc, m, cx, cy, px[0], py[0], px[1], py[1], px[2], py[2], argb);
        quad(vc, m, cx, cy, px[2], py[2], px[3], py[3], px[4], py[4], argb);
        quad(vc, m, cx, cy, px[4], py[4], px[5], py[5], px[0], py[0], argb);
    }

    private static void disc(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, int argb, int seg) {
        for (int i = 0; i < seg; i += 2) {
            double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg, a2 = 2 * Math.PI * (i + 2) / seg;
            quad(vc, m, cx, cy, cx + (float) Math.cos(a0) * r, cy + (float) Math.sin(a0) * r, cx + (float) Math.cos(a1) * r,
                    cy + (float) Math.sin(a1) * r, cx + (float) Math.cos(a2) * r, cy + (float) Math.sin(a2) * r, argb);
        }
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float cx, float cy, float r, float w, int argb, int seg) {
        for (int i = 0; i < seg; i++) {
            double a0 = 2 * Math.PI * i / seg, a1 = 2 * Math.PI * (i + 1) / seg;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0), c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            quad(vc, m, cx + c0 * r, cy + s0 * r, cx + c0 * (r + w), cy + s0 * (r + w), cx + c1 * (r + w), cy + s1 * (r + w),
                    cx + c1 * r, cy + s1 * r, argb);
        }
    }

    private static void line(VertexConsumer vc, Matrix4f m, float x1, float y1, float x2, float y2, float w, int argb) {
        float dx = x2 - x1, dy = y2 - y1;
        float len = (float) Math.sqrt(dx * dx + dy * dy);
        if (len < 0.01f) return;
        float nx = -dy / len * w / 2, ny = dx / len * w / 2;
        quad(vc, m, x1 + nx, y1 + ny, x1 - nx, y1 - ny, x2 - nx, y2 - ny, x2 + nx, y2 + ny, argb);
    }

    /** Rectangle with its corner pixels cut (a little roundness). */
    private static void round(GuiGraphics g, int x, int y, int w, int h, int argb) {
        g.fill(x + 1, y, x + w - 1, y + h, argb);
        g.fill(x, y + 1, x + 1, y + h - 1, argb);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, argb);
    }

    private static int darken(int rgb, float f) {
        int r = (int) ((rgb >> 16 & 255) * f), g = (int) ((rgb >> 8 & 255) * f), b = (int) ((rgb & 255) * f);
        return r << 16 | g << 8 | b;
    }

    private static int blend(int a, int b) {
        return ((a >> 16 & 255) + (b >> 16 & 255)) / 2 << 16 | ((a >> 8 & 255) + (b >> 8 & 255)) / 2 << 8 | ((a & 255) + (b & 255)) / 2;
    }

    private static int lighten(int rgb, float f) {
        int r = rgb >> 16 & 255, g = rgb >> 8 & 255, b = rgb & 255;
        r += (int) ((255 - r) * f);
        g += (int) ((255 - g) * f);
        b += (int) ((255 - b) * f);
        return r << 16 | g << 8 | b;
    }

    // ------------------------------------------------------------ input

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
            if (dragDist < 4 && my > TOP_H && my < height - PANEL_H - 8) {
                Node n = hit(mx, my);
                if (n != null && n == selected && state(n) == State.AVAILABLE) learnSelected();   // second click learns
                selected = n;
                refresh();
            }
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double delta) {
        float old = zoom;
        zoom = Mth.clamp(zoom * (delta > 0 ? 1.15f : 1 / 1.15f), 0.3f, 2.5f);
        float cx = hubX(), cy = hubY();
        panX += (float) ((mx - cx) * (1 - zoom / old));
        panY += (float) ((my - cy) * (1 - zoom / old));
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int mods) {
        if ((key == 257 || key == 335) && selected != null) {   // Enter learns the selected node
            learnSelected();
            return true;
        }
        return super.keyPressed(key, scan, mods);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
