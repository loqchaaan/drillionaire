package com.dragon.drill.content;

import com.dragon.drill.game.Layer;
import com.dragon.drill.platform.Platform;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;

import java.util.function.Supplier;

/** Blocks and items. The pit blocks can't be mined the normal way: AbyssGame breaks them (swing packets). */
public final class DrillContent {
    /** Floor blocks by depth band (every 50 layers). */
    @SuppressWarnings("unchecked")
    public static final Supplier<PitBlock>[] BAND = new Supplier[5];
    /** Floor blocks of the special sectors (index = sector type; 0 = normal, uses the band). */
    @SuppressWarnings("unchecked")
    public static final Supplier<PitBlock>[] SECTOR = new Supplier[6];
    public static Supplier<PitBlock> GOLD_VEIN, DIAMOND_VEIN, VOID_CRYSTAL, ANCHOR, ANCHOR_PILLAR, CORE, CORE_PILLAR, METEOR_CORE;
    public static Supplier<Block> PIT_WALL;
    public static Supplier<Item> ABYSS_PICK;
    /** The tools (index = Tool ordinal). */
    @SuppressWarnings("unchecked")
    public static final Supplier<Item>[] TOOLS = new Supplier[com.dragon.drill.game.Tool.values().length];

    private DrillContent() {}

    private static BlockBehaviour.Properties pit(MapColor color, SoundType sound) {
        return BlockBehaviour.Properties.of().mapColor(color).sound(sound).strength(-1.0F, 3600000.0F).noLootTable()
                .pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, p, e) -> false);
    }

    private static Supplier<PitBlock> pitBlock(String name, MapColor color, SoundType sound, PitBlock.Ore ore, boolean pillar, int light) {
        return Platform.register(Registries.BLOCK, name, () -> new PitBlock(pit(color, sound).lightLevel(s -> light), ore, pillar));
    }

    public static void init() {
        String[] names = {"pit_stone", "pit_deepslate", "pit_blackstone", "pit_end_stone", "pit_obsidian"};
        MapColor[] colors = {MapColor.STONE, MapColor.DEEPSLATE, MapColor.COLOR_BLACK, MapColor.SAND, MapColor.COLOR_BLACK};
        SoundType[] sounds = {SoundType.STONE, SoundType.DEEPSLATE, SoundType.STONE, SoundType.STONE, SoundType.STONE};
        for (int i = 0; i < names.length; i++) BAND[i] = pitBlock(names[i], colors[i], sounds[i], PitBlock.Ore.NONE, false, 0);
        SECTOR[1] = pitBlock("pit_rich", MapColor.GOLD, SoundType.GILDED_BLACKSTONE, PitBlock.Ore.NONE, false, 3);
        SECTOR[2] = pitBlock("pit_hard", MapColor.COLOR_BROWN, SoundType.ANCIENT_DEBRIS, PitBlock.Ore.NONE, false, 0);
        SECTOR[3] = pitBlock("pit_resonant", MapColor.DIAMOND, SoundType.AMETHYST, PitBlock.Ore.NONE, false, 4);
        SECTOR[4] = pitBlock("pit_unstable", MapColor.TERRACOTTA_WHITE, SoundType.CALCITE, PitBlock.Ore.NONE, false, 0);
        SECTOR[5] = pitBlock("pit_voidzone", MapColor.COLOR_PURPLE, SoundType.AMETHYST, PitBlock.Ore.NONE, false, 5);
        GOLD_VEIN = pitBlock("gold_vein", MapColor.GOLD, SoundType.METAL, PitBlock.Ore.GOLD, false, 0);
        DIAMOND_VEIN = pitBlock("diamond_vein", MapColor.DIAMOND, SoundType.AMETHYST, PitBlock.Ore.DIAMOND, false, 7);
        VOID_CRYSTAL = pitBlock("void_crystal", MapColor.COLOR_PURPLE, SoundType.AMETHYST, PitBlock.Ore.VOID, false, 15);
        ANCHOR = pitBlock("crust_anchor", MapColor.COLOR_CYAN, SoundType.DEEPSLATE, PitBlock.Ore.ANCHOR, false, 10);
        ANCHOR_PILLAR = pitBlock("crust_anchor_pillar", MapColor.COLOR_CYAN, SoundType.DEEPSLATE, PitBlock.Ore.ANCHOR, true, 10);
        CORE = pitBlock("abyss_core", MapColor.COLOR_LIGHT_BLUE, SoundType.GLASS, PitBlock.Ore.CORE, false, 15);
        CORE_PILLAR = pitBlock("abyss_core_pillar", MapColor.COLOR_LIGHT_BLUE, SoundType.GLASS, PitBlock.Ore.CORE, true, 15);
        METEOR_CORE = pitBlock("meteor_core", MapColor.FIRE, SoundType.STONE, PitBlock.Ore.METEOR, false, 15);
        PIT_WALL = Platform.register(Registries.BLOCK, "pit_wall", () -> new Block(pit(MapColor.COLOR_BLACK, SoundType.STONE)));
        ABYSS_PICK = Platform.register(Registries.ITEM, "abyss_pick", () -> new AbyssPickItem(new Item.Properties().stacksTo(1)));
        Platform.addToCreativeTab(CreativeModeTabs.TOOLS_AND_UTILITIES, ABYSS_PICK);
        for (com.dragon.drill.game.Tool t : com.dragon.drill.game.Tool.values()) {
            TOOLS[t.ordinal()] = Platform.register(Registries.ITEM, "abyss_" + t.id, () -> new AbyssToolItem(t, new Item.Properties().stacksTo(1)));
            Platform.addToCreativeTab(CreativeModeTabs.TOOLS_AND_UTILITIES, TOOLS[t.ordinal()]);
        }
    }

    /** The real block for a cell. */
    public static BlockState blockFor(long layer, byte cell, int sector) {
        return switch (cell) {
            case Layer.AIR -> Blocks.AIR.defaultBlockState();
            case Layer.GOLD -> GOLD_VEIN.get().defaultBlockState();
            case Layer.DIAMOND -> DIAMOND_VEIN.get().defaultBlockState();
            case Layer.VOID -> VOID_CRYSTAL.get().defaultBlockState();
            case Layer.ANCHOR -> ANCHOR.get().defaultBlockState();
            case Layer.CORE -> CORE.get().defaultBlockState();
            case Layer.METEOR -> METEOR_CORE.get().defaultBlockState();
            default -> sector > 0 && sector < SECTOR.length ? SECTOR[sector].get().defaultBlockState()
                    : BAND[(int) Math.min(BAND.length - 1, layer / 50)].get().defaultBlockState();
        };
    }
}
