package com.explorationremix.creature.bat;

import java.util.Random;

/**
 * One colony's bats, simulated on the client round the colony's centre (the server moves only the centre). Roosting,
 * each bat hangs head down from a point of its own on the ceiling ({@link Roosts}), its wings wrapped round it, now and
 * then stretching a wing; and now and then one lets go, flies a few loops under the roost and hangs again
 * ({@link #SORTIE}). Startled ({@link #flush}), they let go in a wave that starts with those nearest whatever startled
 * them: each drops, its wings opening as it falls, then flies hard.
 *
 * <p>In flight they fly as the colony flies ({@link #formation}). Streaming away from a hunter ({@link #STREAM}) each
 * bat follows the path the colony's centre took, a set number of ticks behind it, a little to one side of it: so the
 * colony pours along the cave as a ribbon a couple of blocks wide and several long, round every bend the centre took,
 * through open air the centre has just flown through; cruising home ({@link #CRUISE}) it strings out the same way, but
 * looser and slower. Circling ({@link #MILL}) each bat loops round the centre on a ring of its own, nearly all the same
 * way round, so the colony wheels in one place. Every flying bat jinks now and then as bats do, keeps a little apart
 * from those nearest it, swerves from rock it is about to fly into, and shies from the bodies among them (players and
 * creatures). Sent to roost ({@link #settleOn}), each flies up under its point, flips over and hangs.
 *
 * <p>Out at dusk and home at dawn (0.25.7, Taran's card: "roosts near a mouth stream out into the evening sky and come
 * home by morning") the colony flies its way to the sky as a long ribbon ({@link #EMERGE}), and once out the bats spread
 * across the sky each its own way ({@link #disperse}). A bat snapped out of the stream by a Mossback lying in wait
 * ({@link #snatch}) is pulled into its jaws in a few ticks and is gone.
 *
 * <p>Distances are in blocks, speeds in blocks a tick. Rock comes in through {@link Space}, so the flock needs no game
 * classes and can be tested on its own. What it keeps for drawing a bat ({@link BatShape}): where it is, which way its
 * head points and how its body is rolled, how far its wings are open, where it is in its wingbeat, and how far it has
 * turned over to hang.
 */
public final class BatFlock {
    /** The most bats one flock holds. */
    public static final int MAX = BatRules.MOST;
    /**
     * What each bat is doing: hanging, letting go, flying, flying in to hang, out on a short loop from the roost, or
     * snatched (pulled into a Mossback's jaws, gone in a few ticks).
     */
    public static final byte HANG = 0, DROP = 1, FLY = 2, ROOST = 3, SORTIE = 4, SNATCHED = 5;
    /**
     * What the flying bats do: stream along the centre's path, wheel round the centre, string along it calmly, pour
     * along it as a long ribbon (out to the sky at dusk, and home at dawn), or spread across the sky each its own way
     * (the client's own, once a colony is out for the night; never sent).
     */
    public static final byte STREAM = 1, MILL = 2, CRUISE = 3, EMERGE = 4, DISPERSE = 5;

    /** Whether a point is open air a bat may fly through (not rock, not water). */
    @FunctionalInterface
    public interface Space {
        boolean open(double x, double y, double z);
    }

    /** Space with no rock in it. */
    public static final Space ANYWHERE = (x, y, z) -> true;

    // ------------------------------------------------------------------------------------------------ tuning
    /** Ticks of the centre's path kept, for the stream to follow. */
    static final int TRAIL = 96;
    /** Streaming, the bats string out this many ticks of the centre's path behind it (the last of them), and cruising this many. */
    static final double STREAM_LAG = 22.0, CRUISE_LAG = 30.0;
    /** Out to the sky or home again, the ribbon is this many ticks of the centre's path long, and this wide. */
    static final double EMERGE_LAG = 60.0, EMERGE_WIDE = 1.0;
    /** How far to either side of the path (and above or below it) a streaming bat flies, at most. */
    static final double STREAM_WIDE = 1.25, STREAM_TALL = 0.7, CRUISE_WIDE = 1.6;
    /** Spreading across the sky: each bat's own way is this far either side of the flock's (radians), climbing this much a block. */
    static final double SPREAD = 1.3, CLIMB_MIN = 0.12, CLIMB_MAX = 0.45;
    /** Snatched: pulled this share of the way into the jaws a tick, for this many ticks; a bat further than {@link #SNATCH_REACH} is just gone. */
    static final double SNATCH_PULL = 0.45, SNATCH_REACH = 5.0;
    static final int SNATCH_TICKS = 3;
    /** The weave each streaming bat flies across the path: how far, and how fast (radians a tick). */
    static final double WEAVE = 0.35, WEAVE_RATE = 0.21;
    /** Top speeds: streaming, cruising, circling, flying to its roost; a bat's own speed varies by {@link #OWN_SPEED} either way. */
    static final double STREAM_SPEED = 0.48, CRUISE_SPEED = 0.3, MILL_SPEED = 0.27, ROOST_SPEED = 0.22;
    static final double OWN_SPEED = 0.12;
    /** A flying bat never slows below this: it cannot hover. */
    static final double MIN_SPEED = 0.07;
    /** How much of the way to its wanted motion it turns a tick (bats turn on a wingtip). */
    static final double AGILITY = 0.3;
    /** How hard it closes on its point: speed per block away, and the least it flies at. */
    static final double GAIN = 0.12, CRUISE_FLOOR = 0.06;
    /** Circling: the rings' sizes, and how high and low the loops go. */
    static final double RING_MIN = 1.6, RING_MAX = 3.8, RING_BOB = 0.7;
    /** Of every ten bats, this many circle the colony's way round, the rest the other. */
    static final int WITH_THE_WHEEL = 8;
    /** Neighbours within this keep apart. */
    static final double SEPARATION = 0.55, W_SEPARATE = 0.05;
    /** The jinks: every few ticks ({@link #JINK_MIN} to {@link #JINK_MAX}) a sideways flick this hard, up to {@link #JINK}. */
    static final double JINK = 0.09;
    static final int JINK_MIN = 5, JINK_MAX = 16;
    /** Rock ahead: how many ticks ahead it looks, and how hard it swerves. */
    static final double LOOK_AHEAD = 3.0, SWERVE = 0.55;
    /** Further than this from where it means to be, a bat is lost (behind a wall, say): it may fly through rock to get back. */
    static final double LOST = 7.0;
    /** A body among them: bats shy from its box within this, this hard. */
    static final double BERTH = 0.8, W_BERTH = 0.08;
    /** At most this many bodies are kept clear of at once. */
    public static final int MAX_BODIES = 8;
    /** Letting go: how long it falls before it flies, how hard it drops, and how hard it then flies off. */
    static final int DROP_TICKS = 6;
    static final double DROP_FALL = 0.035, DROP_AWAY = 0.3;
    /** A startled colony lets go in a wave running this many blocks a tick from the bat nearest the threat. */
    static final double RIPPLE = 0.3;
    /** Letting go calmly, each bat waits up to this long (ticks), so they go one after another. */
    static final int CALM_SPREAD = 40;
    /** Startled, the flock flies faster by this share for {@link #HURRY_TICKS}, easing back. */
    static final double HURRY = 0.25;
    static final int HURRY_TICKS = 100;
    /** Flying in to hang: within this of its point it flies straight up to it and turns over; that takes {@link #FLIP_TICKS}. */
    static final double FLIP_NEAR = 0.7;
    static final int FLIP_TICKS = 5;
    /** Wingbeats a second, at the least and the most (each bat its own), and how much faster when hurried. */
    static final double FLAP_MIN = 5.5, FLAP_MAX = 7.5, FLAP_HURRY = 0.35;
    /** Hanging, a bat stretches a wing about this often (a chance a tick), for this long. */
    static final int STRETCH_CHANCE = 900, STRETCH_TICKS = 24;
    /** Roosting, one bat in the colony goes out on a loop about this often (a chance a tick), for this long. */
    static final int SORTIE_CHANCE = 500, SORTIE_MIN = 50, SORTIE_MAX = 140;
    /** A loop out from the roost circles this far under it, on a ring this wide. */
    static final double SORTIE_DROP = 1.8, SORTIE_RING = 1.7;
    /** A centre that jumps further than this in a tick has been moved, not flown: the path starts again there. */
    static final double JUMP = 3.0;
    /** Climbing or diving, its head points no further up or down than this (radians). */
    static final double PITCH = 0.6;

