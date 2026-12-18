package com.dragon.drill.game;

import com.dragon.drill.math.BigNum;

/**
 * Each tool's own small skill tree (v0.5, DESIGN.md §0.9): 12 nodes, bought with G, kept through the collapse.
 * <pre>
 *            11 mastery (0/5)
 *            10 awakening (needs 3, 6 and 9)
 *   3          6          9
 *   2 (0/5)    5          8
 *   1 (0/5)    4          7
 *   power      shape      special
 *            0 root
 * </pre>
 * 0 / 1 / 2 / 3 / 11 are the same for every tool; 4-10 are the tool's own.
 */
public final class ToolTree {
    public static final int NODES = 12;
    public static final int ROOT = 0, POWER = 1, COOLDOWN = 2, PROFIT = 3, AWAKEN = 10, MASTERY = 11;

    public record Node(int n, int maxRank, double cost, String nameJa, String nameEn, String descJa, String descEn) {}

    private static final Node[][] TREE = new Node[Tool.values().length][NODES];

    private ToolTree() {}

    /** Where each node sits (UNITs; y up is negative). */
    public static final float[][] POS = {
            {0, -1.5f}, {-2.1f, -2.6f}, {-2.9f, -3.8f}, {-3.2f, -5.1f}, {0, -2.9f}, {0, -4.1f}, {0, -5.3f},
            {2.1f, -2.6f}, {2.9f, -3.8f}, {3.2f, -5.1f}, {0, -6.7f}, {0, -8.0f}};

    private static void common(Tool t) {
        Node[] a = TREE[t.ordinal()];
        a[ROOT] = new Node(ROOT, 1, 1, "手になじむ", "Broken In", "技の威力 +20%", "Skill damage +20%");
        a[POWER] = new Node(POWER, 5, 1, "鍛え直し", "Reforge", "技の威力 +10%（1段ごと）", "Skill damage +10% per rank");
        a[COOLDOWN] = new Node(COOLDOWN, 5, 1.5, "手入れ", "Maintenance", "クールタイム -5%（1段ごと）", "Cooldown -5% per rank");
        a[PROFIT] = new Node(PROFIT, 1, 6, "稼ぎの技", "Profitable Skill", "技で稼ぐ G +25%", "G from this skill +25%");
        a[MASTERY] = new Node(MASTERY, 5, 30, "極意", "Mastery", "技の威力 +20%（1段ごと）", "Skill damage +20% per rank");
    }

    private static void own(Tool t, int n, double cost, String nameJa, String nameEn, String descJa, String descEn) {
        TREE[t.ordinal()][n] = new Node(n, 1, cost, nameJa, nameEn, descJa, descEn);
    }

