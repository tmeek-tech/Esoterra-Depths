package com.explorationremix.world.surface;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;

/**
 * The biome overhaul's sub-biome stage (Phase 1, 17 Dec 2026): splits each parent biome's land among its sub-biomes
 * ({@link SubBiome}), column by column, from the world's seed. Vanilla's biome map (as the pack, Tectonic included,
 * places it, and from 0.46.0 as {@link LandLayout} lays it out) stays the base; a sub-biome only ever takes a parent's place,
 * so every border between two parents stays where it was.
 *
 * <p>For a 4x4 column whose land is parent {@code P}, the first that fits wins:
 * <ol>
 *     <li>a height band of {@code P} that covers the entire belt, such as the snow cap above the tree line,</li>
 *     <li>a hidden landscape of {@code P} whose site covers the column (a ragged disc, its middle in a land it grows in;
 *     one over the caves sits on the strongest point of their field near the site, or nowhere if it is too weak);</li>
 *     <li>an edge of {@code P} reaching this far from the nearest land it lines (its width wanders between its least and
 *     most);</li>
 *     <li>a tell of {@code P} (0.39.9) whose caves' field covers enough of the column's patch ({@link CaveFields#share},
 *     worked out once a patch);</li>
 *     <li>the part of {@code P} that the column's patch drew: patches are the cells of a warped Voronoi field a few hundred
 *     blocks across, and each cell draws one number that every parent splits by its parts' weights in the same order
 *     (the parent keeps what its parts leave);</li>
 * </ol>
 * each only in its height bands and over its least height, else the parent. With no sub-biomes in the datapacks (Phase 1 ships none) every column
 * keeps its parent and nothing here runs but the height bands.
 *
 * <p>Deterministic and safe on any thread. It reads the land only through {@link Land} (the pack's climate at depth 0,
 * as {@code SurfaceOracle} reads it), never through the biome source it changes.
 */
public final class SubBiomes {
    /** The parent land over a column, from the pack's own climate (never a sub-biome), cached by the caller. */
    public interface Land {
        Holder<Biome> land(int x, int z);

        /** The pack's ground at a column, in blocks over the sea, asked for only where a site's {@link SubBiome.Seat} goes by heights. */
        default int ground(int x, int z) { return 0; }
    }

    /** The patches' mean size, in blocks: the cells of the parts' Voronoi field (the size card: 300 to 800 across). */
    public static final int PART_SIZE = 520;
    /** How far the field is pushed about before a column finds its cell, so no border runs straight. */
    static final double PART_WARP = 150.0, PART_WARP_SCALE = 360.0;
    /** How long the arms and bays of a warped hidden site are ({@link SubBiome#warp}). */
    static final double WARP_SCALE = 58.0;
    /** The edge test's rings: every this many blocks out from the column, to the widest edge. */
    static final int EDGE_STEP = 8;
    /** The sixteen directions they look in. */
    private static final double[] COS = new double[16], SIN = new double[16];

    static {
        for (int k = 0; k < COS.length; k++) {
            COS[k] = Math.cos(k * (2 * Math.PI / COS.length));
            SIN[k] = Math.sin(k * (2 * Math.PI / SIN.length));
        }
    }