    // ------------------------------------------------------------------------------------------------ state
    private final Random rng;
    private final long seed;
    private final double[] x = new double[MAX], y = new double[MAX], z = new double[MAX];
    private final double[] xo = new double[MAX], yo = new double[MAX], zo = new double[MAX];
    private final double[] vx = new double[MAX], vy = new double[MAX], vz = new double[MAX];
    // its roost point (feet) and the way it faces there
    private final double[] sx = new double[MAX], sy = new double[MAX], sz = new double[MAX], syaw = new double[MAX];
    private final boolean[] hasSpot = new boolean[MAX];
    // its place in the stream: ticks behind the centre, and where across the path
    private final double[] lag = new double[MAX], side = new double[MAX], rise = new double[MAX];
    // its ring when circling: radius, turn a tick (signed), where round it is, how high its loop bobs
    private final double[] ring = new double[MAX], turn = new double[MAX], round = new double[MAX], bob = new double[MAX];
    private final double[] own = new double[MAX];          // its own speed, a share of the flock's
    private final double[] flapRate = new double[MAX];     // wingbeats a second
    private final double[] flap = new double[MAX], flapO = new double[MAX];
    private final double[] open = new double[MAX], openO = new double[MAX];
    private final double[] hang = new double[MAX], hangO = new double[MAX];
    // which way its head points (unit), and its roll (radians, banking into a turn)
    private final double[] fx = new double[MAX], fy = new double[MAX], fz = new double[MAX];
    private final double[] fxo = new double[MAX], fyo = new double[MAX], fzo = new double[MAX];
    private final double[] roll = new double[MAX], rollO = new double[MAX];
    // letting go: the way away it flies (flat); spreading across the sky, its own way, and how much it climbs
    private final double[] ax = new double[MAX], az = new double[MAX], climb = new double[MAX];
    private final byte[] mode = new byte[MAX];
    private final int[] wait = new int[MAX];
    private final int[] jinkIn = new int[MAX];
    private final int[] stretch = new int[MAX];
    private final int[] sortie = new int[MAX];
    private final int[] id = new int[MAX];
    private int size, nextId;
    private byte formation = MILL;
    private int hurryTicks, ticks;
    // the centre's path: a ring of the last TRAIL ticks' points
    private final double[] tx = new double[TRAIL], ty = new double[TRAIL], tz = new double[TRAIL];
    private int trailHead = -1, trailLen;
    // the roost's middle, for loops out from it
    private double rx, ry, rz;
    private boolean roosted;
    // the bodies to keep clear of this tick: box (min x y z, max x y z)
    private final double[] body = new double[MAX_BODIES * 6];
    private int bodies;

    public BatFlock(long seed) {
        this.seed = seed;
        this.rng = new Random(seed);
    }

    public int size() { return size; }
    /** A bat's own number: it keeps it while others come and go. */
    public int id(int i) { return id[i]; }
    public byte mode(int i) { return mode[i]; }
    public byte formation() { return formation; }
    public double x(int i) { return x[i]; }
    public double y(int i) { return y[i]; }
    public double z(int i) { return z[i]; }
    public double vx(int i) { return vx[i]; }
    public double vy(int i) { return vy[i]; }
    public double vz(int i) { return vz[i]; }
    /** Where it was a tick ago, interpolated towards where it is now ({@code t} from 0 to 1). */
    public double x(int i, double t) { return xo[i] + (x[i] - xo[i]) * t; }
    public double y(int i, double t) { return yo[i] + (y[i] - yo[i]) * t; }
    public double z(int i, double t) { return zo[i] + (z[i] - zo[i]) * t; }
    /** Which way its head points, interpolated (not unit length between ticks: normalise it). */
    public double fx(int i, double t) { return fxo[i] + (fx[i] - fxo[i]) * t; }
    public double fy(int i, double t) { return fyo[i] + (fy[i] - fyo[i]) * t; }
    public double fz(int i, double t) { return fzo[i] + (fz[i] - fzo[i]) * t; }
    public double roll(int i, double t) { return rollO[i] + (roll[i] - rollO[i]) * t; }
    /** Where it is in its wingbeat (radians, always rising). */
    public double flap(int i, double t) { return flapO[i] + (flap[i] - flapO[i]) * t; }
    /** How far its wings are open: 0 wrapped round it, 1 spread. */
    public double open(int i, double t) { return openO[i] + (open[i] - openO[i]) * t; }
    /** How far it has turned over to hang: 0 flying, 1 hanging head down. */
    public double hang(int i, double t) { return hangO[i] + (hang[i] - hangO[i]) * t; }
    /** The way it faces as it hangs (radians about the vertical). */
    public double hangYaw(int i) { return syaw[i]; }
    /** How far through a wing stretch it is (0 none, up to 1 at its widest). */
    public double stretch(int i) { return stretch[i] <= 0 ? 0.0 : Math.sin(Math.PI * stretch[i] / STRETCH_TICKS); }
    /** How far through its hurry after a fright: 1 just after, 0 once it flies easy again. */
    public double hurry() { return hurryTicks / (double) HURRY_TICKS; }
    /** Whether bat i hangs on its point (or is turning over onto it). */
    public boolean hanging(int i) { return mode[i] == HANG; }

