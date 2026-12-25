package com.explorationremix.world.surface.tree;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;

import javax.annotation.Nullable;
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
 * sagging as told, the longer ones forking once more near their ends. Each branch is joined face to face, with leaves
 * fanning out along its slope. The crown has leaves round the tops too (or a tiered cone or a column round the trunk),
 * with gaps in its outside. Leaves only grow within six steps of a log through other leaves, so nothing decays.
 * Roots run out over the ground and then into it. Everything stays within {@link #REACH} blocks of the trunk's foot
 * sideways, where a feature may write.
 *
 * <p>0.43.3, for the cypress swamps: a trunk and its limbs may wind round their own lines ({@link Wind}), a swollen foot
 * rises in flutes, and knees stand up out of the water round it. 0.44.0, for the jungles: roots that stand as thin
 * buttresses against the trunk. None of it draws anything from the random source of a tree without it, so every other
 * kind grows as it did.
 *
 * <p>0.45.9, for the swamps' pools: any kind of tree can stand raised over the ground on arching roots ({@link #raised}).
 */
public final class TreePlan {
    /** How far from the foot a tree may reach sideways: a feature may write in the chunks round its own, 16 blocks. */
    public static final int REACH = 15;
    /** How far from a log a leaf may be, as vanilla counts it (one step at a time through leaves); 7 decays. */
    public static final int MAX_DISTANCE = 6;
    /** How far a broad trunk's columns reach down to their own ground, and how far the ground may stand up against it. */
    static final int SINK = 3, BURY = 2;
    private static final double GOLDEN = Math.PI * (3 - Math.sqrt(5));
    /** How many blocks a winding trunk, a limb and a twig take to come round once. */
    private static final double TRUNK_PITCH = 11, LIMB_PITCH = 7, TWIG_PITCH = 5;

    /** What the world holds round a tree. */
    public interface Space {
        /** Whether a tree may put a block here: air, leaves, plants, water. */
        boolean free(BlockPos p);

        /** Whether this block is ground the tree may stand on, or a root run into. */
        boolean ground(BlockPos p);

        /**
         * Whether a broad trunk's foot may take this block's place: free space, and in a world a slab laid on a step of
         * the ground (Terrain Slabs). A foot twelve or more columns wide on a hillside always holds such a slab.
         */
        default boolean gives(BlockPos p) { return free(p); }

        /** Prevailing wind in radians. Flat test plots face east. */
        default double wind() { return 0; }

        /** Whether water stands here. Free all the same: a trunk or a knee rises through it. */
        default boolean water(BlockPos p) { return false; }
    }

    public final BlockPos origin;
    /** Every log, in the order laid (trunk, branches, roots), with the axis it lies along. */
    public final LinkedHashMap<BlockPos, Direction.Axis> logs = new LinkedHashMap<>();
    /** The trunk's and leaders' logs. */
    public final Set<BlockPos> trunk = new LinkedHashSet<>();
    /** The roots' logs, a fluted foot's among them. */
    public final Set<BlockPos> roots = new LinkedHashSet<>();
    /** The arching roots of a raised tree as far as they show over the ground, among {@link #logs}, and their outer halves (0.45.9). */
    public final Set<BlockPos> arches = new LinkedHashSet<>(), ends = new LinkedHashSet<>();
    /** The knees round a swamp cypress: wood of their own, no part of {@link #logs}, so felling the tree leaves them. */
    public final Set<BlockPos> knees = new LinkedHashSet<>();
    /** Every leaf, with its distance from the nearest log (1 to {@link #MAX_DISTANCE}). */
    public final LinkedHashMap<BlockPos, Integer> leaves = new LinkedHashMap<>();
    /** The ground blocks under the trunk. */
    public final Set<BlockPos> footprint = new LinkedHashSet<>();
    /** Why the tree does not fit, or null when it does. */
    public String failure;
    /** Branches left off for the log limit (for checks). */
    public int branchesLeftOff;
    /** Whether it stands in the air, on arching roots. */
    private final boolean raised;

    private TreePlan(BlockPos origin, boolean raised) {
        this.origin = origin;
        this.raised = raised;
    }

    public boolean ok() { return failure == null; }

    /** Use bark where a bend, buttress or branch would otherwise show a sawn end to the air. */
    boolean exposedEnd(BlockPos pos, Direction.Axis axis) {
        Direction forward = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
        return open(pos.relative(forward)) || open(pos.relative(forward.getOpposite()));
    }

    private boolean open(BlockPos pos) {
        return (raised || pos.getY() >= origin.getY()) && !logs.containsKey(pos) && !leaves.containsKey(pos);
    }

    /**
     * How a trunk or a limb winds round its own line: {@code reach} blocks out from it, turning {@code turn} radians a
     * block from {@code start}. It leaves the line slowly, so a joint stays where it was.
     */
    private record Wind(double reach, double start, double turn) {
        static final Wind NONE = new Wind(0, 0, 0);

        /** One turn takes about {@code pitch} blocks, either way round. */
        static Wind draw(RandomSource r, double reach, double pitch) {
            if (reach <= 0) return NONE;
            double start = r.nextDouble() * Math.PI * 2;
            return new Wind(reach, start, (r.nextBoolean() ? 2 : -2) * Math.PI / (pitch * (0.8 + 0.4 * r.nextDouble())));
        }

        /** One way off the line after {@code s} blocks, and the way square to it, in {@code over} blocks to the full reach. */
        double cos(double s, double over) { return reach * Math.min(1, s / over) * Math.cos(start + turn * s); }

        double sin(double s, double over) { return reach * Math.min(1, s / over) * Math.sin(start + turn * s); }
    }

    /** A stem: the trunk below a fork, or one leader above it. */
    private record Stem(double baseX, double baseZ, int baseY, int height, double angle, double lean, double bend, int width, boolean main,
                        int taper, Wind wind) {
        double offset(int i) {
            double t = height <= 1 ? 1 : (double) i / (height - 1);
            double f = (1 - bend) * t + bend * Math.pow(t, 2.5);
            return lean * f;
        }

        double cx(int i) { return baseX + offset(i) * Math.cos(angle) + wind.cos(i, 5); }

        double cz(int i) { return baseZ + offset(i) * Math.sin(angle) + wind.sin(i, 5); }

        /**
         * The width at step i: a block narrower from step taper up (0.39.9: the top quarter of a wide trunk that never
         * forks, the top third of a wide leader; a trunk that forks keeps its width up to the fork, so its leaders
         * spring from a thick trunk and never thin twice, which read as a staircase from the side).
         */
        int widthAt(int i) {
            if (i < taper || width < 2) return width;
            // A bottle trunk draws in one block on each side. Keep the neck centred on the foot.
            return width >= 4 ? width - 2 : width - 1;
        }
    }

    /** A branch and its twig, kept or left off as one, and the places their leaves gather. */
    private static final class Limb {
        final LinkedHashMap<BlockPos, Direction.Axis> logs = new LinkedHashMap<>();
        final List<BlockPos> tips = new ArrayList<>();
    }

    /** How many arching roots at least must reach the ground for a raised tree to stand. */
    private static final int LEGS = 3;

    public static TreePlan build(TreeForm c, RandomSource r, BlockPos o, Space space) { return build(c, r, o, space, null); }

    /**
     * A tree raised on arching roots (0.45.9), over a pool say: its trunk begins at {@code o} in the air, and a root arches
     * out from its foot and down to each of {@code feet}, the top blocks of the ground they stand on. They take the place of
     * the kind's own roots.
     */
    public static TreePlan raised(TreeForm c, RandomSource r, BlockPos o, Space space, List<BlockPos> feet) { return build(c, r, o, space, feet); }

    private static TreePlan build(TreeForm c, RandomSource r, BlockPos o, Space space, @Nullable List<BlockPos> feet) {
        TreePlan p = new TreePlan(o.immutable(), feet != null);
        int h = c.height().draw(r);
        int w = c.width();
        double angle = r.nextDouble() * Math.PI * 2;
        double lean = c.lean().draw(r) * h;
        TreeForm.Crown crown = c.crown();
        boolean cascade = crown.shape() == TreeForm.Shape.CASCADE;
        boolean swept = crown.shape() == TreeForm.Shape.SWEPT;
        if (swept) angle = space.wind() + (angle - Math.PI) * 0.09;
        int radius = crown.radius().draw(r);
        int crownHeight = crown.height().draw(r);

        // the foot: the ground under it, and room for its lower part
        // (0.42.0) A trunk four or five wide seldom finds a level foot: on real hills almost no baobab took root. It
        // stands on uneven ground instead. Each of its columns reaches down to its own ground, up to SINK blocks under
        // the foot, and where the hill rises against it the earth stands in for its wood, up to BURY blocks over the
        // foot. Rock, water and a drop deeper than that still refuse it. A slab laid on a step of the ground is no
        // ground of its own: the foot takes its place.
        // (0.44.0) So do the jungles' and cloud forests' old trees, two blocks wide, whose hills are steeper still.
        boolean broad = w >= 4 || w >= 2 && c.roots() != null && c.roots().grip();
        Map<Long, Integer> earth = new HashMap<>();
        if (feet == null) for (int[] f : footprint(w, true)) {
            BlockPos g = o.offset(f[0], -1, f[1]);
            if (broad) {
                int rise = BURY + 1;
                while (rise >= -SINK && space.gives(g.above(rise))) rise--;
                g = g.above(rise);
                if (rise > BURY || rise < -SINK || !space.ground(g)) {
                    p.failure = "no ground for a broad trunk at " + g.toShortString();
                    return p;
                }
                earth.put(BlockPos.asLong(g.getX(), 0, g.getZ()), g.getY());
                for (int y = g.getY() + 1; y < o.getY(); y++) addLog(p, new BlockPos(g.getX(), y, g.getZ()), Direction.Axis.Y, true);
            } else if (!space.ground(g)) {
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
            else stems.add(new Stem(0, 0, 0, forkAt, angle, lean * forkAt / h, c.bend(), w, true, forkAt, Wind.draw(r, c.twist(), TRUNK_PITCH)));
            if (leaders > 0) {
                Stem trunk = stems.get(0);
                double bx = trunk.cx(forkAt - 1), bz = trunk.cz(forkAt - 1);
                double start = r.nextDouble() * Math.PI * 2;
                for (int k = 0; k < leaders; k++) {
                    int lh = Math.max(3, h - forkAt + r.nextInt(5) - 2);
                    double la = start + k * 2 * Math.PI / leaders + (r.nextDouble() - 0.5) * 0.8;
                    stems.add(new Stem(bx, bz, forkAt, lh, la, fork.spread() * lh, 0.0, Math.max(1, w - 1), false, lh * 2 / 3,
                            Wind.draw(r, c.twist(), TRUNK_PITCH)));
                }
            }
        }
        if (stems.isEmpty()) stems.add(new Stem(0, 0, 0, h, angle, lean, c.bend(), w, true, h * 3 / 4, Wind.draw(r, c.twist(), TRUNK_PITCH)));

        // The trunk must reach its fork, or at least two thirds of full height if unforked.
        Map<Integer, List<double[]>> centres = new HashMap<>();
        List<double[]> tops = new ArrayList<>();
        for (Stem s : stems) {
            BlockPos prev = null;
            double[] last = null;
            for (int i = 0; i < s.height; i++) {
                int y = s.baseY + i;
                double cx = s.cx(i), cz = s.cz(i);
                if (cascade && s.main) {
                    // Wind across the lean, returning to the normal centre at the foot and at the top.
                    double turn = Math.sin(2 * Math.PI * Math.max(0, i - 1) / (s.height - 2));
                    cx -= turn * Math.sin(s.angle);
                    cz += turn * Math.cos(s.angle);
                }
                int bx = (int) Math.floor(cx + 0.5), bz = (int) Math.floor(cz + 0.5);
                BlockPos at = o.offset(bx, y, bz);
                boolean required = s.main && (leaders > 0 || i < Math.max(3, h * 2 / 3));
                if (Math.abs(bx) > REACH - 1 || Math.abs(bz) > REACH - 1) {
                    if (required) {
                        p.failure = "trunk out of reach at " + at.toShortString();
                        return p;
                    }
                    break;
                }
                boolean blocked = false;
                List<BlockPos> row = new ArrayList<>();
                // The giant's neck is a full three by three so its boughs still have a stout joint.
                for (int[] f : footprint(s.widthAt(i), i < 2 || s.width == 5)) {
                    BlockPos q = at.offset(f[0], 0, f[1]);
                    // the hill itself where it stands against a broad trunk's uphill side
                    Integer hill = earth.get(BlockPos.asLong(q.getX(), 0, q.getZ()));
                    if (hill != null && q.getY() <= hill) continue;
                    boolean open = s.main && broad && i <= BURY + 1 ? space.gives(q) : space.free(q);
                    if (!p.trunk.contains(q) && !open) blocked = true;
                    row.add(q);
                }
                // A thin or sharply bending stem needs a bridge under the new column. Check it like the row itself.
                List<BlockPos> bridge = prev != null && !p.trunk.contains(at.below()) ? line(prev, at.below()) : List.of();
                for (BlockPos q : bridge) if (!p.trunk.contains(q) && !space.free(q)) blocked = true;
                if (blocked) {
                    if (required) {
                        p.failure = "no room for the trunk at " + at.toShortString();
                        return p;
                    }
                    break;
                }
                for (BlockPos q : bridge) {
                    if (!p.trunk.contains(q)) addLog(p, q, axisOf(prev, q), true);
                    prev = q;
                }
                for (BlockPos q : row) addLog(p, q, Direction.Axis.Y, true);
                prev = at;
                double off = (s.widthAt(i) & 1) == 0 ? 0.5 : 0;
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

        if (feet != null && arches(p, w, r, o, space, feet) < LEGS) {
            p.failure = "too few of its roots reach the ground";
            return p;
        }

        // the branches, lowest first, each kept only while the logs stay under the limit
        List<Limb> limbs = new ArrayList<>();
        if (c.branches() != null) {
            TreeForm.Branches b = c.branches();
            int n = b.count().draw(r);
            int lo = Math.max(1, (int) Math.floor(b.from() * h)), hi = Math.max(lo, topY - 1);
            // A wisteria's low arm sweeps away from its high crown, opening a window under the arch.
            double turn = cascade ? angle + Math.PI : r.nextDouble() * Math.PI * 2;
            for (int k = 0; k < n; k++) {
                double u = n == 1 ? 0.5 : (k + 0.25 + 0.5 * r.nextDouble()) / n;
                int y = lo + (int) Math.round(u * (hi - lo));
                List<double[]> at = centres.get(y);
                if (at == null || at.isEmpty()) continue;
                double th = turn + k * GOLDEN + (r.nextDouble() - 0.5) * 0.6;
                // Alternate to either side of the lean, with the highest boughs closest to the wind.
                if (swept) th = angle + (k % 2 == 0 ? 1 : -1) * (0.85 - 0.5 * u + 0.18 * Math.cos(th));
                // A fork's outermost leader in this direction has the light. Avoid growing through its siblings.
                double[] from = at.get(0);
                for (int j = 1; j < at.size(); j++) {
                    double[] stem = at.get(j);
                    if ((stem[0] - from[0]) * Math.cos(th) + (stem[2] - from[2]) * Math.sin(th) > 0) from = stem;
                }
                double scale = switch (crown.shape()) {
                    case CONE -> 1 - 0.8 * u;
                    case CASCADE -> 1 - 0.22 * u;
                    default -> 0.7 + 0.3 * Math.sin(Math.PI * Math.min(1, u * 1.2));
                };
                int len = Math.max(1, (int) Math.round(b.length().draw(r) * scale));
                Limb limb = new Limb();
                if (b.twist() > 0) {
                    // A winding limb sweeps round to one side, and forks to either side of itself.
                    int[] forks = !b.twigs() || len < 4 ? new int[0] : len < 7 ? new int[]{(int) Math.round(len * 0.55)}
                            : new int[]{(int) Math.round(len * 0.42), (int) Math.round(len * 0.74)};
                    double sweep = (r.nextDouble() - 0.5) * 1.6 / len;
                    List<BlockPos> joints = branch(p, limb, from, th, len, b.rise(), b.droop(), sweep, Wind.draw(r, b.twist(), LIMB_PITCH), forks, space, o);
                    int hand = r.nextBoolean() ? 1 : -1;
                    for (int f = 0; f < joints.size(); f++, hand = -hand) {
                        double way = th + sweep * forks[f] + hand * (0.7 + 0.5 * r.nextDouble());
                        branch(p, limb, joint(joints.get(f), o), way, Math.max(2, (int) Math.round(len * 0.42)), b.rise() + 0.2, b.droop(), 0,
                                Wind.draw(r, b.twist() * 0.6, TWIG_PITCH), new int[0], space, o);
                    }
                    limbs.add(limb);
                    continue;
                }
                List<BlockPos> fork = branch(p, limb, from, th, len, b.rise(), b.droop(), 0, Wind.NONE, new int[]{(int) Math.round(len * 0.55)}, space, o);
                if (b.twigs() && len >= 5 && !fork.isEmpty()) {
                    double side = (r.nextBoolean() ? 1 : -1) * (0.6 + 0.3 * r.nextDouble());
                    branch(p, limb, joint(fork.get(0), o), th + side, Math.max(2, len / 3), b.rise() + 0.4, b.droop(), 0, Wind.NONE, new int[0], space, o);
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
        if (c.roots() != null && feet == null) {
            TreeForm.Roots rc = c.roots();
            int n = rc.count().draw(r);
            double start = r.nextDouble() * Math.PI * 2;
            double ox = (w & 1) == 0 ? 0.5 : 0, oz = ox;
            for (int k = 0; k < n; k++) {
                double th = start + k * 2 * Math.PI / Math.max(1, n) + (r.nextDouble() - 0.5) * 0.7;
                int len = rc.length().draw(r);
                if (rc.buttress() != null) {
                    buttress(p, c, o, space, th, len, rc.buttress().draw(r));
                    continue;
                }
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
            if (rc.flutes() != null) flutes(p, c, r, o, space, rc.flutes().draw(r));
            if (rc.knees() != null) knees(p, w, r, o, space, rc.knees().draw(r));
        }

        // the crown
        Set<BlockPos> candidates = new LinkedHashSet<>();
        int tipRadius = crown.tipRadius() > 0 ? crown.tipRadius() : Math.max(1, radius - 1);
        List<BlockPos> tips = new ArrayList<>();
        for (Limb limb : limbs) tips.addAll(limb.tips);
        switch (crown.shape()) {
            case CASCADE -> {
                for (double[] t : tops) {
                    BlockPos top = o.offset((int) Math.round(t[0]), (int) t[1], (int) Math.round(t[2]));
                    cascade(candidates, r, top, radius, crownHeight, crown.gaps(), angle);
                }
                for (BlockPos t : tips) {
                    double th = Math.atan2(t.getZ() - o.getZ(), t.getX() - o.getX());
                    cascade(candidates, r, t, tipRadius, Math.max(1, crownHeight - 1), crown.gaps(), th);
                }
            }
            case ROUND, WEEPING -> {
                for (double[] t : tops) {
                    cluster(candidates, r, o, t[0], t[1] + Math.max(1, crownHeight / 2.0 - 1), t[2],
                            radius, Math.max(1.5, crownHeight / 2.0), crown.gaps(), angle, 0);
                }
                // Birch boughs climb in narrow fans. Level boughs carry broad shallow shelves.
                double slope = c.branches() == null ? 0 : Math.max(-0.5, Math.min(0.8, c.branches().rise() - c.branches().droop()));
                double depth = Math.max(1.25, tipRadius * (0.5 + 0.5 * Math.max(0, slope)));
                for (BlockPos t : tips) {
                    int x = t.getX() - o.getX(), z = t.getZ() - o.getZ();
                    cluster(candidates, r, o, x, t.getY() - o.getY() + 1, z, tipRadius, depth, crown.gaps(), Math.atan2(z, x), slope);
                }
                if (crown.shape() == TreeForm.Shape.WEEPING) weep(candidates, r, o);
            }
            case FLAT, SWEPT -> {
                for (double[] t : tops) pad(candidates, r, o, t[0], (int) t[1] + 1, t[2], radius, crown.gaps());
                for (BlockPos t : tips) pad(candidates, r, o, t.getX() - o.getX(), t.getY() - o.getY() + 1, t.getZ() - o.getZ(), tipRadius, crown.gaps());
                if (swept) {
                    // Let needles curl around the exposed ends of the limbs. Follow the ragged edge of
                    // the pad above, leaving open air between it and the trunk on the windward side.
                    double dx = Math.cos(angle), dz = Math.sin(angle);
                    for (BlockPos tip : tips) {
                        candidates.add(tip.below());
                        for (int x = -tipRadius; x <= tipRadius; x++) {
                            for (int z = -tipRadius; z <= tipRadius; z++) {
                                double along = x * dx + z * dz;
                                if (along < -1 || x * x + z * z > 2 + 1.5 * along) continue;
                                BlockPos q = tip.offset(x, 0, z);
                                if (candidates.contains(q.above())) candidates.add(q);
                            }
                        }
                    }
                }
            }
            case BARE -> {}
            case PALM -> {
                // New leaves point up in the centre. The long blades arch away from them, with shorter
                // diagonal fans between. Alternate high and low pairs so the sky shows through in profile.
                for (double[] t : tops) {
                    BlockPos wood = o.offset((int) Math.floor(t[0] + 0.5), (int) t[1], (int) Math.floor(t[2] + 0.5)), head = wood.above();
                    candidates.add(head);
                    candidates.add(head.above());
                    int high = r.nextInt(2);
                    int[] spear = COMPASS[2 * r.nextInt(4)];
                    candidates.add(head.above().offset(spear[0], 0, spear[1]));
                    for (int k = 0; k < 8; k++) {
                        int dx = COMPASS[k][0], dz = COMPASS[k][1];
                        boolean diagonal = (k & 1) == 1;
                        if (diagonal) {
                            if (r.nextFloat() < crown.gaps() * 0.3F) continue;
                            frond(candidates, r, r.nextBoolean() ? head : wood, dx, dz, 2, 1, 0);
                        } else {
                            int lift = (k / 2) % 2 == high ? 1 : 0;
                            int length = Math.max(3, radius - r.nextInt(2));
                            frond(candidates, r, wood, dx, dz, length, crownHeight, lift);
                            // One side leaflet at the bend, leaving a narrow, hanging tip.
                            int side = r.nextBoolean() ? 1 : -1;
                            candidates.add(wood.offset(2 * dx - side * dz, lift, 2 * dz + side * dx));
                        }
                    }
                }
                for (BlockPos t : tips) {
                    candidates.add(t.above());
                    int dx = Integer.signum(t.getX() - o.getX()), dz = Integer.signum(t.getZ() - o.getZ());
                    if (dx != 0 || dz != 0) frond(candidates, r, t.above(), dx, dz, Math.max(2, tipRadius), crownHeight, 0);
                }
            }
            case CONE, COLUMN -> {
                boolean cone = crown.shape() == TreeForm.Shape.CONE;
                for (double[] t : tops) {
                    int ty = (int) t[1];
                    // a tip over the top, then rows down the trunk
                    candidates.add(o.offset((int) Math.floor(t[0] + 0.5), ty + 1, (int) Math.floor(t[2] + 0.5)));
                    if (cone) candidates.add(o.offset((int) Math.floor(t[0] + 0.5), ty + 2, (int) Math.floor(t[2] + 0.5)));
                    int depth = Math.min(crownHeight, ty);
                    for (int k = 0; k <= depth; k++) {
                        int y = ty - k + 1;
                        double rk;
                        if (cone) {
                            rk = coneRadius(k, depth, radius, crown.tiers());
                        } else {
                            rk = radius * Math.pow(Math.sin(Math.PI * (k + 1.0) / (crownHeight + 2.0)), 0.6);
                        }
                        double[] at = nearestCentre(centres, y, t);
                        disc(candidates, r, o, at[0], y, at[2], rk, crown.gaps());
                    }
                }
                // A fir's limbs carry needles over the wood and to either side, with a fringe below the tip.
                if (cone) {
                    for (BlockPos q : p.logs.keySet()) {
                        if (p.trunk.contains(q) || p.roots.contains(q)) continue;
                        candidates.add(q.above());
                        for (Direction d : Direction.Plane.HORIZONTAL) {
                            if (r.nextFloat() >= crown.gaps()) candidates.add(q.relative(d));
                        }
                    }
                }
                for (BlockPos t : tips) {
                    int x = t.getX() - o.getX(), y = t.getY() - o.getY(), z = t.getZ() - o.getZ();
                    if (cone) {
                        disc(candidates, r, o, x, y, z, tipRadius, crown.gaps());
                        candidates.add(t.below());
                    } else cluster(candidates, r, o, x, y, z, tipRadius, 1.2, crown.gaps(), 0, 0);
                }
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

    /**
     * The flutes of a swollen foot (0.43.3): ridges of wood up the trunk's sides, up to {@code most} blocks high at their
     * crests and hardly anything in the furrows between, the highest stepping out once more at the ground.
     */
    private static void flutes(TreePlan p, TreeForm c, RandomSource r, BlockPos o, Space space, int most) {
        int w = c.width(), ridges = w < 2 ? 2 : 3 + r.nextInt(2);
        double mid = (w & 1) == 0 ? 0.5 : 0, start = r.nextDouble() * Math.PI * 2;
        for (int[] f : footprint(w, true)) {
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = f[0] + d.getStepX(), z = f[1] + d.getStepZ();
                if (p.trunk.contains(o.offset(x, 0, z))) continue;
                double crest = 0.5 + 0.5 * Math.cos(ridges * (Math.atan2(z - mid, x - mid) - start));
                int up = (int) Math.round(most * (0.15 + 0.85 * crest)) - r.nextInt(2);
                if (up < 1 || !upright(p, c, space, o.offset(x, 0, z), up)) continue;
                if (up >= 3) upright(p, c, space, o.offset(x + d.getStepX(), 0, z + d.getStepZ()), 1 + r.nextInt(up - 1));
            }
        }
    }

    /**
     * A buttress (0.44.0): a fin of wood one block thick, {@code high} blocks up the trunk where it leaves it, sweeping
     * down to the ground {@code len} blocks out along {@code th}.
     */
    private static void buttress(TreePlan p, TreeForm c, BlockPos o, Space space, double th, int len, int high) {
        double mid = (c.width() & 1) == 0 ? 0.5 : 0, foot = c.width() / 2.0;
        BlockPos prev = o.offset((int) Math.floor(mid + (foot - 0.5) * Math.cos(th) + 0.5), 0, (int) Math.floor(mid + (foot - 0.5) * Math.sin(th) + 0.5));
        for (int s = 0; s < len; s++) {
            double d = foot + 0.5 + s;
            BlockPos at = o.offset((int) Math.floor(mid + d * Math.cos(th) + 0.5), 0, (int) Math.floor(mid + d * Math.sin(th) + 0.5));
            int up = Math.max(1, (int) Math.round(high * Math.pow(1 - (s + 0.4) / len, 1.3)));
            // a step across a corner takes the block between too, so the fin never breaks into loose columns
            for (BlockPos q : line(prev, at)) {
                if (p.trunk.contains(q)) continue;
                if (!upright(p, c, space, q, up)) return;
            }
            prev = at;
        }
    }

    /** Wood from a column's own ground, up to SINK blocks under the foot, to {@code up} blocks over it. */
    private static boolean upright(TreePlan p, TreeForm c, Space space, BlockPos at, int up) {
        int y = Math.min(up, 1);
        while (y > -SINK && space.gives(at.above(y - 1))) y--;
        if (!space.ground(at.above(y - 1))) return false;
        boolean any = false;
        for (; y < up && p.logs.size() < c.maxLogs(); y++) {
            BlockPos q = at.above(y);
            if (p.logs.containsKey(q)) continue;
            if (!space.gives(q)) break;
            addLog(p, q, Direction.Axis.Y, false);
            p.roots.add(q.immutable());
            any = true;
        }
        return any;
    }

    /**
     * The roots a raised tree stands on (0.45.9), one to each of {@code feet}, and how many of them got there. A root runs down
     * the trunk's side in a ridge, leaves it nearly level and two blocks deep, and falls ever more steeply, as a mangrove's
     * does. About every second one splits on the way.
     */
    private static int arches(TreePlan p, int width, RandomSource r, BlockPos o, Space space, List<BlockPos> feet) {
        double mid = (width & 1) == 0 ? 0.5 : 0, side = width / 2.0 + 0.4;
        int landed = 0;
        for (BlockPos f : feet) {
            double dx = f.getX() - o.getX() - mid, dz = f.getZ() - o.getZ() - mid, len = Math.hypot(dx, dz);
            int leaves = r.nextInt(2), ridge = 1 + r.nextInt(3);
            double square = 1.9 + 0.7 * r.nextDouble(), bow = (r.nextDouble() - 0.5) * 0.34 * len, thick = 0.25 + 0.2 * r.nextDouble();
            boolean split = r.nextFloat() < 0.55F;
            int hand = r.nextBoolean() ? 1 : -1;
            double apart = hand * (1.7 + 1.3 * r.nextDouble()), further = 1.4 * r.nextDouble() - 0.4;
            if (len < side + 1) continue;
            double[] from = {mid + side * dx / len, leaves, mid + side * dz / len};
            double[] fork = new double[3];
            if (!arch(p, o, space, from, f, square, bow, thick, fork)) continue;
            landed++;
            BlockPos start = o.offset((int) Math.floor(from[0] + 0.5), leaves, (int) Math.floor(from[2] + 0.5));
            for (int k = 1; k <= ridge && space.free(start.above(k)); k++) lay(p, space, start.above(k), Direction.Axis.Y);
            if (!split || len < 5) continue;
            int x = (int) Math.floor(f.getX() + further * dx / len - apart * dz / len + 0.5), z = (int) Math.floor(f.getZ() + further * dz / len + apart * dx / len + 0.5);
            BlockPos g = new BlockPos(x, o.getY() + (int) fork[1], z);
            while (g.getY() > f.getY() - SINK && !space.ground(g)) g = g.below();
            if (space.ground(g)) arch(p, o, space, fork, g, square, 0, 0, null);
        }
        return landed;
    }

    /**
     * One arching root from {@code from} (counted from the foot of the tree) to the block under the top of the ground at
     * {@code foot}: a quarter of a round curve, the squarer the higher {@code square}, bowed {@code bow} blocks to one side, the first
     * {@code thick} share of it two blocks deep. {@code fork}, when given, is set to a place half way. Whether it got there.
     */
    private static boolean arch(TreePlan p, BlockPos o, Space space, double[] from, BlockPos foot, double square, double bow, double thick,
                                @Nullable double[] fork) {
        double dx = foot.getX() - o.getX() - from[0], dz = foot.getZ() - o.getZ() - from[2], len = Math.max(0.5, Math.hypot(dx, dz));
        double fall = from[1] - (foot.getY() - 1 - o.getY());
        int steps = 6 * (int) Math.ceil(len + fall);
        BlockPos last = null;
        for (int i = 0; i <= steps; i++) {
            double a = Math.PI / 2 * i / steps, s = Math.pow(Math.sin(a), 2 / square), down = 1 - Math.pow(Math.cos(a), 2 / square);
            double aside = bow * Math.sin(Math.PI * s), x = from[0] + s * dx - aside * dz / len, z = from[2] + s * dz + aside * dx / len, y = from[1] - fall * down;
            BlockPos q = o.offset((int) Math.floor(x + 0.5), (int) Math.floor(y + 0.5), (int) Math.floor(z + 0.5));
            for (BlockPos m : last == null ? List.of(q) : line(last, q)) {
                Direction.Axis axis = last != null ? axisOf(last, m) : Math.abs(dx) >= Math.abs(dz) ? Direction.Axis.X : Direction.Axis.Z;
                if (!lay(p, space, m, axis)) return false;
                if (s > 0.5 && p.arches.contains(m)) p.ends.add(m.immutable());
                if (s < thick && axis != Direction.Axis.Y) lay(p, space, m.below(), axis);
                last = m;
            }
            if (fork != null && s < 0.55) {
                fork[0] = x;
                fork[1] = y;
                fork[2] = z;
            }
        }
        return true;
    }

    /** One block of an arching root, through whatever gives way and into the ground. */
    private static boolean lay(TreePlan p, Space space, BlockPos q, Direction.Axis axis) {
        if (p.logs.containsKey(q)) return true;
        boolean ground = space.ground(q);
        if (!ground && !space.gives(q)) return false;
        addLog(p, q, axis, false);
        (ground ? p.roots : p.arches).add(q.immutable());
        return true;
    }

    /** Knees round the tree (0.43.3), each on its own ground and a block or two clear of the water, none touching the wood. */
    private static void knees(TreePlan p, int width, RandomSource r, BlockPos o, Space space, int count) {
        double mid = (width & 1) == 0 ? 0.5 : 0;
        for (int k = 0; k < count; k++) {
            double th = r.nextDouble() * Math.PI * 2, d = width / 2.0 + 2.5 + 4 * r.nextDouble();
            int over = r.nextInt(3) == 0 ? 2 : 1;
            BlockPos at = o.offset((int) Math.floor(mid + d * Math.cos(th) + 0.5), 2, (int) Math.floor(mid + d * Math.sin(th) + 0.5));
            for (int i = 0; i < SINK + 3 && space.free(at.below()); i++) at = at.below();
            if (!space.free(at) || !space.ground(at.below())) continue;
            int up = 0;
            while (up < 4 && space.water(at.above(up))) up++;
            if (up == 4) continue;
            up += over;
            boolean clear = !p.logs.containsKey(at.above(up)) && !p.logs.containsKey(at.below());
            for (int y = 0; y < up && clear; y++) {
                BlockPos q = at.above(y);
                clear = space.free(q);
                for (Direction side : Direction.Plane.HORIZONTAL) clear &= !p.logs.containsKey(q.relative(side)) && !p.knees.contains(q.relative(side));
            }
            for (int y = 0; y < up && clear; y++) p.knees.add(at.above(y).immutable());
        }
    }

    private static double[] joint(BlockPos at, BlockPos o) { return new double[]{at.getX() - o.getX(), at.getY() - o.getY(), at.getZ() - o.getZ(), 1}; }

    /**
     * A limb from {@code from} out along {@code th}, turning {@code sweep} radians a block and winding as {@code wind} does.
     * Return the joints it reached at the steps in {@code forks}: a limb cut short by another tree may never reach them.
     */
    private static List<BlockPos> branch(TreePlan p, Limb limb, double[] from, double th, int len, double rise, double droop, double sweep, Wind wind,
                                         int[] forks, Space space, BlockPos o) {
        double reach0 = from[3] / 2.0 + 0.5;
        BlockPos prev = o.offset((int) Math.floor(from[0] + 0.5), (int) Math.floor(from[1] + 0.5), (int) Math.floor(from[2] + 0.5));
        BlockPos tip = null;
        List<BlockPos> joints = new ArrayList<>();
        for (int s = 1; s <= len; s++) {
            double d = reach0 + s - 1, way = th + sweep * (s - 1), aside = wind.sin(s - 1, 3);
            double x = from[0] + d * Math.cos(way) - aside * Math.sin(way), z = from[2] + d * Math.sin(way) + aside * Math.cos(way);
            double y = from[1] + rise * s - droop * s * s / (double) len + 0.75 * wind.cos(s - 1, 3);
            BlockPos q = o.offset((int) Math.floor(x + 0.5), (int) Math.floor(y + 0.5), (int) Math.floor(z + 0.5));
            if (Math.abs(q.getX() - o.getX()) > REACH - 1 || Math.abs(q.getZ() - o.getZ()) > REACH - 1 || q.getY() <= o.getY()) break;
            // Use a log already in the trunk for a rising branch's first step.
            if (q.getY() > prev.getY() && p.trunk.contains(prev.above())) prev = prev.above();
            boolean stop = false;
            BlockPos last = prev;
            for (BlockPos m : line(prev, q)) {
                Direction.Axis axis = axisOf(last, m);
                last = m;
                if (p.trunk.contains(m)) continue;
                if (!limb.logs.containsKey(m) && !p.logs.containsKey(m) && !space.free(m)) {
                    stop = true;
                    break;
                }
                limb.logs.putIfAbsent(m.immutable(), axis);
                tip = m.immutable();
            }
            if (stop) break;
            prev = q;
            if (joints.size() < forks.length && s == forks[joints.size()]) joints.add(q);
        }
        if (tip != null) limb.tips.add(tip);
        return joints;
    }

    /** Steps from a to b, leaving out a. Rise after reaching across, so every log shares a face with its neighbour. */
    private static List<BlockPos> line(BlockPos a, BlockPos b) {
        List<BlockPos> out = new ArrayList<>(a.distManhattan(b));
        while (!a.equals(b)) {
            if (a.getX() != b.getX()) out.add(a = a.offset(Integer.signum(b.getX() - a.getX()), 0, 0));
            if (a.getZ() != b.getZ()) out.add(a = a.offset(0, 0, Integer.signum(b.getZ() - a.getZ())));
            if (a.getY() != b.getY()) out.add(a = a.offset(0, Integer.signum(b.getY() - a.getY()), 0));
        }
        return out;
    }

    /** The axis a log between two blocks lies along: the way they differ most. */
    static Direction.Axis axisOf(BlockPos a, BlockPos b) {
        int dx = Math.abs(b.getX() - a.getX()), dy = Math.abs(b.getY() - a.getY()), dz = Math.abs(b.getZ() - a.getZ());
        if (dy >= dx && dy >= dz) return Direction.Axis.Y;
        return dx >= dz ? Direction.Axis.X : Direction.Axis.Z;
    }

    /**
     * A trunk's cross-section: one block, 2x2, a plus (squared off at the foot when {@code foot}), or a square four or
     * five wide with its corners off (0.42.0).
     */
    static int[][] footprint(int w, boolean foot) {
        if (w >= 4) {
            int lo = w == 4 ? -1 : -2, hi = 2;
            List<int[]> cells = new ArrayList<>();
            for (int x = lo; x <= hi; x++) {
                for (int z = lo; z <= hi; z++) {
                    if ((x == lo || x == hi) && (z == lo || z == hi)) continue;
                    cells.add(new int[]{x, z});
                }
            }
            return cells.toArray(int[][]::new);
        }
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

    /** Count up from the skirt, giving every tier its full spread even when the rows do not divide evenly. */
    private static double coneRadius(int k, int depth, int radius, int tiers) {
        int rows = depth + 1;
        double width = radius * Math.pow((k + 1.0) / rows, 0.75);
        tiers = Math.min(tiers, rows / 2);
        if (tiers == 0) return width;
        int aboveSkirt = depth - k;
        int tier = aboveSkirt * tiers / rows;
        int start = (tier * rows + tiers - 1) / tiers;
        double fraction = (double) (aboveSkirt - start) * tiers / rows;
        return Math.max(k == 0 ? 0 : 0.8, width * (1 - 0.8 * fraction));
    }

    /** A tuft grows out along its branch. Vary its whole outline before taking out single leaves at the rim. */
    private static void cluster(Set<BlockPos> out, RandomSource r, BlockPos o, double cx, double cy, double cz,
                                double radius, double height, float gaps, double angle, double slope) {
        double stretch = radius > 1 ? 0.06 + 0.16 * r.nextDouble() : 0;
        double length = radius * (1 + stretch) + 0.5, width = radius * (1 - stretch) + 0.5;
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double tilt = radius > 1 ? slope * 0.75 + (r.nextDouble() - 0.5) * 0.3 : 0;
        for (int x = (int) Math.ceil(cx - length); x <= cx + length; x++) {
            for (int z = (int) Math.ceil(cz - length); z <= cz + length; z++) {
                double along = (x - cx) * cos + (z - cz) * sin, across = (z - cz) * cos - (x - cx) * sin;
                double d = along * along / (length * length) + across * across / (width * width);
                if (d > 1) continue;
                double mid = cy + tilt * along;
                double half = (height + 0.5) * Math.sqrt(1 - d);
                for (int y = (int) Math.ceil(mid - half); y <= mid + half; y++) {
                    double dy = (y - mid) / (height + 0.5);
                    if (d + dy * dy > 0.55 && r.nextFloat() < gaps * (dy < 0 ? 1.4F : 1F)) continue;
                    out.add(o.offset(x, y, z));
                }
            }
        }
    }

    /** Broad across the limb, cupped underneath. The scalloped rim hangs lower than the wood carrying it. */
    private static void cascade(Set<BlockPos> out, RandomSource r, BlockPos tip, int radius, int height, float gaps, double angle) {
        double cos = Math.cos(angle), sin = Math.sin(angle);
        double phase = r.nextDouble() * 2 * Math.PI;
        int extent = radius + 2;
        for (int x = -extent; x <= extent; x++) {
            for (int z = -extent; z <= extent; z++) {
                double along = (x * cos + z * sin) / (radius + 0.2);
                double across = (z * cos - x * sin) / (radius + 0.9);
                double lobe = Math.cos(3 * Math.atan2(across, along) + phase);
                double d = (along * along + across * across) / (1 + 0.23 * lobe);
                if (d > 1 || (d > 0.76 && r.nextFloat() < gaps)) continue;
                int top = (int) Math.round(height * Math.sqrt(1 - d) + 0.25 * lobe);
                int bottom = (int) Math.round(1 - 2 * d - 0.35 * lobe);
                for (int y = bottom; y <= top; y++) out.add(tip.offset(x, y, z));
            }
        }
    }

    private static final int[][] COMPASS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    /**
     * A palm's frond: a single file of leaves out from a block one way of the compass, level for its first stretch
     * ({@code lift} blocks above where it began) and then a block down for each block out, {@code droop} in all, with a
     * last leaf hanging from its tip. Each leaf touches the one before face to face, so none is cut off from the wood.
     */
    private static void frond(Set<BlockPos> out, RandomSource r, BlockPos from, int dx, int dz, int length, int droop, int lift) {
        int spread = length >= 3 ? 2 : 1;
        int level = Math.max(spread, length - droop + r.nextInt(2));
        BlockPos prev = from;
        for (int s = 1; s <= length; s++) {
            BlockPos q = from.offset(s * dx, s <= level ? lift : lift - (s - level), s * dz);
            out.addAll(line(prev, q));
            prev = q;
        }
        out.add(prev.below());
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
