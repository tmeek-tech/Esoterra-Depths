package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Random;

/**
 * The surface ruins (0.38.7; Taran: "Can you add a bunch of atmospheric ruins that generate on the surface? They should
 * generate relatively close to each other so that it feels like pockets of a fallen ancient civilization. Most ruins
 * should be subtle or hard to notice and few should have any loot."). Plans one pocket: where its ruins stand, which kind
 * each is, which of them holds the pocket's chest, its buried room and its glyph stones, and the faint paths between
 * them. No Minecraft here: the game asks the land through a {@link Probe}, the tests through a made-up one, and both get
 * the same pocket for the same seed.
 *
 * <p>A pocket is planned round its heart, the flattest land near where the structure starts: first its centrepiece (a
 * tower's stump, a roofless hall or a ring of columns, under 8 blocks tall), then its broken walls near it, then its low
 * traces further out, each a short way from one already placed, so they gather as the remains of one place do. Six in
 * ten are traces in the grass (old foundations, stumps of columns, a fallen column, paving, a heap of stones, steps up a
 * slope, a filled-in well, a buried wall's line, a plinth), three in ten broken walls (a corner, an arch, a doorway, a
 * colonnade, a small room, a shrine), one the centrepiece. Each must stand on dry land of the ruins' biomes, on ground
 * level enough for its kind, clear of the others and of any cave open to the sky.
 *
 * <p>About four pockets in five hold a chest, and one in four of those a second, so about one ruin in ten has loot. In
 * about half the pockets a stair goes down from the centrepiece, or from a room or shrine, to a small half-fallen room
 * under the ground, which then holds the pocket's chest if it has one. The centrepiece's carving is a glyph stone, and
 * now and then one other ruin's.
 *
 * <p>Since 0.39.1 a pocket is one town of a ruin site ({@link RuinTowns}; Taran: "Lay them out so that it's more like
 * connected towns rather than one big city"): a main town of 7 to 10 ruins round a tall broken tower, or a hamlet of 4
 * to 7 round a low centrepiece, and its halves of the old roads to the towns it is joined to ({@link RuinRoads}): a road
 * three blocks wide from the town's ruin nearest the next town to the road's middle, where the other town's half meets
 * it, with a milestone, a fallen column or a heap of stones beside it now and then.
 */
public final class SurfaceRuins {
    private SurfaceRuins() {}

    /**
     * A site's flags: the pocket's centrepiece, a chest, the buried room, a glyph stone for its carving, a trace beside a
     * road between towns (not one of a town's own ruins).
     */
    public static final int CENTRE = 1, CHEST = 2, CRYPT = 4, GLYPH = 8, WAYSIDE = 16;
    /** A site's look: its stone in the low two bits, then what the land round it does to it. */
    public static final int STONE = 0, SANDSTONE = 1, RED_SANDSTONE = 2, MATERIAL = 3, COLD = 4, LUSH = 8, DRY = 16;

    /** How far (in blocks, either way) a pocket's ruins may lie from the chunk it starts in: 7 chunks, inside the 8 the game allows. */
    public static final int REACH = 112;
    /**
     * How far its roads and the remains beside them may run: up to the last block the game lets a structure reach (eight
     * chunks round its start chunk), a few blocks kept spare for a road's sway.
     */
    public static final int ROAD_REACH = 124;
    /** How far the middle of a road keeps from a way into the caves (0.45.9), at least; a ruin's blocks keep {@link RimGap#GAP} off. */
    public static final double ROAD_GAP = RimGap.GAP + 0.5;
    /** A road's remains stand about this far apart along it (blocks), the first this far out of town. */
    public static final int WAYSIDE_MIN = 34, WAYSIDE_MAX = 58, WAYSIDE_FIRST = 22;
    /** The share of a road's pieces gone altogether, grassed over. */
    public static final double ROAD_LOST = 0.12;
    /** How far a road's pieces sway to the side of the straight line. */
    public static final double ROAD_SWAY = 2.5;

    private static final int P_CHEST = 1, P_CRYPT = 2, P_CARVED = 4;

    /** What a site is: a low trace, a broken wall, a taller shell, or a way (a path in a town, a road between towns). */
    public enum Tier { TRACE, WALL, SHELL, PATH }

    /** The kinds of ruin, each with its tier, how often it is picked within it, and what it can hold. */
    public enum Kind {
        OUTLINE(Tier.TRACE, 3, P_CHEST), STUMPS(Tier.TRACE, 2, 0), FALLEN_COLUMN(Tier.TRACE, 2, 0), RUBBLE(Tier.TRACE, 2, 0),
        PAVING(Tier.TRACE, 2, 0), STEPS(Tier.TRACE, 1, 0), WELL(Tier.TRACE, 1, 0), WALL_LINE(Tier.TRACE, 2, 0),
        PLINTH(Tier.TRACE, 1, P_CHEST | P_CARVED),
        CORNER(Tier.WALL, 3, P_CHEST), ARCH(Tier.WALL, 2, P_CARVED), DOOR_WALL(Tier.WALL, 2, P_CARVED), COLONNADE(Tier.WALL, 2, P_CHEST),
        ROOM(Tier.WALL, 2, P_CHEST | P_CRYPT), SHRINE(Tier.WALL, 1, P_CHEST | P_CRYPT | P_CARVED),
        TOWER(Tier.SHELL, 3, P_CHEST | P_CRYPT | P_CARVED), HALL(Tier.SHELL, 2, P_CHEST | P_CRYPT | P_CARVED),
        RING(Tier.SHELL, 2, P_CHEST | P_CRYPT | P_CARVED),
        /** A milestone by a road (0.39.1): never one of a town's own ruins. */
        MILESTONE(Tier.TRACE, 0, P_CARVED),
        PATH(Tier.PATH, 0, 0),
        /** A piece of an old road between two towns (0.39.1). */
        ROAD(Tier.PATH, 0, 0);

