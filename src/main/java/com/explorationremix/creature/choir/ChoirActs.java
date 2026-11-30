package com.explorationremix.creature.choir;

/**
 * The Hollow Choir's fight on one clock (the remake, 0.26.5): what each of its acts does tick by tick, for the server's
 * blows ({@link HollowChoirEntity}), the body as drawn ({@link ChoirPose}) and the warnings on the floor
 * (client.render.ChoirSigns) alike, so what is seen, what is heard and what strikes cannot drift apart.
 *
 * <p>Every blow has the same three beats: a wind-up long enough to read (its tell: a blade drawn back, the body
 * rearing, the head coiling, the crest rising), the strike, and a recovery in which it can be punished. The wind-ups
 * shorten each phase. A blow struck with a blade, the jaw or the tail can be parried as it lands (the guard's
 * timing), and throws the Choir back; a slam or a charge is too heavy to parry and can only be blocked; a ring of its
 * song and the bloom can't be taken on a blade at all, only jumped, hidden from or stepped off. A strong attack or a
 * jump attack landing during any wind-up spoils the blow.
 *
 * <p>Angles are measured in the body's own frame from where it aims, positive toward its left; distances in blocks.
 */
public final class ChoirActs {
    private ChoirActs() {}

    // ------------------------------------------------------------------------------------------------------ the acts
    public static final int STALK = 0, SWEEP = 1, STAB = 2, SLAM = 3, BITE = 4, TAIL = 5, BREATH = 6, SONG = 7,
            CHARGE = 8, BLOOM = 9, RECOIL = 10, STALL = 11, CRACKED = 12, RISE = 13, DAZED = 14, PHASE = 15,
            ENTER = 16, FALL = 17, DEATH = 18;
    public static final String[] NAMES = {"stalk", "sweep", "stab", "slam", "bite", "tail", "breath", "song", "charge",
            "bloom", "recoil", "stall", "cracked", "rise", "dazed", "phase", "enter", "fall", "death"};

    /** True for the acts that are blows (each has a wind-up, a strike and a recovery). */
    public static boolean blow(int act) { return act >= SWEEP && act <= BLOOM; }

    /** A blow it can be thrown out of by a parry: those struck with a blade, the jaw or the tail. */
    public static boolean parryable(int act) { return act == SWEEP || act == STAB || act == BITE || act == TAIL; }

    /** A blow that can be taken on a raised sword at all (the rest are rings and floors). */
    public static boolean blockable(int act) { return parryable(act) || act == SLAM || act == CHARGE; }

    private static int ph(int phase) { return Math.max(1, Math.min(3, phase)) - 1; }

    // ------------------------------------------------------------------------------------------------------ timing
    /** How long each blow's wind-up lasts, by phase (ticks): the tell, which a strong attack can spoil. */
    private static final int[][] WIND = {
            {0, 0, 0},          // stalk
            {18, 15, 12},       // sweep
            {20, 16, 13},       // stab
            {30, 26, 22},       // slam
            {16, 13, 11},       // bite
            {16, 14, 12},       // tail
            {14, 14, 12},       // breath
            {24, 20, 18},       // song
            {28, 24, 20},       // charge
            {24, 24, 24},       // bloom
    };

    public static int wind(int act, int phase) { return act >= 0 && act < WIND.length ? WIND[act][ph(phase)] : 0; }

