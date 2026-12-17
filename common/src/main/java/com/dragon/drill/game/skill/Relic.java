package com.dragon.drill.game.skill;

/**
 * The relic tree: 4 branches x 6 nodes, paid with RP (relic points, from collapses), kept forever (DESIGN.md §0.6).
 * Everyone gets the same RP; each player chooses their own nodes. World nodes (W) work when anyone in the pit has
 * them. f / s: where the node sits in the screen (distance from the root, sideways).
 */
public enum Relic {
    // ---------------------------------------------------------------- W: world
    W01(1, 0, "", 1.3f, 0, "早期拡張", "Early Widening", "65×65 への拡張が 深度 20 → 10", "The pit widens at depth 10 instead of 20"),
    W02(2, 0, "W01", 2.4f, 0, "異質地層の覚醒", "Strange Strata", "層イベント（鉱脈ラッシュ・メテオ・ネオン）が 1.6 倍起きやすい", "Layer events ×1.6 more often"),
    W03(2, 0, "W02", 3.4f, -0.7f, "区画の豊穣", "Fertile Sectors", "どの層にも 豊穣か共鳴の区画が必ずある", "Every layer has a rich or resonant sector"),
    W04(3, 0, "W02", 3.4f, 0.7f, "アンカー地図", "Anchor Map", "アンカーの HP ×0.5、シンクロ崩落の猶予 +3秒", "Anchors ×0.5 HP, sync window +3s"),
    W05(4, 2, "W03&W04", 4.5f, 0, "深淵の星穴", "Star Hole", "深度 60 で 129×129 のメガピットに広がる（報酬 ×2）", "At depth 60 the pit becomes 129×129 (rewards ×2)"),
    W06(5, 3, "W05", 5.6f, 0, "地殻の記憶", "Crust Memory", "深度 100 から G ×1.5", "G ×1.5 from depth 100"),
    // ---------------------------------------------------------------- L: legacy
    L01(1, 0, "", 1.3f, 0, "先人の知恵", "Ancestors' Wisdom", "周回の最初から SP +5", "Start every run with +5 SP"),
    L02(2, 0, "L01", 2.4f, -0.6f, "滑らかな転生", "Smooth Rebirth", "深度 1〜25 の HP −40%", "Depth 1-25: HP −40%"),
    L03(2, 0, "L01", 2.4f, 0.6f, "自動購入ギア", "Auto-buy Gear", "強化画面に「全部 MAX」ボタン", "An \"all MAX\" button in the upgrades"),
    L04(3, 0, "L02", 3.5f, -0.7f, "さらなる先人の知恵", "More Wisdom", "周回の最初から さらに SP +10", "Another +10 SP at the start of a run"),
    L05(4, 0, "L03", 3.5f, 0.7f, "記録された範囲", "Recorded Range", "採掘範囲 Lv 1 を持ったまま始まる", "Start every run with Range Lv 1"),
    L06(6, 3, "L04&L05", 4.7f, 0, "深度ジャンプ", "Depth Jump", "大崩落のあと 最高記録の 25% の深度から始まる", "After a collapse, start at 25% of the best depth"),
    // ---------------------------------------------------------------- S: synergy
    S01(1, 0, "", 1.3f, 0, "共有の金庫", "Shared Vault", "オフラインの間も 仲間の層ブレイクの 5% が貯まる", "While offline, 5% of the others' layer breaks is saved for you"),
    S02(2, 0, "S01", 2.4f, -0.6f, "仮想掘削コア", "Virtual Core", "オフラインで稼げる時間 8時間 → 24時間", "Offline time cap 8h → 24h"),
    S03(2, 0, "S01", 2.4f, 0.6f, "同期ブースト", "Sync Boost", "坑で強化の合計 Lv がいちばん低いとき G ×2", "G ×2 while you have the fewest upgrade levels in the pit"),
    S04(3, 0, "S02", 3.5f, -0.7f, "友情の倍率", "Friendship Multiplier", "坑の人数 N で G ×(1 + 0.15×(N−1))", "G ×(1 + 0.15×(N−1)) with N players in the pit"),
    S05(4, 0, "S03&S04", 4.5f, 0, "パーティ・フィーバー", "Party Fever", "2人以上でフィーバー倍率 +5、4人以上で +15", "Fever +5 with 2+ players, +15 with 4+"),
    S06(5, 3, "S05", 5.6f, 0, "永劫の貯蓄", "Eternal Savings", "オフラインの稼ぎ 50% → 100%、上限 48時間", "Offline income 50% → 100%, cap 48h"),
    // ---------------------------------------------------------------- X: ascension
    X01(1, 0, "", 1.3f, 0, "遺物の共鳴", "Relic Resonance", "遺物 1個の効果 ×0.5 → ×0.6", "Each relic +0.5 → +0.6"),
    X02(2, 0, "X01", 2.4f, -0.6f, "輝きの進化", "Radiant Evolution", "[演出] スイングに光の軌跡、数字が大きくなる", "[Show] Light trails on swings, bigger numbers"),
    X03(3, 0, "X01", 2.4f, 0.6f, "二重キーストーン", "Dual Keystone", "キーストーンを 2つまで取れる（ふだんは 1つ）", "Take up to 2 keystones (normally 1)"),
    X04(4, 0, "X02", 3.5f, -0.7f, "桁の祝福", "Blessing of Digits", "G の単位が上がるたびに 坑の全員 3秒フィーバー", "Every new unit of G: 3s of fever for everyone"),
    X05(3, 0, "X03", 3.5f, 0.7f, "プリセット記憶", "Respec", "スキルツリーを 周回に 1回 無料で振り直せる", "Reset your skill tree once per run for free"),
    X06(6, 3, "X04&X05", 4.7f, 0, "終焉を掘る者", "Endbreaker", "深度 150 から 50 層ごとに 真のコア（5×5）。倒すと RP +1、全員の G ×1.5（3回まで）", "From depth 150, a true core (5×5) every 50 layers: RP +1, everyone's G ×1.5 (3 times)");