        public final Tier tier;
        final int weight, holds;

        Kind(Tier tier, int weight, int holds) {
            this.tier = tier;
            this.weight = weight;
            this.holds = holds;
        }

        public boolean holdsChest() { return (holds & P_CHEST) != 0; }

        public boolean holdsCrypt() { return (holds & P_CRYPT) != 0; }

        public boolean carved() { return (holds & P_CARVED) != 0; }

        /** A way, not a ruin: a path in a town or a piece of a road. */
        public boolean way() { return tier == Tier.PATH; }

        public String id() { return name().toLowerCase(Locale.ROOT); }
    }

    /** The pocket's centrepiece: none, a low one (under 8 blocks tall), or a tall landmark tower (12 to 18). */
    public enum Centre { NONE, LOW, TALL }

    /**
     * How pockets are planned (the cards' first options): {@code minRuins} to {@code maxRuins} ruins within
     * {@code radius} of the heart, each {@code nearMin} to {@code nearMax} from one placed before it; the shares of
     * traces and walls (the rest are shells); the centrepiece; paths; and the chances of the buried room, a chest and a
     * second chest.
     */
    public record Settings(int minRuins, int maxRuins, int radius, int nearMin, int nearMax, double traceShare, double wallShare,
                           Centre centre, boolean paths, double cryptChance, double chestChance, double secondChestChance, boolean glyphs) {
        /** A lone pocket, as 0.38.7 planned every one. */
        public static final Settings DEFAULT = new Settings(8, 14, 60, 10, 30, 0.6, 0.3, Centre.LOW, true, 0.5, 0.8, 0.25, true);
        /** A site's main town (0.39.1, the layout card's first option): 7 to 10 ruins round a tall broken tower (the landmark card's). */
        public static final Settings MAIN = new Settings(7, 10, 46, 9, 26, 0.6, 0.3, Centre.TALL, true, 0.55, 0.8, 0.25, true);
        /** A site's hamlet: 4 to 7 ruins round a low centrepiece. */
        public static final Settings HAMLET = new Settings(4, 7, 32, 8, 22, 0.6, 0.3, Centre.LOW, true, 0.3, 0.55, 0.1, true);
    }

    /**
     * A road leaving a town toward another, by the other town's middle and the road's seed (the same from both ends).
     * The town plans its half: to the road's middle, halfway between the two towns' middles ({@link RuinTowns.Site#middle}).
     */
    public record RoadEnd(int toX, int toZ, long seed) {}

    /** What the planner asks of the land. Answers must not change between asks, and must be safe from any thread. */
    public interface Probe {
        /** The ground: the top solid block of the land over (x, z), trees and water not counted. */
        int ground(int x, int z);

        /** The look of the land over (x, z) (see {@link #STONE}), or -1 where no ruin may stand: water, or a biome without ruins. */
        int land(int x, int z);

        /** Whether rock (not a cave, nor the open air) lies at a block. */
        boolean solid(int x, int y, int z);

        /** An opening too far off to matter. */
        double FAR = 64;

        /** How far (x, z) lies from the nearest way into the caves (0.45.9), under 0 over it. */
        default double opening(int x, int z) { return FAR; }

        /** The sea level: ground lower than a block under it lies under water. */
        default int seaLevel() { return 63; }

        /** Whether the paths and roads between the ruins are wanted too. They come last, so without them the ruins are the same (0.50.9). */
        default boolean ways() { return true; }
    }

    /** One ruin of a pocket (or a path between two), as the game builds it. */
    public static final class Site {
        public final Kind kind;
        public final long seed;
        /** Quarter turns clockwise. */
        public final int turn;
        /** For a tower: the tall landmark. */
        public final boolean tall;
        public int flags, look;
        /** The footprint in the world: its north-west corner and its size. */
        public int x0, z0, w, d;
        /** Row 0 of the standing layer: the ground under its middle, or a block under it (see {@link RuinShapes}). */
        public int base;
        /** The lowest and highest ground the plan found under it. */
        public int groundMin, groundMax;
        /** A path's ends and its width. */
        public int ax, az, bx, bz, width;
        private volatile RuinShapes.Design design;

        public Site(Kind kind, long seed, int turn, boolean tall) {
            this.kind = kind;
            this.seed = seed;
            this.turn = turn;
            this.tall = tall;
        }

        /** The ruin's blocks (null for a path). */
        public RuinShapes.Design design() {
            RuinShapes.Design dz = design;
            if (dz == null && !kind.way()) design = dz = RuinShapes.design(kind, seed, turn, flags, tall);
            return dz;
        }

        public boolean has(int flag) { return (flags & flag) != 0; }

        public int cx() { return x0 + w / 2; }

        public int cz() { return z0 + d / 2; }

        public int x1() { return x0 + w - 1; }

        public int z1() { return z0 + d - 1; }

        /** Whether its footprint, grown by {@code gap}, overlaps another's. */
        boolean overlaps(Site o, int gap) {
            return x0 - gap <= o.x1() && o.x0 - gap <= x1() && z0 - gap <= o.z1() && o.z0 - gap <= z1();
        }

        boolean inside(double x, double z, int grow) {
            return x >= x0 - grow && x <= x1() + grow && z >= z0 - grow && z <= z1() + grow;
        }

