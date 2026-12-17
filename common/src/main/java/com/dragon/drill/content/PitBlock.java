package com.dragon.drill.content;

import net.minecraft.world.level.block.Block;

/**
 * A block of the pit. Unbreakable the normal way; AbyssGame keeps the real state in its layers and breaks these.
 * Pillars are the decoration above anchors and cores: hitting one hits the cell below it.
 */
public class PitBlock extends Block {
    public enum Ore { NONE, GOLD, DIAMOND, VOID, ANCHOR, CORE, METEOR }

    public final Ore ore;
    public final boolean pillar;

    public PitBlock(Properties props, Ore ore, boolean pillar) {
        super(props);
        this.ore = ore;
        this.pillar = pillar;
    }
}
