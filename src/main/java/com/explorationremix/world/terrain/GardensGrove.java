package com.explorationremix.world.terrain;

import java.util.List;

/**
 * A Blacklight Grove of the Deep Gardens as a small biome of its own (0.48.3; Taran, 2026-12-29: "Can you fit blacklight cap
 * biomes into the top layer instead? Or maybe the middle layer too if it fits nicely there. Just away from vents."): a piece
 * of the caves of one storey, some 40 to 60 blocks across, where the Blacklight Caps have the dark to themselves. Each cell
 * of {@link #CELL} blocks has one at most, on the most open ground it finds: in the Seep Beds and, further apart, in the
 * Chimney Halls. The Vent Domes have none. It is one room under a vault of its own ({@link #vault}), with none of the
 * pillars the low sheets stand on and no shaft through its roof or its floor ({@link #lid}).
 *
 * <p>Its edge is plain to see. The neon of the gardens beside it gives out some blocks short of it ({@link #CLEAR}), bare
 * rock lies between, and the caps start at the line. No vent stands in it or within {@link #VENTS_OFF} blocks of it
 * (GardensField.ventsNear).
 *
 * <p><b>Starlit Seeps</b> ({@link #seep}, 0.48.4; Taran, 2026-12-29: "Can you please re-add starlit seeps") are the same kind
 * of place in the lower two bands: a room of some 50 to 70 blocks with a clean edge and no vent near, dark but for the
 * glowworms all over its ceiling and the oil under them. Its floor is a basin ({@link #level}): one level, so that the oil
 * lies in it as one broad pool that mirrors the whole sky, with a few low islands and a shore. (0.48.2's were lands that ran
 * over into the gardens beside them, with pools as small as the rough floor allowed.) They keep off the groves and
 * the Pitchblende Hollows, whose places they do not change.
 *
 * <p>Where it lies is a pure function of the seed and reads only the plan's noise, no vent decisions, as the place of a
 * {@link GardensHollow} does, so the biomes and the vents can ask for it before any block is made. What grows in it is
 * {@link GardensGroves}'.
 */
public final class GardensGrove {
    /** The bands that have them, as the biomes count them, and the ground each grove of one has to itself. */
    static final int DOMES = 0, HALLS = 1, BEDS = 2;
    static final int[] CELL = {0, 192, 152};
    /** The same for the Starlit Seeps: the lower two bands. */
    static final int[] SEEP_CELL = {184, 168, 0};
    /** The half of a grove's length, and its breadth as a share of that. */
    static final double R_MIN = 21, R_MAX = 28, SLIM_MIN = 0.78, SLIM_MAX = 0.96, SEEP_MIN = 25, SEEP_MAX = 34;
    /**
     * How far outside its edge (blocks) the neon still leaves the rock bare, where it has all of its light back, and how far
     * off the nearest vent's foot stands.
     */
    static final double CLEAR = 4, NEON_BACK = 12, VENTS_OFF = 14;
    /** How high its vault stands over the floor at least, by band, and the rock it leaves under the storey over it. */
    static final double[] VAULT = {0, 13, 15}, SEEP_VAULT = {17, 14, 0};
    static final double VAULT_ROCK = 6, LID = 10;
    /** The least height there has to be for a cave over the whole of its ground, under the next storey or the layer's lid, by band. */
    private static final double[] HEADROOM = {0, 18, 12}, SEEP_HEADROOM = {24, 16, 0};
    /** The rock a seep leaves under the storey over it, and the most its ground may rise and fall before it is levelled. */
    private static final double SEEP_ROCK = 7, SEEP_STEEP = 10;
    /** How much more rock lies over the caves under a seep, whose bed is cut into its storey's floor. */
    private static final double BED_ROCK = 3;
    /** A basin: where its shore starts to rise to the ground round it (of the way out), how high its islands stand over the oil's bed. */
    static final double SHORE = 0.74, ISLE = 2.2;
    /** How far from its edge the wander of its line can take it, as a share of its size. */
    private static final double WANDER = 1.2;
    /** How many places in a cell are tried and how many points of each; the least share of them that has to be open cave, and how high on average. */
    private static final int TRIES = 48, POINTS = 24;
    private static final double OPEN = 0.66, SEEP_OPEN = 0.45, ROOM = 7.5;