        public String describe() {
            StringBuilder b = new StringBuilder(kind.id());
            if (kind.way()) return b.append(String.format(Locale.ROOT, " %d %d to %d %d", ax, az, bx, bz)).toString();
            b.append(String.format(Locale.ROOT, " at %d %d %d (%dx%d)", cx(), base, cz(), w, d));
            if (has(CENTRE)) b.append(", centrepiece");
            if (tall) b.append(", tall");
            if (has(CRYPT)) b.append(", buried room");
            if (has(CHEST)) b.append(", chest");
            if (has(GLYPH)) b.append(", glyph");
            if (has(WAYSIDE)) b.append(", by the road");
            b.append(", ").append(lookName(look));
            return b.toString();
        }
    }

    public static String lookName(int look) {
        StringBuilder b = new StringBuilder(switch (look & MATERIAL) {
            case SANDSTONE -> "sandstone";
            case RED_SANDSTONE -> "red sandstone";
            default -> "stone";
        });
        if ((look & COLD) != 0) b.append(" cold");
        if ((look & LUSH) != 0) b.append(" lush");
        if ((look & DRY) != 0) b.append(" dry");
        return b.toString();
    }

    /** A planned pocket: its heart, and its ruins (the centrepiece first), its paths, its roads and the remains by them. */
    public record Pocket(int x, int y, int z, List<Site> sites) {
        /** Its ruins, those by its roads among them. */
        public List<Site> ruins() { return sites.stream().filter(s -> !s.kind.way()).toList(); }

        /** The town's own ruins (none of those by the roads). */
        public List<Site> town() { return sites.stream().filter(s -> !s.kind.way() && !s.has(WAYSIDE)).toList(); }

        public List<Site> of(Kind kind) { return sites.stream().filter(s -> s.kind == kind).toList(); }

        public int count(Tier tier) { return (int) sites.stream().filter(s -> s.kind.tier == tier).count(); }

        public int count(int flag) { return (int) sites.stream().filter(s -> s.has(flag)).count(); }
    }

    /**
     * Plans the pocket of a structure starting in the chunk centred on (x, z), or null where none fits: no level dry land
     * near it, or room for fewer than half its ruins.
     */
    public static Pocket plan(long seed, int x, int z, Probe probe, Settings s) {
        return new Planner(seed, x, z, probe, s, List.of(), false).run();
    }

    /**
     * Plans one town of a ruin site, as {@link #plan(long, int, int, Probe, Settings)}, and its halves of its roads. A
     * town that {@link #stands} is planned however few of its ruins find room (null only when none does), since the
     * towns it is joined to lay their halves of its roads toward it.
     */
    public static Pocket plan(long seed, int x, int z, Probe probe, Settings s, List<RoadEnd> roads) {
        return new Planner(seed, x, z, probe, s, roads, true).run();
    }

    /**
     * Whether a town of a ruin site stands at its start, as its plan finds it: level dry land near the start for its
     * heart. Cheap (a few hundred asks of the land); the towns joined to it ask, to lay roads only toward towns that stand.
     */
    public static boolean stands(long seed, int x, int z, Probe probe) {
        return new Planner(seed, x, z, probe, Settings.HAMLET, List.of(), true).heart();
    }

    // =================================================================================================== planning

    private static final class Planner {
        final Random r;
        final long seed;
        final int sx, sz;
        final Probe probe;
        final Settings s;
        final List<RoadEnd> roads;
        /** A town of a site, planned however few ruins find room. */
        final boolean town;
        final List<Site> sites = new ArrayList<>();
        int hx, hz, hy;

        Planner(long seed, int sx, int sz, Probe probe, Settings s, List<RoadEnd> roads, boolean town) {
            this.r = new Random(seed);
            this.seed = seed;
            this.sx = sx;
            this.sz = sz;
            this.probe = probe;
            this.s = s;
            this.roads = roads;
            this.town = town;
        }

        int between(int a, int b) { return a + r.nextInt(b - a + 1); }

        Pocket run() {
            if (!heart()) return null;
            meets();
            int n = between(s.minRuins(), s.maxRuins());
            double shellShare = Math.max(0, 1 - s.traceShare() - s.wallShare());
            int shells = (int) Math.round(n * shellShare);
            if (s.centre() != Centre.NONE) shells = Math.max(1, shells);
            int walls = (int) Math.round(n * s.wallShare());
            int traces = Math.max(0, n - shells - walls);
            // the buried room: under the centrepiece mostly, else under a room or shrine among the walls
            boolean crypt = r.nextDouble() < s.cryptChance();
            boolean cryptCentre = crypt && shells > 0 && r.nextDouble() < 0.7;
            List<Kind> wallKinds = new ArrayList<>();
            for (int i = 0; i < walls; i++) wallKinds.add(pick(Tier.WALL, wallKinds));
            int cryptWall = -1;
            if (crypt && !cryptCentre && walls > 0) {
                for (int i = 0; i < walls && cryptWall < 0; i++) if (wallKinds.get(i).holdsCrypt()) cryptWall = i;
                if (cryptWall < 0) wallKinds.set(cryptWall = 0, Kind.ROOM);
            }
            List<Kind> traceKinds = new ArrayList<>();
            for (int i = 0; i < traces; i++) traceKinds.add(pick(Tier.TRACE, traceKinds));

            int index = 0;
            for (int i = 0; i < shells; i++) {
                int flags = (i == 0 && s.centre() != Centre.NONE ? CENTRE : 0) | (i == 0 && cryptCentre ? CRYPT : 0);
                // the tall landmark is a tower's
                boolean tall = i == 0 && s.centre() == Centre.TALL;
                place(tall ? Kind.TOWER : pick(Tier.SHELL, List.of()), flags, index++, tall);
            }
            for (int i = 0; i < walls; i++) place(wallKinds.get(i), i == cryptWall ? CRYPT : 0, index++, false);
            for (Kind k : traceKinds) place(k, 0, index++, false);
            if (town ? sites.isEmpty() : sites.size() < Math.max(4, n / 2)) return null;

            chests();
            glyphs();
            if (probe.ways()) {
                if (s.paths()) paths();
                for (int i = 0; i < roads.size(); i++) road(i);
            }
            return new Pocket(hx, hy, hz, List.copyOf(sites));
        }