    /** How many bats are in the air now (for the flight's sound on the client). */
    public int flying() {
        int n = 0;
        for (int i = 0; i < size; i++) if (mode[i] != HANG) n++;
        return n;
    }

    /**
     * A bat in the air within {@code reach} of (x, y, z), for the colony's chitter in flight: one of those near enough,
     * picked by {@code roll} (0 to 1), or -1 when none is. Hanging bats and those being pulled into a Mossback's jaws
     * are not in the air.
     */
    public int inTheAirNear(double x, double y, double z, double reach, double roll) {
        int n = 0;
        for (int i = 0; i < size; i++) if (inTheAirNear(i, x, y, z, reach)) n++;
        if (n == 0) return -1;
        int pick = Math.min(n - 1, (int) Math.floor(Math.max(0.0, roll) * n));
        for (int i = 0; i < size; i++) if (inTheAirNear(i, x, y, z, reach) && pick-- == 0) return i;
        return -1;
    }

    private boolean inTheAirNear(int i, double px, double py, double pz, double reach) {
        if (mode[i] == HANG || mode[i] == SNATCHED) return false;
        double dx = x[i] - px, dy = y[i] - py, dz = z[i] - pz;
        return dx * dx + dy * dy + dz * dz <= reach * reach;
    }

    /**
     * How often its bats chitter in the air (0.38.8, Taran: "Have bats chitter while flying"), ticks between one chitter
     * and the next by formation: busiest streaming away from a fright, then pouring out to the sky or home at dusk and
     * dawn, then circling; calmest flying on its way (CRUISE), as are a bat or two out on a loop from a hanging colony.
     */
    public static final int CHITTER_STREAM_MIN = 8, CHITTER_STREAM_MAX = 20, CHITTER_EMERGE_MIN = 14, CHITTER_EMERGE_MAX = 32,
            CHITTER_MILL_MIN = 20, CHITTER_MILL_MAX = 44, CHITTER_CALM_MIN = 40, CHITTER_CALM_MAX = 100;

    /** Ticks till its bats in the air chitter again, flying in {@code formation} ({@code roll} 0 to 1 picks in its range). */
    public static int chitterGap(byte formation, double roll) {
        int lo, hi;
        switch (formation) {
            case STREAM -> { lo = CHITTER_STREAM_MIN; hi = CHITTER_STREAM_MAX; }
            case EMERGE -> { lo = CHITTER_EMERGE_MIN; hi = CHITTER_EMERGE_MAX; }
            case MILL -> { lo = CHITTER_MILL_MIN; hi = CHITTER_MILL_MAX; }
            default -> { lo = CHITTER_CALM_MIN; hi = CHITTER_CALM_MAX; }
        }
        return lo + Math.min(hi - lo, (int) Math.floor(Math.max(0.0, roll) * (hi - lo + 1)));
    }

    /** Whether every bat in the air is only out on a loop from the roost (the colony itself hangs). */
    public boolean onlyLoops() {
        boolean any = false;
        for (int i = 0; i < size; i++) {
            if (mode[i] == HANG || mode[i] == SNATCHED) continue;
            if (mode[i] != SORTIE) return false;
            any = true;
        }
        return any;
    }

    /** How many bats are being pulled into a Mossback's jaws (still drawn, soon gone). */
    public int snatched() {
        int n = 0;
        for (int i = 0; i < size; i++) if (mode[i] == SNATCHED) n++;
        return n;
    }

    /** The box round every bat: min x, y, z then max x, y, z, into {@code out}; false when it has none. */
    public boolean bounds(double[] out) {
        if (size == 0) return false;
        double x0 = Double.MAX_VALUE, y0 = x0, z0 = x0, x1 = -x0, y1 = -x0, z1 = -x0;
        for (int i = 0; i < size; i++) {
            x0 = Math.min(x0, x[i]); y0 = Math.min(y0, y[i]); z0 = Math.min(z0, z[i]);
            x1 = Math.max(x1, x[i]); y1 = Math.max(y1, y[i]); z1 = Math.max(z1, z[i]);
        }
        out[0] = x0; out[1] = y0; out[2] = z0; out[3] = x1; out[4] = y1; out[5] = z1;
        return true;
    }

    // ------------------------------------------------------------------------------------------------ comings and goings

    /** A new bat near the centre, flying; returns its index, or -1 when the flock is full. */
    public int add(double cx, double cy, double cz) {
        if (size >= MAX) return -1;
        int i = size++;
        int k = nextId++;
        id[i] = k;
        x[i] = xo[i] = cx + (rng.nextDouble() - 0.5) * 2.0;
        y[i] = yo[i] = cy + (rng.nextDouble() - 0.5) * 1.0;
        z[i] = zo[i] = cz + (rng.nextDouble() - 0.5) * 2.0;
        double a = rng.nextDouble() * Math.PI * 2.0;
        vx[i] = Math.cos(a) * 0.15; vy[i] = 0.0; vz[i] = Math.sin(a) * 0.15;
        fx[i] = fxo[i] = Math.cos(a); fy[i] = fyo[i] = 0.0; fz[i] = fzo[i] = Math.sin(a);
        roll[i] = rollO[i] = 0.0;
        mode[i] = FLY;
        wait[i] = 0;
        hasSpot[i] = false;
        // its own place in the stream and on the wheel, and its own way of flying, drawn from its number
        lag[i] = Roosts.unit(seed, k, 21);
        side[i] = Roosts.unit(seed, k, 22) * 2.0 - 1.0;
        rise[i] = Roosts.unit(seed, k, 23) * 2.0 - 1.0;
        ring[i] = RING_MIN + (RING_MAX - RING_MIN) * Math.sqrt(Roosts.unit(seed, k, 24));
        double sp = 0.85 + 0.3 * Roosts.unit(seed, k, 25);
        turn[i] = sp * MILL_SPEED * 0.75 / ring[i] * ((k % 10) < WITH_THE_WHEEL ? 1.0 : -1.0);
        round[i] = Roosts.unit(seed, k, 26) * Math.PI * 2.0;
        bob[i] = Roosts.unit(seed, k, 27) * Math.PI * 2.0;
        own[i] = 1.0 + (Roosts.unit(seed, k, 28) * 2.0 - 1.0) * OWN_SPEED;
        flapRate[i] = FLAP_MIN + (FLAP_MAX - FLAP_MIN) * Roosts.unit(seed, k, 29);
        flap[i] = flapO[i] = Roosts.unit(seed, k, 30) * Math.PI * 2.0;
        open[i] = openO[i] = 1.0;
        hang[i] = hangO[i] = 0.0;
        jinkIn[i] = JINK_MIN + rng.nextInt(JINK_MAX - JINK_MIN + 1);
        stretch[i] = 0;
        sortie[i] = 0;
        return i;
    }