    /** Whether it is a Starlit Seep; else a Blacklight Grove. */
    final boolean seep;
    final int band, k;
    final double x, z, rx, rz, cos, sin;
    /** The row of its storey's floor at its middle. */
    final double row;
    /** The share of it that is open cave, by the plan's noise. */
    final double open;
    final long hash;
    private final Perlin edge, rough;

    private GardensGrove(boolean seep, int band, int k, double x, double z, double rx, double rz, double turn, double row, double open, long hash) {
        this.seep = seep;
        this.band = band;
        this.k = k;
        this.x = x;
        this.z = z;
        this.rx = rx;
        this.rz = rz;
        cos = Math.cos(turn);
        sin = Math.sin(turn);
        this.row = row;
        this.open = open;
        this.hash = hash;
        edge = new Perlin(Hashing.mix(hash, 71, 0, 0));
        rough = new Perlin(Hashing.mix(hash, 72, 0, 0));
    }

    // ------------------------------------------------------------------------------------------------ where they lie
    /** The ground each place of a kind has to itself in a band; 0 where the band has none. */
    static int cell(boolean seep, int band) { return (seep ? SEEP_CELL : CELL)[band]; }

    /** The grove, or the seep, of a cell of a band, or null where none fits. */
    static GardensGrove of(GardensPlan p, boolean seep, int band, int cx, int cz) {
        long seed = Hashing.mix(p.seed, (seep ? 0x5365657073L : 0x47726F7665L) + band, cx, cz);
        int cell = cell(seep, band);
        double headroom = (seep ? SEEP_HEADROOM : HEADROOM)[band], vault = (seep ? SEEP_VAULT : VAULT)[band], rock = seep ? SEEP_ROCK : VAULT_ROCK;
        GardensPlan.Col c = new GardensPlan.Col();
        GardensGrove best = null;
        double least = 1e9;
        for (int i = 0; i < TRIES; i++) {
            long h = Hashing.mix(seed, i, 0, 0);
            double rx = seep ? r(h, 1, SEEP_MIN, SEEP_MAX) : r(h, 1, R_MIN, R_MAX), rz = rx * r(h, 2, SLIM_MIN, SLIM_MAX), turn = r(h, 3, 0, Math.PI), R = rx * WANDER;
            double x = cx * cell + r(h, 4, R, cell - R), z = cz * cell + r(h, 5, R, cell - R), cos = Math.cos(turn), sin = Math.sin(turn);
            // the ways into the layer keep their ground, the ring of rock round each and all, and so do the vents that lead out
            if (!p.gates.near(x, z, R + GardensStoreys.GW_PLUG_OUT + 8).isEmpty() || band != BEDS && deepBy(p, x, z, R)) continue;
            if (seep && !clear(p, x, z, R)) continue;
            for (int k = band == BEDS ? 3 : 0; k < GardensPlan.K; k++) {
                p.column(at(x), at(z), c, 0, true, true);
                if (band(c, k) != band || band != BEDS && ventsBy(p, k, x, z, R)) continue;
                List<GardensPlan.Dome> domes = band == DOMES ? p.domesNear(k, x - R, z - R, x + R, z + R, 0) : List.of();
                double lo = 1e9, hi = -1e9, row = c.f[k], mean = 0, tall = 0, heat = 0;
                boolean low = false;
                int in = 0, own = 0;
                for (int q = 0; q < POINTS && own >= q - 2 && !low; q++) {
                    double a = q * 2.399963, e = Math.sqrt((q + 0.5) / POINTS), u = Math.cos(a) * e * rx, v = Math.sin(a) * e * rz;
                    int px = at(x + u * cos - v * sin), pz = at(z + u * sin + v * cos);
                    p.column(px, pz, c, 1 << k, band != BEDS, band != BEDS);
                    mean += c.f[k] / POINTS;
                    lo = Math.min(lo, c.f[k]);
                    hi = Math.max(hi, c.f[k]);
                    double over = k == GardensPlan.K - 1 ? c.cap6 - c.f[k] : c.f[k + 1] - c.f[k] - rock;
                    low = over < headroom;
                    heat += c.hl / POINTS;
                    if (band(c, k) == band) own++;
                    double room = band != BEDS ? c.m0[k] > 0f ? 10 + 20 * c.m0[k] : c.td[k] < c.tw[k] ? 4 : 0 : bed(c, k);
                    for (GardensPlan.Dome d : domes) if (Math.hypot(d.x() - px, d.z() - pz) < 0.8 * d.r()) room = Math.max(room, 16);
                    if (room > 0) in++;
                    tall += Math.max(room, Math.min(vault * Math.pow(1 - e * e, 0.6), over)) / POINTS;
                }
                double open = in / (double) POINTS;
                if (low || hi - lo > (seep ? SEEP_STEEP : 9) || own < POINTS - 2 || open < (seep ? SEEP_OPEN : OPEN) || tall < ROOM) continue;
                // the most open and the highest ground, and in the halls the coolest, where fewer vents have to make way for it
                double bad = 10 * (1 - open) + (seep ? 0.6 : 0.2) * (hi - lo) - 0.3 * Math.min(18, tall) + (band != BEDS ? 4 * heat : 0);
                if (bad >= least) continue;
                least = bad;
                best = new GardensGrove(seep, band, k, x, z, rx, rz, turn, seep ? Math.floor(mean - 0.5) + 0.5 : row, open, h);
            }
        }
        return best;
    }

