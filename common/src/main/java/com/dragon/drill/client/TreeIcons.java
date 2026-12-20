package com.dragon.drill.client;

import com.dragon.drill.content.DrillContent;
import com.dragon.drill.game.skill.Relic;
import com.dragon.drill.game.skill.Skill;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.EnumMap;
import java.util.Map;

/** The icon of every skill / relic node (vanilla items, so no extra art). Client only. */
final class TreeIcons {
    private static final Map<Skill, ItemStack> SKILL = new EnumMap<>(Skill.class);
    private static final Map<Relic, ItemStack> RELIC = new EnumMap<>(Relic.class);

    private TreeIcons() {}

    private static void s(Skill k, Item i) {
        SKILL.put(k, new ItemStack(i));
    }

    private static void r(Relic k, Item i) {
        RELIC.put(k, new ItemStack(i));
    }

    static {
        // T: tools (v0.5)
        s(Skill.T01, Items.SMITHING_TABLE); s(Skill.T02, Items.LEATHER); s(Skill.T03, Items.GOLDEN_SHOVEL); s(Skill.T04, Items.IRON_SHOVEL);
        s(Skill.T05, Items.IRON_AXE); s(Skill.T06, Items.REDSTONE_BLOCK); s(Skill.T07, Items.IRON_BLOCK); s(Skill.T08, Items.BOW);
        s(Skill.T09, Items.NAUTILUS_SHELL); s(Skill.T10, Items.FISHING_ROD); s(Skill.T11, Items.END_ROD); s(Skill.T12, Items.DRAGON_EGG);
        s(Skill.T13, Items.QUARTZ); s(Skill.T14, Items.SHEARS); s(Skill.T15, Items.RAW_COPPER); s(Skill.T16, Items.JACK_O_LANTERN);
        s(Skill.T17, Items.SOUL_LANTERN); s(Skill.T18, Items.NAME_TAG);
        s(Skill.T19, Items.SPECTRAL_ARROW); s(Skill.T20, Items.MUSIC_DISC_BLOCKS); s(Skill.T21, Items.CHIPPED_ANVIL);
        // v0.5 ranked nodes (13-18) and bridges (19-21)
        s(Skill.M13, Items.IRON_INGOT); s(Skill.M14, Items.ARROW); s(Skill.M15, Items.STRING); s(Skill.M16, Items.IRON_SWORD);
        s(Skill.M17, Items.DIAMOND_SWORD); s(Skill.M18, Items.PHANTOM_MEMBRANE);
        s(Skill.M19, Items.GOLDEN_SWORD); s(Skill.M20, Items.MUSIC_DISC_CAT); s(Skill.M21, Items.GOLDEN_PICKAXE);
        s(Skill.E13, Items.PAPER); s(Skill.E14, Items.EMERALD_ORE); s(Skill.E15, Items.BARREL); s(Skill.E16, Items.SKELETON_SKULL);
        s(Skill.E17, Items.RED_BED); s(Skill.E18, Items.LAPIS_LAZULI);
        s(Skill.E19, Items.PUMPKIN_PIE); s(Skill.E20, Items.HONEY_BOTTLE); s(Skill.E21, Items.FIREWORK_STAR);
        s(Skill.F13, Items.STICK); s(Skill.F14, Items.SOUL_CAMPFIRE); s(Skill.F15, Items.MAGMA_BLOCK); s(Skill.F16, Items.ORANGE_DYE);
        s(Skill.F17, Items.CHARCOAL); s(Skill.F18, Items.SPIDER_EYE);
        s(Skill.F19, Items.GLOW_INK_SAC); s(Skill.F20, Items.SUNFLOWER); s(Skill.F21, Items.FIRE_CORAL);
        s(Skill.J13, Items.BRUSH); s(Skill.J14, Items.RAW_GOLD_BLOCK); s(Skill.J15, Items.PRISMARINE_CRYSTALS); s(Skill.J16, Items.GLOW_BERRIES);
        s(Skill.J17, Items.BUNDLE); s(Skill.J18, Items.MAP);
        s(Skill.J19, Items.TRIPWIRE_HOOK); s(Skill.J20, Items.GLOWSTONE); s(Skill.J21, Items.GOLDEN_HOE);
        s(Skill.A13, Items.BLAST_FURNACE); s(Skill.A14, Items.CRAFTING_TABLE); s(Skill.A15, Items.MINECART); s(Skill.A16, Items.IRON_BARS);
        s(Skill.A17, Items.REDSTONE_LAMP); s(Skill.A18, Items.DROPPER);
        s(Skill.A19, Items.DISPENSER); s(Skill.A20, Items.RAIL); s(Skill.A21, Items.HOPPER_MINECART);
        s(Skill.D13, Items.CRACKED_STONE_BRICKS); s(Skill.D14, Items.SNOWBALL); s(Skill.D15, Items.POINTED_DRIPSTONE);
        s(Skill.D16, Items.CHAINMAIL_BOOTS); s(Skill.D17, Items.GRAVEL); s(Skill.D18, Items.CREEPER_HEAD);
        s(Skill.D19, Items.COPPER_INGOT); s(Skill.D20, Items.CROSSBOW); s(Skill.D21, Items.SCULK_SENSOR);
        s(Skill.C13, Items.WHITE_BANNER); s(Skill.C14, Items.FLOWER_POT); s(Skill.C15, Items.ORANGE_BANNER); s(Skill.C16, Items.SWEET_BERRIES);
        s(Skill.C17, Items.SLIME_BALL); s(Skill.C18, Items.SOUL_TORCH);
        s(Skill.C19, Items.TARGET); s(Skill.C20, Items.COOKIE); s(Skill.C21, Items.AMETHYST_BLOCK);
        // M: mining / combo
        s(Skill.M01, Items.DIAMOND_PICKAXE); s(Skill.M02, Items.FEATHER); s(Skill.M03, Items.CLOCK); s(Skill.M04, Items.ANVIL);
        s(Skill.M05, Items.GRINDSTONE); s(Skill.M06, Items.NOTE_BLOCK); s(Skill.M07, Items.GOLDEN_APPLE); s(Skill.M08, Items.NETHERITE_SWORD);
        s(Skill.M09, Items.JUKEBOX); s(Skill.M10, Items.RABBIT_FOOT); s(Skill.M11, Items.NETHERITE_AXE); s(Skill.M12, Items.TRIDENT);
        // E: economy
        s(Skill.E01, Items.GOLD_NUGGET); s(Skill.E02, Items.CHEST); s(Skill.E03, Items.EMERALD); s(Skill.E04, Items.GLOWSTONE_DUST);
        s(Skill.E05, Items.DEEPSLATE_GOLD_ORE); s(Skill.E06, Items.WITHER_SKELETON_SKULL); s(Skill.E07, Items.EXPERIENCE_BOTTLE);
        s(Skill.E08, Items.GOLDEN_CARROT); s(Skill.E09, Items.GOLD_BLOCK); s(Skill.E10, Items.GOLD_INGOT); s(Skill.E11, Items.WRITABLE_BOOK);
        s(Skill.E12, Items.ENCHANTED_GOLDEN_APPLE);
        // F: fever
        s(Skill.F01, Items.FLINT_AND_STEEL); s(Skill.F02, Items.CAMPFIRE); s(Skill.F03, Items.BLAZE_POWDER); s(Skill.F04, Items.FIRE_CHARGE);
        s(Skill.F05, Items.LAVA_BUCKET); s(Skill.F06, Items.SUGAR); s(Skill.F07, Items.MAGMA_CREAM); s(Skill.F08, Items.FIREWORK_ROCKET);
        s(Skill.F09, Items.BELL); s(Skill.F10, Items.TNT); s(Skill.F11, Items.SHROOMLIGHT); s(Skill.F12, Items.NETHER_STAR);
        // J: jackpots
        s(Skill.J01, Items.COMPASS); s(Skill.J02, Items.DIAMOND); s(Skill.J03, Items.RAW_GOLD); s(Skill.J04, Items.GOLD_ORE);
        s(Skill.J05, Items.ENDER_EYE); s(Skill.J06, Items.DIAMOND_BLOCK); s(Skill.J07, Items.HEART_OF_THE_SEA); s(Skill.J08, Items.BLAZE_ROD);
        s(Skill.J09, Items.REPEATER); s(Skill.J10, Items.AMETHYST_SHARD); s(Skill.J11, Items.ENDER_PEARL); s(Skill.J12, Items.END_CRYSTAL);
        // A: automation
        s(Skill.A01, Items.PISTON); s(Skill.A02, Items.STICKY_PISTON); s(Skill.A03, Items.REDSTONE); s(Skill.A04, Items.OBSERVER);
        s(Skill.A05, Items.CHAIN); s(Skill.A06, Items.HOPPER); s(Skill.A07, Items.REDSTONE_TORCH); s(Skill.A08, Items.IRON_PICKAXE);
        s(Skill.A09, Items.BEACON); s(Skill.A10, Items.FURNACE); s(Skill.A11, Items.COMPARATOR); s(Skill.A12, Items.CONDUIT);
        // D: destruction
        s(Skill.D01, Items.GUNPOWDER); s(Skill.D02, Items.LEATHER_BOOTS); s(Skill.D03, Items.FLINT); s(Skill.D04, Items.NETHERITE_PICKAXE);
        s(Skill.D05, Items.SLIME_BLOCK); s(Skill.D06, Items.LIGHTNING_ROD); s(Skill.D07, Items.PRISMARINE_SHARD); s(Skill.D08, Items.SPYGLASS);
        s(Skill.D09, Items.TNT_MINECART); s(Skill.D10, Items.CHORUS_FRUIT); s(Skill.D11, Items.RESPAWN_ANCHOR); s(Skill.D12, Items.DRAGON_HEAD);
        // C: co-op
        s(Skill.C01, Items.CAKE); s(Skill.C02, Items.EMERALD_BLOCK); s(Skill.C03, Items.GOAT_HORN); s(Skill.C04, Items.LEAD);
        s(Skill.C05, Items.TORCH); s(Skill.C06, Items.LANTERN); s(Skill.C07, Items.RECOVERY_COMPASS); s(Skill.C08, Items.SHIELD);
        s(Skill.C09, Items.AMETHYST_CLUSTER); s(Skill.C10, Items.TOTEM_OF_UNDYING); s(Skill.C11, Items.GOLDEN_HELMET); s(Skill.C12, Items.ECHO_SHARD);
        // relics
        r(Relic.W01, Items.MAP); r(Relic.W02, Items.SCULK); r(Relic.W03, Items.FLOWERING_AZALEA); r(Relic.W04, Items.LODESTONE);
        r(Relic.W05, Items.END_PORTAL_FRAME); r(Relic.W06, Items.ANCIENT_DEBRIS);
        r(Relic.L01, Items.BOOK); r(Relic.L02, Items.PHANTOM_MEMBRANE); r(Relic.L03, Items.HOPPER_MINECART); r(Relic.L04, Items.ENCHANTED_BOOK);
        r(Relic.L05, Items.SPYGLASS); r(Relic.L06, Items.ELYTRA);
        r(Relic.S01, Items.BARREL); r(Relic.S02, Items.ENDER_CHEST); r(Relic.S03, Items.CLOCK); r(Relic.S04, Items.SWEET_BERRIES);
        r(Relic.S05, Items.FIREWORK_STAR); r(Relic.S06, Items.SHULKER_BOX);
        r(Relic.X01, Items.AMETHYST_BLOCK); r(Relic.X02, Items.GLOW_INK_SAC); r(Relic.X03, Items.NETHERITE_INGOT); r(Relic.X04, Items.EXPERIENCE_BOTTLE);
        r(Relic.X05, Items.BOOKSHELF); r(Relic.X06, Items.DRAGON_EGG);
    }