    /** Takes the bat at index i out of the flock (the last one takes its index). */
    public void remove(int i) {
        int last = --size;
        if (i == last) return;
        x[i] = x[last]; y[i] = y[last]; z[i] = z[last];
        xo[i] = xo[last]; yo[i] = yo[last]; zo[i] = zo[last];
        vx[i] = vx[last]; vy[i] = vy[last]; vz[i] = vz[last];
        sx[i] = sx[last]; sy[i] = sy[last]; sz[i] = sz[last]; syaw[i] = syaw[last]; hasSpot[i] = hasSpot[last];
        lag[i] = lag[last]; side[i] = side[last]; rise[i] = rise[last];
        ring[i] = ring[last]; turn[i] = turn[last]; round[i] = round[last]; bob[i] = bob[last];
        own[i] = own[last]; flapRate[i] = flapRate[last];
        flap[i] = flap[last]; flapO[i] = flapO[last];
        open[i] = open[last]; openO[i] = openO[last];
        hang[i] = hang[last]; hangO[i] = hangO[last];
        fx[i] = fx[last]; fy[i] = fy[last]; fz[i] = fz[last];
        fxo[i] = fxo[last]; fyo[i] = fyo[last]; fzo[i] = fzo[last];
        roll[i] = roll[last]; rollO[i] = rollO[last];
        ax[i] = ax[last]; az[i] = az[last]; climb[i] = climb[last];
        mode[i] = mode[last]; wait[i] = wait[last]; jinkIn[i] = jinkIn[last];
        stretch[i] = stretch[last]; sortie[i] = sortie[last];
        id[i] = id[last];
    }

    /** Puts bat i at (px, py, pz), flying at (qx, qy, qz): for tests that need the flock just so. */
    void put(int i, double px, double py, double pz, double qx, double qy, double qz) {
        x[i] = xo[i] = px; y[i] = yo[i] = py; z[i] = zo[i] = pz;
        vx[i] = qx; vy[i] = qy; vz[i] = qz;
    }

    // ------------------------------------------------------------------------------------------------ the colony's flight

    /** What the flying bats do from now on ({@link #STREAM}, {@link #MILL} or {@link #CRUISE}). */
    public void formation(byte f) {
        if (f != STREAM && f != MILL && f != CRUISE && f != EMERGE) f = MILL;
        if (formation == DISPERSE) return;           // spreading across the sky: the colony is out, and they go their own ways
        formation = f;
    }

    /** Forgets the bodies of the last tick: give it this tick's with {@link #addBody} before {@link #step}. */
    public void clearBodies() { bodies = 0; }

    /** A body to keep clear of this tick: its box. Past {@link #MAX_BODIES} more are ignored. */
    public void addBody(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        if (bodies >= MAX_BODIES) return;
        int k = bodies++ * 6;
        body[k] = minX; body[k + 1] = minY; body[k + 2] = minZ;
        body[k + 3] = maxX; body[k + 4] = maxY; body[k + 5] = maxZ;
    }

    public int bodies() { return bodies; }

    // ------------------------------------------------------------------------------------------------ roosting and letting go

    /** Sends a bat to hang from this point, after {@code delay} ticks more of flying. */
    public void settleOn(int i, Roosts.Spot s, int delay) {
        if (mode[i] == SNATCHED) return;
        spotAt(i, s);
        if (mode[i] == HANG) return;
        mode[i] = ROOST;
        wait[i] = Math.max(0, delay);
    }

    /** Hangs a bat from this point at once (a colony first seen roosting). */
    public void seat(int i, Roosts.Spot s) {
        if (mode[i] == SNATCHED) return;
        spotAt(i, s);
        mode[i] = HANG;
        x[i] = xo[i] = s.x(); y[i] = yo[i] = s.y(); z[i] = zo[i] = s.z();
        vx[i] = vy[i] = vz[i] = 0.0;
        open[i] = openO[i] = 0.0;
        hang[i] = hangO[i] = 1.0;
        fx[i] = fxo[i] = Math.cos(s.yaw()); fy[i] = fyo[i] = 0.0; fz[i] = fzo[i] = Math.sin(s.yaw());
        roll[i] = rollO[i] = 0.0;
        // a few hang with a wing half out already, so a roost first seen is not all alike
        stretch[i] = rng.nextInt(12) == 0 ? 1 + rng.nextInt(STRETCH_TICKS - 1) : 0;
    }

    private void spotAt(int i, Roosts.Spot s) {
        sx[i] = s.x(); sy[i] = s.y(); sz[i] = s.z(); syaw[i] = s.yaw();
        hasSpot[i] = true;
    }

    /** Where the roost's middle is (the colony's anchor), for loops out from it while it roosts. */
    public void roostAt(double x, double y, double z) {
        rx = x; ry = y; rz = z;
        roosted = true;
    }

    /** The colony has left its roost: no more loops out from it. */
    public void unroost() { roosted = false; }

    /** The colony takes off calmly: those hanging let go one after another, those flying in to hang fly on. */
    public void takeOff() {
        unroost();
        for (int i = 0; i < size; i++) {
            hasSpot[i] = false;
            if (mode[i] == ROOST || mode[i] == SORTIE) { mode[i] = FLY; wait[i] = 0; }
            else if (mode[i] == HANG) {
                mode[i] = DROP;
                wait[i] = -(1 + rng.nextInt(CALM_SPREAD));       // waiting to let go: counts up to 0
                double a = rng.nextDouble() * Math.PI * 2.0;
                ax[i] = Math.cos(a); az[i] = Math.sin(a);
            }
        }
        // the first to go lead the string out
        orderStreamBy(i -> -wait[i]);
    }

