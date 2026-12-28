package com.explorationremix.world.feature;

import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERElements;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Terrain;
import com.mojang.serialization.Codec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Blacklight Caps in the Deep Gardens (0.47.0; Taran: "Can you also add a mushroom to the Deep Gardens that emits UV
 * light?"): rings and huddles of a dozen or two on the bare rock between the neon, all over the vent field. They grow
 * where the rock feeds them: in two groves of three the floor under them holds an ore that looks like the rock round it
 * and glows in their light, with Esoterra: Core, whose scheelite glows blue-white and whose powellite glows yellow. So a
 * grove shows what it stands on, and nothing there without that mod is missed.
 *
 * <p>Which places have a grove, and which ore, by hash on a grid of the world, so every chunk agrees; each chunk grows its
 * own part, last of all, on the floors it ends up with.
 */
public final class BlacklightCapsFeature extends Feature<NoneFeatureConfiguration> {
    /** One grove at most to a box of this many blocks and rows, and in what share of the boxes. */
    static final int CELL = 26, ROWS = 24;
    static final double SHARE = 0.4;
    /** How far a grove reaches from its middle, and how far down its ore goes. */
    private static final double LEAST = 3, MOST = 6;
    private static final int ORE_DEEP = 3;
    private static final long SALT = 0x426C61636B6C6974L;
    private static final ResourceLocation[] ORES = {new ResourceLocation("esoterra_core", "deepslate_scheelite_ore"), new ResourceLocation("esoterra_core", "deepslate_powellite_ore")};

    public BlacklightCapsFeature(Codec<NoneFeatureConfiguration> codec) { super(codec); }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> ctx) {
        Terrain t = DeepWorld.terrain();
        if (t == null || !DeepWorld.installed() || t.gardens == null) return false;
        WorldGenLevel level = ctx.level();
        ChunkPos cp = new ChunkPos(ctx.origin());
        int x0 = cp.getMinBlockX(), z0 = cp.getMinBlockZ(), bottom = t.shape.bottom(Terrain.GARDENS) + 1, top = t.shape.top(Terrain.GARDENS) - 1;
        long seed = t.seed ^ SALT;
        boolean any = false;
        int reach = (int) Math.ceil(MOST) + 1;
        for (int i = Math.floorDiv(x0 - reach, CELL); i <= Math.floorDiv(x0 + 16 + reach, CELL); i++)
            for (int k = Math.floorDiv(z0 - reach, CELL); k <= Math.floorDiv(z0 + 16 + reach, CELL); k++)
                for (int j = 0; bottom + j * ROWS < top; j++) {
                    long h = Hashing.mix(seed, i, j, k);
                    if (Hashing.unit(h) >= SHARE) continue;
                    any |= grove(level, h, i, k, bottom + j * ROWS, Math.min(top, bottom + (j + 1) * ROWS), x0, z0);
                }
        return any;
    }

    /** The part of a grove in the chunk at (x0, z0), on every floor from row {@code lo} up to {@code hi}. */
    private static boolean grove(WorldGenLevel level, long h, int i, int k, int lo, int hi, int x0, int z0) {
        double r = Hashing.range(Hashing.mix(h, 1, 0, 0), LEAST, MOST);
        double cx = (i + Hashing.unit(Hashing.mix(h, 2, 0, 0))) * CELL, cz = (k + Hashing.unit(Hashing.mix(h, 3, 0, 0))) * CELL;
        // half of them are rings, as a mushroom's threads spread out and leave the middle spent
        boolean ring = Hashing.unit(Hashing.mix(h, 4, 0, 0)) < 0.5;
        double which = Hashing.unit(Hashing.mix(h, 5, 0, 0));
        BlockState ore = which < 1 / 3.0 ? null : BuiltInRegistries.BLOCK.getOptional(ORES[which < 2 / 3.0 ? 0 : 1]).map(Block::defaultBlockState).orElse(null);
        BlockState cap = ERElements.BLACKLIGHT_CAP.get().defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        boolean any = false;
        for (int x = Math.max(x0, (int) (cx - r - 1)); x <= Math.min(x0 + 15, (int) (cx + r + 1)); x++)
            for (int z = Math.max(z0, (int) (cz - r - 1)); z <= Math.min(z0 + 15, (int) (cz + r + 1)); z++) {
                double q = Math.hypot(x + 0.5 - cx, z + 0.5 - cz) / r;
                if (q > 1.15) continue;
                double caps = q > 1 ? 0 : ring ? 0.62 - 2.2 * Math.abs(q - 0.72) : 0.5 * (1 - q * q), much = 0.62 * (1.15 - q);
                for (int y = lo; y < hi; y++) {
                    if (!level.getBlockState(p.set(x, y, z)).isAir() || !level.getBlockState(p.set(x, y + 1, z)).isAir() || !ground(level.getBlockState(p.set(x, y - 1, z)))) continue;
                    if (ore != null)
                        for (int d = 1; d <= ORE_DEEP; d++)
                            if (level.getBlockState(p.set(x, y - d, z)).is(Blocks.DEEPSLATE) && Hashing.unit(Hashing.mix(h, x, y - d, z)) < much) level.setBlock(p, ore, 2);
                    if (Hashing.unit(Hashing.mix(h ^ SALT, x, y, z)) >= caps) continue;
                    level.setBlock(p.set(x, y, z), cap, 2);
                    any = true;
                }
            }
        return any;
    }

    /** Bare rock, with none of the vents' neon on it. */
    private static boolean ground(BlockState s) {
        return s.is(Blocks.DEEPSLATE) || s.is(Blocks.COBBLED_DEEPSLATE) || s.is(Blocks.BLACKSTONE) || s.is(ERBlocks.BLACK_DRIPSTONE.get());
    }
}
