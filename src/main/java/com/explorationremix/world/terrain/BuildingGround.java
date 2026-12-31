package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * The ground round what people built on the land (0.49.4, Taran's pick: "Outposts on sheer stone mounds and houses on stone plinths get slopes
 * of the land's own ground round them"). The game heaps rock up under a building and cuts the land back over it within a few blocks of
 * its walls, whatever the land does further out: in hilly land that leaves towers on round, sheer mounds and houses on plinths, with a wall as
 * sheer behind them. Here the land itself is moved: level with each building's foot right up to its walls ({@link Pad}), and from there
 * out by as much as the building needed at that side, less and less, until some blocks on ({@link #REACH} at most) it is the land's own
 * again. So a hill keeps its shape and its small rises and dips all the way down to the wall, and is only a little steeper there.
 *
 * <p>Heights here are where the ground ends, as {@link UpperShapes#landLevel} plus 1 has them: the blocks whose middle lies at or under one are the
 * ground's, so a building with its first free block at 80 stands on ground that ends at 80.
 */
public final class BuildingGround {
    /** The ground a building takes up: its columns from (x0, z0) to (x1, z1), both ends counted, the height of the first free block over it, and its highest block. */
    public record Pad(int x0, int z0, int x1, int z1, int foot, int roof) {
        Pad moved(int up) { return new Pad(x0, z0, x1, z1, foot + up, roof + up); }

        /** How far out a column lies from the edge of the yard round it: 0 in it. */
        double out(int x, int z) {
            return Math.hypot(Math.max(0, Math.max(x0 - x, x - x1) - YARD), Math.max(0, Math.max(z0 - z, z - z1) - YARD));
        }

        /** How many blocks of ground lie between two pads, by the shortest way: 0 where they touch or overlap. */
        double gap(Pad o) {
            return Math.hypot(Math.max(0, Math.max(x0 - o.x1, o.x0 - x1) - 1), Math.max(0, Math.max(z0 - o.z1, o.z0 - z1) - 1));
        }
    }

    /**
     * One piece of what is put together from pieces, as the game knows it: its box, the height of the first free block over the ground it is made
     * for ({@code foot}), whether it is {@code rigid} (a house) or laid over whatever the ground does (a street), and where it was put on to
     * the piece before it, at (jx, jz): one that is {@code held} by a rigid one goes wherever that goes.
     */
    public record Piece(int x0, int y0, int z0, int x1, int y1, int z1, int foot, boolean rigid, boolean held, int jx, int jz) {
        /** A lamp, a tree, a haystack, a villager: it stands on the ground as that comes. */
        boolean small() { return Math.max(x1 - x0, z1 - z0) < SMALL; }

        boolean over(int x, int z) { return x >= x0 && x <= x1 && z >= z0 && z <= z1; }

        /** Whether it stands on the ground, or by the water over it, at any side: a house on a cliff's edge does, and so does one in the shallows. */
        boolean grounded(Land land, int sea) {
            for (int i = 0; i <= 2; i++) for (int j = 0; j <= 2; j++)
                if (Math.abs(foot - Math.max(land.top(x0 + (x1 - x0) * i / 2, z0 + (z1 - z0) * j / 2), sea)) <= GROUNDED) return true;
            return false;
        }

        Pad pad() { return new Pad(x0, z0, x1, z1, foot, y1); }
    }

    /** From how many blocks across on a piece needs level ground. */
    private static final int SMALL = 4;
    /** How far over or under the land a piece's foot may lie and still stand on the ground. */
    private static final int GROUNDED = 14;

    /** What is built in one piece: which of the pieces belong to it, and the ground it needs level, none for what is small. */
    public record Built(List<Integer> pieces, List<Pad> pads) {
        public Built moved(int up) { return new Built(pieces, pads.stream().map(p -> p.moved(up)).toList()); }

        /** Whether it stands on the face of a cliff, where nobody would build: the ground would have to be heaped up or cut away as high as a tower. */
        public boolean sheer(Land land, int sea) {
            for (Pad p : pads) {
                double least = Double.POSITIVE_INFINITY, most = Double.NEGATIVE_INFINITY;
                for (int x = p.x0 - YARD; x <= p.x1 + YARD; x++) for (int z = p.z0 - YARD; z <= p.z1 + YARD; z++) {
                    double y = Math.max(land.top(x, z), sea);
                    if (y != y) continue;
                    least = Math.min(least, y);
                    most = Math.max(most, y);
                }
                if (most - least > SHEER + STEEP * Math.max(p.x1 - p.x0, p.z1 - p.z0)) return true;
            }
            return false;
        }
    }

    /** How far the ground may fall from one side of a house to the other, and for each block the house is long. */
    private static final double SHEER = 15, STEEP = 0.8;

    /**
     * Which pieces go together: a house with whoever lives in it, a tower with the yard it stands in; and the ground each of them needs. The streets
     * are left out, as they lie on whatever ground there is.
     *
     * @param sea the first height over the sea's water
     */
    public static List<Built> built(List<Piece> pieces, Land land, int sea) {
        int[] of = new int[pieces.size()];
        for (int i = 0; i < of.length; i++) {
            Piece p = pieces.get(i);
            of[i] = i;
            // (a piece is put on to one that is there already)
            if (p.rigid && p.held) for (int j = 0; j < i; j++) {
                Piece q = pieces.get(j);
                if (!q.rigid || !q.over(p.jx, p.jz) || p.y0 > q.y1 + 1 || p.y1 < q.y0 - 1) continue;
                int to = of[j], was = of[i];
                for (int k = 0; k <= i; k++) if (of[k] == was) of[k] = to;
            }
        }
        List<Built> all = new ArrayList<>();
        for (int i = 0; i < of.length; i++) {
            if (!pieces.get(i).rigid) continue;
            List<Integer> its = new ArrayList<>();
            for (int k = 0; k < of.length; k++) if (of[k] == i && pieces.get(k).rigid) its.add(k);
            if (its.isEmpty()) continue;
            List<Pad> pads = new ArrayList<>();
            // (the game sets the first of them at the height of the land)
            int set = pieces.get(its.get(0)).foot;
            for (int k : its) {
                Piece p = pieces.get(k);
                if (p.small() || !p.grounded(land, sea)) continue;
                int mx = (p.x0 + p.x1) / 2, mz = (p.z0 + p.z1) / 2, off = Math.abs(p.foot - set);
                // of what lies one over another only the ground floor counts: neither an upper floor nor a cellar
                boolean apart = false;
                for (int o : its) {
                    Piece q = pieces.get(o);
                    int far = Math.abs(q.foot - set);
                    apart |= o != k && !q.small() && q.over(mx, mz) && Math.abs(q.foot - p.foot) > 1 && (far < off || far == off && q.foot < p.foot);
                }
                if (!apart) pads.add(p.pad());
            }
            all.add(new Built(its, pads));
        }
        return all;
    }

    /** Where the land's own ground ends at a column, NaN where there is none. */
    @FunctionalInterface
    public interface Land {
        double top(int x, int z);
    }

    /** How many blocks of level ground lie round a building, outside its walls. */
    public static final int YARD = 1;
    /** How far out from there the land may be moved. */
    public static final int REACH = 22;
    /** How far out from a building's walls its ground may reach. */
    public static final int FAR = YARD + REACH;
    /** How far the land is moved for each block a building needed it higher or lower, and at least. */
    private static final double RUN = 2.7, RUN_LEAST = 2;
    /** Every how many blocks along a building's side it is seen how far the land must move there. */
    private static final int ALONG = 2;

    private final Pad[] pads;
    /** Places along the edge of each pad's yard, all in a row: where they lie, how far the land lies over the building's foot there, and how far out that is felt. */
    private final double[] ex, ez, over, run;
    private final int[] from;
    private final Perlin wander;

    /** @param reach how far out from the buildings' yards the land may be moved, up to {@link #REACH} */
    public BuildingGround(long seed, List<Pad> pads, Land land, int reach) {
        this.pads = pads.toArray(new Pad[0]);
        this.wander = UpperShapes.noise(seed, 230);
        int n = 0;
        from = new int[this.pads.length + 1];
        for (int i = 0; i < this.pads.length; i++) from[i + 1] = n += 2 * (steps(this.pads[i].x1 - this.pads[i].x0) + steps(this.pads[i].z1 - this.pads[i].z0));
        ex = new double[n];
        ez = new double[n];
        over = new double[n];
        run = new double[n];
        for (int i = 0, k = 0; i < this.pads.length; i++) {
            Pad p = this.pads[i];
            int ax = p.x0 - YARD, az = p.z0 - YARD, bx = p.x1 + YARD, bz = p.z1 + YARD, nx = steps(p.x1 - p.x0), nz = steps(p.z1 - p.z0);
            // round the yard from corner to corner
            for (int s = 0; s < nx; s++) edge(k++, ax + Math.round((bx - ax) * s / (float) nx), az, p, land, reach);
            for (int s = 0; s < nz; s++) edge(k++, bx, az + Math.round((bz - az) * s / (float) nz), p, land, reach);
            for (int s = 0; s < nx; s++) edge(k++, bx - Math.round((bx - ax) * s / (float) nx), bz, p, land, reach);
            for (int s = 0; s < nz; s++) edge(k++, ax, bz - Math.round((bz - az) * s / (float) nz), p, land, reach);
        }
    }

    private static int steps(int length) { return Math.max(1, Math.round((length + 2 * YARD) / (float) ALONG)); }

    private void edge(int k, int x, int z, Pad p, Land land, int reach) {
        ex[k] = x;
        ez[k] = z;
        double y = land.top(x, z);
        over[k] = y == y ? y - p.foot : 0;
        run[k] = Math.min(Math.min(REACH, reach), RUN_LEAST + RUN * Math.abs(over[k]));
    }

    /** For each pad where its middle lies, and how far the land is heaped up and how far it is cut along its yard's edge at most. */
    public List<double[]> moved() {
        List<double[]> all = new ArrayList<>();
        for (int i = 0; i < pads.length; i++) {
            double up = 0, down = 0;
            for (int k = from[i]; k < from[i + 1]; k++) {
                up = Math.max(up, -over[k]);
                down = Math.max(down, over[k]);
            }
            all.add(new double[]{(pads[i].x0 + pads[i].x1) / 2, (pads[i].z0 + pads[i].z1) / 2, up, down});
        }
        return all;
    }

    /** The pad a column lies on, its yard counted in, the nearest where two yards meet; null where it lies on none. */
    @javax.annotation.Nullable
    public Pad on(int x, int z) {
        Pad at = null;
        int least = YARD + 1;
        for (Pad p : pads) {
            int d = Math.max(Math.max(p.x0 - x, x - p.x1), Math.max(p.z0 - z, z - p.z1));
            if (d >= least) continue;
            least = d;
            at = p;
        }
        return at;
    }

    /**
     * How far a slope's lines wander, in blocks, how much its ground rises and falls by itself, and how far from a yard either comes in full;
     * how much farther out than its yard a building's level ground goes at most, now here and now there, and over how many blocks from
     * there the land catches up with that.
     */
    private static final double WANDER = 5, ROUGH = 0.8, SOON = 4, LAG = 2.5, CATCH = 12;
    /** How far a slope may rise over a building's foot where it was heaped up, or sink under it where it was cut, right beside it and for each block out: small bumps stay, no needle does. */
    private static final double BUMP = 1, BUMPS = 0.25;

    /**
     * Where the ground ends at a column with all these buildings on the land, NaN where there is none and nothing is built.
     *
     * @param gives how far the land may be moved at a column, from 0 to 1
     * @param sea   the first height over the sea's water, under which nothing is cut
     */
    public static double top(List<BuildingGround> all, Land land, Land gives, int sea, int x, int z) {
        for (BuildingGround g : all) {
            Pad p = g.on(x, z);
            if (p != null) return p.foot;
        }
        double own = land.top(x, z);
        double[] s = new double[4];
        for (BuildingGround g : all) g.pull(x, z, s);
        if (s[0] == 0 || own != own) return own;
        double share = gives.top(x, z);
        if (share <= 0) return own;
        double from = s[1] == 0 && s[2] == 0 ? own : between(land, x + share * s[1] / s[0], z + share * s[2] / s[0]);
        if (from != from) from = own;
        for (BuildingGround g : all) g.weigh(x, z, from, s);
        double top = from - share * s[3] / s[0];
        return top < own ? Math.max(top, Math.min(own, sea)) : top;
    }

    /** Where the land ends at a place between columns, straight from one to the next. */
    private static double between(Land land, double x, double z) {
        int x0 = (int) Math.floor(x), z0 = (int) Math.floor(z);
        double fx = x - x0, fz = z - z0;
        double near = (1 - fx) * land.top(x0, z0) + fx * land.top(x0 + 1, z0), far = (1 - fx) * land.top(x0, z0 + 1) + fx * land.top(x0 + 1, z0 + 1);
        return (1 - fz) * near + fz * far;
    }

    /** How far out a column lies from the nearest yard, or more than {@link #REACH}. */
    private double out(int x, int z) {
        double out = Double.POSITIVE_INFINITY;
        for (Pad p : pads) out = Math.min(out, p.out(x, z));
        return out;
    }

    /** Whether the land may be moved at a column. */
    public boolean near(int x, int z) { return out(x, z) < REACH; }

    /** How much farther out than its yard a building's level ground goes near a column. */
    private double lag(int x, int z) { return LAG * UpperShapes.clamp(0.5 + 1.2 * UpperShapes.K2 * wander.noise2(x / 8.0 + 120, z / 8.0 + 120), 0, 1); }

    private static double weight(double dd) { return 1 / ((dd + 0.2) * (dd + 0.2)); }

    /**
     * Adds up from how much nearer to the buildings a column has the shape of its land: {@code sums} gets the weights of all the places along the
     * pads' edges, and how far they pull it along x and z. So the level ground round a building ends in no straight line, on a slope or at a
     * cliff's edge either.
     */
    private void pull(int x, int z, double[] sums) {
        double out = out(x, z);
        if (out >= REACH) return;
        double lag = lag(x, z), by = Math.min(out, lag * (1 - UpperShapes.smooth((out - lag) / CATCH)));
        for (int i = 0; i < pads.length; i++) {
            if (pads[i].out(x, z) >= REACH) continue;
            for (int k = from[i]; k < from[i + 1]; k++) {
                double dx = ex[k] - x, dz = ez[k] - z, dd = dx * dx + dz * dz, w = weight(dd);
                sums[0] += w;
                if (by <= 0) continue;
                // (where a building sits right the land is let be)
                double a = w * by * Math.min(1, Math.abs(over[k])) / Math.max(1, Math.sqrt(dd));
                sums[1] += a * dx;
                sums[2] += a * dz;
            }
        }
    }

    /**
     * Adds up how far the land has to come down at a column off the pads (up, where it is negative): what each place along the pads' edges asks for
     * times its weight. The nearer one lies the more it counts, so right beside a building the ground is level with it, and between two it
     * goes from the one to the other. A building is all straight walls, and a slope that followed them came out as a flight of even steps with
     * sharp corners: so it is felt from a place some blocks aside, now here and now there, the further out the more, and has small rises and
     * dips of its own.
     */
    private void weigh(int x, int z, double land, double[] sums) {
        double out = out(x, z);
        if (out >= REACH) return;
        double soon = Math.min(1, out / SOON), aside = WANDER * soon * UpperShapes.K2;
        double wx = x + aside * wander.noise2(x / 11.0, z / 11.0), wz = z + aside * wander.noise2(x / 11.0 + 40, z / 11.0 - 40);
        double rough = ROUGH * soon * UpperShapes.K2 * wander.noise2(x / 6.0 - 80, z / 6.0 + 80), bump = BUMP + BUMPS * out, lag = lag(x, z);
        for (int i = 0; i < pads.length; i++) {
            if (pads[i].out(x, z) >= REACH) continue;
            double high = land - pads[i].foot;
            for (int k = from[i]; k < from[i + 1]; k++) {
                double dx = wx - ex[k], dz = wz - ez[k], t = Math.max(0, Math.sqrt(dx * dx + dz * dz) - lag) / run[k], by = this.over[k];
                if (t >= 1) continue;
                double fade = 1 - 0.5 * (t + t * t * (3 - 2 * t));
                // beside a cliff the land may stand high where the wall right by it hangs over a drop: it is not heaped up on top of that
                by = by < 0 ? Math.min(0, Math.max(by * fade, high - bump)) : Math.max(0, Math.min(by * fade, high + bump));
                sums[3] += weight((x - ex[k]) * (x - ex[k]) + (z - ez[k]) * (z - ez[k])) * (by + rough * fade * Math.min(1, Math.abs(by) / 3));
            }
        }
    }

    /** The first free height over ground that ends at {@code top}. */
    public static int free(double top) { return (int) Math.floor(top + 0.5); }

    /** How far the ground a building stands on may lie over or under its foot in the middle before the whole building goes with it. */
    private static final double AMISS = 3;
    /** How much higher than a building another may stand that is right beside it, and for each block between their yards. */
    private static final double STEP = 2.5, RISE = 1.2;
    /** How far a building is moved up or down at most to sit in its plot, and how far more to meet the ones beside it. */
    private static final int MOST = 16, MEET = 4;

    /**
     * How far up or down buildings go to sit well in the land. The game sets a house at the height the land has at one spot, its door:
     * where that is a cleft or a crag, or the plot is steep, the whole house lay deep in the hill or high over it. And two houses with but a few
     * blocks between them could stand a storey apart, with a sheer wall between.
     *
     * @param built what is built in one piece: its pads rise and sink together
     * @param sea   the first height over the sea's water, under which none sinks
     * @return how far up each goes
     */
    public static int[] heights(List<Built> built, Land land, int sea) {
        int n = built.size();
        double[] sits = new double[n], move = new double[n], size = new double[n];
        for (int i = 0; i < n; i++) {
            List<Double> off = new ArrayList<>();
            for (Pad p : built.get(i).pads) {
                size[i] += (p.x1 - p.x0 + 1.0) * (p.z1 - p.z0 + 1);
                for (int x = p.x0; x <= p.x1; x += 2) for (int z = p.z0; z <= p.z1; z += 2) {
                    double y = Math.max(land.top(x, z), sea);
                    if (y == y) off.add(y - p.foot);
                }
            }
            if (off.isEmpty()) continue;
            off.sort(null);
            // the middle half: neither a pit nor a crag at one corner of the plot counts
            double sum = 0;
            int a = off.size() / 4, b = off.size() - a;
            for (Double d : off.subList(a, b)) sum += d;
            double mean = sum / (b - a);
            sits[i] = move[i] = UpperShapes.clamp(Math.signum(mean) * Math.max(0, Math.abs(mean) - AMISS), -MOST, MOST);
        }
        for (int turn = 0; turn < 40; turn++) {
            boolean still = true;
            for (int i = 0; i < n; i++) for (int j = 0; j < i; j++) {
                double most = 0;
                for (Pad p : built.get(i).pads) for (Pad q : built.get(j).pads) {
                    double gap = p.gap(q);
                    if (gap > REACH) continue;
                    double apart = p.foot + move[i] - q.foot - move[j], far = Math.abs(apart) - STEP - RISE * Math.max(0, gap - 2 * YARD);
                    if (far > Math.abs(most)) most = Math.signum(apart) * far;
                }
                if (Math.abs(most) < 0.05) continue;
                // the smaller one gives way the more, and neither so far that it would lie deep in the hill, or high over it
                double share = size[j] / (size[i] + size[j]), a = move[i], b = move[j];
                move[i] = UpperShapes.clamp(a - most * share, sits[i] - MEET, sits[i] + MEET);
                move[j] = UpperShapes.clamp(b + most * (1 - share), sits[j] - MEET, sits[j] + MEET);
                still &= Math.abs(move[i] - a) + Math.abs(move[j] - b) < 0.05;
            }
            if (still) break;
        }
        int[] by = new int[n];
        for (int i = 0; i < n; i++) {
            by[i] = (int) Math.round(move[i]);
            for (Pad p : built.get(i).pads) if (by[i] < 0) by[i] = Math.min(0, Math.max(by[i], sea - p.foot));
        }
        return by;
    }
}
