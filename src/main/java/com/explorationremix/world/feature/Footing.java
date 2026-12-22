package com.explorationremix.world.feature;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.ArrayDeque;

/**
 * Takes away what a change of the rock leaves hanging in the air while the world generates (0.43.2; Taran, 2026-12-22, on
 * the Blue Reaches: "Fix the floating plants and blue lichen."). A feature writes its blocks without telling the blocks
 * round them, so when a late pass takes a block out of the rock (the walking ways' corridors, {@link OpenWayFeature}) or
 * puts half a block in its place (Terrain Slabs' slabs under a ceiling's steps, {@link TerrainSlabsCompat}), the plant
 * that stood on it, the vine that hung from it and the lichen on its face stayed where they were, in the air, until
 * something beside them changed in play. Counted on seed 8675309 before this (178 chunks of the Blue Reaches): 27 plants
 * and 20 sheets of lichen over the corridors, and 4 sheets under slabs.
 */
public final class Footing {
    private Footing() {}

    /**
     * The block at {@code pos} has just been taken out or changed: whatever grew on it, of the six blocks round it, and
     * no longer can goes, and what stood on or hung from that in turn. A sheet (lichen, frost, a sculk vein) loses only
     * the face that lay on it, and goes with its last one. A slab Terrain Slabs laid goes with the rock it lay on.
     */
    public static void settle(WorldGenLevel level, BlockPos pos) {
        ArrayDeque<BlockPos> changed = new ArrayDeque<>();
        changed.add(pos.immutable());
        for (BlockPos at = changed.poll(); at != null; at = changed.poll()) {
            for (Direction d : Direction.values()) {
                BlockPos n = at.relative(d);
                if (!within(level, n)) continue;
                BlockState s = level.getBlockState(n);
                if (s.isAir() || holds(level, at, d, n, s)) continue;
                BlockState left = s.getBlock() instanceof MultifaceBlock
                        ? s.updateShape(d.getOpposite(), level.getBlockState(at), level, n, at) : Blocks.AIR.defaultBlockState();
                // a plant under water leaves its water, as when it is broken
                if (left.isAir()) left = s.getFluidState().isEmpty() ? Blocks.CAVE_AIR.defaultBlockState() : s.getFluidState().createLegacyBlock();
                level.setBlock(n, left, 2);
                changed.add(n);
            }
        }
    }

    /** Whether what stands at {@code n}, in direction {@code d} from the changed block at {@code at}, still has its footing. */
    private static boolean holds(WorldGenLevel level, BlockPos at, Direction d, BlockPos n, BlockState s) {
        if (s.getBlock() instanceof MultifaceBlock)
            return !MultifaceBlock.hasFace(s, d.getOpposite()) || MultifaceBlock.canAttachTo(level, d.getOpposite(), at, level.getBlockState(at));
        // a laid slab lies on the block under it, or hangs from the one over it
        if (TerrainSlabsCompat.laidOn(s) == d.getOpposite()) return level.getBlockState(at).isFaceSturdy(level, at, d);
        return s.canSurvive(level, n);
    }

    /** Whether the level can read and write here: a region of chunks being made only as far as one chunk from its middle. */
    private static boolean within(WorldGenLevel level, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) return false;
        int cx = SectionPos.blockToSectionCoord(pos.getX()), cz = SectionPos.blockToSectionCoord(pos.getZ());
        if (!level.hasChunk(cx, cz)) return false;
        if (!(level instanceof WorldGenRegion region)) return true;
        ChunkPos middle = region.getCenter();
        return Math.abs(cx - middle.x) <= 1 && Math.abs(cz - middle.z) <= 1;
    }
}
