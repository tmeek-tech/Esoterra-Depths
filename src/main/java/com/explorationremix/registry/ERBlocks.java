package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.BandStoneBlock;
import com.explorationremix.block.BigLilyPadBlock;
import com.explorationremix.block.BuddingSapphireBlock;
import com.explorationremix.block.CanopyVineBlock;
import com.explorationremix.block.CavePlantBlock;
import com.explorationremix.block.CypressKneeBlock;
import com.explorationremix.block.DenLitterBlock;
import com.explorationremix.block.DuckweedBlock;
import com.explorationremix.block.GiantGlowcapBlock;
import com.explorationremix.block.GlowCapBlock;
import com.explorationremix.block.GlowwormThreadsBlock;
import com.explorationremix.block.GlowwormsBlock;
import com.explorationremix.block.GrazedGrassBlock;
import com.explorationremix.block.HangingFernBlock;
import com.explorationremix.block.HangingMossPlantBlock;
import com.explorationremix.block.HangingVinesBlock;
import com.explorationremix.block.HangingVinesPlantBlock;
import com.explorationremix.block.HeapBlock;
import com.explorationremix.block.HoarfrostBlock;
import com.explorationremix.block.JellyfishCapBlock;
import com.explorationremix.block.NetherGravelBlock;
import com.explorationremix.block.NetherGravelSlabBlock;
import com.explorationremix.block.Neon;
import com.explorationremix.block.NeonBlock;
import com.explorationremix.block.NeonMushroomsBlock;
import com.explorationremix.block.NeonPlantBlock;
import com.explorationremix.block.PointedBlackDripstoneBlock;
import com.explorationremix.block.RiftTrophyBlock;
import com.explorationremix.block.ShelfFungusBlock;
import com.explorationremix.block.SilverCattailsBlock;
import com.explorationremix.block.StoneChestBlock;
import com.explorationremix.block.SubmergedPlantBlock;
import com.explorationremix.block.TallCavePlantBlock;
import com.explorationremix.block.TallNeonPlantBlock;
import com.explorationremix.block.TreeFernBlock;
import com.explorationremix.block.TreeFernStemBlock;
import com.explorationremix.block.TubeWormsBlock;
import com.explorationremix.block.WallTubeWormsBlock;
import com.explorationremix.block.WaterfallIceBlock;
import com.explorationremix.creature.LurkerSpineItem;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.DoubleHighBlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.PlaceOnWaterBlockItem;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.level.block.AmethystBlock;
import net.minecraft.world.level.block.AmethystClusterBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.GlowLichenBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SandBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.List;
import java.util.function.Supplier;

/**
 * Every block the mod adds. The plants and crystals are decoration for now: they can be placed, broken and collected,
 * and give light where the spec says so. Hanging vines climb like vanilla's weeping vines, and shelf fungi can be
 * stood on.
 */
