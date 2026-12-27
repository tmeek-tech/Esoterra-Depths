package com.explorationremix.world.surface.land;

import com.explorationremix.world.terrain.Perlin;

/**
 * The Fern Gullies' ground (biome overhaul, Phase 5, 0.44.0; the doc: "steep wet ravines of tree ferns and falling
 * water"): where their streams run, how high the water stands in them and how the land lies round them, worked out from
 * the world's seed and the pack's own ground alone, so that every chunk shapes its own columns of the same ravine and
 * the water never finds a gap at a chunk's edge.
 *
 * <p>The streams follow the lines where a noise field passes through zero, which wander without end and never cross. The
 * land between them is heaved up into low hills, because most jungle lies within a few blocks of the sea where a ravine
 * would have no depth. The water stands in level reaches, each {@link #STEP} blocks (or two or three times that on a
 * steep hillside) under the last, with a fall between, and never under the sea's own level. The walls climb in broken
 * ledges.
 */
public final class GullyField {
    /** The pack's ground, smoothed: the height of the top block at a column. */
    public interface Ground {
        double at(double x, double z);
    }

    /** About how far one stream lies from the next, and how far from its middle a ravine still shapes the ground. */
    static final double SPAN = 104, REACH = 26;
    /** How far one reach of water lies under the last. */
    static final int STEP = 5;
    /** How high the land between the ravines may be heaved, and how high a ledge of their walls is. */
    static final double LIFT = 16, LEDGE = 4;

    private final Perlin path, bend, hills, wall;
    private final int sea;
    private final Ground ground;

    /** @param sea the height of the sea's surface block (one under the level's sea level) */
    public GullyField(Perlin path, Perlin bend, Perlin hills, Perlin wall, int sea, Ground ground) {
        this.path = path;
        this.bend = bend;
        this.hills = hills;
        this.wall = wall;
        this.sea = sea;
        this.ground = ground;
    }

    /** The point of a stream's middle line nearest to a column, and how far off it lies. */
    public record Stream(double x, double z, double distance) {}

    /**
     * How a column is shaped: ground under {@code raise} is raised to it, then ground over {@code cut} is cut down to it.
     *
     * @param water the height of the water's surface block in the stream it belongs to
     * @param bed   whether the stream runs over it
     * @param off   how far it lies from the stream's middle, {@link Double#MAX_VALUE} where no stream is near
     * @param bank  how far the stream's bank reaches from its middle there, where the wall begins
     */
    public record Column(double raise, double cut, int water, boolean bed, double off, double bank) {
        /** The column's top block once shaped, where the pack left it at {@code h}. Shaped twice it stays as it is. */
        public int top(int h) { return (int) Math.round(Math.min(Math.max(h, raise), cut)); }
    }

    static double smooth(double v) {
        v = Math.max(0, Math.min(1, v));
        return v * v * (3 - 2 * v);
    }

    /** The field whose zero lines the streams follow. A slice of the 3D noise: the 2D field is zero along its own lattice. */
    private static double line(Perlin path, Perlin bend, double x, double z) {
        return path.noise3(x / SPAN, 0, z / SPAN) + 0.15 * bend.noise3(x / 37.0, 0, z / 37.0);
    }

    /** The nearest point of a stream, or null where none runs within {@code reach} blocks. */
    public static Stream nearest(Perlin path, Perlin bend, double x, double z, double reach) {
        double px = x, pz = z, v = 0;
        for (int i = 0; i < 4; i++) {
            v = line(path, bend, px, pz);
            double gx = (line(path, bend, px + 1, pz) - v), gz = (line(path, bend, px, pz + 1) - v);
            double g = Math.hypot(gx, gz);
            if (g < 1e-5 || i == 0 && Math.abs(v) / g > reach * 1.6) return null;
            double go = Math.max(-reach, Math.min(reach, v / g));
            px -= go * gx / g;
            pz -= go * gz / g;
            if (Math.abs(go) < 0.05) break;
        }
        double d = Math.hypot(x - px, z - pz);
        return d > reach || Math.abs(line(path, bend, px, pz)) > 0.004 ? null : new Stream(px, pz, d);
    }

    /** How far the land between the ravines is heaved up. */
    double lift(double x, double z) { return LIFT * smooth(0.45 + 1.1 * hills.noise3(x / 128.0, 0, z / 128.0)); }

    /** The height of the water at a point of a stream: level in reaches, one {@link #STEP} or more over the next. */
    int water(double x, double z) {
        double deep = 9 + 4 * hills.noise3(x / 70.0 + 200, 0, z / 70.0);
        return sea + STEP * Math.max(0, (int) Math.floor((ground.at(x, z) + lift(x, z) - deep - sea) / STEP));
    }

    /** @param share how much of the shaping a column takes: 1 well inside the land, 0 at its border or beside a village */
    public Column column(int x, int z, double share) {
        double raise = ground.at(x, z) + lift(x, z) * share - (1 - share) * 8;
        Stream s = share <= 0 ? null : nearest(path, bend, x, z, REACH);
        if (s == null) return new Column(raise, Double.MAX_VALUE, sea, false, Double.MAX_VALUE, 0);
        int w = water(s.x, s.z);
        double half = 1.9 + 1.3 * wall.noise3(x / 19.0, 0, z / 19.0);
        double bank = half + 1.3 + 1.6 * Math.max(-0.5, wall.noise3(x / 13.0 + 90, 0, z / 13.0));
        double close = (1 - share) * 24, d = s.distance, cut;
        boolean bed = d < half && close < 0.5;
        if (d < half) cut = w - 1 - (half - d > 1.1 && wall.noise3(x / 9.0 + 170, 0, z / 9.0) > 0.05 ? 1 : 0);
        else if (d < bank) cut = w + (wall.noise3(x / 5.0 + 260, 0, z / 5.0) > 0.16 ? 1 : 0);
        else {
            // ledges and risers, the ledges broken up so that they run on for a few blocks only
            double t = Math.max(0, 2.2 * (d - bank) + 3.4 * wall.noise3(x / 8.0 + 330, 0, z / 8.0)) / LEDGE, f = t - Math.floor(t);
            cut = w + 1 + LEDGE * (Math.floor(t) + (f < 0.42 ? 0 : (f - 0.42) / 0.58));
        }
        // the water is held: its bed and its banks stand up to it wherever the ground falls away beside it
        if (close < 0.5 && d < bank + 2) raise = Math.max(raise, bed ? w - 2 : d < bank ? w : w + 1);
        return new Column(raise, cut + close, w, bed, d, bank);
    }
}