    static ItemStack of(Skill s) {
        return SKILL.getOrDefault(s, ItemStack.EMPTY);
    }

    static ItemStack of(Relic r) {
        return RELIC.getOrDefault(r, ItemStack.EMPTY);
    }

    /** The pet tree (by PetNode ordinal: 6 branches x 8, then the center). */
    private static final Item[] PET = {
            Items.TURTLE_EGG, Items.CAMPFIRE, Items.AMETHYST_SHARD, Items.EGG, Items.PRISMARINE_CRYSTALS, Items.SNIFFER_EGG, Items.HAY_BLOCK, Items.DIAMOND,
            Items.WHEAT, Items.BONE_MEAL, Items.EXPERIENCE_BOTTLE, Items.BREAD, Items.WRITABLE_BOOK, Items.GOLDEN_CARROT, Items.IRON_SWORD,
            Items.ENCHANTED_GOLDEN_APPLE,
            Items.LEAD, Items.BELL, Items.NAME_TAG, Items.SADDLE, Items.GOAT_HORN, Items.CHAIN, Items.TRIDENT, Items.TOTEM_OF_UNDYING,
            Items.POPPY, Items.CAKE, Items.COOKIE, Items.HEART_OF_THE_SEA, Items.SUNFLOWER, Items.FIREWORK_ROCKET, Items.PINK_PETALS, Items.BONE,
            Items.RABBIT_FOOT, Items.EMERALD, Items.BLAZE_ROD, Items.ARROW, Items.ECHO_SHARD, Items.OCHRE_FROGLIGHT, Items.BEEF, Items.SPYGLASS,
            Items.GOLD_NUGGET, Items.DIAMOND_ORE, Items.FIREWORK_STAR, Items.GOLD_INGOT, Items.ENDER_EYE, Items.GLOW_BERRIES, Items.CONDUIT,
            Items.GOLD_BLOCK,
            Items.NETHER_STAR};

    static ItemStack of(com.dragon.drill.game.pet.PetNode n) {
        return new ItemStack(PET[Math.min(PET.length - 1, n.ordinal())]);
    }

    /** A node of a tool's own tree: the tool itself at the root, then the same icon per slot for every tool. */
    static ItemStack of(com.dragon.drill.game.Tool t, int n) {
        Item i = switch (n) {
            case 0 -> DrillContent.TOOLS[t.ordinal()].get();
            case 1 -> Items.ANVIL;
            case 2 -> Items.CLOCK;
            case 3 -> Items.GOLD_INGOT;
            case 4 -> Items.MAP;
            case 5 -> Items.SPYGLASS;
            case 6 -> Items.DEEPSLATE;
            case 7 -> Items.EMERALD;
            case 8 -> Items.REDSTONE;
            case 9 -> Items.GLOWSTONE_DUST;
            case 10 -> Items.NETHER_STAR;
            default -> Items.ENCHANTED_BOOK;
        };
        return new ItemStack(i);
    }

    static ItemStack root() {
        ItemStack pick = new ItemStack(DrillContent.ABYSS_PICK.get());
        pick.getOrCreateTag().putInt("CustomModelData", 5);
        return pick;
    }
}