    static {
        for (Tool t : Tool.values()) {
            TREE[t.ordinal()][AWAKEN] = new Node(AWAKEN, 1, 60, "", "", "", "");
            common(t);
        }
        // shovel
        own(Tool.SHOVEL, 4, 2, "広い刃", "Wide Blade", "扇が +15° 広がる", "The fan is 15° wider");
        own(Tool.SHOVEL, 5, 4, "長い柄", "Long Shaft", "届く距離 +4", "Reach +4");
        own(Tool.SHOVEL, 6, 8, "深掘り", "Deep Scoop", "下の層も半分の威力で削る", "Also digs the layer below at half damage");
        own(Tool.SHOVEL, 7, 2, "宝探し", "Treasure Hunt", "技で割った鉱脈の G ×2", "Veins broken by the skill: G ×2");
        own(Tool.SHOVEL, 8, 4, "土煙", "Dust Cloud", "技のあと 3秒間 スイング速度 +20%", "Swing speed +20% for 3s after the skill");
        own(Tool.SHOVEL, 9, 8, "地ならし上手", "Grading Pro", "技で 50ブロック壊すごとに フィーバーゲージ +3%", "Fever gauge +3% per 50 blocks the skill breaks");
        own(Tool.SHOVEL, AWAKEN, 60, "覚醒: 大津波", "Awakening: Tsunami", "波が端まで行くと 逆向きに戻ってくる", "The wave rolls back after it reaches the end");
        // axe
        own(Tool.AXE, 4, 2, "長い断層", "Long Fault", "地割れの長さ +12", "Fault length +12");
        own(Tool.AXE, 5, 4, "太い断層", "Wide Fault", "地割れの幅 +2", "Fault width +2");
        own(Tool.AXE, 6, 8, "深い断層", "Deep Fault", "4層目まで割る", "Splits 4 layers deep");
        own(Tool.AXE, 7, 2, "樵の目", "Feller's Eye", "地割れが当たったアンカー・コアに ×3", "×3 on anchors and cores in the fault");
        own(Tool.AXE, 8, 4, "裂け目", "Rift", "技で壊したブロックの連鎖率 +20%", "Chain +20% for blocks the skill breaks");
        own(Tool.AXE, 9, 8, "二度振り", "Double Chop", "15% で 1秒後にもう 1本", "15%: a second fault 1s later");
        own(Tool.AXE, AWAKEN, 60, "覚醒: 三叉断層", "Awakening: Trident Fault", "地割れが前と左右斜めの 3方向に走る", "The fault runs 3 ways: ahead and 30° to each side");
        // tnt
        own(Tool.TNT, 4, 2, "大きな爆発", "Big Blast", "爆発の半径 +2", "Blast radius +2");
        own(Tool.TNT, 5, 4, "深い爆発", "Deep Blast", "下の層も同じ大きさで吹き飛ばす", "The layer below gets the full blast");
        own(Tool.TNT, 6, 8, "弾薬箱", "Ammo Crate", "最大 +1個", "+1 charge");
        own(Tool.TNT, 7, 2, "短い導火線", "Short Fuse", "爆発まで 2秒 → 1秒", "Fuse 2s → 1s");
        own(Tool.TNT, 8, 4, "連鎖反応", "Chain Reaction", "誘爆の倍率 ×1.5 → ×2.5", "Sympathetic blasts ×1.5 → ×2.5");
        own(Tool.TNT, 9, 8, "火薬の熱", "Powder Heat", "爆発 1回ごとに フィーバーゲージ +3%", "Fever gauge +3% per blast");
        own(Tool.TNT, AWAKEN, 60, "覚醒: クラスター", "Awakening: Cluster", "爆発のあと 子爆弾 6個が周りに散って爆発", "After the blast, 6 bomblets scatter and go off");
        // hammer
        own(Tool.HAMMER, 4, 2, "重い頭", "Heavy Head", "最大の半径 +4", "Max radius +4");
        own(Tool.HAMMER, 5, 4, "早いため", "Quick Wind-up", "最大ためまでの時間 -1秒", "Full charge 1s sooner");
        own(Tool.HAMMER, 6, 8, "地鳴り", "Rumble", "下の層も全部の範囲で揺らす", "The layer below shakes over the whole radius");
        own(Tool.HAMMER, 7, 2, "叩き割り", "Smash", "中心（半径 3）は ×3", "×3 in the middle (radius 3)");
        own(Tool.HAMMER, 8, 4, "地盤砕き", "Bedrock Breaker", "衝撃波の中のアンカー・コアに ×2", "×2 on anchors and cores in the wave");
        own(Tool.HAMMER, 9, 8, "満身の一撃", "Full Swing", "最大ためで撃つと フィーバーゲージ +5%", "A full charge: fever gauge +5%");
        own(Tool.HAMMER, AWAKEN, 60, "覚醒: 余震", "Awakening: Aftershocks", "1秒後と 2秒後に 半分の大きさの余震", "Two half-size aftershocks, 1s and 2s later");
        // bow
        own(Tool.BOW, 4, 2, "矢筒", "Quiver", "矢 +10本", "+10 arrows");
        own(Tool.BOW, 5, 4, "広い雨", "Wide Rain", "降る範囲の半径 +3", "Rain radius +3");
        own(Tool.BOW, 6, 8, "貫く矢", "Piercing", "4層目まで貫く", "Arrows go 4 layers deep");
        own(Tool.BOW, 7, 2, "狙撃", "Sniper", "1本目は狙った点に ×10", "The first arrow hits your mark ×10");
        own(Tool.BOW, 8, 4, "金の鏃", "Golden Heads", "技で割った鉱脈の G ×3", "Veins broken by the skill: G ×3");
        own(Tool.BOW, 9, 8, "早撃ち", "Quick Draw", "降り始めが早く、間隔も半分", "The rain starts sooner and falls twice as fast");
        own(Tool.BOW, AWAKEN, 60, "覚醒: 爆裂矢", "Awakening: Blast Arrows", "矢が着弾で 半径 2 の小爆発", "Arrows burst (radius 2) where they land");
        // trident
        own(Tool.TRIDENT, 4, 2, "長い跳ね", "Long Arc", "跳ねる回数 +5", "+5 bounces");
        own(Tool.TRIDENT, 5, 4, "遠雷", "Far Thunder", "跳ね先を探す範囲 14 → 22", "Looks for targets 22 blocks away (from 14)");
        own(Tool.TRIDENT, 6, 8, "太い雷", "Thick Bolt", "跳ねた先の範囲 半径 1 → 2", "Bounce radius 1 → 2");
        own(Tool.TRIDENT, 7, 2, "鉱脈落雷", "Vein Strike", "技で割った鉱脈の G ×2", "Veins broken by the skill: G ×2");
        own(Tool.TRIDENT, 8, 4, "帯電", "Charged Up", "技のあと 5秒間 クリティカル率 +15%", "Crit +15% for 5s after the skill");
        own(Tool.TRIDENT, 9, 8, "嵐の目", "Eye of the Storm", "最初の雷の半径 3 → 5", "First bolt radius 3 → 5");
        own(Tool.TRIDENT, AWAKEN, 60, "覚醒: 枝分かれ", "Awakening: Forking", "跳ねるたびに 近くへもう 1本落ちる", "Every bounce forks: a second bolt nearby");
        // rod
        own(Tool.ROD, 4, 2, "勘どころ", "Feel for It", "「ぴったり」の受付 +0.1秒", "Perfect window +0.1s");
        own(Tool.ROD, 5, 4, "大物狙い", "Big Game", "釣った G ×1.5", "Catches ×1.5");
        own(Tool.ROD, 6, 8, "よく釣れる餌", "Good Bait", "当たりが早く来る（1〜2.5秒）", "Bites come sooner (1-2.5s)");
        own(Tool.ROD, 7, 2, "宝の地図", "Treasure Map", "ぴったりで釣ると 床にダイヤ脈が 1つ出る", "A perfect catch puts a diamond vein in the floor");
        own(Tool.ROD, 8, 4, "おすそ分け釣り", "Sharing Catch", "釣った G の 10% を 坑の全員に", "10% of the catch to everyone in the pit");
        own(Tool.ROD, 9, 8, "入れ食い", "Feeding Frenzy", "ぴったりのあと 50% で クールタイムなし", "After a perfect catch, 50%: no cooldown");
        own(Tool.ROD, AWAKEN, 60, "覚醒: 二匹がけ", "Awakening: Double Hook", "30% で 2匹かかる（報酬 ×2）", "30%: two fish at once (×2)");
        // sword
        own(Tool.SWORD, 4, 2, "太い刃", "Broad Blade", "斬撃の幅 7 → 11", "Blade width 7 → 11");
        own(Tool.SWORD, 5, 4, "早いため", "Quick Charge", "ため 2秒 → 1.2秒", "Charge 2s → 1.2s");
        own(Tool.SWORD, 6, 8, "深い刃", "Deep Edge", "下の層も同じ威力で斬る", "Full damage on the layers below too");
        own(Tool.SWORD, 7, 2, "光の残滓", "Afterlight", "斬撃で壊したブロックの G ×1.5", "Blocks the blade breaks: G ×1.5");
        own(Tool.SWORD, 8, 4, "聖なる熱", "Holy Heat", "技を使うと フィーバーゲージ +20%", "Using the skill: fever gauge +20%");
        own(Tool.SWORD, 9, 8, "十字の構え", "Cross Stance", "フィーバー外でも 25% で 十字に 2本", "25%: a cross of two blades outside fever too");
        own(Tool.SWORD, AWAKEN, 60, "覚醒: 返し刃", "Awakening: Return Edge", "1秒後に 斬撃がもう一度戻ってくる", "1s later the blade comes back");
    }

