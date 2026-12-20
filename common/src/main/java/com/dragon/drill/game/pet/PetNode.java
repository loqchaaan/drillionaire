package com.dragon.drill.game.pet;

/**
 * The pet tree (飼育ツリー, v0.6): 6 branches x 8 nodes + the center (49), paid with BP (bond points: pet level-ups,
 * evolutions, new species), kept through the collapse. Every branch has the same shape:
 * <pre>
 *   1 -> 2, 3;  2 -> 4 (0/5);  3 -> 5;  6 (4|5);  7 (0/5, 6);  8 capstone (7)
 *   CENTER: opens when 30 nodes have at least one rank
 * </pre>
 */
public enum PetNode {
    // ---------------------------------------------------------------- H: hatching
    H1(Branch.H, "卵の匂い", "Egg Scent", "卵が出る率 +25%", "Eggs drop 25% more often"),
    H2(Branch.H, "温め上手", "Warm Hands", "孵化に必要なブロック -20%", "Eggs hatch with 20% fewer blocks"),
    H3(Branch.H, "目利きの殻", "Lucky Shell", "★3 以上が出やすい", "3+ stars more often"),
    H4(Branch.H, "卵探し", "Egg Hunt", "卵が出る率 +10%（1段ごと）", "Eggs +10% per rank"),
    H5(Branch.H, "きらめく殻", "Shimmer Shell", "色違いの確率 ×2", "Shiny chance ×2"),
    H6(Branch.H, "二つ目の孵化器", "Second Incubator", "卵を 2つ同時に温める", "Warm two eggs at once"),
    H7(Branch.H, "ぬくもり", "Warmth", "孵化に必要なブロック -8%（1段ごと）", "-8% hatch blocks per rank"),
    H8(Branch.H, "選りすぐり", "Hand-Picked", "[KS] いつも ★3 以上。代わりに孵化に 2倍のブロック", "[KS] Always 3+ stars; eggs need twice the blocks"),
    // ---------------------------------------------------------------- T: training
    T1(Branch.T, "よく食べる", "Big Eater", "ペットの経験値 +25%", "Pet exp +25%"),
    T2(Branch.T, "早熟", "Early Bloom", "進化が早い（Lv 10 / 30 → 8 / 25）", "Evolve sooner (Lv 10/30 → 8/25)"),
    T3(Branch.T, "伸びしろ", "Growth Room", "最大 Lv +10", "Max level +10"),
    T4(Branch.T, "特訓", "Drills", "ペットの経験値 +10%（1段ごと）", "Pet exp +10% per rank"),
    T5(Branch.T, "成長の記録", "Growth Log", "Lv 5 ごとに BP +1 追加", "+1 extra BP every 5 levels"),
    T6(Branch.T, "限界突破", "Limit Break", "最大 Lv +10", "Max level +10"),
    T7(Branch.T, "鍛錬", "Training", "ペットの力 +5%（1段ごと）", "Pet power +5% per rank"),
    T8(Branch.T, "天才", "Prodigy", "進化が Lv 5 / 15 になる", "Evolve at Lv 5 and 15"),
    // ---------------------------------------------------------------- C: companions
    C1(Branch.C, "二匹目", "Second Pet", "連れ歩ける数 +1（2匹）", "Take one more pet (2)"),
    C2(Branch.C, "早口", "Quick Call", "ペット技の間隔 -15%", "Pet skills come 15% sooner"),
    C3(Branch.C, "息ぴったり", "In Sync", "常時効果 +15%", "Always-on effects +15%"),
    C4(Branch.C, "相棒", "Partner", "常時効果 +5%（1段ごと）", "Always-on effects +5% per rank"),
    C5(Branch.C, "合図", "Signal", "ペット技の間隔 -15%", "Pet skills come 15% sooner"),
    C6(Branch.C, "三匹目", "Third Pet", "連れ歩ける数 +1（3匹）", "Take one more pet (3)"),
    C7(Branch.C, "大技", "Big Moves", "ペット技の威力 +10%（1段ごと）", "Pet skills +10% per rank"),
    C8(Branch.C, "一騎当千", "One for All", "[KS] 1匹しか連れ歩けない。代わりにその子の力 ×3", "[KS] Only one pet out; it gets ×3 power"),
    // ---------------------------------------------------------------- B: bond
    B1(Branch.B, "なつき", "Affection", "ペットの力 +10%", "Pet power +10%"),
    B2(Branch.B, "群れの宴", "Pack Feast", "坑にいるペット 1匹ごとに 全員の G +2%（最大 +20%）", "Everyone's G +2% per pet in the pit (max +20%)"),
    B3(Branch.B, "ほめて伸ばす", "Praise", "ペット技のあと 5秒間 G +20%", "G +20% for 5 s after a pet skill"),
    B4(Branch.B, "信頼", "Trust", "ペットの力 +4%（1段ごと）", "Pet power +4% per rank"),
    B5(Branch.B, "みんなで育つ", "Grow Together", "坑にほかのプレイヤーがいると ペットの経験値 ×2", "Pet exp ×2 when others are in the pit"),
    B6(Branch.B, "熱い声援", "Cheers", "ペット技で フィーバーゲージ +2%", "Pet skills: fever gauge +2%"),
    B7(Branch.B, "絆の力", "Bond Power", "坑のペット 1匹ごとに 採掘力 +1%（1段ごと）", "Power +1% per pet in the pit, per rank"),
    B8(Branch.B, "群れ", "The Pack", "坑のペット 1匹ごとに 全員のペットの力 +3%（最大 +30%）", "Every pet +3% per pet in the pit (max +30%)"),
    // ---------------------------------------------------------------- W: wild (roles)
    W1(Branch.W, "掘る本能", "Digging Instinct", "掘削・ボスのペット +30%", "Digging and boss pets +30%"),
    W2(Branch.W, "稼ぐ本能", "Earning Instinct", "稼ぎ・ジャックポットのペット +30%", "Earning and jackpot pets +30%"),
    W3(Branch.W, "燃える本能", "Fiery Instinct", "フィーバー・協力のペット +30%", "Fever and co-op pets +30%"),
    W4(Branch.W, "狩りの本能", "Hunting Instinct", "クリティカル・コンボのペット +10%（1段ごと）", "Crit and combo pets +10% per rank"),
    W5(Branch.W, "二連", "Double Up", "ペット技が 15% で 2回続けて出る", "15%: a pet skill goes off twice"),
    W6(Branch.W, "野生の目覚め", "Wild Awakening", "最終進化のペット +25%", "Fully evolved pets +25%"),
    W7(Branch.W, "野生の力", "Wild Strength", "すべてのペット +5%（1段ごと）", "Every pet +5% per rank"),
    W8(Branch.W, "百発百中", "Never Miss", "ギンギツネのダイヤ 25% → 50%、キンスラ・カネヒロイの技 ×2", "Silverfox 25% → 50%; Goldgoo / Coinkeeper skills ×2"),
    // ---------------------------------------------------------------- G: treasure
    G1(Branch.G, "おこづかい", "Allowance", "ペット技で稼ぐ G +30%", "G from pet skills +30%"),
    G2(Branch.G, "宝石の巣", "Gem Nest", "ダイヤ脈・虚空結晶から卵が出る率 ×2", "Diamond / void veins drop eggs twice as often"),
    G3(Branch.G, "誕生祝い", "Birthday", "孵化すると 稼ぎ 30秒分", "Hatching pays 30 s of income"),
    G4(Branch.G, "へそくり", "Nest Egg", "ペット技で稼ぐ G +10%（1段ごと）", "Pet skill G +10% per rank"),
    G5(Branch.G, "深淵の巣", "Abyss Nest", "深い卵・虚空の卵が出やすい", "Deep and void eggs more often"),
    G6(Branch.G, "色違いの輝き", "Shiny Glow", "色違いの力 ×1.2 → ×1.5", "Shiny power ×1.2 → ×1.5"),
    G7(Branch.G, "コアの卵", "Core Eggs", "コアから卵がもう 1つ出る確率 +20%（1段ごと）", "+20% per rank: a second egg from cores"),
    G8(Branch.G, "宝の山", "Treasure Trove", "ペット技のたびに 稼ぎ 5秒分", "Every pet skill pays 5 s of income"),
    // ---------------------------------------------------------------- the center
    CENTER(null, "百獣の主", "Lord of Beasts", "[奥義] すべてのペットの力 ×1.5、ペット技の間隔 -20%。30 ノード取ると開く",
            "[Ult] Every pet ×1.5, pet skills 20% sooner. Opens after 30 nodes");

