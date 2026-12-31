package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/** The buildings of the rough far land (0.50.8): the ground their plans are told, and their blocks in columns joined as Distant Horizons joins them. */
class FarBuildingsTest {
    // (before the blocks below)
    static {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
        // nor has the loader numbered the blocks' states and told each whether it is solid
        for (Block b : BuiltInRegistries.BLOCK) for (BlockState state : b.getStateDefinition().getPossibleStates()) {
            if (Block.BLOCK_STATE_REGISTRY.getId(state) < 0) Block.BLOCK_STATE_REGISTRY.add(state);
            state.initCache();
        }
    }

    /**
     * {@link SurfaceOracle#top} is the height that the game tells a village's plan, to the block: one that is off by one now and then changes how the
     * rest of the village is laid out. Held against the game's own look down 400 columns of its own terrain, caves and all.
     */
    @Test
    void theGroundIsAsHighAsTheGameTellsIt() {
        HolderLookup.Provider all = VanillaRegistries.createLookup();
        Holder<NoiseGeneratorSettings> settings = all.lookupOrThrow(Registries.NOISE_SETTINGS).getOrThrow(NoiseGeneratorSettings.OVERWORLD);
        BiomeSource lands = MultiNoiseBiomeSource.createFromPreset(all.lookupOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST).getOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        RandomState noise = RandomState.create(all.asGetterLookup(), NoiseGeneratorSettings.OVERWORLD, 8675309L);
        NoiseBasedChunkGenerator game = new NoiseBasedChunkGenerator(lands, settings);
        SurfaceOracle oracle = new SurfaceOracle(noise, lands, 63, -64, 320, 4, 8);
        Random random = new Random(4);
        int exact = 0, between = 0, n = 400;
        for (int i = 0; i < n; i++) {
            int x = random.nextInt(20000) - 10000, z = random.nextInt(20000) - 10000;
            int its = game.getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, LevelHeightAccessor.create(-64, 384), noise);
            if (oracle.top(x, z) + 1 == its) exact++;
            if (oracle.built(x, z) + 1 == its) between++;
        }
        // (the few others are where rock hangs over a drop: the ground is looked for from the land's level, not from the sky)
        assertTrue(exact >= 0.97 * n, exact + " of " + n + " columns are as high as the game has them");
        assertTrue(exact > between, "straight lines between the cells' corners do as well: " + between + " and " + exact);
    }

    private static final int STONE = 1, PLANKS = 2, GLASS = 3;

    private static long run(int from, int to, int block) { return (long) block << 32 | FarBuildings.run(from, to, Blocks.AIR.defaultBlockState()); }

    private static FarBuildings.Layer layer(int x0, int z0, int nx, int nz, long[]... columns) {
        int[] ground = new int[nx * nz];
        Arrays.setAll(ground, q -> 60 + q % 4);
        return FarBuildings.layer(0, x0, z0, nx, nz, columns, Arrays.stream(columns).mapToInt(c -> c == null ? 0 : c.length).sum(), new BlockState[nx * nz], ground);
    }

    private static long[] column(FarBuildings.Layer l, int x, int z) { return Arrays.copyOfRange(l.runs(), l.first()[l.column(x, z)], l.first()[l.column(x, z) + 1]); }

    @Test
    void aRunIsToldAsItWasLaid() {
        BlockState planks = Blocks.OAK_PLANKS.defaultBlockState();
        long r = FarBuildings.run(-2013, 317, planks);
        assertEquals(-2013, FarBuildings.from(r));
        assertEquals(317, FarBuildings.to(r));
        assertSame(planks, FarBuildings.block(r));
    }

    /** At each height what most of the four have there, but anything before air, and the first one's where none has more. */
    @Test
    void fourColumnsAreJoinedAsFinishedLandIs() {
        // (the place over x first: 0 0, 1 0, 0 1, 1 1)
        FarBuildings.Layer l = FarBuildings.joined(layer(0, 0, 2, 2, new long[]{run(70, 74, STONE)}, new long[]{run(70, 72, PLANKS), run(75, 76, GLASS)},
                new long[]{run(70, 73, PLANKS)}, null));
        assertEquals(1, l.width());
        assertArrayEquals(new long[]{run(70, 72, PLANKS), run(72, 74, STONE), run(75, 76, GLASS)}, column(l, 0, 0));
        assertArrayEquals(new int[]{63}, l.ground(), "the ground is as high as its highest block");
    }

    /** A wall one block thick stays in columns of any width, and at its place, whether the land there is counted up or down. */
    @Test
    void aThinWallStays() {
        long[][] wall = new long[7][];
        Arrays.setAll(wall, k -> new long[]{run(64, 69, STONE)});
        FarBuildings.Layer l = layer(-5, 7, 7, 1, wall);
        for (int width = 1; width <= 4; width++) {
            l = FarBuildings.joined(l);
            assertEquals(-5 >> width, l.x0());
            assertEquals(width, l.width());
            assertEquals(7 >> width, l.z0());
            for (int x = -5 >> width; x <= 1 >> width; x++) assertArrayEquals(new long[]{run(64, 69, STONE)}, column(l, x, 7 >> width), "columns " + (1 << width) + " wide, at " + x);
        }
    }

    private static final int BOTTOM = -64, SEA = 63 - BOTTOM, SKY = 384;
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState(), SAND = Blocks.SAND.defaultBlockState(), LEAVES = Blocks.OAK_LEAVES.defaultBlockState(),
            WALL = Blocks.COBBLESTONE.defaultBlockState(), ROOF = Blocks.OAK_PLANKS.defaultBlockState(), PATH = Blocks.DIRT_PATH.defaultBlockState(), SNOW = Blocks.SNOW_BLOCK.defaultBlockState();

    /** A column of rough land, by the heights at which each block ends; null for air. */
    private static List<BuiltColumn.Slab> land(Object... ends) {
        List<BuiltColumn.Slab> all = new ArrayList<>();
        for (int k = 0; k < ends.length; k += 2) all.add(new BuiltColumn.Slab(k == 0 ? 0 : (int) ends[k - 1], (int) ends[k + 1], (BlockState) ends[k], 15));
        return all;
    }

    /** The same of a column with something built on it, which has to be told from the world's bottom to its top without a gap. */
    private static Object[] ends(List<BuiltColumn.Slab> column) {
        assertEquals(0, column.get(0).from());
        for (int k = 1; k < column.size(); k++) assertEquals(column.get(k - 1).to(), column.get(k).from(), "a gap in " + column);
        assertEquals(SKY, column.get(column.size() - 1).to());
        return column.stream().flatMap(s -> Stream.of(s.block() == null ? "air" : s.block(), s.to())).toArray();
    }

    /** Walls to their roof, the room between, and nothing of the tree that stood there; the ground is where the house's yard is. */
    @Test
    void aHouseStandsOnRoughLand() {
        BuiltColumn wood = new BuiltColumn(land(GRASS, 130, null, 134, LEAVES, 138, null, SKY));
        assertEquals(130, wood.ground());
        assertTrue(wood.hasLeaves());
        long[] house = {FarBuildings.run(68, 69, WALL), FarBuildings.run(72, 74, ROOF)};
        assertArrayEquals(new Object[]{GRASS, 132, WALL, 133, "air", 136, ROOF, 138, "air", SKY}, ends(wood.with(132, SEA, null, null, house, BOTTOM, false)));
        assertArrayEquals(new Object[]{PATH, 131, "air", SKY}, ends(wood.with(131, SEA, null, PATH, new long[0], BOTTOM, false)));
    }

    /** Where only the ground was moved the crown over it moves along. */
    @Test
    void treesStayOnTheirGround() {
        BuiltColumn wood = new BuiltColumn(land(GRASS, 130, null, 134, LEAVES, 138, null, SKY));
        assertArrayEquals(new Object[]{GRASS, 127, "air", 131, LEAVES, 135, "air", SKY}, ends(wood.with(127, SEA, null, null, new long[0], BOTTOM, true)));
    }

    /** A jetty's posts stand in the sea, where only the water shows; land that is moved out of it is topped as land, and the other way round. */
    @Test
    void theSeaIsNoGround() {
        BuiltColumn sea = new BuiltColumn(land(SAND, SEA - 5, Blocks.WATER.defaultBlockState(), SEA, null, SKY));
        assertEquals(SEA - 5, sea.ground());
        long[] jetty = {FarBuildings.run(SEA - 5 + BOTTOM, SEA + 1 + BOTTOM, ROOF)};
        assertArrayEquals(new Object[]{SAND, SEA - 5, Blocks.WATER.defaultBlockState(), SEA, ROOF, SEA + 1, "air", SKY}, ends(sea.with(SEA - 5, SEA, null, null, jetty, BOTTOM, false)));
        assertArrayEquals(new Object[]{GRASS, SEA + 1, "air", SKY}, ends(sea.with(SEA + 1, SEA, GRASS, null, new long[0], BOTTOM, true)));
        BuiltColumn shore = new BuiltColumn(land(GRASS, SEA + 2, null, SKY));
        assertArrayEquals(new Object[]{SAND, SEA - 1, Blocks.WATER.defaultBlockState(), SEA, "air", SKY}, ends(shore.with(SEA - 1, SEA, SAND, null, new long[0], BOTTOM, true)));
    }

    /** In a land under snow it lies on the roofs and the paths too. */
    @Test
    void snowLiesOnRoofs() {
        BuiltColumn cold = new BuiltColumn(land(SNOW, 140, null, SKY));
        long[] house = {FarBuildings.run(76, 80, ROOF)};
        assertArrayEquals(new Object[]{SNOW, 140, ROOF, 144, SNOW, 145, "air", SKY}, ends(cold.with(140, SEA, null, null, house, BOTTOM, false)));
        assertArrayEquals(new Object[]{SNOW, 140, "air", SKY}, ends(cold.with(140, SEA, null, PATH, new long[0], BOTTOM, false)));
    }
}