    /**
     * Something startled the colony from (px, py, pz): those hanging let go in a wave that starts with the bat nearest
     * the threat and runs across the roost at {@link #RIPPLE} blocks a tick, each dropping and then flying hard away
     * from it; those already flying turn away at once. The flock flies hard for a while after ({@link #HURRY_TICKS}),
     * those that went first at the head of the stream.
     */
    public void flush(double px, double py, double pz) {
        unroost();
        double nearest = Double.MAX_VALUE;
        for (int i = 0; i < size; i++)
            if (mode[i] == HANG) nearest = Math.min(nearest, dist(i, px, py, pz));
        final double near = nearest;
        for (int i = 0; i < size; i++) {
            if (mode[i] == SNATCHED) continue;            // in the jaws already
            hasSpot[i] = false;
            double dx = x[i] - px, dz = z[i] - pz, l = Math.sqrt(dx * dx + dz * dz);
            if (l < 1.0E-4) { double a = rng.nextDouble() * Math.PI * 2.0; dx = Math.cos(a); dz = Math.sin(a); l = 1.0; }
            ax[i] = dx / l; az[i] = dz / l;
            if (mode[i] == HANG) {
                mode[i] = DROP;
                wait[i] = -Math.max(0, (int) Math.round((dist(i, px, py, pz) - near) / RIPPLE) + rng.nextInt(3) - 1);
            } else if (mode[i] != DROP) {
                mode[i] = FLY;
                wait[i] = 0;
                vx[i] += ax[i] * 0.15; vy[i] += 0.03; vz[i] += az[i] * 0.15;
            }
        }
        orderStreamBy(i -> mode[i] == DROP ? -wait[i] : -1.0);
        hurryTicks = HURRY_TICKS;
    }

    /** Something struck at the colony from (px, py, pz): every bat lets go at once and flies off hard. */
    public void burst(double px, double py, double pz) {
        flush(px, py, pz);
        for (int i = 0; i < size; i++) if (mode[i] == DROP) wait[i] = Math.max(wait[i], -1);
    }

    /**
     * A Mossback lying in wait snapped a bat out of the stream with its jaws at (mx, my, mz): the flying bat nearest
     * them is pulled in over {@link #SNATCH_TICKS} ticks and is gone (one further off than {@link #SNATCH_REACH}, should
     * this client's bats have flown another line than the server's, is just gone). Returns the bat's index, or -1 when
     * none is in the air.
     */
    public int snatch(double mx, double my, double mz) {
        int best = -1;
        double bestD = Double.MAX_VALUE;
        for (int i = 0; i < size; i++) {
            if (mode[i] == HANG || mode[i] == SNATCHED) continue;
            double d = dist(i, mx, my, mz);
            if (d < bestD) { bestD = d; best = i; }
        }
        if (best < 0) return -1;
        if (bestD > SNATCH_REACH) {
            remove(best);
            return best;
        }
        mode[best] = SNATCHED;
        wait[best] = SNATCH_TICKS;
        hasSpot[best] = false;
        sx[best] = mx; sy[best] = my; sz[best] = mz;
        return best;
    }

    /**
     * The colony is out for the night: every bat leaves the ribbon and flies off across the sky its own way, the
     * flock's heading spread {@link #SPREAD} either side, climbing as it goes, until the client lets the flock go.
     */
    public void disperse() {
        double hx = 0.0, hz = 0.0;
        for (int i = 0; i < size; i++) { hx += vx[i]; hz += vz[i]; }
        double hl = Math.sqrt(hx * hx + hz * hz);
        double base = hl > 1.0E-4 ? Math.atan2(hz, hx) : rng.nextDouble() * Math.PI * 2.0;
        for (int i = 0; i < size; i++) {
            double a = base + (rng.nextDouble() * 2.0 - 1.0) * SPREAD;
            ax[i] = Math.cos(a); az[i] = Math.sin(a);
            climb[i] = CLIMB_MIN + (CLIMB_MAX - CLIMB_MIN) * rng.nextDouble();
            if (mode[i] != SNATCHED) { mode[i] = FLY; wait[i] = 0; hasSpot[i] = false; }
        }
        unroost();
        formation = DISPERSE;
    }

    /**
     * Gives the bats their places in the stream in the order of {@code first} (the smallest first): the first at the
     * head, right behind the centre, the last at the tail.
     */
    private void orderStreamBy(java.util.function.IntToDoubleFunction first) {
        Integer[] o = new Integer[size];
        for (int i = 0; i < size; i++) o[i] = i;
        java.util.Arrays.sort(o, (a, b) -> Double.compare(first.applyAsDouble(a), first.applyAsDouble(b)));
        for (int k = 0; k < size; k++) {
            int i = o[k];
            double share = size <= 1 ? 0.0 : k / (double) (size - 1);
            lag[i] = Math.min(1.0, Math.max(0.0, share + (Roosts.unit(seed, id[i], 31) - 0.5) * 0.12));
        }
    }

    // ------------------------------------------------------------------------------------------------ one tick

    /** Moves every bat one tick round the centre (cx, cy, cz), keeping out of rock and clear of the bodies. */
    public void step(double cx, double cy, double cz, Space space) {
        ticks++;
        if (hurryTicks > 0) hurryTicks--;
        record(cx, cy, cz);
        for (int i = 0; i < size; i++) {
            xo[i] = x[i]; yo[i] = y[i]; zo[i] = z[i];
            fxo[i] = fx[i]; fyo[i] = fy[i]; fzo[i] = fz[i];
            rollO[i] = roll[i];
            flapO[i] = flap[i];
            openO[i] = open[i];
            hangO[i] = hang[i];
        }
        // now and then one of a roosting colony goes out for a few loops (not while it is hurried)
        if (roosted && hurryTicks == 0 && size > 0 && rng.nextInt(SORTIE_CHANCE) == 0) {
            int i = rng.nextInt(size);
            if (mode[i] == HANG && hasSpot[i]) {
                mode[i] = DROP;
                wait[i] = 0;
                sortie[i] = SORTIE_MIN + rng.nextInt(SORTIE_MAX - SORTIE_MIN + 1);
                double a = rng.nextDouble() * Math.PI * 2.0;
                ax[i] = Math.cos(a); az[i] = Math.sin(a);
            }
        }
        double hurry = 1.0 + HURRY * hurry();
        for (int i = 0; i < size; i++) {
            switch (mode[i]) {
                case HANG -> hangTick(i);
                case DROP -> dropTick(i, space);
                case ROOST -> roostTick(i, cx, cy, cz, hurry, space);
                case SORTIE -> sortieTick(i, hurry, space);
                case SNATCHED -> snatchedTick(i);
                default -> flyTick(i, cx, cy, cz, hurry, space);
            }
            // the wingbeat: faster hurried (beating hard in the jaws), none hanging
            if (mode[i] != HANG) flap[i] += 2.0 * Math.PI * flapRate[i] * (1.0 + FLAP_HURRY * (mode[i] == SNATCHED ? 2.0 : hurry())) / 20.0;
        }
        // the snatched, once in the jaws, are gone
        for (int i = size - 1; i >= 0; i--) if (mode[i] == SNATCHED && wait[i] <= 0) remove(i);
    }