        /** A kind of the tier by weight; one well and one shrine to a pocket. */
        Kind pick(Tier tier, List<Kind> already) {
            int total = 0;
            for (Kind k : Kind.values()) if (k.tier == tier && allowed(k, already)) total += k.weight;
            int x = r.nextInt(Math.max(1, total));
            for (Kind k : Kind.values()) {
                if (k.tier != tier || !allowed(k, already)) continue;
                if ((x -= k.weight) < 0) return k;
            }
            return tier == Tier.SHELL ? Kind.TOWER : tier == Tier.WALL ? Kind.CORNER : Kind.RUBBLE;
        }

        static boolean allowed(Kind k, List<Kind> already) {
            return !(k == Kind.WELL || k == Kind.SHRINE) || !already.contains(k);
        }

        // ------------------------------------------------------------------------------------------- the heart

        /** The flattest dry land near the start (within 28 blocks), over a radius of 8 round it; false where none is level enough. */
        boolean heart() {
            double best = Double.MAX_VALUE;
            int bestRange = 99;
            for (int i = 0; i < 16; i++) {
                double a = r.nextDouble() * Math.PI * 2, dd = i == 0 ? 0 : 6 + r.nextDouble() * 22;
                int x = sx + (int) Math.round(Math.cos(a) * dd), z = sz + (int) Math.round(Math.sin(a) * dd);
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                boolean ok = true;
                for (int[] o : new int[][]{{0, 0}, {8, 0}, {-8, 0}, {0, 8}, {0, -8}, {6, 6}, {-6, 6}, {6, -6}, {-6, -6}}) {
                    int g = dry(x + o[0], z + o[1]);
                    if (g == Integer.MIN_VALUE) {
                        ok = false;
                        break;
                    }
                    lo = Math.min(lo, g);
                    hi = Math.max(hi, g);
                }
                if (!ok) continue;
                double score = hi - lo + 0.04 * dd;
                if (score < best) {
                    best = score;
                    bestRange = hi - lo;
                    hx = x;
                    hz = z;
                    hy = probe.ground(x, z);
                }
            }
            return bestRange <= 6;
        }

        /** The ground at (x, z) where a ruin may stand there, else {@link Integer#MIN_VALUE}. */
        int dry(int x, int z) {
            if (probe.land(x, z) < 0) return Integer.MIN_VALUE;
            int g = probe.ground(x, z);
            return g < probe.seaLevel() - 1 ? Integer.MIN_VALUE : g;
        }

        // ------------------------------------------------------------------------------------------- the ruins

        /**
         * Places a ruin of a kind: the centrepiece at the heart (or near it), anything else a short way from a ruin placed
         * before it, the broken walls from the bigger ruins so they gather round the centre. A buried room it cannot
         * find room for is given up after two thirds of the tries, the ruin kept; a ruin with no room left is left out.
         */
        void place(Kind kind, int flags, int index, boolean tall) {
            long sseed = Hashing.mix(seed, 0x52554e53L, index, kind.ordinal());
            boolean centre = (flags & CENTRE) != 0;
            int tries = 48;
            for (int t = 0; t < tries; t++) {
                if (t == tries * 2 / 3) flags &= ~CRYPT;
                int turn = r.nextInt(4);
                RuinShapes.Design dz = RuinShapes.design(kind, sseed, turn, flags, tall);
                int px, pz;
                double a = r.nextDouble() * Math.PI * 2, u = r.nextDouble();
                if (centre || sites.isEmpty()) {
                    double dd = t == 0 ? 0 : u * Math.min(16, 4 + t);
                    px = hx + (int) Math.round(Math.cos(a) * dd);
                    pz = hz + (int) Math.round(Math.sin(a) * dd);
                } else {
                    Site anchor = anchor(kind.tier);
                    double size = (Math.max(dz.w, dz.d) + Math.max(anchor.w, anchor.d)) * 0.5;
                    double dd = Math.max(s.nearMin() + u * (s.nearMax() - s.nearMin()), size * 0.75);
                    px = anchor.cx() + (int) Math.round(Math.cos(a) * dd);
                    pz = anchor.cz() + (int) Math.round(Math.sin(a) * dd);
                }
                if (kind == Kind.STEPS) {
                    // steps climb the slope: turned so they climb uphill (the design climbs south), on land that slopes
                    int gx = probe.ground(px + 4, pz) - probe.ground(px - 4, pz), gz = probe.ground(px, pz + 4) - probe.ground(px, pz - 4);
                    if (Math.max(Math.abs(gx), Math.abs(gz)) < 2) continue;
                    int up = Math.abs(gx) > Math.abs(gz) ? (gx > 0 ? 3 : 1) : (gz > 0 ? 0 : 2);
                    if (up != turn) dz = RuinShapes.design(kind, sseed, turn = up, flags, tall);
                }
                Site site = new Site(kind, sseed, turn, tall);
                site.flags = flags;
                site.w = dz.w;
                site.d = dz.d;
                site.x0 = px - dz.w / 2;
                site.z0 = pz - dz.d / 2;
                if (fits(site, dz)) {
                    sites.add(site);
                    return;
                }
            }
        }

        /** A ruin to place the next one from: for broken walls and shells one of the walls or shells where there are any. */
        Site anchor(Tier tier) {
            List<Site> pool = new ArrayList<>();
            if (tier != Tier.TRACE) for (Site o : sites) if (o.kind.tier != Tier.TRACE) pool.add(o);
            if (pool.isEmpty()) pool = sites;
            return pool.get(r.nextInt(pool.size()));
        }