    public enum Branch {
        H("孵化", "Hatching", 0xFFB86B), T("育成", "Training", 0x9AE66E), C("連れ歩き", "Companions", 0x6FA8FF),
        B("絆", "Bond", 0xFF7A9C), W("野性", "Wild", 0xC08CFF), G("財宝", "Treasure", 0xFFD23F);

        public final String nameJa, nameEn;
        public final int color;

        Branch(String ja, String en, int color) {
            this.nameJa = ja;
            this.nameEn = en;
            this.color = color;
        }
    }

    public static final int CENTER_NEEDS = 30;
    private static final int[] COST = {1, 1, 1, 1, 2, 2, 2, 5};

    public final Branch branch;
    /** 1..8 within the branch (0 for the center). */
    public final int n;
    public final String nameJa, nameEn, descJa, descEn;

    PetNode(Branch branch, String nameJa, String nameEn, String descJa, String descEn) {
        this.branch = branch;
        this.n = branch == null ? 0 : Integer.parseInt(name().substring(1));
        this.nameJa = nameJa;
        this.nameEn = nameEn;
        this.descJa = descJa;
        this.descEn = descEn;
    }

    public boolean ranked() {
        return n == 4 || n == 7;
    }

    public int maxRank() {
        return ranked() ? 5 : 1;
    }

    /** BP for one rank. */
    public int cost() {
        return n == 0 ? 10 : COST[n - 1];
    }

    public boolean keystone() {
        return this == H8 || this == C8;
    }

    private PetNode sibling(int k) {
        return valueOf(branch.name() + k);
    }

    /** Any one of these first (empty: from the center). */
    public PetNode[] prereqs() {
        return switch (n) {
            case 0, 1 -> new PetNode[0];
            case 2, 3 -> new PetNode[]{sibling(1)};
            case 4 -> new PetNode[]{sibling(2)};
            case 5 -> new PetNode[]{sibling(3)};
            case 6 -> new PetNode[]{sibling(4), sibling(5)};
            default -> new PetNode[]{sibling(n - 1)};
        };
    }

    /** Can one more rank be taken (BP not checked)? ranks: by ordinal. */
    public boolean canTake(byte[] ranks) {
        if (ranks[ordinal()] >= maxRank()) return false;
        if (ranks[ordinal()] > 0) return true;
        if (this == CENTER) {
            int taken = 0;
            for (byte r : ranks) if (r > 0) taken++;
            return taken >= CENTER_NEEDS;
        }
        PetNode[] pre = prereqs();
        if (pre.length == 0) return true;
        for (PetNode p : pre) if (ranks[p.ordinal()] > 0) return true;
        return false;
    }

    public static int spent(byte[] ranks) {
        int sp = 0;
        for (PetNode p : values()) sp += p.cost() * ranks[p.ordinal()];
        return sp;
    }

    public static PetNode byId(int ordinal) {
        PetNode[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