    /** The sweep: its blade crosses the front in this many ticks, and it takes this long to recover. */
    public static final int SWEEP_SPAN = 4, SWEEP_REST = 12;
    /** The stab: the thrust takes this long, the blade stays stuck in the stone this long, then it pulls free. */
    public static final int STAB_THRUST = 2, STAB_STUCK = 15, STAB_REST = 8;
    /** The slam: it falls this long, lies with its head low this long (the head takes double then), then rises. */
    public static final int SLAM_FALL = 4, SLAM_LOW = 25, SLAM_REST = 10;
    /** The bite: the lunge takes this long, and it recovers this long. */
    public static final int BITE_LUNGE = 3, BITE_REST = 12;
    /** The tail: it crosses the back in this many ticks, and it recovers this long. */
    public static final int TAIL_SPAN = 4, TAIL_REST = 12;
    /** The breath: how long it draws in after its wind-up, and the ticks of it (after the wind-up) that tug. */
    public static final int BREATH_DRAW = 36;
    public static final int[] BREATH_TUGS = {8, 18, 28};
    /** The song: the second ring (phase 2 on) leaves this long after the first; each runs at this speed (blocks a tick). */
    public static final int SONG_GAP = 14;
    private static final double[] SONG_SPEED = {0.50, 0.58, 0.66};
    /** A ring starts this far out from its middle (under the chest) and is half this wide either side of its line. */
    public static final double SONG_R0 = 2.5, SONG_HALF = 0.45;
    /** A ring runs out until it is this far from where it left, or meets something solid. */
    public static final double SONG_MAX = 34;
    /** The charge: how fast it runs (blocks a tick, by phase), and for how long at most; it slows to a stop over this long. */
    private static final double[] CHARGE_SPEED = {0.85, 0.85, 0.95};
    public static final int CHARGE_RUN = 40, CHARGE_SLOW = 8;
    /** The bloom: it pulses at the end of its wind-up and recovers this long. */
    public static final int BLOOM_REST = 20;
    /** Thrown back by a parry, and flinching from a spoiled blow. */
    public static final int RECOIL_TICKS = 20, STALL_TICKS = 20;
    /** Cracked: it crashes for this long, lies open this long (its heart takes triple), and gets up over this long. */
    public static final int CRASH = 12, OPEN = 100, RISE_TICKS = 24;
    /** Dazed after its charge meets a pillar, or the wall of the bowl. */
    public static final int DAZED_PILLAR = 50, DAZED_WALL = 30;
    /** A phase's turn: it rears and sings, the arena darkening round it. */
    public static final int PHASE_TICKS = 60;
    /** Its coming: after it lands it crouches this long, rises over this long, then sings this long. */
    public static final int LAND = 20, LAND_RISE = 24, LAND_SONG = 40;
    public static final int ENTER_TICKS = LAND + LAND_RISE + LAND_SONG;
    /** Its death. */
    public static final int DEATH_TICKS = 60;

    /** How long the turns a blow takes after its wind-up last, by act; the act is over at {@code wind + after}. */
    public static int length(int act, int phase) {
        int w = wind(act, phase);
        return switch (act) {
            case SWEEP -> w + SWEEP_SPAN + SWEEP_REST;
            case STAB -> w + STAB_THRUST + STAB_STUCK + STAB_REST;
            case SLAM -> w + SLAM_FALL + SLAM_LOW + SLAM_REST;
            case BITE -> w + BITE_LUNGE + BITE_REST;
            case TAIL -> w + TAIL_SPAN + TAIL_REST;
            case BREATH -> w + BREATH_DRAW;
            case SONG -> songEnd(phase);
            case CHARGE -> w + CHARGE_RUN + CHARGE_SLOW;
            case BLOOM -> w + BLOOM_REST;
            case RECOIL -> RECOIL_TICKS;
            case STALL -> STALL_TICKS;
            case CRACKED -> CRASH + OPEN;
            case RISE -> RISE_TICKS;
            case DAZED -> DAZED_PILLAR;
            case PHASE -> PHASE_TICKS;
            case ENTER -> ENTER_TICKS;
            case DEATH -> DEATH_TICKS;
            default -> 0;
        };
    }

    /** The tick a blow lands on (its first, for a blow that crosses over several). */
    public static int strikeAt(int act, int phase) {
        int w = wind(act, phase);
        return switch (act) {
            case SWEEP, TAIL, BITE -> w + 1;
            case STAB -> w + STAB_THRUST;
            case SLAM -> w + SLAM_FALL;
            case BREATH -> w + BREATH_TUGS[0];
            default -> w;
        };
    }

    /** True while a blow is still being wound up, so a strong attack spoils it. */
    public static boolean windingUp(int act, int phase, int t) { return blow(act) && t < wind(act, phase); }