    /** Whether a seep's ground lies well clear of every grove and every Pitchblende Hollow, on any storey. */
    private static boolean clear(GardensPlan p, double x, double z, double R) {
        if (p.hollows != null && p.hollows.at(x, z, R + NEON_BACK)) return false;
        for (GardensGrove g : p.grovesNear(false, x, z, x, z, R + NEON_BACK)) if (Math.hypot(g.x - x, g.z - z) < g.R() + R + NEON_BACK) return false;
        return true;
    }

    /** Whether one of the vent halls, where the stacks of vents stand, comes near a grove on storey k. */
    private static boolean ventsBy(GardensPlan p, int k, double x, double z, double R) {
        double reach = R + GardensPlan.RV0;
        for (GardensPlan.VHall v : p.vhallsNear(k, x, z, x, z, reach)) if (Math.hypot(v.x() - x, v.z() - z) < reach) return true;
        return false;
    }

    /** Whether a vent that leads down out of the layer stands near, under a dome of its own. */
    private static boolean deepBy(GardensPlan p, double x, double z, double R) {
        double reach = R + GardensPlan.RD_MIN + GardensPlan.RD_SPAN + 6;
        for (GardensPlan.DeepSite d : p.deepSitesNear(x, z, x, z, reach)) if (Math.hypot(d.x() - x, d.z() - z) < reach) return true;
        return false;
    }

    /** The band storey k gives its rows at a column whose frame is worked out, as {@link GardensStoreys#dominant} has it. */
    private static int band(GardensPlan.Col c, int k) {
        int best = c.wh[k] > c.wd[k] ? 1 : 0;
        return c.wb[k] > Math.max(c.wd[k], c.wh[k]) ? 2 : best;
    }

    /** About how high storey k's bed stands at a column whose noise is worked out, away from its walls; 0 in the rock. */
    private static double bed(GardensPlan.Col c, int k) {
        if (!(c.mb[k] > 0f && (c.pil[k] < 0.42f || c.col[k] > 0.35f))) return c.td[k] < c.tw[k] ? 4 : 0;
        double gap = k == GardensPlan.K - 1 ? 0 : Math.max(0, c.f[k + 1] - c.f[k]);
        return Math.max(c.hn[k], Math.min(30, c.col[k] * (gap + 0.6 * c.hn[k])));
    }

    private static int at(double v) { return (int) Math.floor(v); }