        /**
         * Whether a ruin fits where it was put: in reach, clear of the others, on dry land of the ruins' biomes, level
         * enough for its kind, over no cave open to the sky; with its buried room under level, solid ground. Sets its
         * base, look and ground range where it does.
         */
        boolean fits(Site site, RuinShapes.Design dz) {
            int cx = site.cx(), cz = site.cz();
            int half = Math.max(site.w, site.d) / 2;
            if (!sites.isEmpty() && Math.hypot(cx - hx, cz - hz) > s.radius() - half) return false;
            if (site.x0 < sx - REACH || site.x1() > sx + REACH || site.z0 < sz - REACH || site.z1() > sz + REACH) return false;
            int gap = site.kind.tier == Tier.TRACE ? 2 : 3;
            for (Site o : sites) if (site.overlaps(o, gap)) return false;
            if (!roads.isEmpty() && !clearOfRoads(site)) return false;
            return groundFits(site, dz);
        }

        /**
         * Whether the land under a ruin takes it: dry land of the ruins' biomes, level enough for its kind, over no cave
         * open to the sky; with its buried room under level, solid ground. Sets its base, look and ground range where it does.
         */
        boolean groundFits(Site site, RuinShapes.Design dz) {
            int cx = site.cx(), cz = site.cz();
            // the ground under it: nine points, a block in from its edges
            int[] xs = {site.x0 + 1, cx, site.x1() - 1}, zs = {site.z0 + 1, cz, site.z1() - 1};
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE, sum = 0;
            for (int x : xs)
                for (int z : zs) {
                    int g = dry(x, z);
                    if (g == Integer.MIN_VALUE) return false;
                    lo = Math.min(lo, g);
                    hi = Math.max(hi, g);
                    sum += g;
                }
            int limit = site.kind == Kind.STEPS ? 6 : site.kind.tier == Tier.TRACE ? 4 : 3;
            if (hi - lo > limit) return false;
            // a few blocks short of any way into the caves (0.45.9)
            if (!RimGap.clear(probe::opening, site.x0, site.z0, site.x1(), site.z1())) return false;
            // no cave open to the sky under it (a sinkhole's pit, a ravine, a cave's mouth)
            for (int[] q : new int[][]{{cx, cz}, {xs[0], zs[0]}, {xs[2], zs[0]}, {xs[0], zs[2]}, {xs[2], zs[2]}}) {
                int g = probe.ground(q[0], q[1]);
                if (!probe.solid(q[0], g - 1, q[1]) || !probe.solid(q[0], g - 3, q[1])) return false;
            }
            // steps start at the foot of their slope; walls and shells sit a block down now and then
            int base = site.kind == Kind.STEPS ? lo : (int) Math.round(sum / 9.0);
            if (site.kind.tier != Tier.TRACE && r.nextDouble() < 0.3) base--;
            if (site.has(CRYPT) && !cryptFits(site, dz, base)) return false;
            site.base = base;
            site.groundMin = lo;
            site.groundMax = hi;
            site.look = probe.land(cx, cz);
            return true;
        }

        /** The buried room's ground: within a block of the base over all of it, and solid rock round and under the room. */
        boolean cryptFits(Site site, RuinShapes.Design dz, int base) {
            int[] c = dz.crypt;
            if (c == null) return true;
            for (int x = c[0]; x <= c[2]; x += Math.max(1, (c[2] - c[0]) / 2))
                for (int z = c[1]; z <= c[3]; z += Math.max(1, (c[3] - c[1]) / 3)) {
                    int wx = site.x0 + x, wz = site.z0 + z;
                    int g = probe.ground(wx, wz);
                    if (g < base - 1 || g > base + 1) return false;
                    if (!probe.solid(wx, base - 3, wz) || !probe.solid(wx, base + RuinShapes.CRYPT_FLOOR - 1, wz)) return false;
                }
            return true;
        }

        // ------------------------------------------------------------------------------------------- what they hold

        /**
         * The pocket's chest (four pockets in five), in its buried room where it has one, else in a ruin that can hold
         * one (the walls and shells three times as likely as the traces); one pocket in four of those a second.
         */
        void chests() {
            if (r.nextDouble() >= s.chestChance()) return;
            Site first = null;
            for (Site o : sites) if (o.has(CRYPT)) first = o;
            if (first == null) first = chestSite(null);
            if (first == null) return;
            first.flags |= CHEST;
            if (r.nextDouble() < s.secondChestChance()) {
                Site second = chestSite(first);
                if (second != null) second.flags |= CHEST;
            }
        }

        Site chestSite(Site not) {
            int total = 0;
            for (Site o : sites) if (o != not && o.kind.holdsChest() && !o.has(CRYPT)) total += o.kind.tier == Tier.TRACE ? 1 : 3;
            if (total == 0) return null;
            int x = r.nextInt(total);
            for (Site o : sites) {
                if (o == not || !o.kind.holdsChest() || o.has(CRYPT)) continue;
                if ((x -= o.kind.tier == Tier.TRACE ? 1 : 3) < 0) return o;
            }
            return null;
        }

        /** The glyph stones: the centrepiece's carving (or another carved ruin's without one), and half the time one more. */
        void glyphs() {
            if (!s.glyphs()) return;
            Site first = null;
            for (Site o : sites) if (o.has(CENTRE) && o.kind.carved()) first = o;
            List<Site> carved = new ArrayList<>();
            for (Site o : sites) if (o.kind.carved() && o != first) carved.add(o);
            if (first == null && !carved.isEmpty()) first = carved.remove(r.nextInt(carved.size()));
            if (first == null) return;
            first.flags |= GLYPH;
            if (!carved.isEmpty() && r.nextDouble() < 0.5) carved.get(r.nextInt(carved.size())).flags |= GLYPH;
        }

