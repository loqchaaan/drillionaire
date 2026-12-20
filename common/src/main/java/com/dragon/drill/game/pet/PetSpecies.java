package com.dragon.drill.game.pet;

/**
 * The pets (v0.6 phase A, PETS.md): 10 species. Each has a role (the Wild branch of the pet tree boosts a role), an
 * always-on effect that grows with its level / stage / stars, and a pet skill it uses on its own every few seconds.
 * The look is a vanilla mob (client: PetLooks). Japanese and English text live here.
 * eggs: weight in each egg kind (shallow, deep, void).
 */
public enum PetSpecies {
    HANAHORI(Role.DIG, 30, new int[]{30, 10, 4}, "ハナホリ", "Sniffle",
            new String[]{"ハナホリ（子）", "鉄鼻ハナホリ", "ドリル鼻ハナホリ"}, new String[]{"Little Sniffle", "Iron-Nose Sniffle", "Drill-Nose Sniffle"},
            "足元のブロックを少しずつ掘る", "Digs the blocks around you, bit by bit",
            "近くの石を 1つ 金脈に変える", "Turns a stone nearby into a gold vein"),
    ISHIMUSHI(Role.DIG, 20, new int[]{30, 8, 3}, "イシムシ", "Rockmite",
            new String[]{"イシムシ", "イシムシの群れ", "イシムシの大群"}, new String[]{"Rockmite", "Rockmite Swarm", "Rockmite Horde"},
            "群れで床をかじる（進化で数が増える）", "A swarm nibbles the floor (more of them as it evolves)",
            "一斉にかじって 5x5 を削る", "All bite at once: a 5x5 hole"),
    KINSURA(Role.EARN, 30, new int[]{25, 15, 6}, "キンスラ", "Goldgoo",
            new String[]{"キンスラ（小）", "キンスラ", "大キンスラ"}, new String[]{"Small Goldgoo", "Goldgoo", "Great Goldgoo"},
            "金脈の G +", "Gold veins pay more",
            "飲み込んだ G を吐き出す（稼ぎ 10秒分）", "Spits out what it swallowed (10 s of income)"),
    KANEHIROI(Role.EARN, 40, new int[]{15, 15, 8}, "カネヒロイ", "Coinkeeper",
            new String[]{"カネヒロイ", "銀のカネヒロイ", "金のカネヒロイ"}, new String[]{"Coinkeeper", "Silver Coinkeeper", "Golden Coinkeeper"},
            "獲得 G +", "More G",
            "坑に落ちた G を集めて渡す（稼ぎ 20秒分）", "Gathers the G lying around (20 s of income)"),
    HINOKO(Role.FEVER, 25, new int[]{8, 20, 8}, "ヒノコ", "Emberling",
            new String[]{"ヒノコ", "ヒバナ", "業火のヒノコ"}, new String[]{"Emberling", "Sparkflare", "Infernal Emberling"},
            "フィーバーゲージがたまりやすい", "Fills the fever gauge faster",
            "火の粉を吹いて フィーバーゲージ +8%", "Breathes sparks: fever gauge +8%"),
    GINGITSUNE(Role.JACKPOT, 60, new int[]{6, 18, 12}, "ギンギツネ", "Silverfox",
            new String[]{"ギンギツネ（子）", "ギンギツネ", "月光のギンギツネ"}, new String[]{"Silverfox Kit", "Silverfox", "Moonlit Silverfox"},
            "鉱脈の報酬 +", "Veins pay more",
            "ダイヤを咥えてくる（25% でダイヤ脈 1回分）", "Brings a diamond (25%: one diamond vein's worth)"),
    KIRITSUME(Role.CRIT, 20, new int[]{12, 15, 8}, "キリツメ", "Clawcat",
            new String[]{"キリツメ（子）", "キリツメ", "影のキリツメ"}, new String[]{"Clawkitten", "Clawcat", "Shadow Clawcat"},
            "クリティカル率 +", "Crit chance +",
            "爪を研ぐ: 5秒間 クリティカル率 +30%", "Sharpens its claws: crit +30% for 5 s"),
    HANEUSA(Role.COMBO, 25, new int[]{20, 10, 5}, "ハネウサ", "Hopbun",
            new String[]{"ハネウサ（子）", "ハネウサ", "疾風のハネウサ"}, new String[]{"Hopbun Kit", "Hopbun", "Gale Hopbun"},
            "スイング速度 +", "Swing speed +",
            "跳ね回る: 10秒間 コンボが切れない", "Bounces around: your combo can't break for 10 s"),
    TETSUKUMA(Role.BOSS, 30, new int[]{8, 15, 10}, "テツクマ", "Ironcub",
            new String[]{"テツクマ（子）", "テツクマ", "鋼鉄のテツクマ"}, new String[]{"Ironcub", "Ironbear", "Steel Ironbear"},
            "アンカー・コアへのダメージ +", "More damage to anchors and cores",
            "いちばん近いアンカーかコアを殴る（スイング 30回分）", "Punches the nearest anchor or core (30 swings)"),
    NAKAMAINU(Role.TEAM, 45, new int[]{10, 12, 10}, "ナカマイヌ", "Packpup",
            new String[]{"ナカマイヌ（子）", "ナカマイヌ", "群れの長ナカマイヌ"}, new String[]{"Packpup", "Packdog", "Pack Leader"},
            "坑の全員の 採掘力 +", "Everyone in the pit: power +",
            "遠吠え: 10秒間 坑の全員の採掘力 ×1.5", "Howls: everyone's power ×1.5 for 10 s");

    /** What the pet is good at (the Wild branch of the pet tree boosts each role). */
    public enum Role {
        DIG("掘削", "Digging"), EARN("稼ぎ", "Earning"), FEVER("フィーバー", "Fever"), JACKPOT("ジャックポット", "Jackpot"),
        CRIT("クリティカル", "Crits"), COMBO("コンボ", "Combo"), BOSS("ボス", "Boss"), TEAM("協力", "Co-op");

        public final String nameJa, nameEn;

        Role(String ja, String en) {
            this.nameJa = ja;
            this.nameEn = en;
        }
    }

    public final Role role;
    /** Seconds between pet skills. */
    public final int techSeconds;
    /** Weight in the shallow, deep and void eggs. */
    public final int[] eggs;
    public final String nameJa, nameEn;
    public final String[] stageJa, stageEn;
    public final String effectJa, effectEn, techJa, techEn;

    PetSpecies(Role role, int techSeconds, int[] eggs, String nameJa, String nameEn, String[] stageJa, String[] stageEn,
               String effectJa, String effectEn, String techJa, String techEn) {
        this.role = role;
        this.techSeconds = techSeconds;
        this.eggs = eggs;
        this.nameJa = nameJa;
        this.nameEn = nameEn;
        this.stageJa = stageJa;
        this.stageEn = stageEn;
        this.effectJa = effectJa;
        this.effectEn = effectEn;
        this.techJa = techJa;
        this.techEn = techEn;
    }

    public static PetSpecies byId(int ordinal) {
        PetSpecies[] all = values();
        return ordinal >= 0 && ordinal < all.length ? all[ordinal] : null;
    }
}
