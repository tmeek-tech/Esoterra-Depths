package com.explorationremix.world.surface.land;

import net.minecraft.core.BlockPos;

import java.util.ArrayList;
import java.util.List;

/** The heaved ground and the path of one root, independent of the order the blocks are placed in. */
final class KnollShape {
    private KnollShape() {}

    /** Blend the slope into a level 3 by 3 crown for the old oak, tapering back to the original ground. */
    static int rise(int dx, int dz, double radius, int height, int slope) {
        if (Math.abs(dx) <= 1 && Math.abs(dz) <= 1) return height - slope;
        double d = Math.hypot(dx, dz) / radius;
        if (d >= 1) return 0;
        return Math.max(0, (int) Math.round((height - slope) * Math.pow(1 - d * d, 1.3)));
    }

    /**
     * The root hugs the flank to the foot of the hill, then springs up once and dives into its anchor.
     * Follow the line across the grid one face at a time. Rise before crossing and descend after crossing
     * to leave walking space under the arch. A cliff is too steep for a root to follow.
     */
    static List<BlockPos> root(BlockPos base, int height, BlockPos anchor, double span, double arch) {
        int dx = anchor.getX() - base.getX(), dz = anchor.getZ() - base.getZ();
        int slope = anchor.getY() - base.getY();
        double length = Math.hypot(dx, dz);
        if (Math.abs(slope) > 3 || length > 16 || length <= span) return List.of();
        double foot = length - span;
        int x = 0, z = 0, y = height + 1;
        List<BlockPos> out = new ArrayList<>();
        out.add(base.above(y));
        while (x != dx || z != dz) {
            // Compare the distances to the next X and Z boundaries, including on an exact diagonal.
            boolean crossX = (2 * Math.abs(x) + 1) * Math.abs(dz) <= (2 * Math.abs(z) + 1) * Math.abs(dx);
            int nx = crossX ? x + Integer.signum(dx) : x, nz = crossX ? z : z + Integer.signum(dz);
            double d = (nx * dx + nz * dz) / length;
            double lift = d < foot ? (height + 1) * Math.pow(1 - d * d / (foot * foot), 1.3)
                    : arch * Math.sin(Math.PI * (d - foot) / span);
            int next = (int) Math.round(slope * d / length + lift);
            while (y < next) out.add(base.offset(x, ++y, z));
            x = nx;
            z = nz;
            out.add(base.offset(x, y, z));
            while (y > next) out.add(base.offset(x, --y, z));
        }
        return out;
    }
}
