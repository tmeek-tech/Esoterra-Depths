package com.explorationremix.world.surface.tree;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The tree builder's plans ({@link TreePlan}, biome overhaul 0.39.8) for every kind tools/surface.py writes, read from
 * the generated configured features: each fits flat open ground, stays under its log limit (Falling Trees fells a tree
 * whole only up to it), within reach of its foot, all its logs joined to the trunk, every leaf within six steps of a log
 * so none decay, and the same tree for the same seed. A tree with no ground under it, or no room for its trunk, is not
 * planned at all.
 */
class TreePlanTest {
    private static final Path TREES = Path.of("src/main/resources/data/esoterra_depths/worldgen/configured_feature/tree");
    private static final BlockPos FOOT = new BlockPos(8, 64, 8);
    /** Flat ground: everything at y 63 and under is ground, everything above is air. */
    private static final TreePlan.Space OPEN = new TreePlan.Space() {
        @Override public boolean free(BlockPos p) { return p.getY() >= 64 && p.getY() < 320; }
        @Override public boolean ground(BlockPos p) { return p.getY() <= 63; }
    };

    static Map<String, TreeForm> kinds() throws IOException {
        Map<String, TreeForm> out = new TreeMap<>();
        try (Stream<Path> s = Files.list(TREES)) {
            for (Path p : (Iterable<Path>) s::iterator) {
                JsonObject cf = JsonParser.parseString(Files.readString(p)).getAsJsonObject();
                assertEquals("esoterra_depths:tree", cf.get("type").getAsString(), p.toString());
                out.put(p.getFileName().toString().replace(".json", ""), form(cf.getAsJsonObject("config")));
            }
        }
        assertFalse(out.isEmpty(), "no tree kinds in " + TREES.toAbsolutePath());
        return out;
    }

    private static TreeForm.Draw ints(JsonElement e) {
        if (e.isJsonPrimitive()) return TreeForm.fixed(e.getAsInt());
        JsonObject v = e.getAsJsonObject().getAsJsonObject("value");
        assertEquals("minecraft:uniform", e.getAsJsonObject().get("type").getAsString());
        return TreeForm.between(v.get("min_inclusive").getAsInt(), v.get("max_inclusive").getAsInt());
    }

    private static TreeForm.DrawF floats(JsonElement e) {
        if (e == null) return TreeForm.fixed(0F);
        if (e.isJsonPrimitive()) return TreeForm.fixed(e.getAsFloat());
        JsonObject v = e.getAsJsonObject().getAsJsonObject("value");
        float lo = v.get("min_inclusive").getAsFloat(), hi = v.get("max_exclusive").getAsFloat();
        return r -> lo + r.nextFloat() * (hi - lo);
    }

    private static float num(JsonObject o, String k, float def) { return o.has(k) ? o.get(k).getAsFloat() : def; }

    /** The form as TreeConfig's codec reads it, its defaults included. */
    private static TreeForm form(JsonObject c) {
        JsonObject f = c.getAsJsonObject("fork"), b = c.getAsJsonObject("branches"), cr = c.getAsJsonObject("crown"), ro = c.getAsJsonObject("roots");
        return new TreeForm(ints(c.get("height")), (int) num(c, "width", 1), floats(c.get("lean")), num(c, "bend", 0), num(c, "twist", 0),
                f == null ? null : new TreeForm.Fork(f.get("chance").getAsFloat(), floats(f.get("at")), ints(f.get("leaders")), num(f, "spread", 0.3F)),
                b == null ? null : new TreeForm.Branches(ints(b.get("count")), b.get("from").getAsFloat(), ints(b.get("length")), num(b, "rise", 0.5F),
                        num(b, "droop", 0), !b.has("twigs") || b.get("twigs").getAsBoolean(), num(b, "twist", 0)),
                new TreeForm.Crown(TreeForm.Shape.valueOf(cr.get("shape").getAsString().toUpperCase(Locale.ROOT)), ints(cr.get("radius")),
                        ints(cr.get("height")), num(cr, "gaps", 0.25F), (int) num(cr, "tip_radius", 0), (int) num(cr, "tiers", 0)),
                ro == null ? null : new TreeForm.Roots(ints(ro.get("count")), ints(ro.get("length")), !ro.has("flare") || ro.get("flare").getAsBoolean(),
                        ro.has("flutes") ? ints(ro.get("flutes")) : null, ro.has("knees") ? ints(ro.get("knees")) : null,
                        ro.has("buttress") ? ints(ro.get("buttress")) : null, ro.has("grip") && ro.get("grip").getAsBoolean()),
                (int) num(c, "max_logs", 256));
    }

