package com.explorationremix.world.nether;

import com.explorationremix.config.ERConfig;
import com.explorationremix.registry.ERTags;
import com.mojang.serialization.Codec;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.concurrent.atomic.AtomicLong;

/**
 * Sets {@link NetherQuartzVeins} into each Nether chunk: Create's crimsite for the vein's rock, vanilla's nether quartz
 * ore for its ore, in netherrack alone (tag explorationremix:nether_vein_host; 0.33.9, Taran: "can you have them only
 * replace netherrack?"), so a vein never cuts the basalt deltas' basalt and blackstone, nylium, soul sand or soul soil.
 * Once per chunk (no placement), at underground_ores, before vanilla's Nether ores. Without Create the vein's rock stays
 * as it was and only its ore is set.
 */
public final class NetherQuartzVeinsFeature extends Feature<NoneFeatureConfiguration> {
    /** For /remix nether: chunks a vein crossed, and vein blocks set (rock, ore), since the game started. */
    public static final AtomicLong CHUNKS = new AtomicLong(), FILLER = new AtomicLong(), ORE = new AtomicLong();

    public NetherQuartzVeinsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!ERConfig.INSTANCE.netherQuartzVeins.get()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos own = level instanceof WorldGenRegion r ? r.getCenter() : new ChunkPos(ctx.origin());
        NetherQuartzVeins veins = NetherQuartzVeins.of(level.getSeed(), ctx.chunkGenerator().getMinY(), ctx.chunkGenerator().getGenDepth());
        ChunkAccess ch = level.getChunk(own.x, own.z);
        Block crimsite = create("crimsite");
        BlockState filler = crimsite == null ? null : crimsite.defaultBlockState();
        BlockState ore = Blocks.NETHER_QUARTZ_ORE.defaultBlockState(), block = Blocks.QUARTZ_BLOCK.defaultBlockState();
        long[] set = new long[2];
        int minY = ch.getMinBuildHeight(), maxY = ch.getMaxBuildHeight() - 1;
        veins.chunk(own.x, own.z, (x, y, z, part) -> {
            if (y < minY || y > maxY) return;
            BlockState to = switch (part) {
                case FILLER -> filler;
                case ORE -> ore;
                case BLOCK -> block;
            };
            if (to == null) return;
            LevelChunkSection sec = ch.getSection(ch.getSectionIndex(y));
            BlockState was = sec.getBlockState(x & 15, y & 15, z & 15);
            if (!was.is(ERTags.NETHER_VEIN_HOST)) return;
            sec.setBlockState(x & 15, y & 15, z & 15, to, false);
            set[part == NetherQuartzVeins.Part.FILLER ? 0 : 1]++;
        });
        if (set[0] + set[1] == 0) return false;
        CHUNKS.incrementAndGet();
        FILLER.addAndGet(set[0]);
        ORE.addAndGet(set[1]);
        return true;
    }

    /** A block of Create's by its id, or null without Create. */
    static Block create(String id) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", id));
        return b == null || b == Blocks.AIR ? null : b;
    }
}