    private final long seed;
    private final Land land;
    private final HeightBands bands;
    private final Map<Holder<Biome>, Rules> byLand = new IdentityHashMap<>();
    private final Set<Holder<Biome>> subBiomes;
    /** Each hidden landscape's rule by its biome (0.42.0): the features that shape a whole site ask for it. */
    private final Map<Holder<Biome>, Hidden> hiddenBy = new IdentityHashMap<>();
    /** The sub-biomes whose ground the surface rules lay as their parent's ({@code parent_ground}) or another land's ({@code ground_of}), each with that one. */
    private final Map<Holder<Biome>, Holder<Biome>> grounds = new IdentityHashMap<>();
    private final Perlin warpX, warpZ, edgeWander, rim;
    private final boolean on;
    private final CaveFields caves;
    /** Each patch's share of a caves' field, by patch and field (see {@link #tellShare}). */
    private final java.util.concurrent.ConcurrentHashMap<Long, Double> tellShares = new java.util.concurrent.ConcurrentHashMap<>();
    /** Each hidden site's middle, by site; {@link #NO_SITE} where no try found its land (see {@link #middle}). */
    private final java.util.concurrent.ConcurrentHashMap<Long, long[]> middles = new java.util.concurrent.ConcurrentHashMap<>();
    private static final long[] NO_SITE = new long[0];
    /**
     * A hidden site looks for its land: this many tries at a middle in each cell before the cell goes without (0.39.9;
     * with one try a landscape of a rare land, a meadow's or a flower forest's, found none within 6,400 blocks).
     */
    static final int SITE_TRIES = 8;
    /** The tries of a site with a {@link SubBiome.Seat} (0.45.0): a cliff's edge is a thin line through its cell. */
    static final int SEAT_TRIES = 96;
    /** The same where the seat wants level ground (0.45.4), which a desert has little of. Most tries end at the first slope. */
    static final int LEVEL_TRIES = 400;
    /** The same over the caves (0.45.4): each of these tries takes in every strong place of its field round it. */
    static final int SEAT_TELL_TRIES = 24;
    /** A strong place of the caves' field this near one that did not fit is not looked at again. */
    static final int REFUSED = 24;

    /** A parent land's sub-biomes, by kind, in the order they are tried. */
    private record Rules(SubBiome[] belts, Hidden[] hidden, Edge[] edges, Tell[] tells, Part[] parts, boolean needsLevel) {}

    private record Tell(SubBiome s, SubBiome.Tell tell) {}

    private record Part(SubBiome s, double upTo) {}

    private record Edge(SubBiome s, HolderSet<Biome> with) {}

    private record Hidden(SubBiome s, long salt) {}

    /**
     * @param entries every sub-biome in the datapacks, in a fixed order (by id)
     * @param on      false to keep every column its parent's (the height bands still answer)
     */
    public SubBiomes(long seed, Land land, List<SubBiome> entries, Iterable<Holder<Biome>> lands, boolean on) {
        this.seed = seed;
        this.land = land;
        this.bands = new HeightBands(seed);
        this.warpX = new Perlin(seed ^ 0x5B_B1_0E_01L);
        this.warpZ = new Perlin(seed ^ 0x5B_B1_0E_02L);
        this.edgeWander = new Perlin(seed ^ 0x5B_B1_0E_03L);
        this.rim = new Perlin(seed ^ 0x5B_B1_0E_04L);
        this.on = on;
        this.caves = new CaveFields(seed);
        Set<Holder<Biome>> subs = new LinkedHashSet<>();
        if (on) {
            for (SubBiome s : entries) {
                if (s.groundOf().isPresent()) grounds.put(s.biome(), s.groundOf().get());
                else if (s.parentGround()) grounds.put(s.biome(), s.parent());
                if (s.kind() == SubBiome.Kind.ZONE) subs.add(s.biome());
            }
            for (Holder<Biome> l : lands) {
                List<SubBiome> belts = new ArrayList<>();
                List<Hidden> hidden = new ArrayList<>();
                List<Edge> edges = new ArrayList<>();
                List<Tell> tells = new ArrayList<>();
                List<Part> parts = new ArrayList<>();
                double sum = 0;
                boolean needsLevel = false;
                for (SubBiome s : entries) {
                    if (s.kind() == SubBiome.Kind.ZONE || !s.grows(l) || s.biome() == l) continue;
                    switch (s.kind()) {
                        case BAND -> belts.add(s);
                        case HIDDEN -> {
                            Hidden h = new Hidden(s, Hashing.mix(seed, 0x41D, idHash(s), 0));
                            hidden.add(h);
                            hiddenBy.putIfAbsent(s.biome(), h);
                        }
                        case EDGE -> edges.add(new Edge(s, s.edgeWith().orElseThrow()));
                        case TELL -> tells.add(new Tell(s, s.tell().orElseThrow()));
                        case PART -> {
                            sum += s.weight();
                            parts.add(new Part(s, sum));
                        }
                        case ZONE -> throw new IllegalStateException(); // left out above: it takes no land's place
                    }
                    needsLevel |= !s.bands().isEmpty() || s.from() > 0;
                    subs.add(s.biome());
                }
                if (sum > 1.0) {
                    ExplorationRemix.LOGGER.warn("The parts of {} weigh {} in all, more than its whole land; the last get less", key(l), sum);
                }
                if (!belts.isEmpty() || !hidden.isEmpty() || !edges.isEmpty() || !tells.isEmpty() || !parts.isEmpty())
                    byLand.put(l, new Rules(belts.toArray(SubBiome[]::new), hidden.toArray(Hidden[]::new), edges.toArray(Edge[]::new), tells.toArray(Tell[]::new),
                            parts.toArray(Part[]::new), needsLevel));
            }
        }
        this.subBiomes = Collections.unmodifiableSet(subs);
    }

