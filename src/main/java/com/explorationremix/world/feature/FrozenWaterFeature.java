package com.explorationremix.world.feature;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.DeepBiomes;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.FrozenWater;
import com.explorationremix.world.terrain.Shape;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import it.unimi.dsi.fastutil.longs.Long2ByteOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.FluidTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkStatus;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.ArrayList;
import java.util.List;

/**
 * The cold caves' frozen lakes and falls (0.27.7, Taran: "Can you make it so that lakes and waterfalls in ice caves are
 * frozen?"), from {@link FrozenWater}: once per chunk, last of the cold caves' features, so it meets the water as every
 * other feature left it (the pack's lakes, the shapes' pools, vanilla's springs and the mod's falls, whose columns are
 * set down at once). The cold caves are the Frost Fern Grotto, the frozen Root Vaults and the sinkholes under snowy
 * ground; the 0.4 to 0.20 ice sheets and rims over their pools, which froze only some of the water in round patches,
 * gave way to it.
 *
 * <p>A chunk freezes its own still water, and the water near it in chunks already decorated that pours (a source one of
 * its fall features set into a wall over the edge), and writes up to {@link FrozenWater#REACH} blocks into the chunks
 * round it. A waterlogged block that would let its water out (a puddle slab with open space by it, on a side its shape
 * leaves open) is dried, its own and those near it in chunks decorated before, where this chunk's features may have
 * opened the space by them.
 * Vanilla's ice takes the lakes, so a torch melts them back as in vanilla; the falls take {@link ERBlocks#WATERFALL_ICE},
 * which never melts, so no water ever runs from them.
 *
 * <p>The freeze sees the blocks as the game's water will once the world is played: sand or gravel that would drop into
 * open space or running water is open (the first touch drops it, a whole column at once, and the water it held runs),
 * and a dry slab Terrain Slabs laid is one water washes out ({@link TerrainSlabsCompat#washable}), so still water under
 * rock held in only by one freezes white. In the rig worlds these left pockets of water at lake edges, and a lake
 * drained through a plug of gravel.
 */
public final class FrozenWaterFeature extends Feature<NoneFeatureConfiguration> {
    /** How far into the chunks round it a chunk looks for water that pours: the fall feature's search, and its front. */
    static final int SPILL = 12;
    /** How deep a column of sand or gravel is followed down to its foot, to see whether it would drop. */
    private static final int FALLING_COLUMN = 32;
    /** How near a way's corridor no ice goes (rime, a cone, an icicle, a fall's block). */
    private static final double WAY_MARGIN = 1.0;
    private static final ResourceLocation ICICLE = new ResourceLocation("immersive_weathering", "icicle");
    /** Immersive Weathering's icy biomes, outside which its icicles melt by day. */
    private static final TagKey<Biome> ICY = TagKey.create(Registries.BIOME, new ResourceLocation("immersive_weathering", "icy"));

    private static volatile FrozenWater freeze;

