package com.explorationremix.client.ragdoll;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The blocks round a fallen body as its physics sees them (client.ragdoll, 0.32.x): each block's collision boxes and the
 * fluids, in the body's coordinates (blocks from its origin). A block in a chunk this game has not loaded is solid, so
 * a body never falls out of the world through one.
 */
final class RagWorld implements RagSim.World {
    private final Level level;
    double ox, oy, oz;
    private final BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();

    RagWorld(Level level, double ox, double oy, double oz) {
        this.level = level;
        this.ox = ox;
        this.oy = oy;
        this.oz = oz;
    }

    @Override
    public void boxes(double x0, double y0, double z0, double x1, double y1, double z1, RagSim.BoxSink sink) {
        int bx0 = Mth.floor(x0 + ox), by0 = Mth.floor(y0 + oy), bz0 = Mth.floor(z0 + oz);
        int bx1 = Mth.floor(x1 + ox), by1 = Mth.floor(y1 + oy), bz1 = Mth.floor(z1 + oz);
        // never a huge sweep (a body flung far in one tick is stopped by what is near it)
        if (bx1 - bx0 > 24 || by1 - by0 > 24 || bz1 - bz0 > 24) return;
        for (int x = bx0; x <= bx1; x++)
            for (int z = bz0; z <= bz1; z++) {
                boolean loaded = level.hasChunk(x >> 4, z >> 4);
                for (int y = by0; y <= by1; y++) {
                    double px = x - ox, py = y - oy, pz = z - oz;
                    if (!loaded) {
                        sink.box(px, py, pz, px + 1, py + 1, pz + 1);
                        continue;
                    }
                    if (y < level.getMinBuildHeight() || y >= level.getMaxBuildHeight()) continue;
                    m.set(x, y, z);
                    BlockState st = level.getBlockState(m);
                    if (st.isAir()) continue;
                    VoxelShape sh = st.getCollisionShape(level, m, CollisionContext.empty());
                    if (sh.isEmpty()) continue;
                    sh.forAllBoxes((a, b, c, d, e, f) -> sink.box(px + a, py + b, pz + c, px + d, py + e, pz + f));
                }
            }
    }

    @Override
    public int fluid(double x, double y, double z) {
        double wy = y + oy;
        m.set(Mth.floor(x + ox), Mth.floor(wy), Mth.floor(z + oz));
        if (!level.hasChunk(m.getX() >> 4, m.getZ() >> 4)) return 0;
        FluidState fs = level.getFluidState(m);
        if (fs.isEmpty()) return 0;
        if (wy - m.getY() > fs.getHeight(level, m)) return 0;
        return fs.is(FluidTags.LAVA) ? 2 : 1;
    }

    @Override
    public double surface(double x, double y, double z) {
        int bx = Mth.floor(x + ox), by = Mth.floor(y + oy), bz = Mth.floor(z + oz);
        if (!level.hasChunk(bx >> 4, bz >> 4)) return Double.NaN;
        m.set(bx, by, bz);
        if (!level.getFluidState(m).is(FluidTags.WATER)) return Double.NaN;
        // up the column to its top block (no further than a few blocks: from deeper it rises until it is that near)
        for (int k = 0; k < 8; k++) {
            m.set(bx, by + k + 1, bz);
            if (!level.getFluidState(m).is(FluidTags.WATER)) {
                m.set(bx, by + k, bz);
                return by + k + level.getFluidState(m).getHeight(level, m) - oy;
            }
        }
        return by + 8 - oy;
    }

    /** The block a point rests on (the one under it, or the one it is in if that is not air). */
    BlockState under(double x, double y, double z, BlockPos.MutableBlockPos out) {
        out.set(Mth.floor(x + ox), Mth.floor(y + oy - 0.05), Mth.floor(z + oz));
        BlockState st = level.getBlockState(out);
        if (st.isAir()) {
            out.move(0, -1, 0);
            st = level.getBlockState(out);
        }
        return st;
    }
}