    private static double r(long h, int n, double lo, double hi) { return Hashing.range(Hashing.mix(h, n, 0, 0), lo, hi); }

    // ------------------------------------------------------------------------------------------------ its shape
    /** How far from its middle anything of it can lie, its wandering line and all. */
    double R() { return rx * WANDER; }

    /** 0 in the middle, 1 at the edge, whose line wanders. */
    private double e(double px, double pz) {
        double dx = px + 0.5 - x, dz = pz + 0.5 - z, u = (dx * cos + dz * sin) / rx, v = (-dx * sin + dz * cos) / rz, q = Math.sqrt(u * u + v * v);
        return q * (1 + 0.15 * edge.fbm2(px / 16.0, pz / 16.0, 2) + 0.05 * edge.noise2(px / 5.0 + 90, pz / 5.0));
    }

    /** How many blocks outside its edge a column lies, negative inside, whichever storey is asked about (99: far off). */
    public double out(double px, double pz) {
        double far = R() + 40;
        return Math.abs(px - x) > far || Math.abs(pz - z) > far ? 99 : (e(px, pz) - 1) * rz;
    }

    /**
     * How high its storey's cave stands at least at a column: a vault over the whole of it, down to nothing at the edge,
     * whatever rock the storey's own noise leaves there (the sheets of the Seep Beds are too low for a giant, and full of
     * pillars). {@code gap}: how far over this floor the next storey's lies.
     */
    float vault(int px, int pz, float gap) {
        if (Math.abs(px - x) > R() || Math.abs(pz - z) > R()) return 0;
        double e = e(px, pz);
        if (e >= 1) return 0;
        double h = seep ? SEEP_VAULT[band] * Math.pow(1 - e * e, 0.42) * (1 + 0.3 * rough.fbm2(px / 13.0, pz / 13.0, 3))
                : VAULT[band] * Math.pow(1 - e * e, 0.6) * (1 + 0.16 * rough.fbm2(px / 9.0, pz / 9.0, 2));
        return (float) Math.max(0, Math.min(h, gap - (seep ? SEEP_ROCK : VAULT_ROCK)));
    }

    /**
     * The floor of a seep at a column whose storey's own floor is {@code own}: the bed of its oil at {@link #row}, level but
     * for a few islands, up to the ground round it over the last quarter of the way out. {@code own} for a grove.
     */
    float level(int px, int pz, float own) {
        if (!seep || Math.abs(px - x) > R() || Math.abs(pz - z) > R()) return own;
        double e = e(px, pz);
        if (e >= 1) return own;
        double isle = 6.5 * (rough.fbm2(px / 15.0 + 40, pz / 15.0, 2) - 0.17), bed = row + Math.max(0, Math.min(ISLE, isle));
        double t = (e - SHORE) / (1 - SHORE);
        return t <= 0 ? (float) bed : (float) (bed + (own - bed) * t * t * (3 - 2 * t));
    }

    /** Whether the oil of a seep covers a column whose floor is {@code floor}. */
    boolean wet(int px, int pz, float floor) { return seep && floor < row + 0.4 && out(px, pz) < 0; }

    /**
     * How far over the rock it leaves under the storey above ({@link #VAULT_ROCK}) a cave of its storey, or of the one
     * under it, may rise at a column: not at all in it, more and more in the {@link #LID} blocks round it. So no shaft
     * joins its room to the caves over and under it, whose rubble would fill it. 99 away from it.
     */
    float lid(int px, int pz) {
        double out = out(px, pz);
        return out >= LID ? 99f : (float) (3 * Math.max(0, out) - (seep ? BED_ROCK : 0));
    }

    @Override
    public String toString() {
        return String.format(java.util.Locale.ROOT, (seep ? "Starlit Seep" : "Blacklight Grove") + " at %.0f %.0f, storey %d (%s), %.0f by %.0f, floor about row %.0f, %.0f %% open",
                x, z, k, band == BEDS ? "Seep Beds" : band == HALLS ? "Chimney Halls" : "Vent Domes", 2 * rx, 2 * rz, row, 100 * open);
    }
}