    /** Pulled into the jaws: a share of the way a tick, its wings beating, its head towards them. */
    private void snatchedTick(int i) {
        wait[i]--;
        x[i] += (sx[i] - x[i]) * SNATCH_PULL; y[i] += (sy[i] - y[i]) * SNATCH_PULL; z[i] += (sz[i] - z[i]) * SNATCH_PULL;
        vx[i] = x[i] - xo[i]; vy[i] = y[i] - yo[i]; vz[i] = z[i] - zo[i];
        open[i] = 1.0;
        hang[i] = 0.0;
        face(i);
    }

    private void hangTick(int i) {
        x[i] = sx[i]; y[i] = sy[i]; z[i] = sz[i];
        vx[i] = vy[i] = vz[i] = 0.0;
        open[i] = Math.max(0.0, open[i] - 0.2);
        hang[i] = 1.0;
        fx[i] = Math.cos(syaw[i]); fy[i] = 0.0; fz[i] = Math.sin(syaw[i]);
        roll[i] = 0.0;
        if (stretch[i] > 0) { if (++stretch[i] >= STRETCH_TICKS) stretch[i] = 0; }
        else if (rng.nextInt(STRETCH_CHANCE) == 0) stretch[i] = 1;
    }

    /** Letting go: a wait (counting up from below 0), then a short fall with its wings opening, then flight. */
    private void dropTick(int i, Space space) {
        if (wait[i] < 0) {           // still hanging, waiting its turn
            wait[i]++;
            hangTick(i);
            return;
        }
        wait[i]++;
        double k = Math.min(1.0, wait[i] / (double) DROP_TICKS);
        open[i] = k;
        hang[i] = 1.0 - k;
        vy[i] = Math.max(-0.3, vy[i] - DROP_FALL);
        vx[i] += ax[i] * 0.02; vz[i] += az[i] * 0.02;
        move(i, space, false, 0, 0, 0);
        face(i);
        if (wait[i] >= DROP_TICKS) {
            vx[i] = ax[i] * DROP_AWAY + (rng.nextDouble() - 0.5) * 0.08;
            vy[i] = 0.02 + rng.nextDouble() * 0.05;
            vz[i] = az[i] * DROP_AWAY + (rng.nextDouble() - 0.5) * 0.08;
            mode[i] = sortie[i] > 0 ? SORTIE : FLY;
            wait[i] = 0;
            hang[i] = 0.0;
        }
    }

    /** Where bat i means to be this tick in flight: on its place in the stream, or round its ring. */
    private void aim(int i, double cx, double cy, double cz, Space space, double[] out) {
        if (formation == MILL) {
            round[i] += turn[i];
            double r = ring[i];
            double px = 0, py = 0, pz = 0;
            // a ring that would run into rock shrinks towards the centre until it is clear
            for (int tries = 0; tries < 3; tries++) {
                px = cx + Math.cos(round[i]) * r;
                pz = cz + Math.sin(round[i]) * r;
                py = cy + Math.sin(round[i] * 2.0 + bob[i]) * RING_BOB + rise[i] * 0.5;
                if (space.open(px, py, pz)) break;
                r *= 0.55;
            }
            out[0] = px; out[1] = py; out[2] = pz;
            return;
        }
        if (formation == DISPERSE) {
            // across the sky its own way, climbing, never back down into the rock it came out of
            out[0] = x[i] + ax[i] * 6.0; out[1] = y[i] + climb[i] * 6.0; out[2] = z[i] + az[i] * 6.0;
            return;
        }
        boolean cruise = formation == CRUISE, emerge = formation == EMERGE;
        double behind = lag[i] * (cruise ? CRUISE_LAG : emerge ? EMERGE_LAG : STREAM_LAG);
        trailAt(behind, out);
        double px = out[0], py = out[1], pz = out[2];
        // across the path there: its own side and height, and a weave
        double[] a = trailA, b = trailB;
        trailAt(Math.max(0.0, behind - 2.0), a);
        trailAt(behind + 2.0, b);
        double dx = a[0] - b[0], dy = a[1] - b[1], dz = a[2] - b[2];
        double hl = Math.sqrt(dx * dx + dz * dz);
        if (hl < 1.0E-4) { dx = vx[i]; dz = vz[i]; hl = Math.sqrt(dx * dx + dz * dz); }
        if (hl < 1.0E-4) { dx = 1.0; dz = 0.0; hl = 1.0; }
        double lx = -dz / hl, lz = dx / hl;                   // flat, across the path
        double wide = cruise ? CRUISE_WIDE : emerge ? EMERGE_WIDE : STREAM_WIDE;
        double across = side[i] * wide + Math.sin(ticks * WEAVE_RATE * own[i] + bob[i]) * WEAVE;
        double up = rise[i] * STREAM_TALL;
        double ox = px + lx * across, oy = py + up, oz = pz + lz * across;
        // never beside the path in the rock: in to the path itself if need be
        if (!space.open(ox, oy, oz)) {
            ox = px + lx * across * 0.4; oy = py + up * 0.4; oz = pz + lz * across * 0.4;
            if (!space.open(ox, oy, oz)) { ox = px; oy = py; oz = pz; }
        }
        out[0] = ox; out[1] = oy; out[2] = oz;
    }

    private final double[] aimed = new double[3], trailA = new double[3], trailB = new double[3];

    private void flyTick(int i, double cx, double cy, double cz, double hurry, Space space) {
        aim(i, cx, cy, cz, space, aimed);
        double top = (formation == STREAM || formation == EMERGE ? STREAM_SPEED : formation == CRUISE || formation == DISPERSE ? CRUISE_SPEED
                : MILL_SPEED) * own[i] * hurry;
        steerTo(i, aimed[0], aimed[1], aimed[2], top, formation == MILL ? MILL_SPEED * 0.6 : CRUISE_FLOOR, space);
    }