    public static Node node(Tool t, int n) {
        return TREE[t.ordinal()][n];
    }

    public static int index(Tool t, int n) {
        return t.ordinal() * NODES + n;
    }

    /** G for the next rank: the tool's price x the node's cost x 2.5^rank. */
    public static BigNum cost(Tool t, int n, int rank) {
        return t.price().mul(node(t, n).cost() * Math.pow(2.5, rank));
    }

    /** One of these first (the awakening needs all three branch ends). */
    public static int[] prereqs(int n) {
        return switch (n) {
            case ROOT -> new int[0];
            case 1, 4, 7 -> new int[]{ROOT};
            case AWAKEN -> new int[]{3, 6, 9};
            case MASTERY -> new int[]{AWAKEN};
            default -> new int[]{n - 1};
        };
    }

    public static int rank(byte[] ranks, Tool t, int n) {
        return ranks[index(t, n)];
    }

    /** Can one more rank be bought (not maxed, prerequisites)? G isn't checked here. */
    public static boolean canTake(byte[] ranks, Tool t, int n) {
        if (rank(ranks, t, n) >= node(t, n).maxRank()) return false;
        if (rank(ranks, t, n) > 0) return true;
        int[] pre = prereqs(n);
        if (pre.length == 0) return true;
        if (n == AWAKEN) {
            for (int p : pre) if (rank(ranks, t, p) == 0) return false;
            return true;
        }
        for (int p : pre) if (rank(ranks, t, p) > 0) return true;
        return false;
    }
}
