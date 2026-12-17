package com.dragon.drill.game;

/** Small goals of a run: each gives +1 SP once per run (DESIGN.md §12). */
public enum Achievement {
    BIG_SWING("1 スイングで 50 ブロック", "50 blocks in one swing"),
    COMBO_150("コンボ 150", "Combo 150"),
    FEVER_DIAMOND("フィーバー中にダイヤ脈", "A diamond vein in fever"),
    SYNC("シンクロ崩落", "Sync collapse"),
    MVP_5("層 MVP 5 回", "Layer MVP 5 times"),
    ANCHORS_3("アンカー 3 本", "3 anchors"),
    VOID("虚空結晶", "A void crystal"),
    CRITS_200("クリティカル 200 回", "200 crits"),
    UNIT_T("所持 G が T に", "Reach T of G"),
    GOLD_50("金脈 50 個", "50 gold veins"),
    CORE("コア撃破に参加", "Help break a core"),
    WEAK_20("弱点を 20 回", "20 weak points");

    public final String nameJa, nameEn;

    Achievement(String ja, String en) {
        this.nameJa = ja;
        this.nameEn = en;
    }

    public int bit() {
        return 1 << ordinal();
    }
}