    /** Flying in to hang: on its ring until its wait is out, then up under its point, then over onto it. */
    private void roostTick(int i, double cx, double cy, double cz, double hurry, Space space) {
        if (wait[i] > 0) {
            wait[i]--;
            byte f = formation;
            formation = MILL;
            flyTick(i, cx, cy, cz, hurry, space);
            formation = f;
            return;
        }
        double d = dist(i, sx[i], sy[i], sz[i]);
        if (d > FLIP_NEAR) {
            // to a point a little under its spot, then up
            steerTo(i, sx[i], sy[i] - 0.45, sz[i], ROOST_SPEED * own[i] * hurry, 0.04, space);
            open[i] = Math.min(1.0, open[i] + 0.2);
            hang[i] = Math.max(0.0, hang[i] - 0.2);
            return;
        }
        // the last of the way: straight to its point, turning over as it goes
        double k = 0.35;
        x[i] += (sx[i] - x[i]) * k; y[i] += (sy[i] - y[i]) * k; z[i] += (sz[i] - z[i]) * k;
        vx[i] = x[i] - xo[i]; vy[i] = y[i] - yo[i]; vz[i] = z[i] - zo[i];
        hang[i] = Math.min(1.0, hang[i] + 1.0 / FLIP_TICKS);
        open[i] = Math.max(0.0, open[i] - 1.0 / FLIP_TICKS);
        face(i);
        if (hang[i] >= 1.0 && d < 0.06) {
            mode[i] = HANG;
            sortie[i] = 0;
            hangTick(i);
        }
    }

    /** Out on a loop under the roost: round a little ring below it, then back up to its point. */
    private void sortieTick(int i, double hurry, Space space) {
        if (--sortie[i] <= 0 || !roosted) {
            sortie[i] = 0;
            if (hasSpot[i] && roosted) { mode[i] = ROOST; wait[i] = 0; }
            else mode[i] = FLY;
            return;
        }
        round[i] += turn[i] * 1.4;
        double px = rx + Math.cos(round[i]) * SORTIE_RING, py = ry - SORTIE_DROP + Math.sin(round[i] * 2.0 + bob[i]) * 0.5,
                pz = rz + Math.sin(round[i]) * SORTIE_RING;
        if (!space.open(px, py, pz)) { px = rx; py = ry - SORTIE_DROP * 0.6; pz = rz; }
        steerTo(i, px, py, pz, MILL_SPEED * own[i], MILL_SPEED * 0.5, space);
    }