        // ------------------------------------------------------------------------------------------- the paths

        /**
         * Faint paths between the ruins: the shortest tree joining them all, each of its links up to 48 blocks long that
         * crosses no other ruin and stays on dry, gentle land, three in four of those kept.
         */
        void paths() {
            List<Site> ruins = new ArrayList<>(sites);
            int n = ruins.size();
            if (n < 2) return;
            boolean[] in = new boolean[n];
            double[] dist = new double[n];
            int[] from = new int[n];
            java.util.Arrays.fill(dist, Double.MAX_VALUE);
            dist[0] = 0;
            from[0] = -1;
            List<int[]> links = new ArrayList<>();
            for (int k = 0; k < n; k++) {
                int best = -1;
                for (int i = 0; i < n; i++) if (!in[i] && (best < 0 || dist[i] < dist[best])) best = i;
                in[best] = true;
                if (from[best] >= 0) links.add(new int[]{from[best], best});
                for (int i = 0; i < n; i++) {
                    if (in[i]) continue;
                    double dd = Math.hypot(ruins.get(i).cx() - ruins.get(best).cx(), ruins.get(i).cz() - ruins.get(best).cz());
                    if (dd < dist[i]) {
                        dist[i] = dd;
                        from[i] = best;
                    }
                }
            }
            int index = 0;
            for (int[] l : links) {
                Site a = ruins.get(l[0]), b = ruins.get(l[1]);
                boolean keep = r.nextDouble() < 0.75;
                int width = r.nextDouble() < 0.35 ? 2 : 1;
                if (!keep) continue;
                Site p = path(a, b, width, index++);
                if (p != null) sites.add(p);
            }
        }

        /** The path between two ruins, from a block outside the one to a block outside the other; null where it may not run. */
        Site path(Site a, Site b, int width, int index) {
            double ax = a.cx() + 0.5, az = a.cz() + 0.5, bx = b.cx() + 0.5, bz = b.cz() + 0.5;
            double len = Math.hypot(bx - ax, bz - az);
            if (len > 48 || len < 1) return null;
            double dx = (bx - ax) / len, dz = (bz - az) / len;
            double t0 = 0, t1 = len;
            while (t0 < len && a.inside(ax + dx * t0, az + dz * t0, 1)) t0 += 0.5;
            while (t1 > t0 && b.inside(ax + dx * t1, az + dz * t1, 1)) t1 -= 0.5;
            if (t1 - t0 < 4) return null;
            int prev = Integer.MIN_VALUE;
            for (double t = t0; t <= t1; t += 1) {
                double x = ax + dx * t, z = az + dz * t;
                for (Site o : sites) if (o != a && o != b && o.inside(x, z, 1 + width)) return null;
                if (((int) (t - t0)) % 4 != 0) continue;
                int g = dry((int) Math.floor(x), (int) Math.floor(z));
                if (g == Integer.MIN_VALUE || prev != Integer.MIN_VALUE && Math.abs(g - prev) > 3) return null;
                prev = g;
            }
            Site p = new Site(Kind.PATH, Hashing.mix(seed, 0x50415448L, index, 0), 0, false);
            p.ax = (int) Math.floor(ax + dx * t0);
            p.az = (int) Math.floor(az + dz * t0);
            p.bx = (int) Math.floor(ax + dx * t1);
            p.bz = (int) Math.floor(az + dz * t1);
            p.width = width;
            p.x0 = Math.min(p.ax, p.bx) - 3;
            p.z0 = Math.min(p.az, p.bz) - 3;
            p.w = Math.abs(p.bx - p.ax) + 7;
            p.d = Math.abs(p.bz - p.az) + 7;
            int mx = (p.ax + p.bx) / 2, mz = (p.az + p.bz) / 2;
            p.look = Math.max(0, probe.land(mx, mz));
            p.base = probe.ground(mx, mz);
            p.groundMin = Math.min(probe.ground(p.ax, p.az), probe.ground(p.bx, p.bz));
            p.groundMax = Math.max(probe.ground(p.ax, p.az), probe.ground(p.bx, p.bz));
            return p;
        }

        // ------------------------------------------------------------------------------------------- the roads

        /** Each road's meeting point, where its two halves meet: found from the land alone, before any ruin is placed. */
        final List<int[]> meets = new ArrayList<>();
        /** Where a road may run, as the land answers it: kept, since routing asks the same points again and again. */
        final java.util.Map<Long, Integer> lands = new java.util.HashMap<>();

        /**
         * The roads' meeting points: halfway between the two towns' middles, or the nearest dry land round it. Both towns
         * of a road find the same one, since they ask the same land the same way.
         */
        void meets() {
            for (RoadEnd e : roads) {
                int mx = Math.floorDiv(sx + e.toX(), 2), mz = Math.floorDiv(sz + e.toZ(), 2);
                meets.add(RuinRoads.meeting(mx, mz, e.seed(), this::land, sx, sz, e.toX(), e.toZ(), ROAD_REACH - 6));
            }
        }

        /**
         * Whether a ruin of the town keeps to its own side of its roads: 20 blocks clear of each meeting point and 16 short
         * of the line halfway to the next town, so the next town's half of the road finds none of this town's ruins.
         */
        boolean clearOfRoads(Site site) {
            double half = Math.max(site.w, site.d) * 0.5;
            for (int i = 0; i < roads.size(); i++) {
                RoadEnd e = roads.get(i);
                int[] m = meets.get(i);
                if (Math.hypot(site.cx() - m[0], site.cz() - m[1]) < 20 + half) return false;
                double len = Math.hypot(e.toX() - sx, e.toZ() - sz);
                if (len < 1) continue;
                double t = ((site.cx() - sx) * (double) (e.toX() - sx) + (site.cz() - sz) * (double) (e.toZ() - sz)) / len;
                if (t + half > len / 2 - 16) return false;
            }
            return true;
        }

