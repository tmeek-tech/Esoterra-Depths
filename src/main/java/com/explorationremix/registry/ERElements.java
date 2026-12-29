package com.explorationremix.registry;

import com.explorationremix.block.BlacklightCapBlock;
import com.explorationremix.block.CobaltBloomBlock;
import com.explorationremix.block.CobaltCrustBlock;
import com.explorationremix.block.GiantBlacklightCapBlock;
import com.explorationremix.block.GlintingClusterBlock;
import com.explorationremix.block.GreatCrystalBlock;
import com.explorationremix.block.MineralCrustBlock;
import com.explorationremix.block.MoltenSeamBlock;
import com.explorationremix.block.ReactorPitchblendeBlock;
import com.explorationremix.block.WallBlacklightCapBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.AmethystBlock;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraftforge.registries.RegistryObject;

/**
 * The blocks of the caves built round chemical elements (0.47.0, Taran: "Can you add the new cave biomes to Depths based
 * around elements? Focus on looks first, then gameplay and realism"), and the Deep Gardens' mushroom that gives off
 * ultraviolet. Each cave is one or a few elements that nature puts together there, in the minerals they really come in.
 * They are rock and crystal to build with and drop themselves; with Esoterra: Core installed that mod's furnaces and basins
 * take the ores as they are and get the elements out of them (its recipes read the tags {@code tools/gen_data.py} puts
 * them in).
 */
public final class ERElements {
    private ERElements() {}

    // ------------------------------------------------------------------------------------------- the Kunzite Halls: lithium
    /** The colours light catches on them in. */
    private static final int PINK_GLINT = 0xFFD9F2, GREEN_GLINT = 0xE2FFD6, LIME_GLINT = 0xE6FF7A;
    /** Spodumene, a lithium mineral, grows some of the biggest crystals there are: this is its pink kind, coloured by manganese. It lights the halls. */
    public static final RegistryObject<Block> KUNZITE_CRYSTAL = ERBlocks.block("kunzite_crystal", () -> new GreatCrystalBlock(PINK_GLINT, great(MapColor.COLOR_PINK, 15)));
    /** Its green kind, coloured by chromium. */
    public static final RegistryObject<Block> HIDDENITE_CRYSTAL = ERBlocks.block("hiddenite_crystal", () -> new GreatCrystalBlock(GREEN_GLINT, great(MapColor.COLOR_LIGHT_GREEN, 15)));
    /** And its common kind, white and dull. */
    public static final RegistryObject<Block> SPODUMENE_CRYSTAL = ERBlocks.block("spodumene_crystal", () -> new AmethystBlock(great(MapColor.QUARTZ, 0)));
    public static final RegistryObject<Block> SMALL_KUNZITE_BUD = ERBlocks.block("small_kunzite_bud",
            () -> new AmethystClusterBlock(3, 4, cluster(MapColor.COLOR_PINK, SoundType.SMALL_AMETHYST_BUD, 3)));
    public static final RegistryObject<Block> MEDIUM_KUNZITE_BUD = ERBlocks.block("medium_kunzite_bud",
            () -> new AmethystClusterBlock(4, 3, cluster(MapColor.COLOR_PINK, SoundType.MEDIUM_AMETHYST_BUD, 4)));
    public static final RegistryObject<Block> LARGE_KUNZITE_BUD = ERBlocks.block("large_kunzite_bud",
            () -> new AmethystClusterBlock(5, 3, cluster(MapColor.COLOR_PINK, SoundType.LARGE_AMETHYST_BUD, 6)));
    public static final RegistryObject<Block> KUNZITE_CLUSTER = ERBlocks.block("kunzite_cluster",
            () -> new GlintingClusterBlock(7, 3, PINK_GLINT, 24, cluster(MapColor.COLOR_PINK, SoundType.AMETHYST_CLUSTER, 8)));
    public static final RegistryObject<Block> HIDDENITE_CLUSTER = ERBlocks.block("hiddenite_cluster",
            () -> new GlintingClusterBlock(7, 3, GREEN_GLINT, 24, cluster(MapColor.COLOR_LIGHT_GREEN, SoundType.AMETHYST_CLUSTER, 8)));
    /** The halls' white walls: albite, a feldspar, in interlocked blades. */
    public static final RegistryObject<Block> CLEAVELANDITE = ERBlocks.block("cleavelandite", () -> new Block(rock(MapColor.SNOW, SoundType.CALCITE, 1.25F)));
    /** The rock round them: feldspar grown through with rods of quartz, which cut across look like writing. */
    public static final RegistryObject<Block> GRAPHIC_GRANITE = ERBlocks.block("graphic_granite", () -> new Block(rock(MapColor.TERRACOTTA_WHITE, SoundType.STONE, 1.5F)));

