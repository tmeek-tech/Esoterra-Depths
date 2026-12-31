package com.explorationremix.world.gen;

import com.explorationremix.world.structure.BuildingLand;
import com.explorationremix.world.terrain.BuildingGround;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.Arrays;

/**
 * How the ground round a building was moved for it (world.structure.BuildingLand), for the rough far land (0.50.8): on its yard to its foot,
 * and round that by what is worked out for every fourth column, as far as anyone asks, and lies on straight lines between those.
 */
final class SiteGround {
    private static final int LAID = 4;

    /** Null where nothing was moved. */
    @Nullable private final BuildingLand.Slopes slopes;
    private final SurfaceOracle oracle;
    /** Whether less is moved beside the ways into the caves, as it is in the game ({@link RoughColumns}). */
    private final boolean openings;
    /** The columns it may be moved in, from the first to the last one. */
    final int x0, z0, x1, z1;
    private final int side;
    /** How far up at every fourth column, the place over x first: NaN before that is worked out. */
    private final float[] up;

    SiteGround(@Nullable BuildingLand.Slopes slopes, BoundingBox box, SurfaceOracle oracle, boolean openings) {
        this.slopes = slopes;
        this.oracle = oracle;
        this.openings = openings;
        x0 = box.minX() - BuildingGround.FAR & -LAID;
        z0 = box.minZ() - BuildingGround.FAR & -LAID;
        x1 = box.maxX() + BuildingGround.FAR;
        z1 = box.maxZ() + BuildingGround.FAR;
        side = (x1 - x0) / LAID + 2;
        up = new float[slopes == null ? 0 : side * ((z1 - z0) / LAID + 2)];
        Arrays.fill(up, Float.NaN);
    }

    /** Where the first free block over the ground is at a column where that was {@code land}. */
    int above(int x, int z, int land) {
        if (slopes == null || x < x0 || z < z0 || x > x1 || z > z1) return land;
        int foot = slopes.foot(x, z);
        if (foot != Integer.MIN_VALUE) return foot;
        int i = (x - x0) / LAID, j = (z - z0) / LAID, k = i + side * j;
        double u = (x - x0) % LAID / (double) LAID, v = (z - z0) % LAID / (double) LAID;
        double near = up(k), far = v == 0 ? 0 : up(k + side);
        if (u > 0) {
            near += u * (up(k + 1) - near);
            if (v > 0) far += u * (up(k + side + 1) - far);
        }
        return land + (int) Math.round(near + v * (far - near));
    }

    private float up(int k) {
        float its = up[k];
        if (its == its) return its;
        int x = x0 + LAID * (k % side), z = z0 + LAID * (k / side);
        return up[k] = slopes.near(x, z) ? RoughColumns.with(oracle, openings, () -> (float) slopes.moved(x, z)) : 0;
    }
}