    public FrozenWaterFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    private static FrozenWater freeze(long seed) {
        FrozenWater f = freeze;
        if (f == null || f.seed() != seed) freeze = f = new FrozenWater(seed);
        return f;
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        Shape shape = DeepWorld.shape();
        if (t == null || shape == null || !DeepWorld.installed()) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ();
        int lo = Math.max(level.getMinBuildHeight(), shape.packFloor), hi = level.getMaxBuildHeight() - 1;
        Block icicleBlock = ForgeRegistries.BLOCKS.getValue(ICICLE);
        BlockState icicle = icicleBlock == null || icicleBlock == Blocks.AIR ? null : icicleBlock.defaultBlockState();
        if (icicle != null && (!icicle.hasProperty(PointedDripstoneBlock.TIP_DIRECTION) || !icicle.hasProperty(PointedDripstoneBlock.THICKNESS)))
            icicle = null;
        else if (icicle != null && icicle.hasProperty(BlockStateProperties.WATERLOGGED))
            icicle = icicle.setValue(BlockStateProperties.WATERLOGGED, false);
        Block fallIce = ERBlocks.WATERFALL_ICE.get();
        Block icicleKind = icicle == null ? null : icicleBlock;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        Cold cold = new Cold(level);

        // the water: this chunk's still water, and the water of chunks already decorated near it
        LongArrayList own = new LongArrayList(), spill = new LongArrayList();
        List<BlockPos> wet = new ArrayList<>();
        for (int cx = cp.x - 1; cx <= cp.x + 1; cx++) for (int cz = cp.z - 1; cz <= cp.z + 1; cz++) {
            boolean self = cx == cp.x && cz == cp.z;
            ChunkAccess c = level.getChunk(cx, cz);
            if (!self && !c.getStatus().isOrAfter(ChunkStatus.FEATURES)) continue;
            int ax = Math.max(cx << 4, x0 - SPILL), bx = Math.min((cx << 4) + 15, x0 + 15 + SPILL);
            int az = Math.max(cz << 4, z0 - SPILL), bz = Math.min((cz << 4) + 15, z0 + 15 + SPILL);
            scan(c, ax, bx, az, bz, lo, hi, cold, self ? own : spill, wet);
        }
        if (own.isEmpty() && spill.isEmpty() && wet.isEmpty()) return false;

        boolean[] any = {false};
        // a waterlogged block that shows its water, or would let it out, is dried first (open space by it, or a laid slab
        // beside or under it that its water would wash out): this chunk's, and those near it in chunks decorated before,
        // whose own freeze came before what this chunk's features opened by them. Drying a laid slab leaves one that water
        // washes out, so the rest are looked at again until none changes.
        for (boolean dried = true; dried; ) {
            dried = false;
            for (int i = 0; i < wet.size(); i++) {
                BlockPos p = wet.get(i);
                BlockState s = level.getBlockState(p);
                boolean still = s.hasProperty(BlockStateProperties.WATERLOGGED) && s.getValue(BlockStateProperties.WATERLOGGED);
                if (still && !opens(level, p, s, pos, fallIce, icicleKind)) continue;
                if (still) {
                    level.setBlock(p, s.setValue(BlockStateProperties.WATERLOGGED, false), 2);
                    any[0] = true;
                    dried = true;
                }
                wet.set(i, wet.get(wet.size() - 1));
                wet.remove(wet.size() - 1);
                i--;
            }
        }

        SurfaceOracle oracle = DeepWorld.oracle();
        FrozenWater.World world = new FrozenWater.World() {
            @Override
            public int kind(int x, int y, int z) { return kindAt(level, pos.set(x, y, z), fallIce, icicleKind); }

            @Override
            public boolean icy(int x, int y, int z) { return cold.icy(x, y, z); }

            @Override
            public boolean icicles(int x, int y, int z) { return cold.icicles(x, y, z); }

            @Override
            public double iciness(int x, int y, int z) {
                if (!cold.grotto(x, y, z)) return 0;
                return t.palette.grottoIce(x, y, z, oracle != null ? oracle.low(x, z) : shape.packFloor + 128);
            }

            @Override
            public boolean way(int x, int z, int y0, int y1) { return Walkway.near(x, z, y0, y1, WAY_MARGIN); }

            @Override
            public boolean washes(int x, int y, int z) { return TerrainSlabsCompat.washable(level.getBlockState(pos.set(x, y, z))); }
        };
        BlockState lakeIce = Blocks.ICE.defaultBlockState(), packed = Blocks.PACKED_ICE.defaultBlockState(),
                blue = Blocks.BLUE_ICE.defaultBlockState(), fall = fallIce.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockState icicleState = icicle;
        FrozenWater.Sink sink = new FrozenWater.Sink() {
            @Override
            public void lake(int x, int y, int z, boolean isPacked) {
                if (!near(cp, x, z)) return;
                BlockState s = level.getBlockState(pos.set(x, y, z));
                if (kind(s, fallIce, icicleKind) != FrozenWater.WATER || s.is(Blocks.ICE)) return;
                set(isPacked ? packed : lakeIce);
            }

            @Override
            public void fall(int x, int y, int z) {
                if (!near(cp, x, z) || kindAt(level, pos.set(x, y, z), fallIce, icicleKind) == FrozenWater.SOLID) return;
                set(fall);
            }

            @Override
            public void rime(int x, int y, int z, boolean isBlue) {
                if (!near(cp, x, z) || kindAt(level, pos.set(x, y, z), fallIce, icicleKind) != FrozenWater.OPEN) return;
                set(isBlue ? blue : packed);
            }

            @Override
            public void icicle(int x, int y, int z, int index, int length) {
                if (icicleState == null || !near(cp, x, z) || !level.getBlockState(pos.set(x, y, z)).isAir()) return;
                set(icicleState.setValue(PointedDripstoneBlock.TIP_DIRECTION, Direction.DOWN)
                        .setValue(PointedDripstoneBlock.THICKNESS, PointedPatchFeature.thickness(index, length)));
            }

            @Override
            public void clear(int x, int y, int z) {
                if (!near(cp, x, z)) return;
                BlockState s = level.getBlockState(pos.set(x, y, z));
                if (s.is(Blocks.WATER) && !s.getFluidState().isSource()) set(air);
            }

            private void set(BlockState s) {
                level.setBlock(pos, s, 2);
                any[0] = true;
            }
        };
        freeze(level.getSeed()).chunk(x0, z0, lo, hi, own.toLongArray(), spill.toLongArray(), world, sink);
        return any[0];
    }