    /** Whether any sub-biome takes its parent's ground: none, and the surface rules are left as they are. */
    public boolean sharesGround() { return !grounds.isEmpty(); }

    /**
     * The biome the surface rules should lay a column's ground for (0.42.0): a sub-biome's parent where its file says
     * {@code parent_ground}, the land it names as {@code ground_of} (0.46.0), else the biome itself. The Dune Sea is desert sand to them, the Lone Monoliths badlands.
     */
    public Holder<Biome> ground(Holder<Biome> b) {
        Holder<Biome> other = grounds.get(b);
        return other != null ? other : b;
    }

    /** The biomes a surface rule is told, each as {@link #ground} has it in this world, or {@code biomes} itself where none differs. */
    public static Function<BlockPos, Holder<Biome>> grounds(Function<BlockPos, Holder<Biome>> biomes) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        SubBiomes subs = oracle == null ? null : oracle.subBiomes();
        if (subs == null || !subs.sharesGround()) return biomes;
        return pos -> subs.ground(biomes.apply(pos));
    }

    /** Built from the world's datapacks: every {@code esoterra_depths:sub_biome}, sorted by id. */
    public static SubBiomes build(RegistryAccess access, long seed, Land land, boolean on) {
        List<SubBiome> entries = new ArrayList<>();
        Optional<Registry<SubBiome>> reg = access.registry(SubBiomeCodec.REGISTRY);
        reg.ifPresent(r -> r.entrySet().stream().sorted(Comparator.comparing(e -> e.getKey().location()))
                .forEach(e -> entries.add(e.getValue())));
        Registry<Biome> biomes = access.registryOrThrow(net.minecraft.core.registries.Registries.BIOME);
        List<Holder<Biome>> lands = new ArrayList<>();
        biomes.holders().sorted(Comparator.comparing(h -> h.key().location())).forEach(lands::add);
        SubBiomes s = new SubBiomes(seed, land, entries, lands, on);
        ExplorationRemix.LOGGER.info("Sub-biomes: {} in the datapacks, {} parent lands split{}", entries.size(), s.byLand.size(),
                on ? "" : " (switched off: surface.subBiomes)");
        return s;
    }

    private static long idHash(SubBiome s) { return s.biome().unwrapKey().map(k -> (long) k.location().hashCode()).orElse(0L); }

    private static String key(Holder<Biome> h) { return h.unwrapKey().map(ResourceKey::location).map(Object::toString).orElse("?"); }

    /** True when no parent has a sub-biome: every column keeps its parent. */
    public boolean isEmpty() { return byLand.isEmpty(); }

    /** Whether a land has sub-biomes to split it. */
    public boolean splits(Holder<Biome> b) { return byLand.containsKey(b); }

    /** Every sub-biome that may take a parent's place, and every zone, in a fixed order. */
    public Set<Holder<Biome>> all() { return subBiomes; }

    public HeightBands bands() { return bands; }

    /** The height band of a column (see {@link HeightBands#band}). */
    public HeightBands.Band band(int x, int z, int above, double temperature) { return bands.band(x, z, above, temperature); }

    /**
     * The biome that takes a parent's place at a column: the parent itself or one of its sub-biomes.
     *
     * @param b           the parent the pack puts there
     * @param above       the ground's height above sea level
     * @param temperature the climate's temperature parameter there
     */
    public Holder<Biome> resolve(Holder<Biome> b, int x, int z, int above, double temperature) { return resolve(b, x, z, above, temperature, land); }

    /**
     * The same with the lands round the column as {@code round} tells them: land seen from afar needs its edges no finer than
     * its own columns are, and most of what an edge costs is asking for lands that nobody else asks for (0.50.2).
     */
    public Holder<Biome> resolve(Holder<Biome> b, int x, int z, int above, double temperature, Land round) {
        Rules r = byLand.get(b);
        if (r == null) return b;
        double level = r.needsLevel ? bands.level(x, z, above, temperature) : 0;
        for (SubBiome belt : r.belts) if (belt.fits(level) && temperature < belt.warmest()) return belt.biome();
        for (Hidden h : r.hidden) {
            if ((!r.needsLevel || h.s.fits(level)) && inSite(h, x, z)) return h.s.biome();
        }
        for (Edge e : r.edges) {
            if (r.needsLevel && !e.s.fits(level)) continue;
            int reach = edgeWidth(e.s, x, z);
            if (reach > 0 && nearest(b, e.with, x, z, reach, true, round) >= 0) return e.s.biome();
        }
        for (Tell t : r.tells) {
            if (r.needsLevel && !t.s.fits(level)) continue;
            if (tellShare(partCell(x, z), t.tell.field()) >= t.tell.min()) return t.s.biome();
        }
        if (r.parts.length > 0) {
            double u = partValue(x, z);
            for (Part p : r.parts) {
                if (u < p.upTo) return !r.needsLevel || p.s.fits(level) ? p.s.biome() : b;
            }
        }
        return b;
    }

    // ---------------------------------------------------------------------------------------------------- parts

    /** The number the column's patch drew, 0 to 1: the warped Voronoi cell's own. */
    public double partValue(int x, int z) {
        long cell = partCell(x, z);
        return Hashing.unit(Hashing.mix(seed, 0x9A27, (int) (cell >> 32), (int) cell));
    }

    /**
     * How far round a patch's heart a tell looks at the caves' field (0.39.9). The Root Vaults' mouths cover about a third
     * of any ground taken as a whole, so a patch's whole share hardly differs from the next one's; round its heart, 128
     * blocks across, it differs enough that a fifth of the forests' patches stand out (CaveFieldsTest).
     */
    public static final double TELL_RADIUS = 64;

    /**
     * How much of a patch's heart a caves' field covers ({@link CaveFields#share}), within {@link #TELL_RADIUS} of its
     * Voronoi cell's seed point; worked out once a patch.
     */
    public double tellShare(long cell, CaveFields.Field field) {
        long key = cell * 31 + field.ordinal();
        Double v = tellShares.get(key);
        if (v != null) return v;
        double[] c = cellCentre((int) (cell >> 32), (int) cell);
        double share = caves.share(field, c[0], c[1], TELL_RADIUS);
        tellShares.put(key, share);
        return share;
    }

    /** A patch's Voronoi seed point (the field before its warp), as partCell places it. */
    double[] cellCentre(int i, int j) {
        long h = Hashing.mix(seed, 0x9A26, i, j);
        return new double[]{(i + 0.1 + 0.8 * Hashing.unit(h)) * PART_SIZE, (j + 0.1 + 0.8 * Hashing.unit(h * 0x9E3779B97F4A7C15L + 7)) * PART_SIZE};
    }

    public CaveFields caves() { return caves; }

    /** The column's patch: its Voronoi cell, as (cell x << 32) | cell z. */
    public long partCell(int x, int z) {
        double wx = x + PART_WARP * warpX.fbm2(x / PART_WARP_SCALE, z / PART_WARP_SCALE, 3);
        double wz = z + PART_WARP * warpZ.fbm2(x / PART_WARP_SCALE, z / PART_WARP_SCALE, 3);
        int cx = Math.floorDiv((int) Math.floor(wx), PART_SIZE), cz = Math.floorDiv((int) Math.floor(wz), PART_SIZE);
        double best = Double.MAX_VALUE;
        int bi = cx, bj = cz;
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                double[] pc = cellCentre(i, j);
                double px = pc[0], pz = pc[1];
                double d = (wx - px) * (wx - px) + (wz - pz) * (wz - pz);
                if (d < best) {
                    best = d;
                    bi = i;
                    bj = j;
                }
            }
        }
        return ((long) bi << 32) | (bj & 0xffffffffL);
    }

    // ---------------------------------------------------------------------------------------------------- edges

    /** How far an edge reaches from its border at a column: between its least and most width, wandering. */
    int edgeWidth(SubBiome s, int x, int z) {
        double t = 0.5 + 0.5 * Math.max(-1.0, Math.min(1.0, edgeWander.fbm2(x / 64.0, z / 64.0, 2)));
        return (int) Math.round(s.width().min() + t * (s.width().max() - s.width().min()));
    }

    /**
     * The fraction of an edge's local width from the land it lines to this column, or -1 off the edge. Take the
     * oracle's resolved biome so a hidden landscape or a height restriction can still displace an edge. Use the same
     * column centre as resolve, including when a forest edge grows in several parent biomes.
     */
    public double edgeDepth(Holder<Biome> parent, Holder<Biome> resolved, int x, int z) { return edgeDepth(parent, resolved, x, z, land); }

    /** The same with the lands round the column as {@code round} tells them (0.50.4, as {@link #resolve} for land seen from afar). */
    public double edgeDepth(Holder<Biome> parent, Holder<Biome> resolved, int x, int z, Land round) {
        if (parent == resolved) return -1;
        Rules r = byLand.get(parent);
        if (r == null) return -1;
        for (Edge e : r.edges) {
            if (e.s.biome() != resolved) continue;
            int width = edgeWidth(e.s, x, z);
            if (width <= 0) continue;
            int d = nearest(parent, e.with, x, z, width, false, round);
            if (d >= 0) return (double) d / width;
        }
        return -1;
    }

    /**
     * How far the nearest land other than {@code b} that is one of {@code with} lies from the column, to within two
     * blocks, or -1 when none lies within {@code reach}. Rings every {@link #EDGE_STEP} blocks out, in 8 directions to 48
     * blocks and 16 beyond (along the axes first), so no land wider than a few blocks slips between two of them; where a
     * ring meets such land, the border is sought back toward the column two blocks at a time.
     */
    public int nearest(Holder<Biome> b, HolderSet<Biome> with, int x, int z, int reach) {
        return nearest(b, with, x, z, reach, false, land);
    }

    // Resolving a biome needs only a hit. For placement, check the rest of the first ring that hits: a diagonal
    // can meet the border several blocks farther away than a straight ray in that same ring.
    private static int nearest(Holder<Biome> b, HolderSet<Biome> with, int x, int z, int reach, boolean anyHit, Land lands) {
        for (int r = EDGE_STEP; r <= reach + EDGE_STEP - 1; r += EDGE_STEP) {
            int n = r <= 48 ? 8 : 16;
            int best = -1;
            for (int k = 0; k < n; k++) {
                double cx = COS[k * COS.length / n], cz = SIN[k * SIN.length / n];
                if (!lines(lands, b, with, x + (int) Math.round(r * cx), z + (int) Math.round(r * cz))) continue;
                int d = r;
                for (int s = r - EDGE_STEP + 2; s < r; s += 2) {
                    if (lines(lands, b, with, x + (int) Math.round(s * cx), z + (int) Math.round(s * cz))) {
                        d = s;
                        break;
                    }
                }
                if (d > reach) continue;
                if (anyHit || d == r - EDGE_STEP + 2) return d;
                if (best < 0 || d < best) best = d;
            }
            if (best >= 0) return best;
        }
        return -1;
    }

    /** Whether the land at a column is one an edge of {@code b} lines: another land, one of {@code with}. */
    private static boolean lines(Land lands, Holder<Biome> b, HolderSet<Biome> with, int x, int z) {
        Holder<Biome> o = lands.land(x, z);
        return o != b && with.contains(o);
    }

    // ---------------------------------------------------------------------------------------------------- hidden

    /** Whether a hidden landscape's site covers a column. */
    boolean inSite(Hidden h, int x, int z) { return site(h.s, h.salt, x, z) != null; }

    /**
     * A hidden landscape's site (0.42.0, for the features that shape a site as a whole: the Salt Flats' level floor, an
     * Oasis round its hollow's mouth, a Lone Monolith).
     *
     * @param x      its middle
     * @param z      its middle
     * @param radius its radius before the rim's raggedness
     * @param inside how far a column lies inside the ragged rim, in blocks (0 for a site looked up by its middle)
     */
    public record Site(int x, int z, double radius, double inside) {}

    /**
     * The middle of the site of a hidden landscape that covers a column, or null. Each spacing by spacing cell holds at
     * most one site, kept inside its cell, with a ragged rim, its middle in a land it grows in (see {@link #middle}).
     */
    @Nullable
    int[] site(SubBiome s, long salt, int x, int z) {
        Site at = find(s, salt, x, z);
        return at == null ? null : new int[]{at.x, at.z};
    }

    @Nullable
    private Site find(SubBiome s, long salt, int x, int z) {
        int sp = s.spacing();
        int cx = Math.floorDiv(x, sp), cz = Math.floorDiv(z, sp);
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                long[] m = middle(s, salt, i, j);
                if (m.length == 0) continue;
                double r = siteRadius(s, salt, i, j);
                double dx = x - m[0], dz = z - m[1];
                if (s.warp() > 0) {
                    if (Math.hypot(dx, dz) > r * 1.3 + 2 * s.warp()) continue;
                    // the disc seen through a wandering field that is held still at its middle, so it keeps its place
                    dx += s.warp() * (outline(salt, x, z) - outline(salt, m[0], m[1]));
                    dz += s.warp() * (outline(salt + 53, x, z) - outline(salt + 53, m[0], m[1]));
                }
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > r * 1.3) continue;
                double edge = r * (1.0 + 0.25 * rim.fbm2(x / 28.0 + salt % 97, z / 28.0, 2));
                if (d >= edge) continue;
                return new Site((int) m[0], (int) m[1], r, edge - d);
            }
        }
        return null;
    }

    /** How far a warped site's outline is pushed at a column, -1 to 1: one of the two fields {@code salt} picks. */
    private double outline(long salt, double x, double z) {
        return rim.fbm2(x / WARP_SCALE + 211.3 + Math.floorMod(salt, 101), z / WARP_SCALE - 97.7, 2);
    }

    /**
     * The site of the hidden landscape {@code landscape} whose disc covers a column, whatever land or height band the
     * column itself lies in (so a column just outside the landscape's own biome, over a river through it, still
     * answers), or null where none does or the biome is no hidden landscape.
     */
    @Nullable
    public Site siteOf(Holder<Biome> landscape, int x, int z) {
        Hidden h = hiddenBy.get(landscape);
        return h == null ? null : find(h.s, h.salt, x, z);
    }

    /** Every site of a hidden landscape whose middle lies within {@code reach} blocks of a column. */
    public List<Site> sitesWithin(Holder<Biome> landscape, int x, int z, double reach) {
        Hidden h = hiddenBy.get(landscape);
        if (h == null) return List.of();
        int sp = h.s.spacing();
        List<Site> out = new ArrayList<>();
        for (int i = Math.floorDiv((int) Math.floor(x - reach), sp); i <= Math.floorDiv((int) Math.ceil(x + reach), sp); i++) {
            for (int j = Math.floorDiv((int) Math.floor(z - reach), sp); j <= Math.floorDiv((int) Math.ceil(z + reach), sp); j++) {
                long[] m = middle(h.s, h.salt, i, j);
                if (m.length == 0 || Math.hypot(m[0] - x, m[1] - z) > reach) continue;
                out.add(new Site((int) m[0], (int) m[1], siteRadius(h.s, h.salt, i, j), 0));
            }
        }
        return out;
    }

    /** A cell's hidden site's radius. */
    private double siteRadius(SubBiome s, long salt, int i, int j) {
        long k = Hashing.mix(seed, salt, i, j);
        return 0.5 * (s.size().min() + Hashing.unit(k ^ 0x51735L) * (s.size().max() - s.size().min()));
    }

    /**
     * The middle of a cell's hidden site: the first of {@link #SITE_TRIES} tries, each a point that keeps the whole site
     * inside the cell, whose land is one the landscape grows in, so a landscape of a rare land still finds it in most
     * cells that hold a little of it. One over the caves takes its field's strongest place near each try ({@link #overCaves}).
     * {@link #NO_SITE} where every try fails. Worked out once a cell.
     */
    long[] middle(SubBiome s, long salt, int i, int j) {
        long key = Hashing.mix(salt, 0x317E, i, j);
        long[] hit = middles.get(key);
        if (hit != null) return hit;
        int sp = s.spacing();
        double r = siteRadius(s, salt, i, j), room = Math.max(0, sp - 2 * r);
        long[] out = NO_SITE;
        List<long[]> refused = new ArrayList<>();
        for (int t = 0, tries = tries(s); t < tries && out == NO_SITE; t++) {
            // the first try is where the one try used to be, so a site whose land was right stays where it was
            long k = t == 0 ? Hashing.mix(seed, salt, i, j) : Hashing.mix(seed, salt + t * 0x2545F4914F6CDD1DL, i, j);
            double mx = (double) i * sp + r + Hashing.unit(k) * room, mz = (double) j * sp + r + Hashing.unit(k * 0x9E3779B97F4A7C15L + 3) * room;
            int ix = (int) Math.floor(mx), iz = (int) Math.floor(mz);
            if (s.tell().isPresent()) out = overCaves(s, mx, mz, room, r, refused);
            else if (fits(s, ix, iz, r)) out = new long[]{ix, iz};
        }
        middles.put(key, out);
        return out;
    }

    private static int tries(SubBiome s) {
        if (s.seat().isEmpty() || !s.seat().get().narrow()) return SITE_TRIES;
        if (s.tell().isPresent()) return SEAT_TELL_TRIES;
        return s.seat().get().level() > 0 ? LEVEL_TRIES : SEAT_TRIES;
    }

    /** Whether a hidden site's middle may lie at a column: its land, and then its {@link SubBiome.Seat} where it has one. */
    private boolean fits(SubBiome s, int x, int z, double radius) {
        Holder<Biome> l = land.land(x, z);
        return s.grows(l) && (s.seat().isEmpty() || seated(s, s.seat().get(), l, x, z, radius));
    }

    /** Whether a hidden site's middle may lie at a column of the land {@code l}: the land first, what lies round it, then the heights. */
    private boolean seated(SubBiome s, SubBiome.Seat seat, Holder<Biome> l, int x, int z, double radius) {
        if (seat.lands().isPresent() && !seat.lands().get().contains(l)) return false;
        if (seat.beside().isPresent() && nearest(l, seat.beside().get(), x, z, seat.reach(), true, land) < 0) return false;
        if (seat.room() > 0 && !roomy(s, x, z, seat.room())) return false;
        if (seat.measures()) {
            int y = land.ground(x, z);
            if (y < seat.low() || y > seat.high()) return false;
        }
        return (seat.level() == 0 || !apart(x, z, radius, seat.level() + 1)) && (seat.rise() == 0 || apart(x, z, radius, seat.rise()));
    }

    /**
     * Whether the pack's ground lies {@code least} blocks or more apart somewhere in a site of this radius: looked at in its
     * middle and on three rings, the inner ones first, where most slopes show already.
     */
    private boolean apart(int x, int z, double radius, int least) {
        int low = land.ground(x, z), high = low;
        for (int ring = 1; ring <= 3; ring++) {
            double r = radius * ring / 3.0;
            for (int k = 0, n = 6 * ring; k < n; k++) {
                double a = (k + 0.5 * (ring & 1)) * (2 * Math.PI / n);
                int y = land.ground(x + (int) Math.round(r * Math.cos(a)), z + (int) Math.round(r * Math.sin(a)));
                low = Math.min(low, y);
                high = Math.max(high, y);
                if (high - low >= least) return true;
            }
        }
        return false;
    }

    /** Whether a hidden landscape's own lands lie all round a column, out to {@code room} blocks: looked at on three rings. */
    private boolean roomy(SubBiome s, int x, int z, int room) {
        for (int ring = 3; ring > 0; ring--) {
            double r = room * ring / 3.0;
            for (int k = 0, n = 5 * ring; k < n; k++) {
                double a = (k + 0.5 * (ring & 1)) * (2 * Math.PI / n);
                if (!s.grows(land.land(x + (int) Math.round(r * Math.cos(a)), z + (int) Math.round(r * Math.sin(a))))) return false;
            }
        }
        return true;
    }

    /**
     * A hidden site's middle over the caves: the strongest point of its field within reach of a try at its middle (half
     * the room its cell leaves it, at most 160 blocks, so the site stays in its cell), or none where the field there
     * falls short of the tell's least or the site does not fit there. A site with a seat (0.45.4) goes on to the next
     * strongest place until one fits, because the strongest pit of a desert seldom lies under its level ground;
     * {@code refused} holds the places of its cell where it did not fit.
     */
    private long[] overCaves(SubBiome s, double mx, double mz, double room, double radius, List<long[]> refused) {
        record Place(int x, int z, double strength) {}
        SubBiome.Tell t = s.tell().orElseThrow();
        double reach = Math.min(160, room / 2);
        List<Place> strong = new ArrayList<>();
        for (double dx = -reach; dx <= reach; dx += 8) {
            for (double dz = -reach; dz <= reach; dz += 8) {
                if (dx * dx + dz * dz > reach * reach) continue;
                int px = (int) Math.floor(mx + dx), pz = (int) Math.floor(mz + dz);
                double v = caves.value(t.field(), px, pz);
                if (v >= t.min()) strong.add(new Place(px, pz, v));
            }
        }
        strong.sort(Comparator.comparingDouble(Place::strength).reversed());
        for (Place p : strong) {
            if (refused.stream().anyMatch(q -> Math.hypot(q[0] - p.x, q[1] - p.z) < REFUSED)) continue;
            if (fits(s, p.x, p.z, radius)) return new long[]{p.x, p.z};
            if (s.seat().isEmpty()) break;
            refused.add(new long[]{p.x, p.z});
        }
        return NO_SITE;
    }

    /**
     * For checks and the land commands: the nearest site of every hidden landscape in the cells round a column (its
     * cell and the eight about it), as "id x z (distance)" lines; the landscapes with none there are left out.
     */
    public List<String> sitesNear(int x, int z) {
        Set<String> out = new LinkedHashSet<>();
        Set<SubBiome> seen = new HashSet<>();
        for (Rules r : byLand.values()) {
            for (Hidden h : r.hidden) {
                if (!seen.add(h.s)) continue;
                int sp = h.s.spacing();
                int cx = Math.floorDiv(x, sp), cz = Math.floorDiv(z, sp);
                long[] best = null;
                double bestD = Double.MAX_VALUE;
                for (int i = cx - 1; i <= cx + 1; i++) {
                    for (int j = cz - 1; j <= cz + 1; j++) {
                        long[] m = middle(h.s, h.salt, i, j);
                        if (m.length == 0) continue;
                        double d = Math.hypot(m[0] - x, m[1] - z);
                        if (d < bestD) {
                            bestD = d;
                            best = m;
                        }
                    }
                }
                if (best != null) out.add(key(h.s.biome()) + " " + best[0] + " " + best[1] + " (" + Math.round(bestD) + " blocks)");
            }
        }
        return new ArrayList<>(out);
    }
}