    // ------------------------------------------------------------------------------------------------------ the sweep
    /** The sweep's blade turns about a point this far ahead of the Choir's middle, this far out at most. */
    public static final double SWEEP_AHEAD = 1.5, SWEEP_R0 = 1.0, SWEEP_R1 = 6.2, SWEEP_BLADE = 4.2;
    /** It crosses from this far round to one side to as far round to the other (radians). */
    public static final double SWEEP_ARC = Math.toRadians(75);
    /** Its strike reaches this high over the floor, and a little under it. */
    public static final double SWEEP_TOP = 3.2;

    /**
     * Where the sweep's blade is round its turn {@code t} ticks into the act (radians off the aim, toward {@code side}
     * at the start): drawn back to the side through the wind-up, across the front in {@link #SWEEP_SPAN} ticks, then
     * still at the far side.
     */
    public static double sweepAngle(int phase, int side, double t) {
        double w = wind(SWEEP, phase);
        double s = Math.max(0, Math.min(1, (t - w) / SWEEP_SPAN));
        return side * SWEEP_ARC * (1 - 2 * s);
    }

    /** True when the blade, over the tick that ends at {@code tick}, passes the angle {@code a} (radians off the aim). */
    public static boolean sweepCrosses(int phase, int side, int tick, double a) {
        int w = wind(SWEEP, phase);
        if (tick <= w || tick > w + SWEEP_SPAN) return false;
        double from = sweepAngle(phase, side, tick - 1), to = sweepAngle(phase, side, tick);
        double lo = Math.min(from, to) - 0.14, hi = Math.max(from, to) + 0.14;
        return a >= lo && a <= hi;
    }

    // ------------------------------------------------------------------------------------------------------ the stab
    /** A stab's mark is a circle this wide (radius) where the blade comes down, at most this far from its shoulders. */
    public static final double STAB_R = 1.6, STAB_REACH = 7.5;
    /** And it reaches this high up the seats: a player on the second tread is in reach, on the third is not. */
    public static final double STAB_UP = 4.6;

    // ------------------------------------------------------------------------------------------------------ the slam
    /** The slam comes down in a circle this wide, this far ahead of its middle along its aim; the aim holds for the last ticks of the wind-up. */
    public static final double SLAM_R = 3.4, SLAM_AHEAD = 4.0;
    public static final int LOCK = 8;
    /** How much of a slam's circle the disc that fills it has filled, {@code t} ticks into the act: full the tick it lands. */
    public static double slamFill(int phase, double t) {
        double at = strikeAt(SLAM, phase);
        return Math.max(0, Math.min(1, t / at));
    }

    // ------------------------------------------------------------------------------------------------------ the bite
    /** The bite reaches this far ahead of the head along the aim, this wide; the Choir lunges this far behind it. */
    public static final double BITE_REACH = 2.6, BITE_R = 1.25, BITE_LUNGE_BY = 1.8;

    // ------------------------------------------------------------------------------------------------------ the tail
    /** The tail turns about a point this far behind its middle, out to this far. */
    public static final double TAIL_BEHIND = 2.2, TAIL_R0 = 1.0, TAIL_R1 = 6.6;
    /** It crosses from this far round to one side to this far round to the other (radians, off straight behind). */
    public static final double TAIL_FROM = 1.4, TAIL_TO = 1.5;

    /** Where the tail is (radians off straight behind, toward the Choir's left), {@code t} ticks into the act. */
    public static double tailAngle(int phase, int side, double t) {
        double w = wind(TAIL, phase);
        if (t < w) return side * TAIL_FROM * ease(t / w);
        double s = Math.max(0, Math.min(1, (t - w) / TAIL_SPAN));
        return side * (TAIL_FROM - (TAIL_FROM + TAIL_TO) * s);
    }

    public static boolean tailCrosses(int phase, int side, int tick, double a) {
        int w = wind(TAIL, phase);
        if (tick <= w || tick > w + TAIL_SPAN) return false;
        double from = tailAngle(phase, side, tick - 1), to = tailAngle(phase, side, tick);
        double lo = Math.min(from, to) - 0.16, hi = Math.max(from, to) + 0.16;
        return a >= lo && a <= hi;
    }