        /** The ground where a road may run, from the land alone: dry land of the ruins' biomes over no cave open to the sky. */
        int land(int x, int z) {
            long k = (long) x << 32 | (z & 0xffffffffL);
            Integer v = lands.get(k);
            if (v != null) return v;
            int g = dry(x, z);
            if (g != Integer.MIN_VALUE && (probe.opening(x, z) < ROAD_GAP || !probe.solid(x, g - 1, z) || !probe.solid(x, g - 3, z))) g = Integer.MIN_VALUE;
            lands.put(k, g);
            return g;
        }

        /** The ground where this town's half of a road may run: as {@link #land}, inside the town's reach and clear of its ruins. */
        int way(int x, int z) {
            if (Math.abs(x - sx) > ROAD_REACH - 4 || Math.abs(z - sz) > ROAD_REACH - 4) return Integer.MIN_VALUE;
            for (Site o : sites) if (!o.kind.way() && o.inside(x, z, 2)) return Integer.MIN_VALUE;
            return land(x, z);
        }

        /**
         * The town's half of a road: from just outside its ruin nearest the meeting point, the cheapest way over the land
         * to the meeting point (or as near as it gets, where water or cliffs cut it), straightened and set swaying; cut
         * into pieces about twelve blocks long, about one in eight of them gone, and remains beside it now and then.
         */
        void road(int i) {
            RoadEnd e = roads.get(i);
            int[] meet = meets.get(i);
            Site gate = null;
            for (Site o : sites)
                if (!o.kind.way() && !o.has(WAYSIDE) && (gate == null || dist(o, meet) < dist(gate, meet))) gate = o;
            if (gate == null) return;
            int[] start = leave(gate, meet);
            if (start == null) return;
            int box = ROAD_REACH - 4;
            List<int[]> pts = RuinRoads.route(start[0], start[1], meet[0], meet[1], this::way, sx - box, sz - box, sx + box, sz + box);
            if (pts == null || pts.size() < 2) return;
            int[] last = pts.get(pts.size() - 1);
            boolean reached = last[0] == meet[0] && last[1] == meet[1];
            pts = RuinRoads.straighten(pts, this::way, 40);
            pts = RuinRoads.sway(pts, Hashing.mix(e.seed(), sx, sz, 0x53574159L), ROAD_SWAY, this::way);
            if (RuinRoads.length(pts) < 16) return;
            boolean lost = false;
            for (int k = 0; k + 1 < pts.size(); k++) {
                boolean end = k == 0 || k + 2 == pts.size();
                if (!end && !lost && r.nextDouble() < ROAD_LOST) {
                    lost = true;
                    continue;
                }
                lost = false;
                sites.add(roadPiece(pts.get(k), pts.get(k + 1), i, k));
            }
            wayside(pts, reached, i);
        }

        static double dist(Site s, int[] p) { return Math.hypot(s.cx() - p[0], s.cz() - p[1]); }

        /** Where a road leaves a ruin toward a point: the first block a road may take 3 or more outside its footprint, turning aside where it must. */
        int[] leave(Site gate, int[] to) {
            double ox = gate.cx() + 0.5, oz = gate.cz() + 0.5;
            double base = Math.atan2(to[1] - oz, to[0] - ox);
            for (int k = 0; k < 9; k++) {
                double a = base + ((k + 1) / 2) * (Math.PI / 9) * (k % 2 == 1 ? 1 : -1);
                double dx = Math.cos(a), dz = Math.sin(a);
                double t = 0;
                while (t < 64 && gate.inside(ox + dx * t, oz + dz * t, 3)) t += 1;
                for (int extra = 0; extra <= 6; extra += 2) {
                    int x = (int) Math.floor(ox + dx * (t + extra)), z = (int) Math.floor(oz + dz * (t + extra));
                    if (way(x, z) != Integer.MIN_VALUE) return new int[]{x, z};
                }
            }
            return null;
        }

