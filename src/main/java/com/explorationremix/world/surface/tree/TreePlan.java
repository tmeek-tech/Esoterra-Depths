package com.explorationremix.world.surface.tree;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Where one tree's blocks go (the biome overhaul's tree builder, 0.39.8), worked out from its {@link TreeForm}, a
 * random source and the block over the ground where it stands, before anything is placed: so the same plan can be
 * checked in tests without a world. {@link TreeBuilderFeature} places it.
 *
 * <p>The trunk is a column of logs (one, 2x2, or a plus shape, a block narrower in its top third) whose middle drifts
 * sideways as it climbs: a straight lean, or a bend near the top. Now and then it forks into two or three leaders,
 * each leaning out its own way. Branches leave it round its height at the golden angle, so no two line up, climbing or
 * sagging as told, the longer ones forking once more near their ends; logs on a branch lie along it. The crown is
 * leaves round the tops and the branch tips (or a tiered cone or a column round the trunk), with gaps in its outside,
 * and only where a chain of leaves reaches a log within six blocks, as vanilla's leaves count it, so nothing decays.
 * Roots run out over the ground and then into it. Everything stays within {@link #REACH} blocks of the trunk's foot
 * sideways, where a feature may write.
 */
public final class TreePlan {
    /** How far from the foot a tree may reach sideways: a feature may write in the chunks round its own, 16 blocks. */
    public static final int REACH = 15;
    /** How far from a log a leaf may be, as vanilla counts it (one step at a time through leaves); 7 decays. */
    public static final int MAX_DISTANCE = 6;
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));

    /** What the world holds round a tree. */
    public interface Space {
        /** Whether a tree may put a block here: air, leaves, plants, water. */
        boolean free(BlockPos p);

        /** Whether this block is ground the tree may stand on, or a root run into. */
        boolean ground(BlockPos p);
    }

    public final BlockPos origin;
    /** Every log, in the order laid (trunk, branches, roots), with the axis it lies along. */
    public final LinkedHashMap<BlockPos, Direction.Axis> logs = new LinkedHashMap<>();
    /** The trunk's and leaders' logs. */
    public final Set<BlockPos> trunk = new LinkedHashSet<>();
    /** The roots' logs. */
    public final Set<BlockPos> roots = new LinkedHashSet<>();
    /** Every leaf, with its distance from the nearest log (1 to {@link #MAX_DISTANCE}). */
    public final LinkedHashMap<BlockPos, Integer> leaves = new LinkedHashMap<>();
    /** The ground blocks under the trunk. */
    public final Set<BlockPos> footprint = new LinkedHashSet<>();
    /** Why the tree does not fit, or null when it does. */
    public String failure;
    /** Branches left off for the log limit (for checks). */
    public int branchesLeftOff;

    private TreePlan(BlockPos origin) { this.origin = origin; }

    public boolean ok() { return failure == null; }

    /** A stem: the trunk below a fork, or one leader above it. */
    private record Stem(double baseX, double baseZ, int baseY, int height, double angle, double lean, double bend, int width, boolean main,
                        int taper) {
        double offset(int i) {
            double t = height <= 1 ? 1 : (double) i / (height - 1);
            double f = (1 - bend) * t + bend * Math.pow(t, 2.5);
            return lean * f;
        }

        double cx(int i) { return baseX + offset(i) * Math.cos(angle); }

        double cz(int i) { return baseZ + offset(i) * Math.sin(angle); }

        /**
         * The width at step i: a block narrower from step taper up (0.39.9: the top quarter of a wide trunk that never
         * forks, the top third of a wide leader; a trunk that forks keeps its width up to the fork, so its leaders
         * spring from a thick trunk and never thin twice, which read as a staircase from the side).
         */
        int widthAt(int i) { return width >= 2 && i >= taper ? width - 1 : width; }
    }

    /** A stretch of logs laid as one (a branch with its twig, or a root), and the places its leaves gather. */
    private static final class Limb {
        final LinkedHashMap<BlockPos, Direction.Axis> logs = new LinkedHashMap<>();
        final List<BlockPos> tips = new ArrayList<>();
    }

    public static TreePlan build(TreeForm c, RandomSource r, BlockPos o, Space space) {
        TreePlan p = new TreePlan(o.immutable());
        int h = c.height().draw(r);
        int w = c.width();
        double angle = r.nextDouble() * Math.PI * 2;
        double lean = c.lean().draw(r) * h;
        TreeForm.Crown crown = c.crown();
        int radius = crown.radius().draw(r);
        int crownHeight = crown.height().draw(r);

        // the foot: the ground under it, and room for its lower part
        for (int[] f : footprint(w, true)) {
            BlockPos g = o.offset(f[0], -1, f[1]);
            if (!space.ground(g)) {
                p.failure = "no ground under the trunk at " + g.toShortString();
                return p;
            }
            p.footprint.add(g);
        }

        // the stems: the trunk, and the leaders it forks into
        List<Stem> stems = new ArrayList<>();
        int forkAt = h;
        int leaders = 0;
        if (c.fork() != null && r.nextFloat() < c.fork().chance()) {
            TreeForm.Fork fork = c.fork();
            forkAt = Math.max(3, Math.min(h - 3, Math.round(h * fork.at().draw(r))));
            leaders = fork.leaders().draw(r);
            if (forkAt >= h - 2) leaders = 0;
            else stems.add(new Stem(0, 0, 0, forkAt, angle, lean * forkAt / h, c.bend(), w, true, forkAt));
            if (leaders > 0) {
                Stem trunk = stems.get(0);
                double bx = trunk.cx(forkAt - 1), bz = trunk.cz(forkAt - 1);
                double start = r.nextDouble() * Math.PI * 2;
                for (int k = 0; k < leaders; k++) {
                    int lh = Math.max(3, h - forkAt + r.nextInt(5) - 2);
                    double la = start + k * 2 * Math.PI / leaders + (r.nextDouble() - 0.5) * 0.8;
                    stems.add(new Stem(bx, bz, forkAt, lh, la, fork.spread() * lh, 0.0, Math.max(1, w - 1), false, lh * 2 / 3));
                }
            }
        }
        if (stems.isEmpty()) stems.add(new Stem(0, 0, 0, h, angle, lean, c.bend(), w, true, h * 3 / 4));

        // lay the stems; the trunk's lower two thirds must have room, a leader stops where it meets something
        Map<Integer, List<double[]>> centres = new HashMap<>();
        List<double[]> tops = new ArrayList<>();
        for (Stem s : stems) {
            BlockPos prev = null;
            double[] last = null;
            for (int i = 0; i < s.height; i++) {
                int y = s.baseY + i;
                double cx = s.cx(i), cz = s.cz(i);
                int bx = (int) Math.floor(cx + 0.5), bz = (int) Math.floor(cz + 0.5);
                if (Math.abs(bx) > REACH - 1 || Math.abs(bz) > REACH - 1) break;
                BlockPos at = o.offset(bx, y, bz);
                boolean blocked = false;
                List<BlockPos> row = new ArrayList<>();
                for (int[] f : footprint(s.widthAt(i), i < 2)) {
                    BlockPos q = at.offset(f[0], 0, f[1]);
                    if (!p.trunk.contains(q) && !space.free(q)) blocked = true;
                    row.add(q);
                }
                if (blocked) {
                    if (s.main && i < Math.max(3, h * 2 / 3)) {
                        p.failure = "no room for the trunk at " + at.toShortString();
                        return p;
                    }
                    break;
                }
                // a lean that steps two blocks at once is joined by a log lying across
                if (prev != null && (Math.abs(at.getX() - prev.getX()) > 1 || Math.abs(at.getZ() - prev.getZ()) > 1)) {
                    for (BlockPos q : line(prev, at.below())) addLog(p, q, axisOf(prev, at.below()), true);
                } else if (prev != null && s.widthAt(i) == 1 && (at.getX() != prev.getX() || at.getZ() != prev.getZ())) {
                    // a thin trunk's one-block step sideways gets a log lying across under the new column, so it never
                    // shows a gap from the side (logs meeting only at an edge or a corner)
                    int dx = at.getX() - prev.getX(), dz = at.getZ() - prev.getZ();
                    BlockPos jx = prev.offset(dx, 0, 0), jz = prev.offset(dx, 0, dz);
                    if (dx != 0 && (p.trunk.contains(jx) || space.free(jx))) addLog(p, jx, Direction.Axis.X, true);
                    if (dz != 0 && (p.trunk.contains(jz) || space.free(jz))) addLog(p, jz, Direction.Axis.Z, true);
                }
                for (BlockPos q : row) addLog(p, q, Direction.Axis.Y, true);
                prev = at;
                double off = s.widthAt(i) == 2 ? 0.5 : 0;
                last = new double[]{cx + off, y, cz + off, s.widthAt(i)};
                centres.computeIfAbsent(y, k -> new ArrayList<>()).add(last);
            }
            if (last != null && (s.main ? leaders == 0 : true)) tops.add(last);
        }
        if (p.trunk.size() > c.maxLogs()) {
            p.failure = "a trunk of " + p.trunk.size() + " logs passes the limit of " + c.maxLogs();
            return p;
        }
        int topY = tops.stream().mapToInt(t -> (int) t[1]).max().orElse(h - 1);

        // the branches, lowest first, each kept only while the logs stay under the limit
        List<Limb> limbs = new ArrayList<>();
        if (c.branches() != null) {
            TreeForm.Branches b = c.branches();
            int n = b.count().draw(r);
            int lo = Math.max(1, (int) Math.floor(b.from() * h)), hi = Math.max(lo, topY - 1);
            double turn = r.nextDouble() * Math.PI * 2;
            for (int k = 0; k < n; k++) {
                double u = n == 1 ? 0.5 : (k + 0.25 + 0.5 * r.nextDouble()) / n;
                int y = lo + (int) Math.round(u * (hi - lo));
                List<double[]> at = centres.get(y);
                if (at == null || at.isEmpty()) continue;
                double[] from = at.get(r.nextInt(at.size()));
                double th = turn + k * GOLDEN * 2 + (r.nextDouble() - 0.5) * 0.6;
                double scale = crown.shape() == TreeForm.Shape.CONE ? 1 - 0.8 * u : 0.7 + 0.3 * Math.sin(Math.PI * Math.min(1, u * 1.2));
                int len = Math.max(1, (int) Math.round(b.length().draw(r) * scale));
                Limb limb = new Limb();
                branch(p, limb, from, th, len, b.rise(), b.droop(), space, o);
                if (b.twigs() && len >= 5 && !limb.logs.isEmpty()) {
                    int at2 = (int) Math.round(len * 0.55);
                    double tx = from[0] + (from[3] / 2.0 + 0.5 + at2) * Math.cos(th), tz = from[2] + (from[3] / 2.0 + 0.5 + at2) * Math.sin(th);
                    double ty = from[1] + b.rise() * at2 - b.droop() * at2 * at2 / (double) len;
                    double side = (r.nextBoolean() ? 1 : -1) * (0.6 + 0.3 * r.nextDouble());
                    branch(p, limb, new double[]{tx, ty, tz, 0}, th + side, Math.max(2, len / 3), b.rise() + 0.4, b.droop(), space, o);
                }
                limbs.add(limb);
            }
        }
        for (Limb limb : limbs) {
            if (p.logs.size() + limb.logs.size() > c.maxLogs()) {
                p.branchesLeftOff++;
                limb.tips.clear();
                continue;
            }
            limb.logs.forEach((q, ax) -> addLog(p, q, ax, false));
        }

        // the roots
        if (c.roots() != null) {
            TreeForm.Roots rc = c.roots();
            int n = rc.count().draw(r);
            double start = r.nextDouble() * Math.PI * 2;
            double ox = w == 2 ? 0.5 : 0, oz = ox;
            for (int k = 0; k < n; k++) {
                double th = start + k * 2 * Math.PI / Math.max(1, n) + (r.nextDouble() - 0.5) * 0.7;
                int len = rc.length().draw(r);
                LinkedHashMap<BlockPos, Direction.Axis> root = new LinkedHashMap<>();
                double reach0 = w / 2.0 + 0.5;
                for (int s = 0; s < len; s++) {
                    double d = reach0 + s;
                    int x = (int) Math.floor(ox + d * Math.cos(th) + 0.5), z = (int) Math.floor(oz + d * Math.sin(th) + 0.5);
                    boolean over = s < (len >= 4 ? 2 : 1);
                    BlockPos q = o.offset(x, over ? 0 : -1, z);
                    if (p.logs.containsKey(q) || root.containsKey(q)) continue;
                    if (over ? !(space.free(q) && space.ground(q.below())) : !(space.ground(q) || space.free(q))) break;
                    root.put(q.immutable(), Math.abs(Math.cos(th)) >= Math.abs(Math.sin(th)) ? Direction.Axis.X : Direction.Axis.Z);
                }
                if (p.logs.size() + root.size() > c.maxLogs()) break;
                root.forEach((q, ax) -> {
                    addLog(p, q, ax, false);
                    p.roots.add(q);
                });
            }
            if (rc.flare() && w >= 2) {
                for (int[] f : footprint(w, true)) {
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        BlockPos q = o.offset(f[0] + d.getStepX(), 0, f[1] + d.getStepZ());
                        if (p.logs.containsKey(q) || r.nextFloat() > 0.45F || p.logs.size() >= c.maxLogs()) continue;
                        if (!space.free(q) || !space.ground(q.below())) continue;
                        addLog(p, q, Direction.Axis.Y, false);
                        p.roots.add(q);
                    }
                }
            }
        }

        // the crown
        Set<BlockPos> candidates = new LinkedHashSet<>();
        int tipRadius = crown.tipRadius() > 0 ? crown.tipRadius() : Math.max(1, radius - 1);
        List<BlockPos> tips = new ArrayList<>();
        for (Limb limb : limbs) tips.addAll(limb.tips);
        switch (crown.shape()) {
            case ROUND, WEEPING -> {
                for (double[] t : tops) {
                    cluster(candidates, r, o, t[0], t[1] + Math.max(1, crownHeight / 2.0 - 1), t[2], radius, Math.max(1.5, crownHeight / 2.0), crown.gaps());
                }
                for (BlockPos t : tips) {
                    cluster(candidates, r, o, t.getX() - o.getX(), t.getY() - o.getY() + 1, t.getZ() - o.getZ(), tipRadius,
                            Math.max(1.5, tipRadius * 0.75), crown.gaps());
                }
                if (crown.shape() == TreeForm.Shape.WEEPING) weep(candidates, r, o);
            }
            case FLAT -> {
                for (double[] t : tops) pad(candidates, r, o, t[0], (int) t[1] + 1, t[2], radius, crown.gaps());
                for (BlockPos t : tips) pad(candidates, r, o, t.getX() - o.getX(), t.getY() - o.getY() + 1, t.getZ() - o.getZ(), tipRadius, crown.gaps());
            }
            case CONE, COLUMN -> {
                boolean cone = crown.shape() == TreeForm.Shape.CONE;
                for (double[] t : tops) {
                    int ty = (int) t[1];
                    // a tip over the top, then rows down the trunk
                    candidates.add(o.offset((int) Math.floor(t[0] + 0.5), ty + 1, (int) Math.floor(t[2] + 0.5)));
                    if (cone) candidates.add(o.offset((int) Math.floor(t[0] + 0.5), ty + 2, (int) Math.floor(t[2] + 0.5)));
                    int tierLen = crown.tiers() > 0 ? Math.max(2, crownHeight / crown.tiers()) : 0;
                    for (int k = 0; k <= crownHeight; k++) {
                        int y = ty - k + 1;
                        if (y < 1) break;
                        double rk;
                        if (cone) {
                            rk = radius * Math.pow((k + 1.0) / (crownHeight + 1.0), 0.85);
                            if (tierLen > 0) rk *= 0.5 + 0.5 * ((k % tierLen) + 1.0) / tierLen;
                        } else {
                            rk = radius * Math.pow(Math.sin(Math.PI * (k + 1.0) / (crownHeight + 2.0)), 0.6);
                        }
                        double[] at = nearestCentre(centres, y, t);
                        disc(candidates, r, o, at[0], y, at[2], rk, crown.gaps());
                    }
                }
                // the branches' tips fill in under the tiers
                for (BlockPos t : tips) cluster(candidates, r, o, t.getX() - o.getX(), t.getY() - o.getY(), t.getZ() - o.getZ(), tipRadius, 1.2, crown.gaps());
            }
        }
        // only where the tree may put them, within reach, and within six steps of a log
        candidates.removeIf(q -> p.logs.containsKey(q) || Math.abs(q.getX() - o.getX()) > REACH || Math.abs(q.getZ() - o.getZ()) > REACH
                || q.getY() < o.getY() || !space.free(q));
        ArrayDeque<BlockPos> queue = new ArrayDeque<>();
        Map<BlockPos, Integer> dist = new HashMap<>();
        for (BlockPos q : p.logs.keySet()) {
            if (p.roots.contains(q)) continue;
            dist.put(q, 0);
            queue.add(q);
        }
        while (!queue.isEmpty()) {
            BlockPos q = queue.poll();
            int d = dist.get(q);
            if (d >= MAX_DISTANCE) continue;
            for (Direction dir : Direction.values()) {
                BlockPos n = q.relative(dir);
                if (!candidates.contains(n) || dist.containsKey(n)) continue;
                dist.put(n, d + 1);
                queue.add(n);
            }
        }
        for (BlockPos q : candidates) {
            Integer d = dist.get(q);
            if (d != null && d >= 1) p.leaves.put(q, d);
        }
        return p;
    }

    private static void addLog(TreePlan p, BlockPos q, Direction.Axis axis, boolean trunk) {
        BlockPos k = q.immutable();
        if (trunk) {
            p.trunk.add(k);
            p.logs.put(k, axis);
        } else {
            p.logs.putIfAbsent(k, axis);
        }
    }

    /** One branch from a stem point (x, y, z, width) out along angle th, as a run of logs lying along it. */
    private static void branch(TreePlan p, Limb limb, double[] from, double th, int len, double rise, double droop, Space space, BlockPos o) {
        double reach0 = from[3] / 2.0 + 0.5;
        BlockPos prev = o.offset((int) Math.floor(from[0] + 0.5), (int) Math.floor(from[1] + 0.5), (int) Math.floor(from[2] + 0.5));
        BlockPos tip = null;
        for (int s = 1; s <= len; s++) {
            double d = reach0 + s - 1;
            double x = from[0] + d * Math.cos(th), z = from[2] + d * Math.sin(th);
            double y = from[1] + rise * s - droop * s * s / (double) len;
            BlockPos q = o.offset((int) Math.floor(x + 0.5), (int) Math.floor(y + 0.5), (int) Math.floor(z + 0.5));
            if (Math.abs(q.getX() - o.getX()) > REACH - 1 || Math.abs(q.getZ() - o.getZ()) > REACH - 1 || q.getY() <= o.getY()) break;
            boolean stop = false;
            for (BlockPos m : line(prev, q)) {
                if (m.equals(prev) || p.trunk.contains(m)) continue;
                if (!limb.logs.containsKey(m) && !p.logs.containsKey(m) && !space.free(m)) {
                    stop = true;
                    break;
                }
                limb.logs.putIfAbsent(m.immutable(), axisOf(prev, q));
                tip = m.immutable();
            }
            if (stop) break;
            prev = q;
        }
        if (tip != null) limb.tips.add(tip);
    }

    /** The blocks on a straight line from a to b, both ends included, each touching the last (26-connected). */
    static List<BlockPos> line(BlockPos a, BlockPos b) {
        List<BlockPos> out = new ArrayList<>();
        int dx = b.getX() - a.getX(), dy = b.getY() - a.getY(), dz = b.getZ() - a.getZ();
        int n = Math.max(Math.abs(dx), Math.max(Math.abs(dy), Math.abs(dz)));
        for (int i = 0; i <= n; i++) {
            double t = n == 0 ? 0 : (double) i / n;
            BlockPos q = new BlockPos((int) Math.round(a.getX() + dx * t), (int) Math.round(a.getY() + dy * t), (int) Math.round(a.getZ() + dz * t));
            if (out.isEmpty() || !out.get(out.size() - 1).equals(q)) out.add(q);
        }
        return out;
    }

    /** The axis a log between two blocks lies along: the way they differ most. */
    static Direction.Axis axisOf(BlockPos a, BlockPos b) {
        int dx = Math.abs(b.getX() - a.getX()), dy = Math.abs(b.getY() - a.getY()), dz = Math.abs(b.getZ() - a.getZ());
        if (dy >= dx && dy >= dz) return Direction.Axis.Y;
        return dx >= dz ? Direction.Axis.X : Direction.Axis.Z;
    }

    /** A trunk's cross-section: one block, 2x2, or a plus (squared off at the foot when {@code foot}). */
    static int[][] footprint(int w, boolean foot) {
        return switch (w) {
            case 2 -> new int[][]{{0, 0}, {1, 0}, {0, 1}, {1, 1}};
            case 3 -> foot ? new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}}
                    : new int[][]{{0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
            default -> new int[][]{{0, 0}};
        };
    }

    private static double[] nearestCentre(Map<Integer, List<double[]>> centres, int y, double[] top) {
        for (int dy = 0; dy < 4; dy++) {
            List<double[]> l = centres.get(y - dy);
            if (l == null) continue;
            double[] best = l.get(0);
            double bd = Double.MAX_VALUE;
            for (double[] c : l) {
                double d = (c[0] - top[0]) * (c[0] - top[0]) + (c[2] - top[2]) * (c[2] - top[2]);
                if (d < bd) {
                    bd = d;
                    best = c;
                }
            }
            return best;
        }
        return top;
    }

    /** A rounded cluster of leaves, rx across and ry high, round (cx, cy, cz) from the foot, its outside gapped. */
    private static void cluster(Set<BlockPos> out, RandomSource r, BlockPos o, double cx, double cy, double cz, double rx, double ry, float gaps) {
        int ex = (int) Math.ceil(rx), ey = (int) Math.ceil(ry);
        int bx = (int) Math.floor(cx + 0.5), by = (int) Math.floor(cy + 0.5), bz = (int) Math.floor(cz + 0.5);
        for (int dy = -ey; dy <= ey; dy++) {
            for (int dx = -ex; dx <= ex; dx++) {
                for (int dz = -ex; dz <= ex; dz++) {
                    double fx = bx + dx - cx, fy = by + dy - cy, fz = bz + dz - cz;
                    double d = (fx * fx + fz * fz) / ((rx + 0.5) * (rx + 0.5)) + fy * fy / ((ry + 0.5) * (ry + 0.5));
                    if (d > 1) continue;
                    // the outside is ragged, the underside a little flatter
                    if (d > 0.55 && r.nextFloat() < gaps * (fy < 0 ? 1.4F : 1F)) continue;
                    out.add(o.offset(bx + dx, by + dy, bz + dz));
                }
            }
        }
    }

    /** A flat pad of leaves: a ragged disc, and a smaller one over it. */
    private static void pad(Set<BlockPos> out, RandomSource r, BlockPos o, double cx, int y, double cz, double radius, float gaps) {
        disc(out, r, o, cx, y, cz, radius, gaps);
        disc(out, r, o, cx, y + 1, cz, Math.max(0.8, radius - 1.5), gaps);
    }

    /** One row of leaves: a disc of a radius round (cx, cz) at height y from the foot, its rim gapped. */
    private static void disc(Set<BlockPos> out, RandomSource r, BlockPos o, double cx, int y, double cz, double radius, float gaps) {
        int e = (int) Math.ceil(radius);
        int bx = (int) Math.floor(cx + 0.5), bz = (int) Math.floor(cz + 0.5);
        double lim = (radius + 0.5) * (radius + 0.5);
        for (int dx = -e; dx <= e; dx++) {
            for (int dz = -e; dz <= e; dz++) {
                double fx = bx + dx - cx, fz = bz + dz - cz, d = fx * fx + fz * fz;
                if (d > lim) continue;
                if (d > lim * 0.5 && r.nextFloat() < gaps) continue;
                out.add(o.offset(bx + dx, y, bz + dz));
            }
        }
    }

    /** Strands of leaves hanging from a crown's underside, one to four long. */
    private static void weep(Set<BlockPos> leaves, RandomSource r, BlockPos o) {
        List<BlockPos> under = new ArrayList<>();
        for (BlockPos q : leaves) if (!leaves.contains(q.below())) under.add(q);
        for (BlockPos q : under) {
            if (r.nextFloat() > 0.4F) continue;
            int n = 1 + r.nextInt(4);
            for (int i = 1; i <= n; i++) leaves.add(q.below(i));
        }
    }
}