    // ------------------------------------------------------------------------------------------------------ the breath
    /** It draws in whoever stands in a cone this long and this wide (radians either side) off its head, with nothing solid between. */
    public static final double BREATH_RANGE = 17, BREATH_HALF = Math.toRadians(40);
    /** Each tug: how hard along the floor (blocks a tick, at the near and the far end of the cone) and how much lift. */
    public static final double TUG_NEAR = 0.55, TUG_FAR = 1.05, TUG_LIFT = 0.3;

    public static double tug(double d) {
        double k = Math.max(0, Math.min(1, d / BREATH_RANGE));
        return TUG_NEAR + (TUG_FAR - TUG_NEAR) * k;
    }

    // ------------------------------------------------------------------------------------------------------ the song
    public static int songRings(int phase) { return phase >= 2 ? 2 : 1; }

    public static double songSpeed(int phase) { return SONG_SPEED[ph(phase)]; }

    /** The tick of the act the last ring is spent on. */
    public static int songEnd(int phase) {
        return wind(SONG, phase) + (songRings(phase) - 1) * SONG_GAP + (int) Math.ceil((SONG_MAX - SONG_R0) / songSpeed(phase)) + 2;
    }

    /** How far out ring {@code k} has run {@code t} ticks into the act, or NaN before it leaves or once it is spent. */
    public static double songRadius(int phase, int k, double t) {
        if (k >= songRings(phase)) return Double.NaN;
        double since = t - wind(SONG, phase) - k * SONG_GAP;
        if (since < 0) return Double.NaN;
        double r = SONG_R0 + since * songSpeed(phase);
        return r > SONG_MAX ? Double.NaN : r;
    }

    /** Half the band a ring strikes in: its line, its width, and the ground it covers in a tick so nobody is skipped. */
    public static double songHalf(int phase) { return SONG_HALF + songSpeed(phase) * 0.5; }

    /**
     * Whether a ring {@code r} out strikes a player {@code d} from its middle with their feet {@code up} over the floor
     * and the nearest solid thing in their direction {@code wall} out: it runs along the floor, so a jump clears it,
     * and it stops at whatever solid stands in its way.
     */
    public static boolean songStrikes(int phase, double r, double d, double up, double wall) {
        if (Double.isNaN(r) || d > wall) return false;
        return Math.abs(d - r) <= songHalf(phase) && up < 0.7 && up > -0.6;
    }

    /** What stands in a ring's way is found slice by slice round its middle: this many slices to a turn. */
    public static final int SLICES = 128;

    public static int slice(double dx, double dz) {
        double a = Math.atan2(dz, dx);
        int s = (int) Math.floor(a / (Math.PI * 2) * SLICES);
        return Math.floorMod(s, SLICES);
    }

    public static double sliceAngle(int s) { return (s + 0.5) * Math.PI * 2 / SLICES; }

    // ------------------------------------------------------------------------------------------------------ the charge
    public static double chargeSpeed(int phase) { return CHARGE_SPEED[ph(phase)]; }

    /** It runs down a lane this wide either side of its line; whoever is in front of its chest in it is struck. */
    public static final double CHARGE_HALF = 1.9;

    // ------------------------------------------------------------------------------------------------------ damage
    /** What each blow costs whoever it strikes. */
    public static float damage(int act) {
        return switch (act) {
            case SWEEP -> 12;
            case STAB -> 14;
            case SLAM -> 18;
            case BITE -> 12;
            case TAIL -> 9;
            case SONG -> 8;
            case CHARGE -> 15;
            case BLOOM -> 8;
            default -> 0;
        };
    }

    // ------------------------------------------------------------------------------------------------------ the pose
    /**
     * How the body stands at a moment of an act, as both sides pose it ({@link ChoirFrame}): angles in radians,
     * heights in blocks. The front legs' blades are given as where each one's point should be in the body's own frame
     * (forward, up, left of its middle on the floor) and how far it follows that rather than walking.
     */
    public static final class Pose {
        /** The chest and belly reared up (+) or pitched down (-) about the waist; the whole body lowered. */
        public double rear, crouch;
        /** 0 standing to 1 lying on its keel; and the body rolled about its length. */
        public double collapse, roll;
        /** The neck raised (+) or lowered off its rest; the head tipped up (+); the jaw open; the head turned off the aim. */
        public double neck, head, jaw, look;
        /** The tail swung toward the Choir's left (+) and lifted. */
        public double tail, tailLift;
        /** The crest: how hard it sings (0 to 1: its light and its shiver), and how far back the pipes lean beyond their rest. */
        public double song, lean;
        /** How far the ribs have sprung open (0 to 1). */
        public double ribs;
        /** The blades' edges lit (0 to 1). */
        public double edge;
        /** Per front leg (left, right): how far it follows its point rather than walking, and the point (forward, up, left). */
        public final double[] blade = new double[8];

