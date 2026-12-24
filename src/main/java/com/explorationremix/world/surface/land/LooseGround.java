package com.explorationremix.world.surface.land;

import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import it.unimi.dsi.fastutil.longs.LongLists;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * Finds the ground a way into the caves left hanging (0.45.8). Where two openings lie side by side, or the real ground
 * differs from the estimate the shapes go by, a piece of turf over a way can be cut off all round. Such a piece has come
 * down long ago: {@link CaveRimFeature} takes it away before it dresses the rims.
 */
final class LooseGround {
    /** How far under a column's top a hollow may lie for the ground over it to be looked at. */
    static final int ROOF = 8;
    /** The most blocks a loose piece has: one that goes on past them is the land. */
    static final int MOST = 600;

    /** The ground: whether a block is solid. */
    interface Ground { boolean solid(BlockPos p); }

    private final Ground ground;
    private final int x0, z0, x1, z1;
    /** Blocks known to hang on to the land. */
    private final LongOpenHashSet held = new LongOpenHashSet();

    /** Looks no further than the columns from (x0, z0) to (x1, z1): what reaches past them is the land. */
    LooseGround(Ground ground, int x0, int z0, int x1, int z1) {
        this.ground = ground;
        this.x0 = x0;
        this.z0 = z0;
        this.x1 = x1;
        this.z1 = z1;
    }

    /**
     * The blocks of the ground at a column's {@code top}, if a hollow lies under it and nothing joins it to the land by a
     * side; none if it is whole.
     */
    LongList at(BlockPos top) {
        if (!ground.solid(top)) return LongLists.EMPTY_LIST;
        int thick = 1;
        while (thick <= ROOF && ground.solid(top.below(thick))) thick++;
        if (thick > ROOF || held.contains(top.asLong())) return LongLists.EMPTY_LIST;
        LongArrayList piece = new LongArrayList();
        LongOpenHashSet seen = new LongOpenHashSet();
        piece.add(top.asLong());
        seen.add(top.asLong());
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < piece.size(); i++) {
            long from = piece.getLong(i);
            for (Direction d : Direction.values()) {
                p.set(from).move(d);
                long at = p.asLong();
                if (seen.contains(at) || !ground.solid(p)) continue;
                if (held.contains(at) || piece.size() >= MOST || p.getX() < x0 || p.getX() > x1 || p.getZ() < z0 || p.getZ() > z1) {
                    held.addAll(seen);
                    return LongLists.EMPTY_LIST;
                }
                seen.add(at);
                piece.add(at);
            }
        }
        return piece;
    }
}