    @Test
    void pinesOnOneRidgeLeanTogetherWithTheWind() throws IOException {
        TreeForm pine = kinds().get("ridge_pine");
        for (int i = 0; i < 16; i++) {
            double angle = i * Math.PI / 8;
            TreePlan.Space ridge = new TreePlan.Space() {
                public boolean free(BlockPos p) { return OPEN.free(p); }
                public boolean ground(BlockPos p) { return OPEN.ground(p); }
                public double wind() { return angle; }
            };
            for (int seed = 0; seed < 16; seed++) {
                TreePlan p = TreePlan.build(pine, RandomSource.create(seed), FOOT, ridge);
                assertTrue(p.ok());
                double downwind = p.leaves.keySet().stream().mapToDouble(q ->
                        (q.getX() - FOOT.getX()) * Math.cos(angle) + (q.getZ() - FOOT.getZ()) * Math.sin(angle)).average().orElseThrow();
                assertTrue(downwind > 1.5, "crown turned upwind at " + angle + ", seed " + seed);
            }
        }
    }

    @Test
    void everyKindGrowsWholeOnOpenGround() throws IOException {
        for (Map.Entry<String, TreeForm> k : kinds().entrySet()) {
            TreeForm form = k.getValue();
            long logs = 0, leaves = 0, leftOff = 0;
            int tallest = 0;
            for (long seed = 1; seed <= 150; seed++) {
                TreePlan p = TreePlan.build(form, RandomSource.create(seed), FOOT, OPEN);
                String what = k.getKey() + " seed " + seed;
                assertTrue(p.ok(), what + ": " + p.failure);
                assertTrue(p.logs.size() <= form.maxLogs(), what + ": " + p.logs.size() + " logs");
                assertEquals(form.crown().shape() == TreeForm.Shape.BARE, p.leaves.isEmpty(), what + ": leaves");
                for (BlockPos q : p.logs.keySet()) inReach(q, what);
                for (BlockPos q : p.leaves.keySet()) {
                    inReach(q, what);
                    assertTrue(q.getY() >= FOOT.getY(), what + ": a leaf under the ground at " + q);
                    assertFalse(p.logs.containsKey(q), what + ": a leaf in a log at " + q);
                }
                joined(p, what);
                leavesHold(p, what);
                logs += p.logs.size();
                leaves += p.leaves.size();
                leftOff += p.branchesLeftOff;
                for (BlockPos q : p.leaves.keySet()) tallest = Math.max(tallest, q.getY() - FOOT.getY() + 1);
            }
            System.out.printf(Locale.ROOT, "%-14s %5.0f logs, %5.0f leaves, up to %d tall, %d branches left off for the log limit%n",
                    k.getKey(), logs / 150.0, leaves / 150.0, tallest, leftOff);
        }
    }