    // ------------------------------------------------------------------------------------------- the Lepidolite Grottoes: rubidium, caesium
    /** Lilac mica, which holds rubidium in place of some of its potassium. */
    public static final RegistryObject<Block> LEPIDOLITE = ERBlocks.block("lepidolite", () -> new Block(rock(MapColor.COLOR_PURPLE, SoundType.CALCITE, 1.0F)));
    /** Its crystals: books of leaves, standing out of the rock. */
    public static final RegistryObject<Block> LEPIDOLITE_BOOKS = ERBlocks.block("lepidolite_books",
            () -> new AmethystClusterBlock(9, 1, cluster(MapColor.COLOR_PURPLE, SoundType.LARGE_AMETHYST_BUD, 6).strength(1.0F)));
    /** The one mineral that is mostly caesium: glassy, and always at the very heart of the vein. It carries the light of the crystals round it. */
    public static final RegistryObject<Block> POLLUCITE = ERBlocks.block("pollucite", () -> new Block(rock(MapColor.SNOW, SoundType.AMETHYST, 2.0F).lightLevel(s -> 12)));

    // ------------------------------------------------------------------------------------------- the Pitchblende Hollows: uranium
    /** Uranium oxide in black, glossy lumps like a bunch of kidneys, as heavy as it looks. */
    public static final RegistryObject<Block> PITCHBLENDE = ERBlocks.block("pitchblende", () -> new Block(rock(MapColor.COLOR_BLACK, SoundType.DEEPSLATE, 3.0F)));
    /** What water turns it into: a waxy crust of orange and yellow. */
    public static final RegistryObject<Block> GUMMITE = ERBlocks.block("gummite", () -> new Block(rock(MapColor.COLOR_ORANGE, SoundType.PACKED_MUD, 1.0F)));
    /** Yellow needles named for Marie Sklodowska Curie, lit by their own rays, which strike sparks of light in them. */
    public static final RegistryObject<Block> SKLODOWSKITE = ERBlocks.block("sklodowskite",
            () -> new GlintingClusterBlock(6, 3, LIME_GLINT, 10, cluster(MapColor.COLOR_YELLOW, SoundType.SMALL_AMETHYST_BUD, 7).strength(0.3F)));
    /** Square emerald plates of copper and uranium. */
    public static final RegistryObject<Block> TORBERNITE = ERBlocks.block("torbernite",
            () -> new AmethystClusterBlock(6, 3, cluster(MapColor.EMERALD, SoundType.MEDIUM_AMETHYST_BUD, 4).strength(0.3F)));
    /** The ore at the bottom of the hollows' pools, which wakes for a while every five minutes. */
    public static final RegistryObject<Block> REACTOR_PITCHBLENDE = ERBlocks.block("reactor_pitchblende",
            () -> new ReactorPitchblendeBlock(rock(MapColor.COLOR_BLACK, SoundType.DEEPSLATE, 3.0F)));

    // ------------------------------------------------------------------------------------------- the Chromite Reefs: chromium, platinum metals
    /** Nearly solid chromite, in black bands between white ones. */
    public static final RegistryObject<Block> CHROMITITE = ERBlocks.block("chromitite", () -> new Block(rock(MapColor.COLOR_BLACK, SoundType.DEEPSLATE, 3.0F)));
    /** The white bands: feldspar and nothing else, the rock the moon's highlands are made of. */
    public static final RegistryObject<Block> ANORTHOSITE = ERBlocks.block("anorthosite", () -> new Block(rock(MapColor.QUARTZ, SoundType.STONE, 1.5F)));
    /** A seam a block thick, all through a reef, that holds its platinum, palladium, rhodium and ruthenium. */
    public static final RegistryObject<Block> PLATINUM_REEF = ERBlocks.block("platinum_reef", () -> new Block(rock(MapColor.COLOR_GRAY, SoundType.DEEPSLATE, 3.0F)));
    /** Green garnet, coloured by chromium, in a crust of tiny crystals. */
    public static final RegistryObject<Block> UVAROVITE = ERBlocks.block("uvarovite", () -> new MineralCrustBlock(crust(MapColor.EMERALD)));
    /** Corundum, as sapphire is, turned red by a little chromium, so it is here and nowhere else. */
    public static final RegistryObject<Block> RUBY_BUD = ERBlocks.block("ruby_bud",
            () -> new AmethystClusterBlock(4, 3, cluster(MapColor.COLOR_RED, SoundType.MEDIUM_AMETHYST_BUD, 4)));
    public static final RegistryObject<Block> RUBY_CLUSTER = ERBlocks.block("ruby_cluster",
            () -> new AmethystClusterBlock(7, 3, cluster(MapColor.COLOR_RED, SoundType.AMETHYST_CLUSTER, 7)));

