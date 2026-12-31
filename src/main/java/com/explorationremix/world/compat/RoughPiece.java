package com.explorationremix.world.compat;

import com.explorationremix.world.surface.land.LaysGround;
import com.explorationremix.world.terrain.Hashing;
import net.minecraft.util.Mth;

import javax.annotation.Nullable;
import java.util.Arrays;
import java.util.function.IntBinaryOperator;
import java.util.function.IntFunction;

/**
 * A piece of rough far land while Distant Horizons makes it (DhRoughTopsMixin, 0.50.0): a square of {@code width} by
 * {@code width} columns {@code step} blocks apart. {@code ground} is how high the land stands at the columns' corners, the
 * first block over it, row by row and one more each way than there are columns.
 *
 * <p>Distant Horizons joins four columns of finished land into a wider one as high as the highest of them, with what lies
 * there. So a rough column is told by the highest of its four corners (0.50.2): told by one place in it, land with columns
 * 8 blocks wide stood 2 blocks lower than it does once it is made of chunks, and with columns 64 blocks wide 16 blocks.
 */
public record RoughPiece(int x0, int z0, int step, int width, int[] ground) {
    /** Where the columns are this far apart, the ground is looked for at every second corner, as Distant Horizons does, and lies on straight lines between them. */
    public static final int WIDE = 4;
    /** Corners stand as high as each other within so many blocks ({@link #lands}). */
    private static final int LIKE = 12;

    /** A piece whose land stands {@code above} the blocks. */
    public static RoughPiece of(int x0, int z0, int step, int width, IntBinaryOperator above) {
        int n = width + 1, apart = step < WIDE ? 1 : 2;
        int[] g = new int[n * n];
        for (int j = 0; j < n; j += apart) for (int i = 0; i < n; i += apart) g[i + n * j] = above.applyAsInt(x0 + i * step, z0 + j * step);
        if (apart > 1) {
            for (int j = 0; j < n; j += 2) for (int i = 1; i < n; i += 2) g[i + n * j] = Math.round((g[i - 1 + n * j] + g[i + 1 + n * j]) / 2f);
            for (int j = 1; j < n; j += 2) for (int i = 0; i < n; i++) g[i + n * j] = Math.round((g[i + n * (j - 1)] + g[i + n * (j + 1)]) / 2f);
        }
        return new RoughPiece(x0, z0, step, width, g);
    }

    /** The corner that tells of a column. */
    public int corner(int i, int j) {
        int n = width + 1, own = i + n * j;
        if (step == 1) return own;
        int best = ground[own + 1] > ground[own] ? own + 1 : own, next = ground[own + n + 1] > ground[own + n] ? own + n + 1 : own + n;
        return ground[next] > ground[best] ? next : best;
    }

    /** How high the land stands so many blocks from the piece's corner, on straight lines between the columns' corners; past its edge, as at the edge. */
    public int at(int x, int z) {
        int n = width + 1, a = Mth.clamp(x, 0, width * step - 1), b = Mth.clamp(z, 0, width * step - 1), c = a / step + n * (b / step);
        double u = a % step / (double) step, v = b % step / (double) step;
        return (int) Math.round((ground[c] * (1 - u) + ground[c + 1] * u) * (1 - v) + (ground[c + n] * (1 - u) + ground[c + n + 1] * u) * v);
    }

    /**
     * Fills in the lands of the columns, the place over x first, as {@code at} tells them for the corner that tells of each.
     * Where columns are wider than a block, only every second corner each way is asked for (0.50.3): one between others of the
     * same land is of that land too, unless it stands clearly higher or lower than one of them or the shore runs between them.
     *
     * @param sea ground lower than this lies in the sea
     */
    public <T> T[] lands(int sea, IntFunction<T> at, T[] lands) {
        int n = width + 1;
        T[] known = Arrays.copyOf(lands, n * n);
        if (step > 1) for (int j = 0; j < n; j += 2) for (int i = 0; i < n; i += 2) known[i + n * j] = at.apply(i + n * j);
        for (int c = 0; c < lands.length; c++) {
            int corner = corner(c % width, c / width);
            if (known[corner] == null && step > 1) known[corner] = between(known, sea, corner);
            if (known[corner] == null) known[corner] = at.apply(corner);
            lands[c] = known[corner];
        }
        return lands;
    }

    /** The land that the corners asked for round this one share, null where they do not or lie otherwise than it does. */
    @Nullable
    private <T> T between(T[] known, int sea, int corner) {
        int n = width + 1, i = corner % n, j = corner / n, y = ground[corner];
        T land = known[(i & ~1) + n * (j & ~1)];
        for (int b = j & ~1; b <= j + (j & 1); b += 2) for (int a = i & ~1; a <= i + (i & 1); a += 2) {
            int its = ground[a + n * b];
            if (known[a + n * b] != land || Math.abs(its - y) > LIKE || its < sea != y < sea) return null;
        }
        return land;
    }

    public int x(int corner) { return x0 + corner % (width + 1) * step; }

    public int z(int corner) { return z0 + corner / (width + 1) * step; }

    /**
     * The land at a corner. What a slope of these lines hides is not the same everywhere: a die for each
     * corner, near 1, makes it a little steeper or gentler, so that a long even hillside just at a land's limit shows some rock,
     * as it does close by, and is not all rock or all grass.
     */
    public LaysGround.Column column(long seed, int corner) {
        int i = corner % (width + 1), j = corner / (width + 1), x = x(corner), z = z(corner);
        double u = Hashing.unit(Hashing.mix(seed, 0x51093, x, z)), die = Math.pow(u / (1 - u), 0.2);
        return new LaysGround.Column(seed, x, ground[corner] - 1, z, (dx, dz) -> die * (along(i, j, 1, 0, dx) + along(i, j, 0, 1, dz)));
    }

    /** How much higher the ground is {@code blocks} off a corner, one way or the other: on the straight line from each to the next. */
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
        int n = width + 1, a = Mth.clamp(i, 0, width), b = Mth.clamp(j, 0, width);
        double h = ground[a + n * b];
        if (a != i) h += (h - ground[(a == 0 ? 1 : a - 1) + n * b]) * Math.abs(i - a);
        if (b != j) h += (h - ground[a + n * (b == 0 ? 1 : b - 1)]) * Math.abs(j - b);
        return h;
    }
}
