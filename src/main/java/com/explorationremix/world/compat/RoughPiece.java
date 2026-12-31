package com.explorationremix.world.compat;

import com.explorationremix.world.surface.land.LaysGround;
import com.explorationremix.world.terrain.Hashing;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.util.Mth;

/**
 * A piece of rough far land while Distant Horizons makes it (DhRoughTopsMixin, 0.50.0): a square of {@code width} by
 * {@code width} columns {@code step} blocks apart, whose heights tell the lie of the land round each, for the lands that
 * lay bare rock where it is steep. Distant Horizons finds the height of every other column and lays the ones between on
 * straight lines, so the piece is smoother than the land.
 */
public record RoughPiece(int x0, int z0, int step, int width, LongArrayList heights) {
    /**
     * A column of it. {@code y} is its top block. What a slope of these lines hides is not the same everywhere: a die for each
     * column, near 1, makes it a little steeper or gentler, so that a long even hillside just at a land's limit shows some rock,
     * as it does close by, and is not all rock or all grass.
     */
    public LaysGround.Column column(long seed, int i, int j, int y) {
        int x = x0 + i * step, z = z0 + j * step;
        double u = Hashing.unit(Hashing.mix(seed, 0x51093, x, z)), die = Math.pow(u / (1 - u), 0.2);
        return new LaysGround.Column(seed, x, y, z, (dx, dz) -> die * (along(i, j, 1, 0, dx) + along(i, j, 0, 1, dz)));
    }

    /** How much higher the ground is {@code blocks} off a column, one way or the other: on the straight line from each column to the next. */
    private double along(int i, int j, int di, int dj, int blocks) {
        if (blocks == 0) return 0;
        int side = blocks > 0 ? 1 : -1, off = Math.abs(blocks), whole = off / step;
        double part = off % step / (double) step;
        double near = height(i + side * whole * di, j + side * whole * dj);
        double far = part == 0 ? near : height(i + side * (whole + 1) * di, j + side * (whole + 1) * dj);
        return (near + part * (far - near) - height(i, j)) * rougher(off);
    }

    /**
     * How much more finished land rises within so many blocks than those lines do, so that as much of it is steep: measured on
     * 4,800 chunks in 75 places, a square for each land. (Held against the ground as it is told for every single column it
     * would be up to half as much again, but a chunk blends its noise between places 4 and 8 blocks apart, which wears off
     * more than half of the short steep steps.)
     */
    private double rougher(int blocks) { return 1.15 * Math.pow(step, 0.22) / Math.pow(blocks, 0.12); }

    /** Past the piece's edge the last slope goes on. */
    private double height(int i, int j) {
        int a = Mth.clamp(i, 0, width - 1), b = Mth.clamp(j, 0, width - 1);
        double h = heights.getLong(a + width * b);
        if (a != i) h += (h - heights.getLong((a == 0 ? 1 : a - 1) + width * b)) * Math.abs(i - a);
        if (b != j) h += (h - heights.getLong(a + width * (b == 0 ? 1 : b - 1))) * Math.abs(j - b);
        return h;
    }
}