    // ------------------------------------------------------------------------------------------- the Nickel Falls
    /** Nickel sulfide that sank out of the melt as a liquid metal and set where it stood. */
    public static final RegistryObject<Block> PENTLANDITE = ERBlocks.block("pentlandite", () -> new Block(rock(MapColor.RAW_IRON, SoundType.COPPER, 3.5F)));
    /** The same metal where it has not set yet: molten seams run down the middle of the falls, and give light. It burns whoever stands on it. */
    public static final RegistryObject<Block> MOLTEN_PENTLANDITE = ERBlocks.block("molten_pentlandite", () -> new MoltenSeamBlock(rock(MapColor.RAW_IRON, SoundType.COPPER, 3.5F).lightLevel(s -> 11)));
    /** Annabergite, the apple green crust that warns a miner of nickel. */
    public static final RegistryObject<Block> NICKEL_BLOOM = ERBlocks.block("nickel_bloom", () -> new MineralCrustBlock(crust(MapColor.COLOR_LIGHT_GREEN)));

    // ------------------------------------------------------------------------------------------- the Cobalt Gardens
    /** Cobalt, arsenic and sulfur in rosy silver cubes. */
    public static final RegistryObject<Block> COBALTITE_ORE = ERBlocks.block("cobaltite_ore", () -> new Block(rock(MapColor.COLOR_BLACK, SoundType.BASALT, 3.0F)));
    /** Erythrite: pink sprays that turn violet and blue as they warm, and give more light. */
    public static final RegistryObject<Block> COBALT_BLOOM = ERBlocks.block("cobalt_bloom",
            () -> new CobaltBloomBlock(6, 3, cluster(MapColor.COLOR_PINK, SoundType.SMALL_AMETHYST_BUD, 4).strength(0.3F)));
    public static final RegistryObject<Block> COBALT_CRUST = ERBlocks.block("cobalt_crust", () -> new CobaltCrustBlock(crust(MapColor.COLOR_PINK)));

    // ------------------------------------------------------------------------------------------- the Deep Gardens
    /**
     * A mushroom that gives off ultraviolet (Taran: "Can you also add a mushroom to the Deep Gardens that emits UV
     * light?"): what can be seen of its light is a dim violet; Esoterra: Core shows what the rest of it does to the
     * minerals and the gardens round it (the block tag {@code esoterra_core:gives_ultraviolet}).
     */
    public static final RegistryObject<Block> BLACKLIGHT_CAP = ERBlocks.BLOCKS.register("blacklight_cap", () -> new BlacklightCapBlock(blacklight()));
    /** The same in shelves out of a wall (0.48.2). */
    public static final RegistryObject<Block> WALL_BLACKLIGHT_CAP = ERBlocks.BLOCKS.register("wall_blacklight_cap", () -> new WallBlacklightCapBlock(blacklight()));
    // one item for both, as a torch's
    static {
        ERBlocks.ITEMS.register("blacklight_cap", () -> new StandingAndWallBlockItem(BLACKLIGHT_CAP.get(), WALL_BLACKLIGHT_CAP.get(), new Item.Properties(), Direction.DOWN));
    }
    /**
     * The giant ones' caps, over the Blacklight Groves (0.48.2). They give no ultraviolet of their own (Esoterra: Core
     * draws each block that does): the small caps round their feet light the grove.
     */
    public static final RegistryObject<Block> GIANT_BLACKLIGHT_CAP = ERBlocks.block("giant_blacklight_cap",
            () -> new GiantBlacklightCapBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).instrument(NoteBlockInstrument.BASS).strength(0.2F)
                    .sound(SoundType.WOOD).ignitedByLava()));

    /** Loads the class, so that its blocks are there when the registry is built. */
    public static void init() {}

    // ------------------------------------------------------------------------------------------- properties
    private static BlockBehaviour.Properties rock(MapColor color, SoundType sound, float hardness) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(hardness, 6).sound(sound).requiresCorrectToolForDrops();
    }

    private static BlockBehaviour.Properties great(MapColor color, int light) {
        return rock(color, SoundType.AMETHYST, 1.5F).lightLevel(s -> light).isValidSpawn((s, l, p, e) -> false);
    }

    private static BlockBehaviour.Properties blacklight() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_PURPLE).noCollission().instabreak().sound(SoundType.FUNGUS)
                .pushReaction(PushReaction.DESTROY).lightLevel(s -> 5);
    }

    private static BlockBehaviour.Properties cluster(MapColor color, SoundType sound, int light) {
        return BlockBehaviour.Properties.of().mapColor(color).forceSolidOn().noOcclusion().sound(sound).strength(1.5F)
                .lightLevel(s -> light).pushReaction(PushReaction.DESTROY);
    }

    private static BlockBehaviour.Properties crust(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).replaceable().noCollission().strength(0.2F).sound(SoundType.SMALL_AMETHYST_BUD)
                .pushReaction(PushReaction.DESTROY);
    }
}
