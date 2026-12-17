package com.dragon.drill.game.skill;

/**
 * The mining skill tree: 7 branches x 12 nodes, paid with SP, reset by the collapse (DESIGN.md §12).
 * Every branch has the same shape:
 * <pre>
 *   01 -> 02, 03;  02 -> 04, 05;  03 -> 06, 07;  08 (04|05), 09 (05|06, showcase), 10 (06|07);
 *   11 keystone (08|10, from the 2nd run);  12 ultimate (09, from the 2nd run)
 * </pre>
 * Japanese and English text live here (the client picks by its language).
 */
public enum Skill {
    // ---------------------------------------------------------------- M: mining / combo
    M01(Branch.M, "鋭利な刃先", "Sharp Edge", "採掘力 +25%", "Power +25%"),
    M02(Branch.M, "軽い手首", "Light Wrist", "スイング速度 +10%", "Swing speed +10%"),
    M03(Branch.M, "持続する集中", "Focus", "コンボ受付 0.75秒 → 1.0秒", "Combo window 0.75s → 1.0s"),
    M04(Branch.M, "硬岩粉砕", "Rockbreaker", "硬殻区画・アンカー・コアへのダメージ +40%", "+40% damage to hard sectors, anchors and cores"),
    M05(Branch.M, "クリティカル研ぎ", "Honed Crits", "クリティカル率 +4%、倍率 ×5 → ×6", "Crit chance +4%, crit ×5 → ×6"),
    M06(Branch.M, "リズムマスター", "Rhythm Master", "5コンボごとに採掘力 +2%（最大 +100%）", "+2% power per 5 combo (max +100%)"),
    M07(Branch.M, "不屈の拍動", "Unbroken Beat", "コンボが切れても半分残る", "A broken combo keeps half"),
    M08(Branch.M, "スーパークリティカル", "Super Crit", "超クリティカル（×25）0.5% → 1.5%", "Super crit (×25) 0.5% → 1.5%"),
    M09(Branch.M, "音階ブレイカー", "Scale Breaker", "[演出] 50コンボごとに大きな音と斬撃。コンボ上限 +50", "[Show] Big hit every 50 combo. Combo cap +50"),
    M10(Branch.M, "勢いの継承", "Momentum", "層ブレイク後 3秒間 クリティカル率 +20%", "Crit +20% for 3s after a layer break"),
    M11(Branch.M, "狂戦士の律動", "Berserker Rhythm", "[KS] コンボ倍率 1ヒット +2% → +6%、上限 ×2。代わりに受付 0.40秒", "[KS] Combo +6%/hit, cap ×2. Window only 0.40s"),
    M12(Branch.M, "音速連閃", "Sonic Flurry", "[奥義] 100コンボ以上で 10% の確率で 3連撃", "[Ult] At 100+ combo, 10% chance of a triple hit"),
    // ---------------------------------------------------------------- E: economy / layer break
    E01(Branch.E, "鑑定の目", "Appraiser", "獲得 G +25%", "G +25%"),
    E02(Branch.E, "まとめ売り", "Bulk Sale", "層ブレイクのボーナス ×1.25 → ×1.5", "Layer break bonus ×1.25 → ×1.5"),
    E03(Branch.E, "値切り上手", "Haggler", "G で買う強化が 8% 安くなる", "G upgrades cost 8% less"),
    E04(Branch.E, "崩落の余韻", "Afterglow", "層ブレイク後 5秒間 G ×1.5", "G ×1.5 for 5s after a layer break"),
    E05(Branch.E, "深層プレミアム", "Deep Premium", "深度 10 ごとに G +8%", "G +8% per 10 depth"),
    E06(Branch.E, "ボス賞金首", "Bounty Hunter", "コアの報酬 ×2.5、撃破で SP +1 追加", "Core reward ×2.5, +1 SP per core"),
    E07(Branch.E, "節目倍増", "Bigger Milestones", "ツルハシ強化・価値倍率の 25Lv ごとの倍率 ×2 → ×2.4", "Power/Value milestones ×2 → ×2.4"),
    E08(Branch.E, "豊穣の嗅覚", "Rich Nose", "豊穣区画の価値 ×3 → ×4.5", "Rich sectors ×3 → ×4.5"),
    E09(Branch.E, "黄金の雨", "Golden Rain", "[演出] 層ブレイクで金の雨。層ブレイクの G ×1.6", "[Show] Golden rain on layer breaks. Layer break G ×1.6"),
    E10(Branch.E, "インフレ加速装置", "Inflation Engine", "G の単位が上がるたびに 10秒間 G ×2", "G ×2 for 10s on every new unit"),
    E11(Branch.E, "一括清算の契", "Settlement Pact", "[KS] 普通のブロックの G -80%。代わりに層ブレイク ×12、コア ×5", "[KS] Normal blocks -80% G; layer breaks ×12, cores ×5"),
    E12(Branch.E, "黄金の螺旋", "Golden Spiral", "[奥義] G 強化の合計 100 Lv ごとに G ×1.15", "[Ult] G ×1.15 per 100 total upgrade levels"),
    // ---------------------------------------------------------------- F: fever
    F01(Branch.F, "着火材", "Tinder", "自分のフィーバー寄与 +20%", "Your fever gain +20%"),
    F02(Branch.F, "余熱保持", "Banked Heat", "フィーバー 10秒 → 12秒（坑の全員）", "Fever lasts 12s (everyone)"),
    F03(Branch.F, "熱狂の倍率", "Frenzy", "自分のフィーバー倍率 +3", "Your fever multiplier +3"),
    F04(Branch.F, "連撃チャージ", "Crit Charge", "クリティカルでフィーバー寄与 ×2", "Crits give double fever"),
    F05(Branch.F, "延長ストライク", "Encore Strike", "フィーバー中にアンカー・コアを壊すと +1.5秒（最大 +6秒）", "Breaking anchors/cores in fever: +1.5s (max +6s)"),
    F06(Branch.F, "狂乱の速度", "Frenzied Pace", "フィーバー中 スイング速度 +25%", "Swing speed +25% in fever"),
    F07(Branch.F, "熱波共有", "Heatwave", "ゲージ 80% 以上で坑の全員の G +25%", "Gauge 80%+: everyone's G +25%"),
    F08(Branch.F, "虹色オーバードライブ", "Rainbow Overdrive", "[演出] フィーバー中の音が変わる。自分のフィーバー倍率 +5", "[Show] Fever music changes. Your fever multiplier +5"),
    F09(Branch.F, "アンコール", "Encore", "フィーバー終了時 15% でゲージ 40% から再スタート", "15% chance the gauge restarts at 40% after fever"),
    F10(Branch.F, "熱暴走の予兆", "Pre-Ignition", "ゲージ 90% 以上で 採掘力と G ×3", "Gauge 90%+: power and G ×3"),
    F11(Branch.F, "過負荷の太陽", "Overloaded Sun", "[KS] 自分のフィーバー倍率 ×25、全員 +5秒。終了後 15秒 寄与 -75%", "[KS] Your fever ×25, +5s for all. Then -75% gauge gain for 15s"),
    F12(Branch.F, "永劫の虹", "Endless Rainbow", "[奥義] フィーバー中 毎秒 稼ぎ 1秒分を追加、クリ率 +20%", "[Ult] In fever: +1s of income every second, crit +20%"),
    // ---------------------------------------------------------------- J: jackpots
    J01(Branch.J, "鉱脈センサー", "Vein Sensor", "金脈の出現 +30%", "Gold veins +30%"),
    J02(Branch.J, "輝く切っ先", "Shining Tip", "ダイヤ脈 1/40層 → 1/30層", "Diamond veins 1/40 → 1/30 layers"),
    J03(Branch.J, "大当たり配当", "Big Payout", "金脈 ×30 → ×45", "Gold ×30 → ×45"),
    J04(Branch.J, "連鎖鉱脈", "Vein Chain", "金脈を割ると 15% で隣が金脈に変わる", "Breaking gold: 15% chance a neighbour turns to gold"),
    J05(Branch.J, "虚空の呼び声", "Call of the Void", "虚空結晶 1/20000層 → 1/12000層", "Void crystals 1/20000 → 1/12000 layers"),
    J06(Branch.J, "ダイヤ拡張", "Diamond Boost", "ダイヤ脈 稼ぎ30秒分 → 45秒分", "Diamond: 30s → 45s of income"),
    J07(Branch.J, "幸運のクリティカル", "Lucky Crit", "超クリティカルで壊したブロックが 1% で金脈扱い", "Super crits: 1% of blocks count as gold"),
    J08(Branch.J, "フィーバードロップ", "Fever Drop", "ダイヤ脈でゲージ +25%、虚空結晶で満タン", "Diamond: gauge +25%. Void: gauge full"),
    J09(Branch.J, "リプレイ", "Replay", "鉱脈を割ると 5% でもう 1回 当たる", "Veins: 5% chance to pay twice"),
    J10(Branch.J, "プリズム・スキャン", "Prism Scan", "[演出] ダイヤ脈・虚空結晶の場所に光の柱。鉱脈の報酬 ×1.35", "[Show] Light pillars over diamonds/voids. Vein rewards ×1.35"),
    J11(Branch.J, "虚空の賭博師", "Void Gambler", "[KS] 普通のブロックと金脈 ×0.2。代わりにダイヤ脈 ×3、虚空結晶 ×5", "[KS] Normal/gold ×0.2; diamond ×3, void ×5"),
    J12(Branch.J, "神の手", "Hand of God", "[奥義] 虚空結晶 30分 → 60分。その後 30秒 クリ・連鎖の確率 ×2", "[Ult] Void 30 → 60 min; then crit/chain ×2 for 30s"),
    // ---------------------------------------------------------------- A: automation / drill
    A01(Branch.A, "出力強化", "Output Boost", "ドリル DPS +40%", "Drill DPS +40%"),
    A02(Branch.A, "ツインヘッド", "Twin Head", "ドリルが 2 ブロック同時に削る", "Drill hits 2 blocks"),
    A03(Branch.A, "節約設計", "Lean Design", "自動ドリルの強化が 12% 安くなる", "Drill upgrades cost 12% less"),
    A04(Branch.A, "鉱脈優先AI", "Vein Seeker", "ドリルが鉱脈・アンカー・コアを優先して狙う", "Drill targets veins, anchors and cores first"),
    A05(Branch.A, "連鎖ドリル", "Chain Drill", "ドリルの破壊でも連鎖（確率 50%）", "Drill breaks chain too (50% chance)"),
    A06(Branch.A, "利益還元機構", "Profit Loop", "ドリルで稼ぐ G +30%", "Drill G +30%"),
    A07(Branch.A, "オーバーチャージ", "Overcharge", "自分で叩いている間 ドリル +40%", "Drill +40% while you swing"),
    A08(Branch.A, "アンカー穿孔", "Anchor Bore", "ドリルのアンカー・コアへのダメージ ×2.5", "Drill ×2.5 on anchors and cores"),
    A09(Branch.A, "軌道レーザー衛星", "Orbital Laser", "[演出] ドリルが空からのビームになる。ターゲット +2", "[Show] The drill becomes a beam from the sky. +2 targets"),
    A10(Branch.A, "ドリル熱回収", "Heat Recovery", "ドリル 10ヒットごとにフィーバー +1スイング分", "Every 10 drill hits count as a swing for the fever"),
    A11(Branch.A, "完全機械化", "Full Automation", "[KS] 自分で叩くダメージ -90%。代わりにドリル ×6、ドリルもクリティカル", "[KS] Your swings -90%; drill ×6 and it can crit"),
    A12(Branch.A, "群星プラント", "Star Plant", "[奥義] 坑にいるほかのプレイヤー 1人ごとに ドリル ×1.3", "[Ult] Drill ×1.3 per other player in the pit"),
    // ---------------------------------------------------------------- D: range / destruction / movement
    D01(Branch.D, "震動波", "Tremor", "連鎖率 +5%", "Chain +5%"),
    D02(Branch.D, "軽快なステップ", "Light Step", "坑の中で 移動速度 +20%", "Move speed +20% in the pit"),
    D03(Branch.D, "クラック増幅", "Crack Amp", "範囲攻撃の まわりのブロックへのダメージ +25%", "Range hits +25% on the outer blocks"),
    D04(Branch.D, "アンカーキラー", "Anchor Killer", "アンカーへのダメージ +60%", "+60% damage to anchors"),
    D05(Branch.D, "着地衝撃", "Landing Shock", "層ブレイクで落ちた先で 半径3 を即破壊", "After a layer break, blast radius 3 where you land"),
    D06(Branch.D, "深層連鎖", "Deep Chain", "連鎖の最大段数 3 → 5", "Chain depth 3 → 5"),
    D07(Branch.D, "共鳴ブレイカー", "Resonance Breaker", "共鳴区画の効果 ×1.8", "Resonance effect ×1.8"),
    D08(Branch.D, "広域の極意", "Wide Art", "採掘範囲の解放が 深度 10 早くなる", "Range tiers unlock 10 depth earlier"),
    D09(Branch.D, "断層ショックウェーブ", "Fault Shockwave", "[演出] 範囲攻撃に衝撃波リング。範囲で壊した G +15%", "[Show] Shockwave rings. Range breaks G +15%"),
    D10(Branch.D, "虚空走法", "Void Run", "虚空帯のコンボ受付の短縮を無効、さらにクリ率 +10%", "No combo penalty in void zones, crit +10% there"),
    D11(Branch.D, "震源の一撃", "Epicenter", "[KS] スイング速度 ×0.3。代わりに威力 ×5、範囲 +1段、連鎖 100%", "[KS] Swing speed ×0.3; hits ×5, range +1, chain 100%"),
    D12(Branch.D, "星割り", "Star Splitter", "[奥義] 層ブレイクに必要な割合 -15%。アンカーを折ると層全体に衝撃波", "[Ult] Layers fall 15% earlier; anchors send a shockwave"),
    // ---------------------------------------------------------------- C: co-op
    C01(Branch.C, "友情のツルハシ", "Friendship Pick", "坑のほかのプレイヤー 1人ごとに 採掘力 +10%（最大 +80%）", "Power +10% per other player (max +80%)"),
    C02(Branch.C, "気前の良さ", "Generous", "自分のジャックポットのおすそ分け 10% → 16%", "Your jackpot share 10% → 16%"),
    C03(Branch.C, "応援の拍手", "Applause", "もらうおすそ分け ×1.25", "Shares you receive ×1.25"),
    C04(Branch.C, "同時撃破の絆", "Sync Bond", "シンクロ崩落の猶予 5秒 → 9秒、報酬 +50%（全員）", "Sync collapse window 5s → 9s, reward +50% (everyone)"),
    C05(Branch.C, "フィーバーの灯火", "Fever Torch", "自分のフィーバー寄与 +35%", "Your fever gain +35%"),
    C06(Branch.C, "守護の灯台", "Lighthouse", "坑のほかの全員の スイング速度 +5%、クリ率 +2%", "Everyone else: swing speed +5%, crit +2%"),
    C07(Branch.C, "ピン・ナビゲート", "Ping", "自分が鉱脈を割ると 坑の全員 5秒 G ×1.3", "Your veins give everyone G ×1.3 for 5s"),
    C08(Branch.C, "デュオ増幅", "Duo Amp", "2秒以内にほかの人が同じ区画を叩いていたら ダメージ ×1.4", "×1.4 damage if someone hit your sector in the last 2s"),
    C09(Branch.C, "共鳴テザー", "Resonant Tether", "[演出] 仲間と光の糸でつながる。坑の全員の G +10%", "[Show] Light tethers. Everyone's G +10%"),
    C10(Branch.C, "後発ケア", "Catch-up Care", "自分より強化の合計 Lv が低い人の G +25%", "Players with fewer upgrade levels than you: G +25%"),
    C11(Branch.C, "聖女の献身", "Saint's Devotion", "[KS] 自分の採掘力と G -60%。代わりにほかの全員の採掘力 ×1.6、おすそ分け 25%、寄与 ×3", "[KS] You -60%; everyone else's power ×1.6, your share 25%, fever gain ×3"),
    C12(Branch.C, "響鳴する深淵", "Resounding Abyss", "[奥義] フィーバー中に誰かが虚空結晶かコアを割ると 全員 +5秒・倍率 +5（3回まで）", "[Ult] In fever, voids/cores give +5s and +5 multiplier (3 times)");

