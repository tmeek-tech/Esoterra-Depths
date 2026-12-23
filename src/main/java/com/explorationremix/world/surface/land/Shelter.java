package com.explorationremix.world.surface.land;

import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import java.util.List;

/**
 * The structures round a chunk, which the lands that shape their ground leave standing on ground of their own (0.42.0 in
 * {@link DryGroundFeature}, shared with the wet lands in 0.44.0). A structure's place is known before any chunk near it is
 * made, so every chunk keeps clear of it alike.
 */
record Shelter(List<BoundingBox> built) {
    static Shelter round(WorldGenLevel level, int x0, int z0) { return new Shelter(DryGroundFeature.structures(level, x0, z0)); }

    /** 0 beside a structure that reaches the ground here, 1 from 28 blocks off it. */
    double at(int x, int y, int z) {
        double s = 1;
        for (BoundingBox b : built) {
            if (b.maxY() < y - 10) continue;
            double dx = Math.max(0, Math.max(b.minX() - x, x - b.maxX())), dz = Math.max(0, Math.max(b.minZ() - z, z - b.maxZ()));
            double d = Math.hypot(dx, dz);
            if (d < 28) s = Math.min(s, DuneField.smooth((d - 5) / 23.0));
        }
        return s;
    }
}