    /**
     * Whether a waterlogged block shows its water or would let it out: open space by it, or a laid slab beside or under
     * it that its water would wash out, on a side its own shape leaves open (a bottom slab's water neither shows nor
     * runs through its floor, so one over a shaft keeps it; dried, it would be a slab the water beside it washes out).
     */
    private static boolean opens(WorldGenLevel level, BlockPos p, BlockState s, BlockPos.MutableBlockPos pos, Block fallIce,
                                 Block icicle) {
        VoxelShape shape = s.getCollisionShape(level, p);
        for (Direction d : Direction.values()) {
            if (Block.isFaceFull(shape, d)) continue;
            if (kindAt(level, pos.setWithOffset(p, d), fallIce, icicle) == FrozenWater.OPEN) return true;
            BlockState n = level.getBlockState(pos);
            if (d != Direction.UP && TerrainSlabsCompat.washable(n)
                    && !Shapes.mergedFaceOccludes(shape, n.getCollisionShape(level, pos), d)) return true;
        }
        return false;
    }

    /** Whether a column lies in the chunks a chunk's features may change (its own and the eight round it). */
    private static boolean near(ChunkPos cp, int x, int z) {
        return Math.abs((x >> 4) - cp.x) <= 1 && Math.abs((z >> 4) - cp.z) <= 1;
    }

    /**
     * The still water of part of a chunk in the cold caves, as keys (a block of water, or a plant growing in it:
     * kelp, sea grass); its waterlogged blocks there into {@code wet}. Flowing water is left out: it is what a fall
     * feature set down, and the runs go through it.
     */
    private static void scan(ChunkAccess c, int ax, int bx, int az, int bz, int lo, int hi, Cold cold, LongArrayList out,
                             List<BlockPos> wet) {
        LevelChunkSection[] sections = c.getSections();
        int cx = c.getPos().getMinBlockX(), cz = c.getPos().getMinBlockZ();
        for (int i = 0; i < sections.length; i++) {
            LevelChunkSection sec = sections[i];
            if (sec.hasOnlyAir()) continue;
            int sy = c.getSectionYFromSectionIndex(i) << 4;
            if (sy + 15 < lo || sy > hi) continue;
            if (!sec.getStates().maybeHas(s -> !s.getFluidState().isEmpty())) continue;
            for (int ly = 0; ly < 16; ly++) {
                int y = sy + ly;
                if (y < lo || y > hi) continue;
                for (int lz = 0; lz < 16; lz++) {
                    int z = cz + lz;
                    if (z < az || z > bz) continue;
                    for (int lx = 0; lx < 16; lx++) {
                        int x = cx + lx;
                        if (x < ax || x > bx) continue;
                        BlockState s = sec.getBlockState(lx, ly, lz);
                        FluidState f = s.getFluidState();
                        if (f.isEmpty() || !f.is(FluidTags.WATER)) continue;
                        if (s.hasProperty(BlockStateProperties.WATERLOGGED)) {
                            if (cold.icy(x, y, z)) wet.add(new BlockPos(x, y, z));
                            continue;
                        }
                        if (!f.isSource() || !cold.icy(x, y, z)) continue;
                        out.add(FrozenWater.key(x, y, z));
                    }
                }
            }
        }
    }

