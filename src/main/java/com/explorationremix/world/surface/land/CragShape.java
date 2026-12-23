package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;

/**
 * One crag of the Veridium Crags (biome overhaul, Phase 5, 0.44.0; the doc: "crags of Create's green veridium hung with
 * vines"), worked out from the world's seed and its place alone, so every chunk builds its own share of the one rock.
 *
 * <p>Three to six fins of rock stand together, split along one strike and all leaning the same way, each long, thin and
 * highest off its middle. Their beds stick out as ledges and draw back under them, so the faces are broken from top to
 * bottom, with overhangs for the vines and shelves for the moss, and no fin ends in a level top.
 */
public final class CragShape {
    /** The pack's ground, smoothed. */
    public interface Ground {
        double at(double x, double z);
    }

    /** Blocks between one crag and the next, and how far from its middle a crag may reach. */
    static final int SPACING = 60, REACH = 34;

    private record Fin(double u, double v, double length, double thick, double high, double lean, double crest, double base) {}

    /** Its middle. */
    public final double x, z;
    /** The height of its highest crest. */
    public final int top;
    private final double cos, sin;
    private final Fin[] fins;
    private final Perlin skin;

    /** The crag of a cell of the grid, or null for one of the gaps between them. */
    static CragShape of(long seed, int i, int j, Perlin strike, Ground ground) {
        long h = Hashing.mix(seed, 0xC4A6L, i, j);
        if (Hashing.unit(h) > 0.84) return null;
        return new CragShape(h, (i + 0.2 + 0.6 * Hashing.unit(h ^ 0x31)) * SPACING, (j + 0.2 + 0.6 * Hashing.unit(h ^ 0x57)) * SPACING, strike, ground);
    }

    public CragShape(long h, double x, double z, Perlin strike, Ground ground) {
        this.x = x;
        this.z = z;
        skin = new Perlin(h);
        // the whole hillside is jointed one way, turning slowly over the land
        double angle = 2.6 * strike.noise3(x / 260.0, 0, z / 260.0) + 0.5 * (Hashing.unit(h ^ 0x5) - 0.5);
        cos = Math.cos(angle);
        sin = Math.sin(angle);
        double size = 0.95 + 0.6 * Hashing.unit(h ^ 0x9);
        fins = new Fin[3 + (int) (3.99 * Hashing.unit(h ^ 0x13))];
        double way = strike.noise3(x / 260.0 + 50, 0, z / 260.0) > 0 ? 1 : -1, highest = 0;
        // the tallest in the middle, the others by turns on either side of it with a cleft between
        double[] edge = {0, 0};
        for (int k = 0; k < fins.length; k++) {
            long f = Hashing.mix(h, 0xF14, k, 0);
            double a = Hashing.unit(f), b = Hashing.unit(f ^ 0x3), c = Hashing.unit(f ^ 0x7), d = Hashing.unit(f ^ 0xB), e = Hashing.unit(f ^ 0x17);
            double thick = ((k == 0 ? 2.7 : 1.8) + 1.5 * e) * (0.4 + 0.6 * size);
            int side = k & 1;
            double v = 0, u = (a - 0.5) * (k == 0 ? 0 : 15) * size;
            if (k > 0) {
                v = edge[side] + 0.8 + 3.4 * b * b + thick;
                edge[side] = v + thick;
                if (side == 0) v = -v;
            } else edge[0] = edge[1] = thick;
            double high = (k == 0 ? 25 + 12 * c : (9 + 19 * c) * (k < 3 ? 1 : 0.7)) * (0.5 + 0.5 * size);
            double gx = x + u * cos - v * sin, gz = z + v * cos + u * sin;
            fins[k] = new Fin(u, v, (k == 0 ? 7 : 4.5 + 4 * d) * size + 2 * a, thick, high, way * (0.12 + 0.2 * Hashing.unit(f ^ 0x1D)),
                    1.2 * (Hashing.unit(f ^ 0x25) - 0.5), ground.at(gx, gz) - 1);
            highest = Math.max(highest, fins[k].base + high + 8);
        }
        top = (int) Math.ceil(highest);
    }

    /** Whether a block is the crag's rock. It goes on down to whatever ground a column has, however low. */
    public boolean rock(int px, int py, int pz) {
        double dx = px - x, dz = pz - z, u0 = dx * cos + dz * sin, v0 = dz * cos - dx * sin;
        double rough = Double.NaN;
        for (int k = 0; k < fins.length; k++) {
            Fin f = fins[k];
            double h = py - f.base, u = u0 - f.u;
            if (h > f.high + 8 || Math.abs(u) > f.length + 3) continue;
            double t = Math.max(0, h) / f.high, v = v0 - f.v - f.lean * h;
            double thick = f.thick * (1 - 0.34 * t);
            if (Math.abs(v) > thick + 4) continue;
            if (Double.isNaN(rough)) rough = skin.noise3(px / 6.0, py / 5.0, pz / 6.0);
            // beds a few blocks thick, dipping along the fin, the harder ones standing out as ledges
            double bed = skin.noise3(k * 13.7, (py + 0.35 * u) / 3.1, 7.3);
            thick += 1.5 * rough + 2.1 * bed + (h < 3 ? 0.5 * (3 - h) : 0);
            if (Math.abs(v) > thick || Math.abs(u) > f.length * (1 - 0.18 * t) + 2 * rough + 1.6 * bed) continue;
            // its crest breaks down in steps to both ends, from a peak off its middle, and falls away to either face
            double s = Math.abs(u / f.length - f.crest) / (1 + Math.abs(f.crest));
            double crest = f.high * (1 - 0.74 * Math.pow(s, 1.5)) - 0.7 * Math.abs(v) + 5.5 * skin.noise3(u / 3.6 + 9 * k, 0.5, 3.1) + 2 * skin.noise3(u0 / 3.0, 0.5, v0 / 3.0);
            if (h <= crest) return true;
        }
        return false;
    }
}