    /**
     * Flies bat i towards (px, py, pz): its wanted motion is straight there, faster the further off it is (between
     * {@code floor} and {@code top}); it turns a share of the way to it, keeps apart from its neighbours, jinks, swerves
     * from rock ahead and shies from bodies; then it moves.
     */
    private void steerTo(int i, double px, double py, double pz, double top, double floor, Space space) {
        double dx = px - x[i], dy = py - y[i], dz = pz - z[i];
        double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
        double want = Math.min(top, Math.max(floor, d * GAIN * 2.2));
        double wx = d > 1.0E-6 ? dx / d * want : 0.0, wy = d > 1.0E-6 ? dy / d * want : 0.0, wz = d > 1.0E-6 ? dz / d * want : 0.0;
        vx[i] += (wx - vx[i]) * AGILITY;
        vy[i] += (wy - vy[i]) * AGILITY;
        vz[i] += (wz - vz[i]) * AGILITY;
        separate(i);
        if (--jinkIn[i] <= 0) {
            jinkIn[i] = JINK_MIN + rng.nextInt(JINK_MAX - JINK_MIN + 1);
            jink(i);
        }
        shy(i);
        swerve(i, space);
        // its speed: no faster than its top (a little over, dodging), never so slow it would hover
        double sp = Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);
        double max = top * 1.15;
        if (sp > max) { double s = max / sp; vx[i] *= s; vy[i] *= s; vz[i] *= s; }
        else if (sp < MIN_SPEED && mode[i] != ROOST) {
            if (sp < 1.0E-6) { vx[i] = fx[i]; vy[i] = fy[i]; vz[i] = fz[i]; sp = 1.0; }
            double s = MIN_SPEED / sp;
            vx[i] *= s; vy[i] *= s; vz[i] *= s;
        }
        move(i, space, d > LOST, px, py, pz);
        open[i] = Math.min(1.0, open[i] + 0.25);
        hang[i] = Math.max(0.0, hang[i] - 0.25);
        face(i);
    }

    /** Apart from the neighbours nearest it. */
    private void separate(int i) {
        for (int j = 0; j < size; j++) {
            if (j == i || mode[j] == HANG) continue;
            double dx = x[i] - x[j], dy = y[i] - y[j], dz = z[i] - z[j];
            double d2 = dx * dx + dy * dy + dz * dz;
            if (d2 > SEPARATION * SEPARATION || d2 < 1.0E-10) continue;
            double d = Math.sqrt(d2);
            double s = W_SEPARATE * (SEPARATION - d) / SEPARATION / d;
            vx[i] += dx * s; vy[i] += dy * s * 0.6; vz[i] += dz * s;
        }
    }

    /** A sudden flick to one side (and a little up or down), as bats fly. */
    private void jink(int i) {
        double sp = Math.sqrt(vx[i] * vx[i] + vz[i] * vz[i]);
        double lx, lz;
        if (sp < 1.0E-4) { double a = rng.nextDouble() * Math.PI * 2.0; lx = Math.cos(a); lz = Math.sin(a); }
        else { lx = -vz[i] / sp; lz = vx[i] / sp; }
        double k = (rng.nextDouble() * 2.0 - 1.0) * JINK;
        vx[i] += lx * k; vz[i] += lz * k;
        vy[i] += (rng.nextDouble() * 2.0 - 1.0) * JINK * 0.4;
    }

    /** Off the bodies among them: pushed out of the room round each box. */
    private void shy(int i) {
        for (int b = 0; b < bodies; b++) {
            int k = b * 6;
            double gx = x[i] - clamp(x[i], body[k], body[k + 3]), gy = y[i] - clamp(y[i], body[k + 1], body[k + 4]),
                    gz = z[i] - clamp(z[i], body[k + 2], body[k + 5]);
            double gap = Math.sqrt(gx * gx + gy * gy + gz * gz);
            if (gap >= BERTH) continue;
            if (gap < 1.0E-4) {
                // inside the box: out over its top, or sideways from its middle
                gx = x[i] - (body[k] + body[k + 3]) * 0.5; gy = 0.5; gz = z[i] - (body[k + 2] + body[k + 5]) * 0.5;
                gap = Math.sqrt(gx * gx + gy * gy + gz * gz);
            }
            double s = W_BERTH * (1.0 - gap / BERTH) / gap;
            vx[i] += gx * s; vy[i] += gy * s; vz[i] += gz * s;
        }
    }

    /**
     * Rock ahead: where its flight would take it in {@link #LOOK_AHEAD} ticks is in rock, so it turns to the first of a
     * few ways round (to either side, up, down) that is open, a good share of the way at once.
     */
    private void swerve(int i, Space space) {
        double sp = Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);
        if (sp < 1.0E-5) return;
        double ahead = Math.max(0.6, sp * LOOK_AHEAD);
        double ux = vx[i] / sp, uy = vy[i] / sp, uz = vz[i] / sp;
        if (space.open(x[i] + ux * ahead, y[i] + uy * ahead, z[i] + uz * ahead)) return;
        double hl = Math.sqrt(ux * ux + uz * uz);
        double lx = hl < 1.0E-4 ? 1.0 : -uz / hl, lz = hl < 1.0E-4 ? 0.0 : ux / hl;
        double first = (id[i] & 1) == 0 ? 1.0 : -1.0;
        double[][] ways = {
                {ux * 0.5 + lx * first, uy * 0.5, uz * 0.5 + lz * first},
                {ux * 0.5 - lx * first, uy * 0.5, uz * 0.5 - lz * first},
                {ux * 0.4, 1.0, uz * 0.4},
                {ux * 0.4, -1.0, uz * 0.4},
                {lx * first, 0.0, lz * first},
                {-lx * first, 0.0, -lz * first},
                {-ux, -uy, -uz},
        };
        for (double[] w : ways) {
            double l = Math.sqrt(w[0] * w[0] + w[1] * w[1] + w[2] * w[2]);
            double qx = w[0] / l, qy = w[1] / l, qz = w[2] / l;
            if (!space.open(x[i] + qx * ahead, y[i] + qy * ahead, z[i] + qz * ahead)) continue;
            vx[i] += (qx * sp - vx[i]) * SWERVE;
            vy[i] += (qy * sp - vy[i]) * SWERVE;
            vz[i] += (qz * sp - vz[i]) * SWERVE;
            return;
        }
        // shut in all round: slow right down
        vx[i] *= 0.5; vy[i] *= 0.5; vz[i] *= 0.5;
    }

    /**
     * Moves a bat by its flight, one axis at a time: an axis that would take it into rock bounces it back. A lost bat
     * ({@code lost}) goes on through rock that lies between it and its point (px, py, pz), and one already in rock (it,
     * or the rock, moved) goes straight on until it is out.
     */
    private void move(int i, Space space, boolean lost, double px, double py, double pz) {
        double dx = vx[i], dy = vy[i], dz = vz[i];
        if (!space.open(x[i], y[i], z[i])) {
            x[i] += dx; y[i] += dy; z[i] += dz;
            return;
        }
        if (space.open(x[i] + dx, y[i], z[i]) || (lost && dx * (px - x[i]) > 0)) x[i] += dx; else vx[i] *= -0.4;
        if (space.open(x[i], y[i] + dy, z[i]) || (lost && dy * (py - y[i]) > 0)) y[i] += dy; else vy[i] *= -0.4;
        if (space.open(x[i], y[i], z[i] + dz) || (lost && dz * (pz - z[i]) > 0)) z[i] += dz; else vz[i] *= -0.4;
    }

    /**
     * Turns its head the way it flies, easing round, never pitched up or down further than {@link #PITCH} (so its
     * heading is never straight up or down), banked into its turn. Which way up it is as it turns over to hang is the
     * drawing's business ({@link BatShape}): the heading stays the way it flew.
     */
    private void face(int i) {
        double ox = fx[i], oy = fy[i], oz = fz[i];
        double nx = ox, ny = oy, nz = oz;
        double sp = Math.sqrt(vx[i] * vx[i] + vy[i] * vy[i] + vz[i] * vz[i]);
        if (sp > 1.0E-4) {
            double[] u = level(vx[i], vy[i], vz[i], ox, oz);
            nx = ox + (u[0] - ox) * 0.5; ny = oy + (u[1] - oy) * 0.5; nz = oz + (u[2] - oz) * 0.5;
        }
        // the blend of two headings can be steeper than either (turning right round): level it again
        double[] n = level(nx, ny, nz, ox, oz);
        nx = n[0]; ny = n[1]; nz = n[2];
        // the bank: how far its heading swung across this tick, flat (to the right is positive)
        double turnRate = ox * nz - oz * nx;
        double wantRoll = Math.max(-0.9, Math.min(0.9, turnRate * 9.0)) * (1.0 - hang[i]);
        roll[i] += (wantRoll - roll[i]) * 0.3;
        fx[i] = nx; fy[i] = ny; fz[i] = nz;
    }

    /** The heading (x, y, z) as a unit vector pitched no further than {@link #PITCH}; with none flat, it keeps (hx, hz)'s. */
    private final double[] levelled = new double[3];

    private double[] level(double x, double y, double z, double hx, double hz) {
        double hl = Math.sqrt(x * x + z * z);
        if (hl > 1.0E-5) { hx = x / hl; hz = z / hl; }
        else {
            double ol = Math.sqrt(hx * hx + hz * hz);
            if (ol > 1.0E-6) { hx /= ol; hz /= ol; } else { hx = 1.0; hz = 0.0; }
        }
        double pitch = Math.max(-PITCH, Math.min(PITCH, Math.atan2(y, hl)));
        double c = Math.cos(pitch);
        levelled[0] = hx * c; levelled[1] = Math.sin(pitch); levelled[2] = hz * c;
        return levelled;
    }

    // ------------------------------------------------------------------------------------------------ the centre's path

    private void record(double cx, double cy, double cz) {
        if (trailHead >= 0) {
            double dx = cx - tx[trailHead], dy = cy - ty[trailHead], dz = cz - tz[trailHead];
            if (dx * dx + dy * dy + dz * dz > JUMP * JUMP) trailLen = 0;   // moved, not flown: the path starts again
        }
        trailHead = (trailHead + 1) % TRAIL;
        tx[trailHead] = cx; ty[trailHead] = cy; tz[trailHead] = cz;
        trailLen = Math.min(TRAIL, trailLen + 1);
    }

    /** Where the centre was {@code back} ticks ago (between ticks, in between), or as far back as the path goes. */
    void trailAt(double back, double[] out) {
        if (trailLen == 0) { out[0] = out[1] = out[2] = 0.0; return; }
        back = Math.max(0.0, Math.min(trailLen - 1, back));
        int b0 = (int) Math.floor(back);
        double f = back - b0;
        int i0 = Math.floorMod(trailHead - b0, TRAIL), i1 = Math.floorMod(trailHead - Math.min(trailLen - 1, b0 + 1), TRAIL);
        out[0] = tx[i0] + (tx[i1] - tx[i0]) * f;
        out[1] = ty[i0] + (ty[i1] - ty[i0]) * f;
        out[2] = tz[i0] + (tz[i1] - tz[i0]) * f;
    }

    // ------------------------------------------------------------------------------------------------ helpers

    private double dist(int i, double px, double py, double pz) {
        double dx = x[i] - px, dy = y[i] - py, dz = z[i] - pz;
        return Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    private static double clamp(double v, double lo, double hi) { return v < lo ? lo : Math.min(v, hi); }
}