        /** One piece of a road, from a to b, three blocks wide; its ground range sampled along it. */
        Site roadPiece(int[] a, int[] b, int road, int k) {
            Site p = new Site(Kind.ROAD, Hashing.mix(seed, 0x524F4144L, road, k), 0, false);
            p.ax = a[0];
            p.az = a[1];
            p.bx = b[0];
            p.bz = b[1];
            p.width = 3;
            p.x0 = Math.min(a[0], b[0]) - 3;
            p.z0 = Math.min(a[1], b[1]) - 3;
            p.w = Math.abs(b[0] - a[0]) + 7;
            p.d = Math.abs(b[1] - a[1]) + 7;
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            int steps = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 2));
            for (int q = 0; q <= steps; q++) {
                double t = q / (double) steps;
                int g = probe.ground((int) Math.round(a[0] + (b[0] - a[0]) * t), (int) Math.round(a[1] + (b[1] - a[1]) * t));
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
            }
            int mx = Math.floorDiv(a[0] + b[0], 2), mz = Math.floorDiv(a[1] + b[1], 2);
            p.look = Math.max(0, probe.land(mx, mz));
            p.base = probe.ground(mx, mz);
            p.groundMin = lo;
            p.groundMax = hi;
            return p;
        }

        /**
         * The remains beside a road: one every 34 to 58 blocks along it from about 22 out of town, none in its last 16
         * before the meeting point (the next town's half has its own). Each stands on whichever side of the road has room
         * for it, the long ones lying along the road.
         */
        void wayside(List<int[]> pts, boolean reached, int road) {
            double len = RuinRoads.length(pts), stop = len - (reached ? 16 : 6);
            int index = 0;
            for (double t = WAYSIDE_FIRST + r.nextInt(12); t <= stop; t += between(WAYSIDE_MIN, WAYSIDE_MAX)) {
                Kind kind = waysideKind();
                long sseed = Hashing.mix(seed, 0x57415953L, road, index++);
                int flags = WAYSIDE | (kind == Kind.MILESTONE && r.nextDouble() < 0.25 ? GLYPH : 0);
                int side = r.nextBoolean() ? 1 : -1;
                for (int tries = 0; tries < 6; tries++) {
                    double[] at = RuinRoads.along(pts, Math.min(stop, t + (tries / 2) * 4.0));
                    int s = tries % 2 == 0 ? side : -side;
                    // the long ones along the road three times in four, the rest any way
                    boolean eastWest = Math.abs(at[2]) >= Math.abs(at[3]);
                    int turn = r.nextInt(4);
                    if (kind != Kind.MILESTONE && r.nextDouble() < 0.75) turn = (eastWest ? 0 : 1) + 2 * r.nextInt(2);
                    RuinShapes.Design dz = RuinShapes.design(kind, sseed, turn, flags, false);
                    double across = Math.abs(at[3]) * dz.w + Math.abs(at[2]) * dz.d;
                    // a milestone right at the road's edge, the rest a block or a few off it
                    double off = RuinRoads.HALF_WIDTH + across / 2 + (kind == Kind.MILESTONE ? 0 : 1 + r.nextInt(4));
                    double px = at[0] + 0.5 - at[3] * off * s, pz = at[1] + 0.5 + at[2] * off * s;
                    Site site = new Site(kind, sseed, turn, false);
                    site.flags = flags;
                    site.w = dz.w;
                    site.d = dz.d;
                    site.x0 = (int) Math.floor(px) - dz.w / 2;
                    site.z0 = (int) Math.floor(pz) - dz.d / 2;
                    if (waysideFits(site, dz, pts)) {
                        sites.add(site);
                        break;
                    }
                }
            }
        }

        /** A wayside ruin: a milestone four times in ten, else a fallen column, a heap of stones, stumps, a wall's line, a plinth or a well. */
        Kind waysideKind() {
            double u = r.nextDouble();
            return u < 0.4 ? Kind.MILESTONE : u < 0.55 ? Kind.FALLEN_COLUMN : u < 0.7 ? Kind.RUBBLE : u < 0.8 ? Kind.STUMPS
                    : u < 0.9 ? Kind.WALL_LINE : u < 0.95 ? Kind.PLINTH : Kind.WELL;
        }

        /**
         * Whether a wayside ruin fits: in the town's reach, clear of its ruins, off its roads and paths (a milestone right
         * at the road's edge, the rest a block off it), on ground that takes it.
         */
        boolean waysideFits(Site site, RuinShapes.Design dz, List<int[]> pts) {
            if (site.x0 < sx - ROAD_REACH || site.x1() > sx + ROAD_REACH || site.z0 < sz - ROAD_REACH || site.z1() > sz + ROAD_REACH) return false;
            double gap = site.kind == Kind.MILESTONE ? 0 : 1;
            double road = RuinRoads.HALF_WIDTH - 0.5 + gap, path = 1.05 + 1.2 - 0.5 + gap;
            for (Site o : sites) {
                if (o.kind.way()) {
                    if (rectToSegment(site, o.ax + 0.5, o.az + 0.5, o.bx + 0.5, o.bz + 0.5) < (o.kind == Kind.ROAD ? road : path)) return false;
                } else if (site.overlaps(o, 3)) return false;
            }
            // the road's lost pieces too: the remains stand by the road whether or not its stones are left
            for (int k = 0; k + 1 < pts.size(); k++) {
                int[] a = pts.get(k), b = pts.get(k + 1);
                if (rectToSegment(site, a[0] + 0.5, a[1] + 0.5, b[0] + 0.5, b[1] + 0.5) < road) return false;
            }
            return groundFits(site, dz);
        }

        /** The distance from a ruin's footprint (its blocks as a rectangle) to a segment; 0 where they meet. */
        static double rectToSegment(Site s, double ax, double az, double bx, double bz) {
            double x0 = s.x0, z0 = s.z0, x1 = s.x1() + 1, z1 = s.z1() + 1;
            if (in(ax, az, x0, z0, x1, z1) || in(bx, bz, x0, z0, x1, z1)) return 0;
            double[][] corners = {{x0, z0}, {x1, z0}, {x1, z1}, {x0, z1}};
            for (int i = 0; i < 4; i++) {
                double[] p = corners[i], q = corners[(i + 1) % 4];
                if (RuinTowns.cross(ax, az, bx, bz, p[0], p[1], q[0], q[1])) return 0;
            }
            double d = Math.min(toRect(ax, az, x0, z0, x1, z1), toRect(bx, bz, x0, z0, x1, z1));
            for (double[] p : corners) d = Math.min(d, RuinTowns.toSegment(p[0], p[1], ax, az, bx, bz));
            return d;
        }

        private static boolean in(double x, double z, double x0, double z0, double x1, double z1) {
            return x >= x0 && x <= x1 && z >= z0 && z <= z1;
        }

        private static double toRect(double x, double z, double x0, double z0, double x1, double z1) {
            double dx = Math.max(Math.max(x0 - x, 0), x - x1), dz = Math.max(Math.max(z0 - z, 0), z - z1);
            return Math.hypot(dx, dz);
        }
    }
}