        public void rest() {
            rear = crouch = collapse = roll = neck = head = jaw = look = tail = tailLift = song = lean = ribs = edge = 0;
            java.util.Arrays.fill(blade, 0);
        }

        public void set(Pose o) {
            rear = o.rear; crouch = o.crouch; collapse = o.collapse; roll = o.roll; neck = o.neck; head = o.head;
            jaw = o.jaw; look = o.look; tail = o.tail; tailLift = o.tailLift; song = o.song; lean = o.lean;
            ribs = o.ribs; edge = o.edge;
            System.arraycopy(o.blade, 0, blade, 0, blade.length);
        }

        /** Eases each channel a share {@code k} of the way toward {@code o}. */
        public void ease(Pose o, double k) {
            rear += (o.rear - rear) * k; crouch += (o.crouch - crouch) * k; collapse += (o.collapse - collapse) * k;
            roll += (o.roll - roll) * k; neck += (o.neck - neck) * k; head += (o.head - head) * k;
            jaw += (o.jaw - jaw) * k; look += (o.look - look) * k; tail += (o.tail - tail) * k;
            tailLift += (o.tailLift - tailLift) * k; song += (o.song - song) * k; lean += (o.lean - lean) * k;
            ribs += (o.ribs - ribs) * k; edge += (o.edge - edge) * k;
            for (int i = 0; i < blade.length; i++) blade[i] += (o.blade[i] - blade[i]) * k;
        }

        /** Between two poses, a share {@code t} of the way from a to b. */
        public void lerp(Pose a, Pose b, double t) {
            set(a);
            ease(b, t);
        }

        void blade(int leg, double w, double f, double u, double l) {
            int i = leg * 4;
            blade[i] = w; blade[i + 1] = f; blade[i + 2] = u; blade[i + 3] = l;
        }
    }

