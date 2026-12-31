package com.explorationremix.world.terrain;

/**
 * The Upper Caves grown from noise (0.13, Taran's pick of 2026-11-11: all four characters, layered by depth), carved
 * into the pack's own caves above its old floor in place of the planned entrances ({@link Entrances}) and set pieces
 * ({@link Upper}). Nothing here is placed piece by piece: every shape is a function of world coordinates, and the
 * pack's caves (Tectonic's) stay underneath as the base.
 * <ul>
 *     <li><b>Root warrens</b>, 5 to 45 blocks under the ground everywhere: two rolling sheets of tunnels along the zero
 *     lines of two crossing 2D fields per sheet, so they loop and fork but never end blind; the top one just under the
 *     soil, the lower one deeper. They swell into root chambers, roots hang from their ceilings under trees, and pools
 *     lie in the chambers' floors. Under forests the top sheet rises to the ground in places (the mouths: rooty under
 *     warm forests, snowed in under cold ones), and here and there it dips down to the lower sheet (the links). They are
 *     carved into the ground's own rock (see {@code DeepSurfaceRules.HostRule}); only their floors are dressed: the
 *     Root Vaults' under forests, the karst's under plains, sand under deserts.</li>
 *     <li><b>Rifts</b>, deep down at the bottom of the Upper Caves, close to the Blue Reaches (Taran, 2026-11-12): tall
 *     cracks along the zero lines of two slow 2D fields, about 10 across and 35 tall (half 0.13's size), their floors
 *     about {@link #RIFT_FLOOR} over the old floor, their walls stepping back in ledges every six blocks, a stream sunk
 *     into the floor's flat stretches (each held by a dry lip where the floor steps down), and springs high on the walls
 *     whose water falls into it. They never reach the ground, and they pinch shut short of the den gates' works
 *     ({@link Dens}), whose own rifts go on down into the Blue Reaches ({@code Terrain.denRift}); but from behind each
 *     Mossback den a crack of the same kind runs on to the nearest of them (0.27.4, {@link DenLink}), so walking a rift
 *     can lead to a den and the way down. The Silver Fern Rift's look.</li>
 *     <li><b>Halls</b>, about 60 to 85 blocks down: wide caverns where a slow field rises over its threshold, floors in
 *     three-block terraces with pools sunk into them, stalactites (icicles under cold ground) and stalagmites; here and
 *     there a chimney rises from the ceiling to a tunnel of the lower warren sheet. The Ivory Root Cavern's look.</li>
 *     <li><b>Sinkholes</b> under plains, sandy hollows under deserts and badlands: ragged pits where a 2D field peaks
 *     beside a tunnel of the lower warren sheet, wider under their rims, dropping into a chamber with a lake at its foot
 *     that opens onto the tunnel.</li>
 *     <li><b>Caves in the cliffs</b> of the mountains and <b>pools</b> in the swamps (0.45.9), the ways in of the lands that had
 *     none, each planned whole for its square of the land ({@link CliffCaves}, {@link SwampPools}). They end at a tunnel of the
 *     warrens and in a room of theirs.</li>
 * </ul>
 * One slow field leans each region towards rifts or halls. Each shape has its own switch, the last two that of the warrens they lead to.
 *
 * <p>Still water (pools, the rifts' streams, the sinkholes' lakes) only lies where the rock round it holds it: every
 * block beside it and under it is rock to every shape ({@link #holds}), and the pack's caves and the canyons may not
 * open that rim ({@link #rim}). The pack's own water next to the shapes' open space turns to rock instead of standing
 * as a wall (see {@code NoiseBasedAquiferMixin}). Only the springs flow.
 *
 * <p>Where the shapes meet the pack's own caves ({@link Pack}, Tectonic's) through rock {@link #SEAM} blocks thick or
 * less, one over the other, that rock falls away and the two open into one cave (Taran, 2026-11-17: "merge into one
 * cave"); see {@link #seam}. Still water lies only where the pack's caves leave the rock round it whole
 * ({@link #packHolds}), and the roots, icicles, stalactites and stalagmites only where they keep thick rock over (or
 * under) them ({@link #anchored}), so nothing is left on a crust over the pack's caves.
 *
 * <p>Tectonic's underground rivers ({@link RiverField}) keep their water whole: under a river's water line every shape
 * closes {@link #RIVER_KEEP} blocks short of the river, its end rounded off, so no tube of air runs through the water and
 * none of it turns to stone; over the water line the shapes open into the river's air, so they give ways into it, and
 * the thin rock between a shape and the river's air falls away as it does by the pack's other caves. No pool, spring,
 * root or stalactite of ours, nor any biome of the shapes, reaches into a river (Taran, 2026-12-01: "fix this mod's
 * caves overlapping with Tectonic's river caves", and on the card "Open into it above the water"). See
 * {@link #keepOffRivers}.
 *
 * <p>The Root Vaults' tunnels (the warrens) keep off the sea (Taran, 2026-12-01: "Remove the empty rootvaults underneath
 * oceans"; since 0.14.3 they had run on under the sea floor bare, with no Root Vaults there): both fields of each sheet
 * climb toward the sea ({@link #SEA_FAR}), gently at first, so their zero lines, and the tunnels along them, bend round
 * and come back where the climb meets each field's own depth: the network frays out over the last 70 or so blocks
 * before the shore in loops of its own kind, most of its lines turning 30 to 65 blocks out and none nearer than about 20.
 * None runs under an ocean or a beach and none ends blind, as a cut would leave them. See {@link #keepOffSeas}.
 *
 * <p>All of it is a pure function of the seed, the surface ({@link Overhead}) and the pack's density: safe on any
 * thread, the same on every call. Everything a column needs that does not depend on y is computed once per column and
 * cached per thread, and so is what the merge asks at each height.
 */
public final class UpperShapes {
    public static final int WARRENS = 0, RIFTS = 1, HALLS = 2, SINKHOLES = 3, CLIFFS = 4, POOLS = 5;
    public static final String[] NAMES = {"warrens", "rifts", "halls", "sinkholes", "cliffs", "pools"};
    /** What {@link #fluid} puts in an open block: air, still water, or a spring's water (which flows). */
    public static final int AIR = 0, WATER = 1, SPRING = 2;
    /** Signed distance returned where nothing is near. */
    public static final double SOLID = 64;
    /**
     * How far a rift's open space reaches from its crack's middle line, per unit of its scale: its widest half width
     * (with the ledges) and the roughness, so no rift block lies further out.
     */
    static final double RIFT_REACH = 7.5;
    /** A rift's half width at its floor and top, and how much the middle of its height adds (per unit of its scale). */
    static final double RIFT_EDGE = 1.3, RIFT_BELLY = 3.7;
    /**
     * A rift's floor lies about this far over the pack's old floor (give or take 8, never under {@link #RIFT_FLOOR_MIN}),
     * and its top about {@link #RIFT_HEIGHT} over its floor (give or take 7, and at least 24 under the ground): the rifts
     * lie at the bottom of the Upper Caves, close to the Blue Reaches (Taran, 2026-11-12).
     */
    static final double RIFT_FLOOR = 8, RIFT_FLOOR_MIN = 4, RIFT_HEIGHT = 35;
    /**
     * A rift pinches shut short of the den gates' works above the old floor (their landings, rifts and ramps, which lie
     * as deep): its crack narrows from {@link #RIFT_KEEP} + {@link #RIFT_EASE} across the ground from the nearest of them
     * and is shut by {@link #RIFT_KEEP}, past both reaches and a wall of rock between.
     */
    static final double RIFT_KEEP = 30, RIFT_EASE = 18;
    /**
     * The cracks run on in a web under all of the Upper Caves. A slow field cuts the web into separate rifts (Taran,
     * 2026-11-17: "not quite as long so that they don't take up so much of the Upper Caves"): where the field, over
     * {@link #RIFT_CUT_SCALE} blocks, falls under {@link #RIFT_CUT} the crack pinches shut, narrowing over
     * {@link #RIFT_CUT_EASE} of the field as it does short of the den gates. Measured over 3,200 blocks square: the rifts
     * keep about half the ground they had, in separate rifts, half of them under 150 blocks across and nine in ten under
     * 470, where the web ran on across it all.
     */
    static final double RIFT_CUT_SCALE = 220, RIFT_CUT = -0.05, RIFT_CUT_EASE = 0.15;
    /**
     * The den links (0.27.4, Taran, 2026-11-30: "have the mossback den connect to silver fern rifts"): from behind each
     * Mossback den a crack of the rifts' own kind runs on to the nearest rift whose crack is open at full width, looked
     * for from {@link #LINK_MIN} to {@link #LINK_REACH} blocks across from the den's middle on a {@link #LINK_STEP}-block
     * grid ({@link DenLink}).
     */
    static final double LINK_REACH = 220, LINK_MIN = 36;
    static final int LINK_STEP = 6;
    /**
     * A den link keeps this far across from every other den's works (their ledges, rifts and ramps) and from its own den's
     * ramp past the ledge; from its own den's rift where that runs on ahead of the den, down to the Blue Reaches, it keeps
     * {@link #LINK_KEEP_OWN}; and once off its den's ledge it never comes back within {@link #LINK_LEDGE_KEEP} of its rim.
     */
    static final double LINK_KEEP = 22, LINK_KEEP_OWN = 16, LINK_LEDGE_KEEP = 4;
    /** How many of the nearest rifts a den's link tries, nearest first, until one can be reached. */
    private static final int LINK_TRIES = 24;
    /**
     * Rock this thick or thinner between the shapes' open space and the pack's caves, one over the other, falls away
     * (see {@link #seam}): about 3 blocks (Taran, 2026-11-17).
     */
    public static final int SEAM = 3;
    /** What {@link #seamKind} says of a block: no seam, our floor over the pack's cave, or the pack's floor over our ceiling. */
    public static final int NO_SEAM = 0, OVER_PACK = 1, UNDER_PACK = 2;
    /** The carve in a seam's rock once it falls away. */
    private static final double SEAM_OPEN = -0.5;
    /**
     * Only rock the shapes' distance puts closer than this to their open space can be a seam (the distance runs a little
     * short of the true one in places, so this leaves room over {@link #SEAM}).
     */
    private static final double SEAM_GATE = SEAM + 4;
    /** What a block is to the merge: rock to both, open in a shape, open in the pack's caves, or what stops a seam. */
    private static final int ROCK = 0, OURS = 1, PACK_OPEN = 2, STOP = 3;
    /**
     * Under a river's water line ({@link RiverField#waterTop}), the rock every shape leaves between itself and Tectonic's
     * rivers ({@link RiverField}): its open space closes this many blocks short of a river's, so the river keeps its water
     * and its pillars, and the rock between is thicker than a {@link #SEAM}, so it never falls away. Over the water line
     * the shapes may open into the river's air.
     */
    public static final double RIVER_KEEP = 4;
    /** How far round a shape's end where it closes short of a river is rounded off (a dome, not a cut). */
    static final double RIVER_SOFT = 4;
    /** No still water, spring or formation of ours within this of a river: they stay inside the open space it keeps. */
    static final double RIVER_DRY = RIVER_KEEP + RIVER_SOFT;
    /** The shapes' biomes stop this far from a river, so its walls keep the pack's look (a biome cell reaches 3.5 blocks). */
    static final double RIVER_BIOME = 5;
    /**
     * The warrens keep off the sea (see the class notes): both fields of each sheet climb toward it ({@link #seaClimb}),
     * from {@link #SEA_FAR} blocks out ({@link #seaDist}) by {@link #SEA_EASE_BIAS} to {@link #SEA_EASE}, about as steeply
     * as the fields themselves slope (a steeper climb bends every line the same way and strings them into one tunnel along
     * the shore), and then from {@link #SEA_STEEP} on, steeply, to {@link #SEA_BIAS} at {@link #SEA_NEAR} (more than either
     * field ever reaches), so no zero line, and no tunnel, comes nearer than SEA_NEAR. A field's lines bend round where the
     * climb meets its own depth: where the field lies shallow far out, where it lies deep near (it lies under 0.16 deep
     * over half the ground, over 0.5 on one part in a hundred, never over 0.75). Lines bend, they are never cut, so the
     * tunnels still loop.
     */
    public static final double SEA_FAR = 70, SEA_EASE = 24, SEA_EASE_BIAS = 0.5, SEA_STEEP = 26, SEA_NEAR = 12, SEA_BIAS = 1.5;
    /**
     * Past the bend, the warrens' open space is shut this far from the nearest block of the sea (a room wider than the
     * margin the bend leaves), rounded off over {@link #SEA_SOFT}: the rock under a shore stays whole.
     */
    public static final double SEA_KEEP = 4, SEA_SOFT = 4;
    /** How far the sea is looked for round a 4x4 cell, in cells: past {@link #SEA_FAR} and the cells' blend. */
    private static final int SEA_REACH = 20;
    /** The sea's distance where none lies in reach (blocks). */
    public static final float SEA_NONE = 4 * (SEA_REACH + 1);

    /** What a formation block is made of (see {@link #formation}). */
    public static final int ROOT = 1, ICICLE = 2, STALACTITE = 3, STALAGMITE = 4, DRIP = 5;
    /** The biome of a rift or hall (see {@link #piece}). */
    public static final int PIECE_RIFT = 1, PIECE_HALL = 2, PIECE_COLD_HALL = 3;

    /** Scale Java's noise to the spread of the round-1 previews' noise (values 2D and 3D). */
    public static final double K2 = 1.381, K3 = 1.143;
    /**
     * Where each warren sheet lies under the ground (its middle), and how far it rolls up and down. The top sheet keeps
     * close under the soil (0.14, Taran: the Root Vaults sit just under the dirt and rooted dirt), so most of its roofs
     * are the soil's rooted dirt; the lower one rolls deep.
     */
    static final double[] SHEET_MID = {12, 31}, SHEET_AMP = {5, 13};
    /**
     * No floor, pool or stream of the warrens, halls and sinkholes below this far over the pack's old floor: clear of the
     * den gates' landings and ramps. The rifts lie below it, kept clear of the den gates across the ground instead
     * ({@link #RIFT_KEEP}).
     */
    static final int FLOOR_CLEARANCE = 56;
    /** The sinkholes' field's scale: about 45 pits a square kilometre over plains and deserts, one every 150 blocks or so. */
    public static final double PIT_SCALE = 72;
    /**
     * The roots of the trees overhead through the Root Vaults (0.18.6): strands of their wood wind over the warrens'
     * ceilings and walls ({@link #strand}) as thick as they come down to {@link #STRAND_FULL} under the ground, thinning
     * out to none at {@link #STRAND_DEPTH}; and in the wider rooms a few come down to the floor as twisted pillars
     * ({@link #pillarDist}), at most one a sheet in each {@link #PILLAR_CELL}-block cell.
     */
    static final double STRAND_FULL = 14, STRAND_DEPTH = 30;
    static final int PILLAR_CELL = 20;
    /** How far across a pillar's roots may spread from its middle. */
    private static final double PILLAR_REACH = 5;
    /** How many spots of its cell a pillar tries: the wider rooms are few, so most spots miss them. */
    private static final int PILLAR_TRIES = 16;
    /** How wide a room a pillar stands in, at least (half across; 0.18.9: 0.6 more, as the vaults widened by as much). */
    private static final double PILLAR_ROOM = 4.1;
    /**
     * The bulbs (0.18.9, Taran: "some bulbs with small pools in the middle"; a mix of sizes, now and then; roots dipping
     * into the pools): round domed chambers where a Root Vault tunnel swells out, at most one a sheet in each
     * {@link #BULB_CELL}-block cell (about one every 130 to 250 blocks along the tunnels), each kept inside its cell by
     * its radius so no two run together. A cell's tries start {@link #BULB_EDGE} or more inside it.
     */
    static final int BULB_CELL = 40;
    private static final int BULB_EDGE = 7;
    private static final int BULB_TRIES = 8;
    /** How far out a bulb's middle stays flat (a share of its radius): its pool lies within it. */
    private static final double BULB_FLAT = 0.65;
    /** How far a bulb's walls bulge in or out (times the noise), so no two are the same round. */
    private static final double BULB_LUMP = 1.0;
    /** The deepest a bulb's roof may lie under the ground and still have the trees' roots hang from it. */
    static final double BULB_ROOT_DEPTH = STRAND_DEPTH + 4;
    private static final int NO_Y = Integer.MIN_VALUE;

    /**
     * How far across the ground a column lies from the den gates' works above the old floor (their upper landings, rifts
     * and ramps; {@code Terrain.denClearance}), which the rifts keep clear of. Safe on any thread.
     */
    public interface Dens {
        double clearance(int x, int z);

        /** The Mossback dens whose ledge lies within {@code r} of (x, z) across, in a fixed order (none for tests and tools). */
        default java.util.List<Den> near(double x, double z, double r) { return java.util.List.of(); }

        /**
         * How far across (x, z) lies from the den gates' works, but for den {@code key}'s own ledge, its ramp near the
         * ledge and its rift behind and over the ledge (where its link sets out): what a den's link keeps clear of
         * ({@link #LINK_KEEP}).
         */
        default double clearanceFor(long key, int x, int z) { return clearance(x, z); }
    }

    /**
     * A Mossback den: the den gate's upper landing on the old floor ({@code Terrain}), where the den lies. Its key, its
     * middle and radius across, the height its floor opens from, the way out behind it (a unit vector, opposite the way
     * its own rift leaves it for the Blue Reaches), which its link to the rifts sets out along, and the way its ramp up
     * into the pack's caves leaves it (a unit vector), which the link keeps off.
     */
    public record Den(long key, double x, double z, double radius, int floor, double backX, double backZ, double rampX, double rampZ) {}

    /**
     * The pack's own final density at a block, as the world builds it (positive in rock, negative in its caves and in the
     * open air), without anything of ours. Safe on any thread. See {@code PackProbe}.
     */
    public interface Pack {
        double density(int x, int y, int z);
    }

    /**
     * How the ways in from the surface lie (0.48.1): {@code gathered} in the hills and mountains ({@link CaveCountry}), or
     * wherever the land takes one, as up to 0.48.0; and the share of the sinkholes that open where they gather, 0 to 1.
     */
    public record Openings(boolean gathered, double sinkholes) {
        /** Every way in that the land takes (tests and tools). */
        public static final Openings EVERYWHERE = new Openings(false, 1);
    }

    public final long seed;
    public final int packFloor;
    public final Overhead overhead;
    /** Where the ways in from the surface gather, or null where they open all over the land; how many of the sinkholes open. */
    @javax.annotation.Nullable
    final CaveCountry country;
    final Openings openings;
    /** The den gates the rifts keep clear of, or null for none (tests and tools). */
    private final Dens dens;
    /** The pack's caves the shapes merge with, or null to leave them a plain overlay (tests, tools, and the config's choice). */
    private final Pack pack;
    /** Tectonic's rivers, or null for none (no Tectonic, tests and tools). */
    private final RiverField rivers;
    /** Whether the shapes keep off the rivers (the config's choice; off, they run through them as before 0.30.3). */
    private final boolean keepRivers;
    /** Whether the warrens keep off the sea (the config's choice; off, they run on under it as before 0.32.3). */
    private final boolean keepSeas;
    public final boolean warrens, rifts, halls, sinkholes;
    /** Vanilla's worm tunnels (the cave carver) above the old floor: off unless asked for (the canyons stay). */
    public final boolean wormTunnels;
    private final int minFloor;

    private final Perlin[] wA = new Perlin[2], wB = new Perlin[2], wC = new Perlin[2], wD = new Perlin[2];
    private final Perlin mouthN, linkN, rootN, lookN, poolN, chillN, strandN, strandM, roofN, holeN, woodsN;
    private final Perlin rA, rB, rC, rD, rE;
    private final Perlin hA, hB, hC, hD, hE, hS, hK;
    private final Perlin sA, sB;
    private final Perlin leanN, roughN, bulbN;
    /** The mountains' caves in their cliffs (0.45.9). */
    final CliffCaves cliffs;
    /** The swamps' pools that lead down to a room of the warrens (0.45.9). */
    final SwampPools pools;

    private final PerThread<Cols> cols = PerThread.withInitial(Cols::new);
    private final PerThread<double[]> grads = PerThread.withInitial(() -> new double[2]);
    /** Per thread, a wall's normal for the roots (strand). */
    private final PerThread<double[]> normals = PerThread.withInitial(() -> new double[3]);
    private final PerThread<Cells> cells = PerThread.withInitial(Cells::new);

    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens, Pack pack, boolean warrens, boolean rifts, boolean halls,
                       boolean sinkholes, boolean wormTunnels) {
        this(seed, packFloor, overhead, dens, pack, null, false, warrens, rifts, halls, sinkholes, wormTunnels);
    }

    /** As above, with Tectonic's rivers ({@code rivers}, or null for none), kept off if {@code keepRivers}; the warrens kept off the sea. */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens, Pack pack, RiverField rivers, boolean keepRivers, boolean warrens,
                       boolean rifts, boolean halls, boolean sinkholes, boolean wormTunnels) {
        this(seed, packFloor, overhead, dens, pack, rivers, keepRivers, true, warrens, rifts, halls, sinkholes, wormTunnels);
    }

    /** As above, the warrens kept off the sea if {@code keepSeas}. */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens, Pack pack, RiverField rivers, boolean keepRivers, boolean keepSeas,
                       boolean warrens, boolean rifts, boolean halls, boolean sinkholes, boolean wormTunnels) {
        this(seed, packFloor, overhead, dens, pack, rivers, keepRivers, keepSeas, warrens, rifts, halls, sinkholes, wormTunnels, Openings.EVERYWHERE);
    }

    /** As above, the ways in from the surface where {@code openings} says. */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens, Pack pack, RiverField rivers, boolean keepRivers, boolean keepSeas,
                       boolean warrens, boolean rifts, boolean halls, boolean sinkholes, boolean wormTunnels, Openings openings) {
        this.seed = seed;
        this.packFloor = packFloor;
        this.overhead = overhead;
        this.openings = openings;
        this.country = openings.gathered() ? new CaveCountry(seed, overhead) : null;
        this.dens = dens;
        this.pack = pack;
        this.rivers = rivers;
        this.keepRivers = keepRivers && rivers != null;
        this.keepSeas = keepSeas;
        this.warrens = warrens;
        this.rifts = rifts;
        this.halls = halls;
        this.sinkholes = sinkholes;
        this.wormTunnels = wormTunnels;
        this.minFloor = packFloor + FLOOR_CLEARANCE;
        long s = seed ^ 0x2545F4914F6CDD1DL;
        for (int i = 0; i < 2; i++) {
            wA[i] = noise(s, 10 + 10 * i);
            wB[i] = noise(s, 11 + 10 * i);
            wC[i] = noise(s, 12 + 10 * i);
            wD[i] = noise(s, 13 + 10 * i);
        }
        mouthN = noise(s, 40);
        woodsN = noise(s, 99);
        linkN = noise(s, 41);
        rootN = noise(s, 42);
        lookN = noise(s, 43);
        poolN = noise(s, 44);
        chillN = noise(s, 45);
        strandN = noise(s, 46);
        strandM = noise(s, 47);
        roofN = noise(s, 48);
        holeN = noise(s, 49);
        rA = noise(s, 50);
        rB = noise(s, 51);
        rC = noise(s, 52);
        rD = noise(s, 53);
        rE = noise(s, 54);
        hA = noise(s, 60);
        hB = noise(s, 61);
        hC = noise(s, 62);
        hD = noise(s, 63);
        hE = noise(s, 64);
        hS = noise(s, 65);
        hK = noise(s, 66);
        sA = noise(s, 70);
        sB = noise(s, 71);
        leanN = noise(s, 80);
        roughN = noise(s, 81);
        bulbN = noise(s, 82);
        cliffs = new CliffCaves(this, s);
        pools = new SwampPools(this, s);
    }

    /** All four shapes, worm tunnels off (tests and tools); {@code dens} may be null. */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens) {
        this(seed, packFloor, overhead, dens, null, true, true, true, true, false);
    }

    /** All four shapes, worm tunnels off, merged with the pack's caves (tests and tools); {@code dens} may be null. */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Dens dens, Pack pack) {
        this(seed, packFloor, overhead, dens, pack, true, true, true, true, false);
    }

    /** All four shapes, worm tunnels off, merged with the pack's caves, the ways in where {@code openings} says (tests and tools). */
    public UpperShapes(long seed, int packFloor, Overhead overhead, Pack pack, Openings openings) {
        this(seed, packFloor, overhead, null, pack, null, false, true, true, true, true, true, false, openings);
    }

    /** True where the shapes merge with the pack's caves ({@link #SEAM}). */
    public boolean merging() { return pack != null; }

    /** True where the shapes keep off Tectonic's rivers ({@link #RIVER_KEEP}). */
    public boolean keepOffRivers() { return keepRivers; }

    /** True where the warrens keep off the sea ({@link #SEA_FAR}). */
    public boolean keepOffSeas() { return keepSeas; }

    /** Tectonic's rivers the shapes keep off, or null. */
    public RiverField rivers() { return rivers; }

    /** All four shapes, worm tunnels off, no den gates (tests and tools). */
    public UpperShapes(long seed, int packFloor, Overhead overhead) {
        this(seed, packFloor, overhead, null);
    }

    static Perlin noise(long s, int i) { return new Perlin(Hashing.mix(s, i, 0, 0)); }

    /**
     * One of the shapes' noise fields for a world's seed, as the shapes themselves read it (0.39.9): the biome overhaul's
     * tells read the mouths' field (40) and the sinkholes' slow field (70) through it ({@code world.surface.CaveFields}),
     * so the lands over the caves follow the caves without ever asking the shapes, which ask the land.
     */
    public static Perlin field(long seed, int i) { return noise(seed ^ 0x2545F4914F6CDD1DL, i); }

    // ================================================================================================ columns

    /** What a column needs that does not depend on y. */
    static final class Col {
        int x, z;
        boolean valid;
        Overhead.Surface s;
        /** The ground followed at block scale, at 16-block scale, and the lowest ground nearby (all continuous). */
        double gF, gC, low;
        /** Where the pack's real ground ends there ({@link #land(Col)}), NaN before it is worked out. */
        double land = Double.NaN;
        boolean wet, cold, forest, plains, desert, red, tropical;
        /** Whether it lies deep under a jungle ({@link #underJungle}): 0 not worked out yet, 1 no, 2 yes. */
        byte jungle;
        /** -1 leans to rifts, 1 to halls. */
        double lean;
        /** Open space of any shape lies only between these (padded). */
        double lo, hi;

        // ---- warrens, two sheets
        final boolean[] wOn = new boolean[2];
        final double[] wYc = new double[2], wHh = new double[2], wHw = new double[2], wLine = new double[2], wRoom = new double[2];
        /** Across the ground, the way out from the middle line of sheet i's nearest tunnel (a unit vector; see strand). */
        final double[] wNx = new double[2], wNz = new double[2];
        /** Sheet 1 before the cap (the sinkholes' lake level). */
        double yc1Raw, hh1;
        /** The top sheet's roof cap: the column's cap, lifted where a mouth opens; and the lower sheet's (never lifted). */
        double cap0, cap1;
        /**
         * 0..1: how far a mouth lifts the top sheet's roof cap toward 4 over the ground (1 where it opens fully); how far
         * the top sheet dips to the lower one (a link).
         */
        double mouth, link;
        /** Whether a mouth's open way runs under the column's sky ({@link #openWay}): 0 not worked out yet, 1 no, 2 yes. */
        byte way;
        /** The height of the bank beside the open way there ({@link #bankFloor}), NaN before it is worked out; how far out past its end. */
        double bkY = Double.NaN, bkOut;
        /** How far the way lies off at the height it opens from ({@link #skyDist}), NaN before it is worked out. */
        double skY = Double.NaN;
        /** Whether a lip of turf may hang out over the way there ({@link #lipHeld}): 0 not looked at, 1 no, 2 yes. */
        byte lip;
        /** How far down the land's own biome holds in the biome cell round the column ({@link #landHolds}), NaN before it is worked out. */
        double skin = Double.NaN;
        /** The column's hanging root or icicle: kind, sheet, and its span [fBottom, fTop] (block centres). */
        int fKind;
        double fBottom, fTop;
        /** How thickly root strands run over the column's warren walls, 0 (none) to 1 (see {@link #strand}). */
        double strandK;
        /** Per sheet: 0 not known yet, 1 the pack's caves keep clear of its walls here (strands may run there), 2 not. */
        final byte[] strandSafe = new byte[2];
        /** The twisted root pillar within reach of the column, per sheet, or null; worked out on first use. */
        boolean pilDone;
        final Pillar[] pil = new Pillar[2];
        boolean poolDone;
        /** The y of a pool block sunk under a warren floor, per sheet, or NO_Y. */
        final int[] wPool = new int[2];
        /** 0..1: how far the ground round the column is forest (the Root Vaults widen there, 0.18.9). */
        double forestW;
        /** How far the column lies from the sea ({@link #seaDist}, at most {@link #SEA_NONE}), and its slope along x and z. */
        double seaD, seaGx, seaGz;
        /** The bulb whose reach takes in the column, per sheet, or null (only in the cache's columns, see fill). */
        final Bulb[] bulb = new Bulb[2];

        // ---- rifts: rOn where the web's crack (rWeb) or a den's link (dOn) is open over the column
        boolean rOn, rWeb;
        double rLine, rTop, rScale, rStep;
        int rFloor;
        boolean springDone;
        int springY;
        // ---- a den's link to the rifts (0.27.4): the nearest one's crack over the column, as the web's (DenLink)
        boolean dOn;
        double dLine, dTop, dScale;
        int dFloor;

        // ---- halls
        boolean hOn;
        int hFloor;
        double hCeil, hH;
        /** Whether the cone over this column has a stalagmite under it (see {@link #cone}). */
        boolean coneMite;
        /** The nearest long cone (see {@link #cone}): its distance, length and stalagmite; and where its air stays near. */
        double coneNear, coneNearLen;
        boolean coneNearMite;
        /** The heights between which the hall's air keeps near the rock round a long cone (NaN for none; see {@link #CONE_NEAR}). */
        double fineLo, fineHi;
        /** Stalactite: lowest block centre it reaches (NaN for none), its tip block. Stalagmite: its top block. */
        double stalBottom;
        int stalTip, miteTop;
        boolean hPoolDone, hPool;
        /** The height of the hall's waterfall's spring in the column, NO_Y for none (see {@link #hallFall}). */
        boolean hFallDone;
        int hFallY;

        // ---- sinkholes
        /** The pit may be open in the column; a pit is near enough that other caves keep off it (and its pit). */
        boolean sOn, sNear;
        Pit pit;
        /** How far in the column lies (1 at the pit's centre, 0 at the undercut's back), and the undercut's height. */
        double sScore, sThick;
        /**
         * How far the column lies from its pit's centre, the pit's wall there at the rim and at depth, the undercut, and
         * the farthest out the wall at depth stands at its angle (its flutes at their deepest), which other caves keep from.
         */
        double sRho, sRtop, sRdeep, sUnder, sRfar;
        /** How far the rim overhangs at the column's angle (the bell), before the mouth's least radius. */
        double sBell;
        /** The shaft's wall at the lake (by wallBase), and wallBase's last answer here: its height (NaN for none) and radius. */
        double sFoot, sLift, wbY = Double.NaN, wbR;
        /** The height of the slope of its slumped rim there ({@link #slumpFloor}), NaN before it is worked out; how far out past its end. */
        double slY = Double.NaN, slOut;
        /** The column's angle round its pit's centre (from +x toward +z), and its cosine and sine. */
        double sAng, sCos, sSin;
        /** Over how many blocks the warrens' two sheets join where the top one dips toward a pit (0 elsewhere). */
        double sJoin;
        int sLake;
        /** The pit's peak: the peak of the pit field's slow part, on the 4-block lattice (its lake, traits and spring). */
        int sCx, sCz;
        boolean sSpringDone;
        int sSpringY;

        // ---- the mountains' caves (0.45.9): what the nearest cave in a cliff makes of the column, or null
        CliffCaves.At cliff;
        // ---- the swamps' pools (0.45.9): what the nearest makes of the column, or null (none on a column of its own, see fill)
        SwampPools.At sump;

        // ---- still water (see waterLevels): the heights the column holds water at, and where its rim may lie
        boolean waterDone, rimDone, rPoolDone, rPool;
        int waterN, rimLo, rimHi;
        final int[] waterY = new int[6];

        // ---- the merge with the pack's caves (see seam), per height from sBase over sLen heights, set up on first use:
        // what each height is (0 not known yet, else 1 + NO_SEAM, OVER_PACK or UNDER_PACK), the pack's density there and
        // the shapes' carve before the merge (NaN not known yet)
        boolean sReady;
        int sBase, sLen;
        byte[] sKind;
        float[] sPack, sCarve;

        // ---- Tectonic's rivers round the column's chunk (see riverDist), looked up on first use
        RiverField.Tile rv;
    }

    /** A thread's columns: its own, or for a while those of a search beside them ({@link #findFall}). */
    private static final class Cols {
        Col[] now = new Col[1024];
        Cols() { for (int i = 0; i < now.length; i++) now[i] = new Col(); }
    }

    /** The column's cached answers (package-private for the tests). */
    Col column(int x, int z) {
        Col c = cols.get().now[((x & 31) << 5) | (z & 31)];
        if (c.valid && c.x == x && c.z == z) return c;
        c.x = x;
        c.z = z;
        c.valid = true;
        fill(c, true);
        return c;
    }

    /**
     * Works a column out. With {@code bulbs} it also finds the bulbs whose reach takes it in (the cache's columns and the
     * roots' side columns), and the swamps' pools, which are dug to a bulb; the bulbs and the pools themselves are worked
     * out on columns of their own without ({@link #scratch}), so finding one never asks for another.
     */
    private void fill(Col c, boolean bulbs) {
        int x = c.x, z = c.z;
        c.rv = null;
        ground(c);
        c.jungle = 0;
        c.way = c.lip = 0;
        c.land = c.bkY = c.skY = c.skin = Double.NaN;
        c.lean = lean(x, z);
        c.lo = 1e9;
        c.hi = -1e9;
        c.fKind = 0;
        c.strandK = 0;
        c.strandSafe[0] = c.strandSafe[1] = 0;
        c.pilDone = false;
        c.pil[0] = c.pil[1] = null;
        c.bulb[0] = c.bulb[1] = null;
        c.poolDone = false;
        c.springDone = false;
        c.sSpringDone = false;
        c.hPoolDone = false;
        c.hFallDone = false;
        c.waterDone = false;
        c.rimDone = false;
        c.rPoolDone = false;
        c.stalBottom = Double.NaN;
        c.miteTop = NO_Y;
        c.coneMite = false;
        c.fineLo = Double.NaN;
        seaColumn(c);
        pitNear(c);
        warrenColumn(c);
        c.rStep = 3 * K2 * rC.noise2(x / 30.0, z / 30.0);
        c.rWeb = rifts && riftColumn(c);
        c.dOn = rifts && dens != null && denLinkColumn(c);
        c.rOn = c.rWeb || c.dOn;
        c.hOn = halls && hallColumn(c);
        c.sOn = sinkholes && sinkColumn(c);
        c.cliff = cliffs.column(c);
        // (any column: a bulb's edge may reach past its forest)
        if (bulbs && warrens) bulbsFor(c);
        c.sump = bulbs ? pools.column(c) : null;
        c.lo -= 6;
        c.hi += 6;
        c.sReady = false;
        c.sBase = (int) Math.floor(c.lo) - 2;
        c.sLen = c.lo > c.hi ? 0 : (int) Math.ceil(c.hi) - c.sBase + 3;
    }

    /** What lies over a column: its surface, the ground at every scale, and what covers it. */
    private void ground(Col c) {
        int x = c.x, z = c.z;
        Overhead.Surface s = overhead.at(x, z);
        c.s = s;
        c.gF = fineGround(x, z);
        c.gC = coarseGround(x, z);
        c.low = lowGround(x, z);
        c.wet = sea(x, z);
        c.cold = s.cold();
        // under the sea the warrens are plain caves: no Root Vaults, karst or hollows (Taran, 2026-11-17: "make ocean
        // biomes not have root vaults")
        c.forest = !c.wet && s.cover() == Overhead.Cover.FOREST;
        c.plains = !c.wet && s.cover() == Overhead.Cover.PLAINS;
        c.red = !c.wet && s.cover() == Overhead.Cover.BADLANDS;
        c.desert = !c.wet && s.cover() == Overhead.Cover.DESERT || c.red;
        c.tropical = c.forest && s.trees().tropical();
        c.forestW = forestShare(x, z);
    }

    /** The ground at block scale: the surface's 4x4 columns, straight between their middles. */
    double fineGround(int x, int z) {
        double u = (x + 0.5 - 2) / 4.0, v = (z + 0.5 - 2) / 4.0;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        double fu = u - i, fv = v - j;
        int x0 = i * 4 + 2, z0 = j * 4 + 2;
        double a = overhead.at(x0, z0).y(), b = overhead.at(x0 + 4, z0).y(), c = overhead.at(x0, z0 + 4).y(), d = overhead.at(x0 + 4, z0 + 4).y();
        return lerp(fv, lerp(fu, a, b), lerp(fu, c, d));
    }

    /**
     * True where the ground of (x, z)'s 4x4 column lies under the sea: an ocean, river or beach, or ground under the sea
     * level with one of those within 16 blocks (the pack floods forests along its coasts; inland swamps keep theirs).
     */
    private boolean sea(int x, int z) {
        Overhead.Surface s = overhead.at(x, z);
        if (s.wet()) return true;
        if (s.y() >= overhead.seaLevel()) return false;
        for (int dx = -16; dx <= 16; dx += 8)
            for (int dz = -16; dz <= 16; dz += 8)
                if ((dx != 0 || dz != 0) && overhead.at(x + dx, z + dz).wet()) return true;
        return false;
    }

    /** The lowest ground of the surface's 4x4 columns, straight between their middles: what a roof keeps under. */
    private double lowGround(int x, int z) {
        double u = (x + 0.5 - 2) / 4.0, v = (z + 0.5 - 2) / 4.0;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        double fu = u - i, fv = v - j;
        int x0 = i * 4 + 2, z0 = j * 4 + 2;
        double a = overhead.low(x0, z0), b = overhead.low(x0 + 4, z0), c = overhead.low(x0, z0 + 4), d = overhead.low(x0 + 4, z0 + 4);
        return lerp(fv, lerp(fu, a, b), lerp(fu, c, d));
    }

    /** The ground at 16-block scale, which the warren sheets and the deeper shapes follow, so hills do not jolt them. */
    private double coarseGround(int x, int z) {
        double u = (x + 0.5 - 8) / 16.0, v = (z + 0.5 - 8) / 16.0;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        double fu = u - i, fv = v - j;
        int x0 = i * 16 + 8, z0 = j * 16 + 8;
        double a = overhead.at(x0, z0).y(), b = overhead.at(x0 + 16, z0).y(), c = overhead.at(x0, z0 + 16).y(), d = overhead.at(x0 + 16, z0 + 16).y();
        return lerp(fv, lerp(fu, a, b), lerp(fu, c, d));
    }

    /**
     * 0..1: how far the ground round a column is dry forest, straight between the 16-block lattice's corners (as the
     * sheets follow the ground), so the Root Vaults widen and narrow again over a few blocks where a forest ends.
     */
    private double forestShare(int x, int z) {
        double u = (x + 0.5 - 8) / 16.0, v = (z + 0.5 - 8) / 16.0;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        double fu = u - i, fv = v - j;
        int x0 = i * 16 + 8, z0 = j * 16 + 8;
        return lerp(fv, lerp(fu, forestAt(x0, z0), forestAt(x0 + 16, z0)), lerp(fu, forestAt(x0, z0 + 16), forestAt(x0 + 16, z0 + 16)));
    }

    private double forestAt(int x, int z) {
        Overhead.Surface s = overhead.at(x, z);
        return !s.wet() && s.cover() == Overhead.Cover.FOREST ? 1 : 0;
    }

    /** The lattice the caves deep under a jungle are read on, in blocks ({@link #underJungle}). */
    private static final int JUNGLE_CELL = 32;

    /**
     * True for the caves deep under tropical woods (0.44.2): most of the ground round a column is a jungle's or a mangrove
     * swamp's, straight between the corners of a {@value #JUNGLE_CELL}-block lattice, so a river through a jungle or a
     * glade in it does not cut a stripe through the rift under it, and the lush caves end along a smooth line.
     */
    public boolean underJungle(int x, int z) {
        Col c = column(x, z);
        if (c.jungle == 0) c.jungle = (byte) (jungleShare(x, z) > 0.5 ? 2 : 1);
        return c.jungle == 2;
    }

    private double jungleShare(int x, int z) {
        double u = (x + 0.5) / JUNGLE_CELL, v = (z + 0.5) / JUNGLE_CELL;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        double fu = u - i, fv = v - j;
        int x0 = i * JUNGLE_CELL, z0 = j * JUNGLE_CELL, r = JUNGLE_CELL;
        return lerp(fv, lerp(fu, jungleAt(x0, z0), jungleAt(x0 + r, z0)), lerp(fu, jungleAt(x0, z0 + r), jungleAt(x0 + r, z0 + r)));
    }

    /** The share of the dry ground round a lattice corner (nine spots, 24 blocks apart) that is under tropical woods. */
    private double jungleAt(int x, int z) {
        int n = 0, all = 0;
        for (int dx = -24; dx <= 24; dx += 24) {
            for (int dz = -24; dz <= 24; dz += 24) {
                Overhead.Surface s = overhead.at(x + dx, z + dz);
                if (s.wet() && !s.sea()) continue; // a river belongs to the land it runs through
                all++;
                if (s.cover() == Overhead.Cover.FOREST && s.trees().tropical()) n++;
            }
        }
        return all == 0 ? 0 : n / (double) all;
    }

    private static final int GATE_MOUTH = 0, GATE_PIT = 1;

    /** How much of the ground round a column (its 3 x 3 surface columns) suits a kind of opening, eased to 0..1. */
    private double gate(int x, int z, int kind) {
        int n = 0;
        int sea = overhead.seaLevel();
        for (int dx = -4; dx <= 4; dx += 4) for (int dz = -4; dz <= 4; dz += 4) {
            Overhead.Surface s = overhead.at(x + dx, z + dz);
            if (s.wet() || s.y() < sea + 2) continue;
            boolean ok = kind == GATE_MOUTH ? s.cover() == Overhead.Cover.FOREST
                    : s.cover() == Overhead.Cover.PLAINS || s.cover() == Overhead.Cover.DESERT || s.cover() == Overhead.Cover.BADLANDS;
            if (ok) n++;
        }
        return smooth((n / 9.0 - 0.55) / 0.45);
    }

    // ------------------------------------------------------------------------------------------------ warrens

    /** Sheet i's tunnels at a column, before the mouths, links and roof caps. */
    private void sheet(Col c, int i) {
        double x = c.x, z = c.z;
        double[] g = grads.get();
        // the warp, and its slope (the zero lines' distance needs the slope of the warped field)
        Perlin D = wD[i];
        double wx = 8 * K2 * D.noise2(x / 45.0, z / 45.0, g);
        double wxx = 8 * K2 * g[0] / 45.0, wxz = 8 * K2 * g[1] / 45.0;
        double wz = 8 * K2 * D.noise2(x / 45.0 + 30, z / 45.0 + 30, g);
        double wzx = 8 * K2 * g[0] / 45.0, wzz = 8 * K2 * g[1] / 45.0;
        double f1 = wB[i].noise2((x + wx) / 70.0 + 3, (z + wz) / 70.0 + 3, g);
        double g1x = (g[0] * (1 + wxx) + g[1] * wzx) / 70.0, g1z = (g[0] * wxz + g[1] * (1 + wzz)) / 70.0;
        double f2 = wC[i].noise2((x - wz) / 85.0 + 9, (z + wx) / 85.0 + 9, g);
        double g2x = (g[0] * (1 - wzx) + g[1] * wxx) / 85.0, g2z = (-g[0] * wzz + g[1] * (1 + wxz)) / 85.0;
        // the sea (Taran, 2026-12-01: "Remove the empty rootvaults underneath oceans"): both fields climb toward it, so
        // their zero lines bend round short of it and come back, never cut (see SEA_FAR)
        if (c.seaD < SEA_FAR) {
            double b = seaClimb(c.seaD), db = seaClimbSlope(c.seaD);
            // the climb's slope: up toward the sea, against the distance's own
            double bx = -db * c.seaGx, bz = -db * c.seaGz;
            f1 += b;
            g1x += bx;
            g1z += bz;
            f2 += b;
            g2x += bx;
            g2z += bz;
        }
        double l1 = Math.abs(f1) / Math.max(Math.hypot(g1x, g1z), 0.53 / 70.0);
        double l2 = Math.abs(f2) / Math.max(Math.hypot(g2x, g2z), 0.53 / 85.0);
        c.wLine[i] = Math.min(l1, l2);
        // the way out from the line: up the slope of |f| (0.18.6, for the roots, which stand straight out of the walls)
        double nx = l1 <= l2 ? Math.signum(f1) * g1x : Math.signum(f2) * g2x, nz = l1 <= l2 ? Math.signum(f1) * g1z : Math.signum(f2) * g2z;
        double nn = Math.hypot(nx, nz);
        c.wNx[i] = nn > 1e-12 ? nx / nn : 1;
        c.wNz[i] = nn > 1e-12 ? nz / nn : 0;
        c.wYc[i] = sheetY(i, c.gC, x, z);
        double room = clamp(K2 * D.noise2(x / 28.0 + 70, z / 28.0 + 70) * 1.6 - 0.35, 0, 1);
        c.wRoom[i] = room;
        // a third wider under forests (0.18.9, Taran: "the root vaults feel like they should be a little wider"); the
        // karst and hollows under plains and deserts keep their width
        double fw = c.forestW;
        c.wHw[i] = Math.max(1.4 + 0.4 * fw, 2.0 + 0.6 * fw + (0.8 + 0.1 * fw) * K2 * wC[i].noise2(x / 20.0, z / 20.0) + 5.0 * room);
        c.wHh[i] = Math.max(2.1, 2.6 + 0.6 * K2 * wA[i].noise2(x / 16.0 + 5, z / 16.0 + 5) + 2.5 * room);
    }

    /** The middle of sheet i's tunnels under ground at 16-block scale gC, before mouths, links and caps. */
    private double sheetY(int i, double gC, double x, double z) {
        return gC - SHEET_MID[i] - SHEET_AMP[i] * K2 * wA[i].noise2(x / 110.0, z / 110.0) - 3 * K2 * wB[i].noise2(x / 35.0, z / 35.0);
    }

    private void warrenColumn(Col c) {
        // the lower sheet's lines are needed by the sinkholes even with the warrens off
        sheet(c, 0);
        sheet(c, 1);
        c.yc1Raw = c.wYc[1];
        c.hh1 = c.wHh[1];
        int x = c.x, z = c.z;
        // the roof caps (see roofCaps): under the lowest ground near, and lifted to the ground over a mouth
        double cap = roofCaps(c);
        c.cap1 = cap;
        // mouths: where a slow field is high the top sheet climbs toward the ground; under a forest the lifted cap lets
        // it open there as a sunken way in, elsewhere it runs just under the cap
        double m = mouthRamp(x, z);
        // links: here and there the top sheet dips to the lower one, so the two meet where their tunnels cross
        double k = K2 * linkN.noise2(x / 80.0, z / 80.0);
        k = k > 0.40 ? smooth((k - 0.40) / 0.45) * (1 - m) : 0;
        c.link = k;
        c.wYc[0] += k * (c.wYc[1] - c.wYc[0]);
        // near a sinkhole (0.31.3) the top sheet's tunnels dip to the undercut at its foot over PIT_DIP blocks, and the
        // lower sheet's lie level with it, so they open into the undercut there rather than run blind into the rock that
        // other caves keep from its shaft
        c.sJoin = 0;
        if (c.sNear) {
            // (as up to 0.36.6: the walls' swells and grain do not move the warrens)
            double edge = c.sRdeep + c.pit.flute + c.sUnder + PIT_ROUGH + PIT_KEEP;
            for (int i = 0; i < 2; i++) {
                double t = i == 0 ? smooth((edge + PIT_DIP - c.sRho) / PIT_DIP) : smooth((edge + 8 - c.sRho) / 8);
                double to = c.sLake + 1 + 0.6 * c.wHh[i];
                if (t > 0 && (i == 1 || to < c.wYc[i])) c.wYc[i] += t * (to - c.wYc[i]);
            }
            // where the top sheet comes down onto the lower one, the two join smoothly (see raw): over all the way down,
            // fading out past it
            c.sJoin = SHEET_JOIN * smooth((edge + PIT_DIP + 8 - c.sRho) / 8);
        }
        // where the cap is lifted the tunnel opens as a sunken way: wider, and tall enough that its roof meets the lifted
        // cap a few blocks over the ground (the pack's real ground sits a block or two over the estimate here), so the
        // opening is wide at the real ground, the floor about 5 blocks under it and the sides overhanging a little
        double mw = c.mouth;
        c.wHw[0] += 2.5 * mw;
        c.wHh[0] += 2.7 * mw;
        if (m > 0) {
            double to = Math.min(c.gF - 1.2, c.wYc[0] + MOUTH_RISE);
            if (to > c.wYc[0]) c.wYc[0] += m * (to - c.wYc[0]);
        }
        for (int i = 0; i < 2; i++) {
            double over = c.wYc[i] + c.wHh[i] - (i == 0 ? c.cap0 : cap);
            if (over > 0) c.wYc[i] -= over;
            c.wOn[i] = warrens && c.wYc[i] - 0.6 * c.wHh[i] > minFloor + 2 && c.wLine[i] < 3 * c.wHw[i] + (i == 0 && c.forest && c.mouth > BANK_FROM ? 6 : 3);
            c.wPool[i] = NO_Y;
            if (c.wOn[i]) {
                c.lo = Math.min(c.lo, c.wYc[i] - 0.6 * c.wHh[i] - 2);
                c.hi = Math.max(c.hi, c.wYc[i] + c.wHh[i] + 2);
                if (i == 0 && c.forest && c.mouth > 0) c.hi = Math.max(c.hi, c.gF + WAY_SKY);
            }
        }
        if (c.forest && warrens) {
            formation(c);
            if (c.wOn[0] || c.wOn[1]) c.strandK = clamp((K2 * strandM.noise2(x / 56.0, z / 56.0) + 0.45) / 0.6, 0, 1);
        }
    }

    /** How far a mouth lets the top sheet climb from its own depth toward the ground, in blocks. */
    static final double MOUTH_RISE = 20;
    /** How much soil a roofed mouth's tunnel keeps over it, between its openings (see {@link #roofed}). */
    static final double ROOFED_DEPTH = 3.5;

    /**
     * 0..1: how far the mouths at a spot are short roofed ones rather than long sunken ways (0.18.6, Taran: "a mix by
     * place"), by a slow field, so a forest's ways in are mostly the one or the other and the next forest's may differ.
     */
    double roofed(int x, int z) { return smooth((-0.05 - K2 * roofN.noise2(x / 260.0, z / 260.0)) / 0.08); }

    /**
     * 0..1: the patches where a roofed mouth opens, some 30 blocks across: the caps climb out of the roof at their slope,
     * so only the middle opens to the sky, typically some 5 by 7 blocks and up to about 10 by 15, and the way falls
     * back under a roof of soil on either side (smaller patches left only skylights in the pack, whose real ground lies a
     * block or two over the estimate).
     */
    private double holes(int x, int z) { return smooth((K2 * holeN.noise2(x / 40.0 + 5, z / 40.0 + 5) - 0.05) / 0.15); }

    /**
     * 0..1: how far the top sheet climbs toward the ground at a column: a slow field, and since 0.48.1 less of it the less the
     * ways in gather there ({@link #gathers}), so that away from cave country only its highest places still open. Under dense
     * woods (0.48.5, {@link #woods}) nothing is taken away, whatever the lie of the land, and a second field of smaller patches
     * opens more of them between those of the first.
     */
    private double mouthRamp(int x, int z) {
        double v = K2 * mouthN.noise2(x / 70.0, z / 70.0);
        if (country != null) {
            double more = K2 * woodsN.noise2(x / WOODS_SCALE, z / WOODS_SCALE) - WOODS_FEWER;
            if (Math.max(v, more) > 0.15) {
                double w = woods(x, z);
                v += w * Math.max(0, more - v);
                if (v > 0.15 && w < 1) v -= MOUTH_SHY * (1 - Math.max(w, Math.max(gathers(x, z), country.alone(x, z))));
            }
        }
        return v > 0.15 ? smooth((v - 0.15) / 0.45) : 0;
    }

    /** How much of the mouths' field a place without cave country takes away. */
    private static final double MOUTH_SHY = 0.75;
    /**
     * The second field of mouths under dense woods (0.48.5; Taran: "make sunken ways in the woods common in densely wooded areas"):
     * how wide its patches are, as the scale of its noise, and how much lower it lies than the first. Raising the first instead ran
     * the largest ways together into pits a wood's clearing wide.
     */
    static final double WOODS_SCALE = 45, WOODS_FEWER = 0.08;

    /**
     * 0..1: how strongly the ways in from the surface gather at a column (0.48.1): in the hills' cave country, and in the lands
     * that tell of the caves under them ({@link Overhead#tells}). 1 everywhere where they are not gathered.
     */
    double gathers(double x, double z) {
        if (country == null) return 1;
        double g = country.gathers(x, z);
        return g >= 1 ? 1 : Math.max(g, told((int) Math.floor(x), (int) Math.floor(z)));
    }

    /** 0..1: how much of the ground close round a column tells of caves under it. */
    private double told(int x, int z) {
        int n = 0;
        for (int dx = -12; dx <= 12; dx += 12) for (int dz = -12; dz <= 12; dz += 12) if (overhead.tells(x + dx, z + dz)) n++;
        return n / 9.0;
    }

    /** 0..1: how much of the ground close round a column lies under dense woods ({@link Overhead#wooded}). */
    private double woods(int x, int z) {
        int n = 0;
        for (int dx = -12; dx <= 12; dx += 12) for (int dz = -12; dz <= 12; dz += 12) if (overhead.wooded(x + dx, z + dz)) n++;
        return n / 9.0;
    }

    // ------------------------------------------------------------------------------------------------ roof caps

    /**
     * How steeply a warren roof's cap may fall or climb, in blocks per block along x or z (about 1 on a diagonal, so a
     * tunnel never climbs more than a block per block): near a valley the tunnels sink under it on a slope no steeper
     * than this, and they climb into a mouth the same way, never down a chute. A mouth opens where the forest floor
     * falls no faster than this for the caps' reach round it.
     */
    static final double ROOF_SLOPE = 0.7;
    /**
     * How far round a cell the caps look for lower ground and for mouths, in 4x4 cells (56 blocks): ground more than
     * 39 blocks (the slope over this reach) under a cap's would still bring a step where it comes into reach.
     */
    static final int ROOF_REACH = 14;
    private static final float STEP = (float) (4 * ROOF_SLOPE);
    private static final int CELL_BITS = 7, CELL_MASK = (1 << CELL_BITS) - 1;

    /**
     * The 4x4 cells' roof caps, per thread: a direct-mapped cache of 128 x 128 cells (every cell one answer needs lies
     * within 16 of the first, so none pushes out another). NaN marks a value not worked out yet.
     */
    private static final class Cells {
        final long[] key = new long[1 << 2 * CELL_BITS];
        /** The cell's own cap: 5 under its lowest ground, 9 under water. */
        final float[] cap = new float[key.length];
        /** The cap a mouth lifts it to (its own cap where none opens). */
        final float[] lift = new float[key.length];
        /** Along x, and then along z too: the least cap (or lifted cap) in reach, plus the slope times the distance. */
        final float[] rowCap = new float[key.length], rowLift = new float[key.length], cone = new float[key.length], coneLift = new float[key.length];
        /** The cell lies on the sea ({@link #seaGround}): -1 not known yet, 0 or 1. */
        final byte[] sea = new byte[key.length];
        /**
         * Along x, how many cells off the nearest sea cell in reach lies (infinite for none); then the cell's distance to the
         * sea in blocks ({@link #SEA_NONE} for none in reach).
         */
        final float[] seaRow = new float[key.length], seaDist = new float[key.length];

        Cells() { java.util.Arrays.fill(key, Long.MIN_VALUE); }
    }

    /** Cell (cx, cz)'s slot, taken over and its own cap worked out if another cell held it. */
    private int slot(Cells k, int cx, int cz) {
        int i = ((cx & CELL_MASK) << CELL_BITS) | (cz & CELL_MASK);
        long key = ((long) cx << 32) ^ (cz & 0xffffffffL);
        if (k.key[i] != key) {
            int bx = (cx << 2) + 2, bz = (cz << 2) + 2;
            k.key[i] = key;
            k.cap[i] = overhead.low(bx, bz) - (sea(bx, bz) ? 9 : 5);
            k.lift[i] = k.rowCap[i] = k.rowLift[i] = k.cone[i] = k.coneLift[i] = Float.NaN;
            k.sea[i] = -1;
            k.seaRow[i] = k.seaDist[i] = Float.NaN;
        }
        return i;
    }

    // ------------------------------------------------------------------------------------------------ the sea

    /**
     * True where the ground of (x, z)'s 4x4 column lies under the sea or on its shore: an ocean or a beach, or ground under
     * the sea level with one of those within 16 blocks (a drowned coast). Rivers are not the sea: the warrens run on under
     * them, as under any ground.
     */
    private boolean seaGround(int x, int z) {
        Overhead.Surface s = overhead.at(x, z);
        if (s.sea()) return true;
        if (s.y() >= overhead.seaLevel()) return false;
        for (int dx = -16; dx <= 16; dx += 8)
            for (int dz = -16; dz <= 16; dz += 8)
                if ((dx != 0 || dz != 0) && overhead.at(x + dx, z + dz).sea()) return true;
        return false;
    }

    private boolean seaCell(Cells k, int cx, int cz) {
        int i = slot(k, cx, cz);
        byte b = k.sea[i];
        if (b < 0) k.sea[i] = b = (byte) (seaGround((cx << 2) + 2, (cz << 2) + 2) ? 1 : 0);
        return b == 1;
    }

    /** Along x from cell (cx, cz): how many cells off the nearest sea cell in reach lies, or infinity. */
    private float seaRow(Cells k, int cx, int cz) {
        int i = slot(k, cx, cz);
        float r = k.seaRow[i];
        if (r == r) return r;
        r = Float.POSITIVE_INFINITY;
        for (int d = 0; d <= SEA_REACH; d++)
            if (seaCell(k, cx - d, cz) || seaCell(k, cx + d, cz)) {
                r = d;
                break;
            }
        k.seaRow[i] = r;
        return r;
    }

    /**
     * How far cell (cx, cz)'s middle lies from the nearest sea cell's middle, in blocks (straight across, exactly, worked
     * out a row at a time), or {@link #SEA_NONE} with none within {@link #SEA_REACH} cells.
     */
    private float seaCellDist(Cells k, int cx, int cz) {
        int i = slot(k, cx, cz);
        float v = k.seaDist[i];
        if (v == v) return v;
        float best = Float.POSITIVE_INFINITY;
        for (int dz = -SEA_REACH; dz <= SEA_REACH; dz++) {
            float r = seaRow(k, cx, cz + dz);
            if (r != Float.POSITIVE_INFINITY) best = Math.min(best, r * r + dz * dz);
        }
        v = best == Float.POSITIVE_INFINITY ? SEA_NONE : Math.min(SEA_NONE, (float) (4 * Math.sqrt(best)));
        k.seaDist[i] = v;
        return v;
    }

    /**
     * The column's distance to the sea and its slope: the cells' distances, straight between their middles (as the caps
     * are), so it changes smoothly along the ground and the warrens' lines bend smoothly; {@link #SEA_NONE} everywhere
     * with the sea not kept off.
     */
    private void seaColumn(Col c) {
        double[] sea = seaAt(c.x, c.z);
        c.seaD = sea[0];
        c.seaGx = sea[1];
        c.seaGz = sea[2];
    }

    /** Per thread: what {@link #seaAt} gives back. */
    private final PerThread<double[]> seaOut = PerThread.withInitial(() -> new double[3]);

    /** {@link #seaColumn}'s distance to the sea and its slope at a column, as {distance, slope along x, along z} (reused per thread). */
    private double[] seaAt(int x, int z) {
        double[] out = seaOut.get();
        out[1] = out[2] = 0;
        if (!keepSeas) {
            out[0] = SEA_NONE;
            return out;
        }
        Cells k = cells.get();
        double u = (x + 0.5 - 2) / 4.0, v = (z + 0.5 - 2) / 4.0;
        int ci = (int) Math.floor(u), cj = (int) Math.floor(v);
        double fu = u - ci, fv = v - cj;
        double a = seaCellDist(k, ci, cj), b = seaCellDist(k, ci + 1, cj), d = seaCellDist(k, ci, cj + 1), e = seaCellDist(k, ci + 1, cj + 1);
        out[0] = lerp(fv, lerp(fu, a, b), lerp(fu, d, e));
        if (out[0] >= SEA_NONE) return out;
        out[1] = lerp(fv, b - a, e - d) / 4.0;
        out[2] = lerp(fu, d - a, e - b) / 4.0;
        return out;
    }

    /**
     * How far a column lies from the sea, in blocks: from the middle of the nearest 4x4 column of the sea (an ocean, a
     * beach or a drowned coast; see {@link #seaGround}), so its nearest block lies about 2 nearer. {@link #SEA_NONE} past
     * {@link #SEA_REACH} cells, and with the sea not kept off.
     */
    public double seaDist(int x, int z) { return column(x, z).seaD; }

    /**
     * How far both fields of a sheet climb at {@code d} blocks from the sea ({@link #SEA_FAR}): a gentle climb of
     * {@link #SEA_EASE_BIAS} from SEA_FAR in to {@link #SEA_EASE}, then a steep one to {@link #SEA_BIAS} from
     * {@link #SEA_STEEP} in to {@link #SEA_NEAR}, each eased in and out.
     */
    static double seaClimb(double d) {
        return SEA_EASE_BIAS * smooth((SEA_FAR - d) / (SEA_FAR - SEA_EASE))
                + (SEA_BIAS - SEA_EASE_BIAS) * smooth((SEA_STEEP - d) / (SEA_STEEP - SEA_NEAR));
    }

    /** How fast {@link #seaClimb} rises per block nearer the sea. */
    static double seaClimbSlope(double d) {
        return SEA_EASE_BIAS * smoothSlope((SEA_FAR - d) / (SEA_FAR - SEA_EASE)) / (SEA_FAR - SEA_EASE)
                + (SEA_BIAS - SEA_EASE_BIAS) * smoothSlope((SEA_STEEP - d) / (SEA_STEEP - SEA_NEAR)) / (SEA_STEEP - SEA_NEAR);
    }

    /**
     * The warrens' distance {@code d} at a column, shut within {@link #SEA_KEEP} of the sea's nearest block, rounded off
     * over {@link #SEA_SOFT} where the two meet (only rooms wider than the bend's margin reach so far).
     */
    private static double seaKeep(Col c, double d) {
        // the sea's nearest block lies within about 4 of the middle of its nearest cell (half the cell's diagonal and the
        // blend between the cells), so the keep shuts within SEA_KEEP + 4 of that middle; a warren's open space reaches
        // no more than 10 under its distance's zero (its half height, and the roughness), so further off it changes nothing
        return c.seaD < SEA_KEEP + 4 + SEA_SOFT + 10 ? smax(d, SEA_KEEP + 4 - c.seaD, SEA_SOFT) : d;
    }

    /**
     * The cap a mouth lifts cell (cx, cz)'s to: toward 4 over its ground where the mouths' field is high under a dry
     * forest (the gate), its own cap elsewhere. It asks nothing of cells further off, so the lifted caps' slope reaches
     * no further than the caps' own.
     */
    private float lift(Cells k, int cx, int cz) {
        int i = slot(k, cx, cz);
        float v = k.lift[i];
        if (v == v) return v;
        v = k.cap[i];
        int bx = (cx << 2) + 2, bz = (cz << 2) + 2;
        Overhead.Surface s = overhead.at(bx, bz);
        if (warrens && s.cover() == Overhead.Cover.FOREST && !sea(bx, bz)) {
            double e = mouthRamp(bx, bz);
            if (e > 0) e *= gate(bx, bz, GATE_MOUTH);
            double top = s.y() + 4;
            // the ways in mixed by place (Taran, 18 Nov): where a slow field is low a mouth's tunnel keeps a roof of soil
            // ROOFED_DEPTH thick under the forest floor, opening only in patches (the caps' slope rounds each into a
            // short mouth, its roof dipping under the trees on either side); elsewhere it opens all along, a long
            // sunken way
            if (e > 0) {
                double roofed = roofed(bx, bz);
                if (roofed > 0) top = lerp(roofed * (1 - holes(bx, bz)), top, s.y() - ROOFED_DEPTH);
            }
            if (e > 0 && top > v) v = (float) lerp(e, v, top);
        }
        k.lift[i] = v;
        return v;
    }

    /**
     * Cell (cx, cz)'s cap sunk toward every lower cap in reach, or with {@code lifted} its lifted cap sunk toward every
     * lower lifted cap: the least of their caps plus {@link #ROOF_SLOPE} times the distance (along x, then z).
     */
    private float cone(Cells k, int cx, int cz, boolean lifted) {
        int i = slot(k, cx, cz);
        float v = lifted ? k.coneLift[i] : k.cone[i];
        if (v == v) return v;
        v = Float.POSITIVE_INFINITY;
        for (int dz = -ROOF_REACH; dz <= ROOF_REACH; dz++) {
            int j = slot(k, cx, cz + dz);
            float r = lifted ? k.rowLift[j] : k.rowCap[j];
            if (r != r) {
                r = Float.POSITIVE_INFINITY;
                for (int dx = -ROOF_REACH; dx <= ROOF_REACH; dx++) {
                    float c = lifted ? lift(k, cx + dx, cz + dz) : k.cap[slot(k, cx + dx, cz + dz)];
                    r = Math.min(r, c + STEP * Math.abs(dx));
                }
                if (lifted) k.rowLift[j] = r;
                else k.rowCap[j] = r;
            }
            v = Math.min(v, r + STEP * Math.abs(dz));
        }
        if (lifted) k.coneLift[i] = v;
        else k.cone[i] = v;
        return v;
    }

    /**
     * The roofs' caps at a column, straight between the cells' middles: the lower sheet's (returned) keeps under the
     * lowest ground near, 5 blocks under it and 9 under water, sinking toward lower ground in reach on a slope; the top
     * sheet's ({@link Col#cap0}) is the same but lifted to the ground over a mouth, so a mouth's tunnel falls from it on
     * the same slope. Sets {@link Col#mouth}.
     */
    private double roofCaps(Col c) {
        Cells k = cells.get();
        double u = (c.x + 0.5 - 2) / 4.0, v = (c.z + 0.5 - 2) / 4.0;
        int ci = (int) Math.floor(u), cj = (int) Math.floor(v);
        double fu = u - ci, fv = v - cj;
        double cone = lerp(fv, lerp(fu, cone(k, ci, cj, false), cone(k, ci + 1, cj, false)), lerp(fu, cone(k, ci, cj + 1, false), cone(k, ci + 1, cj + 1, false)));
        double cap = Math.min(c.low - (c.wet ? 9 : 5), cone);
        c.cap0 = cap;
        c.mouth = 0;
        int ox = c.x >> 2, oz = c.z >> 2;
        if (lift(k, ox, oz) > k.cap[slot(k, ox, oz)]) {
            double m = lerp(fv, lerp(fu, cone(k, ci, cj, true), cone(k, ci + 1, cj, true)), lerp(fu, cone(k, ci, cj + 1, true), cone(k, ci + 1, cj + 1, true)));
            if (m > cap) {
                c.cap0 = m;
                c.mouth = clamp((m - cap) / Math.max(1, c.gF + 4 - cap), 0, 1);
            }
        }
        return cap;
    }

    /** The column's hanging root (under trees), or in the snowy zone of a cold forest's warrens an icicle. */
    private void formation(Col c) {
        double pk = K2 * (rootN.noise2(c.x / 3.1, c.z / 3.1) + 0.5 * rootN.noise2(c.x / 11.0 + 7, c.z / 11.0 + 7));
        if (pk < 0.62) return;
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i]) continue;
            double q = c.wLine[i] / c.wHw[i];
            if (q > 0.85) continue;
            double ceil = c.wYc[i] + c.wHh[i] * Math.sqrt(1 - q * q);
            double floorTop = c.wYc[i] - 0.6 * c.wHh[i];
            double depth = c.gF - ceil;
            if (depth < 3) continue;
            boolean ice = c.cold && chillAt(c, ceil) < 3;
            double len = ice ? clamp((pk - 0.62) * 14, 0, 6) : clamp((pk - 0.75) * 12, 0, 4);
            if (len <= 0.3 || !ice && depth > 26) continue;
            // only from thick rock: none where the pack's caves come close over the ceiling
            if (!anchored(c.x, c.z, (int) Math.floor(ceil) + 1, 1, c.gF)) continue;
            c.fKind = ice ? ICICLE : ROOT;
            c.fBottom = Math.max(ceil - 0.5 - len, floorTop + 2.0);
            c.fTop = ceil + 1.5;
            c.hi = Math.max(c.hi, c.fTop + 1);
            return;
        }
    }

    // ------------------------------------------------------------------------------------------------ roots

    /**
     * True where a block belongs to a root strand over sheet i's ceiling or walls (0.18.6). The strands lie where the
     * zero surface of a 3D field cuts the tunnel's shell, so each runs along the rock wherever it goes, winding over a
     * ceiling and down a wall to the floor's edge, and now and then dives into the rock and comes out further on. The
     * field changes slower up and down than across, so its zero surfaces stand up and on the walls the strands mostly
     * run down. How thick they are is the column's ({@link Col#strandK}): up to two blocks across, standing out of the
     * rock by up to two along their middle, where the strands are thick, and thin as a block where they are thin. They
     * run on a little into the rock, dressed as wood there too, so they never end flat on a wall. None across a floor,
     * in the snowy zone's ice, under {@link #STRAND_DEPTH}, inside the other sheet's tunnels, or where the pack's caves
     * come near the walls (they would cut it loose).
     */
    private boolean strand(Col c, int i, int x, int y, int z) {
        if (c.strandK <= 0 || !c.wOn[i]) return false;
        double[] n = normals.get();
        // each block of a strand out of the wall rests face to face on the next one in toward the wall (along the wall's
        // normal's largest part), and so on to the wall itself, so none hangs on by an edge where the wall slopes; each
        // is judged in its own column, as it is when asked about itself
        Col at = c;
        int bx = x, by = y, bz = z;
        for (int step = 0; ; step++) {
            double e = strandBlock(at, i, bx, by, bz, step == 0, n);
            if (e != e) return false;
            if (e >= 0) return true;
            if (step == 3) return false;
            double ax = Math.abs(n[0]), ay = Math.abs(n[1]), az = Math.abs(n[2]);
            if (ay >= ax && ay >= az) by += n[1] > 0 ? 1 : -1;
            else {
                if (ax >= az) bx += n[0] > 0 ? 1 : -1;
                else bz += n[2] > 0 ? 1 : -1;
                at = bx == c.x && bz == c.z ? c : side(bx, bz);
            }
        }
    }

    /**
     * For {@link #strand}: how far a block lies out of sheet i's wall at its column (negative in the open), with the
     * wall's outward normal there in {@code n}, where the block is a part of a strand; NaN where it is none. Past the
     * first block asked about, a block in the wall will do (the strand rests on it).
     */
    private double strandBlock(Col c, int i, int x, int y, int z, boolean first, double[] n) {
        if (!c.wOn[i]) return first || othersOpen(c, x, y, z) || vaultOpen(c, 1 - i, x, y, z) || bulbOpen(c, x, y, z, 0) ? Double.NaN : 1;
        double yy = y + 0.5, hh = c.wHh[i], hw = c.wHw[i], floorTop = c.wYc[i] - 0.6 * hh;
        double dy = (yy - c.wYc[i]) / hh, dxz = c.wLine[i] / hw;
        double e = (Math.sqrt(dy * dy + dxz * dxz) - 1) * Math.min(hh, hw);
        // the walls' roughening (as warrenDist roughens them) moves them by under 0.6
        if (first && (e < -2.6 || e > 1.3)) return Double.NaN;
        if (e > -3 && e < 3) e += 0.5 * K3 * roughN.noise3(x / 6.0, y / 6.0, z / 6.0);
        if (!first && e >= 0)
            return othersOpen(c, x, y, z) || vaultOpen(c, 1 - i, x, y, z) || bulbOpen(c, x, y, z, 0) ? Double.NaN : e;
        double depth = c.gF - yy;
        if (c.strandK <= 0 || depth < 1.5 || depth > STRAND_DEPTH) return Double.NaN;
        // on the walls and ceilings only: not under the floor, nor where the floor is nearer than the wall, nor over the
        // middle of a floor (a narrow tunnel's floor lies close to its arch)
        if (e < -2.0 || e > 0.7 || floorTop - yy > e || yy < floorTop - 1 || e < 0 && yy - floorTop < 1.5 && dxz < 0.75) return Double.NaN;
        // the strand is worked out at the point of the wall under the block, straight in along the tunnel's normal, so
        // it is the same all the way out from the wall
        double nl = dxz / hw, ny = dy / hh, nn = Math.hypot(nl, ny);
        if (nn < 1e-6) return Double.NaN;
        n[0] = nl / nn * c.wNx[i];
        n[1] = ny / nn;
        n[2] = nl / nn * c.wNz[i];
        double wx = x + 0.5 - e * n[0], wy = yy - e * n[1], wz = z + 0.5 - e * n[2];
        double k = c.strandK * (depth <= STRAND_FULL ? 1 : (STRAND_DEPTH - depth) / (STRAND_DEPTH - STRAND_FULL));
        // the strands fade out and in again along their length, so they end and fork rather than net the whole vault
        double t = (0.06 + 0.12 * k) * clamp(0.5 + 1.6 * K3 * strandM.noise3(wx / 22.0 + 31, wy / 22.0, wz / 22.0 + 31), 0, 1);
        if (t <= 0.01) return Double.NaN;
        double g = Math.abs(K3 * strandN.noise3(wx / 10.0, wy / 17.0, wz / 10.0));
        if (g >= t) return Double.NaN;
        double f = g / t, out = (0.5 + 1.5 * k) * Math.sqrt(1 - f * f);
        if (e < -out) return Double.NaN;
        // (0.48.9) none out under the sky, nor in the walls there: with no roof to run on over, a strand ended as a stump of
        // wood in the grass, or as a stripe of it down a bank of soil
        if (first && underSky(c) && skyDist(c) < 1.5) return Double.NaN;
        if (c.cold && chillAt(c, yy) < 3 || othersOpen(c, x, y, z)) return Double.NaN;
        if ((c.wOn[1 - i] || c.bulb[1 - i] != null) && vaultDist(c, 1 - i, x, y, z) < -0.3) return Double.NaN;
        // none in or at the edge of a bulb's open space (0.18.9): its dome takes away the wall a strand would lie on
        if ((c.bulb[0] != null || c.bulb[1] != null) && bulbOpen(c, x, y, z, 0.6)) return Double.NaN;
        return strandSafe(c, i) ? e : Double.NaN;
    }

    private static final int SIDE_SLOTS = 16;
    /** Per thread, the columns beside the ones asked about, for the roots (side), apart from the main cache. */
    private final PerThread<Col[]> sides = PerThread.withInitial(() -> {
        Col[] a = new Col[SIDE_SLOTS];
        for (int k = 0; k < a.length; k++) a[k] = new Col();
        return a;
    });

    /**
     * A column worked out on its own copy, kept a while per thread outside the main cache (so it never pushes out a
     * column an asker holds): the next column in toward a wall, for a root strand ({@link #strand}).
     */
    private Col side(int x, int z) {
        Col c = sides.get()[((x & 3) << 2) | (z & 3)];
        if (c.valid && c.x == x && c.z == z) return c;
        c.x = x;
        c.z = z;
        c.valid = true;
        fill(c, true);
        return c;
    }

    /**
     * Whether the pack's caves keep clear of sheet i's walls at a column (asked once): rock to the pack from under the
     * floor to {@link #SEAM} + 1 over the roof, in the column and two blocks out each way, so no strand there is left
     * hanging in the pack's open space, nor kept as a stub in it.
     */
    private boolean strandSafe(Col c, int i) {
        if (pack == null) return true;
        if (c.strandSafe[i] == 0) {
            byte s = 1;
            int lo = (int) Math.floor(c.wYc[i] - 0.6 * c.wHh[i]) - 1;
            int hi = Math.min((int) Math.ceil(c.wYc[i] + c.wHh[i]) + SEAM + 1, (int) Math.floor(c.gF) - 2);
            for (int k = 0; k < 5 && s == 1; k++) {
                int nx = c.x + (k == 1 ? 2 : k == 2 ? -2 : 0), nz = c.z + (k == 3 ? 2 : k == 4 ? -2 : 0);
                for (int y = lo; y <= hi; y += 2)
                    if (pack.density(nx, y, nz) < 0) {
                        s = 2;
                        break;
                    }
            }
            c.strandSafe[i] = s;
        }
        return c.strandSafe[i] == 1;
    }

    /**
     * A twisted root pillar, where a root of the trees overhead comes down to a vault's floor: its middle, the floor and
     * roof of its room there, the girth of its core, how many strands twist round the core, and their twist.
     */
    static final class Pillar {
        final int sheet, strands;
        final double x, z, floor, ceil, girth, phase, turn;

        Pillar(int sheet, double x, double z, double floor, double ceil, double girth, double phase, double turn, int strands) {
            this.sheet = sheet;
            this.x = x;
            this.z = z;
            this.floor = floor;
            this.ceil = ceil;
            this.girth = girth;
            this.phase = phase;
            this.turn = turn;
            this.strands = strands;
        }
    }

    /** The pillars of the cells asked about lately, by cell and sheet, shared by every thread (8192: 64 x 64 cells). */
    private final SharedTable<Pillar> pillars = new SharedTable<>(13);

    /** A cell's pillar on sheet i, or null. */
    Pillar pillarOf(int cx, int cz, int i) {
        long key = ((long) cx << 33) ^ ((cz & 0xFFFFFFFFL) << 1) ^ i;
        SharedTable.Slot<Pillar> s = pillars.find(key);
        if (s != null) return s.value();
        Pillar p = makePillar(cx, cz, i);
        pillars.put(key, p);
        return p;
    }

    /**
     * Where a cell's pillar on sheet i stands, if it has one: a spot of the cell (kept off its edges) in one of the
     * forest warrens' wider rooms, off the room's middle so its way stays open and clear of its walls, under at most
     * {@link #STRAND_DEPTH} - 4 of ground, its room at least six blocks high; not over a pool, in a mouth or a link, in
     * the snowy zone, near another shape's open space or the other sheet's, or where the pack's caves come near it.
     * Reads the column on its own copy, never the cache.
     */
    private Pillar makePillar(int cx, int cz, int i) {
        long h = Hashing.mix(seed ^ 0x52007A1CL, cx, cz, i);
        for (int t = 0; t < PILLAR_TRIES; t++) {
            Pillar p = pillarTry(Hashing.mix(h, 8, t, 0), cx, cz, i);
            if (p != null) return p;
        }
        return null;
    }

    /** One try for a cell's pillar (see {@link #makePillar}). */
    private Pillar pillarTry(long h, int cx, int cz, int i) {
        int px = cx * PILLAR_CELL + 4 + (int) (Hashing.unit(Hashing.mix(h, 1, 0, 0)) * (PILLAR_CELL - 8));
        int pz = cz * PILLAR_CELL + 4 + (int) (Hashing.unit(Hashing.mix(h, 2, 0, 0)) * (PILLAR_CELL - 8));
        Col m = scratch(px, pz);
        if (!m.forest || !m.wOn[i] || m.mouth > 0.02 || m.link > 0.2) return null;
        // off the middle line toward one wall, leaving a way past it on the other side
        double lat = m.wLine[i], hw = m.wHw[i], q = lat / hw;
        if (hw < PILLAR_ROOM || lat < 1 || lat > hw - 0.5) return null;
        double ceil = m.wYc[i] + m.wHh[i] * Math.sqrt(1 - q * q), floor = m.wYc[i] - 0.6 * m.wHh[i];
        if (ceil - floor < 5.5 || m.gF - ceil < 3 || m.gF - ceil > STRAND_DEPTH - 4) return null;
        if (m.cold && chillAt(m, ceil) < 3) return null;
        // nor in or by a bulb, whose dome would leave its top hanging
        if (bulbNear(px + 0.5, pz + 0.5, i, PILLAR_REACH + 2)) return null;
        // no pool round its foot (warrenPools sinks them where this field is high)
        for (int k = 0; k < 9; k++) {
            double ax = px + (k == 0 ? 0 : 4 * Math.cos(k * Math.PI / 4)), az = pz + (k == 0 ? 0 : 4 * Math.sin(k * Math.PI / 4));
            if (K2 * poolN.noise2(ax / 9.0, az / 9.0) >= 0.25) return null;
        }
        for (int y = (int) Math.floor(floor); y <= ceil; y += 2) {
            if (m.rOn && riftDist(m, px, y, pz) < 3 || m.hOn && hallDist(m, px, y, pz) < 3 || m.sOn && sinkDist(m, px, y, pz) < 3) return null;
            if (m.wOn[1 - i] && warrenDist(m, 1 - i, px, y, pz) < 2) return null;
        }
        // the way past it: open from four to seven blocks out on the far side from its wall, at its feet and halfway up
        // (read off the columns there, which a bend or a crossing tunnel may narrow)
        int low = (int) Math.floor(floor + 1), mid = (int) Math.floor((floor + ceil) / 2);
        for (int r = 4; r <= 7; r++) {
            int bx = (int) Math.floor(px + 0.5 - r * m.wNx[i]), bz = (int) Math.floor(pz + 0.5 - r * m.wNz[i]);
            Col b = scratch(bx, bz);
            if (!b.wOn[i] || warrenDist(b, i, bx, low, bz) > -0.5 || warrenDist(b, i, bx, mid, bz) > -0.5) return null;
        }
        if (pack != null)
            for (int k = 0; k < 5; k++) {
                int nx = px + (k == 1 ? 3 : k == 2 ? -3 : 0), nz = pz + (k == 3 ? 3 : k == 4 ? -3 : 0);
                for (int y = (int) Math.floor(floor) - 2; y <= Math.min(ceil + SEAM + 1, m.gF - 2); y += 2)
                    if (pack.density(nx, y, nz) < 0) return null;
            }
        double girth = 0.75 + 0.35 * Hashing.unit(Hashing.mix(h, 3, 0, 0));
        double phase = 2 * Math.PI * Hashing.unit(Hashing.mix(h, 4, 0, 0));
        double turn = (Hashing.unit(Hashing.mix(h, 5, 0, 0)) < 0.5 ? 1 : -1) * 2 * Math.PI / (10 + 6 * Hashing.unit(Hashing.mix(h, 6, 0, 0)));
        int strands = Hashing.unit(Hashing.mix(h, 7, 0, 0)) < 0.6 ? 3 : 2;
        return new Pillar(i, px + 0.5, pz + 0.5, floor, ceil, girth, phase, turn, strands);
    }

    /** Finds the pillar within reach of a column on each sheet, once. */
    private void pillarsReady(Col c) {
        if (c.pilDone) return;
        c.pilDone = true;
        if (!c.forest || !warrens) return;
        int r = (int) Math.ceil(PILLAR_REACH);
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i]) continue;
            double best = PILLAR_REACH * PILLAR_REACH;
            for (int cx = Math.floorDiv(c.x - r, PILLAR_CELL); cx <= Math.floorDiv(c.x + r, PILLAR_CELL); cx++)
                for (int cz = Math.floorDiv(c.z - r, PILLAR_CELL); cz <= Math.floorDiv(c.z + r, PILLAR_CELL); cz++) {
                    Pillar p = pillarOf(cx, cz, i);
                    if (p == null) continue;
                    double dx = c.x + 0.5 - p.x, dz = c.z + 0.5 - p.z;
                    if (dx * dx + dz * dz < best) {
                        best = dx * dx + dz * dz;
                        c.pil[i] = p;
                    }
                }
        }
    }

    /**
     * How far a block lies from sheet i's twisted root pillar near its column (negative inside), or {@link #SOLID}
     * where none reaches: from 1.5 blocks into the floor of the pillar's room to 3 over its roof.
     */
    private double pillarAt(Col c, int i, int x, int y, int z) {
        pillarsReady(c);
        Pillar p = c.pil[i];
        if (p == null) return SOLID;
        double yy = y + 0.5;
        if (yy < p.floor - 1.5 || yy > p.ceil + 3) return SOLID;
        return pillarDist(p, x, yy, z);
    }

    /**
     * Across, how far a block lies from a pillar at height yy (negative inside): a core swaying a little as it climbs,
     * with two or three strands twisting round it; core and strands thicken and the strands spread out near the floor
     * and the roof, so the pillar stands on root feet and fans out over the roof.
     */
    static double pillarDist(Pillar p, int x, double yy, int z) {
        double t = Math.max(yy - p.floor, 0), fb = Math.exp(-t / 1.8), ft = Math.exp(-Math.max(p.ceil - yy, 0) / 1.8);
        // the twist eases off down at the feet, which spread out wide (so each layer of a foot rests on the one under it)
        double ang = p.phase + p.turn * (t - 1.8 * (1 - fb));
        double px = x + 0.5 - p.x - 0.45 * Math.cos(0.5 * ang), pz = z + 0.5 - p.z - 0.45 * Math.sin(0.5 * ang);
        double d = Math.sqrt(px * px + pz * pz) - p.girth * (1 + 0.8 * fb + 0.5 * ft);
        double orbit = 1.25 + 1.8 * fb + 0.6 * ft, rs = 0.72 * (1 + 0.5 * fb + 0.3 * ft);
        for (int k = 0; k < p.strands; k++) {
            double a = ang + 2 * Math.PI * k / p.strands;
            double sx = px - orbit * Math.cos(a), sz = pz - orbit * Math.sin(a);
            d = Math.min(d, Math.sqrt(sx * sx + sz * sz) - rs);
        }
        return d;
    }

    /**
     * True where a block is a root of sheet i: a strand or pillar, within its tunnels or up to 1.2 into their rock, or
     * one of its bulb's roots, from up in the dome's rock down into its pool's bed.
     */
    private boolean rootAt(Col c, int i, int x, int y, int z) {
        if (c.bulb[i] != null && bulbRootDist(c.bulb[i], x, y, z) < 0) return true;
        if (!c.wOn[i]) return false;
        if (strand(c, i, x, y, z)) return true;
        return c.forest && pillarAt(c, i, x, y, z) < 0 && warrenDist(c, i, x, y, z) <= 1.2;
    }

    // ------------------------------------------------------------------------------------------------ bulbs

    /**
     * A bulb (0.18.9): a round domed chamber where a Root Vault tunnel swells out, with a small pool sunk in the middle of
     * its floor and the trees' roots hanging from the dome into the water. Its middle on the tunnel's middle line, its
     * floor there (flat over its middle, see {@link #bulbFloor}) and the lowest open block over it, its radius across, the
     * middle and half height of the ellipsoid its dome is (the floor cuts it a little under the middle, so the walls
     * bulge out a little over the floor before they curve in), and its pool's radius and whether the pool's middle is two
     * blocks deep. Per root: its middle across, radius, lowest and highest block centres, the roof over it and its sway.
     */
    static final class Bulb {
        final int sheet, fl;
        final double x, z, floor, r, yc, v, pool;
        final boolean deep;
        final double[] rx, rz, rr, rLo, rHi, rCeil, rAmp, rPh, rFq;
        /** Whether the rock round the pool holds it: 0 not known yet, 1 yes, 2 no (it stays dry). Per thread, as the bulbs are. */
        byte holds;

        Bulb(int sheet, double x, double z, double floor, double r, double yc, double v, double pool, boolean deep, double[][] roots) {
            this.sheet = sheet;
            this.x = x;
            this.z = z;
            this.floor = floor;
            this.fl = (int) Math.floor(floor - 0.5) + 1;
            this.r = r;
            this.yc = yc;
            this.v = v;
            this.pool = pool;
            this.deep = deep;
            int n = roots.length;
            rx = new double[n];
            rz = new double[n];
            rr = new double[n];
            rLo = new double[n];
            rHi = new double[n];
            rCeil = new double[n];
            rAmp = new double[n];
            rPh = new double[n];
            rFq = new double[n];
            for (int k = 0; k < n; k++) {
                double[] t = roots[k];
                rx[k] = t[0];
                rz[k] = t[1];
                rr[k] = t[2];
                rLo[k] = t[3];
                rHi[k] = t[4];
                rCeil[k] = t[5];
                rAmp[k] = t[6];
                rPh[k] = t[7];
                rFq[k] = t[8];
            }
        }

        /** How far across from its middle the bulb's open space can reach, its walls' lumps and roughening and all. */
        double reach() { return r + BULB_LUMP * K3 + 1.2; }

        /** The highest block its dome or roots can reach. */
        double top() { return yc + v + BULB_LUMP * K3 + 3.5; }

        /** The pool's depth at a column: 0 off it, 1, or 2 in a deep pool's middle. */
        int poolDepth(double wobble, int x, int z) {
            double rh = Math.hypot(x + 0.5 - this.x, z + 0.5 - this.z), p = pool * wobble;
            return rh >= p ? 0 : deep && rh < 0.55 * p ? 2 : 1;
        }

        int roots() { return rx.length; }
    }

    /** The largest a bulb may be across (half), and how far out its open space may reach then. */
    private static final double BULB_MAX_R = 9.5, BULB_MAX_REACH = BULB_MAX_R + BULB_LUMP * K3 + 1.2;
    /**
     * The bulbs of the cells asked about lately, by cell and sheet, shared by every thread (8192: 64 x 64 cells, 2560
     * blocks across): a bulb costs a hundred or so columns of its own to place.
     */
    private final SharedTable<Bulb> bulbs = new SharedTable<>(13);

    /** A cell's bulb on sheet i, or null. */
    Bulb bulbOf(int cx, int cz, int i) {
        long key = ((long) cx << 33) ^ ((cz & 0xFFFFFFFFL) << 1) ^ i;
        SharedTable.Slot<Bulb> s = bulbs.find(key);
        if (s != null) return s.value();
        Bulb b = makeBulb(cx, cz, i);
        bulbs.put(key, b);
        return b;
    }

    /** The bulbs whose reach takes in a column, the nearest per sheet, and the heights they open over it. */
    private void bulbsFor(Col c) {
        int reach = (int) Math.ceil(BULB_MAX_REACH);
        for (int i = 0; i < 2; i++) {
            double best = Double.MAX_VALUE;
            for (int cx = Math.floorDiv(c.x - reach, BULB_CELL); cx <= Math.floorDiv(c.x + reach, BULB_CELL); cx++)
                for (int cz = Math.floorDiv(c.z - reach, BULB_CELL); cz <= Math.floorDiv(c.z + reach, BULB_CELL); cz++) {
                    Bulb b = bulbOf(cx, cz, i);
                    if (b == null) continue;
                    double d = Math.hypot(c.x + 0.5 - b.x, c.z + 0.5 - b.z);
                    if (d < b.reach() && d - b.r < best) {
                        best = d - b.r;
                        c.bulb[i] = b;
                    }
                }
            Bulb b = c.bulb[i];
            if (b != null) {
                c.lo = Math.min(c.lo, b.fl - 5);
                c.hi = Math.max(c.hi, b.top());
            }
        }
    }

    /** True where a bulb of sheet i lies within {@code margin} of a spot across (its edge to the spot). */
    private boolean bulbNear(double x, double z, int i, double margin) {
        int reach = (int) Math.ceil(BULB_MAX_R + margin);
        for (int cx = Math.floorDiv((int) Math.floor(x) - reach, BULB_CELL); cx <= Math.floorDiv((int) Math.floor(x) + reach, BULB_CELL); cx++)
            for (int cz = Math.floorDiv((int) Math.floor(z) - reach, BULB_CELL); cz <= Math.floorDiv((int) Math.floor(z) + reach, BULB_CELL); cz++) {
                Bulb b = bulbOf(cx, cz, i);
                if (b != null && Math.hypot(x - b.x, z - b.z) < b.r + margin) return true;
            }
        return false;
    }

    /**
     * Where a cell's bulb on sheet i lies, if it has one: a spot of the cell pulled onto the middle line of the nearest
     * forest tunnel, along one of its plain stretches (no room, mouth or link), with room for the dome under the roof cap
     * and clear of the other sheet, the other shapes, the snowy zone and, in the pack, of its caves round the pool and over
     * the dome. Reads columns on their own copies, never the cache, so it never asks for another bulb.
     */
    private Bulb makeBulb(int cx, int cz, int i) {
        if (!warrens) return null;
        // none in a cell with no forest in it (asked on a 16-block grid, which is quick)
        boolean forest = false;
        for (int k = 0; k < 9 && !forest; k++) forest = forestAt(cx * BULB_CELL + 4 + (k % 3) * 16, cz * BULB_CELL + 4 + (k / 3) * 16) > 0;
        if (!forest) return null;
        long h = Hashing.mix(seed ^ 0xB0B5C0DEL, cx, cz, i);
        for (int t = 0; t < BULB_TRIES; t++) {
            Bulb b = bulbTry(Hashing.mix(h, 9, t, 0), cx, cz, i);
            if (b != null) return b;
        }
        return null;
    }

    /** One try for a cell's bulb (see {@link #makeBulb}). */
    private Bulb bulbTry(long h, int cx, int cz, int i) {
        double px = cx * BULB_CELL + BULB_EDGE + Hashing.unit(Hashing.mix(h, 1, 0, 0)) * (BULB_CELL - 2 * BULB_EDGE);
        double pz = cz * BULB_CELL + BULB_EDGE + Hashing.unit(Hashing.mix(h, 2, 0, 0)) * (BULB_CELL - 2 * BULB_EDGE);
        // onto the nearest middle line, by the distance to it and the way out from it (a few steps, as it bends)
        Col m;
        for (int step = 0; ; step++) {
            m = scratch((int) Math.floor(px), (int) Math.floor(pz));
            double l = m.wLine[i];
            if (l < 0.75) break;
            if (step == 4 || l > 18) return null;
            px -= l * m.wNx[i];
            pz -= l * m.wNz[i];
        }
        int bx = (int) Math.floor(px), bz = (int) Math.floor(pz);
        double mx = bx + 0.5, mz = bz + 0.5;
        if (!m.forest || m.wet || !m.wOn[i] || m.mouth > 0.02 || m.link > 0.2 || m.wRoom[i] > 0.3) return null;
        // kept inside the cell by its radius, so the next cell's never runs into it
        double edge = Math.min(Math.min(mx - cx * BULB_CELL, (cx + 1) * BULB_CELL - mx), Math.min(mz - cz * BULB_CELL, (cz + 1) * BULB_CELL - mz));
        double floor = m.wYc[i] - 0.6 * m.wHh[i];
        int fl = (int) Math.floor(floor - 0.5) + 1;
        if (fl - 6 < minFloor) return null;
        // a mix of sizes, more small than large (Taran, 18 Nov: "a mix of sizes, now and then"), and always well wider
        // than the tunnel
        double r = Math.max(5.5 + 4 * Math.pow(Hashing.unit(Hashing.mix(h, 3, 0, 0)), 1.3), Math.min(m.wHw[i] + 2.5, BULB_MAX_R));
        r = Math.min(r, edge - BULB_LUMP * K3 - 0.6);
        if (r < 5) return null;
        // the dome: nearly as high as it is wide over the floor, lower where the roof cap leaves less room
        double want = (3 + 0.8 * r) * (0.9 + 0.2 * Hashing.unit(Hashing.mix(h, 4, 0, 0)));
        double margin = BULB_LUMP * K3 + 0.7;
        double cap = i == 0 ? m.cap0 : m.cap1;
        double hgt = Math.min(want, cap - margin - floor);
        if (hgt < Math.max(5.2, 0.6 * want) || floor + hgt < m.wYc[i] + m.wHh[i] + 1.5) return null;
        double a = 0.28 * hgt, v = hgt - a, yc = floor + a, apex = floor + hgt;
        if (m.cold && chillAt(m, apex) < 3) return null;
        // clear of the other sheet (more so over the dome, where the roots run up into the rock), of the other shapes
        // and of the ground's caps all round
        if (!bulbClear(m, i, mx, apex + 0.5, mz, 6) || !bulbClear(m, i, mx, floor - 2.5, mz, 3)) return null;
        for (int k = 0; k < 8; k++) {
            double ang = k * Math.PI / 4 + 0.3;
            double ox = Math.cos(ang), oz = Math.sin(ang);
            Col n = scratch((int) Math.floor(mx + r * ox), (int) Math.floor(mz + r * oz));
            if (n.wet || n.mouth > 0.05 || yc + margin > (i == 0 ? n.cap0 : n.cap1)) return null;
            if (!bulbClear(n, i, mx + r * ox, floor + 0.5, mz + r * oz, 3) || !bulbClear(n, i, mx + r * ox, yc, mz + r * oz, 3)) return null;
            Col q = scratch((int) Math.floor(mx + 0.55 * r * ox), (int) Math.floor(mz + 0.55 * r * oz));
            double y = yc + 0.835 * v;
            if (q.wet || y + margin > (i == 0 ? q.cap0 : q.cap1) || !bulbClear(q, i, mx + 0.55 * r * ox, y, mz + 0.55 * r * oz, 3)) return null;
        }
        // the pool, its middle two blocks deep in some, with nothing opening under its rock (a hall's chimney would drain it)
        double pool = (1.3 + 0.2 * r) * (0.85 + 0.3 * Hashing.unit(Hashing.mix(h, 5, 0, 0)));
        boolean deep = pool >= 2.4 && Hashing.unit(Hashing.mix(h, 6, 0, 0)) < 0.6;
        // (every column round it: a hall's chimney is only as wide as a tunnel, and a hall's distance runs up and down)
        int pr = (int) Math.ceil(pool * 1.2 + 1.5);
        for (int x = bx - pr; x <= bx + pr; x++)
            for (int z = bz - pr; z <= bz + pr; z++)
                if (Math.hypot(x - bx, z - bz) <= pr && !bulbClear(scratch(x, z), i, x + 0.5, fl - 3, z + 0.5, 3)) return null;
        if (pack != null) {
            // the pack's caves kept off the pool's rock and the dome's top, where the roots hold
            for (int k = 0; k < 9; k++) {
                double ang = k * Math.PI / 4, rr = k == 8 ? 0 : pool + 1.5;
                int x = (int) Math.floor(mx + rr * Math.cos(ang)), z = (int) Math.floor(mz + rr * Math.sin(ang));
                if (pack.density(x, fl - 2, z) < 0 || pack.density(x, fl - 5, z) < 0) return null;
            }
            for (int k = 0; k < 5; k++) {
                int x = (int) Math.floor(mx + (k == 1 ? 0.6 : k == 2 ? -0.6 : 0) * pool), z = (int) Math.floor(mz + (k == 3 ? 0.6 : k == 4 ? -0.6 : 0) * pool);
                for (int y = (int) Math.floor(apex) + 1; y <= apex + 5; y += 2) if (pack.density(x, y, z) < 0) return null;
            }
        }
        double[][] roots = m.gF - apex <= BULB_ROOT_DEPTH ? bulbRoots(Hashing.mix(h, 7, 0, 0), mx, mz, fl, yc, v, r, pool, deep) : new double[0][];
        return new Bulb(i, mx, mz, floor, r, yc, v, pool, deep, roots);
    }

    /** True where the other sheet keeps {@code gap} from a spot of a bulb's on sheet i, and the other shapes 4. */
    private boolean bulbClear(Col n, int i, double x, double y, double z, double gap) {
        int bx = (int) Math.floor(x), by = (int) Math.floor(y), bz = (int) Math.floor(z);
        if (n.wOn[1 - i] && warrenDist(n, 1 - i, bx, by, bz) < gap) return false;
        return !(n.rOn && riftDist(n, bx, by, bz) < 4 || n.hOn && hallDist(n, bx, by, bz) < 4 || n.sOn && sinkDist(n, bx, by, bz) < 4);
    }

    /** How far a height of a {@link #scratch} column lies from every tunnel, rift, hall, pit and mountain cave (0.45.9, for the pools). */
    double others(Col n, int y) {
        double d = SOLID;
        for (int i = 0; i < 2; i++) if (n.wOn[i]) d = Math.min(d, warrenDist(n, i, n.x, y, n.z));
        if (n.rOn) d = Math.min(d, riftDist(n, n.x, y, n.z));
        if (n.hOn) d = Math.min(d, hallDist(n, n.x, y, n.z));
        if (n.sOn) d = Math.min(d, sinkDist(n, n.x, y, n.z));
        return n.cliff == null ? d : Math.min(d, cliffs.dist(n.cliff, n.x, y, n.z));
    }

    /** How far a spot lies from a bulb's dome, its lumps left out (0.45.9, for the pools). */
    double shell(Bulb b, double x, double yy, double z) {
        double dx = (x - b.x) / b.r, dz = (z - b.z) / b.r, dy = (yy - b.yc) / b.v;
        return (Math.sqrt(dx * dx + dy * dy + dz * dz) - 1) * Math.min(b.r, b.v) - 0.5 * BULB_LUMP;
    }

    /** The lowest the shapes go. */
    int lowest() { return minFloor; }

    /**
     * A bulb's roots (Taran, 18 Nov: roots dipping into the pools), varied from bulb to bulb: a thick taproot into the
     * pool's middle with a few thin roots hanging short of the floor round it; or a curtain of thin roots into the water;
     * or a single thin root into it and one or two short ones. Each hangs from the dome, spreading out into its rock, and
     * sways a little as it comes down; one that dips in runs on into the pool's bed. Each is {x, z, radius, lowest and
     * highest block centre, the roof over it, sway, its phase, its rate}.
     */
    private static double[][] bulbRoots(long h, double mx, double mz, int fl, double yc, double v, double r, double pool, boolean deep) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        double style = Hashing.unit(Hashing.mix(h, 1, 0, 0)), a0 = 2 * Math.PI * Hashing.unit(Hashing.mix(h, 2, 0, 0));
        int most = pool < 2.6 ? 2 : pool < 3.1 ? 3 : 4;
        int dips, hangs;
        boolean tap = style < 0.35 && pool >= 2.3;
        if (tap) {
            dips = 1;
            hangs = (int) (3 * Hashing.unit(Hashing.mix(h, 3, 0, 0)));
        } else if (style < 0.8) {
            dips = 2 + (int) ((most - 1) * Hashing.unit(Hashing.mix(h, 3, 0, 0)));
            hangs = Hashing.unit(Hashing.mix(h, 4, 0, 0)) < 0.4 ? 1 : 0;
        } else {
            dips = 1;
            hangs = 1 + (Hashing.unit(Hashing.mix(h, 4, 0, 0)) < 0.5 ? 1 : 0);
        }
        for (int k = 0; k < dips + hangs; k++) {
            long hk = Hashing.mix(h, 10 + k, 0, 0);
            boolean dip = k < dips, thick = tap && k == 0;
            double ang = a0 + 2 * Math.PI * (k < dips ? k / (double) dips : (k - dips + 0.5) / Math.max(1, hangs))
                    + 0.6 * (Hashing.unit(Hashing.mix(hk, 1, 0, 0)) - 0.5);
            double rho = thick ? 0.25 * pool * Hashing.unit(Hashing.mix(hk, 2, 0, 0))
                    : dip ? (dips == 1 ? 0.15 : 0.35) * pool + 0.25 * pool * Hashing.unit(Hashing.mix(hk, 2, 0, 0))
                    : (0.8 + 0.4 * Hashing.unit(Hashing.mix(hk, 2, 0, 0))) * pool;
            // a thin root hangs from a block's middle, so it is mostly one block across and kinks over where it sways
            double x = mx + rho * Math.cos(ang), z = mz + rho * Math.sin(ang);
            if (!thick) {
                x = Math.floor(x) + 0.5;
                z = Math.floor(z) + 0.5;
            }
            double q = Math.min(Math.hypot(x - mx, z - mz) / r, 0.95), ceil = yc + v * Math.sqrt(1 - q * q);
            double amp = thick ? 0.25 : 0.3 + 0.25 * Hashing.unit(Hashing.mix(hk, 3, 0, 0));
            double rad = thick ? 0.95 + 0.2 * Hashing.unit(Hashing.mix(hk, 4, 0, 0)) : 0.74;
            // into the water and on into its bed (a deep pool's middle a block lower), or ending 1 to 3 blocks over the floor
            double lo = dip ? (deep && rho + amp < 0.45 * pool ? fl - 3 : fl - 2) + 0.5 : fl + 1 + (int) (3 * Hashing.unit(Hashing.mix(hk, 5, 0, 0))) + 0.5;
            if (ceil - lo < 3) continue;
            out.add(new double[]{x, z, rad, lo, ceil + 2.5, ceil, amp, 2 * Math.PI * Hashing.unit(Hashing.mix(hk, 6, 0, 0)),
                    2 * Math.PI / (9 + 6 * Hashing.unit(Hashing.mix(hk, 7, 0, 0)))});
        }
        return out.toArray(new double[0][]);
    }

    /**
     * How far a block lies from a bulb's roots (negative inside): across from each root's swaying middle, less its
     * radius, which grows as it nears the dome and spreads into it; under a root's tip or over its top, by the height
     * too.
     */
    static double bulbRootDist(Bulb b, int x, int y, int z) {
        double yy = y + 0.5, best = SOLID;
        for (int k = 0; k < b.rx.length; k++) {
            double dv = Math.max(b.rLo[k] - 0.5 - yy, yy - b.rHi[k] - 0.5);
            if (dv > 4) continue;
            double t = clamp(yy, b.rLo[k], b.rHi[k]);
            double ph = b.rPh[k] + b.rFq[k] * t;
            double ax = b.rx[k] + b.rAmp[k] * Math.cos(ph), az = b.rz[k] + b.rAmp[k] * Math.sin(ph);
            double spread = b.rr[k] > 1 ? 0.6 : 0.8;
            double rad = b.rr[k] * (1 + spread * Math.exp(-Math.max(b.rCeil[k] - t, 0) / 1.6));
            double d = Math.max(Math.hypot(x + 0.5 - ax, z + 0.5 - az) - rad, dv);
            if (d < best) best = d;
        }
        return best;
    }

    /** A bulb's dome without its floor: the ellipsoid, its walls lumpy and roughened like the tunnels' ({@code rough}). */
    private double bulbShell(Bulb b, int x, int y, int z, double rough) {
        double dx = (x + 0.5 - b.x) / b.r, dz = (z + 0.5 - b.z) / b.r, dy = (y + 0.5 - b.yc) / b.v;
        double d = (Math.sqrt(dx * dx + dy * dy + dz * dz) - 1) * Math.min(b.r, b.v);
        if (d < 4 && d > -4)
            d += (rough == rough ? rough : 0.5 * K3 * roughN.noise3(x / 6.0, y / 6.0, z / 6.0)) + BULB_LUMP * K3 * bulbN.noise3(x / 8.0, y / 8.0, z / 8.0);
        return d;
    }

    /**
     * The floor of a bulb's sheet at a column: flat at the bulb's own over its middle ({@link #BULB_FLAT} of its radius,
     * where the pool lies), easing out to the tunnels' own by its edge, so it meets them without a step.
     */
    private static double bulbFloor(Col c, int i, Bulb b, int x, int z) {
        double rh = Math.hypot(x + 0.5 - b.x, z + 0.5 - b.z) / b.r;
        return lerp(smooth((rh - BULB_FLAT) / (0.95 - BULB_FLAT)), b.floor, c.wYc[i] - 0.6 * c.wHh[i]);
    }

    /** True where a bulb of the column's is open at a block, or within {@code margin} of its open space. */
    private boolean bulbOpen(Col c, int x, int y, int z, double margin) {
        for (int i = 0; i < 2; i++) {
            Bulb b = c.bulb[i];
            if (b == null) continue;
            if (Math.max(bulbShell(b, x, y, z, Double.NaN), bulbFloor(c, i, b, x, z) - (y + 0.5)) < margin) return true;
        }
        return false;
    }

    /** The wobble of a bulb's pool's edge at a column. */
    private double poolWobble(int x, int z) { return 1 + 0.18 * K2 * bulbN.noise2(x / 3.5 + 40, z / 3.5 + 40); }

    /**
     * Whether the rock round a bulb's pool holds all of it ({@link #holds}, and the pack's caves kept off it): worked
     * out once, so a pool is whole or dry, never half there.
     */
    private boolean bulbPoolHolds(Bulb b) {
        if (b.holds == 0) {
            byte ok = 1;
            int r = (int) Math.ceil(b.pool * 1.25) + 1;
            int x0 = (int) Math.floor(b.x), z0 = (int) Math.floor(b.z);
            for (int x = x0 - r; x <= x0 + r && ok == 1; x++)
                for (int z = z0 - r; z <= z0 + r && ok == 1; z++) {
                    int depth = b.poolDepth(poolWobble(x, z), x, z);
                    for (int k = 1; k <= depth; k++) {
                        int y = b.fl - k;
                        if (bulbRootDist(b, x, y, z) < 0) continue;
                        if (!holds(x, y, z, NO_Y) || !packHolds(x, y, z)) {
                            ok = 2;
                            break;
                        }
                    }
                }
            b.holds = ok;
        }
        return b.holds == 1;
    }

    /** Signed distance to sheet i's tunnels (negative inside), without its pool, roots, bulb or anything else. */
    private double warrenDist(Col c, int i, int x, int y, int z) {
        return seaKeep(c, Math.max(tunnelShell(c, i, x, y, z, Double.NaN), (c.wYc[i] - 0.6 * c.wHh[i]) - (y + 0.5)));
    }

    /**
     * Sheet i's tunnels without their floor: the ellipse round the middle line, roughened by {@code rough} (NaN: worked
     * out here) near its wall.
     */
    private double tunnelShell(Col c, int i, int x, int y, int z, double rough) {
        double dEll = tunnelEllipse(c, i, y + 0.5);
        if (dEll < 3 && dEll > -3) dEll += rough == rough ? rough : 0.5 * K3 * roughN.noise3(x / 6.0, y / 6.0, z / 6.0);
        return dEll;
    }

    /** The ellipse of sheet i's tunnels round the middle line, at a height of a column. */
    private static double tunnelEllipse(Col c, int i, double yy) {
        double hh = c.wHh[i], hw = c.wHw[i];
        double dy = (yy - c.wYc[i]) / hh, dxz = c.wLine[i] / hw;
        if (dxz > 3 || dy > 3 || dy < -3) return (Math.max(dxz, Math.abs(dy)) - 1) * Math.min(hh, hw);
        return (Math.sqrt(dy * dy + dxz * dxz) - 1) * Math.min(hh, hw);
    }

    /**
     * Signed distance to sheet i's open space (negative inside): its tunnels and, where one reaches the column, its bulb,
     * whose floor takes over the tunnels' round it (see {@link #bulbFloor}).
     */
    private double vaultDist(Col c, int i, int x, int y, int z) {
        Bulb b = c.bulb[i];
        if (b == null) return c.wOn[i] ? warrenDist(c, i, x, y, z) : SOLID;
        double rough = 0.5 * K3 * roughN.noise3(x / 6.0, y / 6.0, z / 6.0);
        double shell = bulbShell(b, x, y, z, rough);
        if (c.wOn[i]) shell = Math.min(shell, tunnelShell(c, i, x, y, z, rough));
        return seaKeep(c, Math.max(shell, bulbFloor(c, i, b, x, z) - (y + 0.5)));
    }

    /** True where sheet i (tunnels or bulb) is open at a block. */
    private boolean vaultOpen(Col c, int i, int x, int y, int z) {
        return (c.wOn[i] || c.bulb[i] != null) && vaultDist(c, i, x, y, z) < 0;
    }

    /** The lowest open block of sheet i's floor at a column. */
    private static int floorLevel(Col c, int i) { return (int) Math.floor(c.wYc[i] - 0.6 * c.wHh[i] - 0.5) + 1; }

    /**
     * Pools in the warrens' root chambers: one block sunk under a flat stretch of floor where a fine field is high, and
     * only where no neighbour's floor lies lower and no other shape opens the rock round it (the water stays in its
     * basin, {@link #holds}).
     */
    private void warrenPools(Col c) {
        if (c.poolDone) return;
        c.poolDone = true;
        for (int i = 0; i < 2; i++) {
            c.wPool[i] = NO_Y;
            if (!c.wOn[i] || c.bulb[i] != null || c.wRoom[i] < 0.55 || c.wLine[i] > 0.7 * c.wHw[i]) continue;
            if (K2 * poolN.noise2(c.x / 9.0, c.z / 9.0) < 0.30) continue;
            int fl = floorLevel(c, i);
            if (fl > c.gF - 6) continue;
            // none where a sinkhole's keep may close the floor over it (0.31.3)
            if (c.sNear && pitKeep(c, fl) < PIT_KEEP + PIT_SOFT) continue;
            int x = c.x, z = c.z;
            boolean ok = true;
            for (int k = 0; k < 4 && ok; k++) {
                Col n = column(x + (k == 0 ? 1 : k == 1 ? -1 : 0), z + (k == 2 ? 1 : k == 3 ? -1 : 0));
                ok = n.wOn[i] && n.wLine[i] < 0.85 * n.wHw[i] && floorLevel(n, i) >= fl;
            }
            if (ok && holds(x, fl - 1, z, NO_Y) && packHolds(x, fl - 1, z)) c.wPool[i] = fl - 1;
        }
    }

    /** How far a block of a cold forest's warrens lies beyond the snowy zone round the ground (0 or less: snowy). */
    private double chillAt(Col c, double y) {
        return (c.gF - y) - 12 - 4 * K2 * chillN.noise2(c.x / 24.0, c.z / 24.0);
    }

    // ------------------------------------------------------------------------------------------------ rifts

    private boolean riftColumn(Col c) {
        if (!webLine(c)) return false;
        double x = c.x, z = c.z;
        // deep down at the bottom of the Upper Caves, never reaching the ground
        double floor = Math.max(packFloor + RIFT_FLOOR + 6 * K2 * rB.noise2(x / 140.0 + 9, z / 140.0 + 9), packFloor + RIFT_FLOOR_MIN);
        int fq = 3 * (int) Math.ceil(floor / 3.0);
        double top = Math.min(fq + RIFT_HEIGHT + 5 * K2 * rB.noise2(x / 80.0, z / 80.0), Math.min(c.gC - 24, c.low - (c.wet ? 12 : 8)));
        if (top - fq < 12) return false;
        c.rTop = top;
        c.rFloor = fq;
        c.lo = Math.min(c.lo, fq - 1);
        c.hi = Math.max(c.hi, top + 1);
        return true;
    }

    /**
     * The web's crack over a column, across: how far it lies from the crack's middle line ({@code c.rLine}) and its width's
     * scale ({@code c.rScale}), cut into separate rifts and pinched shut short of the den gates' works; false where it
     * is shut. Needs only the column's lean.
     */
    private boolean webLine(Col c) {
        double x = c.x, z = c.z;
        double[] g = grads.get();
        double wx = 14 * K2 * rD.noise2(x / 120.0, z / 120.0, g);
        double wxx = 14 * K2 * g[0] / 120.0, wxz = 14 * K2 * g[1] / 120.0;
        double wz = 14 * K2 * rD.noise2(x / 120.0 + 50, z / 120.0 + 50, g);
        double wzx = 14 * K2 * g[0] / 120.0, wzz = 14 * K2 * g[1] / 120.0;
        double f1 = rA.noise2((x + wx) / 190.0, (z + wz) / 190.0, g);
        double d1 = Math.abs(f1) / Math.max(Math.hypot(g[0] * (1 + wxx) + g[1] * wzx, g[0] * wxz + g[1] * (1 + wzz)) / 190.0, 0.53 / 190.0);
        double f2 = rB.noise2((x - wz) / 150.0 + 13, (z + wx) / 150.0 + 7, g);
        double d2 = Math.abs(f2) / Math.max(Math.hypot(g[0] * (1 - wzx) + g[1] * wxx, -g[0] * wzz + g[1] * (1 + wxz)) / 150.0, 0.53 / 150.0);
        // the second set of cracks a little narrower (by as much as the cracks were halved, 0.14: by more, its narrow
        // stretches pinch shut and leave short slots that open onto nothing)
        c.rLine = Math.min(d1, d2 + 2);
        // wider where the region leans to rifts
        c.rScale = (0.8 + 0.25 * (K2 * rB.noise2(x / 70.0 + 3, z / 70.0 + 3) + 1)) * (1 - 0.25 * c.lean);
        if (c.rLine > RIFT_REACH * c.rScale + 3) return false;
        // cut into separate rifts, each narrowing to shut where the field falls under the cut
        double cut = smooth((K2 * rE.noise2(x / RIFT_CUT_SCALE + 31, z / RIFT_CUT_SCALE + 17) - RIFT_CUT) / RIFT_CUT_EASE);
        if (cut < 0.15) return false;
        c.rScale *= cut;
        if (c.rLine > RIFT_REACH * c.rScale + 3) return false;
        // narrowing to shut short of the den gates' works, which lie as deep
        if (dens != null) {
            double keep = smooth((dens.clearance(c.x, c.z) - RIFT_KEEP) / RIFT_EASE);
            if (keep < 0.15) return false;
            c.rScale *= keep;
            if (c.rLine > RIFT_REACH * c.rScale + 3) return false;
        }
        return true;
    }

    /** Signed distance to the rift's open space (negative inside): the web's crack and a den's link, whichever is nearer. */
    private double riftDist(Col c, int x, int y, int z) {
        double d = c.rWeb ? crackDist(c, c.rLine, c.rFloor, c.rTop, c.rScale, x, y, z) : SOLID;
        return c.dOn ? Math.min(d, crackDist(c, c.dLine, c.dFloor, c.dTop, c.dScale, x, y, z)) : d;
    }

    /** Signed distance to a rift's crack (negative inside), {@code line} across from its middle line, open from floor to top. */
    private double crackDist(Col c, double line, int floor, double top, double scale, int x, int y, int z) {
        double yy = y + 0.5;
        double dV = Math.max(floor - yy, yy - top);
        if (dV > 1) return Math.max(dV, line - RIFT_REACH * scale);
        double t = clamp((yy - floor) / (top - floor), 0, 1);
        double lens = Math.sqrt(Math.sin(Math.PI * t));
        int step = (int) Math.floor((yy + c.rStep) / 6.0);
        double ledge = K3 * rC.noise3(x / 22.0, step * 1.7, z / 22.0);
        double width = (RIFT_EDGE + RIFT_BELLY * lens + 1.0 * ledge) * scale;
        double d = line - width;
        if (d < 4 && d > -4) d += 0.7 * K3 * roughN.noise3(x / 7.0 + 40, y / 7.0, z / 7.0 + 40);
        return Math.max(d, dV);
    }

    /**
     * A spring high on a rift's wall: one candidate column in each 24-block square (some squares have none) that lies in
     * the wall at some height in the crack's upper half; its block there opens and holds water that falls down the
     * wall into the stream (the only water of the shapes that flows, {@link #SPRING}). None within
     * {@link #SPRING_LINK_KEEP} of where a den's link meets the rift, whose floor steps down to the den: water running
     * along the rift's floor would run on down it.
     */
    int spring(Col c) {
        if (c.springDone) return c.springY;
        c.springDone = true;
        c.springY = NO_Y;
        if (!c.rWeb || c.dOn || c.rLine < RIFT_EDGE) return NO_Y;
        int cx = Math.floorDiv(c.x, 24), cz = Math.floorDiv(c.z, 24);
        long h = Hashing.mix(seed ^ 0x51F15EL, cx, cz, 7);
        if (Hashing.unit(h) > 0.45) return NO_Y;
        int sx = cx * 24 + 2 + (int) (Hashing.unit(Hashing.mix(h, 1, 0, 0)) * 20), sz = cz * 24 + 2 + (int) (Hashing.unit(Hashing.mix(h, 2, 0, 0)) * 20);
        if (sx != c.x || sz != c.z) return NO_Y;
        if (nearLinkEnd(sx + 0.5, sz + 0.5, SPRING_LINK_KEEP)) return NO_Y;
        // the height where the crack's plain profile reaches this column, in its upper half
        double want = (c.rLine - 0.7) / c.rScale;
        double l = (want - RIFT_EDGE) / RIFT_BELLY;
        if (l <= 0.05 || l >= 0.98) return NO_Y;
        double t = 1 - Math.asin(l * l) / Math.PI;
        int y0 = (int) Math.floor(c.rFloor + t * (c.rTop - c.rFloor));
        for (int k = 0; k < 9; k++) {
            int y = y0 + (k % 2 == 0 ? k / 2 : -(k + 1) / 2);
            if (y < c.rFloor + 5 || y > c.rTop - 4 || y > c.gF - 8) continue;
            double d = riftDist(c, c.x, y, c.z);
            if (d > 0.2 && d < 1.6 && riftDist(c, c.x, y + 1, c.z) > 0.5) {
                c.springY = y;
                return y;
            }
        }
        return NO_Y;
    }

    /**
     * The rift's stream at a column: water sunk one block under the floor wherever the floor over it is open and the rock
     * round it holds it ({@link #holds}), so each flat stretch of the stepped floor holds a long pool that stops a block
     * short of the step down (a dry lip), and no stream spills over a step or hangs over a cave.
     */
    private boolean riftPool(Col c) {
        if (c.rPoolDone) return c.rPool;
        c.rPoolDone = true;
        c.rPool = c.rWeb && !c.dOn && riftDist(c, c.x, c.rFloor, c.z) <= -0.5 && holds(c.x, c.rFloor - 1, c.z, NO_Y) && packHolds(c.x, c.rFloor - 1, c.z);
        return c.rPool;
    }

    /** How far across from where a den's link meets its rift no spring opens ({@link #spring}). */
    static final double SPRING_LINK_KEEP = 40;

    /** Whether a den's link meets its rift within r of (x, z) across. */
    private boolean nearLinkEnd(double x, double z, double r) {
        if (dens == null) return false;
        for (Den d : dens.near(x, z, LINK_SPAN + r)) {
            DenLink l = denLink(d);
            if (l != null && Math.hypot(l.meetX - x, l.meetZ - z) < r) return true;
        }
        return false;
    }

    /** -1 where the region leans to rifts, 1 to halls. */
    private double lean(int x, int z) { return hallLean(leanN, x, z); }

    public static double hallLean(Perlin field, int x, int z) {
        return clamp(1.2 * K2 * field.noise2(x / 600.0, z / 600.0), -1, 1);
    }

    // ------------------------------------------------------------------------------------------------ den links

    /** How far a den link's open space reaches across from its middle line (its widest at scale 1.3, and the roughness). */
    private static final double LINK_PAD = RIFT_REACH * 1.3 + 4;
    /** How far a den link's middle line can lie from its den's middle across: the search's reach and its bend. */
    private static final double LINK_SPAN = LINK_REACH + 70;
    /** A den link runs on this far past the middle line of the rift it meets, so the two cross rather than touch. */
    private static final double LINK_OVER = 2.5;
    /**
     * A den link sets out from its den's middle at least this far round from the way its ramp leaves (radians), so it
     * never runs up the ramp's way, and this far round from the way its den's own rift leaves for the Blue Reaches, so it
     * never runs over the rift's way down.
     */
    private static final double LINK_OFF_RAMP = Math.toRadians(55), LINK_OFF_RIFT = Math.toRadians(75);
    /** Columns are matched to the den links whose reach takes them in by tiles of this size (blocks). */
    private static final int LINK_TILE = 64;
    /** The den links planned so far, by den key; empty where no rift lies in reach. */
    private final java.util.concurrent.ConcurrentHashMap<Long, java.util.Optional<DenLink>> denLinks = new java.util.concurrent.ConcurrentHashMap<>();
    /** The den links whose reach takes in a tile, by tile. */
    private final java.util.concurrent.ConcurrentHashMap<Long, DenLink[]> linkTiles = new java.util.concurrent.ConcurrentHashMap<>();
    private static final DenLink[] NO_LINKS = new DenLink[0];

    /**
     * A Mossback den's link to the rifts (0.27.4, Taran: "have the mossback den connect to silver fern rifts"): a crack of
     * the rifts' own kind ({@link #crackDist}: their cross-section, ledges and roughness), whose middle line sets out from
     * the den's middle along the way out behind it and bends round to meet the nearest rift's crack square on, crossing a
     * little past its middle line, wandering a few blocks either way as it goes (a slow noise along it, none at its
     * ends). Its floor is the den's own across the den's ledge, then climbs in one-block steps to the rift's floor, which
     * it reaches a few blocks short of the rift, so the way from the rift down to the den walks; its top runs from about
     * {@link #RIFT_HEIGHT} over the den's floor to the rift's top, and like the rifts' keeps 24 or more under the ground.
     * It holds no stream or spring, so no water runs down it to the den. A pure function of the seed, the den and the
     * web, planned once per den ({@link #planLink}).
     */
    static final class DenLink {
        final long key;
        /** The middle line: its points across, about two blocks apart, and the arc length from the den's middle to each. */
        final double[] px, pz, ps;
        final double len;
        /** The box round the middle line, across. */
        final double minX, minZ, maxX, maxZ;
        /** The den's floor and the rift's, and the arc lengths between which the floor climbs from one to the other. */
        final int denFloor, riftFloor;
        final double climbFrom, climbTo;
        /** The top over the den's end and over the rift's, and the width's scale at each end. */
        final double denTop, riftTop, denScale, riftScale;
        /** Where it meets the rift (the rift's middle line there), for tests and the dev commands. */
        final double meetX, meetZ;

        DenLink(long key, double[] px, double[] pz, double[] ps, int denFloor, int riftFloor, double climbFrom, double climbTo,
                double denTop, double riftTop, double denScale, double riftScale, double meetX, double meetZ) {
            this.key = key;
            this.px = px;
            this.pz = pz;
            this.ps = ps;
            this.len = ps[ps.length - 1];
            double a = Double.MAX_VALUE, b = Double.MAX_VALUE, c = -Double.MAX_VALUE, d = -Double.MAX_VALUE;
            for (int i = 0; i < px.length; i++) {
                a = Math.min(a, px[i]);
                b = Math.min(b, pz[i]);
                c = Math.max(c, px[i]);
                d = Math.max(d, pz[i]);
            }
            minX = a;
            minZ = b;
            maxX = c;
            maxZ = d;
            this.denFloor = denFloor;
            this.riftFloor = riftFloor;
            this.climbFrom = climbFrom;
            this.climbTo = climbTo;
            this.denTop = denTop;
            this.riftTop = riftTop;
            this.denScale = denScale;
            this.riftScale = riftScale;
            this.meetX = meetX;
            this.meetZ = meetZ;
        }

        /** The floor at arc length s: the den's, then climbing smoothly in one-block steps, then the rift's. */
        int floorAt(double s) {
            double t = smooth((s - climbFrom) / Math.max(1, climbTo - climbFrom));
            return denFloor + (int) Math.floor((riftFloor - denFloor) * t + 0.5);
        }

        double topAt(double s) { return lerp(smooth(s / len), denTop, riftTop); }

        double scaleAt(double s) { return lerp(smooth(s / len), denScale, riftScale); }

        /** The point of the middle line nearest (x, z) across: {@code out[0]} how far it is, {@code out[1]} its arc length. */
        void nearest(double x, double z, double[] out) {
            double best = Double.MAX_VALUE, bs = 0;
            for (int i = 0; i + 1 < px.length; i++) {
                double ax = px[i], az = pz[i], dx = px[i + 1] - ax, dz = pz[i + 1] - az;
                double l2 = dx * dx + dz * dz;
                double u = l2 > 1e-12 ? ((x - ax) * dx + (z - az) * dz) / l2 : 0;
                u = u < 0 ? 0 : (u > 1 ? 1 : u);
                double qx = ax + u * dx - x, qz = az + u * dz - z, d2 = qx * qx + qz * qz;
                if (d2 < best) {
                    best = d2;
                    bs = ps[i] + u * (ps[i + 1] - ps[i]);
                }
            }
            out[0] = Math.sqrt(best);
            out[1] = bs;
        }
    }

    /** The den's link to the rifts, or null where no rift lies in reach that a link can get to. */
    DenLink denLink(Den d) {
        java.util.Optional<DenLink> l = denLinks.get(d.key());
        if (l == null) {
            l = java.util.Optional.ofNullable(planLink(d));
            java.util.Optional<DenLink> prev = denLinks.putIfAbsent(d.key(), l);
            if (prev != null) l = prev;
        }
        return l.orElse(null);
    }

    /**
     * The dens whose middle lies within r of (x, z) across and their links to the rifts (the dev commands): for each its
     * middle, then where its link meets a rift, the link's length and how far it climbs to the rift's floor (only the
     * middle where it has no link, or the rifts are off).
     */
    public java.util.List<double[]> denLinksNear(double x, double z, double r) {
        java.util.List<double[]> out = new java.util.ArrayList<>();
        if (dens == null) return out;
        for (Den d : dens.near(x, z, r)) {
            DenLink l = rifts ? denLink(d) : null;
            out.add(l == null ? new double[]{d.x(), d.z()} : new double[]{d.x(), d.z(), l.meetX, l.meetZ, l.len, l.riftFloor - l.denFloor});
        }
        return out;
    }

    /**
     * Where to stand in the link of the nearest den within r of (x, z) across that has one (the dev commands): at arc
     * length {@code along} from the den's middle (negative: that far short of its end in the rift), on its floor, facing
     * along it towards the rift: {x, floor y, z, yaw (Minecraft's: 0 facing +z, 90 facing -x), the link's length, the
     * den's middle x, z}. Null where no den within r has one.
     */
    public double[] denLinkStand(double x, double z, double r, double along) {
        if (dens == null || !rifts) return null;
        Den best = null;
        double bd = Double.MAX_VALUE;
        for (Den d : dens.near(x, z, r)) {
            double dd = Math.hypot(d.x() - x, d.z() - z);
            if (dd < bd && denLink(d) != null) {
                bd = dd;
                best = d;
            }
        }
        if (best == null) return null;
        DenLink l = denLink(best);
        double at = along < 0 ? Math.max(0, l.len + along) : Math.min(l.len, along);
        int i = 0;
        while (i + 2 < l.ps.length && at > l.ps[i + 1]) i++;
        double u = clamp((at - l.ps[i]) / Math.max(1e-9, l.ps[i + 1] - l.ps[i]), 0, 1);
        double tx = l.px[i + 1] - l.px[i], tz = l.pz[i + 1] - l.pz[i];
        return new double[]{l.px[i] + u * tx, l.floorAt(at), l.pz[i] + u * tz, Math.toDegrees(Math.atan2(-tx, tz)), l.len, best.x(), best.z()};
    }

    /**
     * The way along the link to the rifts of the den whose middle is (x, z) (its gate's upper landing), from the den out
     * to where the link meets its rift: points on its floor (where one stands) about {@code step} blocks apart, x, y, z
     * of each in turn. A Mossback with no trail of its own between its den and where it is goes home by it (0.38.4).
     * Null where that den has no link, or the rifts are off.
     */
    public int[] denLinkWay(double x, double z, double step) {
        if (dens == null || !rifts) return null;
        for (Den d : dens.near(x, z, 0.5)) {
            DenLink l = denLink(d);
            if (l == null) return null;
            int n = Math.max(2, (int) Math.ceil(l.len / step) + 1);
            int[] out = new int[3 * n];
            for (int k = 0; k < n; k++) {
                double at = l.len * k / (n - 1);
                int i = 0;
                while (i + 2 < l.ps.length && at > l.ps[i + 1]) i++;
                double u = clamp((at - l.ps[i]) / Math.max(1e-9, l.ps[i + 1] - l.ps[i]), 0, 1);
                out[3 * k] = (int) Math.floor(l.px[i] + u * (l.px[i + 1] - l.px[i]));
                out[3 * k + 1] = l.floorAt(at);
                out[3 * k + 2] = (int) Math.floor(l.pz[i] + u * (l.pz[i + 1] - l.pz[i]));
            }
            return out;
        }
        return null;
    }

    /** The den links whose reach can take in the tile of (x, z). */
    private DenLink[] linksOver(int x, int z) {
        int tx = Math.floorDiv(x, LINK_TILE), tz = Math.floorDiv(z, LINK_TILE);
        long k = ((long) tx << 32) | (tz & 0xFFFFFFFFL);
        DenLink[] a = linkTiles.get(k);
        if (a != null) return a;
        double x0 = tx * (double) LINK_TILE, z0 = tz * (double) LINK_TILE;
        java.util.List<DenLink> out = new java.util.ArrayList<>(2);
        for (Den d : dens.near(x0 + LINK_TILE * 0.5, z0 + LINK_TILE * 0.5, LINK_SPAN + LINK_PAD + LINK_TILE)) {
            DenLink l = denLink(d);
            if (l == null || l.maxX + LINK_PAD < x0 || l.minX - LINK_PAD > x0 + LINK_TILE || l.maxZ + LINK_PAD < z0 || l.minZ - LINK_PAD > z0 + LINK_TILE)
                continue;
            out.add(l);
        }
        a = out.isEmpty() ? NO_LINKS : out.toArray(new DenLink[0]);
        DenLink[] prev = linkTiles.putIfAbsent(k, a);
        return prev != null ? prev : a;
    }

    /** A den link's crack over a column (the nearest, where two reach it): {@code c.dLine}, its floor, top and scale. */
    private boolean denLinkColumn(Col c) {
        DenLink[] ls = linksOver(c.x, c.z);
        if (ls.length == 0) return false;
        double px = c.x + 0.5, pz = c.z + 0.5;
        double[] near = grads.get();
        boolean on = false;
        for (DenLink l : ls) {
            if (px < l.minX - LINK_PAD || px > l.maxX + LINK_PAD || pz < l.minZ - LINK_PAD || pz > l.maxZ + LINK_PAD) continue;
            l.nearest(px, pz, near);
            double v = near[0], at = near[1];
            double scale = l.scaleAt(at);
            if (v > RIFT_REACH * scale + 3 || on && v >= c.dLine) continue;
            int floor = l.floorAt(at);
            double top = Math.min(l.topAt(at) + 4 * K2 * rB.noise2(c.x / 80.0 + 17, c.z / 80.0 + 17), Math.min(c.gC - 24, c.low - (c.wet ? 12 : 8)));
            if (top - floor < 10) continue;
            on = true;
            c.dLine = v;
            c.dFloor = floor;
            c.dTop = top;
            c.dScale = scale;
        }
        if (on) {
            c.lo = Math.min(c.lo, c.dFloor - 1);
            c.hi = Math.max(c.hi, c.dTop + 1);
        }
        return on;
    }

    /**
     * A column worked out only as far as the web's crack needs (its coarse and lowest ground, the sea, its lean): what the
     * den links' planning reads, so planning one never asks for another.
     */
    private Col probe(int x, int z) {
        Col c = new Col();
        c.x = x;
        c.z = z;
        c.valid = true;
        c.fineLo = Double.NaN;
        c.gC = coarseGround(x, z);
        c.low = lowGround(x, z);
        c.wet = sea(x, z);
        c.lean = lean(x, z);
        c.lo = 1e9;
        c.hi = -1e9;
        c.rWeb = rifts && riftColumn(c);
        return c;
    }

    /**
     * A column worked out only as far as the warrens go, on its own copy: what the mountains' caves look for their way on in,
     * so planning one never asks for another ({@link CliffCaves}).
     */
    Col warrenAt(int x, int z) {
        Col c = new Col();
        c.x = x;
        c.z = z;
        c.valid = true;
        ground(c);
        c.lo = 1e9;
        c.hi = -1e9;
        seaColumn(c);
        pitNear(c);
        warrenColumn(c);
        return c;
    }

    /**
     * Plans a den's link: the rifts' cracks open at full width within {@link #LINK_REACH} of the den (on a
     * {@link #LINK_STEP}-block grid, near their middle lines), cheapest first (the distance, half again for a rift ahead of
     * the den rather than behind it), each stretch of crack tried once, up to {@link #LINK_TRIES}; the first a link can
     * reach ({@link #tryLink}) is the one. Null where none can be reached.
     */
    private DenLink planLink(Den d) {
        int r = (int) LINK_REACH;
        java.util.List<double[]> found = new java.util.ArrayList<>();
        Col c = new Col();
        for (int gx = -r; gx <= r; gx += LINK_STEP)
            for (int gz = -r; gz <= r; gz += LINK_STEP) {
                double dist = Math.hypot(gx, gz);
                if (dist < LINK_MIN || dist > LINK_REACH) continue;
                c.x = (int) Math.floor(d.x() + gx);
                c.z = (int) Math.floor(d.z() + gz);
                c.lean = lean(c.x, c.z);
                if (!webLine(c) || c.rLine > LINK_STEP * 0.6 || c.rScale < 0.7) continue;
                double cos = (gx * d.backX() + gz * d.backZ()) / dist;
                found.add(new double[]{c.x, c.z, dist * (1.25 - 0.25 * cos)});
            }
        found.sort(java.util.Comparator.comparingDouble((double[] a) -> a[2]).thenComparingDouble(a -> a[0]).thenComparingDouble(a -> a[1]));
        java.util.List<double[]> tried = new java.util.ArrayList<>();
        for (double[] k : found) {
            if (tried.size() >= LINK_TRIES) break;
            boolean seen = false;
            for (double[] o : tried) if (Math.hypot(o[0] - k[0], o[1] - k[1]) < 24) { seen = true; break; }
            if (seen) continue;
            tried.add(k);
            DenLink l = tryLink(d, (int) k[0], (int) k[1]);
            if (l != null) return l;
        }
        return null;
    }

    /**
     * A link from den d to the rift near (x, z), or null where the rift there is too low to walk under, the climb to its
     * floor too steep, or the link's way would pass within {@link #LINK_KEEP} of another den's works (or its own ramp or
     * way down) or keep less than 16 blocks between its floor and the cap 24 under the ground.
     */
    private DenLink tryLink(Den d, int x, int z) {
        // the rift there, on its crack's middle line
        Col best = null;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++) {
                Col q = probe(x + dx, z + dz);
                if (q.rWeb && (best == null || q.rLine < best.rLine)) best = q;
            }
        if (best == null || best.rTop - best.rFloor < 20 || best.rScale < 0.7) return null;
        double ex = best.x + 0.5, ez = best.z + 0.5;
        // the way its middle line runs there, and across it towards the den
        double[] along = crackWay(best.x, best.z);
        double nx = -along[1], nz = along[0];
        if ((d.x() - ex) * nx + (d.z() - ez) * nz < 0) {
            nx = -nx;
            nz = -nz;
        }
        for (double a : setOuts(d, ex - d.x(), ez - d.z())) {
            DenLink l = linkAlong(d, best, ex, ez, nx, nz, Math.cos(a), Math.sin(a));
            if (l != null) return l;
        }
        return null;
    }

    /**
     * The ways a den's link may set out from its den's middle towards a rift that lies (tx, tz) away across, as angles,
     * best first: straight at it where that is clear of the den's ramp and rift ({@link #LINK_OFF_RAMP},
     * {@link #LINK_OFF_RIFT}), else the clear ways nearest it on either side, so a rift ahead of the den is reached
     * round one side of it or the other.
     */
    private static double[] setOuts(Den d, double tx, double tz) {
        double want = Math.atan2(tz, tx);
        double rift = Math.atan2(-d.backZ(), -d.backX()), ramp = Math.atan2(d.rampZ(), d.rampX());
        double[] cand = {want, rift + LINK_OFF_RIFT, rift - LINK_OFF_RIFT, ramp + LINK_OFF_RAMP, ramp - LINK_OFF_RAMP};
        double[] ok = new double[cand.length];
        int n = 0;
        for (double a : cand) {
            if (turn(a, rift) < LINK_OFF_RIFT - 1e-6 || turn(a, ramp) < LINK_OFF_RAMP - 1e-6) continue;
            ok[n++] = a;
        }
        // the clear way nearest the way to the rift first, then the nearest of the rest that turns off another way
        double first = Double.NaN, second = Double.NaN;
        for (int i = 0; i < n; i++) if (Double.isNaN(first) || turn(ok[i], want) < turn(first, want)) first = ok[i];
        if (Double.isNaN(first)) return new double[0];
        for (int i = 0; i < n; i++) {
            if (turn(ok[i], first) < Math.toRadians(30)) continue;
            if (Double.isNaN(second) || turn(ok[i], want) < turn(second, want)) second = ok[i];
        }
        return Double.isNaN(second) || turn(second, want) > Math.toRadians(120) ? new double[]{first} : new double[]{first, second};
    }

    /** The angle between two ways (radians, 0 to pi). */
    private static double turn(double a, double b) { return Math.abs(Math.IEEEremainder(a - b, 2 * Math.PI)); }

    /**
     * A link from den d setting out along (ux, uz) to the rift whose middle line {@code best} lies on at (ex, ez), meeting
     * it square on from the den's side (nx, nz); null where the climb to the rift's floor is too steep or the way is not
     * clear ({@link #tryLink}).
     */
    private DenLink linkAlong(Den d, Col best, double ex, double ez, double nx, double nz, double ux, double uz) {
        double sx = d.x(), sz = d.z();
        double span = Math.hypot(ex - sx, ez - sz);
        double k1 = clamp(0.4 * span, 14, 60), k2 = clamp(0.3 * span, 10, 40);
        double p1x = sx + ux * k1, p1z = sz + uz * k1, p2x = ex + nx * k2, p2z = ez + nz * k2;
        double p3x = ex - nx * LINK_OVER, p3z = ez - nz * LINK_OVER;
        // the curve, finely, its length, then its wander along its normal, none at its ends
        int n = 200;
        double[] cx = new double[n + 1], cz = new double[n + 1], cs = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n;
            cx[i] = bez(sx, p1x, p2x, p3x, t);
            cz[i] = bez(sz, p1z, p2z, p3z, t);
            if (i > 0) cs[i] = cs[i - 1] + Math.hypot(cx[i] - cx[i - 1], cz[i] - cz[i - 1]);
        }
        double len0 = cs[n];
        double amp = Math.min(6, 0.06 * len0);
        double phase = 1000 * Hashing.unit(Hashing.mix(seed ^ 0x4C494E4B44454EL, d.key(), 0, 0));
        double[] wx = new double[n + 1], wz = new double[n + 1];
        for (int i = 0; i <= n; i++) {
            int a = Math.max(0, i - 1), b = Math.min(n, i + 1);
            double tx = cx[b] - cx[a], tz = cz[b] - cz[a], tl = Math.max(1e-9, Math.hypot(tx, tz));
            double w = amp * K2 * roughN.noise2(cs[i] / 26.0 + phase, phase) * Math.sin(Math.PI * cs[i] / len0);
            wx[i] = cx[i] - tz / tl * w;
            wz[i] = cz[i] + tx / tl * w;
        }
        // resampled about two blocks apart, with its arc length
        java.util.List<double[]> pts = new java.util.ArrayList<>();
        pts.add(new double[]{wx[0], wz[0], 0});
        double run = 0, last = 0;
        for (int i = 1; i <= n; i++) {
            run += Math.hypot(wx[i] - wx[i - 1], wz[i] - wz[i - 1]);
            if (run - last >= 2 || i == n) {
                pts.add(new double[]{wx[i], wz[i], run});
                last = run;
            }
        }
        int m = pts.size();
        double[] px = new double[m], pz = new double[m], ps = new double[m];
        for (int i = 0; i < m; i++) {
            px[i] = pts.get(i)[0];
            pz[i] = pts.get(i)[1];
            ps[i] = pts.get(i)[2];
        }
        double len = ps[m - 1];
        // the floor climbs from the den's across its ledge to the rift's a few blocks short of the rift: never steeper
        // than two blocks up in three along at its steepest (the smooth step's middle), so it walks in one-block steps
        double from = d.radius(), to = len - 8;
        int riftFloor = best.rFloor;
        if (to - from < 12 || (riftFloor - d.floor()) * 1.5 > 0.67 * (to - from)) return null;
        DenLink l = new DenLink(d.key(), px, pz, ps, d.floor(), riftFloor, from, to, d.floor() + RIFT_HEIGHT, best.rTop, 0.95,
                clamp(best.rScale, 0.8, 1.25), ex, ez);
        // its way keeps clear of the other dens' works and its own ramp and way down, never comes back over its den's
        // ledge once off it, and keeps deep enough under the ground
        for (int i = 0; i < m; i++) {
            if (ps[i] < d.radius() + 4) continue;
            if (ps[i] >= d.radius() + 8 && Math.hypot(px[i] - sx, pz[i] - sz) < d.radius() + LINK_LEDGE_KEEP) return null;
            int qx = (int) Math.floor(px[i]), qz = (int) Math.floor(pz[i]);
            if (dens.clearanceFor(d.key(), qx, qz) < LINK_KEEP) return null;
            if (i % 3 == 0) {
                double cap = Math.min(coarseGround(qx, qz) - 24, lowGround(qx, qz) - (sea(qx, qz) ? 12 : 8));
                if (cap - l.floorAt(ps[i]) < 16) return null;
            }
        }
        return l;
    }

    /** The way a rift's crack runs at a column on or near its middle line: a unit vector across (either way along it). */
    private double[] crackWay(int x, int z) {
        Col c = new Col();
        double best = Double.MAX_VALUE, ba = 0;
        for (int k = 0; k < 32; k++) {
            double a = Math.PI * k / 32;
            double sum = 0;
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                c.x = (int) Math.floor(x + 0.5 + sgn * 6 * Math.cos(a));
                c.z = (int) Math.floor(z + 0.5 + sgn * 6 * Math.sin(a));
                c.lean = lean(c.x, c.z);
                sum += webLine(c) ? c.rLine : 20;
            }
            if (sum < best) {
                best = sum;
                ba = a;
            }
        }
        return new double[]{Math.cos(ba), Math.sin(ba)};
    }

    private static double bez(double p0, double p1, double p2, double p3, double t) {
        double u = 1 - t;
        return u * u * u * p0 + 3 * u * u * t * p1 + 3 * u * t * t * p2 + t * t * t * p3;
    }

    // ------------------------------------------------------------------------------------------------ halls

    /**
     * How much taller the halls stand than they did until 0.33.6 (about 10 to 25 blocks then, 13 to 32 now; Taran,
     * 2026-12-02: "make them look pretty"), for longer, grander views and room for the stalactites. The Frost Fern
     * Grotto's halls share the shape and grow with them.
     */
    static final double HALL_TALL = 1.3;

    /** Also read by the surface, without asking the caves for the ground they depend on. */
    public static double hallField(Perlin broad, Perlin fine, double x, double z, double lean) {
        return K2 * (broad.noise2(x / 110.0, z / 110.0) + 0.25 * fine.noise2(x / 30.0, z / 30.0)) - 0.30 + 0.15 * lean;
    }

    private boolean hallColumn(Col c) {
        double x = c.x, z = c.z;
        // more halls where the region leans to them
        double m = hallField(hA, hB, x, z, c.lean);
        if (m <= 0) return false;
        double H = HALL_TALL * (16 + 8 * K2 * hC.noise2(x / 60.0, z / 60.0)) * smooth(m / 0.10);
        double cy = c.gC - 72 + 12 * K2 * hC.noise2(x / 150.0 + 40, z / 150.0 + 40);
        cy = Math.min(cy, c.gC - 30 - 0.55 * H);
        if (cy < minFloor + 3 + 0.45 * H) return false;
        double floorRaw = cy - 0.45 * H;
        double ceil = Math.min(cy + 0.55 * H + 2 * K2 * hE.noise2(x / 18.0, z / 18.0) * Math.min(1, H / 8), c.low - 14);
        // floors settle into terraces three blocks high; under cold ground (the Frost Fern Grotto) they lie smooth, at
        // about the terraces' mean height (Taran, 2026-11-17: no steps like the Ivory Root Cavern's)
        double fv = floorRaw + 2.5 * (K2 * hD.noise2(x / 26.0, z / 26.0) + 1);
        int hf = c.cold ? (int) Math.floor(fv) - 1 : 3 * (int) Math.floor(fv / 3.0);
        if (ceil - hf < 2.0) return false;
        c.hFloor = hf;
        c.hCeil = ceil;
        c.hH = H;
        if (c.cold) {
            // icicles under cold ground where a fine field peaks, leaving headroom
            double pk = K2 * (hS.noise2(x / 5.0 + 40, z / 5.0 + 40) + 0.4 * hS.noise2(x / 2.3, z / 2.3));
            double len = Math.min(clamp((pk - 0.55) * 22, 0, 8), ceil - hf - 5);
            if (len > 0.5) {
                c.stalBottom = ceil - 1.5 - len;
                c.stalTip = (int) Math.ceil(c.stalBottom - 0.5);
            }
        } else {
            // the Ivory Root Cavern's stalactites: slender cones in groves (see cone), leaving headroom; a stalagmite
            // under some
            double len = Math.min(cone(c), ceil - hf - 5);
            if (len > 0.5) {
                c.stalBottom = ceil - 1.5 - len;
                c.stalTip = (int) Math.ceil(c.stalBottom - 0.5);
                if (c.coneMite) {
                    double mite = Math.min(CONE_MITE * len, c.stalBottom - hf - 3.5);
                    if (mite >= 1) c.miteTop = hf + (int) Math.floor(mite) - 1;
                }
            }
            // round a long cone the air stays near the rock, so the built world keeps all of it (CONE_NEAR)
            double near = Math.min(c.coneNearLen, ceil - hf - 5);
            if (near > CONE_FINE) {
                c.fineLo = c.coneNearMite && CONE_MITE * near > CONE_FINE ? hf - 1 : ceil - 1.5 - near - 8;
                c.fineHi = ceil + 1;
            }
        }
        // chimneys: here and there under a tunnel of the lower warren sheet the ceiling rises in a shaft to the tunnel's
        // floor, so the halls open onto the warrens (water from the tunnel's pools falls down them)
        if (c.wOn[1]) {
            double q = c.wLine[1] / c.wHw[1];
            // (0.14: about twice as many as 0.13 had, now the rifts, halved and since 0.14.1 deep down, seldom reach the halls)
            double t = smooth((K2 * hK.noise2(x / 20.0, z / 20.0) + 0.05) / 0.2) * smooth((0.9 - q) / 0.5);
            double floor1 = c.wYc[1] - 0.6 * c.wHh[1];
            if (t > 0 && floor1 > ceil) {
                ceil = lerp(t, ceil, floor1 + 2.5);
                c.hCeil = ceil;
                if (t > 0.05) {
                    c.stalBottom = Double.NaN;
                    c.miteTop = NO_Y;
                }
            }
        }
        // stalactites only under thick rock and stalagmites only on it: none where the pack's caves come close
        if (!Double.isNaN(c.stalBottom) && !anchored(c.x, c.z, (int) Math.floor(c.hCeil) + 1, 1, c.gF)) {
            c.stalBottom = Double.NaN;
            c.miteTop = NO_Y;
        }
        if (c.miteTop != NO_Y && !anchored(c.x, c.z, hf - 1, -1, c.gF)) c.miteTop = NO_Y;
        c.lo = Math.min(c.lo, hf - 2);
        c.hi = Math.max(c.hi, ceil + 3);
        return true;
    }

    /*
     * The Ivory Root Cavern's stalactites (0.33.6; Taran, 2026-12-02: "Can you touch up the Ivory Root Caverns generation
     * to make them look pretty?"). Until then a column hung a stalactite wherever a fine field peaked, so they came as
     * lumps a few blocks across with flat bottoms. Now each is a slender cone: a block jittered in each cell of a
     * CONE_CELL grid may hang one from its middle, a slow field gathering them into groves with bare ceiling between (as
     * in the cavern's picture); each is CONE_MIN to CONE_MAX long, its base about a fifth of its length plus one across,
     * tapering to a one-block point. Under about one in three a stalagmite rises to under half its length. Their lower
     * part is white calcite, the rest cream limestone ({@link #formationOf}). The hall's air round a long one stays near
     * the rock (CONE_NEAR), or the blend between the noise cells' corners (UpperFine) cut it off about five blocks under
     * the ceiling.
     */
    /** The cones' grid, in blocks, and their shortest and longest lengths. */
    static final int CONE_CELL = 4;
    static final double CONE_MIN = 4, CONE_MAX = 14;
    /** How a cone narrows to its point (1 a straight cone, more a slenderer one), and its base's radius per block of length. */
    static final double CONE_TAPER = 1.6, CONE_BASE = 0.17;
    /** The share of cones with a stalagmite under them, and how tall it stands against the cone over it. */
    static final double CONE_MITE_SHARE = 0.35, CONE_MITE = 0.45;
    /** The share of a stalactite (or stalagmite) at its point that is white. */
    static final double CONE_WHITE = 0.35;
    /**
     * A cone or stalagmite longer than CONE_FINE keeps the hall's air within CONE_REACH of its middle, from 8 under its
     * point up to the ceiling (or the whole height, with a stalagmite), no further from the rock than CONE_NEAR: on the
     * density scale (8 blocks a unit) inside the band UpperFine works out block by block, at every corner of every noise
     * cell its blocks lie in (a block within 1.5 of the middle has its cell's corners within 7.2).
     */
    static final double CONE_FINE = 4, CONE_REACH = 7.5, CONE_NEAR = 4;

    /**
     * How long the cone over a column hangs there (0 for none): the longest of the cones whose base takes the column in,
     * at its distance from that cone's middle. Sets {@code c.coneMite} from that cone, and {@code c.coneNear},
     * {@code c.coneNearLen} and {@code c.coneNearMite} from the nearest cone longer than {@link #CONE_FINE} within
     * {@link #CONE_REACH} of the column (or {@code coneNear} infinite).
     */
    private double cone(Col c) {
        double px = c.x + 0.5, pz = c.z + 0.5;
        int gx = Math.floorDiv(c.x, CONE_CELL), gz = Math.floorDiv(c.z, CONE_CELL);
        double best = 0;
        boolean mite = false;
        c.coneNear = Double.POSITIVE_INFINITY;
        c.coneNearLen = 0;
        c.coneNearMite = false;
        for (int i = gx - 2; i <= gx + 2; i++) for (int j = gz - 2; j <= gz + 2; j++) {
            long h = Hashing.mix(seed ^ 0x53544C4143L, i, j, 0);
            // the middle of a block, so the column under it hangs the whole length to a one-block point
            double cx = Math.floor((i + 0.15 + 0.7 * Hashing.unit(Hashing.mix(h, 1, 0, 0))) * CONE_CELL) + 0.5;
            double cz = Math.floor((j + 0.15 + 0.7 * Hashing.unit(Hashing.mix(h, 2, 0, 0))) * CONE_CELL) + 0.5;
            double d = Math.hypot(px - cx, pz - cz);
            if (d >= CONE_REACH && d >= 1 + CONE_BASE * CONE_MAX) continue;
            // the groves: a slow field over the cones' middles, so a cone is all there or not at all
            double grove = K2 * hS.noise2(cx / 36.0 + 70, cz / 36.0 + 70);
            if (Hashing.unit(h) >= clamp(0.30 + 0.6 * grove, 0.05, 0.9)) continue;
            double u = Hashing.unit(Hashing.mix(h, 3, 0, 0));
            double len = CONE_MIN + (CONE_MAX - CONE_MIN) * Math.pow(u, 1.3) * (0.7 + 0.3 * clamp(grove + 0.5, 0, 1));
            boolean m = Hashing.unit(Hashing.mix(h, 4, 0, 0)) < CONE_MITE_SHARE;
            if (len > CONE_FINE && d < CONE_REACH && d < c.coneNear) {
                c.coneNear = d;
                c.coneNearLen = len;
                c.coneNearMite = m;
            }
            double rad = 1 + CONE_BASE * len;
            if (d >= rad) continue;
            double l = len * Math.pow(1 - d / rad, CONE_TAPER);
            if (l > best) {
                best = l;
                mite = m;
            }
        }
        c.coneMite = mite;
        return best;
    }

    /** Signed distance to the hall's open space (negative inside), without its pools and formations. */
    private double hallDist(Col c, int x, int y, int z) {
        double yy = y + 0.5;
        double dF = c.hFloor - yy;
        double dC = yy - c.hCeil;
        if (dC > -4 && dC < 4) dC -= 1.5 * K3 * roughN.noise3(x / 12.0 + 90, y / 8.0, z / 12.0 + 90);
        return Math.max(dF, dC);
    }

    /**
     * A pool sunk into a terrace, where a fine field is high, and since 0.33.6 wherever the floor dips (the slow field that
     * sets the terraces is low, {@link #HALL_LAKE}), so the low parts of a hall hold a lake that its terraces step down
     * into (not under cold ground, whose floor lies smooth); never where a neighbour's floor lies lower, which leaves each
     * pool a lip of rock at the terrace's edge. One block deep at its edge, deeper inside ({@link #hallPoolDepth}).
     */
    private boolean hallPool(Col c) {
        if (c.hPoolDone) return c.hPool;
        c.hPoolDone = true;
        c.hPool = false;
        if (!poolHere(c)) return false;
        for (int k = 0; k < 4; k++) {
            Col n = column(c.x + (k == 0 ? 1 : k == 1 ? -1 : 0), c.z + (k == 2 ? 1 : k == 3 ? -1 : 0));
            if (!poolBeside(c, n)) return false;
        }
        c.hPool = holds(c.x, c.hFloor - 1, c.z, NO_Y) && packHolds(c.x, c.hFloor - 1, c.z);
        return c.hPool;
    }

    /** A hall pool's own test at a column: room over the floor, no stalagmite, and the pool field high or the floor low. */
    private boolean poolHere(Col c) {
        if (!c.hOn || c.hCeil - c.hFloor < 5 || c.miteTop != NO_Y) return false;
        double pf = K2 * (hE.noise2(c.x / 9.0, c.z / 9.0) + 0.5 * hD.noise2(c.x / 4.0 + 5, c.z / 4.0 + 5)) + 0.1 * c.lean;
        return !(pf < 0.25 && (c.cold || -K2 * hD.noise2(c.x / 26.0, c.z / 26.0) < HALL_LAKE));
    }

    /** True where a column {@code n} beside a hall pool's lets it stand: hall, its floor no lower, no rift under it. */
    private boolean poolBeside(Col c, Col n) {
        return n.hOn && n.hFloor >= c.hFloor && n.hCeil - n.hFloor >= 3 && !(n.rOn && riftDist(n, n.x, c.hFloor - 1, n.z) < 0.5);
    }

    /** Where the terraces' slow field lies under minus this, a hall's floor holds a lake (0.33.6, {@link #hallPool}). */
    static final double HALL_LAKE = 0.3;
    /** The deepest a hall's pool gets, in blocks (0.33.6; one block until then). */
    static final int HALL_POOL_DEEP = 3;

    /**
     * How deep a hall's pool is at a column (0.33.6): one block where any column round it is not pool on its terrace, two
     * where every one is, and so on out to {@link #HALL_POOL_DEEP}, so a pool deepens from its rim to its middle. One
     * block under cold ground.
     */
    private int hallPoolDepth(Col c) {
        if (c.cold) return 1;
        int x = c.x, z = c.z, f = c.hFloor;
        for (int ring = 1; ring < HALL_POOL_DEEP; ring++) {
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                Col n = column(x + dx, z + dz);
                if (!n.hOn || n.hFloor != f || !hallPool(n)) return ring;
            }
        }
        return HALL_POOL_DEEP;
    }

    /*
     * The Ivory Root Cavern's waterfalls (0.33.6; Taran, 2026-12-02: "make them look pretty", after the cavern's picture
     * with its fall into the lake). Water pours from a notch in the ceiling straight down into the deep middle of a lake,
     * so it lands in still water and never runs over the floor: in each FALL_CELL square, if the square keeps one (a share
     * FALL_SITE_SHARE of them), points are tried in turn and the first over a lake HALL_POOL_DEEP blocks deep with the
     * ceiling FALL_DROP or more over it keeps the fall, one to three blocks wide. The spring is the first block of rock over
     * the hall in each of its columns (a SPRING, the only water of the halls that flows). Not under cold ground.
     */
    /** The falls' squares, the share of them that keep one, the points tried in each, the least drop to the lake. */
    static final int FALL_CELL = 40, FALL_TRIES = 32, FALL_DROP = 10;
    static final double FALL_SITE_SHARE = 0.75;

    /** The falls found so far, per thread, by square: a direct-mapped cache of squares' keys and their falls {x, z, way, width}. */
    private final PerThread<long[]> fallKeys = PerThread.withInitial(() -> {
        long[] a = new long[SPRING_SLOTS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final PerThread<int[]> fallAt = PerThread.withInitial(() -> new int[4 * SPRING_SLOTS]);
    /** Per thread, a cache of its own for the falls' search, so working columns out there never pushes out an asker's. */
    private final PerThread<Col[]> fallCols = PerThread.withInitial(() -> {
        Col[] a = new Col[1024];
        for (int i = 0; i < a.length; i++) a[i] = new Col();
        return a;
    });

    /**
     * {@link #hallFall} where a fall's spring could be at this height (FALL_DROP or more over the floor), else NO_Y. The
     * shapes ask this way: the rock checks round a pool ask about the blocks beside and under its water, so they never
     * ask a fall's while its own pool is being worked out (which would read that pool as none).
     */
    private int fallAt(Col c, int y) { return y >= c.hFloor + FALL_DROP ? hallFall(c) : NO_Y; }

    /** The height of the spring of a hall's waterfall at a column, or NO_Y where none is. */
    int hallFall(Col c) {
        if (c.hFallDone) return c.hFallY;
        c.hFallDone = true;
        c.hFallY = NO_Y;
        if (!c.hOn || c.cold || !Double.isNaN(c.stalBottom)) return NO_Y;
        int[] f = fallOf(Math.floorDiv(c.x, FALL_CELL), Math.floorDiv(c.z, FALL_CELL));
        if (f == null) return NO_Y;
        boolean alongX = f[2] == 0;
        int along = alongX ? c.x - f[0] : c.z - f[1], across = alongX ? c.z - f[1] : c.x - f[0];
        if (across != 0 || along < 0 || along >= f[3]) return NO_Y;
        // over the lake's deep water (two blocks or more), as the rock round it truly holds it
        if (!hallPool(c) || hallPoolDepth(c) < 2) return NO_Y;
        int y = fallSpring(c);
        if (y == NO_Y || !anchored(c.x, c.z, y + 1, 1, c.gF)) return NO_Y;
        c.hFallY = y;
        return y;
    }

    /** The fall the square (sx, sz) keeps, {x, z, way (0 along x, 1 along z), width}, or null (cached per thread). */
    private int[] fallOf(int sx, int sz) {
        long key = ((long) sx << 32) ^ (sz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 58);
        long[] keys = fallKeys.get();
        int[] at = fallAt.get();
        if (keys[slot] != key) {
            int[] f = findFall(sx, sz);
            keys[slot] = key;
            at[4 * slot + 3] = 0;
            if (f != null) System.arraycopy(f, 0, at, 4 * slot, 4);
        }
        return at[4 * slot + 3] == 0 ? null : new int[]{at[4 * slot], at[4 * slot + 1], at[4 * slot + 2], at[4 * slot + 3]};
    }

    /**
     * The first block of rock over a hall column's open space, where a fall's spring would open, if the drop from it to
     * the floor is FALL_DROP or more and no other shape is open there; else NO_Y. Reads the column alone.
     */
    private int fallSpring(Col c) {
        int y = c.hFloor + 1;
        while (y < c.hCeil + 4 && hallDist(c, c.x, y, c.z) < 0) y++;
        if (hallDist(c, c.x, y, c.z) < 0 || y - c.hFloor < FALL_DROP) return NO_Y;
        // a warren's chimney or a rift open over it would leave the water hanging in their air
        for (int i = 0; i < 2; i++) if (c.wOn[i] && vaultDist(c, i, c.x, y, c.z) < 1) return NO_Y;
        if (c.rOn && riftDist(c, c.x, y, c.z) < 1) return NO_Y;
        return y;
    }

    /**
     * Where the square (sx, sz) keeps its fall, {x, z, way (0 along x, 1 along z), width}, or null. Works its columns out
     * in a cache of its own ({@link #fallCols}), so the asker's columns stay put; the pools there are the shapes' alone
     * (the rock round them is checked at the fall's own columns, {@link #hallFall}).
     */
    private int[] findFall(int sx, int sz) {
        long h = Hashing.mix(seed ^ 0x46414C4CL, sx, sz, 5);
        if (Hashing.unit(h) >= FALL_SITE_SHARE) return null;
        Cols mine = cols.get();
        Col[] saved = mine.now;
        mine.now = fallCols.get();
        try {
            for (int t = 0; t < FALL_TRIES; t++) {
                int x = sx * FALL_CELL + 3 + (int) (Hashing.unit(Hashing.mix(h, 1, t, 0)) * (FALL_CELL - 6));
                int z = sz * FALL_CELL + 3 + (int) (Hashing.unit(Hashing.mix(h, 2, t, 0)) * (FALL_CELL - 6));
                if (!fallSite(x, z, HALL_POOL_DEEP)) continue;
                boolean alongX = Hashing.unit(Hashing.mix(h, 3, t, 0)) < 0.5;
                int want = 1 + (int) (Hashing.unit(Hashing.mix(h, 4, t, 0)) * 3), w = 1;
                while (w < want && fallSite(alongX ? x + w : x, alongX ? z : z + w, 2)) w++;
                return new int[]{x, z, alongX ? 0 : 1, w};
            }
            return null;
        } finally {
            mine.now = saved;
        }
    }

    /** True where a fall could pour at a column (in the search's cache): over a pool this deep, the ceiling high over it. */
    private boolean fallSite(int x, int z, int depth) {
        Col c = column(x, z);
        if (!c.hOn || c.cold || !Double.isNaN(c.stalBottom) || c.hCeil - c.hFloor < FALL_DROP + 1) return false;
        if (!poolShape(c) || fallSpring(c) == NO_Y) return false;
        for (int ring = 1; ring < depth; ring++)
            for (int dx = -ring; dx <= ring; dx++) for (int dz = -ring; dz <= ring; dz++) {
                if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                Col n = column(x + dx, z + dz);
                if (!n.hOn || n.hFloor != c.hFloor || !poolShape(n)) return false;
            }
        return true;
    }

    /** {@link #hallPool} in the shapes alone, without asking whether the rock round holds the water. */
    private boolean poolShape(Col c) {
        if (!poolHere(c)) return false;
        for (int k = 0; k < 4; k++)
            if (!poolBeside(c, column(c.x + (k == 0 ? 1 : k == 1 ? -1 : 0), c.z + (k == 2 ? 1 : k == 3 ? -1 : 0)))) return false;
        return true;
    }

    // ------------------------------------------------------------------------------------------------ sinkholes

    /*
     * The sinkholes (0.31.3; Taran, 1 Dec: "Fix caves overlapping with sinkholes", "Fix floating stone over sinkholes").
     * They sit where the pit field peaks, as before (its slow part's peaks on a 4-block lattice), but the field no longer
     * draws their outline block by block, which opened a pit as two or three lobes that merged further down and left big
     * masses of rock hanging over its middle. The patch of field over T_DEEP round a peak gives its pit a place, size and
     * lean instead (an ellipse of the same area, centre and spread), and the pit's own traits lump and flute it, overhang
     * its rim and undercut its foot, so pits still differ (Taran's no cookie-cutter rule) but each opens as one mouth
     * round its centre. Other caves keep PIT_KEEP blocks of rock from its shaft and its lake (the pack's caves are sealed
     * off there, the canyons too); the top sheet's tunnels that head for a pit dip down and open into the undercut at its
     * foot instead, where the lower sheet's tunnels meet it too.
     *
     * 0.37.9 (Taran, 3 Dec: "some sinkholes still have floating terrain over them. Also the walls and floor make them look
     * like structures from inside other caves"): the shaft was a straight-sided well, one radius by angle from the bell's
     * foot to the lake, its flutes even ribs from top to bottom, its lake ringed by a level shore; and the rock it keeps
     * met other caves as a smooth round wall over a flat floor, dressed with the pit's grass and cobbles. Now its walls
     * taper, swell and hollow down the shaft and its flutes wander and fade (wallBase), fallen rock lies along their foot
     * (rubbleRise), the rock it keeps follows its walls and swells out in lumps (pitKeep), and the pit's look stays on its
     * own walls (inArea). And the shaft is cut PIT_SKY blocks over the ground, not 3, so no ground the estimate missed is
     * left floating over a mouth.
     */

    /** The pit field's levels: a pit's patch is where it stands over T_DEEP; where it stands over T_TOP too, the rim is wide. */
    static final double T_DEEP = 0.50, T_TOP = 0.62;
    /**
     * A pit's size at depth (the radius of a circle of the same area), at least and at most, how long it may be against
     * its width, and its narrowest half-width (so no pit pinches shut across).
     */
    static final double PIT_R_MIN = 3.5, PIT_R_MAX = 15, PIT_LONG = 2.2, PIT_HALF_MIN = 3;
    /** How far round its centre a pit is always open, from its lake to the sky, whatever its shelves and roughness do. */
    static final double PIT_CORE = 1.2;
    /**
     * The rock other caves keep from a pit's shaft (over its undercut) and from its lake (0.31.3), and over how many blocks
     * their ends round off where they close.
     */
    public static final double PIT_KEEP = 4;
    static final double PIT_SOFT = 3;
    /** The pack's caves keep this far from them (sealed in rock, {@code UpperSeal}): thicker than a {@link #SEAM}, so none falls away. */
    static final double PIT_PACK_KEEP = SEAM + 1;
    /**
     * How far a pit's wall wanders in and out with the 3D noise, in blocks: a slow part, and since 0.37.9 a quick one that
     * roughens it block by block; at most both together.
     */
    static final double PIT_ROUGH = 1.3, PIT_GRAIN = 0.8, PIT_ROUGH_MAX = PIT_ROUGH + PIT_GRAIN;
    /**
     * A pit's shape down its shaft (0.37.9; Taran, 3 Dec: "the walls and floor make them look like structures"): its rim
     * up to this share narrower than its foot (a bell) or its foot than its rim (a funnel), never wider than its outline,
     * and its walls swelling out and cutting back in by this much, by pit.
     */
    static final double PIT_TAPER = 0.28, PIT_WOBBLE_MIN = 0.6, PIT_WOBBLE_MAX = 1.9;
    /** A pit's walls swell and hollow by at most this share of its radius, and stand at least this share of its outline out. */
    static final double PIT_WOBBLE_SHARE = 0.2, PIT_NARROWEST = 0.6;
    /**
     * How far over the ground the shaft is cut (0.37.9): the ground's estimate here can lie a few blocks under the pack's
     * real ground (a dune, a knoll, a step of the badlands), and up to 0.36.6 the shaft stopped 3 blocks over it, so ground
     * that rose more than that over a pit's mouth was left hanging over it, its foot cut away under it.
     */
    static final double PIT_SKY = 28;
    /** How far the rock a pit keeps round itself swells out in lumps past its keep (0.37.9), so it never meets another cave as a smooth wall. */
    static final double PIT_LUMP = 2.4;
    /** Over how many blocks before a pit's keep the top sheet's tunnels dip to its undercut. */
    static final double PIT_DIP = 22;
    /** The dry shore the lake leaves at the back of the undercut, in blocks. */
    static final double PIT_SHORE = 1.5;
    /** Over how many blocks another shape's open space and the undercut join where they meet. */
    static final double PIT_JOIN = 2;
    /** Over how many blocks the warrens' two sheets join where the top one has come down onto the lower one near a pit. */
    static final double SHEET_JOIN = 4;
    /**
     * Slumped rims (0.45.8, Taran: "tune cave entrances to each biome so that caves fit naturally into the landscape"): a
     * pit used to be cut straight down through level ground, the same sharp edge all round. Now stretches of its rim have
     * slid in: from this far out at most the ground falls toward the pit in a slope of the land's own soil and grass,
     * at most this deep where it breaks off over the shaft. How much of the rim, by land ({@link Overhead#softRims}) and
     * by pit; the rest of it still stands sheer.
     */
    static final double SLUMP_WIDTH = 10, SLUMP_DEPTH = 6.5;
    /** Two slumps less than about twice this far apart along a rim are one, so no thin tooth of soil stands between them. */
    static final double SLUMP_JOIN = 2.5;
    /** The thinnest a slumped rim's lip is left over its shaft, in blocks. */
    private static final int SLUMP_LIP = 3;
    /** How deep the land's own soil lies on a slumped rim's slope where it breaks off over the shaft. */
    private static final int SLUMP_SOIL = 3;
    /** The same beside the Root Vaults' mouths ({@link #bankFloor}): how far out at most, and from how open a mouth on. */
    static final double BANK_WIDTH = 9, BANK_FROM = 0.7;
    /** How far over the ground a mouth's open way is cut (0.45.8, {@link #wayDist}; a pit's shaft: {@link #PIT_SKY}). */
    static final double WAY_SKY = 12;
    /**
     * A mouth's way lies open where its roof would come out thinner than {@code ROOF_OPEN} blocks, about, and keeps at least
     * {@code ROOF_LEAST} of soil over it where it doesn't ({@link #wayDist}).
     */
    static final double ROOF_OPEN = 1.5, ROOF_LEAST = 3;
    /**
     * How far a lip of turf hangs out over a mouth's way, about (roots and grass trail from it), and how many blocks off the
     * thick ground that holds it lies at most ({@link #lipHeld}).
     */
    private static final double LIP = 1.5;
    private static final int LIP_HELD = 2;
    /** How far over the ground the shapes follow the pack's real ground lies, about, where nothing better is known ({@link #land(Col)}). */
    static final double REAL_GROUND = 1.5;
    /** How far over or under the ground the shapes follow the pack's real ground is looked for, in blocks, and for what is built on it ({@link #groundTop}). */
    static final int LAND_OFF = 14, LAND_FAR = 64;
    /** How far past a slope's end its distance is still handed out ({@link #pastSlope}). */
    private static final double SLOPE_NEAR = 6;
    /** Angles round a pit's outline in its tables. */
    private static final int PIT_ANGLES = 64;
    /** The farthest a column may lie from a pit's peak and still be in its reach (the centre's drift and the dip included). */
    private static final int PIT_NEAR = 104;
    /** The pit field's peaks are looked for in squares this many blocks across (8 lattice steps). */
    private static final int PIT_REGION = 32;

    /** One sinkhole (see the notes above): made from its peak, the same on every thread, never changed after. */
    static final class Pit {
        static final Pit NONE = new Pit();
        /** The peak of the pit field (its lake and traits are drawn from it) and the lake's surface. */
        final int mx, mz, lake;
        /** The centre of its outline. */
        final double cx, cz;
        /** Its outline at depth by angle (from +x toward +z), and how far the rim overhangs it there. */
        final float[] deep, bell;
        /** How far the undercut at its foot runs in under the walls; how deep the flutes down its walls are; its mean radius at depth. */
        final double under, flute, mean;
        /**
         * Its shape down the shaft (0.37.9): how much narrower its rim stands than its foot (over 0, a bell) or its foot than
         * its rim (under 0, a funnel), as a share of its radius; how far its walls swell out and cut back in; and how much
         * fallen rock lies along the foot of its walls (0 none).
         */
        final double taper, wobble, rubble;
        /** How far its rim has slumped into slopes of soil, 0 (sheer all round) to 1 (0.45.8, {@link #slumpFloor}). */
        final double slump;
        /** The farthest out its open space reaches; columns within {@code open} may hold it, within {@code reach} feel it. */
        final double outer, open, reach;
        /** A desert's hollow (from the ground over its centre): no spring pours into it. */
        final boolean desert;

        private Pit() {
            mx = mz = lake = 0;
            cx = cz = under = flute = mean = outer = open = reach = taper = wobble = rubble = slump = 0;
            deep = bell = new float[0];
            desert = false;
        }

        Pit(int mx, int mz, int lake, double cx, double cz, float[] deep, float[] bell, double under, double flute, double taper, double wobble,
            double rubble, double slump, boolean desert) {
            this.mx = mx;
            this.mz = mz;
            this.lake = lake;
            this.cx = cx;
            this.cz = cz;
            this.deep = deep;
            this.bell = bell;
            this.under = under;
            this.flute = flute;
            this.taper = taper;
            this.rubble = rubble;
            this.slump = slump;
            this.desert = desert;
            double far = 0, sum = 0;
            for (float r : deep) {
                far = Math.max(far, r);
                sum += r;
            }
            mean = deep.length == 0 ? 0 : sum / deep.length;
            // a narrow pit's walls swell and hollow less, so its shaft never pinches shut
            this.wobble = Math.min(wobble, PIT_WOBBLE_SHARE * mean);
            outer = far + flute + this.wobble + under + PIT_ROUGH_MAX;
            open = outer + 1 + (slump > 0 ? SLUMP_WIDTH : 0);
            reach = outer + PIT_KEEP + PIT_SOFT + PIT_DIP;
        }

        double deepAt(double a) { return table(deep, a); }

        double bellAt(double a) { return table(bell, a); }

        private static double table(float[] t, double a) {
            double u = a / (2 * Math.PI) * PIT_ANGLES;
            u -= Math.floor(u / PIT_ANGLES) * PIT_ANGLES;
            int i = Math.min((int) u, PIT_ANGLES - 1), j = i + 1 == PIT_ANGLES ? 0 : i + 1;
            return t[i] + (u - i) * (t[j] - t[i]);
        }
    }

    /** Per thread: the pit field's peaks in each square ({@link #PIT_REGION}), direct-mapped by square. */
    private static final int REGION_SLOTS = 512;
    private final PerThread<long[]> regionKeys = PerThread.withInitial(() -> {
        long[] a = new long[REGION_SLOTS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final PerThread<long[][]> regionPeaks = PerThread.withInitial(() -> new long[REGION_SLOTS][]);
    /**
     * Per thread: the pits made so far by peak ({@link Pit#NONE} where a peak makes none), the most recently used kept;
     * the pits each peak would make on its own (before a bigger pit beside it gives way to none), the same.
     */
    private final PerThread<java.util.LinkedHashMap<Long, Pit>> pitMap = PerThread.withInitial(() -> new java.util.LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Pit> e) { return size() > 2048; }
    });
    private final PerThread<java.util.LinkedHashMap<Long, Pit>> candidateMap = PerThread.withInitial(() -> new java.util.LinkedHashMap<>(256, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(java.util.Map.Entry<Long, Pit> e) { return size() > 4096; }
    });
    /** The farthest a pit's centre lies from its peak (its patch is looked for out to there), and its open space reaches past its centre at most. */
    private static final int PIT_DRIFT = 36, PIT_OUTER_MAX = 40;
    /** Per thread: the pits whose reach may take in a column of each 4x4 cell, direct-mapped by cell. */
    private static final int CELL_SLOTS = 1024;
    private static final Pit[] NO_PITS = new Pit[0];
    private final PerThread<long[]> cellKeys = PerThread.withInitial(() -> {
        long[] a = new long[CELL_SLOTS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final PerThread<Pit[][]> cellPits = PerThread.withInitial(() -> new Pit[CELL_SLOTS][]);

    /** The peaks of the pit field's slow part in a square, as lattice steps {i, j} packed i high; each lies in one square. */
    private long[] regionPeaks(int rx, int rz) {
        long key = ((long) rx << 32) ^ (rz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 55);
        long[] keys = regionKeys.get();
        long[][] vals = regionPeaks.get();
        if (keys[slot] == key) return vals[slot];
        int n = PIT_REGION / 4, w = n + 2, i0 = rx * n, j0 = rz * n;
        double[] v = new double[w * w];
        for (int a = 0; a < w; a++) for (int b = 0; b < w; b++) v[a * w + b] = sA.noise2((i0 + a - 1) * 4 / PIT_SCALE, (j0 + b - 1) * 4 / PIT_SCALE);
        long[] out = new long[4];
        int cnt = 0;
        for (int a = 1; a <= n; a++) {
            for (int b = 1; b <= n; b++) {
                double here = v[a * w + b];
                // the field's slow part has to reach T_DEEP less the most its fast part adds
                if (K2 * here < T_DEEP - 0.18 * K2) continue;
                boolean peak = true;
                for (int da = -1; da <= 1 && peak; da++)
                    for (int db = -1; db <= 1; db++)
                        if ((da != 0 || db != 0) && v[(a + da) * w + b + db] > here) {
                            peak = false;
                            break;
                        }
                if (!peak) continue;
                if (cnt == out.length) out = java.util.Arrays.copyOf(out, 2 * cnt);
                out[cnt++] = ((long) (i0 + a - 1) << 32) | ((j0 + b - 1) & 0xffffffffL);
            }
        }
        long[] res = java.util.Arrays.copyOf(out, cnt);
        keys[slot] = key;
        vals[slot] = res;
        return res;
    }

    /**
     * The pit of a peak (lattice steps packed as in {@link #regionPeaks}), or null where it makes none: the pit it would
     * make on its own, unless a pit another peak would make comes within {@link #PIT_KEEP} twice over of it and goes
     * first (the bigger, or for two the same size the one whose peak lies further toward -x, then -z). Two peaks on one
     * patch of the field would otherwise make the same pit twice, and two pits side by side would open into each other.
     */
    private Pit pit(long peak) {
        java.util.LinkedHashMap<Long, Pit> m = pitMap.get();
        Pit p = m.get(peak);
        if (p == null) {
            p = candidate(peak);
            if (p != null && outdone(p)) p = null;
            m.put(peak, p == null ? Pit.NONE : p);
        }
        return p == Pit.NONE ? null : p;
    }

    /** The pit a peak would make on its own (see {@link #makePit}), or null. */
    private Pit candidate(long peak) {
        java.util.LinkedHashMap<Long, Pit> m = candidateMap.get();
        Pit p = m.get(peak);
        if (p == null) {
            p = makePit((int) (peak >> 32), (int) peak);
            if (p == null) p = Pit.NONE;
            m.put(peak, p);
        }
        return p == Pit.NONE ? null : p;
    }

    /** True where another peak's pit (on its own) comes too near a pit and goes first (see {@link #pit}). */
    private boolean outdone(Pit p) {
        int r = (int) Math.ceil(p.outer + 2 * PIT_KEEP + PIT_OUTER_MAX + PIT_DRIFT);
        int x0 = (int) Math.floor(p.cx), z0 = (int) Math.floor(p.cz);
        for (int rx = Math.floorDiv(x0 - r, PIT_REGION); rx <= Math.floorDiv(x0 + r, PIT_REGION); rx++)
            for (int rz = Math.floorDiv(z0 - r, PIT_REGION); rz <= Math.floorDiv(z0 + r, PIT_REGION); rz++)
                for (long pk : regionPeaks(rx, rz)) {
                    int pi = (int) (pk >> 32), pj = (int) pk;
                    if (pi * 4 == p.mx && pj * 4 == p.mz) continue;
                    if (Math.abs(pi * 4 - p.cx) > r || Math.abs(pj * 4 - p.cz) > r) continue;
                    Pit q = candidate(pk);
                    if (q == null || Math.hypot(q.cx - p.cx, q.cz - p.cz) >= p.outer + q.outer + 2 * PIT_KEEP) continue;
                    if (q.mean > p.mean || q.mean == p.mean && (q.mx < p.mx || q.mx == p.mx && q.mz < p.mz)) return true;
                }
        return false;
    }

    /** The pits whose reach may take in a column of the 4x4 cell (qx, qz). */
    private Pit[] pitsNearCell(int qx, int qz) {
        long key = ((long) qx << 32) ^ (qz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 54);
        long[] keys = cellKeys.get();
        Pit[][] vals = cellPits.get();
        if (keys[slot] == key) return vals[slot];
        double x = qx * 4 + 2, z = qz * 4 + 2;
        Pit[] found = NO_PITS;
        int r0x = Math.floorDiv(qx * 4 - PIT_NEAR, PIT_REGION), r1x = Math.floorDiv(qx * 4 + 3 + PIT_NEAR, PIT_REGION);
        int r0z = Math.floorDiv(qz * 4 - PIT_NEAR, PIT_REGION), r1z = Math.floorDiv(qz * 4 + 3 + PIT_NEAR, PIT_REGION);
        for (int rx = r0x; rx <= r1x; rx++) {
            for (int rz = r0z; rz <= r1z; rz++) {
                for (long pk : regionPeaks(rx, rz)) {
                    int pi = (int) (pk >> 32), pj = (int) pk;
                    if (Math.abs(pi * 4 - x) > PIT_NEAR + 2 || Math.abs(pj * 4 - z) > PIT_NEAR + 2) continue;
                    Pit p = pit(pk);
                    if (p == null) continue;
                    double dx = x - p.cx, dz = z - p.cz, r = p.reach + 3;
                    if (dx * dx + dz * dz > r * r) continue;
                    found = java.util.Arrays.copyOf(found, found.length + 1);
                    found[found.length - 1] = p;
                }
            }
        }
        keys[slot] = key;
        vals[slot] = found;
        return found;
    }

    /**
     * The pit field at a column, as the pits were drawn from it before 0.31.3 (its slow and fast parts, less where the
     * lower sheet's tunnels lie far or the ground round is not dry plains or desert); -1 off dry plains, deserts and
     * badlands.
     */
    private double pitScore(int x, int z) {
        Overhead.Surface s = overhead.at(x, z);
        if (s.wet() || s.y() < overhead.seaLevel() + 2) return -1;
        Overhead.Cover cv = s.cover();
        if (cv != Overhead.Cover.PLAINS && cv != Overhead.Cover.DESERT && cv != Overhead.Cover.BADLANDS) return -1;
        double pk = K2 * (sA.noise2(x / PIT_SCALE, z / PIT_SCALE) + 0.18 * sB.noise2(x / 14.0, z / 14.0));
        // the rest only takes away
        if (pk <= T_DEEP) return pk;
        return pk - 0.30 * smooth((lineDist(1, x, z) - 6) / 16.0) - 0.6 * (1 - gate(x, z, GATE_PIT));
    }

    /** How far across a column lies from sheet i's tunnel lines, as {@link #sheet} works it out (their bend short of the sea too). */
    double lineDist(int i, int x, int z) {
        double[] g = grads.get();
        Perlin D = wD[i];
        double wx = 8 * K2 * D.noise2(x / 45.0, z / 45.0, g);
        double wxx = 8 * K2 * g[0] / 45.0, wxz = 8 * K2 * g[1] / 45.0;
        double wz = 8 * K2 * D.noise2(x / 45.0 + 30, z / 45.0 + 30, g);
        double wzx = 8 * K2 * g[0] / 45.0, wzz = 8 * K2 * g[1] / 45.0;
        double f1 = wB[i].noise2((x + wx) / 70.0 + 3, (z + wz) / 70.0 + 3, g);
        double g1x = (g[0] * (1 + wxx) + g[1] * wzx) / 70.0, g1z = (g[0] * wxz + g[1] * (1 + wzz)) / 70.0;
        double f2 = wC[i].noise2((x - wz) / 85.0 + 9, (z + wx) / 85.0 + 9, g);
        double g2x = (g[0] * (1 - wzx) + g[1] * wxx) / 85.0, g2z = (-g[0] * wzz + g[1] * (1 + wxz)) / 85.0;
        double[] sea = seaAt(x, z);
        if (sea[0] < SEA_FAR) {
            double b = seaClimb(sea[0]), db = seaClimbSlope(sea[0]);
            double bx = -db * sea[1], bz = -db * sea[2];
            f1 += b;
            g1x += bx;
            g1z += bz;
            f2 += b;
            g2x += bx;
            g2z += bz;
        }
        double l1 = Math.abs(f1) / Math.max(Math.hypot(g1x, g1z), 0.53 / 70.0);
        double l2 = Math.abs(f2) / Math.max(Math.hypot(g2x, g2z), 0.53 / 85.0);
        return Math.min(l1, l2);
    }

    /** A pit trait (see {@link #TRAIT_SHELVES}) of the pit with peak (mx, mz). */
    private double trait(int mx, int mz, int trait) { return Hashing.unit(Hashing.mix(seed ^ 0x51D7EA17L, mx, mz, trait)); }

    /**
     * The share of the pits that open round a place (0.48.1; Taran: "I think sinkholes are too common right now"): in cave
     * country {@link Openings#sinkholes} of them, away from it {@link #PIT_ALONE} of those, and all of them in the lands that tell
     * of them, the Karst Fields and the oases.
     */
    private double pitShare(double x, double z) {
        if (country == null) return openings.sinkholes();
        double told = told((int) Math.floor(x), (int) Math.floor(z));
        return Math.max(told, openings.sinkholes() * lerp(country.gathers(x, z), PIT_ALONE, 1));
    }

    private static final double PIT_ALONE = 0.35;

    /** Makes the pit of the pit field's peak at lattice steps (pi, pj), or null where none opens (see the notes above). */
    private Pit makePit(int pi, int pj) {
        int mx = pi * 4, mz = pj * 4;
        double luck = trait(mx, mz, TRAIT_KEPT);
        if (luck >= 1.6 * pitShare(mx, mz) + 0.12) return null;
        int lake = lakeLevel(((long) pi << 32) | (pj & 0xffffffffL));
        if (lake == NO_Y) return null;
        // the field round the peak, every other block out to 36
        final int st = 2, h = 18, n = 2 * h + 1;
        double[] s = new double[n * n];
        for (int a = 0; a < n; a++)
            for (int b = 0; b < n; b++) {
                int da = a - h, db = b - h;
                s[a * n + b] = da * da + db * db > h * h ? -1 : pitScore(mx + da * st, mz + db * st);
            }
        // the patch over T_DEEP round the peak, grown from its best spot within 6 blocks of it
        int start = h * n + h;
        for (int a = h - 3; a <= h + 3; a++) for (int b = h - 3; b <= h + 3; b++) if (s[a * n + b] > s[start]) start = a * n + b;
        if (s[start] <= T_DEEP) return null;
        boolean[] in = new boolean[n * n];
        int[] q = new int[n * n];
        int qh = 0, qt = 0, top = 0;
        double sx = 0, sz = 0, sxx = 0, szz = 0, sxz = 0;
        in[start] = true;
        q[qt++] = start;
        while (qh < qt) {
            int v = q[qh++], a = v / n, b = v % n;
            double px = mx + (a - h) * st + 0.5, pz = mz + (b - h) * st + 0.5;
            sx += px;
            sz += pz;
            sxx += px * px;
            szz += pz * pz;
            sxz += px * pz;
            if (s[v] > T_TOP) top++;
            if (a > 0 && !in[v - n] && s[v - n] > T_DEEP) { in[v - n] = true; q[qt++] = v - n; }
            if (a < n - 1 && !in[v + n] && s[v + n] > T_DEEP) { in[v + n] = true; q[qt++] = v + n; }
            if (b > 0 && !in[v - 1] && s[v - 1] > T_DEEP) { in[v - 1] = true; q[qt++] = v - 1; }
            if (b < n - 1 && !in[v + 1] && s[v + 1] > T_DEEP) { in[v + 1] = true; q[qt++] = v + 1; }
        }
        double area = qt * st * st, req = Math.sqrt(area / Math.PI);
        if (req < PIT_R_MIN) return null;
        double cx = sx / qt, cz = sz / qt;
        // the ground over its centre keeps the lake well under it
        if (lake > fineGround((int) Math.floor(cx), (int) Math.floor(cz)) - 14) return null;
        // its lean and length from the patch's spread (along each axis of a filled ellipse it is a quarter of the
        // half-axis squared), its size from the patch's area
        double vxx = sxx / qt - cx * cx, vzz = szz / qt - cz * cz, vxz = sxz / qt - cx * cz;
        double tr = vxx + vzz, disc = Math.sqrt(Math.max(0, tr * tr / 4 - (vxx * vzz - vxz * vxz)));
        double l1 = tr / 2 + disc, l2 = Math.max(1e-6, tr / 2 - disc);
        double lean = 0.5 * Math.atan2(2 * vxz, vxx - vzz);
        double size = Math.min(req, PIT_R_MAX);
        // the small ones go first, so that those that are left are worth the walk
        if (luck >= pitShare(cx, cz) * (country == null ? 1 : 0.4 + 1.2 * smooth((size - PIT_R_MIN) / 6))) return null;
        double ratio = Math.min(Math.min(PIT_LONG, Math.sqrt(l1 / l2)), Math.max(1, size * size / (PIT_HALF_MIN * PIT_HALF_MIN)));
        double ra = size * Math.sqrt(ratio), rb = size / Math.sqrt(ratio);
        // its own lumps (3 to 5 round), how far its rim overhangs (more where the field's patch stood over T_TOP only in
        // its middle), how deep its undercut and flutes run
        double[] amp = new double[3], ph = new double[3];
        for (int k = 0; k < 3; k++) {
            amp[k] = 0.07 * trait(mx, mz, TRAIT_LUMPS + k);
            ph[k] = 2 * Math.PI * trait(mx, mz, TRAIT_LUMPS + 3 + k);
        }
        double field = Math.max(0, req - Math.sqrt(top * st * st / Math.PI));
        double overhang = clamp(0.45 * field + 3.2 * trait(mx, mz, TRAIT_BELL) - 0.4, 0.5, 4.5);
        double side = 2 * Math.PI * trait(mx, mz, TRAIT_LUMPS + 6);
        float[] deep = new float[PIT_ANGLES], bell = new float[PIT_ANGLES];
        for (int i = 0; i < PIT_ANGLES; i++) {
            double a = 2 * Math.PI * i / PIT_ANGLES, u = a - lean;
            double ca = rb * Math.cos(u), sa = ra * Math.sin(u);
            double r = ra * rb / Math.sqrt(ca * ca + sa * sa);
            for (int k = 0; k < 3; k++) r *= 1 + amp[k] * Math.cos((k + 3) * a + ph[k]);
            deep[i] = (float) r;
            // the mouth keeps 2.5 blocks of radius at least
            bell[i] = (float) clamp(overhang * (0.7 + 0.3 * Math.cos(2 * a + side)), 0, Math.max(0, r - 2.5));
        }
        double under = 1.2 + 4.8 * trait(mx, mz, TRAIT_UNDER), flute = 0.2 + 0.9 * trait(mx, mz, TRAIT_FLUTE);
        // its shape down the shaft (0.37.9): bell, straight or funnel, how much its walls swell and hollow, its fallen rock
        double taper = (trait(mx, mz, TRAIT_TAPER) - 0.5) * 2 * PIT_TAPER;
        double wobble = PIT_WOBBLE_MIN + (PIT_WOBBLE_MAX - PIT_WOBBLE_MIN) * trait(mx, mz, TRAIT_WOBBLE);
        double rubble = trait(mx, mz, TRAIT_RUBBLE);
        // how soft its rim is: the land's say, and its own (one in four or so keeps a sheer rim even in soft land)
        double slump = clamp(overhead.softRims((int) Math.floor(cx), (int) Math.floor(cz)) * (1.5 * trait(mx, mz, TRAIT_SLUMP) - 0.3), 0, 1);
        Overhead.Cover cv = overhead.at((int) Math.floor(cx), (int) Math.floor(cz)).cover();
        return new Pit(mx, mz, lake, cx, cz, deep, bell, under, flute, taper, wobble, rubble, slump, cv == Overhead.Cover.DESERT || cv == Overhead.Cover.BADLANDS);
    }

    /**
     * Finds the pit whose reach takes a column in (where two do, the one whose open space it lies nearer) and works out the column's
     * part of it: how far it lies from the pit's centre, the pit's wall there at the rim and at depth (its flutes
     * included), the undercut, the lake. Before the warrens, whose top sheet dips toward a pit.
     */
    private void pitNear(Col c) {
        c.sNear = false;
        c.pit = null;
        c.wbY = c.slY = Double.NaN;
        if (!sinkholes) return;
        Pit best = null;
        double bq = Double.MAX_VALUE;
        for (Pit p : pitsNearCell(c.x >> 2, c.z >> 2)) {
            double dx = c.x + 0.5 - p.cx, dz = c.z + 0.5 - p.cz, rho = Math.sqrt(dx * dx + dz * dz);
            if (rho >= p.reach) continue;
            // the nearest by how far out past its own open space at the column's angle
            double qn = rho - (p.deepAt(Math.atan2(dz, dx)) + p.flute + p.wobble + p.under);
            if (qn < bq) {
                bq = qn;
                best = p;
            }
        }
        if (best == null) return;
        Pit p = best;
        c.pit = p;
        c.sNear = true;
        double dx = c.x + 0.5 - p.cx, dz = c.z + 0.5 - p.cz, a = Math.atan2(dz, dx);
        c.sRho = Math.hypot(dx, dz);
        c.sAng = a;
        c.sCos = Math.cos(a);
        c.sSin = Math.sin(a);
        // the outline at depth and the bell over it; the wall's swells, hollows and flutes go by angle and height
        // (wallBase), so each height of the shaft opens as one piece round the centre
        c.sRdeep = p.deepAt(a);
        c.sBell = p.bellAt(a);
        c.sRtop = c.sRdeep - c.sBell;
        c.sRfar = c.sRdeep + p.flute + p.wobble;
        c.sUnder = p.under;
        c.sLake = p.lake;
        c.sCx = p.mx;
        c.sCz = p.mz;
        c.sThick = Math.max(2.5, 5 + 2.5 * K2 * sB.noise2(c.x / 30.0, c.z / 30.0));
        c.sScore = clamp(1 - c.sRho / Math.max(1, c.sRdeep + c.sUnder), 0, 1);
        // (the beds of rock its sides stand in rise and fall as they run round it, wallBase)
        double turn = p.mean / 20.0;
        c.sLift = 4 * K2 * sB.noise2(turn * c.sCos + 0.377 * p.mz - 70, turn * c.sSin + 0.211 * p.mx + 70);
        c.sFoot = wallBase(c, c.sLake + 0.5);
    }

    /** Whether a column near a pit may hold its open space: dry plains or desert within its reach. */
    private boolean sinkColumn(Col c) {
        if (!c.sNear || c.wet || !(c.plains || c.desert) || c.sRho > c.pit.open) return false;
        c.lo = Math.min(c.lo, c.sLake - 2);
        c.hi = Math.max(c.hi, c.gF + PIT_SKY);
        return true;
    }

    /**
     * The surface of a sinkhole's lake: one level for the whole pit, from its peak: a block under the lower sheet's floor
     * there.
     */
    private int lakeLevel(long peak) {
        int cx = (int) (peak >> 32) * 4, cz = (int) peak * 4;
        double gC = coarseGround(cx, cz);
        double yc = sheetY(1, gC, cx, cz);
        double room = clamp(K2 * wD[1].noise2(cx / 28.0 + 70, cz / 28.0 + 70) * 1.6 - 0.35, 0, 1);
        double hh = Math.max(2.1, 2.6 + 0.6 * K2 * wA[1].noise2(cx / 16.0 + 5, cz / 16.0 + 5) + 2.5 * room);
        int lake = (int) Math.floor(yc - 0.6 * hh) - 1;
        lake = Math.min(lake, overhead.low(cx, cz) - 16);
        return lake < minFloor + 2 ? NO_Y : lake;
    }

    /** How thick the beds of rock are that a sinkhole's sides stand in, about, in blocks (0.48.9). */
    private static final double PIT_BED = 5.5;
    /** How far in over the shaft a bed juts at the most, in blocks; less in the narrower pits and not at all in the narrowest. */
    private static final double PIT_JUT = 2;
    /** How far apart the shelves up a sinkhole's shaft lie, in blocks (0.18.6). */
    static final int LEDGE_STEP = 6;
    /** How far a shelf juts out at its top, in blocks. */
    static final double LEDGE_OUT = 2.2;

    /**
     * Shelves up a sinkhole's shaft (0.18.6), as how far in from the wall a block may lie and still be rock: every
     * {@link #LEDGE_STEP} blocks from a little over the undercut's roof to under the soil, flat on top and tapering under
     * over three blocks (a corbel, whose underside the grass and roots hang from), in patches round the wall where a
     * field is high, so they come and go round the pit rather than ringing it. Plants grow on their tops.
     */
    private double shelf(Col c, double yy, double wall) {
        double base = c.sLake + 1 + c.sThick + 5;
        if (yy < base - 3 || yy > c.gF - 7) return 0;
        double amount = clamp((pitTrait(c, TRAIT_SHELVES) - 0.3) / 0.4, 0, 1);
        if (amount <= 0) return 0;
        // (0.37.9) each shelf rises and falls as it runs round the wall, by up to 2 blocks, so none lies level all round
        double fl = c.pit.mean / 12.0;
        double lift = 2 * K2 * sB.noise2(fl * c.sCos + 0.413 * c.pit.mz + 40, fl * c.sSin - 0.297 * c.pit.mx - 40);
        double yl = yy + lift;
        int k = (int) Math.ceil((yl - base) / LEDGE_STEP);
        double d = base + k * LEDGE_STEP - yl;
        if (d >= 3) return 0;
        // the patches by angle round the centre (about 9 blocks of wall each), so a shelf never stands off its wall
        double f = c.pit.mean / 9.0;
        double patch = smooth((K2 * sB.noise2(f * Math.cos(c.sAng) + 17 * k, f * Math.sin(c.sAng) - 11 * k) + 0.15) / 0.5);
        // and never more than the shaft can spare
        return Math.min(LEDGE_OUT * amount * (1 - d / 3) * patch, Math.max(0, wall - 3.5));
    }

    /**
     * What sets one sinkhole apart from the next (0.18.6, Taran: a feature in every pit would make them cookie-cutter):
     * each trait is a number from 0 to 1 drawn for the whole pit from its peak. {@link #TRAIT_SHELVES}: none in about
     * three pits in ten, few to many in the rest; {@link #TRAIT_FALL}: a spring in about one pit in six (the trait in
     * {@link #FALL_SHARE} of them, nearly all of which have a wall that can take one since 0.31.3, when about half did);
     * {@link #TRAIT_SLOPE}: a slope of fallen rock into the lake in a little under half (its side from
     * {@link #TRAIT_SLOPE_SIDE}); {@link #TRAIT_IVY}: walls hung thick with ivy in about half; {@link #TRAIT_RIM}: how
     * thickly grass and roots hang over the rim (the features read these two). Since 0.31.3 its shape too:
     * {@link #TRAIT_BELL} how far its rim overhangs the shaft (with the field), {@link #TRAIT_UNDER} how far the undercut
     * at its foot runs in, {@link #TRAIT_FLUTE} how deep the flutes down its walls are, and from {@link #TRAIT_LUMPS} on
     * the lumps of its outline. Since 0.37.9 its shape down the shaft too: {@link #TRAIT_TAPER} a bell (its rim narrower
     * than its foot), straight or a funnel, {@link #TRAIT_WOBBLE} how far its walls swell and hollow, and
     * {@link #TRAIT_RUBBLE} how much fallen rock lies along the foot of its walls ({@link #rubbleRise}). Since 0.45.8
     * {@link #TRAIT_SLUMP}: how much of its rim has slid into slopes of soil ({@link #slumpFloor}). And since 0.48.1
     * {@link #TRAIT_KEPT}: whether it opens at all ({@link #pitShare}).
     */
    public static final int TRAIT_SHELVES = 0, TRAIT_FALL = 1, TRAIT_SLOPE = 2, TRAIT_SLOPE_SIDE = 3, TRAIT_IVY = 4, TRAIT_RIM = 5,
            TRAIT_BELL = 6, TRAIT_UNDER = 7, TRAIT_FLUTE = 8, TRAIT_LUMPS = 9, TRAIT_TAPER = 16, TRAIT_WOBBLE = 17, TRAIT_RUBBLE = 18, TRAIT_SLUMP = 19,
            TRAIT_KEPT = 20;
    /**
     * The share of pits that look for a spring ({@link #TRAIT_FALL} at most this); nearly all find a wall for one (0.31.3:
     * from 0.3, when the pits' broken walls let about half do).
     */
    public static final double FALL_SHARE = 0.18;

    private double pitTrait(Col c, int trait) { return trait(c.sCx, c.sCz, trait); }

    /**
     * The ground over a green sinkhole at a column (0.18.6), for the dressing of its rim: a plains pit not snowed in, not
     * a desert's hollow. {@link Integer#MIN_VALUE} elsewhere; a look at the pits near first, so most columns cost no
     * column of their own.
     */
    public int sinkholeRim(int x, int z) {
        if (!sinkholes || pitsNearCell(x >> 2, z >> 2).length == 0) return Integer.MIN_VALUE;
        Col c = column(x, z);
        return c.sOn && !c.desert && !c.cold ? (int) Math.floor(c.gF) : Integer.MIN_VALUE;
    }

    /**
     * The ground over a forest's warrens at a column, where the trees' roots run through them (0.18.6: strands, pillars
     * and hanging stubs, all within {@link #STRAND_DEPTH} of it); {@link Integer#MIN_VALUE} elsewhere.
     */
    public int rootGround(int x, int z) {
        Col c = column(x, z);
        return c.forest && warrens && (c.wOn[0] || c.wOn[1] || c.bulb[0] != null || c.bulb[1] != null) ? (int) Math.floor(c.gF) : Integer.MIN_VALUE;
    }

    /**
     * The ways in from the surface ({@link #wayIn}): none, a Root Vault's mouth, a sinkhole's or an oasis hollow's pit, a cave
     * in a mountain's cliff, a deep pool in a swamp (0.45.9).
     */
    public static final int NO_WAY_IN = 0, MOUTH = 1, PIT = 2, CLIFF = 3, POOL = 4;
    public static final String[] WAYS_IN = {"none", "mouth", "pit", "cliff cave", "swamp pool"};

    /**
     * Which way in opens the ground of a column to the sky (0.45.8): a block over the ground the shapes follow, as the
     * pack's real ground lies a block or two over it. A look at the fields first, so most columns cost no column of
     * their own.
     */
    public int wayIn(int x, int z) {
        boolean pits = sinkholes && pitsNearCell(x >> 2, z >> 2).length > 0;
        boolean mouths = warrens && mouthRamp(x, z) > 0 && overhead.at(x, z).cover() == Overhead.Cover.FOREST;
        boolean caves = cliffs.near(x >> 2, z >> 2).length > 0, sumps = pools.near(x >> 2, z >> 2).length > 0;
        if (!pits && !mouths && !caves && !sumps) return NO_WAY_IN;
        Col c = column(x, z);
        if (pits && c.sOn && inPit(c, x, (int) Math.floor(c.gF) + 1, z)) return PIT;
        if (mouths && openWay(c)) return MOUTH;
        if (sumps && SwampPools.open(c.sump)) return POOL;
        return caves && cliffs.open(c.cliff) ? CLIFF : NO_WAY_IN;
    }

    /**
     * Whether the ground at height {@code top} of a column is the floor of a way in (0.45.8): more than a step under the
     * land round it, with the sky open over it; or right beside one where the land over a way came down (LooseGround). What
     * shapes the land's ground (bare rock on cliffs, scree at their foot) asks it, so an opening is not taken for a cliff.
     */
    public boolean sunken(int x, int z, int top) {
        double under = fineGround(x, z) - top;
        // (a mountain's own rock may end far over the estimate or under it, so its caves know better how deep they are cut)
        if (cliffs.near(x >> 2, z >> 2).length > 0 && cliffs.sunken(column(x, z).cliff, top)) return true;
        if (pools.near(x >> 2, z >> 2).length > 0 && SwampPools.sunken(column(x, z).sump, top)) return true;
        return under > 1.5 && (wayIn(x, z) != NO_WAY_IN || under > 4 && rimOut(x, z) < 3);
    }

    /** Whether a column lies over a sinkhole, or less than {@code out} blocks out from its rim (0.48.9). */
    public boolean bySinkhole(int x, int z, double out) {
        Col c = column(x, z);
        return c.sNear && c.pit != null && c.sRho < c.sRfar + out;
    }

    /** Whether a column lies in the hollow before a cave in the bare mountains, or beside it (0.48.9). */
    public boolean rockyHollow(int x, int z) {
        if (cliffs.near(x >> 2, z >> 2).length == 0) return false;
        for (CliffCaves.At a = column(x, z).cliff; a != null; a = a.next()) if (a.rocky() && a.out() < 3) return true;
        return false;
    }

    /**
     * How far a column lies from the nearest way into the caves, of any kind, in blocks along the ground (0.45.9): what
     * someone would build there keeps this far off. The slopes its rim has slid into are part of the way in, unlike for
     * {@link #rimOut}. Negative over the opening, {@link #SOLID} where none lies near.
     */
    public double openingOut(int x, int z) {
        double d = rimOut(x, z);
        if (d < SLUMP_WIDTH + SLOPE_NEAR) {
            Col c = column(x, z);
            if (c.sNear && c.pit != null) {
                slumpFloor(c);
                d = Math.min(d, c.slOut);
            }
            if (underSky(c)) {
                bankFloor(c);
                d = Math.min(d, Math.min(c.bkOut, skyDist(c)));
            }
        }
        if (cliffs.near(x >> 2, z >> 2).length > 0) d = Math.min(d, cliffs.out(column(x, z).cliff, x, z));
        if (pools.near(x >> 2, z >> 2).length > 0) d = Math.min(d, SwampPools.clear(column(x, z).sump));
        return d;
    }

    /**
     * The height of the bank beside a mouth's open way at a column (0.45.8), as {@link #slumpFloor} for a pit: where the
     * way's side has slid in, the ground falls from up to {@link #BANK_WIDTH} blocks out down to the way's wall in a slope
     * of the land's own soil, so the way lies in a dell rather than a trench; far over the ground where its side stands
     * sheer. The stretches are some 20 blocks long, by place and so each side its own; how many by land
     * ({@link Overhead#softRims}) and by a slow field, so one way in is all banks and the next hardly any.
     */
    private double bankFloor(Col c) {
        if (c.bkY == c.bkY) return c.bkY;
        double r = c.bkY = c.gF + SOLID;
        double out = c.wLine[0] - c.wHw[0];
        c.bkOut = SOLID;
        if (!c.forest || !c.wOn[0] || out >= BANK_WIDTH + SLOPE_NEAR) return r;
        double open = smooth((c.mouth - BANK_FROM) / 0.15);
        double soft = clamp(overhead.softRims(c.x, c.z) * (1.1 + 0.55 * K2 * sB.noise2(c.x / 75.0 + 31, c.z / 75.0 - 31)), 0, 1);
        // how far it has slid is read at the way's wall, straight in from the column, so no hollow lies apart from the way
        double wx = c.x - Math.max(0, out) * c.wNx[0], wz = c.z - Math.max(0, out) * c.wNz[0];
        // (and from SLUMP_JOIN blocks along it either way, so no lone tooth of soil is left between two banks)
        double v = -1;
        for (int k = -1; k <= 1; k++)
            v = Math.max(v, K2 * sA.noise2((wx - k * SLUMP_JOIN * c.wNz[0]) / 18.0 + 57, (wz + k * SLUMP_JOIN * c.wNx[0]) / 18.0 - 57));
        double patch = smooth((v - 0.22 + 0.95 * soft) / 0.5);
        double width = Math.min(BANK_WIDTH, 3.2 + 0.9 * c.wHw[0]) * open * patch * (0.85 + 0.35 * K2 * sB.noise2(wx / 5.0 + 90, wz / 5.0 - 90));
        if (width < 1.5) return r;
        // no deeper than a block over the way's floor (asked only where the slope lies near enough to be cut)
        double depth = out - width >= SLOPE_NEAR ? 1 : Math.min(0.9 * width, land(c) - (c.wYc[0] - 0.6 * c.wHh[0]) - 1);
        if (depth <= 0) return r;
        c.bkOut = out - width;
        return out >= width ? r : (c.bkY = slope(c, out, width, depth));
    }

    /**
     * How far a mouth's way lies off where a column comes {@link #ROOF_OPEN} blocks under the real ground (0.45.8): under 0 the
     * way lies open there, over it it has a roof. At the very height, not at a block's, so its edge runs smoothly where the
     * ground steps.
     */
    private double skyDist(Col c) {
        if (c.skY == c.skY) return c.skY;
        double yy = c.gF + REAL_GROUND - ROOF_OPEN;
        return c.skY = seaKeep(c, tunnelEllipse(c, 0, yy) + 0.5 * K3 * roughN.noise3(c.x / 6.0, yy / 6.0, c.z / 6.0));
    }

    /** Whether thick ground lies within {@link #LIP_HELD} blocks of a column at the edge of an open way, for a lip of turf to hang out from. */
    private boolean lipHeld(Col c) {
        if (c.lip == 0) {
            c.lip = 1;
            for (int dx = -LIP_HELD; dx <= LIP_HELD && c.lip == 1; dx++) {
                for (int dz = -LIP_HELD; dz <= LIP_HELD && c.lip == 1; dz++) {
                    if (dx * dx + dz * dz > LIP_HELD * LIP_HELD) continue;
                    Col n = column(c.x + dx, c.z + dz);
                    // (not where a bank has taken it down)
                    if (!underSky(n) || skyDist(n) >= 0 && (n.mouth <= BANK_FROM || bankFloor(n) > n.gF + 1)) c.lip = 2;
                }
            }
        }
        return c.lip == 2;
    }

    /** Whether the top sheet may open to the sky at a column. */
    private static boolean underSky(Col c) { return c.forest && c.mouth > 0 && c.wOn[0]; }

    /**
     * The top sheet's distance {@code w} at a block, as the ground over a mouth's way has it (0.45.8). Where the way would come
     * out within {@link #ROOF_OPEN} blocks of the real ground it lies open to the sky, but for a lip of turf along its edge;
     * where it stays deeper it keeps a roof {@link #ROOF_LEAST} thick. Its ceiling used to run on right under the turf, and
     * the pack's ground often lies higher than the estimate: skins of soil a block thick were left over the ways, now and
     * then with nothing to hold them. And beside the open way the ground is open down to its bank.
     */
    private double wayDist(Col c, double w, int x, int y, int z) {
        double yy = y + 0.5, roof = c.gF + REAL_GROUND - ROOF_LEAST, sky = skyDist(c);
        if (sky >= 0) w = Math.max(w, yy - roof);
        else if (yy > c.gF + REAL_GROUND - ROOF_OPEN && (sky < -LIP || !lipHeld(c))) w = Math.min(w, Math.max(sky, c.wYc[0] - 0.6 * c.wHh[0] - yy));
        if (c.mouth <= BANK_FROM) return w;
        double slope = bankFloor(c) - yy;
        if (c.bkOut >= 0) return c.bkOut < SLOPE_NEAR ? Math.min(w, pastSlope(c, c.bkOut, yy)) : w;
        // a shelf the bank left too thin over the side of the way came down with it (as a slump's, pitWallDist)
        if (w >= 0 && slope >= 0 && slope <= SLUMP_LIP)
            for (int k = 1; k <= SLUMP_LIP - (int) slope; k++) if ((sky < 0 || yy - k < roof) && vaultDist(c, 0, x, y - k, z) < 0) return -0.05;
        return Math.min(w, slope);
    }

    /**
     * How far a column lies out from the edge of the nearest way in, in blocks along the ground (0.45.8): negative over the
     * opening itself, {@link #SOLID} where none lies near. A sinkhole's is counted from its shaft's rim, so its slumps lie
     * outside it; a mouth's from where its way comes up through the ground, or from the brow over it where the way goes
     * in under its roof. What dresses the rims (outcrops, bare soil, fallen rock, trailing plants) goes by it.
     */
    public double rimOut(int x, int z) {
        boolean pits = sinkholes && pitsNearCell(x >> 2, z >> 2).length > 0;
        boolean mouths = warrens && mouthRamp(x, z) > 0 && overhead.at(x, z).cover() == Overhead.Cover.FOREST;
        if (!pits && !mouths) return SOLID;
        Col c = column(x, z);
        double d = SOLID;
        if (pits && c.sNear && !c.wet && (c.plains || c.desert)) {
            double rim = wallRadius(c, c.gF - 4), out = c.sRho - rim;
            // a pit half under woods opens only where its own land lies
            if (out < 0 && c.sOn || out >= 0 && out < 16 && pitOpensToward(c, rim)) d = out;
        }
        if (mouths && c.forest && c.wOn[0]) {
            double top = c.wYc[0] + c.wHh[0], over = c.gF + REAL_GROUND, out;
            if (top <= over) out = Math.hypot((over - top) / ROOF_SLOPE, c.wLine[0]); // the brow
            else {
                double q = Math.max(0, (over - c.wYc[0]) / c.wHh[0]);
                out = c.wLine[0] - c.wHw[0] * Math.sqrt(1 - q * q);
            }
            d = Math.min(d, out);
        }
        return d;
    }

    /**
     * Where the pack's ground lies in the columns asked for last, for those who ask nothing else of them (0.50.9): what builds villages does, some
     * thousand times for each, and all the caves in a column take a hundred times as long to plan.
     */
    private static final class Grounds {
        private final long[] at = new long[1024];
        /** As {@link #land} and {@link #groundTop} have it, NaN before that is worked out; the latter infinite where there is no ground. */
        final double[] land = new double[1024], seen = new double[1024];

        Grounds() { java.util.Arrays.fill(at, Long.MIN_VALUE); }

        int of(int x, int z) {
            int k = (x & 31) << 5 | z & 31;
            long column = (long) x << 32 | z & 0xFFFFFFFFL;
            if (at[k] != column) {
                at[k] = column;
                land[k] = seen[k] = Double.NaN;
            }
            return k;
        }
    }

    private final PerThread<Grounds> grounds = PerThread.withInitial(Grounds::new);

    /** Where the pack's real ground lies at a column (its top block, within half a block), whatever opens there. */
    public double landLevel(int x, int z) {
        Grounds g = grounds.get();
        int k = g.of(x, z);
        if (g.land[k] != g.land[k]) g.land[k] = land(x, z, fineGround(x, z));
        return g.land[k] - 1;
    }

    /**
     * Where the land's ground ends at a column for what is built on it (0.49.4): as {@link #landLevel} plus 1 has it, but as far over or under the
     * guess as it may lie, on a crag's side say, and on top of the roof where a cave runs so close under the land that the guess lies in it. NaN where
     * there is no ground at all.
     */
    public double groundTop(int x, int z) {
        Grounds g = grounds.get();
        int k = g.of(x, z);
        if (g.seen[k] != g.seen[k]) {
            int guess = (int) Math.floor(fineGround(x, z) + REAL_GROUND), end = guess + LAND_OFF;
            double top = pack == null ? landLevel(x, z) + 1 : groundFrom(x, guess, z, LAND_FAR);
            if (pack != null) for (int y = top > guess ? (int) Math.floor(top + 0.5) + 1 : guess + 1; y < end; y += 2) {
                double d = pack.density(x, y, z);
                // rock again: the ground is where that ends, if it does near enough
                for (; d > 0 && y < end; y++) {
                    double e = pack.density(x, y + 1, z);
                    if (e <= 0) top = y + d / (d - e) + 0.5;
                    d = e;
                }
            }
            g.seen[k] = top == top ? top : Double.POSITIVE_INFINITY;
        }
        return g.seen[k] == Double.POSITIVE_INFINITY ? Double.NaN : g.seen[k];
    }

    /** Whether a pit is open just inside its rim at a column's angle. */
    private boolean pitOpensToward(Col c, double rim) {
        double r = Math.max(0, rim - 1.5);
        return column((int) Math.floor(c.pit.cx + r * c.sCos), (int) Math.floor(c.pit.cz + r * c.sSin)).sOn;
    }

    /**
     * 0..1: how near the roof lies over a mouth's open way at a column (0.45.8): 0 well out under the sky, 1 where the way
     * goes in under it and past it, 0 off the ways. The land's grass gives way to the caves' moss by it.
     */
    public double wayShade(int x, int z) {
        if (!warrens || mouthRamp(x, z) <= 0 || overhead.at(x, z).cover() != Overhead.Cover.FOREST) return 0;
        Col c = column(x, z);
        return openWay(c) ? clamp(1 - (c.wYc[0] + c.wHh[0] - c.gF - REAL_GROUND) / 2.5, 0, 1) : 0;
    }

    /** Whether the land over a column is one whose ways in are sunken lanes. */
    public boolean laned(int x, int z) { return overhead.at(x, z).cover() == Overhead.Cover.FOREST; }

    /**
     * How far across a mouth's open way a column lies (0.48.1): 0 on its middle line and 1 where its walls stand at its widest;
     * NaN off the ways.
     */
    public double wayAcross(int x, int z) {
        if (!warrens || mouthRamp(x, z) <= 0 || overhead.at(x, z).cover() != Overhead.Cover.FOREST) return Double.NaN;
        Col c = column(x, z);
        return openWay(c) ? c.wLine[0] / c.wHw[0] : Double.NaN;
    }

    /**
     * 0..1: how near a column lies to the brow a mouth's way goes in under (0.48.1), on the way, beside it or over its roof: 1 right
     * at the brow. What sets the mouths in rock goes by it.
     */
    public double browNear(int x, int z) {
        if (!warrens || mouthRamp(x, z) <= 0 || overhead.at(x, z).cover() != Overhead.Cover.FOREST) return 0;
        Col c = column(x, z);
        if (!c.wOn[0]) return 0;
        // how far its roof is from closing there: over 0 on the open way, under 0 in under the ground
        double over = c.wYc[0] + c.wHh[0] - c.gF - REAL_GROUND, along = over > 0 ? over / 3.5 : -over / (7 * ROOF_SLOPE);
        return clamp(1 - Math.hypot(along, Math.max(0, c.wLine[0] - c.wHw[0]) / 7), 0, 1);
    }

    /** True where a mouth's way lies open to the sky over a column, with no roof of soil between. */
    private boolean openWay(Col c) {
        if (c.way == 0) {
            int y = (int) Math.floor(c.gF) + 1;
            c.way = (byte) (c.forest && c.mouth > 0 && c.wOn[0] && y >= c.lo && y <= c.hi && raw(c, c.x, y, c.z) < 0 ? 2 : 1);
        }
        return c.way == 2;
    }

    /** The lowest a mouth's floor lies at a column of its open way, less the soil under it. */
    private static double wayFloor(Col c) { return c.wYc[0] - 0.6 * c.wHh[0] - 3; }

    /**
     * The land runs down into the open ways of the Root Vaults' mouths (0.45.8, Taran: "tune cave entrances to each biome
     * so that caves fit naturally into the landscape"): under the open sky the floor keeps the land's own biome, and so
     * its ground, plants, colours and sounds, and the Root Vaults begin where the roof closes. The same ground runs down the
     * slopes of a sinkhole's slumped rim ({@link #slumpFloor}). {@link Integer#MIN_VALUE} where neither lies over a column,
     * else the height the land reaches down to there.
     */
    public int landReaches(int x, int z) {
        if (sinkholes && pitsNearCell(x >> 2, z >> 2).length > 0) {
            Col c = column(x, z);
            if (c.sOn && slumpFloor(c) < c.gF + 1) return (int) Math.floor(slumpFloor(c)) - SLUMP_SOIL;
        }
        if (cliffs.near(x >> 2, z >> 2).length > 0) {
            double ground = cliffs.ground(column(x, z).cliff);
            if (ground == ground) return (int) Math.floor(ground) - 5;
        }
        // a swamp's own water runs down its pool's shaft, not the caves'
        if (pools.near(x >> 2, z >> 2).length > 0) {
            int foot = SwampPools.foot(column(x, z).sump);
            if (foot != Integer.MAX_VALUE) return foot - 2;
        }
        if (!warrens || mouthRamp(x, z) <= 0 || overhead.at(x, z).cover() != Overhead.Cover.FOREST) return Integer.MIN_VALUE;
        Col c = column(x, z);
        return openWay(c) ? (int) Math.floor(wayFloor(c)) : Integer.MIN_VALUE;
    }

    /** How far under the lowest of a mountain's ground round a column its own ground may still lie. */
    private static final int LAND_DEEP = 8;

    /**
     * How far down the land's own ground goes at a column of a mountain (0.45.9), or MIN_VALUE where the game may say: from
     * the roof of our caves down their floors are bare rock, whatever the game takes them for ({@code SurfaceContextMixin}).
     * Only over our own caves, as the ground under an overhang of the pack's stays the land's. In other lands (0.48.1) only
     * where a hillside's cave runs under the column.
     */
    public int landEnds(int x, int z) {
        boolean mountain = overhead.at(x, z).cover() == Overhead.Cover.MOUNTAIN;
        if (!mountain && cliffs.near(x >> 2, z >> 2).length == 0) return Integer.MIN_VALUE;
        Col c = column(x, z);
        return c.lo > c.hi || !mountain && c.cliff == null ? Integer.MIN_VALUE : (int) Math.floor(Math.min(c.hi - 5, c.low - LAND_DEEP));
    }

    /** The mountains' caves near a column, for what dresses them ({@code world.surface.land.CliffCaveFeature}); null where none is. */
    @javax.annotation.Nullable
    public CliffCaves.At cliffAt(int x, int z) { return cliffs.near(x >> 2, z >> 2).length == 0 ? null : column(x, z).cliff; }

    /** Whether a cave in a mountain's cliff reaches any column of the chunk that starts at (x0, z0). */
    public boolean cliffsIn(int x0, int z0) {
        for (int i = 0; i < 16; i++) if (cliffs.near((x0 >> 2) + (i & 3), (z0 >> 2) + (i >> 2)).length > 0) return true;
        return false;
    }

    /** The mountains' caves themselves. */
    public CliffCaves cliffs() { return cliffs; }

    /** The swamps' pools near a column, for what dresses them ({@code world.surface.land.SwampPoolFeature}); null where none is. */
    @javax.annotation.Nullable
    public SwampPools.At poolAt(int x, int z) { return pools.near(x >> 2, z >> 2).length == 0 ? null : column(x, z).sump; }

    /** Whether a swamp's pool reaches any column of the chunk that starts at (x0, z0). */
    public boolean poolsIn(int x0, int z0) {
        for (int i = 0; i < 16; i++) if (pools.near((x0 >> 2) + (i & 3), (z0 >> 2) + (i >> 2)).length > 0) return true;
        return false;
    }

    /** True for a block of an open way or of the rock beside it, down to its floor (see {@link #landReaches}). */
    private boolean landsOwn(Col c, int x, int y, int z) {
        if (openWay(c)) return y >= wayFloor(c);
        if (c.mouth <= 0) return false;
        boolean beside = false;
        for (int k = 0; k < 4 && !beside; k++) {
            Col n = column(x + (k == 0 ? 4 : k == 1 ? -4 : 0), z + (k == 2 ? 4 : k == 3 ? -4 : 0));
            beside = openWay(n) && y >= wayFloor(n);
        }
        // the way's walls go with it, not the cave that runs on under the roof
        return beside && (y < c.lo || y > c.hi || raw(c, x, y, z) > 0);
    }

    /** How far under the ground of a way in the land's own biome holds, in blocks. */
    private static final int LAND_SKIN = 8;
    private static final int[] LAND_BESIDE = {0, 0, 4, 0, -4, 0, 0, 4, 0, -4, 4, 4, 4, -4, -4, 4, -4, -4};

    /**
     * Whether a block lies in a way into the caves under the open sky, down to a few blocks under its ground, or one biome cell (4
     * blocks) beside it (0.48.9): the hollow before a hillside cave, a mouth's open way, the slopes a sinkhole's rim has slid into.
     * There the land's own biome holds. They are cut far down into the land, to where the caves have theirs, and the game reads a
     * block's biome from up to a cell off: where a cave's came up to the ground, spots and strips of plain turf lay across the sand,
     * the clay or the snow before the mouth.
     */
    public boolean landHolds(int x, int y, int z) {
        Col c = column(x, z);
        double skin = c.skin;
        if (skin != skin) {
            skin = Double.POSITIVE_INFINITY;
            if (c.mouth > 0 || c.sNear || cliffs.near(x >> 2, z >> 2).length > 0) for (int k = 0; k < LAND_BESIDE.length; k += 2) {
                double ground = openGround(column(x + LAND_BESIDE[k], z + LAND_BESIDE[k + 1]));
                if (ground == ground) skin = Math.min(skin, ground - LAND_SKIN);
            }
            if (c.x == x && c.z == z) c.skin = skin;
        }
        return y >= skin;
    }

    /** About how high the ground lies in a way into the caves at a column where it is open to the sky, NaN where none is. */
    private double openGround(Col c) {
        if (c.sOn && slumpFloor(c) < c.gF + 1) return slumpFloor(c);
        double ground = cliffs.ground(c.cliff);
        return ground == ground ? ground : openWay(c) ? wayFloor(c) + 3 : Double.NaN;
    }

    /** True where a sinkhole's pit itself (not its undercut) is open at a block (0.18.6). */
    public boolean pitOpen(int x, int y, int z) {
        Col c = column(x, z);
        return c.sOn && inPit(c, x, y, z);
    }

    /**
     * For the dev scans: the sinkhole a column belongs to, as {its peak's x, z, its lake, the ground over the column, how
     * far in the column lies x 1000 (1000 at the centre, 0 at the undercut's back), 1 for a desert's hollow}, or null
     * where none is.
     */
    public int[] pitAt(int x, int z) {
        if (!sinkholes) return null;
        Col c = column(x, z);
        return c.sOn ? new int[]{c.sCx, c.sCz, c.sLake, (int) Math.floor(c.gF), (int) Math.round(1000 * c.sScore), c.desert ? 1 : 0} : null;
    }

    /**
     * For the checks (0.37.9): true where a pit decides a block, its own open space within 2 blocks of it or the rock it
     * keeps whole round itself ({@link #pitKeep} under {@link #PIT_KEEP}), so rock left loose there is the pit's doing.
     */
    boolean pitDecides(int x, int y, int z) {
        Col c = column(x, z);
        return c.sNear && (pitKeep(c, y) < PIT_KEEP || c.sOn && sinkDist(c, x, y, z) < 2);
    }

    /** For the dev scans: true where the sinkhole's own open space (its pit or the undercut at its foot) lies at a block. */
    public boolean sinkOpen(int x, int y, int z) {
        Col c = column(x, z);
        return c.sOn && y >= c.lo && y <= c.hi && sinkDist(c, x, y, z) < 0;
    }

    /**
     * For the dev scans and tests: the sinkholes whose centres lie within {@code radius} of (x0, z0), nearest first, each as
     * {its peak's x, z, its lake, its centre's x, z, its radius at depth (the mean round it) x 10, its undercut x 10,
     * 1 for a desert's hollow, how far its rim overhangs (the mean round it) x 10, its flutes' depth x 10}.
     */
    public java.util.List<int[]> pitsNear(int x0, int z0, int radius) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (!sinkholes) return out;
        int r = radius + PIT_NEAR;
        for (int rx = Math.floorDiv(x0 - r, PIT_REGION); rx <= Math.floorDiv(x0 + r, PIT_REGION); rx++)
            for (int rz = Math.floorDiv(z0 - r, PIT_REGION); rz <= Math.floorDiv(z0 + r, PIT_REGION); rz++)
                for (long pk : regionPeaks(rx, rz)) {
                    Pit p = pit(pk);
                    if (p == null || Math.hypot(p.cx - x0, p.cz - z0) > radius) continue;
                    double bell = 0;
                    for (float b : p.bell) bell += b;
                    out.add(new int[]{p.mx, p.mz, p.lake, (int) Math.floor(p.cx), (int) Math.floor(p.cz), (int) Math.round(10 * p.mean),
                            (int) Math.round(10 * p.under), p.desert ? 1 : 0, (int) Math.round(10 * bell / p.bell.length), (int) Math.round(10 * p.flute)});
                }
        out.sort(java.util.Comparator.comparingDouble(p -> Math.hypot(p[3] - x0, p[4] - z0)));
        return out;
    }

    /** A trait of the sinkhole at a column (see {@link #TRAIT_SHELVES}), or -1 where no pit is. */
    public double pitTrait(int x, int z, int trait) {
        Col c = column(x, z);
        return c.sOn ? pitTrait(c, trait) : -1;
    }

    /**
     * How far a pit's floor rises at a column over its lake's bed (0.18.6): in a pit with a bank
     * ({@link #TRAIT_SLOPE}), a fan of fallen rock leaning on one side of the shaft, rising from the middle of the lake to
     * a few blocks over its shore at the wall, lumpy, and keeping three blocks of headroom under the undercut's roof (so
     * it never shuts the way from the pit to the tunnels). Never below the bed, which would open rock under the lake.
     */
    private double pitRise(Col c, int x, int z) { return Math.max(fanRise(c, x, z), rubbleRise(c)); }

    /** The fan of fallen rock of a pit with a bank ({@link #TRAIT_SLOPE}), as {@link #pitRise}. */
    private double fanRise(Col c, int x, int z) {
        if (pitTrait(c, TRAIT_SLOPE) > 0.45) return 0;
        double a = 2 * Math.PI * pitTrait(c, TRAIT_SLOPE_SIDE);
        double ux = Math.cos(a), uz = Math.sin(a);
        double dx = x + 0.5 - c.pit.cx, dz = z + 0.5 - c.pit.cz;
        double along = dx * ux + dz * uz, across = Math.abs(-dx * uz + dz * ux);
        double f = clamp((along + 2) / 15.0, 0, 1), g = clamp(1 - across / 11.0, 0, 1);
        if (f <= 0 || g <= 0) return 0;
        double top = c.sThick - 2;
        if (top <= 0) return 0;
        double rise = top * Math.pow(f, 1.4) * Math.sqrt(g);
        if (rise >= 0.5) rise += 0.8 * K2 * sB.noise2(x / 5.0 + 50, z / 5.0 + 50);
        return clamp(rise, 0, top);
    }

    /**
     * Fallen rock along the foot of a pit's walls (0.37.9; Taran, 3 Dec: "the walls and floor make them look like
     * structures"): until then every pit's lake ran to its walls round a level ring of shore. Now in most pits slopes of
     * rubble lean on stretches of the wall (about 11 blocks of wall each, half the wall or more in some pits, none in about
     * one pit in five), rising from the lake to a few blocks up the wall and on under the undercut, lumpy, so the shore
     * rises and dips round the pit. Like the fan, it keeps three blocks of headroom under the undercut's roof.
     */
    private double rubbleRise(Col c) {
        double amount = clamp((c.pit.rubble - 0.2) / 0.8, 0, 1);
        if (amount <= 0) return 0;
        double top = c.sThick - 2;
        if (top <= 0) return 0;
        Pit p = c.pit;
        double f = p.mean / 11.0;
        double patch = smooth((K2 * sB.noise2(f * c.sCos + 0.379 * p.mx + 61, f * c.sSin + 0.443 * p.mz - 61) - 0.35 + 0.55 * amount) / 0.45);
        if (patch <= 0) return 0;
        // from a few blocks out in the lake up to the foot of the wall, and on under the undercut
        double foot = c.sFoot, w = 2.5 + 2.5 * amount;
        double ramp = smooth((c.sRho - (foot - w)) / w);
        if (ramp <= 0) return 0;
        double rise = (1.5 + 3.5 * amount) * patch * ramp;
        if (rise >= 0.5) rise += 0.9 * K2 * sB.noise2(c.x / 4.0 - 50, c.z / 4.0 + 50);
        return clamp(rise, 0, top);
    }

    /**
     * How far out from its pit's centre the shaft's wall stands at a height of a column, before its roughness and shelves:
     * from the rim's mouth, a block or two under the ground, out to the shaft's width there over the next dozen blocks
     * (quickly at first, so the rim overhangs like a lip). The mouth keeps 2.5 blocks of radius.
     */
    private double wallRadius(Col c, double yy) {
        double base = wallBase(c, yy);
        double u = clamp((c.gF - yy - 3) / 12.0, 0, 1);
        double bell = Math.min(c.sBell, Math.max(0, base - 2.5));
        return base - bell * (1 - u) * (1 - u);
    }

    /**
     * The shaft's wall at a height before the bell at its rim (0.37.9; Taran, 3 Dec: "the walls and floor make them look
     * like structures"). Until then it stood at one radius by angle from the bell's foot to the lake, a straight-sided well
     * whose flutes ran down it as even ribs. Now the pit's taper narrows its rim or its foot (a bell or a funnel, by pit),
     * its walls swell out and cut back in as they go down (hollows and bulges a few blocks across), and its flutes wander,
     * fade and come back. All of it goes by angle and height only, so each height of the shaft still opens as one piece
     * round the centre and no rock is left loose; the top four blocks stand straight, so the soil never hangs over.
     *
     * <p>Since 0.48.9 the sides stand in beds of rock some {@link #PIT_BED} blocks thick, each a wall of its own that juts out or
     * lies back, with a ledge where it steps in to the next. As one even slope, and as steep as they are, they came out as rows
     * of posts: each a block wide and ending at a height of its own.
     */
    private double wallBase(Col c, double yy) {
        Pit p = c.pit;
        double y = Math.min(yy, c.gF - 4);
        // the shaft, its undercut and the rock kept round it ask it at the same height one after another
        if (y == c.wbY) return c.wbR;
        // the bed it lies in, no two as thick as each other; the top of each runs over into the next within a block or two, so that
        // where a ledge climbs round the wall the shaft still opens as one piece at every height
        double beds = (y + c.sLift) / PIT_BED + 0.8 * K2 * sB.noise2(y / 11.0 + 0.31 * p.mx, 0.73 * p.mz - 50), bed = Math.floor(beds);
        double over = smooth((beds - bed - 1) * PIT_BED / 1.6 + 1), r = bedRadius(c, bed);
        if (over > 0) r = lerp(over, r, bedRadius(c, bed + 1));
        // each pit reads the noise at a place of its own
        double ox = 0.731 * p.mx, oz = 0.587 * p.mz;
        // swells and hollows, about one each 8 blocks round the wall and 7 up it
        double f = p.mean / 8.0;
        r += p.wobble * K3 * sB.noise3(f * c.sCos + ox, y / 7.0, f * c.sSin + oz);
        // the flutes: grooves about 6.5 blocks apart that wander as they go down, in stretches that fade out
        double g = p.mean / 6.5;
        double fade = clamp(0.45 + 1.2 * K3 * sA.noise3(0.5 * g * c.sCos - oz, y / 12.0, 0.5 * g * c.sSin + ox), 0, 1);
        if (fade > 0) r += p.flute * fade * K3 * sB.noise3(g * c.sCos + 31 + oz, y / 26.0 + 9, g * c.sSin - 17 - ox);
        r = Math.max(r, PIT_NARROWEST * c.sRdeep);
        c.wbY = y;
        c.wbR = r;
        return r;
    }

    /**
     * How far out one bed of rock in a pit's side stands: as far as the pit's taper has it at the bed's own height, from 0 at the
     * rim to 1 at the lake, less what the bed juts in over the shaft, some blocks further along the wall than in others. Never
     * out past where the side stood before there were beds.
     */
    private double bedRadius(Col c, double bed) {
        Pit p = c.pit;
        double s = clamp((c.gF - 4 - ((bed + 0.5) * PIT_BED - c.sLift)) / Math.max(8, c.gF - 5 - c.sLake), 0, 1);
        double t = p.taper, f = p.mean / 8.0;
        double jut = 1 / (1 + Math.exp(-5.3 * K3 * sB.noise3(f * c.sCos + 0.731 * p.mx + 40, 0.87 * bed, f * c.sSin + 0.587 * p.mz)));
        return c.sRdeep * (1 - (t > 0 ? t * (1 - s) : -t * s)) - clamp(0.3 * (p.mean - 5), 0, PIT_JUT) * jut;
    }

    /**
     * How far the pit's wall wanders in and out at a block (the 3D noise), the same for the shaft and the undercut: a slow
     * part, a little flatter up and down (beds of rock), and since 0.37.9 a quick one, so the wall is rough block by block.
     */
    private double pitRough(int x, int y, int z) {
        return PIT_ROUGH * K3 * sA.noise3(x / 9.0, y / 6.5, z / 9.0) + PIT_GRAIN * K3 * sB.noise3(x / 3.6 + 9, y / 3.2, z / 3.6 - 9);
    }

    /** Signed distance across to the pit's wall at a block (negative inside): its shaft's, or its slumped rim's slope. */
    private double pitWallDist(Col c, int x, int y, int z) {
        double yy = y + 0.5, shaft = shaftDist(c, x, y, z);
        if (shaft < 0) return shaft;
        // over a slumped stretch of the rim the ground is open down to its slope
        double slope = slumpFloor(c) - yy;
        if (c.slOut >= 0) return c.slOut < SLOPE_NEAR ? Math.min(shaft, pastSlope(c, c.slOut, yy)) : shaft;
        if (slope < 0 || slope > SLUMP_LIP) return Math.min(slope, shaft);
        // a lip the slope left too thin over the shaft came down with it, so no crumb of it hangs there
        for (int k = 1; k <= SLUMP_LIP - (int) slope; k++) if (shaftDist(c, x, y - k, z) < 0) return -0.05;
        return Math.min(slope, shaft);
    }

    /**
     * The height of the slope a slumped rim leaves at a column (0.45.8): from the pit's own rim, where it lies up to
     * {@link #SLUMP_DEPTH} under the ground, up to the ground some blocks further out, steeper the nearer the pit; far
     * over the ground where the rim stands sheer. Its stretches go by angle round the pit, about 15 blocks of rim each: one
     * side has slid in and the other stands, rather than teeth and gaps by turns.
     */
    private double slumpFloor(Col c) {
        Pit p = c.pit;
        if (c.slY == c.slY) return c.slY;
        double r = c.slY = c.gF + SOLID;
        c.slOut = SOLID;
        if (p.slump <= 0) return r;
        double rim = wallRadius(c, c.gF - 4), out = c.sRho - rim;
        if (out >= SLUMP_WIDTH + SLOPE_NEAR) return r;
        double f = p.mean / 16.0, ox = 0.619 * p.mx, oz = 0.823 * p.mz;
        // where a slump starts within SLUMP_JOIN blocks along the rim it reaches here too, so no lone tooth of soil is left between two
        double turn = Math.min(0.6, SLUMP_JOIN / p.mean), v = -1;
        for (int k = -1; k <= 1; k++) {
            double tc = k == 0 ? 1 : Math.cos(turn), ts = k * Math.sin(turn);
            v = Math.max(v, K2 * sA.noise2(f * (c.sCos * tc - c.sSin * ts) + ox - 23, f * (c.sSin * tc + c.sCos * ts) + oz + 23));
        }
        double patch = smooth((v - 0.42 + 0.95 * p.slump) / 0.5);
        if (patch <= 0) return r;
        // a small pit slumps less far; the slope's edge is ragged, by angle too, so no hollow ever lies apart from the pit
        double g = p.mean / 4.5;
        double width = Math.min(SLUMP_WIDTH, 3 + 0.9 * p.mean) * patch * (0.85 + 0.35 * K2 * sB.noise2(g * c.sCos + oz + 90, g * c.sSin + ox - 90));
        if (width < 1.5) return r;
        c.slOut = out - width;
        return out >= width ? r : (c.slY = slope(c, out, width, Math.min(SLUMP_DEPTH + REAL_GROUND, 0.9 * width)));
    }

    /**
     * Where the pack's real ground ends at a column (0.49.0): the blocks whose middle lies at or under it are the land's. The ground
     * the shapes follow is read once for every 4 by 4 columns and without the game's blend between its noise cells, so the real one
     * lies up to some blocks over it or under it. The slopes round the ways in ran out at the guess, and where the land stood
     * higher a step of bare soil ran all round them. So here the pack's density itself says where it is; only the columns on a
     * slope or right beside one ask. About {@link #REAL_GROUND} over the guess where there is no pack to ask, or no ground near it.
     */
    private double land(Col c) { return c.land == c.land ? c.land : (c.land = land(c.x, c.z, c.gF)); }

    private double land(int x, int z, double ground) {
        double about = ground + REAL_GROUND, found = pack == null ? Double.NaN : groundFrom(x, (int) Math.floor(about), z, LAND_OFF);
        return found == found ? found : about;
    }

    /** Where the pack's ground ends on from a block, up through rock or down through the open, or NaN if not within so many blocks. */
    private double groundFrom(int x, int y, int z, int most) {
        double d = pack.density(x, y, z);
        int up = d > 0 ? 1 : -1;
        for (int k = 0; k < most; k++) {
            double e = pack.density(x, y + up, z);
            // rock over 0, air under it: the ground's top block is the last one over it, and it runs on smoothly from block to block
            if (e > 0 != d > 0) return (up > 0 ? y + d / (d - e) : y - 1 + e / (e - d)) + 0.5;
            y += up;
            d = e;
        }
        return Double.NaN;
    }

    /**
     * How far a block lies from what a slope leaves open, {@code out} blocks past the slope's end, where it comes up level
     * with the land. The game blends the cut between every fourth block and works it out only near an opening, so without
     * it the slopes ended a few blocks short, in a step.
     */
    private double pastSlope(Col c, double out, double yy) {
        double under = land(c) - yy;
        return under <= 0 ? out : Math.sqrt(out * out + under * under);
    }

    /**
     * The height of a slumped slope {@code out} blocks out from the wall it slid in over: from {@code depth} under the land
     * there up to the land {@code width} blocks out, steeper the nearer the wall. Its steps wander in and out (less than a
     * block for each block out, so it always falls toward the wall and no hollow lies apart in it). It never runs down to
     * the sea's level, so no river or sea beside it breaks in over it: in low land the whole slope is the shallower for it
     * (0.49.0; until then it ran as deep as elsewhere and ended on a flat shelf right over the sea's level, all round the shaft).
     */
    private double slope(Col c, double out, double width, double depth) {
        double t = clamp(1 - Math.max(0, out + 0.75 * K2 * sB.noise2(c.x / 3.5 - 60, c.z / 3.5 + 60)) / width, 0, 1), land = land(c);
        return land - clamp(land - overhead.seaLevel() - 0.5, 0, depth) * Math.pow(t, 1.4);
    }

    /**
     * Signed distance across to the shaft's wall at a block (negative inside), its roughness and shelves in and its core
     * open. Over its bell, from 4 blocks under the ground, the wall stands straight up (its roughness taken at that
     * height), so the ground's top blocks at the rim never hang over a block the pit opens under them; and the tip of a
     * shelf that no rock holds to the wall opens ({@link #shelfHeld}), so none floats in the shaft.
     */
    private double shaftDist(Col c, int x, int y, int z) {
        double yy = y + 0.5;
        double wall = wallRadius(c, yy), rough = pitRough(x, Math.min(y, (int) Math.floor(c.gF) - 4), z);
        double bare = Math.max(wall + rough, PIT_CORE);
        double shelf = shelf(c, yy, wall);
        if (shelf <= 0) return c.sRho - bare;
        double d = c.sRho - Math.max(wall + rough - shelf, PIT_CORE);
        // a block of shelf: held where the blocks between it and the bare wall are rock too
        if (d >= 0 && c.sRho < bare && !shelfHeld(c, x, y, z)) return -0.05;
        return d;
    }

    /**
     * True where a block of a shelf (rock only for its shelf) holds to the wall: each block from it toward the wall,
     * along the axis it lies furthest out on (which those blocks lie furthest out on too, so every block of a shelf asks
     * the same of the blocks behind it), is rock up to one the bare wall makes rock.
     */
    private boolean shelfHeld(Col c, int x, int y, int z) {
        double dx = x + 0.5 - c.pit.cx, dz = z + 0.5 - c.pit.cz;
        int ex = 0, ez = 0;
        if (Math.abs(dx) >= Math.abs(dz)) ex = dx >= 0 ? 1 : -1;
        else ez = dz >= 0 ? 1 : -1;
        double yy = y + 0.5;
        for (int k = 1; k <= 6; k++) {
            int nx = x + k * ex, nz = z + k * ez;
            Col n = column(nx, nz);
            // out of this pit's reach: rock
            if (!n.sOn || n.sCx != c.sCx || n.sCz != c.sCz) return true;
            double wall = wallRadius(n, yy), rough = pitRough(nx, Math.min(y, (int) Math.floor(n.gF) - 4), nz);
            if (n.sRho >= Math.max(wall + rough, PIT_CORE)) return true;
            if (n.sRho < Math.max(wall + rough - shelf(n, yy, wall), PIT_CORE)) return false;
        }
        return false;
    }

    /** The undercut's roof at a block: some blocks over the lake, lumpy (more so since 0.37.9), and kept 6 blocks under the ground. */
    private double underTop(Col c, int x, int y, int z) {
        return Math.min(c.sLake + 1 + c.sThick + 1.3 * K3 * roughN.noise3(x / 7.0 + 20, y / 5.0, z / 7.0 + 20), c.gF - 6);
    }

    /**
     * How far out the undercut's back wall stands at a block (its roughness included): it runs in further here and less
     * there, from the shaft's wall at its height (0.37.9: from the outline at depth before).
     */
    private double underRadius(Col c, int x, int y, int z, double rough) {
        return wallBase(c, y + 0.5) + c.sUnder * (0.55 + 0.45 * K3 * sB.noise3(x / 25.0 + 5, y / 15.0, z / 25.0 + 5)) + rough;
    }

    /** Signed distance to the pit and the undercut at its foot (negative inside), roughly in blocks. */
    private double sinkDist(Col c, int x, int y, int z) {
        double yy = y + 0.5;
        // the lake's bed, or the fallen rock over it
        double bed = c.sLake - 1.5 + pitRise(c, x, z);
        if (yy < bed) return bed + 0.5 - yy;
        // the lake's two levels: one footprint for both (0.31.3), so no rock of the wall or the undercut's floor juts out
        // over its lower level
        if (y <= c.sLake) return Math.max(lakeFoot(c, x, z, bed), bed + 0.5 - yy);
        return overLake(c, x, y, z, bed);
    }

    /**
     * {@link #sinkDist} over the lake: the shaft up through the ground (and {@link #PIT_SKY} over it, 0.37.9, so no ground
     * the estimate missed is left over the mouth), and the undercut round its foot.
     */
    private double overLake(Col c, int x, int y, int z, double bed) {
        double yy = y + 0.5;
        double pit = Math.max(pitWallDist(c, x, y, z), Math.max(bed + 0.5 - yy, yy - (c.gF + PIT_SKY)));
        double floor = Math.max(c.sLake + 1, bed + 0.5);
        if (yy < floor - 3 || yy > c.sLake + c.sThick + 6) return pit;
        // the undercut: its roof comes down toward its back
        double rough = pitRough(x, y, z);
        double top = underTop(c, x, y, z), back = clamp((c.sRho - wallBase(c, yy)) / Math.max(1.5, c.sUnder), 0, 1);
        double cave = Math.max(c.sRho - underRadius(c, x, y, z, rough), Math.max(floor - yy, yy - (top - 2 * back)));
        // (0.37.9) over the floor, where the undercut's roof meets the shaft's wall, the two join in a rounded corner, so
        // the wall's grain leaves no speck of rock standing alone in the corner
        if (yy > floor + 1 && Math.abs(pit - cave) < PIT_CORNER) return smin(pit, cave, PIT_CORNER);
        return Math.min(pit, cave);
    }

    /** Over how many blocks the undercut's roof and the shaft's wall join (0.37.9). */
    static final double PIT_CORNER = 1.2;

    /**
     * How far a column lies out of its pit's lake, negative in it: within {@link #lakeRadius} and with the shaft or the
     * undercut open over it (so no rock lies on the water; where the undercut's roof comes down onto the lake, the lake
     * stops short of it).
     */
    private double lakeFoot(Col c, int x, int z, double bed) {
        double d = c.sRho - lakeRadius(c, x, z);
        if (d < 0 && overLake(c, x, c.sLake + 1, z, bed) >= 0) d = 0.5;
        return d;
    }

    /** The pit itself (not its undercut), open from the lake's bed (or the fallen rock over it) up through the ground. */
    private boolean inPit(Col c, int x, int y, int z) {
        double yy = y + 0.5;
        if (yy < c.sLake - 1.5 + pitRise(c, x, z)) return false;
        return pitWallDist(c, x, y, z) < 0;
    }

    /**
     * How far a column's part of its lake reaches from the pit's centre: the shaft's foot, or the undercut less a dry
     * shore at its back, whichever runs further; the same at both of the lake's levels, so neither overhangs the other.
     */
    private double lakeRadius(Col c, int x, int z) {
        int y = c.sLake;
        double rough = pitRough(x, y, z);
        return Math.max(Math.max(wallRadius(c, y + 0.5) + rough, PIT_CORE), underRadius(c, x, y + 1, z, rough) - PIT_SHORE);
    }

    /**
     * How far a height of a column lies from what of its pit other caves keep off (0.31.3), negative inside, roughly in
     * blocks: the shaft over the undercut, up to the ground, and the lake with the rock under it, both counted across
     * from the wall's outmost reach (its roughness at its most). Into the undercut's band it grows 3 a block down from
     * the shaft and 4 a block up from the lake, so a tunnel that meets the undercut is rounded off at the band's edges,
     * not cut flat; inside the band other caves may open into the undercut. {@link #SOLID} where no pit is near.
     *
     * <p>Since 0.37.9 (Taran, 3 Dec: "the walls and floor make them look like structures from inside other caves") the
     * rock kept round the shaft follows the wall at each height (its swells and hollows, {@link #wallBase}), not one
     * radius by angle from top to bottom, and the rock under and round the lake is a lens, not a disc: its top falls
     * away past the lake's shore and its underside bows down under the middle and up toward its edge. And all of it
     * swells out in lumps by up to {@link #PIT_LUMP} ({@link #pitLumps}), never in, so the pack's caves, which are
     * sealed off in it, no longer end at a smooth round wall over a flat floor, and our own shapes' ends are as rough.
     * Every caller asks only whether it is under {@code PIT_KEEP + PIT_SOFT}, so from there up it may answer with a bound
     * under the true distance, without working out the wall or the lumps.
     */
    private double pitKeep(Col c, int y) {
        if (!c.sNear) return SOLID;
        double yy = y + 0.5;
        if (yy > c.gF + 1) return SOLID;
        double lake = c.sLake, band = lake + 1 + c.sThick - 0.5;
        double poolOut = Math.max(0, c.sUnder - PIT_SHORE);
        // well clear of all of it (the farthest the wall reaches at this angle, at any height): no wall worked out
        double clear = c.sRho - (c.sRfar + PIT_ROUGH_MAX + poolOut) - PIT_LUMP;
        if (clear >= PIT_KEEP + PIT_SOFT + 8) return clear;
        double bot = lake - 2 - SEAM - PIT_LENS;
        if (yy < bot - PIT_KEEP - PIT_SOFT - PIT_LUMP - 8) return bot - PIT_LUMP - yy;
        // the shaft: across from the wall at this height, down to the undercut's band
        double across = c.sRho - (wallBase(c, yy) + PIT_ROUGH_MAX), side = 3 * (band - yy);
        // the lake: a lens round it
        double foot = c.sFoot + PIT_ROUGH_MAX + poolOut;
        double out = c.sRho - foot;
        double top = lake + 0.5 - 0.8 * Math.max(0, out - 3);
        double under = lake - 2 - SEAM - PIT_LENS * clamp(1 - c.sRho / Math.max(1, foot), 0, 1) + 1.2 * Math.max(0, out) - yy;
        double over = 4 * (yy - top);
        // with the lumps at their most: far enough that no caller minds, the lumps are not worked out
        double least = Math.min(Math.max(across - PIT_LUMP, side), Math.max(out - PIT_LUMP, Math.max(over, under - PIT_LUMP)));
        if (least >= PIT_KEEP + PIT_SOFT) return least;
        double lump = pitLumps(c.x, y, c.z);
        return Math.min(Math.max(across - lump, side), Math.max(out - lump, Math.max(over, under - lump)));
    }

    /** How much deeper the rock under a pit's lake reaches under its middle than at its shore (0.37.9). */
    static final double PIT_LENS = 2.5;

    /**
     * How far the rock a pit keeps swells out past its keep at a block (0.37.9): 0 to {@link #PIT_LUMP}, in lumps a few
     * blocks across and smaller knobs on them.
     */
    private double pitLumps(int x, int y, int z) {
        double n = 0.7 * K3 * roughN.noise3(x / 7.5 - 40, y / 6.0 + 3, z / 7.5 + 40) + 0.3 * K3 * roughN.noise3(x / 4.2 + 17, y / 3.8 - 5, z / 4.2 - 17);
        return PIT_LUMP * clamp(0.5 + 0.55 * n, 0, 1);
    }

    /** A shape's distance {@code d} kept off a pit near its column (see {@link #pitKeep}), blended over {@link #PIT_SOFT}. */
    private double pitKeepOff(Col c, int y, double d) {
        double k = pitKeep(c, y);
        return k >= PIT_KEEP + PIT_SOFT ? d : smax(d, PIT_KEEP - k, PIT_SOFT);
    }

    /**
     * Where the pack's caves may not open round a sinkhole (0.31.3): within {@link #PIT_PACK_KEEP} of what other caves
     * keep off ({@link #pitKeep}), 4 blocks or more under the lowest ground near (the open air over the ground is never
     * filled), and not in or round Tectonic's rivers, which keep their own way. {@code UpperSeal} turns it to rock.
     */
    public boolean pitSeal(int x, int y, int z) {
        if (!sinkholes) return false;
        Col c = pitColumn(x, z);
        return c.sNear && pitSealAt(c, y);
    }

    private boolean pitSealAt(Col c, int y) {
        return y <= c.low - 4 && pitKeep(c, y) < PIT_PACK_KEEP && !(keepRivers && riverDist(c, y) < RIVER_KEEP + RIVER_SOFT);
    }

    /** True where no carver may cut round a sinkhole: within {@link #PIT_PACK_KEEP} of what other caves keep off. */
    public boolean pitKept(int x, int y, int z) {
        if (!sinkholes) return false;
        Col c = pitColumn(x, z);
        return c.sNear && pitKeep(c, y) < PIT_PACK_KEEP;
    }

    /** Per thread, light columns that know only their ground and the pit near them ({@link #pitColumn}), apart from the main cache. */
    private final PerThread<Col[]> pitCols = PerThread.withInitial(() -> {
        Col[] a = new Col[1024];
        for (int i = 0; i < a.length; i++) a[i] = new Col();
        return a;
    });

    /**
     * A column with only what the rock kept round a pit asks for ({@link #pitKeep}, {@link #pitSealAt}): its ground, its
     * lowest ground and the pit near it ({@link #pitNear}), in a cache of its own. Working it out never works out another
     * column's shapes, so it may be asked while a column is being filled (0.37.9). Until then the seal went through the
     * main cache, and the check whether a hall's stalactites keep thick rock round them ({@link #anchored}) asked it of
     * the columns beside them in the middle of their own fill: each of those filled its own hall and asked the columns
     * beside it in turn, a chain across the hall that overflowed the stack (Distant Horizons' world generation on
     * Taran's game, 3 Dec 2026) and could put one column's answers in another's slot.
     */
    private Col pitColumn(int x, int z) {
        Col c = pitCols.get()[((x & 31) << 5) | (z & 31)];
        if (c.valid && c.x == x && c.z == z) return c;
        c.x = x;
        c.z = z;
        c.valid = true;
        c.rv = null;
        c.gF = fineGround(x, z);
        c.low = lowGround(x, z);
        pitNear(c);
        return c;
    }

    /** The springs found so far, per thread, by pit: a direct-mapped cache of pits' keys and their springs {x, y, z}. */
    private static final int SPRING_SLOTS = 64;
    private final PerThread<long[]> springKeys = PerThread.withInitial(() -> {
        long[] a = new long[SPRING_SLOTS];
        java.util.Arrays.fill(a, Long.MIN_VALUE);
        return a;
    });
    private final PerThread<int[]> springAt = PerThread.withInitial(() -> new int[3 * SPRING_SLOTS]);

    /**
     * A sinkhole's spring (0.18.6): about one pit in six has one ({@link #TRAIT_FALL}), high on the wall of the shaft,
     * whose water pours down into the lake (a waterfall; with the rifts' springs the only water of the shapes that
     * flows, {@link #SPRING}). The height of the spring at a column, or NO_Y where none is.
     */
    int sinkSpring(Col c) {
        if (c.sSpringDone) return c.sSpringY;
        c.sSpringDone = true;
        c.sSpringY = NO_Y;
        if (!c.sOn) return NO_Y;
        long key = ((long) c.sCx << 32) ^ (c.sCz & 0xffffffffL);
        int slot = (int) ((key * 0x9E3779B97F4A7C15L) >>> 58);
        long[] keys = springKeys.get();
        int[] at = springAt.get();
        if (keys[slot] != key) {
            int[] s = findSpring(c.sCx, c.sCz);
            keys[slot] = key;
            at[3 * slot] = s == null ? 0 : s[0];
            at[3 * slot + 1] = s == null ? NO_Y : s[1];
            at[3 * slot + 2] = s == null ? 0 : s[2];
        }
        if (at[3 * slot + 1] != NO_Y && at[3 * slot] == c.x && at[3 * slot + 2] == c.z) c.sSpringY = at[3 * slot + 1];
        return c.sSpringY;
    }

    /**
     * Where the pit round (cx, cz) keeps its spring, or null: about one pit in six has one. Its side and height come
     * from the pit's middle, the height somewhere up the shaft between the chamber's roof and the soil; the spring is the
     * first block of the wall out along that side, kept only where the rock closes over it, under it and on every side
     * but the pit's (the pack's caves too), so its water runs only into the pit. Up to six sides and heights are tried.
     * Reads the columns on its own copies, never the cache (they lie far apart, and would push out the asker's).
     */
    int[] findSpring(int cx, int cz) {
        Pit p = scratch(cx, cz).pit;
        if (p == null || p.mx != cx || p.mz != cz) return null;
        // read at the pit's centre (0.31.3: the outline's centre may lie a few blocks off its peak)
        Col m = scratch((int) Math.floor(p.cx), (int) Math.floor(p.cz));
        // nothing pours into a desert's hollow (Taran, 18 Nov: no sandfalls, no springs; its pool lies hidden)
        if (!m.sOn || m.sCx != cx || m.sCz != cz || p.desert || pitTrait(m, TRAIT_FALL) > FALL_SHARE) return null;
        long h = Hashing.mix(seed ^ 0x5B1C5EL, cx, cz, 3);
        double lo = m.sLake + 1 + m.sThick + 4, hi = m.gF - 9;
        if (hi - lo < 3) return null;
        for (int t = 0; t < 6; t++) {
            int ys = (int) Math.floor(lo + Hashing.unit(Hashing.mix(h, 1, t, 0)) * (hi - lo));
            double a = 2 * Math.PI * (Hashing.unit(Hashing.mix(h, 2, 0, 0)) + t / 3.0 + (t >= 3 ? 1 / 6.0 : 0));
            int[] s = springAlong(p, ys, Math.cos(a), Math.sin(a));
            if (s != null) return s;
        }
        return null;
    }

    /** The first block of the pit's wall out from its centre along (ux, uz) at height ys, if a spring may open there. */
    private int[] springAlong(Pit p, int ys, double ux, double uz) {
        int cx = p.mx, cz = p.mz;
        boolean open = false;
        int px = Integer.MIN_VALUE, pz = 0;
        for (double r = 0; r < 64; r += 0.5) {
            int x = (int) Math.floor(p.cx + r * ux), z = (int) Math.floor(p.cz + r * uz);
            if (x == px && z == pz) continue;
            px = x;
            pz = z;
            Col n = scratch(x, z);
            if (n.sOn && sinkDist(n, x, ys, z) < 0 && raw(n, x, ys, z, false) > 0) {
                open = true;
                continue;
            }
            if (!open) continue;
            // the wall: of this pit (so its column finds this spring again), rock to every shape, over and under the
            // spring too, under the soil
            if (!n.sOn || n.sCx != cx || n.sCz != cz || ys > n.gF - 8 || raw(n, x, ys, z, false) <= 0) return null;
            for (int dy = -1; dy <= 1; dy += 2)
                if (sinkDist(n, x, ys + dy, z) < 0.3 || raw(n, x, ys + dy, z, false) <= 0) return null;
            // every side either the pit's open space (at least one) or rock
            int pits = 0;
            for (int k = 0; k < 4; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0);
                Col b = scratch(nx, nz);
                if (raw(b, nx, ys, nz, false) <= 0) return null;
                if (b.sOn && sinkDist(b, nx, ys, nz) < 0) pits++;
            }
            if (pits == 0) return null;
            if (pack != null)
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++)
                    for (int y = ys - SEAM - 1; y <= ys + 1; y++) if (pack.density(x + dx, y, z + dz) < 0) return null;
            return new int[]{x, ys, z};
        }
        return null;
    }

    /** A column worked out on its own, outside the per-thread cache, without bulbs or swamp pools. */
    Col scratch(int x, int z) {
        Col c = new Col();
        c.x = x;
        c.z = z;
        c.valid = true;
        fill(c, false);
        return c;
    }

    // ================================================================================================ queries

    /**
     * Signed distance (in blocks, roughly) to the open space of every shape: negative inside, {@link #SOLID} far off. The
     * thin rock between a shape and the pack's caves counts as open ({@link #seam}).
     */
    public double carve(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return SOLID;
        return carve(c, x, y, z);
    }

    /** As {@link #carve(int, int, int)} inside the column's range, with the merge. */
    private double carve(Col c, int x, int y, int z) {
        if (pack == null) return carve0(c, x, y, z);
        double d = carve0At(c, y);
        if (d >= 0 && d < SEAM_GATE && seam(c, y) != NO_SEAM) return SEAM_OPEN;
        return d;
    }

    /** The open space with its still water carved in, before the merge with the pack's caves. */
    private double carve0(Col c, int x, int y, int z) {
        double d = raw(c, x, y, z);
        // still water is open, whether it is sunk into rock (a pool, a stream) or lies in open space (a sinkhole's lake:
        // until 0.18.6 the water was carved only where the rock was nearly shut, so the fill below took the middle of
        // every lake and only its edges kept their water)
        if (water(c, y)) return Math.min(d, -0.5);
        // a sinkhole's lake where its rock cannot hold it fills in, so its water never meets air at its own level; not
        // where another shape is open (a rift through the pit), which would leave the fill hanging in that open space
        if (d < 0.5 && c.sOn && lakeBlock(c, x, y, z, c.sLake) && othersShut(c, x, y, z)) return 0.5;
        return d;
    }

    /** True where no shape but the sinkhole is open: the warrens, the rift and the hall are rock there. */
    private boolean othersShut(Col c, int x, int y, int z) { return raw(c, x, y, z, false) > 0; }

    /** The shapes' open space before any still water: the minimum over every shape, its springs and formations. */
    private double raw(Col c, int x, int y, int z) { return raw(c, x, y, z, true); }

    /** {@link #raw(Col, int, int, int)}, leaving the sinkhole out unless {@code sink}. */
    private double raw(Col c, int x, int y, int z, boolean sink) { return raw(c, x, y, z, sink, true); }

    /** {@link #raw(Col, int, int, int, boolean)}; without {@code keep}, as if no river were there (for the dev scans). */
    private double raw(Col c, int x, int y, int z, boolean sink, boolean keep) {
        double d = SOLID;
        int owner = -1;
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i] && c.bulb[i] == null) continue;
            double w = vaultDist(c, i, x, y, z);
            if (i == 0 && underSky(c)) w = wayDist(c, w, x, y, z);
            // near a pit, where the top sheet dips onto the lower one, the two join smoothly, so no lone block is left
            // between them (0.31.3)
            if (i == 1 && c.sJoin > 0 && Math.abs(w - d) < c.sJoin) {
                d = smin(d, w, c.sJoin);
                owner = WARRENS;
            } else if (w < d) {
                d = w;
                owner = WARRENS;
            }
        }
        if (c.rOn) {
            double r = riftDist(c, x, y, z);
            if (r < d) { d = r; owner = RIFTS; }
            if (d > -0.5 && y == spring(c)) { d = -0.5; owner = RIFTS; }
        }
        if (c.hOn) {
            double h = hallDist(c, x, y, z);
            if (h < d) { d = h; owner = HALLS; }
            if (d > -0.5 && y == fallAt(c, y)) { d = -0.5; owner = HALLS; }
        }
        if (c.cliff != null) {
            double k = cliffs.dist(c.cliff, x, y, z);
            if (k < d) { d = k; owner = CLIFFS; }
        }
        // a sinkhole stands alone (0.31.3): the other shapes keep PIT_KEEP blocks of rock from its shaft and its lake
        if (c.sNear && d < PIT_KEEP + PIT_SOFT + 8) d = pitKeepOff(c, y, d);
        // and they stay off a swamp's pool, so its water stays in it; the pool itself, and the way under it to its room
        if (c.sump != null) {
            if (d < SwampPools.KEEP + SwampPools.SOFT + 8) {
                double k = pools.keep(c.sump, x, y, z);
                if (k < SwampPools.KEEP + SwampPools.SOFT) d = smax(d, SwampPools.KEEP - k, SwampPools.SOFT);
            }
            double p = pools.dist(c.sump, x, y, z);
            if (p < d) { d = p; owner = POOLS; }
        }
        if (sink && c.sOn) {
            double s = sinkDist(c, x, y, z);
            // where another shape meets the undercut, the two join smoothly, so no lone block is left between them
            double m = Math.abs(d - s) < PIT_JOIN ? smin(d, s, PIT_JOIN) : Math.min(d, s);
            if (s < d) owner = SINKHOLES;
            d = m;
            if (d > -0.5 && y == sinkSpring(c)) { d = -0.5; owner = SINKHOLES; }
        }
        // Tectonic's rivers: every shape closes RIVER_KEEP short of a river's open space
        if (keep && keepRivers && d < RIVER_KEEP + RIVER_SOFT) d = keepOff(c, y, d);
        // a root pillar or a bulb's root shuts its own blocks, and keeps the open space round it near enough to the rock
        // that the interpolation between noise cells (UpperFine) works its edges out block by block
        if (d < 0 && owner == WARRENS && c.forest && warrens && !othersOpen(c, x, y, z))
            for (int i = 0; i < 2; i++) {
                if (c.wOn[i]) {
                    double p = pillarAt(c, i, x, y, z);
                    if (p < 4) d = Math.max(d, -p);
                }
                if (c.bulb[i] != null) {
                    double p = bulbRootDist(c.bulb[i], x, y, z);
                    if (p < 4) d = Math.max(d, -p);
                }
            }
        // round a long stalactite or stalagmite the hall's air stays near the rock (CONE_NEAR), so the interpolation
        // between noise cells works it out block by block down to its point (0.33.6)
        if (d < 0 && owner == HALLS && y >= c.fineLo && y <= c.fineHi) d = Math.max(d, -CONE_NEAR);
        if (d < 0 && formationOf(c, owner, x, y, z) != 0) return 0.5;
        return d;
    }

    /** True where a rift, hall or sinkhole is open at a block. */
    private boolean othersOpen(Col c, int x, int y, int z) {
        return c.rOn && riftDist(c, x, y, z) < 0 || c.hOn && hallDist(c, x, y, z) < 0 || c.sOn && sinkDist(c, x, y, z) < 0;
    }

    // ------------------------------------------------------------------------------------------------ Tectonic's rivers

    /**
     * How far a height of a column lies from a river's open space ({@link RiverField#dist}): 0 in it, {@link RiverField#FAR}
     * with none in reach or no rivers kept off.
     */
    private double riverDist(Col c, int y) {
        if (!keepRivers || y < RiverField.Y_MIN - RiverField.REACH || y > RiverField.Y_MAX + RiverField.REACH) return RiverField.FAR;
        RiverField.Tile t = c.rv;
        if (t == null) c.rv = t = rivers.tile(c.x >> 4, c.z >> 4);
        return t.dist(c.x, y, c.z);
    }

    /**
     * The shapes' distance {@code d} at a height of a column, closed {@link #RIVER_KEEP} short of a river under its water
     * line: the larger of it and the river's keep, blended over {@link #RIVER_SOFT} where the two meet, so a tunnel that
     * runs at a river under the water line ends in a round dome and a hall in a smooth wall. The keep is the lesser of
     * {@code RIVER_KEEP - r} (positive within RIVER_KEEP of the river's open space) and the height under the water line
     * (half a block over the water's top block): over the water line it never closes a shape, which opens there into the
     * river's air, and it goes from one to the other one block at a time, so the noise cells' blend between their
     * corners (UpperFine) still finds the closed rock under the water line block by block.
     */
    private double keepOff(Col c, int y, double d) {
        double r = riverDist(c, y);
        if (r >= RIVER_KEEP + RIVER_SOFT) return d;
        return smax(d, Math.min(RIVER_KEEP - r, rivers.waterTop() + 0.5 - y), RIVER_SOFT);
    }

    /**
     * True under a river's water line within {@link #RIVER_KEEP} of it (the river's water itself included): rock the merge
     * never opens, and a river the shapes never merge into, so the water stays put.
     */
    private boolean wetKeep(Col c, int y) { return y <= rivers.waterTop() && riverDist(c, y) < RIVER_KEEP; }

    /** The larger of a and b, rounded where they come within k of each other (a polynomial smooth maximum). */
    /** A smooth minimum of two distances, blended over {@code k} (the opposite of {@link #smax}). */
    static double smin(double a, double b, double k) { return -smax(-a, -b, k); }

    static double smax(double a, double b, double k) {
        double h = Math.max(k - Math.abs(a - b), 0) / k;
        return Math.max(a, b) + h * h * k * 0.25;
    }

    /**
     * For the dev scans: true where a shape would be open at a block if it ran on through the rivers (its open space before
     * any still water, without {@link #RIVER_KEEP}).
     */
    public boolean openUnkept(int x, int y, int z) {
        Col c = column(x, z);
        return y >= c.lo && y <= c.hi && raw(c, x, y, z, true, false) < 0;
    }

    /** True where the shapes open a block, before any still water (0.45.8, for what grows round the ways in). */
    public boolean carved(int x, int y, int z) {
        Col c = column(x, z);
        return y >= c.lo && y <= c.hi && raw(c, x, y, z) < 0;
    }

    /**
     * How far a block lies from the nearest of Tectonic's rivers, up to {@link RiverField#REACH} ({@link RiverField#FAR}
     * past it, and where the shapes keep off no rivers).
     */
    public double riverDist(int x, int y, int z) {
        if (!keepRivers || y < RiverField.Y_MIN - RiverField.REACH || y > RiverField.Y_MAX + RiverField.REACH) return RiverField.FAR;
        return rivers.dist(x, y, z);
    }

    /** For the dev scans: {@link #riverDist(int, int, int)} whether or not the shapes keep off the rivers. */
    public double riverDistAny(int x, int y, int z) { return rivers == null ? RiverField.FAR : rivers.dist(x, y, z); }

    /** For the dev scans: the same shapes with the warrens kept off the sea, or not. */
    public UpperShapes keepingSeas(boolean keep) {
        return keep == keepSeas ? this
                : new UpperShapes(seed, packFloor, overhead, dens, pack, rivers, keepRivers, keep, warrens, rifts, halls, sinkholes, wormTunnels);
    }

    /** For the dev scans: true where a column's ground lies under the sea or on its shore ({@link #seaGround}). */
    public boolean onSea(int x, int z) { return seaGround(x, z); }

    /**
     * For the dev scans: the warren sheets open at a column at their tunnels' middle height, bit i for sheet i (a bulb's
     * dome counts).
     */
    public int warrenFootprint(int x, int z) {
        Col c = column(x, z);
        int bits = 0;
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i] && c.bulb[i] == null) continue;
            if (vaultDist(c, i, x, (int) Math.floor(c.wYc[i]), z) < 0) bits |= 1 << i;
        }
        return bits;
    }

    /** For the dev scans: the shape open at a block if it ran on through the rivers ("warrens" and so on), or null. */
    public String openShape(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return null;
        for (int i = 0; i < 2; i++) if ((c.wOn[i] || c.bulb[i] != null) && vaultDist(c, i, x, y, z) < 0) return NAMES[WARRENS];
        if (c.rOn && riftDist(c, x, y, z) < 0) return NAMES[RIFTS];
        if (c.hOn && hallDist(c, x, y, z) < 0) return NAMES[HALLS];
        if (c.sOn && sinkDist(c, x, y, z) < 0) return NAMES[SINKHOLES];
        if (c.cliff != null && cliffs.dist(c.cliff, x, y, z) < 0) return NAMES[CLIFFS];
        if (c.sump != null && pools.dist(c.sump, x, y, z) < 0) return NAMES[POOLS];
        return null;
    }

    /** {@link #raw} at any block, {@link #SOLID} outside its column's range. */
    private double raw(int x, int y, int z) {
        Col c = column(x, z);
        return y < c.lo || y > c.hi ? SOLID : raw(c, x, y, z);
    }

    // ------------------------------------------------------------------------------------------------ still water

    /**
     * The heights a column holds still water at (each block sunk under a floor or lying in a sinkhole's lake): its
     * warren pools, its hall pool, its stretch of rift stream and its sinkhole's lake, where the rock round each holds
     * it. Worked out once per column.
     */
    private void waterLevels(Col c) {
        if (c.waterDone) return;
        c.waterDone = true;
        c.waterN = 0;
        if (c.wOn[0] || c.wOn[1]) {
            warrenPools(c);
            for (int i = 0; i < 2; i++) if (c.wPool[i] != NO_Y) addWater(c, c.wPool[i]);
        }
        // a bulb's pool: one block sunk under its flat middle, two in a deep pool's middle, all of it or none (not where a
        // root dips in: the root's wood stands in the water there)
        for (int i = 0; i < 2; i++) {
            Bulb b = c.bulb[i];
            if (b == null) continue;
            int depth = b.poolDepth(poolWobble(c.x, c.z), c.x, c.z);
            if (depth == 0 || !bulbPoolHolds(b)) continue;
            for (int k = 1; k <= depth; k++) if (bulbRootDist(b, c.x, b.fl - k, c.z) >= 0) addWater(c, b.fl - k);
        }
        if (c.hOn && hallPool(c)) {
            addWater(c, c.hFloor - 1);
            // deeper inside (0.33.6), as far down as the rock round it holds
            int depth = hallPoolDepth(c);
            for (int k = 2; k <= depth && holds(c.x, c.hFloor - k, c.z, NO_Y) && packHolds(c.x, c.hFloor - k, c.z); k++)
                addWater(c, c.hFloor - k);
        }
        if (riftPool(c)) addWater(c, c.rFloor - 1);
        if (c.sOn) {
            // the lake: its upper level where it holds, its lower one where it holds and the upper one is water too, so
            // the rock a level that cannot hold fills in with never sits on water (0.31.3: a strip of rock and moss lay
            // across a lake where its upper level met the pack's cave)
            int lake = c.sLake;
            boolean top = lakeBlock(c, c.x, lake, c.z, lake) && holds(c.x, lake, c.z, lake) && packHolds(c.x, lake, c.z) && riverLets(c, lake);
            if (top && lakeBlock(c, c.x, lake - 1, c.z, lake) && holds(c.x, lake - 1, c.z, lake) && packHolds(c.x, lake - 1, c.z)
                    && riverLets(c, lake - 1)) addWater(c, lake - 1);
            if (top) addWater(c, lake);
        }
    }

    /** True where a river is far enough that still water may stand at a height of a column (see {@link #addWater}). */
    private boolean riverLets(Col c, int y) { return riverDist(c, y) >= RIVER_DRY && riverDist(c, y + 1) >= RIVER_DRY; }

    private void addWater(Col c, int y) {
        for (int i = 0; i < c.waterN; i++) if (c.waterY[i] == y) return;
        // none in the rock a river keeps (the open space over it closes there), nor near enough that a river could take it
        if (riverDist(c, y) < RIVER_DRY || riverDist(c, y + 1) < RIVER_DRY) return;
        c.waterY[c.waterN++] = y;
    }

    /** Still water at this column and height (a pool, a stretch of stream or a sinkhole's lake). */
    boolean water(Col c, int y) {
        waterLevels(c);
        for (int i = 0; i < c.waterN; i++) if (c.waterY[i] == y) return true;
        return c.sump != null && SwampPools.wet(c.sump, y);
    }

    /**
     * A block of the sinkhole lake at height {@code lake}: in a pit of that lake, at the lake's level or one under, where
     * the pit is open (one footprint for both levels, see {@link #sinkDist}).
     */
    private boolean lakeBlock(Col c, int x, int y, int z, int lake) {
        return c.sOn && c.sLake == lake && y >= lake - 1 && y <= lake && sinkDist(c, x, y, z) < 0;
    }

    /**
     * Whether still water at a block stays put: the four blocks beside it and the one under it are rock to every shape
     * (for a sinkhole's lake, {@code lake}, they may also be the same lake's water or the rock it fills in with, see
     * {@link #carve(Col, int, int, int)}, but not a block of it another shape opens). The pack's caves and the canyons
     * are kept out of that rim by {@link #rim}.
     */
    private boolean holds(int x, int y, int z, int lake) {
        for (int k = 0; k < 5; k++) {
            int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0), ny = k == 4 ? y - 1 : y;
            if (lake != NO_Y) {
                Col n = column(nx, nz);
                if (lakeBlock(n, nx, ny, nz, lake) && othersShut(n, nx, ny, nz)) continue;
            }
            // the way down to a swamp's pool, in the bed of a room's: water too
            if (pooled(nx, ny, nz)) continue;
            if (raw(nx, ny, nz) <= 0) return false;
        }
        return true;
    }

    /** True for a block of the water of a swamp's pool, or of the way under it to its room (0.45.9). */
    private boolean pooled(int x, int y, int z) {
        if (pools.near(x >> 2, z >> 2).length == 0) return false;
        return SwampPools.wet(column(x, z).sump, y);
    }

    /**
     * True where the rock round the shapes' still water lies: within 2 blocks across of a block of it, from its height
     * down to {@link #SEAM} + 1 under it (what {@link #packHolds} asks of the pack's caves). The canyons stay out of it too
     * where the shapes merge with the pack's caves, so no pool keeps only a one-block rim beside a canyon.
     */
    public boolean nearWater(int x, int y, int z) {
        if (pack == null) return false;
        if (pools.near(x >> 2, z >> 2).length > 0 && pools.seals(column(x, z).sump, x, y, z)) return true;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Col n = column(x + dx, z + dz);
                if (y < n.lo - SEAM - 2 || y > n.hi) continue;
                waterLevels(n);
                for (int i = 0; i < n.waterN; i++) if (y <= n.waterY[i] && y >= n.waterY[i] - SEAM - 1) return true;
            }
        }
        return false;
    }

    /**
     * The rim of the shapes' still water: a block beside a block of it or under one, that is not water itself. It is
     * rock to every shape ({@link #holds}); the pack's caves may not open it ({@code UpperSeal}), nor the canyons.
     */
    public boolean rim(int x, int y, int z) {
        Col c = column(x, z);
        if (!c.rimDone) rimRange(c);
        if (y < c.rimLo || y > c.rimHi || water(c, y)) return false;
        // over the land's own ground it is the swamp's water that a pool lies in, or the air over it
        if (c.sump != null && SwampPools.overLand(c.sump, y)) return false;
        if (water(c, y + 1)) return true;
        return water(column(x + 1, z), y) || water(column(x - 1, z), y) || water(column(x, z + 1), y) || water(column(x, z - 1), y);
    }

    /**
     * The highest block of a column that the shapes have a say in (0.45.7): over it {@link #carve} finds no open space,
     * {@link #seals}, {@link #rim} and {@link #pitSeal} no rock to keep, and {@link #fluid} nothing to fill.
     */
    public int top(int x, int z) {
        Col c = column(x, z);
        if (!c.rimDone) rimRange(c);
        double top = Math.max(c.hi, c.rimHi);
        if (sinkholes) {
            Col p = pitColumn(x, z);
            if (p.sNear) top = Math.max(top, p.low - 4);
        }
        return (int) Math.floor(top);
    }

    /** The heights a column's rim may lie at: under its own water, and beside its neighbours'. */
    private void rimRange(Col c) {
        c.rimDone = true;
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        waterLevels(c);
        for (int i = 0; i < c.waterN; i++) {
            lo = Math.min(lo, c.waterY[i] - 1);
            hi = Math.max(hi, c.waterY[i] - 1);
        }
        if (c.sump != null) {
            lo = Math.min(lo, SwampPools.lowest(c.sump) - 1);
            hi = Math.max(hi, SwampPools.highest(c.sump));
        }
        int x = c.x, z = c.z;
        for (int k = 0; k < 4; k++) {
            Col n = column(x + (k == 0 ? 1 : k == 1 ? -1 : 0), z + (k == 2 ? 1 : k == 3 ? -1 : 0));
            waterLevels(n);
            for (int i = 0; i < n.waterN; i++) {
                lo = Math.min(lo, n.waterY[i]);
                hi = Math.max(hi, n.waterY[i]);
            }
            if (n.sump != null) {
                lo = Math.min(lo, SwampPools.lowest(n.sump));
                hi = Math.max(hi, SwampPools.highest(n.sump));
            }
        }
        c.rimLo = lo;
        c.rimHi = hi;
    }

    /**
     * The formation a block of open space holds (it stays rock): {@link #ROOT} or {@link #ICICLE} hanging from a warren's
     * ceiling, {@link #STALACTITE} or {@link #STALAGMITE} in a hall ({@link #DRIP} at their tips, {@link #ICICLE} under cold
     * ground), or 0. Only where the shape the block belongs to is the only one open there, so nothing hangs in a rift
     * that crosses a hall.
     */
    private int formationOf(Col c, int owner, int x, int y, int z) {
        double yy = y + 0.5;
        if (owner == WARRENS && c.fKind != 0 && yy >= c.fBottom && yy <= c.fTop) {
            if (c.rOn && riftDist(c, x, y, z) < 0) return 0;
            if (c.hOn && hallDist(c, x, y, z) < 0) return 0;
            if (c.sOn && sinkDist(c, x, y, z) < 0) return 0;
            // a bulb opening over the tunnel's ceiling would leave it hanging from nothing (a bulb's own roots may run there)
            if (c.bulb[0] == null && c.bulb[1] == null || !bulbOpen(c, x, (int) Math.floor(c.fTop), z, 1)) return c.fKind;
        }
        // the trees' roots through a forest's warrens: strands over the walls, and the twisted pillars
        if (owner == WARRENS && c.forest && warrens && (rootAt(c, 0, x, y, z) || rootAt(c, 1, x, y, z)))
            return othersOpen(c, x, y, z) ? 0 : ROOT;
        if (owner == HALLS) {
            if (!Double.isNaN(c.stalBottom) && yy >= c.stalBottom && yy <= c.hCeil + 2.5) {
                if (c.rOn && riftDist(c, x, y, z) < 0) return 0;
                if (c.cold) return ICICLE;
                // white at the point (0.33.6: its lower part), cream above
                double white = Math.max(1, CONE_WHITE * (c.hCeil - 1.5 - c.stalBottom));
                return y == c.stalTip || yy < c.stalBottom + white ? DRIP : STALACTITE;
            }
            if (c.miteTop != NO_Y && y >= c.hFloor && y <= c.miteTop) {
                if (c.rOn && riftDist(c, x, y, z) < 0) return 0;
                return y == c.miteTop || c.miteTop + 1 - y <= CONE_WHITE * (c.miteTop + 1 - c.hFloor) ? DRIP : STALAGMITE;
            }
        }
        return 0;
    }

    /**
     * A formation block (see {@link #formationOf}) at a block, whatever opens round it: the surface pass dresses these,
     * and the pack's caves may not open them ({@link #seals}).
     */
    public int formation(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return 0;
        boolean roots = rooted(c);
        if (!roots && !formed(c)) return 0;
        // none in the rock a river keeps: a formation is sealed rock, and would stand in the river where it reached in
        if (riverDist(c, y) < RIVER_DRY) return 0;
        double d = SOLID;
        int owner = -1;
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i] && c.bulb[i] == null) continue;
            double w = vaultDist(c, i, x, y, z);
            if (w < d) { d = w; owner = WARRENS; }
        }
        if (c.hOn) {
            double h = hallDist(c, x, y, z);
            if (h < d) { d = h; owner = HALLS; }
        }
        // a root or stalactite runs on up into the rock over its ceiling, so it never hangs loose of it
        double yy = y + 0.5;
        if (d >= 0) {
            if (c.fKind != 0 && yy >= c.fBottom && yy <= c.fTop) owner = WARRENS;
            else if (c.hOn && !Double.isNaN(c.stalBottom) && yy >= c.stalBottom && yy <= c.hCeil + 2.5) owner = HALLS;
            // so do the roots, a little way (rootAt), and a bulb's roots up into its dome's rock and down into its pool's bed
            else if (roots && (d <= 1.5 || c.bulb[0] != null && bulbRootDist(c.bulb[0], x, y, z) < 0
                    || c.bulb[1] != null && bulbRootDist(c.bulb[1], x, y, z) < 0)) owner = WARRENS;
            else return 0;
        }
        return formationOf(c, owner, x, y, z);
    }

    /** Whether a column has a formation at any height: {@link #formation} finds none in one that has not. */
    public boolean formed(int x, int z) {
        Col c = column(x, z);
        return rooted(c) || formed(c);
    }

    private boolean rooted(Col c) { return c.forest && warrens && (c.wOn[0] || c.wOn[1] || c.bulb[0] != null || c.bulb[1] != null); }

    private static boolean formed(Col c) { return c.fKind != 0 || !Double.isNaN(c.stalBottom) || c.miteTop != NO_Y; }

    /**
     * Where the pack's own caves must stay shut: the formations, which they would otherwise cut loose; the ground the ways in
     * add to the land ({@link #added}); and the rock that holds the water of a swamp's pool ({@link SwampPools#seals}).
     */
    public boolean seals(int x, int y, int z) { return formation(x, y, z) != 0 || added(x, y, z) || poolKept(x, y, z); }

    /** True for the rock that holds the water of a swamp's pool (0.45.9). */
    private boolean poolKept(int x, int y, int z) {
        Col c = column(x, z);
        return c.sump != null && y >= c.lo && y <= c.hi && pools.seals(c.sump, x, y, z);
    }

    /** True for ground the ways in add over the land's own (0.45.9): the cliff caves' arches, the banks of the swamps' pools. */
    public boolean added(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return false;
        return c.cliff != null && cliffs.rock(c.cliff, x, y, z) || c.sump != null && SwampPools.banked(c.sump, y);
    }

    /**
     * What fills an open block: {@link #WATER} (still) in the pools, the rifts' streams and the sinkholes' lakes,
     * {@link #SPRING} in a spring (it flows), {@link #AIR} elsewhere in the shapes (so the pack's water tables do not
     * flood them), or -1 to leave it to the pack. Where the pack's water would then stand beside the shapes' open space
     * it turns to rock ({@link #besideOpen}).
     */
    public int fluid(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return -1;
        if (water(c, y)) return WATER;
        boolean dry = riverDist(c, y) < RIVER_DRY;
        if (!dry && c.rOn && y == spring(c) && !(c.sNear && pitKeepOff(c, y, -0.5) >= 0)) return SPRING;
        if (!dry && c.sOn && y == sinkSpring(c)) return SPRING;
        if (!dry && c.hOn && y == fallAt(c, y)) return SPRING;
        return carve(c, x, y, z) < 0 ? AIR : -1;
    }

    /**
     * What a block is in the shapes alone, for the dev scans: {@link #AIR}, {@link #WATER} or {@link #SPRING} where a
     * shape is open there, -1 where none is.
     */
    public int openKind(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return -1;
        if (water(c, y)) return WATER;
        boolean dry = riverDist(c, y) < RIVER_DRY;
        if (!dry && c.rOn && y == spring(c) && !(c.sNear && pitKeepOff(c, y, -0.5) >= 0)) return SPRING;
        if (!dry && c.sOn && y == sinkSpring(c)) return SPRING;
        if (!dry && c.hOn && y == fallAt(c, y)) return SPRING;
        return carve0(c, x, y, z) < 0 ? AIR : -1;
    }

    /**
     * True where a block beside this one or the one under it is open in a shape (or in a seam that fell away): the pack's
     * water here would pour into the shapes (or hang over them), so it stays rock instead. So does the pack's water up to
     * {@link #SEAM} + 1 blocks over a shape's ceiling or over a seam under the pack's cave: the lake there keeps a floor
     * thicker than a seam.
     */
    public boolean besideOpen(int x, int y, int z) {
        if (drains(x, y - 1, z) || drains(x + 1, y, z) || drains(x - 1, y, z) || drains(x, y, z + 1) || drains(x, y, z - 1)) return true;
        if (pack == null) return false;
        Col c = column(x, z);
        if (y - 1 < c.lo || y - 1 > c.hi) return false;
        for (int h = y - 1; h >= y - 1 - SEAM; h--) {
            int k = cls(c, h);
            if (k == OURS) return c.sump == null || !SwampPools.wet(c.sump, h);
            if (k != PACK_OPEN) return false;
            if (seam(c, h - 1) == UNDER_PACK) return true;
        }
        return false;
    }

    /** True for a block of the shapes' open space that water beside it would run into: not one of a swamp's pool, which is water itself. */
    private boolean drains(int x, int y, int z) { return carve(x, y, z) < 0 && !pooled(x, y, z); }

    /** For the dev scans: the pack's own density at a block, 1 where the shapes do not merge with its caves. */
    public double packDensity(int x, int y, int z) { return pack == null ? 1 : pack.density(x, y, z); }

    /** What a block is to the merge, for the dev scans: ours, pack, rock or stop (see {@link #cls}); "-" without a merge. */
    public String mergeClass(int x, int y, int z) {
        if (pack == null) return "-";
        int k = cls(column(x, z), y);
        return k == OURS ? "ours" : k == PACK_OPEN ? "pack" : k == STOP ? "stop" : "rock";
    }

    /**
     * {@link #NO_SEAM}, or what the rock at a block falls away as: {@link #OVER_PACK}, a shape's floor over the pack's
     * cave, or {@link #UNDER_PACK}, the pack's floor over a shape's ceiling (see {@link #seam}).
     */
    public int seamKind(int x, int y, int z) {
        if (pack == null) return NO_SEAM;
        Col c = column(x, z);
        if (y < c.lo || y > c.hi || carve0At(c, y) < 0) return NO_SEAM;
        return seam(c, y);
    }

    // ------------------------------------------------------------------------------------------------ the merge

    /** Sets up a column's per-height answers for the merge. */
    private static void seamReady(Col c) {
        if (c.sReady) return;
        c.sReady = true;
        if (c.sLen <= 0) return;
        if (c.sKind == null || c.sKind.length < c.sLen) {
            int n = Math.max(c.sLen, 96);
            c.sKind = new byte[n];
            c.sPack = new float[n];
            c.sCarve = new float[n];
        }
        java.util.Arrays.fill(c.sKind, 0, c.sLen, (byte) 0);
        java.util.Arrays.fill(c.sPack, 0, c.sLen, Float.NaN);
        java.util.Arrays.fill(c.sCarve, 0, c.sLen, Float.NaN);
    }

    /** {@link #carve0} at a height of a column, kept; {@link #SOLID} outside its range. */
    private double carve0At(Col c, int y) {
        if (y < c.lo || y > c.hi) return SOLID;
        int i = y - c.sBase;
        if (i < 0 || i >= c.sLen) return carve0(c, c.x, y, c.z);
        seamReady(c);
        float v = c.sCarve[i];
        if (v != v) {
            v = (float) carve0(c, c.x, y, c.z);
            c.sCarve[i] = v;
        }
        return v;
    }

    /** The pack's density at a height of a column, kept. */
    private double packAt(Col c, int y) {
        int i = y - c.sBase;
        if (i < 0 || i >= c.sLen) return pack.density(c.x, y, c.z);
        seamReady(c);
        float v = c.sPack[i];
        if (v != v) {
            v = (float) pack.density(c.x, y, c.z);
            c.sPack[i] = v;
        }
        return v;
    }

    /**
     * What a block is to the merge: {@link #OURS} open in a shape (or its water), {@link #PACK_OPEN} open in the pack's
     * caves (not the open air over the ground, nor under the old floor), {@link #ROCK}, or {@link #STOP} for rock the merge
     * may not open (what holds the shapes' water, their formations) and for the pack's open air near the ground.
     */
    private int cls(Col c, int y) {
        if (carve0At(c, y) < 0) return OURS;
        if (y < packFloor) return ROCK;
        if (formation(c.x, y, c.z) != 0 || rim(c.x, y, c.z)) return STOP;
        // round a sinkhole the pack's caves are sealed (0.31.3), so its rock is rock the merge may not open
        if (c.sNear && pitSealAt(c, y)) return STOP;
        // so it is round a swamp's pool (0.45.9)
        if (c.sump != null && pools.seals(c.sump, c.x, y, c.z)) return STOP;
        // under a river's water line the river and the rock round it stay as they are (RIVER_KEEP); over it the river's air
        // is the pack's cave like any other, so a thin floor or roof between it and a shape falls away
        boolean wet = keepRivers && wetKeep(c, y);
        if (packAt(c, y) >= 0) return wet ? STOP : ROCK;
        return y <= c.low - 6 && !wet ? PACK_OPEN : STOP;
    }

    /**
     * Whether the rock at a height of a column falls away, and how: the run of rock it lies in, straight up and down, is
     * at most {@link #SEAM} blocks thick, with a shape's open space at one end and the pack's cave at the other
     * ({@link #OVER_PACK} with the shape over it, {@link #UNDER_PACK} with the pack's cave over it). Worked out once for the
     * whole run.
     */
    private int seam(Col c, int y) {
        int i = y - c.sBase;
        if (i < 0 || i >= c.sLen) return NO_SEAM;
        seamReady(c);
        int k = c.sKind[i];
        if (k != 0) return k - 1;
        int r = NO_SEAM, top = y, bot = y;
        if (cls(c, y) == ROCK) {
            // up and then down while the rock goes on, until it is too thick (top - bot + 1 > SEAM)
            int up = cls(c, top + 1);
            while (up == ROCK && top - bot < SEAM) up = cls(c, ++top + 1);
            int down = STOP;
            if (top - bot < SEAM) {
                down = cls(c, bot - 1);
                while (down == ROCK && top - bot < SEAM) down = cls(c, --bot - 1);
            }
            boolean thin = top - bot < SEAM && up != ROCK && down != ROCK;
            if (thin && up == OURS && down == PACK_OPEN) r = OVER_PACK;
            else if (thin && up == PACK_OPEN && down == OURS) r = UNDER_PACK;
        }
        for (int h = Math.max(bot, c.sBase); h <= top && h - c.sBase < c.sLen; h++) c.sKind[h - c.sBase] = (byte) (r + 1);
        return r;
    }

    /**
     * True where the pack's caves leave the rock round still water whole: rock to the pack in every column within 2
     * blocks across, from the water's height down to {@link #SEAM} + 1 under it. So no seam ever opens beside the water
     * or under it, and the water never sits on a crust over the pack's caves.
     */
    private boolean packHolds(int x, int wy, int z) {
        if (pack == null) return true;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                Col n = column(x + dx, z + dz);
                for (int y = Math.max(wy - SEAM - 1, packFloor); y <= wy; y++)
                    if (packAt(n, y) < 0 && !(n.sNear && pitSealAt(n, y)) && !(n.sump != null && pools.seals(n.sump, n.x, y, n.z))) return false;
            }
        }
        return true;
    }

    /**
     * True where a formation keeps thick rock over it ({@code dir} 1, from {@code from} up) or under it (-1, from
     * {@code from} down): rock to the pack for {@link #SEAM} + 2 blocks in its own column and the four beside it, so no
     * seam cuts it loose. Near the ground (within 2 of {@code ground}) the open air does not count.
     */
    private boolean anchored(int x, int z, int from, int dir, double ground) {
        if (pack == null) return true;
        for (int k = 0; k < 5; k++) {
            int nx = x + (k == 1 ? 1 : k == 2 ? -1 : 0), nz = z + (k == 3 ? 1 : k == 4 ? -1 : 0);
            for (int j = 0; j < SEAM + 2; j++) {
                int y = from + dir * j;
                if (y < packFloor || y > ground - 2) continue;
                if (pack.density(nx, y, nz) < 0 && !pitSeal(nx, y, nz)) return false;
            }
        }
        return true;
    }

    /**
     * How deep in the rock a block lies, for dressing the shapes' shells: {@link #carve}, which measures up and down its
     * column, or one more than its nearest side neighbour's, so a wall face under a ledge counts as the surface it is.
     */
    public double shell(int x, int y, int z) {
        double d = carve(x, y, z);
        if (d <= 3) return d;
        double side = Math.min(Math.min(carve(x + 1, y, z), carve(x - 1, y, z)), Math.min(carve(x, y, z + 1), carve(x, y, z - 1)));
        return Math.min(d, side + 1);
    }

    /**
     * The rift's or hall's biome round a block ({@link #PIECE_RIFT}, {@link #PIECE_HALL}, {@link #PIECE_COLD_HALL} under
     * cold ground), within 6 blocks of its open space and never within 6 of the ground; or 0. A hall's also reaches one
     * biome cell to the side ({@link #HALL_BESIDE}).
     */
    public int piece(int x, int y, int z) {
        Col c = column(x, z);
        if (y > c.gF - 6) return 0;
        int p = 0;
        if (y >= c.lo - 6 && y <= c.hi + 6) {
            if (c.rOn && riftDist(c, x, y, z) < 6) p = PIECE_RIFT;
            else if (c.hOn && hallDist(c, x, y, z) < 6) p = c.cold ? PIECE_COLD_HALL : PIECE_HALL;
        }
        for (int k = 0; p == 0 && k < HALL_BESIDE.length; k += 2) {
            Col n = column(x + HALL_BESIDE[k], z + HALL_BESIDE[k + 1]);
            if (n.hOn && y <= n.gF - 6 && hallDist(n, n.x, y, n.z) < 6) p = n.cold ? PIECE_COLD_HALL : PIECE_HALL;
        }
        return p != 0 && riverDist(c, y) >= RIVER_BIOME ? p : 0;
    }

    /**
     * The columns one biome cell round a block (x, z pairs: the four sides, then the corners) where a hall also gives it
     * the hall's biome (0.33.6). A biome cell takes its biome at its middle, so until then about half the cells along a
     * hall's edge, whose middle lay in the rock, held a piece of the hall's floor and wall in the pack's own cave biome
     * (mostly lush caves): about a sixth of the rock seen from a hall, plain stone, the surface's granite and the lush
     * caves' clay and glow berry vines in among the cream limestone. Now the hall's biome, and its rock, runs a cell past
     * its edge, as the warrens' does ({@link #areaAt}).
     */
    private static final int[] HALL_BESIDE = {4, 0, -4, 0, 0, 4, 0, -4, 4, 4, 4, -4, -4, 4, -4, -4};

    /**
     * The biome the warrens and sinkholes give a block, by what covers the ground: the Root Vaults under forests (frozen
     * under cold ones), the sinkholes' limestone under plains, the oasis hollows' sandstone under deserts and badlands;
     * within 5 blocks of their open space or one biome cell (4 blocks) to the side of such a place, and never within 6
     * of the ground. Null elsewhere, and under other ground.
     */
    public Entrances.Area areaAt(int x, int y, int z) {
        Col c = column(x, z);
        if (keepRivers && riverDist(c, y) < RIVER_BIOME) return null;
        if (warrens && landsOwn(c, x, y, z)) return null;
        Entrances.Area a = inArea(x, y, z, true);
        if (a != null) return a;
        // a pit's look reaches to the side only into the rock it keeps whole (0.37.9, see inArea)
        boolean pits = !c.sNear || pitKeep(c, y) < PIT_PACK_KEEP;
        a = inArea(x - 4, y, z, pits);
        if (a == null) a = inArea(x + 4, y, z, pits);
        if (a == null) a = inArea(x, y, z - 4, pits);
        if (a == null) a = inArea(x, y, z + 4, pits);
        if (a == null) return null;
        return y <= c.gF - 6 && !c.wet ? a : null;
    }

    /**
     * The area a block lies in by the shapes round it, without the cell to the side; the pits' only with {@code pits}.
     * A pit's look reaches 5 blocks into its walls, but since 0.37.9 only 2.5 into rock other caves may open in (outside
     * what it keeps whole, {@link #pitKeep}): until then the pack's caves beside a pit took its biome, and their floors
     * its grass, moss and cobbles, by the smooth wall of rock it keeps (Taran, 3 Dec: "the walls and floor make them look
     * like structures from inside other caves").
     */
    private Entrances.Area inArea(int x, int y, int z, boolean pits) {
        Col c = column(x, z);
        if (y < c.lo - 6 || y > c.hi + 6 || y > c.gF - 6) return null;
        if (pits && c.sOn) {
            double sd = sinkDist(c, x, y, z);
            if (sd < 2.5 || sd < 5 && pitKeep(c, y) < PIT_PACK_KEEP) return c.desert ? Entrances.Area.OASIS_HOLLOW : Entrances.Area.SINKHOLE;
        }
        boolean near = false;
        for (int i = 0; i < 2 && !near; i++) near = (c.wOn[i] || c.bulb[i] != null) && vaultDist(c, i, x, y, z) < 5;
        if (!near) return null;
        if (c.forest) return c.cold ? Entrances.Area.FROZEN_ROOTVAULTS : Entrances.Area.ROOTVAULTS;
        if (c.plains) return Entrances.Area.SINKHOLE;
        if (c.desert) return Entrances.Area.OASIS_HOLLOW;
        return null;
    }

    /**
     * The entrances' look a block takes, for their plants and rock (see {@link Entrances#HALL} and the others): sinkholes
     * and karst under plains, hollows under deserts; under forests root halls, teal grottos where a slow field is low,
     * and the open look ({@link Entrances#RAVINE}) round the mouths. -1 under other ground.
     */
    public int look(int x, int y, int z) {
        Col c = column(x, z);
        if (c.desert) return Entrances.HOLLOW;
        if (c.plains) return Entrances.SINKHOLE;
        if (!c.forest) return -1;
        if (c.mouth > 0.3 && y > c.gF - 16) return Entrances.RAVINE;
        return K2 * lookN.noise2(x / 90.0, z / 90.0) < -0.35 ? Entrances.TEAL : Entrances.HALL;
    }

    /** The ground over a column is cold (snow falls on it). */
    public boolean cold(int x, int z) { return column(x, z).cold; }

    /** Tropical trees grow over a column (veridium). */
    public boolean tropical(int x, int z) { return column(x, z).tropical; }

    /** The column's desert is the badlands (red sandstone). */
    public boolean red(int x, int z) { return column(x, z).red; }

    /** What covers the ground over a column. */
    public Overhead.Cover cover(int x, int z) { return column(x, z).s.cover(); }

    /** The kind of trees over a column (the wood of its roots). */
    public RootKind trees(int x, int z) { return column(x, z).s.trees(); }

    /**
     * How far a block of a cold forest's warrens lies beyond the snowy zone round the ground: 0 or less within about 12
     * blocks of it (snow and ice), thawing deeper in (frost moss, then plants). Infinite under warm or open ground.
     */
    public double chill(int x, int y, int z) {
        Col c = column(x, z);
        return c.forest && c.cold ? chillAt(c, y + 0.5) : Double.POSITIVE_INFINITY;
    }

    /** A sinkhole's pit wall within 2 blocks of the pit, up to two blocks under the ground: dressed as the sinkhole. */
    public boolean openWall(int x, int y, int z) {
        Col c = column(x, z);
        if (!c.sOn || y > c.gF - 2 || y < c.sLake - 3) return false;
        // (0.45.8) a slumped rim's slope is the land's own ground, since 0.49.0 right to where it breaks off over the shaft: the
        // last two blocks of it took the cave's floor before, a ring of gravel and moss round the hole
        double slope = slumpFloor(c);
        if (slope < c.gF + 1 && (y + 0.5 > slope - SLUMP_SOIL || shaftDist(c, x, y, z) >= 2)) return false;
        return sinkDist(c, x, y, z) < 2;
    }

    /** The surface of the lake or pool nearest under a hall's floor at a column (its lowest terrace), for its rock. */
    public double hallLake(int x, int z) {
        Col c = column(x, z);
        return c.hOn ? c.hFloor : packFloor + 14;
    }

    /**
     * Whether a hall's floor at a column is a lip (0.33.6), white in the Ivory Root Cavern: a dry terrace's edge over a
     * lower terrace beside it, or the rim of a pool beside it.
     */
    public boolean hallLip(int x, int z) {
        Col c = column(x, z);
        if (!c.hOn || c.cold) return false;
        int f = c.hFloor;
        if (water(c, f - 1)) return false;
        for (int k = 0; k < 4; k++) {
            Col n = column(x + (k == 0 ? 1 : k == 1 ? -1 : 0), z + (k == 2 ? 1 : k == 3 ? -1 : 0));
            if (n.hOn && (n.hFloor < f || n.hFloor == f && water(n, f - 1))) return true;
        }
        return false;
    }

    /** True where a warren tunnel lies right under the ground of a forest column, so the trees' roots reach it. */
    public boolean underRoots(int x, int z) {
        Col c = column(x, z);
        if (!c.forest) return false;
        for (int i = 0; i < 2; i++) {
            if (!c.wOn[i] || c.wLine[i] > 0.8 * c.wHw[i]) continue;
            if (c.gF - (c.wYc[i] + c.wHh[i]) < 22) return true;
        }
        return false;
    }

    /**
     * The heights a feature should try over a column to land in the warrens or a sinkhole: {lowest, highest}, or null
     * where none lies under it. Kept 4 blocks under the ground (2 in a sinkhole, which opens higher).
     */
    public int[] band(int x, int z) {
        Col c = column(x, z);
        double lo = 1e9, hi = -1e9;
        boolean open = false;
        for (int i = 0; i < 2; i++) {
            Bulb b = c.bulb[i];
            if (b != null && Math.hypot(x + 0.5 - b.x, z + 0.5 - b.z) < b.reach()) {
                lo = Math.min(lo, b.fl - 1);
                hi = Math.max(hi, b.yc + b.v + BULB_LUMP * K3 + 1);
            }
            if (!c.wOn[i] || c.wLine[i] > c.wHw[i]) continue;
            lo = Math.min(lo, c.wYc[i] - 0.6 * c.wHh[i] - 1);
            hi = Math.max(hi, c.wYc[i] + c.wHh[i] + 1);
        }
        if (c.sOn && c.sRho < c.sRfar + c.sUnder + 1) {
            lo = Math.min(lo, c.sLake - 1);
            hi = Math.max(hi, c.gF);
            open = true;
        }
        if (lo > hi) return null;
        hi = Math.min(hi, c.gF - (open ? 2 : 4));
        if (lo > hi) return null;
        return new int[]{(int) Math.floor(lo), (int) Math.ceil(hi)};
    }

    /** The heights over a column where a rift or hall is open: {lowest, highest}, or null where neither is. */
    public int[] pieceBand(int x, int z) {
        Col c = column(x, z);
        double lo = 1e9, hi = -1e9;
        if (c.rWeb && c.rLine < 12 * c.rScale) {
            lo = c.rFloor;
            hi = Math.min(c.rTop, c.gF - 4);
        }
        if (c.dOn && c.dLine < 12 * c.dScale) {
            lo = Math.min(lo, c.dFloor);
            hi = Math.max(hi, Math.min(c.dTop, c.gF - 4));
        }
        if (c.hOn) {
            lo = Math.min(lo, c.hFloor - 1);
            hi = Math.max(hi, c.hCeil + 2);
        }
        if (lo > hi) return null;
        return new int[]{(int) Math.floor(lo), (int) Math.ceil(hi)};
    }

    /** Which shape's open space a block lies in (the first, in the order of {@link #NAMES}), or -1. */
    public int kindAt(int x, int y, int z) {
        Col c = column(x, z);
        if (y < c.lo || y > c.hi) return -1;
        // what a sinkhole near keeps the others off (0.31.3)
        boolean kept = c.sNear && pitKeep(c, y) < PIT_KEEP + PIT_SOFT;
        for (int i = 0; i < 2; i++)
            if ((c.wOn[i] || c.bulb[i] != null) && (kept ? pitKeepOff(c, y, vaultDist(c, i, x, y, z)) : vaultDist(c, i, x, y, z)) < 0) return WARRENS;
        if (c.rOn && (kept ? pitKeepOff(c, y, riftDist(c, x, y, z)) : riftDist(c, x, y, z)) < 0) return RIFTS;
        if (c.hOn && (kept ? pitKeepOff(c, y, hallDist(c, x, y, z)) : hallDist(c, x, y, z)) < 0) return HALLS;
        if (c.sOn && sinkDist(c, x, y, z) < 0) return SINKHOLES;
        if (c.cliff != null && cliffs.dist(c.cliff, x, y, z) < 0) return CLIFFS;
        if (c.sump != null && pools.dist(c.sump, x, y, z) < 0) return POOLS;
        return -1;
    }

    /**
     * Why a sinkhole's lake holds its water at a column or not, for the dev commands (0.18.6): for its two lake blocks,
     * whether the pit is open there, the first neighbour that lets the water out (open to some shape and not the same
     * lake) and the first block of the pack's caves near it ({@link #packHolds}).
     */
    public java.util.List<String> lakeDebug(int x, int z) {
        java.util.List<String> out = new java.util.ArrayList<>();
        Col c = column(x, z);
        if (!c.sOn) {
            out.add("no sinkhole at " + x + " " + z);
            return out;
        }
        int lake = c.sLake;
        for (int y = lake; y >= lake - 1; y--) {
            StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "lake %d at y %d: ", lake, y));
            if (!lakeBlock(c, x, y, z, lake)) {
                out.add(b.append("not open in the pit").toString());
                continue;
            }
            b.append(water(c, y) ? "water; " : "no water; ");
            String why = null;
            for (int k = 0; k < 5 && why == null; k++) {
                int nx = x + (k == 0 ? 1 : k == 1 ? -1 : 0), nz = z + (k == 2 ? 1 : k == 3 ? -1 : 0), ny = k == 4 ? y - 1 : y;
                Col n = column(nx, nz);
                boolean same = lakeBlock(n, nx, ny, nz, lake), shut = othersShut(n, nx, ny, nz);
                if (same && shut) continue;
                double r = raw(nx, ny, nz);
                if (r <= 0) why = String.format(java.util.Locale.ROOT, "open at %d %d %d (raw %.2f; %s; same lake %b, others shut %b)", nx, ny, nz, r,
                        n.sOn ? "pit of lake " + n.sLake + " middle " + n.sCx + " " + n.sCz : "no pit", same, shut);
            }
            b.append(why == null ? "held all round" : why);
            if (pack != null) {
                String pw = null;
                for (int dx = -2; dx <= 2 && pw == null; dx++) for (int dz = -2; dz <= 2 && pw == null; dz++) {
                    Col n = column(x + dx, z + dz);
                    for (int h = Math.max(y - SEAM - 1, packFloor); h <= y && pw == null; h++) {
                        double v = packAt(n, h);
                        if (v < 0 && !(n.sNear && pitSealAt(n, h))) pw = String.format(java.util.Locale.ROOT, "pack open at %d %d %d (%.3f)", x + dx, h, z + dz, v);
                    }
                }
                b.append("; ").append(pw == null ? "pack rock all round" : pw);
            }
            out.add(b.toString());
        }
        return out;
    }

    /**
     * How the merge reads a column from {@code y1} down to {@code y0}, one line a height, for the dev commands: what the
     * block is to the merge (ours, pack, rock, stop), the shapes' carve before and after the merge, the pack's density
     * and the seam the rock falls away as.
     */
    public java.util.List<String> seamDebug(int x, int z, int y0, int y1) {
        java.util.List<String> out = new java.util.ArrayList<>();
        Col c = column(x, z);
        out.add(String.format(java.util.Locale.ROOT, "column %d %d: lo %.1f hi %.1f low %.1f ground %.1f", x, z, c.lo, c.hi, c.low, c.gF));
        for (int y = y1; y >= y0; y--) {
            if (y < c.lo || y > c.hi) {
                out.add(y + " outside the shapes' range");
                continue;
            }
            String k = "-";
            if (pack != null) {
                int cl = cls(c, y);
                k = cl == OURS ? "ours" : cl == PACK_OPEN ? "pack" : cl == STOP ? "stop" : "rock";
            }
            int s = pack == null ? NO_SEAM : seamKind(x, y, z);
            out.add(String.format(java.util.Locale.ROOT, "%d %s carve0 %.2f carve %.2f pack %s%s", y, k, carve0At(c, y), carve(c, x, y, z),
                    pack == null ? "-" : String.format(java.util.Locale.ROOT, "%.3f", packAt(c, y)),
                    s == OVER_PACK ? " seam over the pack's" : s == UNDER_PACK ? " seam under the pack's" : ""));
        }
        return out;
    }

    /** What the shapes hold over a column, for the dev commands. */
    public String describe(int x, int z) {
        Col c = column(x, z);
        StringBuilder b = new StringBuilder(String.format(java.util.Locale.ROOT, "ground %.1f (coarse %.1f, low %.1f) %s%s lean %.2f", c.gF, c.gC,
                c.low, c.s.cover(), c.cold ? " cold" : "", c.lean));
        if (c.seaD < SEA_NONE) b.append(String.format(java.util.Locale.ROOT, "; sea %.1f off%s", c.seaD, c.s.sea() ? " (on it)" : ""));
        for (int i = 0; i < 2; i++)
            if (c.wOn[i]) b.append(String.format(java.util.Locale.ROOT, "; warren %d y %.1f half %.1fx%.1f line %.1f room %.2f", i, c.wYc[i], c.wHw[i],
                    c.wHh[i], c.wLine[i], c.wRoom[i]));
        if (c.mouth > 0) b.append(String.format(java.util.Locale.ROOT, "; mouth %.2f (roofed %.2f)", c.mouth, roofed(x, z)));
        if (c.link > 0) b.append(String.format(java.util.Locale.ROOT, "; link %.2f", c.link));
        if (c.rWeb) b.append(String.format(java.util.Locale.ROOT, "; rift floor %d top %.1f line %.1f scale %.2f", c.rFloor, c.rTop, c.rLine, c.rScale));
        if (c.dOn) b.append(String.format(java.util.Locale.ROOT, "; den link floor %d top %.1f line %.1f scale %.2f", c.dFloor, c.dTop, c.dLine, c.dScale));
        if (c.hOn) {
            b.append(String.format(java.util.Locale.ROOT, "; hall floor %d ceiling %.1f", c.hFloor, c.hCeil));
            // its stalactite (0.33.6): the cone's length here, where it ends, and whether thick rock holds it
            if (!c.cold) {
                double cone = cone(c);
                b.append(String.format(java.util.Locale.ROOT, ", cone %.1f%s%s", cone,
                        Double.isNaN(c.stalBottom) ? " (none)" : String.format(java.util.Locale.ROOT, " to y %.1f", c.stalBottom),
                        anchored(c.x, c.z, (int) Math.floor(c.hCeil) + 1, 1, c.gF) ? "" : " (thin rock over it)"));
            }
        }
        if (c.sOn) {
            b.append(String.format(java.util.Locale.ROOT,
                    "; sinkhole lake %d peak %d %d centre %.1f %.1f, %.1f out (wall %.1f at the rim, %.1f at depth, undercut %.1f) shelves %.2f fall %.2f slope %.2f ivy %.2f",
                    c.sLake, c.sCx, c.sCz, c.pit.cx, c.pit.cz, c.sRho, c.sRtop, c.sRdeep, c.sUnder, pitTrait(c, TRAIT_SHELVES),
                    pitTrait(c, TRAIT_FALL), pitTrait(c, TRAIT_SLOPE), pitTrait(c, TRAIT_IVY)));
            int sp = sinkSpring(c);
            if (sp != NO_Y) b.append("; its spring at y ").append(sp);
        } else if (c.sNear) {
            b.append(String.format(java.util.Locale.ROOT, "; near the sinkhole of peak %d %d (centre %.1f %.1f, %.1f out, its wall %.1f)", c.sCx, c.sCz,
                    c.pit.cx, c.pit.cz, c.sRho, c.sRfar));
        }
        for (CliffCaves.At a = c.cliff; a != null; a = a.next) b.append("; ").append(cliffs.describe(a));
        for (SwampPools.At a = c.sump; a != null; a = a.next) b.append("; ").append(pools.describe(a));
        if (c.strandK > 0) b.append(String.format(java.util.Locale.ROOT, "; root strands %.2f", c.strandK));
        pillarsReady(c);
        for (int i = 0; i < 2; i++)
            if (c.pil[i] != null) b.append(String.format(java.util.Locale.ROOT, "; root pillar (sheet %d) at %d %d, floor %.1f roof %.1f",
                    i, (int) Math.floor(c.pil[i].x), (int) Math.floor(c.pil[i].z), c.pil[i].floor, c.pil[i].ceil));
        for (int i = 0; i < 2; i++) {
            Bulb u = c.bulb[i];
            if (u != null) b.append(String.format(java.util.Locale.ROOT, "; bulb (sheet %d) at %d %d, floor %d, %.1f across, roof %.1f, pool %.1f%s%s, %d roots",
                    i, (int) Math.floor(u.x), (int) Math.floor(u.z), u.fl, 2 * u.r, u.yc + u.v, 2 * u.pool, u.deep ? " (deep)" : "",
                    bulbPoolHolds(u) ? "" : " (dry)", u.roots()));
        }
        return b.toString();
    }

    /**
     * Places to look at each shape, nearest first, for the dev commands: open blocks of a kind ({@code mouth},
     * {@code chambers} and {@code frozen} for the warrens' mouths, their root chambers and a cold forest's warrens as
     * well; {@code pillars} and {@code bulbs} by their cells, a bulb's spot over its pool's middle), searched on a
     * 4-block grid in rings
     * round (x, z) out to {@code radius}, each at least {@code apart} from the others. Each is {x, y, z} with y the
     * lowest open block of that kind in its column.
     */
    public java.util.List<int[]> find(String kind, int x0, int z0, int radius, int max, int apart) {
        java.util.List<int[]> out = new java.util.ArrayList<>();
        if (kind.equals("bulbs")) {
            int c0 = Math.floorDiv(x0, BULB_CELL), d0 = Math.floorDiv(z0, BULB_CELL);
            for (int ring = 0; ring * BULB_CELL <= radius && out.size() < max; ring++)
                for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    for (int k = 0; k < 2 && out.size() < max; k++) {
                        Bulb b = bulbOf(c0 + i, d0 + j, k);
                        if (b == null) continue;
                        int[] at = {(int) Math.floor(b.x), b.fl, (int) Math.floor(b.z)};
                        boolean far = true;
                        for (int[] o : out) far &= Math.hypot(o[0] - at[0], o[2] - at[2]) >= apart;
                        if (far) out.add(at);
                    }
                }
            return out;
        }
        if (kind.equals("cliffs")) {
            // the mountains' caves (0.45.9): their mouths
            for (CliffCaves.Cave k : cliffs.around(x0, z0, radius)) {
                if (out.size() < max) out.add(new int[]{(int) Math.floor(k.x), (int) Math.floor(k.floor) + 1, (int) Math.floor(k.z)});
            }
            return out;
        }
        if (kind.equals("pools")) {
            // the swamps' pools (0.45.9): over the middle of their water
            for (SwampPools.Pool k : pools.around(x0, z0, radius)) {
                if (out.size() < max) out.add(new int[]{(int) Math.floor(k.x), k.water + 1, (int) Math.floor(k.z)});
            }
            return out;
        }
        if (kind.equals("hallfalls")) {
            // the halls' waterfalls (0.33.6) by their squares: each one's spring, at its first column that pours
            int c0 = Math.floorDiv(x0, FALL_CELL), d0 = Math.floorDiv(z0, FALL_CELL);
            for (int ring = 0; ring * FALL_CELL <= radius && out.size() < max; ring++)
                for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring || out.size() >= max) continue;
                    int[] f = fallOf(c0 + i, d0 + j);
                    if (f == null) continue;
                    for (int w = 0; w < f[3]; w++) {
                        int x = f[2] == 0 ? f[0] + w : f[0], z = f[2] == 0 ? f[1] : f[1] + w;
                        int y = hallFall(column(x, z));
                        if (y == NO_Y) continue;
                        boolean far = true;
                        for (int[] o : out) far &= Math.hypot(o[0] - x, o[2] - z) >= apart;
                        if (far) out.add(new int[]{x, y, z});
                        break;
                    }
                }
            return out;
        }
        if (kind.equals("pillars")) {
            // by their cells, which is quicker than asking every fourth column
            int c0 = Math.floorDiv(x0, PILLAR_CELL), d0 = Math.floorDiv(z0, PILLAR_CELL);
            for (int ring = 0; ring * PILLAR_CELL <= radius && out.size() < max; ring++)
                for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                    if (Math.max(Math.abs(i), Math.abs(j)) != ring) continue;
                    for (int k = 0; k < 2 && out.size() < max; k++) {
                        Pillar p = pillarOf(c0 + i, d0 + j, k);
                        if (p == null) continue;
                        int[] at = {(int) Math.floor(p.x), (int) Math.floor(p.floor + 0.5), (int) Math.floor(p.z)};
                        boolean far = true;
                        for (int[] o : out) far &= Math.hypot(o[0] - at[0], o[2] - at[2]) >= apart;
                        if (far) out.add(at);
                    }
                }
            return out;
        }
        for (int ring = 0; ring * 4 <= radius && out.size() < max; ring++) {
            for (int i = -ring; i <= ring; i++) for (int j = -ring; j <= ring; j++) {
                if (Math.max(Math.abs(i), Math.abs(j)) != ring || out.size() >= max) continue;
                int x = x0 + i * 4, z = z0 + j * 4;
                int[] at = spotIn(kind, x, z);
                if (at == null) continue;
                boolean far = true;
                for (int[] o : out) far &= Math.hypot(o[0] - at[0], o[2] - at[2]) >= apart;
                if (far) out.add(at);
            }
        }
        return out;
    }

    private int[] spotIn(String kind, int x, int z) {
        // the pits first by their field alone, which is cheap: a column's own answers take its roof caps
        boolean pit = switch (kind) {
            case "sinkholes", "hollows", "falls", "slopes", "shelves" -> true;
            default -> false;
        };
        if (pit && pitsNearCell(x >> 2, z >> 2).length == 0) return null;
        Col c = column(x, z);
        int lo, hi, want;
        switch (kind) {
            case "warrens", "chambers", "mouth", "frozen" -> {
                if (kind.equals("mouth") && c.mouth < 0.9 || kind.equals("frozen") && !(c.forest && c.cold)) return null;
                if ((kind.equals("warrens") || kind.equals("chambers")) && !c.forest) return null;
                int i = c.wOn[0] && c.wLine[0] < 0.5 * c.wHw[0] ? 0 : c.wOn[1] && c.wLine[1] < 0.5 * c.wHw[1] ? 1 : -1;
                if (i < 0 || kind.equals("mouth") && i != 0 || kind.equals("chambers") && c.wRoom[i] < 0.6) return null;
                lo = floorLevel(c, i);
                hi = (int) Math.ceil(c.wYc[i] + c.wHh[i]);
                want = WARRENS;
            }
            case "roots" -> {
                // thick root strands over the top sheet, near enough to the ground for the strands to run full
                if (c.strandK < 0.8 || !c.wOn[0] || c.wLine[0] > 0.5 * c.wHw[0] || c.gF - c.wYc[0] > STRAND_FULL) return null;
                lo = floorLevel(c, 0);
                hi = (int) Math.ceil(c.wYc[0] + c.wHh[0]);
                want = WARRENS;
            }
            case "pillars" -> {
                // the middle of a root pillar: the spot is its foot, inside it
                pillarsReady(c);
                for (Pillar p : c.pil)
                    if (p != null && Math.abs(p.x - 0.5 - x) <= 2 && Math.abs(p.z - 0.5 - z) <= 2)
                        return new int[]{(int) Math.floor(p.x), (int) Math.floor(p.floor + 0.5), (int) Math.floor(p.z)};
                return null;
            }
            case "rifts" -> {
                if (!c.rWeb || c.rLine > 2) return null;
                lo = c.rFloor + 2;
                hi = (int) Math.ceil(c.rTop);
                want = RIFTS;
            }
            case "halls" -> {
                if (!c.hOn || c.hH < 12) return null;
                lo = c.hFloor;
                hi = (int) Math.ceil(c.hCeil);
                want = HALLS;
            }
            case "sinkholes", "hollows", "falls", "slopes", "shelves" -> {
                if (!c.sOn || c.sRho > 0.5 * c.sRtop) return null;
                if ((kind.equals("sinkholes") || kind.equals("hollows")) && kind.equals("hollows") != c.desert) return null;
                // pits with a waterfall, a slope of fallen rock, or many shelves (0.18.6), of either kind
                if (kind.equals("falls") && (pitTrait(c, TRAIT_FALL) > FALL_SHARE || sinkSpring(c) == NO_Y)
                        || kind.equals("slopes") && pitTrait(c, TRAIT_SLOPE) > 0.45 || kind.equals("shelves") && pitTrait(c, TRAIT_SHELVES) < 0.6) return null;
                lo = c.sLake + 1;
                hi = (int) Math.ceil(c.gF);
                want = SINKHOLES;
            }
            default -> {
                return null;
            }
        }
        for (int y = lo; y <= hi; y++) if (kindAt(x, y, z) == want) return new int[]{x, y, z};
        return null;
    }

    // ================================================================================================ helpers

    public static double smooth(double t) {
        t = t < 0 ? 0 : (t > 1 ? 1 : t);
        return t * t * (3 - 2 * t);
    }

    /** The slope of {@link #smooth} at t. */
    static double smoothSlope(double t) { return t <= 0 || t >= 1 ? 0 : 6 * t * (1 - t); }

    static double lerp(double t, double a, double b) { return a + t * (b - a); }

    static double clamp(double v, double lo, double hi) { return v < lo ? lo : (v > hi ? hi : v); }
}