    public enum Branch {
        M("採掘", "Mining", 0xFF6B6B), E("経済", "Economy", 0xFFD23F), F("フィーバー", "Fever", 0xFF8C1A),
        J("ジャックポット", "Jackpot", 0x55FFFF), A("自動化", "Automation", 0x9AE66E), D("範囲・破壊", "Destruction", 0xC08CFF),
        C("協力", "Co-op", 0x6FA8FF);

        public final String nameJa, nameEn;
        public final int color;

        Branch(String ja, String en, int color) {
            this.nameJa = ja;
            this.nameEn = en;
            this.color = color;
        }
    }

    private static final int[] COST = {1, 1, 1, 2, 2, 2, 2, 3, 4, 3, 5, 6};

    public final Branch branch;
    /** 1..12 within the branch. */
    public final int n;
    public final String nameJa, nameEn, descJa, descEn;

    Skill(Branch branch, String nameJa, String nameEn, String descJa, String descEn) {
        this.branch = branch;
        this.n = Integer.parseInt(name().substring(1));
        this.nameJa = nameJa;
        this.nameEn = nameEn;
        this.descJa = descJa;
        this.descEn = descEn;
    }

    public int cost() {
        return COST[n - 1];
    }

    public boolean keystone() {
        return n == 11;
    }

    public boolean ultimate() {
        return n == 12;
    }

    public boolean showcase() {
        return n == 9;
    }

    /** Collapses needed before it can be taken (keystones and ultimates: from the 2nd run). */
    public int minPrestiges() {
        return n >= 11 ? 1 : 0;
    }

    private Skill sibling(int k) {
        return valueOf(branch.name() + (k < 10 ? "0" : "") + k);
    }

    /** Any one of these must be taken first (empty: only the root). */
    public Skill[] prereqs() {
        return switch (n) {
            case 1 -> new Skill[0];
            case 2, 3 -> new Skill[]{sibling(1)};
            case 4, 5 -> new Skill[]{sibling(2)};
            case 6, 7 -> new Skill[]{sibling(3)};
            case 8 -> new Skill[]{sibling(4), sibling(5)};
            case 9 -> new Skill[]{sibling(5), sibling(6)};
            case 10 -> new Skill[]{sibling(6), sibling(7)};
            case 11 -> new Skill[]{sibling(8), sibling(10)};
            default -> new Skill[]{sibling(9)};
        };
    }

    public static Skill byId(int ordinal) {
        Skill[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