    /**
     * Fills {@code out} with how the body stands {@code t} ticks into an act. {@code side} is the way a blow is struck
     * from (+1 the Choir's left, -1 its right); (mf, mu, ml) is the act's mark in the body's own frame (where a stab
     * comes down), for the blade to reach for.
     */
    public static void pose(Pose out, int act, int phase, int side, double t, double mf, double mu, double ml) {
        out.rest();
        out.song = 0.12;
        int w = wind(act, phase);
        int leg = side > 0 ? 0 : 1;
        switch (act) {
            case SWEEP -> {
                double up = ease(t / Math.max(1, w));
                double s = Math.max(0, Math.min(1, (t - w) / SWEEP_SPAN));
                double back = t < w + SWEEP_SPAN ? 1 : 1 - ease((t - w - SWEEP_SPAN) / 10.0);
                out.rear = 0.14 * up * back;
                out.crouch = 0.15 * up * back;
                out.roll = -side * 0.08 * up * (1 - 2 * s) * back;
                out.look = -side * 0.25 * up * (1 - 2 * s) * back;
                out.edge = t < w ? up : back;
                out.jaw = 0.25 * up * back;
                if (t < w) {
                    out.blade(leg, ease(t / 6.0), 1.6, 3.6 * up + 1.0 * (1 - up), side * (2.7 + 1.6 * up));
                } else {
                    double a = sweepAngle(phase, side, t);
                    double r = SWEEP_BLADE;
                    out.blade(leg, back, SWEEP_AHEAD + r * Math.cos(a), 1.0, r * Math.sin(a));
                }
            }
            case STAB -> {
                double up = ease(t / Math.max(1, w));
                int hit = w + STAB_THRUST, free = hit + STAB_STUCK;
                double back = t < free ? 1 : 1 - ease((t - free) / (double) STAB_REST);
                out.rear = (t < w ? 0.38 * up : t < hit ? 0.38 - 0.3 * (t - w) / STAB_THRUST : 0.08) * back
                        + Math.max(0, mu) * 0.06 * back;
                out.lean = 0.15 * up * back;
                out.edge = t < hit ? up : 0.6 * back;
                out.neck = -0.15 * back * (t >= hit ? 1 : 0);
                double hf = mf * 0.8, hl = ml * 0.8, hu = Math.max(mu, 0) + 4.6;
                if (t < w) out.blade(leg, ease(t / 5.0), hf * up + 3.6 * (1 - up), hu * up + 0.8 * (1 - up), hl * up + side * 2.7 * (1 - up));
                else if (t < hit) {
                    double k = (t - w) / STAB_THRUST;
                    out.blade(leg, 1, hf + (mf - hf) * k, hu + (mu - 0.35 - hu) * k * k, hl + (ml - hl) * k);
                } else out.blade(leg, back, mf, mu - 0.35, ml);
            }
            case SLAM -> {
                double up = ease(t / Math.max(1, w));
                int hit = w + SLAM_FALL, low = hit + SLAM_LOW;
                double back = t < low ? 1 : 1 - ease((t - low) / (double) SLAM_REST);
                if (t < w) {
                    out.rear = 0.78 * up;
                    out.lean = 0.35 * up;
                    out.neck = 0.25 * up;
                    out.jaw = 0.45 * up;
                    out.edge = up;
                    out.song = 0.12 + 0.3 * up;
                    for (int i = 0; i < 2; i++) out.blade(i, ease(t / 6.0), 2.4, 3.0 + 3.6 * up, (i == 0 ? 1 : -1) * 1.9);
                } else if (t < hit) {
                    double k = (t - w) / (double) SLAM_FALL, kk = k * k;
                    out.rear = 0.78 - 0.92 * kk;
                    out.crouch = 0.6 * kk;
                    out.lean = 0.35;
                    out.neck = 0.25 - 0.8 * kk;
                    out.jaw = 0.45;
                    out.edge = 1;
                    for (int i = 0; i < 2; i++) out.blade(i, 1, 2.4 + 1.8 * kk, 6.6 - 6.6 * kk, (i == 0 ? 1 : -1) * (1.9 - 0.4 * kk));
                } else {
                    double lie = t < low ? 1 - 0.3 * (t - hit) / SLAM_LOW : 0.7;
                    out.rear = -0.14 * lie * back;
                    out.crouch = 0.6 * lie * back;
                    out.neck = -0.55 * back;
                    out.head = -0.15 * back;
                    out.jaw = 0.2 * back;
                    out.edge = 0.5 * back;
                    for (int i = 0; i < 2; i++) out.blade(i, back, 4.2, -0.2, (i == 0 ? 1 : -1) * 1.5);
                }
            }
            case BITE -> {
                double up = ease(t / Math.max(1, w));
                int done = w + BITE_LUNGE;
                double back = t < done ? 1 : 1 - ease((t - done) / (double) BITE_REST);
                if (t < w) {
                    out.neck = 0.3 * up;
                    out.head = 0.25 * up;
                    out.jaw = 0.85 * up;
                    out.crouch = 0.3 * up;
                    out.rear = -0.06 * up;
                } else if (t < done) {
                    double k = (t - w) / (double) BITE_LUNGE;
                    out.neck = 0.3 - 0.75 * k;
                    out.head = 0.25 - 0.35 * k;
                    out.jaw = 0.85 * (1 - k * k);
                    out.crouch = 0.3 - 0.15 * k;
                    out.rear = -0.06 - 0.06 * k;
                } else {
                    out.neck = -0.45 * back;
                    out.head = -0.1 * back;
                    out.crouch = 0.15 * back;
                    out.rear = -0.12 * back;
                }
            }
            case TAIL -> {
                double a = tailAngle(phase, side, t);
                int done = w + TAIL_SPAN;
                double back = t < done ? 1 : 1 - ease((t - done) / (double) TAIL_REST);
                out.tail = a * back;
                out.tailLift = 0.35 * Math.min(1, t / 6.0) * back;
                out.crouch = 0.2 * Math.min(1, t / 8.0) * back;
                out.roll = side * 0.1 * Math.min(1, t / 8.0) * back;
                out.look = side * 0.5 * Math.min(1, t / 8.0) * back;
            }
            case BREATH -> {
                double up = ease(t / Math.max(1, w));
                double end = length(BREATH, phase);
                double back = t < end - 8 ? 1 : 1 - ease((t - end + 8) / 8.0);
                out.neck = -0.18 * up * back;
                out.head = 0.1 * up * back;
                out.jaw = 1.0 * up * back;
                out.crouch = 0.2 * up * back;
                out.rear = 0.08 * up * back;
                out.lean = -0.12 * up * back;
                double draw = t < w ? 0 : 0.5 + 0.12 * Math.sin((t - w) * 0.9);
                out.song = 0.12 + Math.max(0.35 * up, draw) * back;
            }
            case SONG -> {
                double up = ease(t / Math.max(1, w));
                double end = length(SONG, phase);
                double back = t < end - 10 ? 1 : 1 - ease((t - end + 10) / 10.0);
                double flare = 0;
                for (int k = 0; k < songRings(phase); k++) {
                    double since = t - w - k * SONG_GAP;
                    if (since >= 0) flare = Math.max(flare, 1 - since / 10.0);
                }
                out.song = (0.12 + 0.68 * up + 0.2 * Math.max(0, flare)) * back;
                out.lean = -0.22 * up * back;
                out.rear = (0.22 * up + 0.08 * Math.max(0, flare)) * back;
                out.neck = 0.35 * up * back;
                out.head = 0.3 * up * back;
                out.jaw = 0.55 * up * back;
            }
            case CHARGE -> {
                double up = ease(t / Math.max(1, w));
                out.neck = -0.5 * up;
                out.head = 0.18 * up;
                out.lean = 0.42 * up;
                out.crouch = 0.32 * up;
                out.rear = -0.1 * up;
                out.jaw = 0.3 * up;
                out.edge = 0.4 * up;
                if (t < w) out.roll = 0.04 * Math.sin(t * 1.3) * up;
            }
            case BLOOM -> {
                double up = ease(t / Math.max(1, w));
                double back = t < w ? 1 : 1 - ease((t - w) / (double) BLOOM_REST);
                double plant = t < w - 6 ? 0 : Math.min(1, (t - w + 6) / 3.0);
                out.rear = (0.45 * up * (1 - plant) + 0.05) * back;
                out.crouch = 0.35 * plant * back;
                out.song = (0.12 + 0.6 * up + 0.28 * (t >= w ? Math.max(0, 1 - (t - w) / 8.0) : 0)) * back;
                out.neck = 0.3 * up * back;
                out.jaw = 0.6 * up * back;
                out.edge = up * back;
                for (int i = 0; i < 2; i++) {
                    double s = i == 0 ? 1 : -1;
                    out.blade(i, Math.min(1, t / 6.0) * back, 2.6 + 0.9 * plant, 5.2 * (1 - plant) - 0.3 * plant, s * 1.7);
                }
            }
            case RECOIL -> {
                double k = Math.min(1, t / (double) RECOIL_TICKS);
                double shake = Math.sin(t * 1.4) * (1 - k);
                out.rear = 0.32 * (1 - ease(k));
                out.roll = 0.12 * shake;
                out.look = 0.35 * shake;
                out.neck = 0.25 * (1 - k);
                out.jaw = 0.5 * (1 - k);
                out.blade(leg, 1 - ease(k), 1.2, 3.2 * (1 - k) + 0.5, side * 3.0);
            }
            case STALL -> {
                double k = Math.min(1, t / (double) STALL_TICKS);
                double shake = Math.sin(t * 1.9) * (1 - k);
                out.crouch = 0.3 * (1 - ease(k));
                out.neck = -0.3 * (1 - k);
                out.look = 0.3 * shake;
                out.roll = 0.06 * shake;
                out.song = 0.12 + 0.3 * Math.abs(shake);
            }
            case CRACKED -> {
                double fall = ease(Math.min(1, t / (double) CRASH));
                double spring = ease(Math.max(0, Math.min(1, (t - 6) / 10.0)));
                out.collapse = fall;
                out.ribs = spring;
                out.neck = -0.55 * fall;
                out.head = -0.1 * fall;
                out.jaw = 0.35 * fall;
                out.lean = 0.55 * fall;
                out.roll = 0.07 * fall;
                out.tail = 0.25 * fall;
                out.song = 0.05;
            }
            case RISE -> {
                double k = ease(Math.min(1, t / (double) RISE_TICKS));
                double shut = ease(Math.min(1, t / 10.0));
                out.collapse = 1 - k;
                out.ribs = 1 - shut;
                out.neck = -0.55 * (1 - k);
                out.jaw = 0.35 * (1 - k);
                out.lean = 0.55 * (1 - k);
                out.roll = 0.07 * (1 - k);
                out.tail = 0.25 * (1 - k);
            }
            case DAZED -> {
                double in = ease(Math.min(1, t / 6.0));
                out.neck = -0.45 * in;
                out.head = -0.2 * in;
                out.crouch = 0.28 * in;
                out.look = 0.35 * Math.sin(t * 0.35) * in;
                out.roll = 0.09 * Math.sin(t * 0.35 + 1) * in;
                out.lean = 0.3 * in;
                out.jaw = 0.3 * in;
                out.song = 0.06;
            }
            case PHASE -> {
                double up = ease(Math.min(1, t / 14.0)), down = t < PHASE_TICKS - 14 ? 1 : 1 - ease((t - PHASE_TICKS + 14) / 14.0);
                out.rear = 0.55 * up * down;
                out.neck = 0.45 * up * down;
                out.head = 0.4 * up * down;
                out.jaw = 0.9 * up * down;
                out.lean = -0.3 * up * down;
                out.song = (0.12 + 0.88 * up) * down;
                for (int i = 0; i < 2; i++) out.blade(i, up * down, 2.2, 4.4, (i == 0 ? 1 : -1) * 2.8);
            }
            case FALL -> {
                // in the air on its way down: the legs drawn in under it, the crest flat
                out.lean = 0.5;
                out.neck = -0.2;
                for (int i = 0; i < 2; i++) out.blade(i, 1, 2.2, 0.4, (i == 0 ? 1 : -1) * 1.6);
            }
            case ENTER -> {
                if (t < LAND) {
                    double k = t / (double) LAND;
                    out.crouch = 1.1 * (1 - 0.4 * ease(k));
                    out.lean = 0.5 * (1 - k);
                    out.neck = -0.4;
                } else if (t < LAND + LAND_RISE) {
                    double k = ease((t - LAND) / (double) LAND_RISE);
                    out.crouch = 0.66 * (1 - k);
                    out.neck = -0.4 * (1 - k);
                } else {
                    double s = (t - LAND - LAND_RISE) / (double) LAND_SONG;
                    double up = Math.sin(Math.PI * Math.min(1, s));
                    out.rear = 0.35 * up;
                    out.neck = 0.4 * up;
                    out.head = 0.35 * up;
                    out.jaw = 0.8 * up;
                    out.lean = -0.25 * up;
                    out.song = 0.12 + 0.88 * up;
                }
            }
            case DEATH -> {
                double fall = ease(Math.min(1, t / 20.0));
                out.collapse = fall;
                out.ribs = ease(Math.max(0, Math.min(1, (t - 10) / 16.0)));
                out.neck = -0.7 * fall;
                out.head = -0.2 * fall;
                out.jaw = 0.6 * fall;
                out.lean = 0.7 * fall;
                out.roll = 0.16 * fall;
                out.tail = -0.4 * fall;
                out.song = t < 30 ? 0.12 + 0.88 * Math.sin(Math.PI * t / 30.0) : 0;
            }
            default -> { }
        }
    }

    /** Smoothstep on [0, 1]. */
    public static double ease(double x) {
        if (x <= 0) return 0;
        if (x >= 1) return 1;
        return x * x * (3 - 2 * x);
    }
}