    /**
     * The trees raised over the swamps' pools (0.45.9): the trunk begins some blocks over the water, held up by arching roots alone that
     * reach the ground all round the pool, and the way down into the water stays clear. With too few roots to stand on there is no tree.
     */
    @Test
    void aTreeRaisedOverAPoolStandsOnItsArchingRoots() throws IOException {
        Map<String, TreeForm> kinds = kinds();
        kinds.keySet().removeIf(k -> !k.startsWith("pool_"));
        assertEquals(5, kinds.size(), "kinds made for the pools: " + kinds.keySet());
        double mid = 0.5;
        for (Map.Entry<String, TreeForm> k : kinds.entrySet()) {
            int arches = 0, held = 0, trees = 60;
            for (long seed = 1; seed <= trees; seed++) {
                RandomSource r = RandomSource.create(seed * 31 + 7);
                double round = 4 + 3 * r.nextDouble();
                TreePlan.Space pool = new TreePlan.Space() {
                    private boolean in(BlockPos p) { return Math.hypot(p.getX() - FOOT.getX() - mid, p.getZ() - FOOT.getZ() - mid) < round; }
                    @Override public boolean ground(BlockPos p) { return p.getY() <= 63 && !in(p); }
                    @Override public boolean free(BlockPos p) { return p.getY() < 320 && !ground(p); }
                    @Override public boolean water(BlockPos p) { return p.getY() <= 62 && in(p); }
                };
                List<BlockPos> feet = new ArrayList<>();
                int n = 5 + r.nextInt(3);
                for (int i = 0; i < n; i++) {
                    double a = 2 * Math.PI * (i + 0.4 * r.nextDouble()) / n, d = round + 1.6 + 1.8 * r.nextDouble();
                    feet.add(BlockPos.containing(FOOT.getX() + mid + d * Math.cos(a), 63, FOOT.getZ() + mid + d * Math.sin(a)));
                }
                BlockPos foot = FOOT.above(3 + r.nextInt(3));
                TreePlan p = TreePlan.raised(k.getValue(), RandomSource.create(seed), foot, pool, feet);
                String what = k.getKey() + " seed " + seed;
                assertTrue(p.ok(), what + ": " + p.failure);
                assertTrue(p.logs.size() <= k.getValue().maxLogs(), what + ": " + p.logs.size() + " logs");
                for (BlockPos q : p.logs.keySet()) inReach(q, what);
                for (BlockPos q : p.leaves.keySet()) inReach(q, what);
                joined(p, foot, what);
                leavesHold(p, what);
                for (BlockPos q : p.trunk) assertTrue(q.getY() >= foot.getY(), what + ": its trunk goes down into the pool at " + q);
                int down = 0;
                for (BlockPos f : feet) if (p.roots.stream().anyMatch(q -> Math.abs(q.getX() - f.getX()) <= 1 && Math.abs(q.getZ() - f.getZ()) <= 1)) down++;
                assertTrue(down >= 3, what + ": stands on " + down + " roots");
                for (BlockPos q : p.arches)
                    assertFalse(q.getY() <= 63 && Math.hypot(q.getX() - FOOT.getX() - mid, q.getZ() - FOOT.getZ() - mid) < round - 1.5, what + ": a root in the way at " + q);
                arches += feet.size();
                held += down;
                assertFalse(TreePlan.raised(k.getValue(), RandomSource.create(seed), foot, pool, feet.subList(0, 2)).ok(), what + ": stands on two roots");
            }
            System.out.printf(Locale.ROOT, "%-14s stands on %d of %d roots, %d trees%n", k.getKey(), held, arches, trees);
        }
    }

    private static void inReach(BlockPos q, String what) {
        assertTrue(Math.abs(q.getX() - FOOT.getX()) <= TreePlan.REACH && Math.abs(q.getZ() - FOOT.getZ()) <= TreePlan.REACH,
                what + ": out of reach at " + q);
    }

    /** Trunk and branches meet face to face. Only the roots may touch at a corner. */
    private static void joined(TreePlan p, String what) { joined(p, FOOT, what); }