    /**
     * What a block is to the freeze ({@link FrozenWater.World#kind}): still water (or a plant in it, or a frozen
     * lake's ice), open (air, flowing water, and what flowing water runs into: plants, snow layers), or rock (anything
     * else: a waterlogged or waterloggable block, which flowing water cannot enter, ice that is not a lake's, an icicle).
     */
    static int kind(BlockState s, Block fallIce, Block icicle) {
        FluidState f = s.getFluidState();
        if (!f.isEmpty()) {
            if (!f.is(FluidTags.WATER) || s.hasProperty(BlockStateProperties.WATERLOGGED)) return FrozenWater.SOLID;
            return f.isSource() ? FrozenWater.WATER : FrozenWater.OPEN;
        }
        if (s.isAir()) return FrozenWater.OPEN;
        if (s.is(Blocks.ICE) || s.is(Blocks.FROSTED_ICE)) return FrozenWater.WATER;
        if (s.is(fallIce) || icicle != null && s.is(icicle) || s.hasProperty(BlockStateProperties.WATERLOGGED)) return FrozenWater.SOLID;
        return s.canBeReplaced() || !s.blocksMotion() ? FrozenWater.OPEN : FrozenWater.SOLID;
    }

    /**
     * {@link #kind} of the block at {@code pos}, where sand or gravel that would drop into open space is open: with air
     * or running water under it, or on a column of it with that under its foot, which drops whole. The first touch drops
     * it (water flowing by, a step), and water it held in would run: a plug of gravel in a lake's floor over a shaft.
     * Sand or gravel over still water only sinks, and the water closes over it, so it stays rock to the freeze. Leaves
     * {@code pos} as it was.
     */
    private static int kindAt(WorldGenLevel level, BlockPos.MutableBlockPos pos, Block fallIce, Block icicle) {
        BlockState s = level.getBlockState(pos);
        int k = kind(s, fallIce, icicle);
        if (k != FrozenWater.SOLID || !(s.getBlock() instanceof FallingBlock)) return k;
        int y0 = pos.getY();
        boolean free = false;
        for (int i = 0; i < FALLING_COLUMN && pos.getY() > level.getMinBuildHeight(); i++) {
            BlockState under = level.getBlockState(pos.move(Direction.DOWN));
            if (under.getBlock() instanceof FallingBlock) continue;
            free = FallingBlock.isFree(under) && !under.getFluidState().isSource();
            break;
        }
        pos.setY(y0);
        return free ? FrozenWater.OPEN : k;
    }

    /** The cold caves, read from the biomes (by their four-block cells) and the sinkholes' cold ground. */
    private static final class Cold {
        private static final byte GROTTO = 1, VAULTS = 2, SINKHOLE = 4, ICY_TAG = 8, READ = 16;
        private final WorldGenLevel level;
        private final Long2ByteOpenHashMap cells = new Long2ByteOpenHashMap();

        Cold(WorldGenLevel level) { this.level = level; }

        private byte cell(int x, int y, int z) {
            int qx = x >> 2, qy = y >> 2, qz = z >> 2;
            long k = FrozenWater.key(qx, qy, qz);
            byte b = cells.get(k);
            if (b != 0) return b;
            Holder<Biome> h = level.getNoiseBiome(qx, qy, qz);
            b = READ;
            if (h.is(DeepBiomes.FROST_FERN_GROTTO)) b |= GROTTO;
            else if (h.is(DeepBiomes.FROZEN_ROOTVAULTS)) b |= VAULTS;
            else if (h.is(DeepBiomes.SINKHOLE)) b |= SINKHOLE;
            if (h.is(ICY)) b |= ICY_TAG;
            cells.put(k, b);
            return b;
        }

        boolean grotto(int x, int y, int z) { return (cell(x, y, z) & GROTTO) != 0; }

        /** In the grotto or a frozen Root Vault, or in a sinkhole under snowy ground. */
        boolean icy(int x, int y, int z) {
            byte b = cell(x, y, z);
            if ((b & (GROTTO | VAULTS)) != 0) return true;
            return (b & SINKHOLE) != 0 && coldSinkhole(x, z);
        }

        boolean icicles(int x, int y, int z) { return (cell(x, y, z) & ICY_TAG) != 0; }

        /** A sinkhole under snowy ground, as the shapes (or the planned entrances) tell it: the sinkholes' cold look. */
        private static boolean coldSinkhole(int x, int z) {
            UpperShapes sh = DeepWorld.shapes();
            if (sh != null) return sh.cold(x, z);
            Entrances e = DeepWorld.entrances();
            if (e == null) return false;
            Entrances.Site s = e.siteAt(x, z);
            return s != null && s.cold;
        }
    }
}
