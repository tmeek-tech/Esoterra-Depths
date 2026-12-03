package com.explorationremix.world.feature;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.common.Tags;

import java.util.concurrent.atomic.AtomicLong;

/**
 * No gold quartz above the first band (0.28.7; Taran, 2026-11-30: "Can you keep gold quartz from generating in the upper
 * caves?"). The mod lays no gold up there itself; all of it is Esoterra: Core's. That mod's {@code esoterra_core:ore_bodies}
 * goes into every overworld biome at underground_ores, with no placement, so it runs in every chunk, and draws its
 * formations by height alone: GOLD_VEINS, sheets of gold quartz specks centred from y -56 to 32 (seven cells in ten
 * under badlands, mountains and hills, three in ten anywhere else), and GOLD_VEINS_HIGH, from y 32 to 100 under the
 * badlands only, into the mesas' terracotta. Its deep veins, below y -500, are the Wasteland's and stay.
 *
 * <p>Once per chunk, last of all, every gold quartz ore in the chunk's rows from the first band's bottom up to the sky
 * goes back to the rock it was drawn in, read from its id (granite_gold_quartz_ore was drawn in granite,
 * gold_quartz_ore in stone; {@link GalleriesNoGoldFeature#rock}). That mod sets each chunk's share of a body from the
 * chunk's own pass (it clips a body to the chunk's columns), so this pass, at top_layer_modification in the same chunk,
 * comes after all of it. Sections with no gold quartz in their palette are passed over, so it costs next to nothing.
 *
 * <p>Vanilla's gold ores are not gold quartz: Native Gold ({@link NativeGoldFeature}) stays.
 */
public final class UpperNoGoldQuartzFeature extends Feature<NoneFeatureConfiguration> {
    /** For /depths gold: chunks passed over, and gold quartz ores set back to rock since the game started. */
    public static final AtomicLong CHUNKS = new AtomicLong(), CLEARED = new AtomicLong();

    public UpperNoGoldQuartzFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos own = FluidFallFeature.decorating(level, ctx.origin());
        ChunkAccess ch = level.getChunk(own.x, own.z);
        int lo = Math.max(level.getMinBuildHeight(), lowest(t)), hi = level.getMaxBuildHeight() - 1;
        CHUNKS.incrementAndGet();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int cleared = 0;
        for (int sy = lo >> 4; sy <= hi >> 4; sy++) {
            int si = ch.getSectionIndexFromSectionY(sy);
            if (si < 0 || si >= ch.getSectionsCount()) continue;
            LevelChunkSection sec = ch.getSection(si);
            if (sec.hasOnlyAir() || !sec.maybeHas(UpperNoGoldQuartzFeature::goldQuartz)) continue;
            for (int y = Math.max(lo, sy << 4); y <= Math.min(hi, (sy << 4) + 15); y++)
                for (int dx = 0; dx < 16; dx++)
                    for (int dz = 0; dz < 16; dz++) {
                        BlockState s = sec.getBlockState(dx, y & 15, dz);
                        if (!goldQuartz(s)) continue;
                        level.setBlock(pos.set(own.getMinBlockX() + dx, y, own.getMinBlockZ() + dz),
                                GalleriesNoGoldFeature.rock(s.getBlock(), y < 0 ? Blocks.DEEPSLATE : Blocks.STONE), 2);
                        cleared++;
                    }
        }
        CLEARED.addAndGet(cleared);
        return cleared > 0;
    }

    /** The lowest row the pass clears: the first band's bottom, just over the Blue Reaches (y -80). */
    static int lowest(Terrain t) { return t.shape.top(Terrain.BLUE) + 1; }

    /** A gold ore of any mod ({@code #forge:ores/gold}: Esoterra: Core's gold quartz in each of its rocks) but vanilla's. */
    static boolean goldQuartz(BlockState s) {
        return s.is(Tags.Blocks.ORES_GOLD) && !NativeGoldFeature.nativeGold(s);
    }
}
