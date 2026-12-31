package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/** The buildings of the rough far land (0.50.8): the ground their plans are told, and their blocks in columns joined as Distant Horizons joins them. */
class FarBuildingsTest {
    @BeforeAll
    static void theGamesBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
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
        return FarBuildings.layer(0, x0, z0, nx, nz, columns, Arrays.stream(columns).mapToInt(c -> c == null ? 0 : c.length).sum(), new BlockState[nx * nz]);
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
}
