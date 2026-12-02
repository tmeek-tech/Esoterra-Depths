package com.explorationremix.world.nether;

import com.explorationremix.config.ERConfig;
import com.mojang.serialization.Codec;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Lays {@link NetherBands} into each Nether chunk, in place of Create's own small balls of bands (taken out of the
 * Nether's biomes by {@link NetherVeinsModifier}). Once per chunk (no placement), at underground_ores as Create's were,
 * each chunk sets only its own blocks, so a lens far wider than the three by three chunks a feature may reach is drawn
 * whole, a chunk at a time. Only the Nether's base stone turns (netherrack, basalt, blackstone); does nothing when
 * Create is missing (its stones are the bands).
 */
public final class NetherBandsFeature extends Feature<NoneFeatureConfiguration> {
    /** For /remix nether: chunks that held a band, and band blocks laid, since the game started. */
    public static final AtomicLong CHUNKS = new AtomicLong(), BLOCKS = new AtomicLong();

    private static volatile BlockState[] states;

    public NetherBandsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        if (!ERConfig.INSTANCE.netherBands.get()) return false;
        BlockState[] rocks = states();
        if (rocks == null) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos own = level instanceof WorldGenRegion r ? r.getCenter() : new ChunkPos(ctx.origin());
        NetherBands bands = NetherBands.of(level.getSeed(), ctx.chunkGenerator().getMinY(), ctx.chunkGenerator().getGenDepth());
        List<NetherBands.Formation> fs = bands.near(own.x, own.z);
        if (fs.isEmpty()) return false;
        ChunkAccess ch = level.getChunk(own.x, own.z);
        int x0 = own.getMinBlockX(), z0 = own.getMinBlockZ();
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (NetherBands.Formation f : fs) { lo = Math.min(lo, f.minY); hi = Math.max(hi, f.maxY); }
        lo = Math.max(lo, ch.getMinBuildHeight());
        hi = Math.min(hi, ch.getMaxBuildHeight() - 1);
        long laid = 0;
        for (int y = lo; y <= hi; y++) {
            int si = ch.getSectionIndex(y);
            LevelChunkSection sec = ch.getSection(si);
            if (sec.hasOnlyAir()) continue;
            for (int dx = 0; dx < 16; dx++)
                for (int dz = 0; dz < 16; dz++) {
                    BlockState was = sec.getBlockState(dx, y & 15, dz);
                    if (!was.is(BlockTags.BASE_STONE_NETHER)) continue;
                    NetherBands.Rock rock = bands.at(fs, x0 + dx, y, z0 + dz);
                    if (rock == null) continue;
                    sec.setBlockState(dx, y & 15, dz, rocks[rock.ordinal()], false);
                    laid++;
                }
        }
        if (laid == 0) return false;
        CHUNKS.incrementAndGet();
        BLOCKS.addAndGet(laid);
        return true;
    }

    /** The bands' rocks by {@link NetherBands.Rock} ordinal, or null without Create's scoria and scorchia. */
    static BlockState[] states() {
        BlockState[] s = states;
        if (s != null) return s.length == 0 ? null : s;
        Block scoria = create("scoria"), scorchia = create("scorchia");
        if (scoria == null || scorchia == null) {
            states = new BlockState[0];
            return null;
        }
        s = new BlockState[NetherBands.Rock.values().length];
        for (NetherBands.Rock r : NetherBands.Rock.values()) {
            s[r.ordinal()] = switch (r) {
                case HOST -> null;
                case SCORIA -> scoria.defaultBlockState();
                case SCORCHIA -> scorchia.defaultBlockState();
                case BLACKSTONE -> Blocks.BLACKSTONE.defaultBlockState();
                case BASALT -> Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y);
                case SMOOTH_BASALT -> Blocks.SMOOTH_BASALT.defaultBlockState();
                case SOUL_SOIL -> Blocks.SOUL_SOIL.defaultBlockState();
                case SOUL_SAND -> Blocks.SOUL_SAND.defaultBlockState();
                case MAGMA -> Blocks.MAGMA_BLOCK.defaultBlockState();
            };
        }
        states = s;
        return s;
    }

    /** A block of Create's by id, or null when Create is missing. */
    static Block create(String id) {
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("create", id));
        return b == null || b == Blocks.AIR ? null : b;
    }
}
