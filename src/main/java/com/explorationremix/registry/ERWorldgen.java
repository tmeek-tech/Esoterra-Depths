package com.explorationremix.registry;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.feature.BiomeAroundFilter;
import com.explorationremix.world.feature.BigLilyPadsFeature;
import com.explorationremix.world.feature.BuddingCrystalsFeature;
import com.explorationremix.world.feature.CaveBatsFeature;
import com.explorationremix.world.feature.CeilingRootsFeature;
import com.explorationremix.world.feature.ClimbVinesFeature;
import com.explorationremix.world.feature.ColumnClusterFeature;
import com.explorationremix.world.feature.DaylightShaftFeature;
import com.explorationremix.world.feature.DeadCoralPatchFeature;
import com.explorationremix.world.feature.DenLairFeature;
import com.explorationremix.world.feature.MossbackGroundsFeature;
import com.explorationremix.world.feature.FallSitesPlacement;
import com.explorationremix.world.feature.FallbackStateProvider;
import com.explorationremix.world.feature.FloorLavaFeature;
import com.explorationremix.world.feature.GalleriesNoGoldFeature;
import com.explorationremix.world.feature.GalleriesRuinsFeature;
import com.explorationremix.world.feature.FluidFallFeature;
import com.explorationremix.world.feature.FrozenWaterFeature;
import com.explorationremix.world.feature.GiantSpikeFeature;
import com.explorationremix.world.feature.ElementCavesFeature;
import com.explorationremix.world.feature.GlowGardensFeature;
import com.explorationremix.world.feature.GrottoIceFilter;
import com.explorationremix.world.feature.IceColumnsFeature;
import com.explorationremix.world.feature.IceCrustFeature;
import com.explorationremix.world.feature.JellyCapFeature;
import com.explorationremix.world.feature.JoinDeadEndsFeature;
import com.explorationremix.world.feature.JunctionsPlacement;
import com.explorationremix.world.feature.LavaPocketsFeature;
import com.explorationremix.world.feature.LayerHeight;
import com.explorationremix.world.feature.LayerRangePlacement;
import com.explorationremix.world.feature.MixStateProvider;
import com.explorationremix.world.feature.OpenSpanPlacement;
import com.explorationremix.world.feature.OpenWayFeature;
import com.explorationremix.world.feature.PitTraitFilter;
import com.explorationremix.world.feature.RiftBridgeFilter;
import com.explorationremix.world.feature.PlannedUpperFilter;
import com.explorationremix.world.feature.PointedPatchFeature;
import com.explorationremix.world.feature.RiftBandPlacement;
import com.explorationremix.world.feature.RootHairsFeature;
import com.explorationremix.world.feature.RootvaultsLookFilter;
import com.explorationremix.world.feature.RootvaultsOpeningsPlacement;
import com.explorationremix.world.feature.ShelfVinesFeature;
import com.explorationremix.world.feature.PondSpillFeature;
import com.explorationremix.world.feature.CattailBedsFeature;
import com.explorationremix.world.feature.SkeinsFeature;
import com.explorationremix.world.feature.SplitPatchFeature;
import com.explorationremix.world.feature.StiltMantisesFeature;
import com.explorationremix.world.feature.ChimneyLurkersFeature;
import com.explorationremix.world.feature.FirefliesFeature;
import com.explorationremix.world.feature.OutOfSightFilter;
import com.explorationremix.world.feature.LeafFrostFeature;
import com.explorationremix.world.feature.SurfaceAttachFeature;
import com.explorationremix.world.feature.TerracePoolsFeature;
import com.explorationremix.world.feature.UnderTreesPlacement;
import com.explorationremix.world.feature.VeridiumSpreadFeature;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProviderType;
import net.minecraft.world.level.levelgen.heightproviders.HeightProviderType;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The mod's world generation types. The features themselves are configured in the datapack (tools/gen_data.py). */
public final class ERWorldgen {
    public static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(ForgeRegistries.FEATURES, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<PlacementModifierType<?>> PLACEMENT_TYPES = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<BlockStateProviderType<?>> STATE_PROVIDERS = DeferredRegister.create(Registries.BLOCK_STATE_PROVIDER_TYPE, ExplorationRemix.MOD_ID);
    public static final DeferredRegister<HeightProviderType<?>> HEIGHT_PROVIDERS = DeferredRegister.create(Registries.HEIGHT_PROVIDER_TYPE, ExplorationRemix.MOD_ID);
    /** 0.39.9 (biome overhaul, Phase 2): what grows on the tree builder's trees. */
    public static final DeferredRegister<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<?>> TREE_DECORATORS =
            DeferredRegister.create(Registries.TREE_DECORATOR_TYPE, ExplorationRemix.MOD_ID);

    private ERWorldgen() {}

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> OPEN_WAY = FEATURES.register("open_way", () -> new OpenWayFeature(NoneFeatureConfiguration.CODEC));
    /** The biome overhaul's tree builder (0.39.8): trees that lean, bend and fork, with branches, crowns and roots. */
    public static final RegistryObject<Feature<com.explorationremix.world.surface.tree.TreeConfig>> TREE = FEATURES.register("tree",
            () -> new com.explorationremix.world.surface.tree.TreeBuilderFeature(com.explorationremix.world.surface.tree.TreeConfig.CODEC));
    // 0.39.9 (biome overhaul, Phase 2): the temperate lands' ground and trees (world.surface.land, world.surface.tree)
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<com.explorationremix.world.surface.tree.BracketFungusDecorator>>
            BRACKET_FUNGUS_DECORATOR = TREE_DECORATORS.register("bracket_fungus",
            () -> new net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<>(com.explorationremix.world.surface.tree.BracketFungusDecorator.CODEC));
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<com.explorationremix.world.surface.tree.HangingBlossomsDecorator>>
            HANGING_BLOSSOMS_DECORATOR = TREE_DECORATORS.register("hanging_blossoms",
            () -> new net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<>(com.explorationremix.world.surface.tree.HangingBlossomsDecorator.CODEC));
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<com.explorationremix.world.surface.tree.ClimbingWisteriaDecorator>>
            CLIMBING_WISTERIA_DECORATOR = TREE_DECORATORS.register("climbing_wisteria",
            () -> new net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<>(com.explorationremix.world.surface.tree.ClimbingWisteriaDecorator.CODEC));
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.LeafLitterFeature.Config>> LEAF_LITTER = FEATURES.register("leaf_litter",
            () -> new com.explorationremix.world.surface.land.LeafLitterFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.FallenLogFeature.Config>> FALLEN_LOG = FEATURES.register("fallen_log",
            () -> new com.explorationremix.world.surface.land.FallenLogFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.DeadWoodFeature.Config>> DEAD_WOOD = FEATURES.register("dead_wood",
            () -> new com.explorationremix.world.surface.land.DeadWoodFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.BoulderFeature.Config>> BOULDER = FEATURES.register("boulder",
            () -> new com.explorationremix.world.surface.land.BoulderFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.RootKnollFeature.Config>> ROOT_KNOLL = FEATURES.register("root_knoll",
            () -> new com.explorationremix.world.surface.land.RootKnollFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.KarstPavementFeature.Config>> KARST_PAVEMENT = FEATURES.register("karst_pavement",
            () -> new com.explorationremix.world.surface.land.KarstPavementFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CalciteTerracesFeature.Config>> CALCITE_TERRACES = FEATURES.register("calcite_terraces",
            () -> new com.explorationremix.world.surface.land.CalciteTerracesFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.ColdGroundFeature.Config>> COLD_GROUND = FEATURES.register("cold_ground",
            () -> new com.explorationremix.world.surface.land.ColdGroundFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.MountainPoolFeature.Config>> MOUNTAIN_POOL = FEATURES.register("mountain_pool",
            () -> new com.explorationremix.world.surface.land.MountainPoolFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.MountainRockFeature.Config>> MOUNTAIN_ROCK = FEATURES.register("mountain_rock",
            () -> new com.explorationremix.world.surface.land.MountainRockFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.SteepGroundFeature.Config>> STEEP_GROUND = FEATURES.register("steep_ground",
            () -> new com.explorationremix.world.surface.land.SteepGroundFeature());
    // 0.42.0 (biome overhaul, Phase 4): the dry lands' ground (dunes, rocky pavement, salt flats, oasis turf, the Lone
    // Monoliths), their pools, loose flint on the badlands, and the pods under a palm's crown
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.DryGroundFeature.Config>> DRY_GROUND = FEATURES.register("dry_ground",
            () -> new com.explorationremix.world.surface.land.DryGroundFeature());
    public static final RegistryObject<Feature<net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration>> WATERHOLE = FEATURES.register("waterhole",
            () -> new com.explorationremix.world.surface.land.WaterholeFeature());
    public static final RegistryObject<Feature<net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration>> MARSH_EDGE = FEATURES.register("marsh_edge",
            () -> new com.explorationremix.world.surface.land.MarshEdgeFeature());
    // 0.44.0 (biome overhaul, Phase 5): the jungles' ravines with their streams, and their crags of veridium
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.FernGullyFeature.Config>> FERN_GULLIES = FEATURES.register("fern_gullies",
            () -> new com.explorationremix.world.surface.land.FernGullyFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.VeridiumCragFeature.Config>> VERIDIUM_CRAGS = FEATURES.register("veridium_crags",
            () -> new com.explorationremix.world.surface.land.VeridiumCragFeature());
    // 0.44.1: the ground of the fens, the open swamp and the Glowcap Isles, and the giant mushrooms
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.WetLandFeature.Config>> WET_LAND = FEATURES.register("wet_land",
            () -> new com.explorationremix.world.surface.land.WetLandFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.GiantMushroomFeature.Config>> GIANT_MUSHROOM = FEATURES.register("giant_mushroom",
            () -> new com.explorationremix.world.surface.land.GiantMushroomFeature());
    /** 0.46.0: one land's ground running over into the next in patches: sand, red sand, snow. */
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.LandBlendFeature.Config>> LAND_BLEND = FEATURES.register("land_blend",
            () -> new com.explorationremix.world.surface.land.LandBlendFeature());
    /** 0.50.8: how the wind has laid the dry lands' sand, in slopes and in red sheets over the badlands; and its thin layers, laid last of all. */
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.BlownSandFeature.Config>> BLOWN_SAND = FEATURES.register("blown_sand",
            () -> new com.explorationremix.world.surface.land.BlownSandFeature());
    public static final RegistryObject<Feature<net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration>> FINE_SAND = FEATURES.register("fine_sand",
            () -> new com.explorationremix.world.surface.land.FineSandFeature());
    // 0.45.0 (biome overhaul, Phase 6): the ground along the sea, cliffs, stacks, dunes and banks of gravel
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CoastGroundFeature.Config>> COAST_GROUND = FEATURES.register("coast_ground",
            () -> new com.explorationremix.world.surface.land.CoastGroundFeature());
    /** 0.45.0: and what grows low on it, beach grass, thrift, heather and flowers in drifts. */
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CoastGroundFeature.Config>> COAST_PLANTS = FEATURES.register("coast_plants",
            () -> new com.explorationremix.world.surface.land.CoastPlantsFeature());
    /** 0.45.1: the ground under the rivers and the seas, bars, reed shelves, reefs and atolls; and what grows on it. */
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.WaterGroundFeature.Config>> WATER_GROUND = FEATURES.register("water_ground",
            () -> new com.explorationremix.world.surface.land.WaterGroundFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.WaterGroundFeature.Config>> WATER_PLANTS = FEATURES.register("water_plants",
            () -> new com.explorationremix.world.surface.land.WaterPlantsFeature());
    /** 0.43.3: moss grown over a cypress's trunk and along its limbs. */
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<com.explorationremix.world.surface.tree.MossCoverDecorator>>
            MOSS_COVER_DECORATOR = TREE_DECORATORS.register("moss_cover",
            () -> new net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<>(com.explorationremix.world.surface.tree.MossCoverDecorator.CODEC));
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.SurfaceFlintFeature.Config>> SURFACE_FLINT = FEATURES.register("surface_flint",
            () -> new com.explorationremix.world.surface.land.SurfaceFlintFeature());
    public static final RegistryObject<net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<com.explorationremix.world.surface.tree.CrownPodsDecorator>>
            CROWN_PODS_DECORATOR = TREE_DECORATORS.register("crown_pods",
            () -> new net.minecraft.world.level.levelgen.feature.treedecorators.TreeDecoratorType<>(com.explorationremix.world.surface.tree.CrownPodsDecorator.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> CLIMB_VINES = FEATURES.register("climb_vines", () -> new ClimbVinesFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> SHELF_VINES = FEATURES.register("shelf_vines", () -> new ShelfVinesFeature(NoneFeatureConfiguration.CODEC));
    // 0.21.7: the Blue Reaches' spilling ponds' waterfalls, laid at once, and the silver cattail beds by the rifts' water
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> POND_SPILLS = FEATURES.register("pond_spills", () -> new PondSpillFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> CATTAIL_BEDS = FEATURES.register("cattail_beds", () -> new CattailBedsFeature(NoneFeatureConfiguration.CODEC));
    /** 0.43.2: the Blue Reaches' glowing plants, lichen, vines and sapphires, planned from the shape of the rock. */
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GLOW_GARDENS = FEATURES.register("glow_gardens", () -> new GlowGardensFeature(NoneFeatureConfiguration.CODEC));
    /** 0.47.0: the great crystals, mica, pollucite and uranium minerals of the Blue Reaches' element caves. */
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> ELEMENT_CAVES = FEATURES.register("element_caves", () -> new ElementCavesFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<SurfaceAttachFeature.Config>> SURFACE_ATTACH = FEATURES.register("surface_attach", () -> new SurfaceAttachFeature(SurfaceAttachFeature.Config.CODEC));
    /** 0.38.8: hoarfrost over the snowy forests' leaves, in stands a noise picks, seamless over chunk edges. */
    public static final RegistryObject<Feature<LeafFrostFeature.Config>> LEAF_FROST = FEATURES.register("leaf_frost", () -> new LeafFrostFeature(LeafFrostFeature.Config.CODEC));
    /** 0.27.6: crystals on every open face of a chunk's budding sapphire, as a grown amethyst geode has them. */
    public static final RegistryObject<Feature<BuddingCrystalsFeature.Config>> BUDDING_CRYSTALS = FEATURES.register("budding_crystals", () -> new BuddingCrystalsFeature(BuddingCrystalsFeature.Config.CODEC));
    public static final RegistryObject<Feature<GiantSpikeFeature.Config>> GIANT_SPIKE = FEATURES.register("giant_spike", () -> new GiantSpikeFeature(GiantSpikeFeature.Config.CODEC));
    public static final RegistryObject<Feature<PointedPatchFeature.Config>> POINTED_PATCH = FEATURES.register("pointed_patch", () -> new PointedPatchFeature(PointedPatchFeature.Config.CODEC));
    // 0.24.6: ground cover in noise-shaped patches split between two covers (the Ivory Root Caverns' moss, half of it limestone)
    public static final RegistryObject<Feature<SplitPatchFeature.Config>> SPLIT_PATCH = FEATURES.register("split_patch", () -> new SplitPatchFeature(SplitPatchFeature.Config.CODEC));
    // 0.20.7: the Frost Fern Grotto's ice columns grown from noise over each chunk (0.14.0's placed pillars are gone)
    // 0.39.2: big lily pads on the water of the swamps and the sinkhole and oasis pools
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> BIG_LILY_PADS = FEATURES.register("big_lily_pads", () -> new BigLilyPadsFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> ICE_COLUMNS = FEATURES.register("ice_columns", () -> new IceColumnsFeature(NoneFeatureConfiguration.CODEC));
    // 0.27.7: the cold caves' lakes and falls frozen, once everything else has grown in a chunk
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> FROZEN_WATER = FEATURES.register("frozen_water", () -> new FrozenWaterFeature(NoneFeatureConfiguration.CODEC));
    // 0.20.1: ice crusting the deep Frost Fern Grotto's walls (its glowing veins left with the glow ice in 0.20.7)
    public static final RegistryObject<Feature<IceCrustFeature.Config>> ICE_CRUST = FEATURES.register("ice_crust", () -> new IceCrustFeature(IceCrustFeature.Config.CODEC));
    public static final RegistryObject<Feature<TerracePoolsFeature.Config>> TERRACE_POOLS = FEATURES.register("terrace_pools", () -> new TerracePoolsFeature(TerracePoolsFeature.Config.CODEC));
    // 0.29.9: patches of dead coral in the Ash Hollows, the Wasteland's refuge (Taran, 2026-11-30)
    public static final RegistryObject<Feature<DeadCoralPatchFeature.Config>> DEAD_CORAL_PATCH = FEATURES.register("dead_coral_patch", () -> new DeadCoralPatchFeature(DeadCoralPatchFeature.Config.CODEC));
    public static final RegistryObject<Feature<ColumnClusterFeature.Config>> COLUMN_CLUSTER = FEATURES.register("column_cluster", () -> new ColumnClusterFeature(ColumnClusterFeature.Config.CODEC));
    public static final RegistryObject<Feature<FluidFallFeature.Config>> FLUID_FALL = FEATURES.register("fluid_fall", () -> new FluidFallFeature(FluidFallFeature.Config.CODEC));
    public static final RegistryObject<Feature<DaylightShaftFeature.Config>> DAYLIGHT_SHAFT = FEATURES.register("daylight_shaft", () -> new DaylightShaftFeature(DaylightShaftFeature.Config.CODEC));
    public static final RegistryObject<Feature<CeilingRootsFeature.Config>> CEILING_ROOTS = FEATURES.register("ceiling_roots", () -> new CeilingRootsFeature(CeilingRootsFeature.Config.CODEC));
    // 0.31.0: the Ivory Root Cavern's jellyfish caps, on its walls and on stems over its ledges (Taran, 2026-12-01). The
    // stemmed ones replace its giant lantern fungi, and giant_fungus, which nothing else placed, left with them.
    public static final RegistryObject<Feature<JellyCapFeature.Config>> JELLY_CAP = FEATURES.register("jelly_cap", () -> new JellyCapFeature(JellyCapFeature.Config.CODEC));
    // (0.28.8: broken_machine, the Rust Springs' rusted machines, and mushroom_shelf, the Ember Gardens' brown mushroom
    // shelves, left the game: since the vent field (0.18.10) no world has those biomes, so nothing placed them.)
    // Upper Caves rework: the Root Vaults' veridium into the lush caves their descents open into, and the pack's blind
    // cave ends joined to other caves
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> VERIDIUM_SPREAD = FEATURES.register("veridium_spread", () -> new VeridiumSpreadFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> JOIN_DEAD_ENDS = FEATURES.register("join_dead_ends", () -> new JoinDeadEndsFeature(NoneFeatureConfiguration.CODEC));
    // the den gates' Mossback lairs: the den on each gate's upper landing, and the bones and scraps round it (0.6.0's dens
    // in the plant caves are gone)
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> DEN_LAIR = FEATURES.register("den_lair", () -> new DenLairFeature(NoneFeatureConfiguration.CODEC));
    // the Mossbacks of the den gates' hunting grounds out in the Upper Caves, each set down in its ground as the caves
    // there are made (0.38.4)
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> MOSSBACK_GROUNDS = FEATURES.register("mossback_grounds", () -> new MossbackGroundsFeature(NoneFeatureConfiguration.CODEC));
    // the Blue Reaches' Skeins, set down as each chunk is made (0.17.0), so they are there before anyone comes
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> SKEINS = FEATURES.register("skeins", () -> new SkeinsFeature(NoneFeatureConfiguration.CODEC));
    // the Blue Reaches' firefly swarms, set down as each chunk is made (0.19.2), resting on their rock until someone comes
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> FIREFLIES = FEATURES.register("fireflies", () -> new FirefliesFeature(NoneFeatureConfiguration.CODEC));
    // the Upper Caves' Cave Bats, set down as each chunk is made (0.25.3), each colony hanging at home from a high ceiling
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> CAVE_BATS = FEATURES.register("cave_bats", () -> new CaveBatsFeature(NoneFeatureConfiguration.CODEC));
    // the Deep Gardens' stilt mantis herds, set down as each chunk is made (0.20.0), grazing their groves of glow mats
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> STILT_MANTISES = FEATURES.register("stilt_mantises", () -> new StiltMantisesFeature(NoneFeatureConfiguration.CODEC));
    // the Deep Gardens' chimney lurkers, set down as each chunk is made (0.21.0), each waiting in its vent's mouth
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> CHIMNEY_LURKERS = FEATURES.register("chimney_lurkers", () -> new ChimneyLurkersFeature(NoneFeatureConfiguration.CODEC));
    // 0.23.7: the Wasteland's ember urchins, set down as each chunk is made, walking its tunnels on their spines
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> EMBER_URCHINS = FEATURES.register("ember_urchins", () -> new com.explorationremix.world.feature.EmberUrchinsFeature(NoneFeatureConfiguration.CODEC));
    // 0.23.1: the rune stones hidden in the vents' sunken chambers (one vent in eight) and in the Blue Reaches' pond beds
    // (one pond in three); the Galleries' are the ruins' own, the strongholds' and cities' set with them (StructureStartMixin)
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> RUNE_STONE_VENTS = FEATURES.register("rune_stones_vents", () -> new com.explorationremix.world.feature.RuneStoneVentsFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> RUNE_STONE_PONDS = FEATURES.register("rune_stones_ponds", () -> new com.explorationremix.world.feature.RuneStonePondsFeature(NoneFeatureConfiguration.CODEC));

    // the Galleries' floor lava (fix round 2 after the 0.8.0 pack runs): the field's rule laid on its floors
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> FLOOR_LAVA = FEATURES.register("floor_lava", () -> new FloorLavaFeature(NoneFeatureConfiguration.CODEC));
    // 0.22.4: the lower Galleries' ruins, clusters planned on the tablelands' tops (GalleriesRuins) set chunk by chunk
    public static final RegistryObject<Feature<GalleriesRuinsFeature.Config>> GALLERIES_RUINS = FEATURES.register("galleries_ruins", () -> new GalleriesRuinsFeature(GalleriesRuinsFeature.Config.CODEC));
    // 0.45.8: the ground and the plants round the ways into the caves, land by land (the second in place of sinkhole_rim)
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CaveRimFeature.Config>> CAVE_RIMS = FEATURES.register("cave_rims",
            () -> new com.explorationremix.world.surface.land.CaveRimFeature());
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CaveRimPlantsFeature.Config>> CAVE_RIM_PLANTS = FEATURES.register("cave_rim_plants",
            () -> new com.explorationremix.world.surface.land.CaveRimPlantsFeature());
    // 0.45.9: the scree, ice and snow of the caves in the mountains' cliffs
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.CliffCaveFeature.Config>> CLIFF_CAVES = FEATURES.register("cliff_caves",
            () -> new com.explorationremix.world.surface.land.CliffCaveFeature());
    // 0.45.9: the banks, the shafts and the raised trees of the swamps' pools
    public static final RegistryObject<Feature<com.explorationremix.world.surface.land.SwampPoolFeature.Config>> SWAMP_POOLS = FEATURES.register("swamp_pools",
            () -> new com.explorationremix.world.surface.land.SwampPoolFeature());
    // 0.18.6: hanging roots under the trees' roots through the Root Vaults (strands, pillars, stubs), the sunken ways' tops too
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> ROOT_HAIRS = FEATURES.register("root_hairs", () -> new RootHairsFeature(NoneFeatureConfiguration.CODEC));
    // 0.46.3: the Painted Caves' selenite in seams along their palest layers, and the sand and green along their pools
    public static final RegistryObject<Feature<com.explorationremix.world.feature.CrystalPatchFeature.Config>> CRYSTAL_PATCH = FEATURES.register("crystal_patch",
            () -> new com.explorationremix.world.feature.CrystalPatchFeature(com.explorationremix.world.feature.CrystalPatchFeature.Config.CODEC));
    public static final RegistryObject<Feature<com.explorationremix.world.feature.OasisShoreFeature.Config>> OASIS_SHORE = FEATURES.register("oasis_shore",
            () -> new com.explorationremix.world.feature.OasisShoreFeature(com.explorationremix.world.feature.OasisShoreFeature.Config.CODEC));
    // 0.46.3: the pale line of lime along the Glowworm Caverns' lakes
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> LIME_RIMS = FEATURES.register("lime_rims", () -> new com.explorationremix.world.feature.LimeRimFeature(NoneFeatureConfiguration.CODEC));
    // 0.46.3: the glowworms under the ceilings of the Glowworm Caverns, as thick as GlowwormSky has them
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GLOWWORMS = FEATURES.register("glowworms", () -> new com.explorationremix.world.feature.GlowwormsFeature(NoneFeatureConfiguration.CODEC));
    // 0.49.3: the caves close under swamps and along rivers; since 0.51.3 their pools with shores to walk on, and what grows there
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> WET_CAVE_POOLS = FEATURES.register("wet_cave_pools", () -> new com.explorationremix.world.feature.WetCavePoolsFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> WET_CAVE_GROWTH = FEATURES.register("wet_cave_growth", () -> new com.explorationremix.world.feature.WetCaveGrowthFeature(NoneFeatureConfiguration.CODEC));
    // the lava's pockets another mod's slab pass filled with water, given back in the Wasteland and the Galleries (fix round 3)
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> LAVA_POCKETS = FEATURES.register("lava_pockets", () -> new LavaPocketsFeature(NoneFeatureConfiguration.CODEC));
    // 0.25.9: no gold in the lower Galleries, the gold ores in their rows (Esoterra: Core's deep gold quartz veins) set
    // back to the rock they were drawn in, last of all in each chunk
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GALLERIES_NO_GOLD = FEATURES.register("galleries_no_gold", () -> new GalleriesNoGoldFeature(NoneFeatureConfiguration.CODEC));
    // 0.28.7: no gold quartz above the first band (Esoterra: Core's shallow veins set back to rock, last of all in each
    // overworld chunk), and Native Gold, vanilla's gold ore, now and then in the badlands' stone
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> UPPER_NO_GOLD_QUARTZ = FEATURES.register("upper_no_gold_quartz", () -> new com.explorationremix.world.feature.UpperNoGoldQuartzFeature(NoneFeatureConfiguration.CODEC));
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> NATIVE_GOLD = FEATURES.register("native_gold", () -> new com.explorationremix.world.feature.NativeGoldFeature(NoneFeatureConfiguration.CODEC));

    public static final RegistryObject<BlockStateProviderType<FallbackStateProvider>> FALLBACK_PROVIDER = STATE_PROVIDERS.register("fallback", () -> new BlockStateProviderType<>(FallbackStateProvider.CODEC));
    public static final RegistryObject<BlockStateProviderType<MixStateProvider>> MIX_PROVIDER = STATE_PROVIDERS.register("mix", () -> new BlockStateProviderType<>(MixStateProvider.CODEC));
    public static final RegistryObject<PlacementModifierType<LayerRangePlacement>> LAYER_RANGE = PLACEMENT_TYPES.register("layer_range", () -> () -> LayerRangePlacement.CODEC);
    /** The biome overhaul (0.39.8): a feature only in some of the land's height bands. */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.HeightBandFilter>> HEIGHT_BAND =
            PLACEMENT_TYPES.register("height_band", () -> () -> com.explorationremix.world.surface.HeightBandFilter.CODEC);
    /** 0.39.9: near water at the surface (wisteria on temperate riversides). */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.NearWaterFilter>> NEAR_WATER =
            PLACEMENT_TYPES.register("near_water", () -> () -> com.explorationremix.world.surface.land.NearWaterFilter.CODEC);
    /** 0.45.0: near one of some lands (palms on the beaches of warm seas and hot lands). */
    /** 0.45.1: only over a warm sea's reef. */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.ReefFilter>> REEF =
            PLACEMENT_TYPES.register("reef", () -> () -> com.explorationremix.world.surface.land.ReefFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.NearLandFilter>> NEAR_LAND =
            PLACEMENT_TYPES.register("near_land", () -> () -> com.explorationremix.world.surface.land.NearLandFilter.CODEC);
    /** 0.39.9: near the Root Vaults' mouths (the Rootheave Wood's knolls between them). */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.CaveFieldFilter>> CAVE_FIELD =
            PLACEMENT_TYPES.register("cave_field", () -> () -> com.explorationremix.world.surface.land.CaveFieldFilter.CODEC);
    /** 0.40.0: trees, bushes and flowers gathered into groves and drifts by a noise field, not scattered evenly. */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.GroveFilter>> GROVE =
            PLACEMENT_TYPES.register("grove", () -> () -> com.explorationremix.world.surface.land.GroveFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.EdgeDepthFilter>> EDGE_DEPTH =
            PLACEMENT_TYPES.register("edge_depth", () -> () -> com.explorationremix.world.surface.EdgeDepthFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.DriftPlacement>> DRIFT =
            PLACEMENT_TYPES.register("drift", () -> () -> com.explorationremix.world.surface.land.DriftPlacement.CODEC);
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.LandmarkFilter>> LANDMARK =
            PLACEMENT_TYPES.register("landmark", () -> () -> com.explorationremix.world.surface.land.LandmarkFilter.CODEC);
    /** 0.43.3: the ground under a closed canopy, or a shallow water's bed (the cypress swamps). */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.WetGroundPlacement>> WET_GROUND =
            PLACEMENT_TYPES.register("wet_ground", () -> () -> com.explorationremix.world.surface.land.WetGroundPlacement.CODEC);
    /** 0.44.0: how far from the Fern Gullies' nearest stream. */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.GullyFilter>> GULLY =
            PLACEMENT_TYPES.register("gully", () -> () -> com.explorationremix.world.surface.land.GullyFilter.CODEC);
    /** 0.46.0: more often the nearer the next land, by the measures the lands are laid out by (LandLayout). */
    public static final RegistryObject<PlacementModifierType<com.explorationremix.world.surface.land.AirFilter>> AIR =
            PLACEMENT_TYPES.register("air", () -> () -> com.explorationremix.world.surface.land.AirFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<RootvaultsLookFilter>> ROOTVAULTS_LOOK = PLACEMENT_TYPES.register("rootvaults_look", () -> () -> RootvaultsLookFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<PlannedUpperFilter>> PLANNED_UPPER = PLACEMENT_TYPES.register("planned_upper", () -> () -> PlannedUpperFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<RootvaultsOpeningsPlacement>> ROOTVAULTS_OPENINGS = PLACEMENT_TYPES.register("rootvaults_openings", () -> () -> RootvaultsOpeningsPlacement.CODEC);
    public static final RegistryObject<PlacementModifierType<UnderTreesPlacement>> UNDER_TREES = PLACEMENT_TYPES.register("under_trees", () -> () -> UnderTreesPlacement.CODEC);
    public static final RegistryObject<PlacementModifierType<JunctionsPlacement>> JUNCTIONS = PLACEMENT_TYPES.register("junctions", () -> () -> JunctionsPlacement.CODEC);
    public static final RegistryObject<PlacementModifierType<BiomeAroundFilter>> BIOME_AROUND = PLACEMENT_TYPES.register("biome_around", () -> () -> BiomeAroundFilter.CODEC);
    // 0.5: tries aimed at the Basalt Galleries' tall halls, their vaults and floors, past the 32 steps of an environment scan
    public static final RegistryObject<PlacementModifierType<OpenSpanPlacement>> OPEN_SPAN = PLACEMENT_TYPES.register("open_span", () -> () -> OpenSpanPlacement.CODEC);
    // 0.8.0 fix round: the Galleries' lava falls at spaced sites, not tries per chunk
    public static final RegistryObject<PlacementModifierType<FallSitesPlacement>> FALL_SITES = PLACEMENT_TYPES.register("fall_sites", () -> () -> FallSitesPlacement.CODEC);
    // 0.14.5: the Fern Rift's plants kept to its bands by depth (green, silver, light blue)
    public static final RegistryObject<PlacementModifierType<RiftBandPlacement>> RIFT_BAND = PLACEMENT_TYPES.register("rift_band", () -> () -> RiftBandPlacement.CODEC);
    // 0.18.6: features kept to the sinkholes whose trait (shelves, a spring, a bank, heavy ivy) lies in a range
    public static final RegistryObject<PlacementModifierType<PitTraitFilter>> PIT_TRAIT = PLACEMENT_TYPES.register("pit_trait", () -> () -> PitTraitFilter.CODEC);
    // 0.20.1: the Frost Fern Grotto's features by how icy it is where they grow (icier deeper)
    public static final RegistryObject<PlacementModifierType<GrottoIceFilter>> GROTTO_ICE = PLACEMENT_TYPES.register("grotto_ice", () -> () -> GrottoIceFilter.CODEC);
    public static final RegistryObject<PlacementModifierType<OutOfSightFilter>> OUT_OF_SIGHT = PLACEMENT_TYPES.register("out_of_sight", () -> () -> OutOfSightFilter.CODEC);
    // 0.33.5: the Deep Blue Rift's glow vines kept from under its bridges, and a few short strands under them
    public static final RegistryObject<PlacementModifierType<RiftBridgeFilter>> RIFT_BRIDGE = PLACEMENT_TYPES.register("rift_bridge", () -> () -> RiftBridgeFilter.CODEC);
    public static final RegistryObject<HeightProviderType<LayerHeight>> LAYER_HEIGHT = HEIGHT_PROVIDERS.register("layer_height", () -> () -> LayerHeight.CODEC);
}
