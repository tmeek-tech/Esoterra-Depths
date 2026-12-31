package com.explorationremix.world.gen;

import net.minecraft.SharedConstants;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.UpgradeData;
import net.minecraft.world.ticks.ProtoChunkTicks;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The biomes kept round a chunk ({@link ChunkBiomes}) are the game's own, block by block, whether the places round a block are all of one or not. */
class ChunkBiomesTest {
    private static final int FLOOR = -32, HEIGHT = 64;

    @BeforeAll
    static void vanillasBlocks() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
    }

    private static List<Holder<Biome>> biomes(int n) {
        List<Holder<Biome>> some = new ArrayList<>();
        for (int i = 0; i < n; i++)
            some.add(Holder.direct(new Biome.BiomeBuilder().hasPrecipitation(false).temperature(i / 10f).downfall(0)
                    .specialEffects(new BiomeSpecialEffects.Builder().fogColor(1).waterColor(1).waterFogColor(1).skyColor(1).build())
                    .mobSpawnSettings(MobSpawnSettings.EMPTY).generationSettings(BiomeGenerationSettings.EMPTY).build()));
        return some;
    }

    private static ChunkAccess chunk(ChunkPos at, LevelChunkSection[] sections) {
        return new ProtoChunk(at, UpgradeData.EMPTY, sections, new ProtoChunkTicks<>(), new ProtoChunkTicks<>(), LevelHeightAccessor.create(FLOOR, HEIGHT), null, null);
    }

    @Test
    void tellsTheGamesBiomes() {
        Random r = new Random(11);
        List<Holder<Biome>> some = biomes(4);
        for (int round = 0; round < 8; round++) {
            // lands of one to seven places across, so a chunk has blocks with one biome round them and blocks with several
            int wide = 1 + round % 7, salt = r.nextInt();
            BiomeManager.NoiseBiomeSource source = (x, y, z) -> some.get(Math.floorMod((Math.floorDiv(x, wide) * 31 + Math.floorDiv(y, wide)) * 31 + Math.floorDiv(z, wide) + salt, 4));
            BiomeManager game = new BiomeManager(source, r.nextLong());
            ChunkPos at = new ChunkPos(r.nextInt(100) - 50, r.nextInt(100) - 50);
            LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
            for (int i = 0; i < sections.length; i++) sections[i] = SectionReaderTest.empty();
            BiomeManager kept = ChunkBiomes.of(game, chunk(at, sections));
            for (int x = -3; x < 19; x++)
                for (int z = -3; z < 19; z++)
                    for (int y = FLOOR - 3; y < FLOOR + HEIGHT + 3; y++) {
                        BlockPos p = new BlockPos(at.getMinBlockX() + x, y, at.getMinBlockZ() + z);
                        assertSame(game.getBiome(p), kept.getBiome(p), () -> "at " + p);
                    }
        }
    }

    @Test
    void knowsTheSectionsWithOneBiome() {
        Random r = new Random(12);
        List<Holder<Biome>> some = biomes(3);
        IdMapper<Holder<Biome>> numbers = new IdMapper<>();
        some.forEach(numbers::add);
        LevelChunkSection[] sections = new LevelChunkSection[HEIGHT / 16];
        for (int i = 0; i < sections.length; i++) {
            PalettedContainer<Holder<Biome>> of = new PalettedContainer<>(numbers, some.get(i % 3), PalettedContainer.Strategy.SECTION_BIOMES);
            if (i % 2 == 1) of.getAndSetUnchecked(r.nextInt(4), r.nextInt(4), r.nextInt(4), some.get((i + 1) % 3));
            sections[i] = new LevelChunkSection(SectionReaderTest.empty().getStates(), of);
        }
        Holder<Biome>[] ones = ChunkBiomes.ofSections(chunk(new ChunkPos(0, 0), sections));
        assertEquals(sections.length, ones.length);
        for (int i = 0; i < ones.length; i++) assertSame(i % 2 == 1 ? null : some.get(i % 3), ones[i]);
        assertTrue(ones.length > 2);
    }
}