public final class ERBlocks {
    public static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, ExplorationRemix.MOD_ID);

    private ERBlocks() {}

    /** The unbreakable rock of the bands between layers. */
    public static final RegistryObject<Block> BAND_STONE = block("band_stone", () -> new BandStoneBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable()
                    .sound(SoundType.DEEPSLATE).pushReaction(PushReaction.BLOCK).isValidSpawn((s, l, p, e) -> false)));

    // ------------------------------------------------------------------------------------------- Rootvaults
    public static final RegistryObject<Block> WHITE_GLOW_FLOWER = block("white_glow_flower",
            () -> new CavePlantBlock(flower(MapColor.SNOW, 6), Block.box(3, 0, 3, 13, 13, 13)));

    // ------------------------------------------------------------------------------------------- Ivory Root Cavern
    public static final RegistryObject<Block> LANTERN_FUNGUS = block("lantern_fungus",
            () -> new CavePlantBlock(plant(MapColor.SAND, SoundType.FUNGUS, 13), Block.box(2, 0, 2, 14, 14, 14)));
    /** Glowing roots hanging from the ceiling: a vine, tip and body, so a column of them joins up (0.14.3). */
    public static final RegistryObject<Block> LANTERN_ROOTS = BLOCKS.register("lantern_roots",
            () -> new HangingVinesBlock(plant(MapColor.COLOR_YELLOW, SoundType.HANGING_ROOTS, 8), ERBlocks.LANTERN_ROOTS_PLANT_REF));
    public static final RegistryObject<Block> LANTERN_ROOTS_PLANT = BLOCKS.register("lantern_roots_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.COLOR_YELLOW, SoundType.HANGING_ROOTS, 8), ERBlocks.LANTERN_ROOTS_REF));
    static { item("lantern_roots", LANTERN_ROOTS); }

    // ------------------------------------------------------------------------------------------- Painted Caves
    // Selenite (0.46.3): the crystals in the painted rock under the dry lands, in amethyst's four sizes and drawn as
    // amethyst in milky white (tools/amethyst_looks.py). Their light is soft and just enough to show the rock's layers.
    public static final RegistryObject<Block> SMALL_SELENITE_BUD = block("small_selenite_bud",
            () -> new AmethystClusterBlock(3, 4, selenite(SoundType.SMALL_AMETHYST_BUD, 4)));
    public static final RegistryObject<Block> MEDIUM_SELENITE_BUD = block("medium_selenite_bud",
            () -> new AmethystClusterBlock(4, 3, selenite(SoundType.MEDIUM_AMETHYST_BUD, 7)));
    public static final RegistryObject<Block> LARGE_SELENITE_BUD = block("large_selenite_bud",
            () -> new AmethystClusterBlock(5, 3, selenite(SoundType.LARGE_AMETHYST_BUD, 10)));
    public static final RegistryObject<Block> SELENITE_CLUSTER = block("selenite_cluster",
            () -> new AmethystClusterBlock(7, 3, selenite(SoundType.AMETHYST_CLUSTER, 12)));

    // ------------------------------------------------------------------------------------------- Glowworm Caverns
    /** The lights under the ceilings of the dark halls at the bottom of the Upper Caves (0.46.3). */
    public static final RegistryObject<Block> GLOWWORMS = block("glowworms",
            () -> new GlowwormsBlock(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).noCollission().instabreak()
                    .sound(SoundType.HANGING_ROOTS).pushReaction(PushReaction.DESTROY)));

    // (The old Deep Gardens' plants, Lantern Lake's and the Ember Gardens', left the game in 0.26.2, Taran: "Can you
    // remove the Deep Gardens plants that aren't used anymore?" Since the vent field (0.18.10) no world grows them;
    // ERRemaps lets old worlds' go quietly.)

    // ------------------------------------------------------------------------------------------- Blue Reaches
    // Sapphire (0.27.2, Taran: "Can you make the asurine geode sapphire instead and have all the crystals in this mod
    // look like recolored amethyst?"): amethyst's set, block, budding block, four sizes of crystal and shard
    // (ERItems.SAPPHIRE_SHARD), in amethyst's shapes, sounds, hardness and drops and drawn as amethyst in sapphire's
    // blues (tools/amethyst_looks.py). The crystals shine brighter than amethyst's, as the asurine crystals they
    // replace did (10 and 5): the Blue Reaches are lit by them. ERRemaps turns old worlds' asurine crystals into
    // clusters and their buds into small buds; their crust goes quietly since 0.28.5.
    /** Like a block of amethyst: it chimes when walked on or hit. */
    public static final RegistryObject<Block> SAPPHIRE_BLOCK = block("sapphire_block", () -> new AmethystBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).strength(1.5F).sound(SoundType.AMETHYST).requiresCorrectToolForDrops()));
    /** The Sapphire Geodes' patches of budding sapphire, which grow buds into clusters as budding amethyst does. */
    public static final RegistryObject<Block> BUDDING_SAPPHIRE = block("budding_sapphire", () -> new BuddingSapphireBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).randomTicks().strength(1.5F).sound(SoundType.AMETHYST)
                    .requiresCorrectToolForDrops().pushReaction(PushReaction.DESTROY)));
    public static final RegistryObject<Block> SMALL_SAPPHIRE_BUD = block("small_sapphire_bud",
            () -> new AmethystClusterBlock(3, 4, crystal(SoundType.SMALL_AMETHYST_BUD, 4)));
    public static final RegistryObject<Block> MEDIUM_SAPPHIRE_BUD = block("medium_sapphire_bud",
            () -> new AmethystClusterBlock(4, 3, crystal(SoundType.MEDIUM_AMETHYST_BUD, 6)));
    public static final RegistryObject<Block> LARGE_SAPPHIRE_BUD = block("large_sapphire_bud",
            () -> new AmethystClusterBlock(5, 3, crystal(SoundType.LARGE_AMETHYST_BUD, 8)));
    public static final RegistryObject<Block> SAPPHIRE_CLUSTER = block("sapphire_cluster",
            () -> new AmethystClusterBlock(7, 3, crystal(SoundType.AMETHYST_CLUSTER, 10)));
    public static final RegistryObject<Block> BLUE_GLOW_MUSHROOM = block("blue_glow_mushroom",
            () -> new CavePlantBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.FUNGUS, 10), Block.box(3, 0, 3, 13, 12, 13)));
    /** Bright at the tip and dim along the strand, so the light pools under the ends instead of washing the rift evenly. */
    public static final RegistryObject<Block> BLUE_GLOW_VINES = BLOCKS.register("blue_glow_vines",
            () -> new HangingVinesBlock(plant(MapColor.COLOR_BLUE, SoundType.CAVE_VINES, 10), ERBlocks.BLUE_GLOW_VINES_PLANT_REF));
    public static final RegistryObject<Block> BLUE_GLOW_VINES_PLANT = BLOCKS.register("blue_glow_vines_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.COLOR_BLUE, SoundType.CAVE_VINES, 6), ERBlocks.BLUE_GLOW_VINES_REF));
    /**
     * 0.28.9: the giant Skein's spine mounted on a wall, two blocks tall, its tip lit (Taran's pick on the drops card,
     * "Rift trophy"). Its item is the spine (EREntities.GIANT_SKEIN_SPINE); it breaks as a skull does, with no tool.
     */
    public static final RegistryObject<Block> RIFT_TROPHY = BLOCKS.register("rift_trophy", () -> new RiftTrophyBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(1.0F).sound(SoundType.BONE_BLOCK).noCollission()
                    .noOcclusion().lightLevel(RiftTrophyBlock::light).pushReaction(PushReaction.DESTROY)));

    // ------------------------------------------------------------------------------------------- Silver Fern Rift
    public static final RegistryObject<Block> SILVER_FERN = BLOCKS.register("silver_fern",
            () -> new CavePlantBlock(plant(MapColor.METAL, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XYZ),
                    Block.box(2, 0, 2, 14, 13, 14)));
    /** Stands the fern on a floor, or hangs it on the side of a block (the silver wall fern), as a torch goes on a wall. */
    public static final RegistryObject<Item> SILVER_FERN_ITEM = ITEMS.register("silver_fern", () -> new StandingAndWallBlockItem(
            SILVER_FERN.get(), ERBlocks.SILVER_WALL_FERN.get(), new Item.Properties(), Direction.DOWN));

    // =========================================================================================== vegetation rework, part A
    // ------------------------------------------------------------------------------------------- Rootvaults
    public static final RegistryObject<Block> WEEPING_IVY = BLOCKS.register("weeping_ivy",
            () -> new HangingVinesBlock(plant(MapColor.PLANT, SoundType.VINE, 0), ERBlocks.WEEPING_IVY_PLANT_REF));
    public static final RegistryObject<Block> WEEPING_IVY_PLANT = BLOCKS.register("weeping_ivy_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.PLANT, SoundType.VINE, 0), ERBlocks.WEEPING_IVY_REF));
    // (0.28.8: grotto ivy left the game, Taran: "Can you delete sage bushes, grotto ivy, and anything else that's not used
    // anymore?" No world has grown it since 0.14.0, when Immersive Weathering's ivy took its place; ERRemaps turns old
    // worlds' into that ivy, on the same faces.)

    // ------------------------------------------------------------------------------------------- Silver Fern Rift
    public static final RegistryObject<Block> SILVER_FROND = BLOCKS.register("silver_frond",
            () -> new HangingVinesBlock(plant(MapColor.METAL, SoundType.GRASS, 0), ERBlocks.SILVER_FROND_PLANT_REF));
    public static final RegistryObject<Block> SILVER_FROND_PLANT = BLOCKS.register("silver_frond_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.METAL, SoundType.GRASS, 0), ERBlocks.SILVER_FROND_REF));
    public static final RegistryObject<Block> TALL_SILVER_FERN = tallBlock("tall_silver_fern",
            () -> new TallCavePlantBlock(plant(MapColor.METAL, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(2, 0, 2, 14, 16, 14), Block.box(2, 0, 2, 14, 14, 14)));
    /**
     * A silver fern hanging down the side of a block, its fronds falling from near the top into the blocks below (the
     * outline stays in its own block), in three sizes (HangingFernBlock). No item of its own: it is the silver fern's,
     * placed on a wall (the small size), and drops it.
     */
    public static final RegistryObject<Block> SILVER_WALL_FERN = BLOCKS.register("silver_wall_fern",
            () -> new HangingFernBlock(plant(MapColor.METAL, SoundType.GRASS, 0), Block.box(1, 0, 8, 15, 14, 16)));

    // ------------------------------------------------------------------------------------------- Ivory Root Cavern
    /** A pale bracket with glowing gold gills underneath; firm enough to stand on, like the orange shelf fungus. */
    public static final RegistryObject<Block> IVORY_BRACKET = block("ivory_bracket", () -> new ShelfFungusBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.4F).noOcclusion().sound(SoundType.FUNGUS)
                    .lightLevel(s -> 11).pushReaction(PushReaction.DESTROY).isValidSpawn((s, l, p, e) -> false)));
    /**
     * 0.31.0 (Taran, 2026-12-01: "Can you make the glowing jellyfish caps?"): a block of the wide ivory caps on the
     * halls' walls and on stems over their ledges, in its four parts (JellyfishCapBlock); bouncy as slime, soft to cut,
     * best with an axe, and no mob spawns on it.
     */
    public static final RegistryObject<Block> JELLYFISH_CAP = block("jellyfish_cap", () -> new JellyfishCapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.4F).sound(SoundType.SLIME_BLOCK)
                    .lightLevel(s -> 13).isValidSpawn((s, l, p, e) -> false)));
    // 0.31.0: the caps' strands, fine threads of glowing gold hanging from a cap's underside, thinner than the lantern roots
    // on the cavern's ceilings (as the threads under the caps in Taran's picture); hung by JellyCapFeature, never grown
    public static final RegistryObject<Block> JELLYFISH_STRANDS = BLOCKS.register("jellyfish_strands",
            () -> new HangingVinesBlock(plant(MapColor.GOLD, SoundType.HANGING_ROOTS, 9), ERBlocks.JELLYFISH_STRANDS_PLANT_REF));
    public static final RegistryObject<Block> JELLYFISH_STRANDS_PLANT = BLOCKS.register("jellyfish_strands_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.GOLD, SoundType.HANGING_ROOTS, 5), ERBlocks.JELLYFISH_STRANDS_REF));
    static { item("jellyfish_strands", JELLYFISH_STRANDS); }
    public static final RegistryObject<Block> GOLD_THREADS = BLOCKS.register("gold_threads",
            () -> new HangingVinesBlock(plant(MapColor.GOLD, SoundType.HANGING_ROOTS, 9), ERBlocks.GOLD_THREADS_PLANT_REF));
    public static final RegistryObject<Block> GOLD_THREADS_PLANT = BLOCKS.register("gold_threads_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.GOLD, SoundType.HANGING_ROOTS, 5), ERBlocks.GOLD_THREADS_REF));
    // (0.28.8: the sage bush left the game with grotto ivy; no world has grown it since 0.14.0, when Taran took it out of
    // the halls. ERRemaps lets old worlds' go quietly.)

    // ------------------------------------------------------------------------------------------- Blue Reaches
    public static final RegistryObject<Block> GLOWBELL = block("glowbell",
            () -> new com.explorationremix.block.GlowbellBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.SPORE_BLOSSOM, 9)
                    .offsetType(BlockBehaviour.OffsetType.XZ), Block.box(3, 0, 3, 13, 14, 13)));
    public static final RegistryObject<Block> PAGODA_FUNGUS = tallBlock("pagoda_fungus",
            () -> new TallCavePlantBlock(plant(MapColor.COLOR_BLUE, SoundType.FUNGUS, 7), Block.box(3, 0, 3, 13, 16, 13), Block.box(2, 0, 2, 14, 12, 14)));
    /** Blue specks over the rift's walls: light only where it covers a face, like glow lichen. */
    public static final RegistryObject<Block> BLUE_LICHEN = block("blue_lichen",
            () -> new GlowLichenBlock(lichen(MapColor.COLOR_BLUE, SoundType.GLOW_LICHEN, 4)));
    /**
     * 0.21.7: the lichen of the streaks down the noise rifts' walls, grown thick, which a player climbs like vines (tag
     * minecraft:climbable; Taran's card: "Climbable lichen streaks"), a little brighter than the thin lichen so a streak
     * shows the way up.
     */
    public static final RegistryObject<Block> THICK_BLUE_LICHEN = block("thick_blue_lichen",
            () -> new GlowLichenBlock(lichen(MapColor.COLOR_BLUE, SoundType.GLOW_LICHEN, 5)));
    // (0.28.5: the sapphire crust over the Deep Blue Rift's asurine left, Taran's pick on the crust card: "Remove the
    // crust". Old worlds' crust, sapphire or asurine, goes quietly: ERRemaps.)
    /**
     * 0.21.7: reeds two or three blocks tall by the rifts' water, which hide a player standing in them from the Skeins
     * (Taran's card picks: "Silver cattails", "Hidden while you're in them"). Its item sets down the whole plant. Drawn
     * as glow sedge since 0.22.8 (Taran's later pick, "Glow Sedge", and its name in game; the id stays so worlds keep
     * their reeds): the blades' tips glow, and the plant's top gives a faint light (3), so a bed shows by the water in
     * the dark.
     */
    public static final RegistryObject<Block> SILVER_CATTAILS = block("silver_cattails",
            () -> new SilverCattailsBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.WET_GRASS, 0).offsetType(BlockBehaviour.OffsetType.XZ)
                    .lightLevel(s -> s.getValue(SilverCattailsBlock.PART).top() ? 3 : 0)));
    /** The deep dark's only new plant: dark strands whose cold specks glow without giving light, so the dark stays dark. */

    // =========================================================================================== vegetation rework, part B
    // Made for the old Deep Gardens, whose other plants left in 0.26.2; these two still grow elsewhere.
    /**
     * Glassy beads on the beds of the Root Vaults' pools, the Ivory Root Cavern's lake and the oasis hollows' pools; they
     * glow turquoise through the water.
     */
    public static final RegistryObject<Block> POOL_PEARLS = block("pool_pearls",
            () -> new SubmergedPlantBlock(plant(MapColor.COLOR_CYAN, SoundType.WET_GRASS, 15).replaceable(), Block.box(0, 0, 0, 16, 1, 16)));
    /** Amber crystals in the rock of the Wasteland and its refuge, the Ash Hollows: a large amethyst bud's shape, drawn
     * as one in ambers since 0.27.2 (tools/amethyst_looks.py). */
    public static final RegistryObject<Block> AMBER_SHARD = block("amber_shard", () -> new AmethystClusterBlock(5, 3,
            BlockBehaviour.Properties.of().mapColor(MapColor.GOLD).forceSolidOn().noOcclusion().sound(SoundType.LARGE_AMETHYST_BUD)
                    .strength(1.5F).lightLevel(s -> 7).pushReaction(PushReaction.DESTROY)));

    // ------------------------------------------------------------------- the Wasteland (the old Basalt Galleries)
    public static final RegistryObject<Block> CINDER_BLOOM = block("cinder_bloom",
            () -> new CavePlantBlock(plant(MapColor.COLOR_RED, SoundType.NETHER_SPROUTS, 5), Block.box(3, 0, 3, 13, 10, 13)));
    public static final RegistryObject<Block> ASH_FERN = block("ash_fern",
            () -> new CavePlantBlock(plant(MapColor.COLOR_GRAY, SoundType.ROOTS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(2, 0, 2, 14, 13, 14)));
    /** A dark crust over the basalt with glowing cracks: light only where it covers a face, like glow lichen. */
    public static final RegistryObject<Block> SMOULDER_LICHEN = block("smoulder_lichen",
            () -> new GlowLichenBlock(lichen(MapColor.NETHER, SoundType.GLOW_LICHEN, 3)));

    // =========================================================================================== 0.5: the lifeless Galleries
    // Nothing grows in the Basalt Galleries (since 0.5 the bottom layer, under the Wasteland): their light and their climbs
    // come from rock. Neither block is a plant (gen_data.NOT_PLANTS), so /depths census counts neither as growth.
    /**
     * Basalt with a crack in it that still glows from the heat under it: the light of the lower Galleries' halls, high
     * ground, Caldera, Causeway and Basalt Rifts where no lava reaches (Palette, 0.22.9). Since 0.22.9 it is basalt up
     * close (Taran, 2026-11-25: "re-add ember crust to light up the lower Galleries but give it a texture that blends in
     * better with the basalt"): drawn as vanilla's basalt crazed with fine cutout cracks, whose lava orange stretches
     * (0.24.1, Taran's cards "Crazed crust" and "Lava orange") alone are drawn at full brightness (tools/minerals.py, a
     * glow_cube over a rock in tools/gen_data.py), so no emissive
     * rendering, and as hard as basalt. Under Complementary it is lit as rock (client/ShaderGlow leaves it out), so its
     * basalt does not glow. Unlike magma it is safe to walk on.
     */
    public static final RegistryObject<Block> EMBER_CRUST = block("ember_crust", () -> new Block(emberCrust()));
    /** The ember crust's cracks in smooth basalt, where the stone round it is smooth basalt (Palette.ember). */
    public static final RegistryObject<Block> SMOOTH_EMBER_CRUST = block("smooth_ember_crust", () -> new Block(emberCrust()));
    /** The ember crust's light: 12 in the blocks beside it, one less for each step further (taxicab), 6 at seven. */
    public static final int EMBER_LIGHT = 13;

    /** Basalt's properties (vanilla's Blocks.BASALT), with the ember crust's light and no mob spawning on it. */
    private static BlockBehaviour.Properties emberCrust() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM)
                .requiresCorrectToolForDrops().strength(1.25F, 4.2F).sound(SoundType.BASALT).lightLevel(s -> EMBER_LIGHT)
                .isValidSpawn((s, l, p, e) -> false);
    }

    // ------------------------------------------------------------------------------------------- ruins and cities
    /**
     * 0.30.0, the stone chest (block.StoneChestBlock; Taran: "Can you add a stone chest and have it generate in ancient
     * cities and Basalt Galleries ruins?"): carved from deepslate, as hard as polished deepslate and only a pickaxe takes
     * it back; its lid slides open. Every chest of an ancient city and of the Galleries' ruins is one.
     */
    public static final RegistryObject<Block> STONE_CHEST = block("stone_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.DEEPSLATE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(3.5F, 6.0F).sound(SoundType.POLISHED_DEEPSLATE), 1.0F));
    /*
     * 2026-12-02, the themed chests (Taran: "Replace chests in bastions with blackstone chests, chests in fortresses with
     * nether brick chests, chests in end cities with purpur chests, and chests in pyramids with sandstone chests, all
     * being new blocks that work like retextured stone chests. Also replace chests in ocean ruins with either stone or
     * sandstone chests."): the stone chest in each structure's own stone, each as hard as that stone, its lid's grind a
     * little lower in the dark stones and higher in the light ones. Every chest of those structures is one
     * (world.feature.StoneChests); eight of the stone make one, and a pickaxe takes it back.
     */
    /** Polished blackstone, a piglin's snout carved on its front: the bastions'. */
    public static final RegistryObject<Block> BLACKSTONE_CHEST = block("blackstone_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(2.0F, 6.0F), 0.95F));
    /** Nether bricks, chiseled nether bricks' square on its front: the fortresses'. */
    public static final RegistryObject<Block> NETHER_BRICK_CHEST = block("nether_brick_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.NETHER).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(2.0F, 6.0F).sound(SoundType.NETHER_BRICKS), 0.93F));
    /** Purpur blocks, a pillar's top for its lid and an end rod's tip for its pull: the end cities'. */
    public static final RegistryObject<Block> PURPUR_CHEST = block("purpur_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_MAGENTA).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(1.5F, 6.0F), 1.06F));
    /** Cut sandstone, chiseled sandstone's face cut in its front: the desert pyramids' and the warm ocean ruins'. */
    public static final RegistryObject<Block> SANDSTONE_CHEST = block("sandstone_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(0.8F), 1.1F));
    /**
     * Mossy stone bricks, moss grown over its lid and down its box: the cold ocean ruins' (0.35.4, Taran's ocean ruins
     * card: "By ruin, new mossy chest in cold"; the warm ruins' are sandstone chests), and the jungle temples' and the
     * dungeons' (0.36.3, Taran: "Can you have jungle temples and dungeons use mossy stone brick chests?").
     */
    public static final RegistryObject<Block> MOSSY_STONE_BRICK_CHEST = block("mossy_stone_brick_chest", () -> new StoneChestBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(1.5F, 6.0F), 1.02F));
    // ------------------------------------------------------------------------------------------- the surface ruins
    /*
     * 0.38.7, the glyph stones of the surface ruins (world.terrain.SurfaceRuins; Taran's ruins card, "a new worn glyph
     * stone block"): a dressed stone with a worn glyph cut into its face, one of four, in the ruins' own stone (stone
     * bricks' greys, sandstone's or red sandstone's). The pocket's centrepiece shows one where it is carved, and now and
     * then one other ruin. Hard as its stone, a pickaxe takes it back. It frees nothing and has no glow, so it never
     * passes for a rune stone.
     */
    public static final RegistryObject<Block> GLYPH_STONE = block("glyph_stone", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(1.5F, 6.0F)));
    public static final RegistryObject<Block> GLYPH_SANDSTONE = block("glyph_sandstone", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(0.8F)));
    public static final RegistryObject<Block> GLYPH_RED_SANDSTONE = block("glyph_red_sandstone", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .strength(0.8F)));

    /** Every chest of stone, the stone chest first: they share one block entity type, renderer and sounds. */
    public static final List<RegistryObject<Block>> STONE_CHESTS = List.of(STONE_CHEST, BLACKSTONE_CHEST, NETHER_BRICK_CHEST, PURPUR_CHEST,
            SANDSTONE_CHEST, MOSSY_STONE_BRICK_CHEST);

    // ------------------------------------------------------------------------------------------- the Nether
    /**
     * 0.34.6, nether gravel (block.NetherGravelBlock): gravel in netherrack's reds that falls as gravel does and burns
     * forever as netherrack does. Dug, sounded and tuned as gravel (a shovel is fastest, a snare on a note block), and
     * shown on maps in netherrack's colour. The Nether's generation makes it wherever it made gravel.
     */
    public static final RegistryObject<Block> NETHER_GRAVEL = block("nether_gravel", () -> new NetherGravelBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.NETHER).instrument(NoteBlockInstrument.SNARE).strength(0.6F)
                    .sound(SoundType.GRAVEL)));
    /**
     * 0.36.1, the nether gravel slab (block.NetherGravelSlabBlock; Taran's Terrain Slabs card: "A nether gravel slab of its
     * own"): half a block of nether gravel that falls and burns forever as the block does, dug, sounded and shown on maps
     * as the block. With Terrain Slabs it is that mod's own falling slab, made of nether gravel, which it lays on nether
     * gravel's steps.
     */
    public static final RegistryObject<Block> NETHER_GRAVEL_SLAB = block("nether_gravel_slab", () -> NetherGravelSlabBlock.create(
            NETHER_GRAVEL, () -> BlockBehaviour.Properties.of().mapColor(MapColor.NETHER).instrument(NoteBlockInstrument.SNARE)
                    .strength(0.6F).sound(SoundType.GRAVEL)));

    // (0.28.8: the cinder chain, which 0.5's climbs of the Galleries and the Wasteland's refuges hung and no world has
    // made since 0.8.0, left the game with the sage bush and grotto ivy; ERRemaps lets old worlds' go quietly.)
    // (The Galleries' invisible lava glow, esoterra_depths:glow, left the game in 0.22.4, Taran: "remove the invisible
    // light sources"; ERRemaps turns old worlds' into air.)

    // =========================================================================================== Upper Caves rework
    // ------------------------------------------------------------------------------------------- Frost Fern Grotto
    // (and the frozen Root Vaults' inner halls). The frosty ferns, frost and icicles are Immersive Weathering's.
    /** Moss with a cold blue cast, in place of vanilla's green moss in the cold caves; ferns and flowers grow on it. */
    public static final RegistryObject<Block> FROST_MOSS = block("frost_moss", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.1F).sound(SoundType.MOSS).pushReaction(PushReaction.DESTROY)));
    public static final RegistryObject<Block> FROST_MOSS_CARPET = block("frost_moss_carpet", () -> new CarpetBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.1F).sound(SoundType.MOSS_CARPET).pushReaction(PushReaction.DESTROY)));
    public static final RegistryObject<Block> FROST_ASTER = block("frost_aster",
            () -> new CavePlantBlock(flower(MapColor.COLOR_LIGHT_BLUE, 0), Block.box(3, 0, 3, 13, 12, 13)));
    /** Nodding white bells whose throats glow a cold blue. */
    public static final RegistryObject<Block> SNOWBELL = block("snowbell",
            () -> new CavePlantBlock(flower(MapColor.SNOW, 6), Block.box(3, 0, 3, 13, 13, 13)));
    /** Like vanilla's cave vines, with pale blue berries that give light. */
    public static final RegistryObject<Block> FROSTBERRY_VINE = BLOCKS.register("frostberry_vine",
            () -> new HangingVinesBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.CAVE_VINES, 12), ERBlocks.FROSTBERRY_VINE_PLANT_REF));
    public static final RegistryObject<Block> FROSTBERRY_VINE_PLANT = BLOCKS.register("frostberry_vine_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.CAVE_VINES, 8), ERBlocks.FROSTBERRY_VINE_REF));
    /**
     * Frost feathers over the rock near the cold mouths and, since 0.38.8, over the snowy forests' leaves. No light.
     * Shares its block with a few layers of snow (HoarfrostBlock), never solid, as vanilla's snow layers are not.
     */
    public static final RegistryObject<Block> HOARFROST = block("hoarfrost",
            () -> new HoarfrostBlock(lichen(MapColor.SNOW, SoundType.POWDER_SNOW, 0).forceSolidOff()));
    // (0.20.1's glow ice left the game in 0.20.7, Taran: "Remove glow ice"; ERRemaps turns old worlds' into packed ice.)
    /**
     * The clear ice of the cold caves' frozen falls (0.27.7): as slippery as vanilla's ice, but it never melts and
     * leaves no water when broken. No item: silk touch gives vanilla's ice.
     */
    public static final RegistryObject<Block> WATERFALL_ICE = BLOCKS.register("waterfall_ice", () -> new WaterfallIceBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.ICE).friction(0.98F).strength(0.5F).sound(SoundType.GLASS).noOcclusion()
                    .isValidSpawn((s, l, p, e) -> false).isRedstoneConductor((s, l, p) -> false)));

    // ------------------------------------------------------------------------------------------- Sinkholes and oasis hollows
    /** Grass hanging over a sinkhole's rim from the turf above. */
    public static final RegistryObject<Block> TRAILING_GRASS = BLOCKS.register("trailing_grass",
            () -> new HangingVinesBlock(plant(MapColor.PLANT, SoundType.GRASS, 0), ERBlocks.TRAILING_GRASS_PLANT_REF));
    public static final RegistryObject<Block> TRAILING_GRASS_PLANT = BLOCKS.register("trailing_grass_plant",
            () -> new HangingVinesPlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0), ERBlocks.TRAILING_GRASS_REF));
    /** A small palm in the sand of an oasis hollow. */
    public static final RegistryObject<Block> FAN_PALM = tallBlock("fan_palm",
            () -> new TallCavePlantBlock(plant(MapColor.PLANT, SoundType.AZALEA, 0).offsetType(BlockBehaviour.OffsetType.XZ).ignitedByLava(),
                    Block.box(2, 0, 2, 14, 16, 14), Block.box(1, 0, 1, 15, 14, 15)));
    public static final RegistryObject<Block> OASIS_GRASS = block("oasis_grass",
            () -> new CavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XYZ)
                    .ignitedByLava(), Block.box(2, 0, 2, 14, 13, 14)));
    /** A pale lily by the oasis pools, its trumpet mouths glowing light blue. */
    public static final RegistryObject<Block> DUNE_LILY = block("dune_lily",
            () -> new CavePlantBlock(flower(MapColor.SAND, 9), Block.box(3, 0, 3, 13, 14, 13)));
    /**
     * 0.39.2: a lily pad over two by two blocks of water (BigLilyPadBlock), among the swamps' and the pools' lily
     * pads; broken and placed like vanilla's lily pad, its item placed on water.
     */
    public static final RegistryObject<Block> BIG_LILY_PAD = BLOCKS.register("big_lily_pad", () -> new BigLilyPadBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().sound(SoundType.LILY_PAD).noOcclusion()
                    .pushReaction(PushReaction.DESTROY)));
    static { ITEMS.register("big_lily_pad", () -> new PlaceOnWaterBlockItem(BIG_LILY_PAD.get(), new Item.Properties())); }

    // ------------------------------------------------------------------------------------------- the temperate lands
    // The biome overhaul, Phase 2 (0.39.9): the doc's real blocks of the temperate lands, none of them a new wood.
    /**
     * Wisteria's flowering leaves, purple (about three trees in four) and white, on acacia logs in the flower forests
     * and on temperate riversides, and here and there in an old oak's crown; petals drift from under them.
     */
    public static final RegistryObject<Block> WISTERIA_LEAVES = block("wisteria_leaves",
            () -> new com.explorationremix.block.WisteriaLeavesBlock(leaves(MapColor.COLOR_PURPLE), ERParticles.WISTERIA_PETALS));
    public static final RegistryObject<Block> WHITE_WISTERIA_LEAVES = block("white_wisteria_leaves",
            () -> new com.explorationremix.block.WisteriaLeavesBlock(leaves(MapColor.SNOW), ERParticles.WHITE_WISTERIA_PETALS));
    /** Wisteria's blossoms, hanging two to five blocks from its crown: a vine, tip and body. */
    public static final RegistryObject<Block> WISTERIA_BLOSSOMS = BLOCKS.register("wisteria_blossoms",
            () -> new com.explorationremix.block.WisteriaBlossomsBlock(plant(MapColor.COLOR_PURPLE, SoundType.FLOWERING_AZALEA, 0).ignitedByLava(),
                    ERBlocks.WISTERIA_BLOSSOMS_PLANT_REF, ERParticles.WISTERIA_PETALS));
    public static final RegistryObject<Block> WISTERIA_BLOSSOMS_PLANT = BLOCKS.register("wisteria_blossoms_plant",
            () -> new com.explorationremix.block.WisteriaBlossomsBlock.Plant(plant(MapColor.COLOR_PURPLE, SoundType.FLOWERING_AZALEA, 0).ignitedByLava(),
                    ERBlocks.WISTERIA_BLOSSOMS_REF, ERParticles.WISTERIA_PETALS));
    public static final RegistryObject<Block> WHITE_WISTERIA_BLOSSOMS = BLOCKS.register("white_wisteria_blossoms",
            () -> new com.explorationremix.block.WisteriaBlossomsBlock(plant(MapColor.SNOW, SoundType.FLOWERING_AZALEA, 0).ignitedByLava(),
                    ERBlocks.WHITE_WISTERIA_BLOSSOMS_PLANT_REF, ERParticles.WHITE_WISTERIA_PETALS));
    public static final RegistryObject<Block> WHITE_WISTERIA_BLOSSOMS_PLANT = BLOCKS.register("white_wisteria_blossoms_plant",
            () -> new com.explorationremix.block.WisteriaBlossomsBlock.Plant(plant(MapColor.SNOW, SoundType.FLOWERING_AZALEA, 0).ignitedByLava(),
                    ERBlocks.WHITE_WISTERIA_BLOSSOMS_REF, ERParticles.WHITE_WISTERIA_PETALS));
    static {
        item("wisteria_blossoms", WISTERIA_BLOSSOMS);
        item("white_wisteria_blossoms", WHITE_WISTERIA_BLOSSOMS);
    }
    /**
     * Bracket fungus on old trunks in the dark and old-growth woods (Taran's card: pale cream under, grey-brown on top),
     * shelves you can stand on as the Ivory Root Cavern's are, without their glow.
     */
    public static final RegistryObject<Block> BRACKET_FUNGUS = block("bracket_fungus", () -> new ShelfFungusBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(0.4F).noOcclusion().sound(SoundType.FUNGUS)
                    .pushReaction(PushReaction.DESTROY).isValidSpawn((s, l, p, e) -> false).ignitedByLava(),
            net.minecraft.world.phys.shapes.Shapes.or(Block.box(4, 6, 6, 12, 9, 8), Block.box(2, 5, 8, 14, 9, 11),
                    Block.box(1, 5, 11, 15, 9, 16))));
    /** Pale glowcaps in the darkest woods, lit a soft light blue at night only (Taran's card). */
    public static final RegistryObject<Block> PALE_GLOWCAP = block("pale_glowcap",
            () -> new com.explorationremix.block.NightGlowcapBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.FUNGUS, 0)
                    .offsetType(BlockBehaviour.OffsetType.XZ), Block.box(3, 0, 3, 13, 8, 13)));
    /** Low patches of clover like vanilla's pink petals, in the Birch Glades and the lowland grass (Taran's card). */
    public static final RegistryObject<Block> CLOVER = block("clover", () -> new com.explorationremix.block.CloverBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).noCollission().sound(SoundType.PINK_PETALS).pushReaction(PushReaction.DESTROY)
                    .ignitedByLava()));

    public static final RegistryObject<Block> STEAM_VENT = block("steam_vent", () -> new com.explorationremix.block.SteamVentBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(1.5F, 6).sound(SoundType.BASALT).requiresCorrectToolForDrops()));
    public static final RegistryObject<Block> GOLDEN_SPRING_MAT = block("golden_spring_mat",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_YELLOW).strength(0.4F).sound(SoundType.MOSS)));
    public static final RegistryObject<Block> AMBER_SPRING_MAT = block("amber_spring_mat",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(0.4F).sound(SoundType.MOSS)));

    // =========================================================================================== the dry lands (biome overhaul, Phase 4, 0.42.0)
    /** The Salt Flats' white crust, cracked into polygons by its ridges. */
    public static final RegistryObject<Block> SALT_CRUST = block("salt_crust", () -> new Block(salt(MapColor.QUARTZ)));
    /** The smooth salt the brine leaves in the flats' lows and under their pools. */
    public static final RegistryObject<Block> SALT_PAN = block("salt_pan", () -> new Block(salt(MapColor.SNOW)));
    /** The crusts that ring some of the Salt Flats' pools: yellow next to the brine, orange outside it. */
    public static final RegistryObject<Block> YELLOW_SALT_CRUST = block("yellow_salt_crust", () -> new Block(salt(MapColor.COLOR_YELLOW)));
    public static final RegistryObject<Block> ORANGE_SALT_CRUST = block("orange_salt_crust", () -> new Block(salt(MapColor.COLOR_ORANGE)));
    public static final RegistryObject<Block> SEDGE = block("sedge",
            () -> new CavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XYZ)
                    .ignitedByLava(), Block.box(2, 0, 2, 14, 12, 14)));
    public static final RegistryObject<Block> TALL_SEDGE = tallBlock("tall_sedge",
            () -> new TallCavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).offsetType(BlockBehaviour.OffsetType.XZ).ignitedByLava(),
                    Block.box(2, 0, 2, 14, 16, 14), Block.box(2, 0, 2, 14, 13, 14)));
    /** A raft of dead reeds floating on the wetland's pools (its item is set on water, as a lily pad's is). */
    public static final RegistryObject<Block> FLOATING_REED_MAT = BLOCKS.register("floating_reed_mat",
            () -> new com.explorationremix.block.ReedMatBlock(BlockBehaviour.Properties.of().mapColor(MapColor.SAND).instabreak()
                    .sound(SoundType.GRASS).noOcclusion().pushReaction(PushReaction.DESTROY).ignitedByLava()));
    static { ITEMS.register("floating_reed_mat", () -> new PlaceOnWaterBlockItem(FLOATING_REED_MAT.get(), new Item.Properties())); }

    // The wet lands. A boat glides over duckweed, and the whole stand of cattails drops from its foot.
    public static final RegistryObject<Block> DUCKWEED = BLOCKS.register("duckweed",
            () -> new DuckweedBlock(plant(MapColor.PLANT, SoundType.GRASS, 0)));
    static { ITEMS.register("duckweed", () -> new PlaceOnWaterBlockItem(DUCKWEED.get(), new Item.Properties())); }
    public static final RegistryObject<Block> CATTAILS = block("cattails",
            () -> new SilverCattailsBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).offsetType(BlockBehaviour.OffsetType.XZ).ignitedByLava()));
    /** The knees a swamp cypress sends up round it (0.43.3), of the trees' own wood: they stack into one tapering spire. */
    public static final RegistryObject<Block> CYPRESS_KNEE = block("cypress_knee",
            () -> new CypressKneeBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(1.0F).sound(SoundType.WOOD)
                    .noOcclusion().pushReaction(PushReaction.DESTROY).ignitedByLava()));
    public static final RegistryObject<Block> HANGING_MOSS = BLOCKS.register("hanging_moss",
            () -> new CanopyVineBlock(plant(MapColor.PLANT, SoundType.HANGING_ROOTS, 0), ERBlocks.HANGING_MOSS_PLANT_REF));
    public static final RegistryObject<Block> HANGING_MOSS_PLANT = BLOCKS.register("hanging_moss_plant",
            () -> new HangingMossPlantBlock(plant(MapColor.PLANT, SoundType.HANGING_ROOTS, 0), ERBlocks.HANGING_MOSS_REF));

    /** The jungles' tree ferns (0.44.0): a crown of arching fronds, by itself on the ground or lifted on a slim fibrous stem. */
    public static final RegistryObject<Block> TREE_FERN = block("tree_fern",
            () -> new TreeFernBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PLANT).instabreak().sound(SoundType.AZALEA_LEAVES)
                    .noOcclusion().dynamicShape().offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).ignitedByLava()));
    public static final RegistryObject<Block> TREE_FERN_STEM = BLOCKS.register("tree_fern_stem",
            () -> new TreeFernStemBlock(BlockBehaviour.Properties.of().mapColor(MapColor.PODZOL).strength(0.8F).sound(SoundType.MANGROVE_ROOTS)
                    .noOcclusion().dynamicShape().offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY).ignitedByLava()));
    /** The ferns hanging down the wet ravines' walls (0.44.0), green, and an item of their own, unlike the rifts' silver ones. */
    public static final RegistryObject<Block> WALL_FERN = block("wall_fern",
            () -> new HangingFernBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).ignitedByLava(), Block.box(1, 0, 8, 15, 14, 16)));

    /** The Glowcap Isles' giant glowcaps (0.44.1): their caps, lit a soft light blue at night only and bouncy, and their stems. */
    public static final RegistryObject<Block> GIANT_GLOWCAP = block("giant_glowcap", () -> new GiantGlowcapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.4F).sound(SoundType.SLIME_BLOCK).ignitedByLava()
                    .isValidSpawn((s, l, p, e) -> false)));
    public static final RegistryObject<Block> GIANT_GLOWCAP_STEM = block("giant_glowcap_stem", () -> new RotatedPillarBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOL).strength(0.4F).sound(SoundType.STEM).ignitedByLava()));
    /** The fens' cottongrass (0.44.1). */
    public static final RegistryObject<Block> COTTONGRASS = block("cottongrass",
            () -> new CavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XYZ)
                    .ignitedByLava(), Block.box(2, 0, 2, 14, 14, 14)));

    // =========================================================================================== the coasts (biome overhaul, Phase 6, 0.45.0)
    /** The white cliffs' rock, as soft as calcite. */
    public static final RegistryObject<Block> CHALK = block("chalk", () -> new Block(chalk()));
    /** Chalk with a seam of dark flint in it, in broken bands along the cliffs: it gives its flint to a pickaxe. */
    public static final RegistryObject<Block> FLINTY_CHALK = block("flinty_chalk", () -> new Block(chalk()));
    /** The beaches' own grass: pale stiff tufts that stand in the sand, and the tall drifts of it that hold the dunes. */
    public static final RegistryObject<Block> BEACH_GRASS = block("beach_grass",
            () -> new CavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XYZ)
                    .ignitedByLava(), Block.box(2, 0, 2, 14, 12, 14)));
    public static final RegistryObject<Block> TALL_BEACH_GRASS = tallBlock("tall_beach_grass",
            () -> new TallCavePlantBlock(plant(MapColor.PLANT, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XZ).ignitedByLava(),
                    Block.box(2, 0, 2, 14, 16, 14), Block.box(2, 0, 2, 14, 13, 14)));
    /** Low cushions of pink sea thrift on the cliffs' tops and ledges. */
    public static final RegistryObject<Block> SEA_THRIFT = block("sea_thrift",
            () -> new CavePlantBlock(plant(MapColor.COLOR_PINK, SoundType.GRASS, 0).offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(3, 0, 3, 13, 9, 13)));

    /** Stones the sea has rolled round, in banks along the beaches (0.45.0): it falls, digs and drops as gravel does. */
    public static final RegistryObject<Block> SHINGLE = block("shingle", () -> new SandBlock(0x99A3AB, shingle()));
    /** Its slab, Terrain Slabs' own falling slab where that mod is there, which lays it on the banks' steps. */
    public static final RegistryObject<Block> SHINGLE_SLAB = block("shingle_slab", () -> NetherGravelSlabBlock.create(SHINGLE, ERBlocks::shingle));

    private static BlockBehaviour.Properties shingle() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.CLAY).instrument(NoteBlockInstrument.SNARE).strength(0.6F).sound(SoundType.GRAVEL);
    }

    private static BlockBehaviour.Properties chalk() {
        return BlockBehaviour.Properties.of().mapColor(MapColor.SNOW).strength(0.75F).sound(SoundType.CALCITE).requiresCorrectToolForDrops();
    }

    // Vine tips and bodies point at each other, so they look each other up when first needed.
    private static final Supplier<Block> BLUE_GLOW_VINES_REF = () -> BLUE_GLOW_VINES.get();
    private static final Supplier<Block> BLUE_GLOW_VINES_PLANT_REF = () -> BLUE_GLOW_VINES_PLANT.get();
    // vegetation rework, part A
    private static final Supplier<Block> HANGING_MOSS_REF = () -> HANGING_MOSS.get();
    private static final Supplier<Block> HANGING_MOSS_PLANT_REF = () -> HANGING_MOSS_PLANT.get();
    private static final Supplier<Block> WEEPING_IVY_REF = () -> WEEPING_IVY.get();
    private static final Supplier<Block> WEEPING_IVY_PLANT_REF = () -> WEEPING_IVY_PLANT.get();
    private static final Supplier<Block> SILVER_FROND_REF = () -> SILVER_FROND.get();
    private static final Supplier<Block> SILVER_FROND_PLANT_REF = () -> SILVER_FROND_PLANT.get();
    private static final Supplier<Block> GOLD_THREADS_REF = () -> GOLD_THREADS.get();
    private static final Supplier<Block> GOLD_THREADS_PLANT_REF = () -> GOLD_THREADS_PLANT.get();
    // Upper Caves rework
    private static final Supplier<Block> FROSTBERRY_VINE_REF = () -> FROSTBERRY_VINE.get();
    private static final Supplier<Block> FROSTBERRY_VINE_PLANT_REF = () -> FROSTBERRY_VINE_PLANT.get();
    private static final Supplier<Block> TRAILING_GRASS_REF = () -> TRAILING_GRASS.get();
    private static final Supplier<Block> TRAILING_GRASS_PLANT_REF = () -> TRAILING_GRASS_PLANT.get();
    // 0.14.3: lantern roots
    private static final Supplier<Block> LANTERN_ROOTS_REF = () -> LANTERN_ROOTS.get();
    private static final Supplier<Block> LANTERN_ROOTS_PLANT_REF = () -> LANTERN_ROOTS_PLANT.get();
    private static final Supplier<Block> JELLYFISH_STRANDS_REF = () -> JELLYFISH_STRANDS.get();
    private static final Supplier<Block> JELLYFISH_STRANDS_PLANT_REF = () -> JELLYFISH_STRANDS_PLANT.get();
    // 0.39.9: wisteria's blossoms
    private static final Supplier<Block> WISTERIA_BLOSSOMS_REF = () -> WISTERIA_BLOSSOMS.get();
    private static final Supplier<Block> WISTERIA_BLOSSOMS_PLANT_REF = () -> WISTERIA_BLOSSOMS_PLANT.get();
    private static final Supplier<Block> WHITE_WISTERIA_BLOSSOMS_REF = () -> WHITE_WISTERIA_BLOSSOMS.get();
    private static final Supplier<Block> WHITE_WISTERIA_BLOSSOMS_PLANT_REF = () -> WHITE_WISTERIA_BLOSSOMS_PLANT.get();

    // Only the vine tips have items, like vanilla's weeping vines.
    static {
        item("blue_glow_vines", BLUE_GLOW_VINES);
        // vegetation rework, part A
        item("weeping_ivy", WEEPING_IVY);
        item("hanging_moss", HANGING_MOSS);
        item("silver_frond", SILVER_FROND);
        item("gold_threads", GOLD_THREADS);
        // Upper Caves rework
        item("frostberry_vine", FROSTBERRY_VINE);
        item("trailing_grass", TRAILING_GRASS);
    }

    /** A Mossback's den (creature.MossbackDen): trampled moss and gnawed bone on a den gate's landing. Drops nothing. */
    public static final RegistryObject<Block> MOSSBACK_DEN = block("mossback_den", () -> new com.explorationremix.creature.MossbackDen(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.6F).sound(SoundType.MOSS_CARPET).noLootTable()
                    .pushReaction(PushReaction.BLOCK)));
    // ---------------------------------------------------------------------------------- a den's look (0.28.6)
    // Taran: "Can you improve the look of Mossback dens?" Both laid by DenLairFeature round each den (world.feature.DenLair
    // plans where): the nest of bedding with a scoop for each lizard and its rim of heaped moss. The den's own litter drops
    // nothing. (0.32.4 took out the bone scraps, the bone heap, the spore stalks, the claw marks and the shed skins for a
    // few vanilla bone blocks, Taran: "Scatter a few bone blocks instead."; old worlds' go quietly, ERRemaps.)
    /** The nest's bedding: four looks of moss and the same four of frost moss, thin litter with faint glowing specks. */
    public static final RegistryObject<Block> MOSSBACK_NEST = block("mossback_nest", () -> new DenLitterBlock.Nest(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).replaceable().noCollission().noOcclusion().strength(0.1F)
                    .sound(SoundType.MOSS_CARPET).noLootTable().pushReaction(PushReaction.DESTROY)));
    /** The rim of heaped moss round a nest, in layers like snow; a moss carpet from it. */
    public static final RegistryObject<Block> MOSS_HEAP = block("moss_heap", () -> new HeapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.1F).sound(SoundType.MOSS).pushReaction(PushReaction.DESTROY)));
    /** And a frost family's, of frost moss. */
    public static final RegistryObject<Block> FROST_MOSS_HEAP = block("frost_moss_heap", () -> new HeapBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_LIGHT_BLUE).strength(0.1F).sound(SoundType.MOSS).pushReaction(PushReaction.DESTROY)));

    // =========================================================================================== Deep Gardens round 2
    // The vent field, the Deep Gardens' caves from y -289 to -480 (world.terrain.GardensVentField). Taran's pick for its
    // rock (deepslate caves, black vents): the cave walls are vanilla deepslate, the vents and spires vanilla blackstone
    // since round 3 (they were vent rock and live vent rock before), and the dripstone is black dripstone, so the neon
    // glow stands out on black. The neon blocks come in the four neon colours (Neon: magenta, violet, lime, light blue;
    // lime only near the ways down) and draw their glowing pixels at full brightness over rock lit by the world; those on
    // the vents draw their neon over vanilla's blackstone. Nothing here is warm, cyan or teal.
    /**
     * Vanilla's dripstone block in near-black: the vent field's hanging cones and the skin over much of its cave walls,
     * floors and ceilings (round 3), banded like vanilla's. It breaks and sounds like vanilla's dripstone block.
     */
    public static final RegistryObject<Block> BLACK_DRIPSTONE = block("black_dripstone", () -> new Block(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops()
                    .sound(SoundType.DRIPSTONE_BLOCK).strength(1.5F, 1.0F)));
    /**
     * Vanilla's pointed dripstone in black dripstone (round 3): stalactites and stalagmites that stack, fall and hurt as
     * vanilla's do but never grow or drip, the vent field being dry (PointedBlackDripstoneBlock). Vanilla's properties
     * but its map colour and its random ticks.
     */
    public static final RegistryObject<Block> POINTED_BLACK_DRIPSTONE = block("pointed_black_dripstone", () -> new PointedBlackDripstoneBlock(
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).forceSolidOn().instrument(NoteBlockInstrument.BASEDRUM).noOcclusion()
                    .sound(SoundType.POINTED_DRIPSTONE).strength(1.5F, 3.0F).dynamicShape().offsetType(BlockBehaviour.OffsetType.XZ)
                    .pushReaction(PushReaction.DESTROY).isRedstoneConductor((s, l, p) -> false)));
    /** The giant mushrooms' stem, pale lavender-white. No light. */
    public static final RegistryObject<Block> PALE_STEM = block("pale_stem", () -> new Block(mushroomBlock().mapColor(MapColor.WOOL)));
    /**
     * A glowing living film over the deepslate of the cave floors, like nylium: vanilla's deepslate with the film drawn
     * over it (round 3), so a patch fades into the floor round it. It breaks and sounds like deepslate.
     */
    public static final RegistryObject<Block> GLOW_MAT = block("glow_mat", () -> new NeonBlock(onDeepslate().mapColor(ERBlocks::neonMap).lightLevel(s -> 9)));
    /** The glow mat's sparser film, on the outer ring of a patch where it thins out into the bare floor (round 3). */
    public static final RegistryObject<Block> THIN_GLOW_MAT = block("thin_glow_mat", () -> new NeonBlock(onDeepslate().mapColor(ERBlocks::neonMap).lightLevel(s -> 6)));
    /** The giant mushrooms' cap, neon all over with darker specks. */
    public static final RegistryObject<Block> GLOW_CAP = block("glow_cap", () -> new GlowCapBlock(mushroomBlock().mapColor(ERBlocks::neonMap)));
    /**
     * The bright mineral rim of a live vent's mouth: crystalline neon crust on blackstone, the brightest of the set. Silent
     * since 0.28.1 (Taran: "remove the vent hissing noises in vents"); from 0.20.9 it hissed and simmered up close.
     */
    public static final RegistryObject<Block> VENT_CROWN = block("vent_crown", () -> new NeonBlock(onBlackstone().mapColor(ERBlocks::neonMap).lightLevel(s -> 15)));
    /**
     * Vent beads (the spire tip until round 3): rounded neon mineral knobs on blackstone, on every face (0.19.4's
     * knobs, back in round 4). They cap the small live spires, mix with the crown over a live vent's top and run down its
     * walls in streaks, outside and inside (round 4: they took the places of den fissure, vent glow and throat vein).
     */
    public static final RegistryObject<Block> VENT_BEADS = block("vent_beads", () -> new NeonBlock(onBlackstone().mapColor(ERBlocks::neonMap).lightLevel(s -> 11)));
    /** A faint crust on the dry rock at the edge of the crude oil seeps: a dim light blue film, light blue only. */
    public static final RegistryObject<Block> SEEP_CRUST = block("seep_crust", () -> new Block(ventRock().mapColor(MapColor.COLOR_BLACK).lightLevel(s -> 5)));

    // =========================================================================================== Deep Gardens plant life
    // 0.20.2 (Taran, 2026-11-20: "Can you add some atmospheric grass and plant life to the Deep Gardens?"): grown by the
    // vent field's dressing (world.terrain.GardensDress.plants), in its neon on black. None gives light (card pick:
    // "Glowing parts, no extra light"): only the glow overlays shine, so the mats and vents stay the layer's lights.
    // The grass and the small mushrooms let a spore drift up now and then (card pick: "A few rising motes"): one
    // animateTick in the number given (a block within 16 of the player gets about one a second).
    /** Filament grass (card picks: "Dark blades, glowing tips", the mat's colour): the short tufts at a meadow's edge. */
    public static final RegistryObject<Block> FILAMENT_TUFT = block("filament_tuft",
            () -> new NeonPlantBlock(grass(), Block.box(2, 0, 2, 14, 7, 14), 0));
    public static final RegistryObject<Block> FILAMENT_GRASS = block("filament_grass",
            () -> new NeonPlantBlock(grass(), Block.box(2, 0, 2, 14, 13, 14), 90));
    /** The knee-high drifts in a meadow's heart. */
    public static final RegistryObject<Block> TALL_FILAMENT_GRASS = tallBlock("tall_filament_grass",
            () -> new TallNeonPlantBlock(grass().offsetType(BlockBehaviour.OffsetType.XZ), Block.box(2, 0, 2, 14, 16, 14),
                    Block.box(2, 0, 2, 14, 14, 14), 45));
    /** The stubble a stilt mantis leaves (card pick: "Crops it short, it regrows"). No item, no drop. */
    public static final RegistryObject<Block> GRAZED_FILAMENT_GRASS = BLOCKS.register("grazed_filament_grass",
            () -> new GrazedGrassBlock(grass().randomTicks(), Block.box(2, 0, 2, 14, 5, 14)));
    /** Tube worms round the live vents, in the vent's colour (card pick: "Yes, they pull in as you near"). */
    public static final RegistryObject<Block> TUBE_WORMS = BLOCKS.register("tube_worms", () -> new TubeWormsBlock(
            worms().offsetType(BlockBehaviour.OffsetType.XZ)));
    /** 0.20.6: tube worms on a vent's steep wall, their tubes curving up (card pick: "Lower half, on ledges and walls"). */
    public static final RegistryObject<Block> WALL_TUBE_WORMS = BLOCKS.register("wall_tube_worms", () -> new WallTubeWormsBlock(worms()));
    // one item for both, as a torch's: against a wall it places the wall's worms
    static {
        ITEMS.register("tube_worms", () -> new StandingAndWallBlockItem(TUBE_WORMS.get(), WALL_TUBE_WORMS.get(), new Item.Properties(), Direction.DOWN));
    }
    /**
     * Silk threads beaded with light blue lights, hanging in the dark halls (card pick: "Light blue, in the dark halls"),
     * since 0.48.2 also from the glowworms that spin them.
     */
    public static final RegistryObject<Block> GLOWWORM_THREADS = BLOCKS.register("glowworm_threads",
            () -> new GlowwormThreadsBlock(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.HANGING_ROOTS, 0), ERBlocks.GLOWWORM_THREADS_PLANT_REF));
    public static final RegistryObject<Block> GLOWWORM_THREADS_PLANT = BLOCKS.register("glowworm_threads_plant",
            () -> new GlowwormThreadsBlock.Plant(plant(MapColor.COLOR_LIGHT_BLUE, SoundType.HANGING_ROOTS, 0), ERBlocks.GLOWWORM_THREADS_REF));
    static { item("glowworm_threads", GLOWWORM_THREADS); }
    /** Slender dark reeds along the oil seeps, their heads beaded faint light blue (card pick: "Dark reeds, light blue tips"). */
    public static final RegistryObject<Block> SEEP_REEDS = block("seep_reeds",
            () -> new CavePlantBlock(plant(MapColor.COLOR_BLACK, SoundType.GRASS, 0).replaceable().offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(3, 0, 3, 13, 15, 13)));
    public static final RegistryObject<Block> TALL_SEEP_REEDS = tallBlock("tall_seep_reeds",
            () -> new TallCavePlantBlock(plant(MapColor.COLOR_BLACK, SoundType.GRASS, 0).offsetType(BlockBehaviour.OffsetType.XZ),
                    Block.box(3, 0, 3, 13, 16, 13), Block.box(3, 0, 3, 13, 15, 13)));
    /** Small mushrooms in their giant's colour round its stem (card pick: "Clusters round their stems"). */
    public static final RegistryObject<Block> NEON_MUSHROOMS = block("neon_mushrooms",
            () -> new NeonMushroomsBlock(BlockBehaviour.Properties.of().mapColor(ERBlocks::neonMap).noCollission().instabreak()
                    .sound(SoundType.FUNGUS).offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.DESTROY), 120));
    private static final Supplier<Block> GLOWWORM_THREADS_REF = () -> GLOWWORM_THREADS.get();
    private static final Supplier<Block> GLOWWORM_THREADS_PLANT_REF = () -> GLOWWORM_THREADS_PLANT.get();

    public static final RegistryObject<CreativeModeTab> TAB = TABS.register("main", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup." + ExplorationRemix.MOD_ID))
            .icon(() -> new ItemStack(LANTERN_FUNGUS.get()))
            // a neon block's item once in each colour (it places the colour its BlockStateTag names); the plants of the
            // vent field too (0.20.2), and the Chimney Spider Spine in each spider's colour (0.29.1)
            .displayItems((params, out) -> ITEMS.getEntries().forEach(i -> {
                if (i.get() instanceof BlockItem b && b.getBlock().defaultBlockState().hasProperty(NeonBlock.NEON)) {
                    for (Neon n : Neon.values()) out.accept(NeonBlock.stack(b, n));
                } else if (i.get() instanceof LurkerSpineItem spine) {
                    for (Neon n : Neon.values()) out.accept(LurkerSpineItem.stack(spine, n));
                } else {
                    out.accept(i.get());
                }
            }))
            .build());

    /** The vent field's rock, like deepslate a little harder: it takes a pickaxe (any) to get it back. */
    private static BlockBehaviour.Properties ventRock() {
        return BlockBehaviour.Properties.of().instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(3.5F, 6.0F)
                .sound(SoundType.DEEPSLATE);
    }

    /** A film drawn over vanilla's deepslate (the glow mats): it breaks and sounds like deepslate. */
    private static BlockBehaviour.Properties onDeepslate() {
        return BlockBehaviour.Properties.of().instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(3.0F, 6.0F)
                .sound(SoundType.DEEPSLATE);
    }

    /** A neon block drawn over vanilla's blackstone (on the vents and spires): it breaks and sounds like blackstone. */
    private static BlockBehaviour.Properties onBlackstone() {
        return BlockBehaviour.Properties.of().instrument(NoteBlockInstrument.BASEDRUM).requiresCorrectToolForDrops().strength(1.5F, 6.0F)
                .sound(SoundType.STONE);
    }

    /** A block of a giant mushroom, like vanilla's mushroom blocks: soft, cut fastest with an axe, and it burns. */
    private static BlockBehaviour.Properties mushroomBlock() {
        return BlockBehaviour.Properties.of().instrument(NoteBlockInstrument.BASS).strength(0.2F).sound(SoundType.WOOD).ignitedByLava();
    }

    /** A neon block shows its colour on maps. */
    private static MapColor neonMap(BlockState state) { return state.getValue(NeonBlock.NEON).mapColor; }

    /**
     * The vent field's filament grass (0.20.2): like vanilla's grass, walked through, broken with a punch, placed over,
     * set a little off the block's centre; its colour on maps the neon's.
     */
    private static BlockBehaviour.Properties grass() {
        return BlockBehaviour.Properties.of().mapColor(ERBlocks::neonMap).noCollission().instabreak().sound(SoundType.GRASS).replaceable()
                .offsetType(BlockBehaviour.OffsetType.XYZ).pushReaction(PushReaction.DESTROY);
    }

    /** Tube worms (0.20.2; on walls too since 0.20.6): walked through, broken with a punch, wet underfoot. */
    private static BlockBehaviour.Properties worms() {
        return BlockBehaviour.Properties.of().mapColor(ERBlocks::neonMap).noCollission().instabreak().sound(SoundType.WET_GRASS)
                .pushReaction(PushReaction.DESTROY);
    }

    /** Salt: brittle as calcite, dug with a pickaxe or by hand. */
    private static BlockBehaviour.Properties salt(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(0.8F).sound(SoundType.CALCITE);
    }

    /** A small plant you walk through and break with a punch. */
    private static BlockBehaviour.Properties plant(MapColor color, SoundType sound, int light) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(color).noCollission().instabreak().sound(sound)
                .pushReaction(PushReaction.DESTROY);
        return light > 0 ? p.lightLevel(s -> light) : p;
    }

    /** Leaves as vanilla's (its Blocks.leaves): they decay, let light through, hold no mob but an ocelot or a parrot. */
    private static BlockBehaviour.Properties leaves(MapColor color) {
        return BlockBehaviour.Properties.of().mapColor(color).strength(0.2F).randomTicks().sound(SoundType.CHERRY_LEAVES).noOcclusion()
                .isValidSpawn((s, l, p, e) -> e == net.minecraft.world.entity.EntityType.OCELOT || e == net.minecraft.world.entity.EntityType.PARROT)
                .isSuffocating((s, l, p) -> false).isViewBlocking((s, l, p) -> false).ignitedByLava()
                .pushReaction(PushReaction.DESTROY).isRedstoneConductor((s, l, p) -> false);
    }

    /** A flower: a plant set a little off the block's centre, like vanilla's, that burns. */
    private static BlockBehaviour.Properties flower(MapColor color, int light) {
        return plant(color, SoundType.GRASS, light).offsetType(BlockBehaviour.OffsetType.XZ).ignitedByLava();
    }

    /** A sapphire crystal, as amethyst's of its size but for its light and colour. */
    private static BlockBehaviour.Properties crystal(SoundType sound, int light) {
        return BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLUE).forceSolidOn().noOcclusion().sound(sound).strength(1.5F)
                .lightLevel(s -> light).pushReaction(PushReaction.DESTROY);
    }

    /** A selenite crystal: as soft as gypsum, so a hand breaks it off, and it keeps whole. */
    private static BlockBehaviour.Properties selenite(SoundType sound, int light) {
        return crystal(sound, light).mapColor(MapColor.QUARTZ).strength(0.4F);
    }

    /** A sheet of lichen or ivy over the rock (a GlowLichenBlock), giving light only where it covers a face. */
    private static BlockBehaviour.Properties lichen(MapColor color, SoundType sound, int light) {
        BlockBehaviour.Properties p = BlockBehaviour.Properties.of().mapColor(color).replaceable().noCollission().strength(0.2F).sound(sound)
                .pushReaction(PushReaction.DESTROY);
        return light > 0 ? p.lightLevel(GlowLichenBlock.emission(light)) : p;
    }

    static RegistryObject<Block> block(String name, Supplier<Block> supplier) {
        RegistryObject<Block> ro = BLOCKS.register(name, supplier);
        item(name, ro);
        return ro;
    }

    /** A two-block plant, whose item places both halves. */
    static RegistryObject<Block> tallBlock(String name, Supplier<Block> supplier) {
        RegistryObject<Block> ro = BLOCKS.register(name, supplier);
        ITEMS.register(name, () -> new DoubleHighBlockItem(ro.get(), new Item.Properties()));
        return ro;
    }

    private static void item(String name, RegistryObject<Block> block) {
        ITEMS.register(name, () -> new BlockItem(block.get(), new Item.Properties()));
    }
}
