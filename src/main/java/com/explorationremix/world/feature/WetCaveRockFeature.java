package com.explorationremix.world.feature;

import com.explorationremix.registry.ERTags;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.DeepMaterials;
import com.explorationremix.world.terrain.WetCaves;
import com.mojang.serialization.Codec;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The pools and the rock of the caves close under the wet lands (0.49.3, {@link WetCaves}), once a chunk over its own blocks.
 * First still water in their level floors, up to three deep and level with the rock round it, wherever that holds it; then
 * the rock that shows, one block deep and two under a floor: peat and clay in the Foxfire Hollows, marble in the Riverworn
 * Caves. What lies behind it stays the pack's rock with its ores, and an ore that shows stays where it is.
 *
 * <p>Terrain Slabs laid its half steps before, of the pack's stone: they would lie on this rock in grey, and peat and marble
 * have no slabs, so they go again and the cave has the shape it had ({@link CaveRows}).
 *
 * <p>Every block is decided by itself and what lies within two blocks of it, a pool's edge over the chunk's border too, so
 * nothing shows where one chunk ends and the next begins.
 */
public final class WetCaveRockFeature extends Feature<NoneFeatureConfiguration> {
    public WetCaveRockFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        WetCaves wet = DeepWorld.wetCaves();
        if (wet == null) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int[] span = wet.span(cp.x, cp.z);
        if (span[0] > span[1]) return false;
        int low = Math.max(level.getMinBuildHeight() + 4, span[0] - 2), high = Math.min(level.getMaxBuildHeight() - 5, span[1] + 2);
        CaveRows rows = new CaveRows(level, cp, low - 3, high + 3);
        ChunkAccess chunk = level.getChunk(cp.x, cp.z);
        WetCaveBiomes biomes = new WetCaveBiomes(level, chunk);
        if (!biomes.any(low, high)) return false;
        pools(wet, rows, biomes, chunk, low, high);
        skin(wet, rows, biomes, chunk, low, high);
        unstep(rows, biomes, chunk, low, high);
        return true;
    }

    /** Takes away the half steps that lie on this rock or over its pools. */
    private static void unstep(CaveRows rows, WetCaveBiomes biomes, ChunkAccess chunk, int low, int high) {
        for (int y = low + 1; y <= high + 1; y++) for (int z = 0; z < 16; z++) {
            int i = rows.row(y, z), under = i - CaveRows.WIDE;
            for (int left = rows.steps[i] & CaveRows.OWN; left != 0; left &= left - 1) {
                int bit = Integer.lowestOneBit(left), x = Integer.numberOfTrailingZeros(bit) - CaveRows.PAD;
                if ((rows.water[under] & bit) == 0 && biomes.ragged(rows.minX + x, y - 1, rows.minZ + z) == WetCaves.Kind.NONE) continue;
                chunk.getSection(chunk.getSectionIndex(y)).setBlockState(x, y & 15, z, ((rows.water[i] & bit) != 0 ? Blocks.WATER : Blocks.AIR).defaultBlockState(), false);
            }
        }
    }

    /** Whether a block is the pack's rock, or the half of it that Terrain Slabs left in a ceiling's step. */
    private static boolean gives(BlockState s) { return s.is(ERTags.WET_CAVE_ROCK) || TerrainSlabsCompat.stepOf(s) == Direction.UP; }

    /** Stills the water in the floors. A column beyond the border is looked at too, so that this side of a shared pool's edge knows of it. */
    private static void pools(WetCaves wet, CaveRows rows, WetCaveBiomes biomes, ChunkAccess chunk, int low, int high) {
        int near = CaveRows.OWN | CaveRows.OWN << 1 | CaveRows.OWN >> 1;
        int[] holds = new int[rows.rock.length], filled = new int[rows.rock.length];
        for (int y = low - 2; y <= high; y++) for (int z = -1; z <= 16; z++) {
            int all = CaveRows.ALL;
            for (int dz = -1; dz <= 1; dz++) {
                int i = rows.row(y, z + dz);
                all &= CaveRows.whole(rows.rock[i] | rows.water[i]);
            }
            holds[rows.row(y, z)] = all;
        }
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int y = low; y <= high; y++) for (int z = -1; z <= 16; z++) {
            int i = rows.row(y, z), step = CaveRows.WIDE;
            int floors = rows.rock[i] & rows.air[i + step] & rows.air[i + 2 * step] & rows.rock[i - step] & holds[i] & near;
            for (; floors != 0; floors &= floors - 1) {
                int bit = Integer.lowestOneBit(floors), x = Integer.numberOfTrailingZeros(bit) - CaveRows.PAD;
                WetCaves.Kind kind = biomes.at(rows.minX + x, y, rows.minZ + z);
                if (kind == WetCaves.Kind.NONE) continue;
                int deep = wet.pool(kind, rows.minX + x, y, rows.minZ + z);
                for (int d = 0; d < deep; d++) {
                    int j = i - d * step;
                    if ((holds[j] & rows.rock[j] & rows.rock[j - step] & bit) == 0) break;
                    if ((bit & CaveRows.OWN) != 0 && z >= 0 && z < 16) {
                        LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y - d));
                        if (!section.getBlockState(x, y - d & 15, z).is(ERTags.WET_CAVE_ROCK)) break;
                        section.setBlockState(x, y - d & 15, z, water, false);
                    }
                    filled[j] |= bit;
                }
            }
        }
        for (int i = 0; i < filled.length; i++) {
            rows.rock[i] &= ~filled[i];
            rows.water[i] |= filled[i];
        }
    }

    /** Lays the rock that shows: every block of the pack's with an open one anywhere round it, or two over it. */
    private static void skin(WetCaves wet, CaveRows rows, WetCaveBiomes biomes, ChunkAccess chunk, int low, int high) {
        int step = CaveRows.WIDE;
        int[] open = new int[rows.rock.length];
        for (int i = 0; i < open.length; i++) open[i] = CaveRows.spread(~rows.rock[i] & CaveRows.ALL);
        for (int y = low; y <= high; y++) {
            LevelChunkSection section = chunk.getSection(chunk.getSectionIndex(y));
            for (int z = 0; z < 16; z++) {
                int i = rows.row(y, z), shows = ~rows.rock[i + 2 * step];
                for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) shows |= open[i + dy * step + dz];
                for (int left = rows.rock[i] & shows & CaveRows.OWN; left != 0; left &= left - 1) {
                    int bit = Integer.lowestOneBit(left), x = Integer.numberOfTrailingZeros(bit) - CaveRows.PAD;
                    WetCaves.Kind kind = biomes.ragged(rows.minX + x, y, rows.minZ + z);
                    if (kind == WetCaves.Kind.NONE || !gives(section.getBlockState(x, y & 15, z))) continue;
                    int floor = (rows.rock[i + step] & bit) == 0 ? 1 : (rows.rock[i + 2 * step] & bit) == 0 ? 2 : 9;
                    boolean under = floor < 9 && (rows.water[i + floor * step] & bit) != 0;
                    int beside = Integer.bitCount(rows.rock[i] & (bit << 1 | bit >> 1)) + ((rows.rock[i - 1] & bit) != 0 ? 1 : 0) + ((rows.rock[i + 1] & bit) != 0 ? 1 : 0);
                    boolean lies = (rows.rock[i - step] & bit) != 0 && (floor == 2 || beside >= 3);
                    section.setBlockState(x, y & 15, z, DeepMaterials.state(wet.skin(kind, rows.minX + x, y, rows.minZ + z, floor, lies, under)), false);
                }
            }
        }
    }
}