    public enum Branch {
        W("世界", "World", 0x55FFAA), L("転生", "Legacy", 0xFFD23F), S("絆", "Synergy", 0x6FA8FF), X("超越", "Ascension", 0xE070FF);

        public final String nameJa, nameEn;
        public final int color;

        Branch(String ja, String en, int color) {
            this.nameJa = ja;
            this.nameEn = en;
            this.color = color;
        }
    }

    public final Branch branch;
    public final int cost, minPrestiges;
    private final String pre;
    public final float f, s;
    public final String nameJa, nameEn, descJa, descEn;

    Relic(int cost, int minPrestiges, String pre, float f, float s, String nameJa, String nameEn, String descJa, String descEn) {
        this.branch = Branch.valueOf(name().substring(0, 1));
        this.cost = cost;
        this.minPrestiges = minPrestiges;
        this.pre = pre;
        this.f = f;
        this.s = s;
        this.nameJa = nameJa;
        this.nameEn = nameEn;
        this.descJa = descJa;
        this.descEn = descEn;
    }

    /** All of these must be taken first. */
    public Relic[] prereqs() {
        if (pre.isEmpty()) return new Relic[0];
        String[] p = pre.split("&");
        Relic[] out = new Relic[p.length];
        for (int i = 0; i < p.length; i++) out[i] = valueOf(p[i]);
        return out;
    }

    public long bit() {
        return 1L << ordinal();
    }

    public boolean in(long bits) {
        return (bits & bit()) != 0;
    }

    public static int spent(long bits) {
        int n = 0;
        for (Relic r : values()) if (r.in(bits)) n += r.cost;
        return n;
    }

    public boolean canTake(long bits, int prestiges) {
        if (in(bits) || prestiges < minPrestiges) return false;
        for (Relic p : prereqs()) if (!p.in(bits)) return false;
        return true;
    }

    public static Relic byId(int ordinal) {
        Relic[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
