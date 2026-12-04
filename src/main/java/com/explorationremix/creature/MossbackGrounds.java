package com.explorationremix.creature;

import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.Plans;
import com.explorationremix.world.terrain.Terrain;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The Mossbacks' hunting grounds (0.38.4, Taran: "scatter some more mossbacks throughout the upper caves? Have them
 * return to their home den when they catch something and give them each a hunting ground so they stay spread out", and
 * then "make them more concentrated lower down and have almost none in the rootvaults"). Each roamer of a den's family
 * has a ground of its own out in the Upper Caves: it lives and hunts there, and only goes home to bring the den what it
 * catches.
 *
 * <p>The grounds lie one to a cell of a grid {@link #SPACING} blocks across, each at a point jittered inside its cell
 * (up to {@link #JITTER} of the cell either way), so they keep spread out without lining up. A ground belongs to the
 * den gate whose upper landing (where its den lies) is nearest, so a family's grounds are the caves round its own den
 * and the way home never crosses another family's: none lies within {@link #DEN_CLEAR} of a den (the guard's patch) nor
 * further than {@link #DEN_REACH} from its own. Each ground is a patch {@link #RADIUS} blocks round its middle, so
 * neighbouring grounds about touch (Taran's card: "about 100 across, edges touch"); one walk in five may take its
 * Mossback up to {@link #STRAY_OUT} past its edge (Taran's card: "strays out now and then").
 *
 * <p>How deep a ground lies is drawn for it too, as a share of the Upper Caves' height over the den's floor: from
 * {@link #FLOOR_UP} over the old floor up to {@link #UNDER_GROUND} under the ground, so none reaches up into the root
 * warrens (the Root Vaults, 5 to 45 blocks under the ground). The share is a uniform draw raised to
 * {@link #DEPTH_POWER}, so most grounds lie low: about 58 in 100 in the bottom third, at the rifts' depth, and fewer
 * the higher up. Where exactly a ground's Mossback lives is found in the rock when its chunk is made
 * ({@code MossbackGroundsFeature}).
 *
 * <p>A pure function of the seed and the den gates' plan: the same grounds on every call, on any thread.
 */
public final class MossbackGrounds {
    /** One ground to a cell of this many blocks across (card "how many": half again as many Mossbacks as 0.38.2's). */
    public static final double SPACING = 104;
    /** How far a ground's middle may lie off its cell's middle, as a share of the cell, either way. */
    public static final double JITTER = 0.25;
    /** A ground's reach round its middle, across (Taran's card "how big": about 100 across, its edges touching). */
    public static final double RADIUS = 52;
    /** The share of its walks that may end out past its ground's edge, by up to {@link #STRAY_OUT} (Taran's card: one in five). */
    public static final float STRAY_CHANCE = 0.2F;
    public static final double STRAY_OUT = 30;
    /** No ground's middle this near its den: at most its edge reaches the den, whose patch is the guard's. */
    public static final double DEN_CLEAR = 52;
    /** No ground's middle further than this from its den: past it, the way home is too long to follow. */
    public static final double DEN_REACH = 230;
    /** The most grounds one den has (a den in a wide cell of the den gates keeps its nearest). */
    public static final int MAX_PER_DEN = 12;
    /** The lowest a ground lies: this far over the den's floor (the old floor). */
    public static final int FLOOR_UP = 4;
    /** The highest a ground lies: this far under the ground over it, under the root warrens (the Root Vaults). */
    public static final int UNDER_GROUND = 48;
    /** A ground's height in the Upper Caves is this share of their height... */
    public static final double DEPTH_SHARE = 1.0;
    /** ...drawn as a uniform number raised to this power: 2 puts about 58 in 100 grounds in the bottom third. */
    public static final double DEPTH_POWER = 2.0;
    /** Its lowest and highest never closer than this together, where the ground over it lies low. */
    static final int MIN_SPAN = 12;
    /** How far up or down from its ground's height a Mossback chooses where to walk and wait there. */
    public static final int BAND = 14;
    /**
     * The fewest places a Mossback can be (its 2 x 1 x 2 box, as it climbs and falls: CaveRoute) that the cave its roamer
     * lives in must have within its reach, unless the cave goes on further: fewer, and it is a sealed pocket (0.38.4).
     */
    public static final int ROOMY = 600;

    private static final long SALT = 0x4D6F7373L, SALT_DEPTH = 0x4465707468L;

    /** One hunting ground: its id, its den gate (and that gate's key), its middle across and its height's share. */
    public record Ground(long id, Plans.Gate gate, long gateKey, int x, int z, double depth) {
        /** Its height over the old floor's {@code packFloor}, under ground at {@code groundY} over its middle. */
        public int height(int packFloor, int groundY) {
            int lo = packFloor + FLOOR_UP;
            int hi = Math.max(lo + MIN_SPAN, groundY - UNDER_GROUND);
            return lo + (int) Math.round((hi - lo) * depth);
        }

        /** Whether (x, z) lies inside it, across. */
        public boolean holds(double px, double pz) {
            double dx = px - x, dz = pz - z;
            return dx * dx + dz * dz <= RADIUS * RADIUS;
        }

        public double distance(double px, double pz) { return Math.hypot(px - x, pz - z); }
    }

    private final Plans plans;
    private final long seed;
    private final int packFloor;
    private final Map<Long, List<Ground>> byGate = new ConcurrentHashMap<>();

    public MossbackGrounds(Plans plans, long seed, int packFloor) {
        this.plans = plans;
        this.seed = seed;
        this.packFloor = packFloor;
    }

    @Nullable private static volatile MossbackGrounds current;

    /** The grounds of {@code t}'s world, kept while that terrain is the world's. */
    public static MossbackGrounds of(Terrain t) {
        MossbackGrounds g = current;
        if (g == null || g.plans != t.plans) current = g = new MossbackGrounds(t.plans, t.seed, t.shape.packFloor);
        return g;
    }

    /** The height ground {@code g}'s Mossback lives at, under the ground {@code above} reports over its middle. */
    public int height(Ground g, Overhead above) {
        return g.height(packFloor, above.at(g.x, g.z).y());
    }

    /** The grid cell a coordinate lies in. */
    public static int cell(double v) { return (int) Math.floor(v / SPACING); }

    /** A ground's id from its cell: never 0, which stands for no ground. */
    public static long id(int i, int j) {
        return (1L << 52) | ((long) (i & 0x3FFFFFF) << 26) | (j & 0x3FFFFFF);
    }

    /** The cell of a ground's id. */
    public static int idI(long id) { return ((int) (id >>> 26) << 6) >> 6; }
    public static int idJ(long id) { return ((int) id << 6) >> 6; }

    /** The ground of cell (i, j), or null where it lies too near its den or too far from any. */
    @Nullable
    public Ground at(int i, int j) {
        long h = Hashing.mix(seed, SALT, i, j);
        double x = (i + 0.5 + (Hashing.unit(Hashing.mix(h, 1, 0, 0)) * 2 - 1) * JITTER) * SPACING;
        double z = (j + 0.5 + (Hashing.unit(Hashing.mix(h, 2, 0, 0)) * 2 - 1) * JITTER) * SPACING;
        Plans.Gate g = plans.nearestDenGate(x, z);
        if (g == null) return null;
        double d = Math.hypot(x - g.ux, z - g.uz);
        if (d < DEN_CLEAR || d > DEN_REACH) return null;
        double u = Hashing.unit(Hashing.mix(seed, SALT_DEPTH, i, j));
        double depth = DEPTH_SHARE * Math.pow(u, DEPTH_POWER);
        return new Ground(id(i, j), g, Terrain.denKey(g), (int) Math.floor(x), (int) Math.floor(z), depth);
    }

    /** The ground with this id, or null (none there, or not one of its den's any more). */
    @Nullable
    public Ground byId(long id) {
        if (id == 0) return null;
        Ground g = at(idI(id), idJ(id));
        if (g == null || g.id != id) return null;
        for (Ground o : ofGate(g.gate)) if (o.id == id) return o;
        return null;
    }

    /**
     * A den gate's grounds, nearest its den first ({@link #MAX_PER_DEN} at most): every ground whose middle has this gate
     * as its nearest den. Cached.
     */
    public List<Ground> ofGate(Plans.Gate gate) {
        long key = Terrain.denKey(gate);
        List<Ground> l = byGate.get(key);
        if (l != null) return l;
        List<Ground> out = new ArrayList<>();
        int i0 = cell(gate.ux - DEN_REACH) - 1, i1 = cell(gate.ux + DEN_REACH) + 1;
        int j0 = cell(gate.uz - DEN_REACH) - 1, j1 = cell(gate.uz + DEN_REACH) + 1;
        for (int i = i0; i <= i1; i++)
            for (int j = j0; j <= j1; j++) {
                Ground g = at(i, j);
                if (g != null && g.gateKey == key) out.add(g);
            }
        out.sort(Comparator.comparingDouble((Ground g) -> Math.hypot(g.x - gate.ux, g.z - gate.uz)).thenComparingLong(Ground::id));
        if (out.size() > MAX_PER_DEN) out = new ArrayList<>(out.subList(0, MAX_PER_DEN));
        l = List.copyOf(out);
        List<Ground> prev = byGate.putIfAbsent(key, l);
        return prev != null ? prev : l;
    }

    /** The den gate nearest (x, z)'s grounds ({@link #ofGate}), or none where there is no den gate. */
    public List<Ground> ofDenNear(double x, double z) {
        Plans.Gate g = plans.nearestDenGate(x, z);
        return g == null ? List.of() : ofGate(g);
    }

    /**
     * The grounds whose middle lies in chunk (cx, cz) and that their den keeps (one of its nearest {@link #MAX_PER_DEN}):
     * where each one's Mossback is set down as the chunk is made.
     */
    public List<Ground> bornIn(int cx, int cz) {
        int x0 = cx << 4, z0 = cz << 4;
        List<Ground> out = null;
        for (int i = cell(x0); i <= cell(x0 + 15); i++)
            for (int j = cell(z0); j <= cell(z0 + 15); j++) {
                Ground g = at(i, j);
                if (g == null || g.x < x0 || g.x > x0 + 15 || g.z < z0 || g.z > z0 + 15) continue;
                boolean kept = false;
                for (Ground o : ofGate(g.gate)) if (o.id == g.id) { kept = true; break; }
                if (!kept) continue;
                if (out == null) out = new ArrayList<>(1);
                out.add(g);
            }
        return out == null ? List.of() : out;
    }

    /** The grounds whose middle lies within r of (x, z), across (the dev commands). */
    public List<Ground> near(double x, double z, double r) {
        List<Ground> out = new ArrayList<>();
        for (int i = cell(x - r) - 1; i <= cell(x + r) + 1; i++)
            for (int j = cell(z - r) - 1; j <= cell(z + r) + 1; j++) {
                Ground g = at(i, j);
                if (g != null && Math.hypot(g.x - x, g.z - z) <= r) {
                    for (Ground o : ofGate(g.gate)) if (o.id == g.id) { out.add(g); break; }
                }
            }
        out.sort(Comparator.comparingDouble(g -> Math.hypot(g.x - x, g.z - z)));
        return out;
    }
}