    private static void joined(TreePlan p, BlockPos foot, String what) {
        Set<BlockPos> seen = new HashSet<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        q.add(foot);
        seen.add(foot);
        while (!q.isEmpty()) {
            BlockPos at = q.poll();
            for (Direction dir : Direction.values()) {
                BlockPos n = at.relative(dir);
                if (p.logs.containsKey(n) && !p.roots.contains(n) && seen.add(n)) q.add(n);
            }
        }
        assertEquals(p.logs.size() - p.roots.size(), seen.size(), what + ": a gap in the wood");
        if (p.roots.isEmpty()) return;
        q.addAll(seen);
        while (!q.isEmpty()) {
            BlockPos at = q.poll();
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                BlockPos n = at.offset(dx, dy, dz);
                if (p.roots.contains(n) && seen.add(n)) q.add(n);
            }
        }
        assertTrue(seen.containsAll(p.roots), what + ": a root on its own");
    }

    @Test
    void barkCoversTheTurnButStraightLogsKeepTheirNormalWood() {
        TreeForm tree = new TreeForm(TreeForm.fixed(12), 1, TreeForm.fixed(0.25F), 0, null, null,
                new TreeForm.Crown(TreeForm.Shape.ROUND, TreeForm.fixed(2), TreeForm.fixed(3), 0, 1, 0), null, 256);
        TreePlan plan = TreePlan.build(tree, RandomSource.create(1), FOOT, OPEN);
        assertTrue(plan.ok());
        assertFalse(plan.exposedEnd(FOOT, Direction.Axis.Y));
        int turns = 0;
        for (BlockPos pos : plan.trunk) {
            Direction.Axis axis = plan.logs.get(pos);
            if (axis == Direction.Axis.Y) continue;
            assertTrue(plan.exposedEnd(pos, axis), "sawn end on the bend at " + pos);
            turns++;
        }
        assertTrue(turns > 0);
    }

    @Test
    void aTrunkStoppedJustBelowItsForkCannotLeaveFloatingLeaders() {
        TreeForm tree = new TreeForm(TreeForm.fixed(20), 1, TreeForm.fixed(0F), 0,
                new TreeForm.Fork(1, TreeForm.fixed(0.75F), TreeForm.fixed(2), 0.3F), null,
                new TreeForm.Crown(TreeForm.Shape.ROUND, TreeForm.fixed(3), TreeForm.fixed(4), 0.25F, 2, 0), null, 256);
        TreePlan.Space roof = new TreePlan.Space() {
            @Override public boolean free(BlockPos p) { return OPEN.free(p) && p.getY() != FOOT.getY() + 13; }
            @Override public boolean ground(BlockPos p) { return OPEN.ground(p); }
        };
        assertTrue(TreePlan.build(tree, RandomSource.create(1), FOOT, OPEN).ok());
        TreePlan blocked = TreePlan.build(tree, RandomSource.create(1), FOOT, roof);
        assertFalse(blocked.ok());
        assertTrue(blocked.logs.keySet().stream().allMatch(p -> p.getY() < FOOT.getY() + 13));
    }

    @Test
    void aBranchCutShortCannotGrowATwigOnTheOtherSideOfAWall() {
        TreeForm tree = new TreeForm(TreeForm.fixed(10), 1, TreeForm.fixed(0F), 0, null,
                new TreeForm.Branches(TreeForm.fixed(8), 0.4F, TreeForm.fixed(9), 0.3F, 0, true),
                new TreeForm.Crown(TreeForm.Shape.ROUND, TreeForm.fixed(3), TreeForm.fixed(4), 0.25F, 2, 0), null, 256);
        TreePlan.Space wall = new TreePlan.Space() {
            @Override public boolean free(BlockPos p) { return OPEN.free(p) && radius(p) != 2; }
            @Override public boolean ground(BlockPos p) { return OPEN.ground(p); }
        };
        for (long seed = 1; seed <= 20; seed++) {
            TreePlan plan = TreePlan.build(tree, RandomSource.create(seed), FOOT, wall);
            assertTrue(plan.ok(), plan.failure);
            assertTrue(plan.logs.size() > plan.trunk.size());
            assertTrue(plan.logs.keySet().stream().allMatch(q -> radius(q) < 2));
            assertTrue(plan.leaves.keySet().stream().allMatch(q -> radius(q) < 2));
            joined(plan, "wall, seed " + seed);
        }
    }

    private static int radius(BlockPos p) {
        return Math.max(Math.abs(p.getX() - FOOT.getX()), Math.abs(p.getZ() - FOOT.getZ()));
    }

    @Test
    void bothWisteriasCarryFlowersAtDifferentHeightsAroundAnOpenTrunk() throws IOException {
        Map<String, TreeForm> trees = kinds();
        for (long seed = 1; seed <= 50; seed++) {
            TreePlan purple = TreePlan.build(trees.get("wisteria"), RandomSource.create(seed), FOOT, OPEN);
            TreePlan white = TreePlan.build(trees.get("white_wisteria"), RandomSource.create(seed), FOOT, OPEN);
            assertEquals(purple.logs, white.logs);
            assertEquals(purple.leaves, white.leaves);
            assertTrue(purple.trunk.stream().anyMatch(p -> radius(p) >= 2), "straight stem, seed " + seed);
            assertTrue(purple.leaves.keySet().stream().allMatch(p -> p.getY() >= FOOT.getY() + 2), "low leaves, seed " + seed);
            assertTrue(purple.leaves.keySet().stream().anyMatch(p -> radius(p) >= 4 && p.getY() <= FOOT.getY() + 5),
                    "missing low arm, seed " + seed);
            assertTrue(purple.leaves.keySet().stream().anyMatch(p -> p.getY() >= FOOT.getY() + 10), "missing high crown, seed " + seed);
        }
    }

    @Test
    void aFirsLowestTierAlwaysOpensToItsFullWidth() {
        for (int depth = 9; depth <= 12; depth++) {
            TreeForm fir = new TreeForm(TreeForm.fixed(14), 1, TreeForm.fixed(0F), 0, null, null,
                    new TreeForm.Crown(TreeForm.Shape.CONE, TreeForm.fixed(3), TreeForm.fixed(depth), 0, 1, 4), null, 256);
            TreePlan plan = TreePlan.build(fir, RandomSource.create(1), FOOT, OPEN);
            BlockPos base = FOOT.above(14 - depth);
            for (Direction d : Direction.Plane.HORIZONTAL) assertTrue(plan.leaves.containsKey(base.relative(d, 3)), "depth " + depth);
        }
    }

    /** How far a trunk strays from the straight line between its foot and its top, in blocks. */
    private static double stray(TreePlan p) {
        Map<Integer, double[]> at = new TreeMap<>();
        for (BlockPos q : p.trunk) {
            double[] c = at.computeIfAbsent(q.getY(), y -> new double[3]);
            c[0] += q.getX();
            c[1] += q.getZ();
            c[2]++;
        }
        int lo = FOOT.getY(), hi = at.keySet().stream().max(Integer::compare).orElseThrow();
        double[] a = at.get(lo), b = at.get(hi);
        double most = 0;
        for (Map.Entry<Integer, double[]> e : at.entrySet()) {
            double t = (e.getKey() - lo) / (double) Math.max(1, hi - lo);
            double[] c = e.getValue();
            most = Math.max(most, Math.hypot(c[0] / c[2] - (a[0] / a[2] * (1 - t) + b[0] / b[2] * t),
                    c[1] / c[2] - (a[1] / a[2] * (1 - t) + b[1] / b[2] * t)));
        }
        return most;
    }

    @Test
    void cypressesWindAsTheyClimbAndTheSameTreeWithoutTheTwistDoesNot() throws IOException {
        TreeForm cypress = kinds().get("cypress");
        TreeForm.Branches b = cypress.branches();
        assertTrue(cypress.twist() > 0 && b.twist() > 0);
        TreeForm straight = new TreeForm(cypress.height(), cypress.width(), cypress.lean(), 0, 0, null,
                new TreeForm.Branches(b.count(), b.from(), b.length(), b.rise(), b.droop(), b.twigs(), 0), cypress.crown(), cypress.roots(), 256);
        TreeForm winding = new TreeForm(cypress.height(), cypress.width(), cypress.lean(), 0, cypress.twist(), null, b, cypress.crown(),
                cypress.roots(), 256);
        double wound = 0, plain = 0;
        int joints = 0;
        for (long seed = 1; seed <= 100; seed++) {
            TreePlan w = TreePlan.build(winding, RandomSource.create(seed), FOOT, OPEN);
            wound += stray(w);
            plain += stray(TreePlan.build(straight, RandomSource.create(seed), FOOT, OPEN));
            // A limb that winds turns its logs from one way to another along its length.
            Set<Direction.Axis> ways = new HashSet<>();
            for (BlockPos q : w.logs.keySet()) if (!w.trunk.contains(q) && !w.roots.contains(q)) ways.add(w.logs.get(q));
            if (ways.size() >= 2) joints++;
        }
        assertTrue(plain / 100 < 0.8, "straight trunks stray " + plain / 100);
        assertTrue(wound / 100 > 1.5, "winding trunks stray only " + wound / 100);
        assertTrue(joints > 90, joints + " of 100 with winding limbs");
    }

    /** Knees stand on the ground, one or two blocks of wood each, clear of the tree, and are no part of what is felled. */
    @Test
    void kneesStandApartRoundTheOldCypress() throws IOException {
        TreeForm old = kinds().get("old_cypress");
        int knees = 0;
        for (long seed = 1; seed <= 100; seed++) {
            TreePlan p = TreePlan.build(old, RandomSource.create(seed), FOOT, OPEN);
            knees += p.knees.size();
            for (BlockPos k : p.knees) {
                assertFalse(p.logs.containsKey(k), "seed " + seed);
                assertTrue(OPEN.ground(k.below()) || p.knees.contains(k.below()), "a knee in the air at " + k + ", seed " + seed);
                assertTrue(k.getY() <= FOOT.getY() + 2, "a knee too tall at " + k + ", seed " + seed);
                for (Direction d : Direction.values()) assertFalse(p.logs.containsKey(k.relative(d)), "a knee against the tree at " + k + ", seed " + seed);
            }
        }
        assertTrue(knees > 200, knees + " blocks of knees on 100 trees");
    }

    /** A jungle giant's buttresses stand high against the trunk and come down to the ground, each a fin one block thick. */
    @Test
    void buttressesClimbTheKapoksTrunkAndRunOutToTheGround() throws IOException {
        TreeForm kapok = kinds().get("kapok");
        for (long seed = 1; seed <= 100; seed++) {
            TreePlan p = TreePlan.build(kapok, RandomSource.create(seed), FOOT, OPEN);
            int high = 0, out = 0;
            for (BlockPos q : p.roots) {
                assertTrue(q.getY() >= FOOT.getY() && (q.getY() == FOOT.getY() || p.logs.containsKey(q.below())), "a loose end at " + q + ", seed " + seed);
                high = Math.max(high, q.getY() - FOOT.getY() + 1);
                if (q.getY() == FOOT.getY()) out = Math.max(out, radius(q));
            }
            assertTrue(high >= 4, "low buttresses, " + high + " blocks, seed " + seed);
            assertTrue(out >= 3, "short buttresses, " + out + " blocks out, seed " + seed);
        }
    }

    /** As the game counts it, through leaves from any log: no leaf further than six, so none decays. */
    private static void leavesHold(TreePlan p, String what) {
        Map<BlockPos, Integer> d = new HashMap<>();
        ArrayDeque<BlockPos> q = new ArrayDeque<>();
        for (BlockPos l : p.logs.keySet()) {
            d.put(l, 0);
            q.add(l);
        }
        while (!q.isEmpty()) {
            BlockPos at = q.poll();
            int k = d.get(at);
            for (Direction dir : Direction.values()) {
                BlockPos n = at.relative(dir);
                if (p.leaves.containsKey(n) && !d.containsKey(n)) {
                    d.put(n, k + 1);
                    q.add(n);
                }
            }
        }
        for (Map.Entry<BlockPos, Integer> e : p.leaves.entrySet()) {
            Integer real = d.get(e.getKey());
            assertNotNull(real, what + ": a leaf cut off from the tree at " + e.getKey());
            assertTrue(real <= TreePlan.MAX_DISTANCE, what + ": a leaf " + real + " from a log at " + e.getKey());
            assertTrue(e.getValue() >= real && e.getValue() <= TreePlan.MAX_DISTANCE, what + ": distance " + e.getValue() + " set, " + real + " real");
        }
    }

    @Test
    void theSameSeedGrowsTheSameTree() throws IOException {
        for (Map.Entry<String, TreeForm> k : kinds().entrySet()) {
            for (long seed = 1; seed <= 20; seed++) {
                TreePlan a = TreePlan.build(k.getValue(), RandomSource.create(seed), FOOT, OPEN);
                TreePlan b = TreePlan.build(k.getValue(), RandomSource.create(seed), FOOT, OPEN);
                assertEquals(a.logs, b.logs, k.getKey());
                assertEquals(a.leaves, b.leaves, k.getKey());
            }
        }
    }

    /** Ground whose top lies at a height given for each column, everything over it open. */
    private static TreePlan.Space hill(java.util.function.IntBinaryOperator top) { return hill(top, false); }

    /** A hillside, with or without a slab on the low side of each of its steps, as Terrain Slabs lays them. */
    private static TreePlan.Space hill(java.util.function.IntBinaryOperator top, boolean slabs) {
        return new TreePlan.Space() {
            boolean slab(BlockPos p) {
                int here = top.applyAsInt(p.getX(), p.getZ());
                if (!slabs || p.getY() != here + 1) return false;
                return top.applyAsInt(p.getX() + 1, p.getZ()) > here || top.applyAsInt(p.getX() - 1, p.getZ()) > here
                        || top.applyAsInt(p.getX(), p.getZ() + 1) > here || top.applyAsInt(p.getX(), p.getZ() - 1) > here;
            }

            @Override public boolean free(BlockPos p) { return p.getY() > top.applyAsInt(p.getX(), p.getZ()) && p.getY() < 320 && !slab(p); }
            @Override public boolean ground(BlockPos p) { return p.getY() <= top.applyAsInt(p.getX(), p.getZ()); }
            @Override public boolean gives(BlockPos p) { return free(p) || slab(p); }
        };
    }

    @Test
    void palmFrondsArchAroundAnUprightCentre() throws IOException {
        var forms = kinds();
        for (String kind : new String[]{"date_palm", "tall_date_palm"}) {
            for (int seed = 0; seed < 48; seed++) {
                TreePlan p = TreePlan.build(forms.get(kind), RandomSource.create(seed), FOOT, OPEN);
                assertTrue(p.ok(), p.failure);
                int y = p.trunk.stream().mapToInt(BlockPos::getY).max().orElseThrow();
                BlockPos head = p.trunk.stream().filter(q -> q.getY() == y && p.leaves.containsKey(q.above(2))).findFirst().orElseThrow();
                assertTrue(p.leaves.containsKey(head.above()));
                for (Direction dir : Direction.Plane.HORIZONTAL) {
                    BlockPos mid = head.relative(dir, 2);
                    assertTrue(p.leaves.containsKey(mid) || p.leaves.containsKey(mid.above()));
                }
                assertTrue(p.leaves.keySet().stream().anyMatch(q -> q.getY() < y && q.distManhattan(head) >= 4));
            }
        }
    }

    @Test
    void baobabsKeepBroadFeetAndDrawInAtTheShoulders() throws IOException {
        var forms = kinds();
        for (String kind : new String[]{"baobab", "giant_baobab"}) {
            TreeForm form = forms.get(kind);
            for (int seed = 0; seed < 32; seed++) {
                TreePlan p = TreePlan.build(form, RandomSource.create(seed), FOOT, OPEN);
                assertTrue(p.ok(), p.failure);
                int top = p.trunk.stream().mapToInt(BlockPos::getY).max().orElseThrow();
                assertEquals(TreePlan.footprint(form.width(), true).length,
                        p.trunk.stream().filter(q -> q.getY() == FOOT.getY()).count());
                assertEquals(form.width() == 4 ? 4 : 9, p.trunk.stream().filter(q -> q.getY() == top).count());
            }
        }
    }

    @Test
    void aBaobabStandsOnAHillsideButNotOverACliff() throws IOException {
        // 0.42.0: its broad trunk asked for sixteen level columns, and on the savanna's real hills almost none grew
        for (String kind : new String[]{"baobab", "giant_baobab"}) {
            TreeForm form = kinds().get(kind);
            assertTrue(form.width() >= 4, kind);
            // a slope of one block in two, and one of a block in each block: the foot's own column is level with the tree
            // with and without Terrain Slabs' slab on every step: a slab is no ground, and stopped all but a quarter
            for (int steep = 1; steep <= 4; steep++) {
                int run = steep <= 2 ? 3 - steep : 5 - steep;
                boolean slabs = steep > 2;
                java.util.function.IntBinaryOperator top = (x, z) -> 63 + Math.floorDiv(x - FOOT.getX(), run);
                TreePlan.Space slope = hill(top, slabs);
                int grown = 0;
                for (long seed = 1; seed <= 40; seed++) {
                    TreePlan p = TreePlan.build(form, RandomSource.create(seed), FOOT, slope);
                    String what = kind + " seed " + seed + " on a slope of 1 in " + run + (slabs ? " with slabs" : "");
                    // the giant's trunk and the wood under it can pass its log limit on the steeper slope: then none grows
                    if (!p.ok()) { assertTrue(kind.equals("giant_baobab"), what + ": " + p.failure); continue; }
                    grown++;
                    Map<Long, Integer> lowest = new HashMap<>();
                    for (BlockPos q : p.trunk) {
                        assertTrue(slope.gives(q), what + ": wood inside the hill at " + q);
                        lowest.merge(BlockPos.asLong(q.getX(), 0, q.getZ()), q.getY(), Math::min);
                    }
                    for (BlockPos g : p.footprint) {
                        assertEquals(top.applyAsInt(g.getX(), g.getZ()), g.getY(), what + ": the foot's ground at " + g);
                        Integer low = lowest.get(BlockPos.asLong(g.getX(), 0, g.getZ()));
                        assertNotNull(low, what + ": no trunk over " + g);
                        assertEquals(g.getY() + 1, low, what + ": the trunk hangs over the ground at " + g);
                    }
                    joined(p, what);
                    leavesHold(p, what);
                    assertTrue(p.logs.size() <= form.maxLogs(), what + ": " + p.logs.size() + " logs");
                }
                assertTrue(grown >= (kind.equals("baobab") ? 40 : 1), kind + ": " + grown + " of 40 grew on a slope of 1 in " + run + (slabs ? " with slabs" : ""));
            }
            TreePlan.Space cliff = hill((x, z) -> x > FOOT.getX() ? 69 : 63), drop = hill((x, z) -> x < FOOT.getX() ? 58 : 63);
            assertFalse(TreePlan.build(form, RandomSource.create(3), FOOT, cliff).ok(), kind + " grew into a cliff");
            assertFalse(TreePlan.build(form, RandomSource.create(3), FOOT, drop).ok(), kind + " grew over a drop");
        }
    }

    @Test
    void noTreeWithoutGroundOrRoomForItsTrunk() throws IOException {
        TreePlan.Space air = new TreePlan.Space() {
            @Override public boolean free(BlockPos p) { return true; }
            @Override public boolean ground(BlockPos p) { return false; }
        };
        TreePlan.Space roofed = new TreePlan.Space() {
            @Override public boolean free(BlockPos p) { return p.getY() >= 64 && !(p.getY() == 66 && p.getX() >= 7 && p.getX() <= 10 && p.getZ() >= 7 && p.getZ() <= 10); }
            @Override public boolean ground(BlockPos p) { return p.getY() <= 63; }
        };
        for (Map.Entry<String, TreeForm> k : kinds().entrySet()) {
            assertFalse(TreePlan.build(k.getValue(), RandomSource.create(5), FOOT, air).ok(), k.getKey() + " grew on nothing");
            assertFalse(TreePlan.build(k.getValue(), RandomSource.create(5), FOOT, roofed).ok(), k.getKey() + " grew through a roof");
        }
    }
}
