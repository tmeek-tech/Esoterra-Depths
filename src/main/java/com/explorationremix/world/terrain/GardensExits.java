package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static com.explorationremix.world.terrain.GardensNoise.n2;
import static com.explorationremix.world.terrain.GardensNoise.n3;
import static com.explorationremix.world.terrain.GardensNoise.ramp;
import static com.explorationremix.world.terrain.GardensVents.DS;
import static com.explorationremix.world.terrain.GardensVents.n1;

/**
 * Where a deep vent's throat comes out into the Wasteland's top tunnels (Deep Gardens round 2: the preview's exits.py
 * under the rule it settled on, "ring or outlet, risk 9"), searched against the Wasteland as the game makes it, so a
 * throat always meets a real tunnel. It reads only the seed and the site, so every chunk sees the same answer.
 *
 * <p>For each exit row g from Y -501 down to Y -541 (layer rows -21..-61; Y -549..-589 before round 3 raised the
 * layer's bottom by 48), the throat's table is built down to g with a level run of a whole turn, and g is taken when:
 * <ol>
 *   <li>no throat air on the way down (before the level run) touches the Wasteland's air;</li>
 *   <li>the level run's first touch lies on a run of at least 3 one-block samples of its outer side where the
 *   Wasteland has air at g..g+2 over rock (a floor within a block of g); or, when the ring meets no tunnel so, the
 *   outlet that unwinds from the ring (Taran's "Make them wander": an S of at most 36 blocks, leaving every 2 blocks
 *   along the level run) meets one so;</li>
 *   <li>no lava lies within 6 blocks of the touch;</li>
 *   <li>the junction walks: no spot of the level run or outlet has a walk-off drop of 2 or more beside it, and at
 *   least 9 rows of rock lie between it and the turn above.</li>
 * </ol>
 * The highest g wins. A site with none becomes an ordinary live vent ({@link GardensSites#deepVent}).
 *
 * <p>Coordinates: block x and z are the world's; the vent's centre and the curves are in the table's frame (the world
 * less {@link GardensVents#ox}); rows are the layer's (0 = its bottom row), slab index e = row + {@link #E_OFF}.
 */
final class GardensExits implements GardensField.Exits {
    /** The Wasteland slab searched: layer rows -72..-17 (Y -552..-497); slab index e = row + E_OFF. */
    static final int E_OFF = 72, SLAB = 56, SLAB_TOP = -17;
    /** The exit rows tried (layer rows, top down) and the floor samples a run needs. */
    static final int G_HI = -21, G_LO = -61, NEED = 3;
    /** The unwinding outlet: its longest reach before the first touch, its step, meander, unwinding and S-bend. */
    static final double OUT_MAX = 36.0, OUT_STEP = 0.25, OUT_BEND = 0.10, OUT_BEND_L = 11.0, OUT_UNWIND = 8.0, OUT_ARC = 0.032;
    /** The least rock between the junction and the turn above it. */
    static final int MIN_GAP = 9;
    private static final int[][] DIRS = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};

    /** The Wasteland's own blocks, with no throat carved: a view for one search. */
    interface Waste {
        /** A view for one search on one thread (it may keep what it reads). */
        View open();

        interface View {
            /** Column (x, z) over the slab's rows: 0 air, 1 rock, 2 lava, index e = row + E_OFF. */
            void column(int x, int z, byte[] out);
        }
    }

    private final GardensVents gv;
    private final Waste waste;

    GardensExits(GardensVents gv, Waste waste) {
        this.gv = gv;
        this.waste = waste;
    }

    /** A deep vent as the search reads it: centre (table frame), top row, ring radius, start angle, hand, noise. */
    record Site(double cx, double cz, double ys, double Rh, double phiP, double d, int[] p) {
        static Site of(GardensVents gv, GardensVents.Vent v) {
            return new Site(v.cx, v.cz, v.t[6], v.t[36], v.t[35], v.t[34], gv.throatPerm(v.site));
        }

        /** The throat's table down to row g with a level run of levelLen (exits.table_for). */
        double[][] table(int g, double levelLen) {
            return GardensVents.throatTable(p, ys, g, Rh, DS, levelLen, phiP, d);
        }
    }

    // ================================================================================================ the slab

    /** One search's view of the slab: columns read on first use, as bit masks over e (air, lava, rock, touch). */
    private final class Slab {
        private final Waste.View view = waste.open();
        private final Map<Long, long[]> cols = new HashMap<>();
        private final byte[] buf = new byte[SLAB];

        long[] col(int x, int z) {
            // mixed: packed alone, neighbouring columns shared buckets (x ^ z) and the lookups walked trees (0.39.5)
            long k = GardensPlan.mix64(((long) x << 32) | (z & 0xFFFFFFFFL));
            long[] c = cols.get(k);
            if (c == null) {
                view.column(x, z, buf);
                long air = 0, lava = 0;
                for (int e = 0; e < SLAB; e++) {
                    if (buf[e] == 0) air |= 1L << e;
                    else if (buf[e] == 2) lava |= 1L << e;
                }
                c = new long[]{air, lava, -1L};
                cols.put(k, c);
            }
            return c;
        }

        boolean air(int x, int e, int z) { return (col(x, z)[0] >>> e & 1) != 0; }

        /** Rock (not lava) at slab index e. */
        boolean rock(int x, int e, int z) {
            long[] c = col(x, z);
            return ((c[0] | c[1]) >>> e & 1) == 0;
        }

        /**
         * Which slab indices of a column hold a block that is the Wasteland's air or face-touches it (bit e), plus bit
         * 56 for the row just over the slab, which touches the slab's top row.
         */
        long touch(int x, int z) {
            long[] c = col(x, z);
            if (c[2] == -1L) {
                long a = c[0];
                long t = a | (a << 1) | (a >>> 1) | col(x + 1, z)[0] | col(x - 1, z)[0] | col(x, z + 1)[0] | col(x, z - 1)[0];
                c[2] = t & ((1L << (SLAB + 1)) - 1);
            }
            return c[2];
        }

        boolean touches(int x, int y, int z) {
            int e = y + E_OFF;
            return e >= 0 && e <= SLAB && (touch(x, z) >>> e & 1) != 0;
        }

        /** exits._sample_ok: Wasteland air at g'..g'+2 over rock at g'-1, for some g' within 1 of g. */
        boolean sampleOk(int x, int z, int g) {
            for (int gg : new int[]{g, g + 1, g - 1}) {
                int e = gg + E_OFF;
                if (e - 1 < 0 || e + 2 >= SLAB) continue;
                if (rock(x, e - 1, z) && air(x, e, z) && air(x, e + 1, z) && air(x, e + 2, z)) return true;
            }
            return false;
        }

        /** exits._lava_near: lava within 6 blocks (a cube) of a block. */
        boolean lavaNear(int x, int y, int z) {
            int e = y + E_OFF, lo = Math.max(0, e - 6), hi = Math.min(SLAB - 1, e + 6);
            if (lo > hi) return false;
            long rows = ((1L << (hi - lo + 1)) - 1) << lo;
            for (int xx = x - 6; xx <= x + 6; xx++)
                for (int zz = z - 6; zz <= z + 6; zz++) if ((col(xx, zz)[1] & rows) != 0) return true;
            return false;
        }

        /** The box's solid (walking) rule: slab rock or lava, and all rock over the slab (the band). */
        boolean solidRaw(int x, int e, int z) { return e < 0 || e >= SLAB || !air(x, e, z); }
    }

    /** The touch the search found first: how many, the least table (or curve) index, and that block. */
    private static final class Hit {
        int n, minI = Integer.MAX_VALUE, x, y, z;

        void add(int i, int x, int y, int z) {
            n++;
            if (i < minI) {
                minI = i;
                this.x = x;
                this.y = y;
                this.z = z;
            }
        }
    }

    // ================================================================================================ the search

    /**
     * The search, and when it finds nothing the winding tunnel ({@link #route}); with {@code routes} off (the preview's
     * checks) only the search, as before 0.30.2.
     */
    @Override
    public GardensField.Exit find(GardensPlan.DeepSite d, GardensVents.Vent v) {
        Site s = Site.of(gv, v);
        Slab w = new Slab();
        GardensField.Exit e = search(w, s);
        return e != null || !routes ? e : route(w, s);
    }

    /** Whether a throat whose search finds nothing takes a winding tunnel (0.30.2); off for the preview's own checks. */
    volatile boolean routes = true;

    /** exits.search: the highest exit row that passes, with its level run and outlet, or null. */
    GardensField.Exit search(Site s) { return search(new Slab(), s); }

    private GardensField.Exit search(Slab w, Site s) {
        double turn = 2 * Math.PI * s.Rh;
        for (int g = G_HI; g >= G_LO; g--) {
            double[][] tab = s.table(g, turn);
            int iLevel = -1;
            for (int i = 0; i < tab.length; i++)
                if (tab[i][0] <= g + 1e-6) {
                    iLevel = i;
                    break;
                }
            if (iLevel < 0) continue;
            Hit c = contacts(w, s, tab);
            // a breach on the way down stays a breach for every lower g (their tables share the same descent)
            if (c.n > 0 && c.minI < iLevel) return null;
            GardensField.Exit e = c.n > 0 ? tryRing(w, s, tab, g, iLevel, c) : null;
            if (e == null) e = tryOutlets(w, s, tab, g, iLevel, c);
            if (e != null) return e;
        }
        return null;
    }

    /**
     * exits._contacts over the slab's rows: every throat block that is the Wasteland's air or face-touches it, as the
     * least table index and the first such block in x, z, y order. Only blocks near the table's centre line can be
     * throat, and only blocks next to air can touch it, so only those are tried.
     */
    private Hit contacts(Slab w, Site s, double[][] tab) {
        Hit h = new Hit();
        double rh = tab[0][1];
        // the marks reach the lumpy ring (1.35 rh), the drift and the tube's half width with its 3 of slack (6.85)
        int r = (int) Math.max(rh + 13 + GardensVents.DRIFT_MAX + 1, 1.35 * rh + GardensVents.DRIFT_MAX + 6.85 + 2);
        int bx0 = (int) Math.floor(s.cx) - r, bz0 = (int) Math.floor(s.cz) - r;
        int nx = 2 * r + 1, nz = 2 * r + 1;
        long[] mask = new long[nx * nz];
        for (int i = 0; i < tab.length; i++) {
            int yb = (int) Math.floor(tab[i][0] + 0.5);
            int lo = Math.max(yb, -E_OFF), hi = Math.min(yb + 9, SLAB_TOP);
            if (lo > hi) continue;
            long bits = ((1L << (hi - lo + 1)) - 1) << (lo + E_OFF);
            double psi = s.phiP + s.d * (i * DS) / rh;
            double px = s.cx + tab[i][4] + tab[i][1] * Math.cos(psi), pz = s.cz + tab[i][5] + tab[i][1] * Math.sin(psi);
            mark(mask, bx0, bz0, nx, nz, px, pz, tab[i][2] / 2 + 3.0, bits);
        }
        for (int a = 0; a < nx; a++)
            for (int c = 0; c < nz; c++) {
                long m = mask[a * nz + c];
                if (m == 0) continue;
                int x = bx0 + a + gv.ox, z = bz0 + c + gv.oz;
                m &= w.touch(x, z);
                while (m != 0) {
                    int e = Long.numberOfTrailingZeros(m);
                    m &= m - 1;
                    int y = e - E_OFF;
                    long t = gv.tubeHit(tab, s.cx, s.cz, s.phiP, s.d, rh, x, y, z);
                    if (t >= 0) h.add((int) (t >> 16), x, y, z);
                }
            }
        return h;
    }

    /** Sets bits on every column of the box whose middle lies within r of (px, pz) (the table's frame). */
    private static void mark(long[] mask, int bx0, int bz0, int nx, int nz, double px, double pz, double r, long bits) {
        int a0 = Math.max(0, (int) Math.floor(px - r) - bx0), a1 = Math.min(nx - 1, (int) Math.floor(px + r) - bx0);
        int c0 = Math.max(0, (int) Math.floor(pz - r) - bz0), c1 = Math.min(nz - 1, (int) Math.floor(pz + r) - bz0);
        double r2 = r * r;
        for (int a = a0; a <= a1; a++) {
            double dx = bx0 + a + 0.5 - px;
            for (int c = c0; c <= c1; c++) {
                double dz = bz0 + c + 0.5 - pz;
                if (dx * dx + dz * dz <= r2) mask[a * nz + c] |= bits;
            }
        }
    }

    /** exits._runs_ok: a run of at least {@code need} passing samples within 2 of the touch. */
    private static boolean runsOk(double[] at, boolean[] ok, int n, double sc, int need) {
        int k = 0;
        while (k < n) {
            if (!ok[k]) {
                k++;
                continue;
            }
            int k2 = k;
            while (k2 + 1 < n && ok[k2 + 1]) k2++;
            if (k2 - k + 1 >= need && at[k] - 2 <= sc && sc <= at[k2] + 2) return true;
            k = k2 + 1;
        }
        return false;
    }

    /** exits.try_ring: the first touch lies on the level run's ring, on a run of floor samples. */
    private GardensField.Exit tryRing(Slab w, Site s, double[][] tab, int g, int iLevel, Hit c) {
        double sLevel = iLevel * DS, sC = c.minI * DS;
        double L = tab.length * DS - sLevel;
        int n = (int) L;
        double[] at = new double[n];
        boolean[] ok = new boolean[n];
        for (int j = 0; j < n; j++) {
            double sv = sLevel + j;
            int i = Math.min((int) (sv / DS), tab.length - 1);
            double psi = s.phiP + s.d * sv / s.Rh;
            double rho = tab[i][1] + tab[i][2] / 2 + 1.0;
            int x = (int) Math.floor(s.cx + tab[i][4] + rho * Math.cos(psi)) + gv.ox;
            int z = (int) Math.floor(s.cz + tab[i][5] + rho * Math.sin(psi)) + gv.oz;
            at[j] = sv;
            ok[j] = w.sampleOk(x, z, g);
        }
        if (!runsOk(at, ok, n, sC, NEED)) return null;
        if (w.lavaNear(c.x, c.y, c.z)) return null;
        double level = sC - sLevel + 4.0;
        int[] sg = validate(w, s, s.table(g, level), null, null, g);
        if (sg[0] > 0 || sg[1] < MIN_GAP) return null;
        return new GardensField.Exit(g, level, Double.NaN, Double.NaN);
    }

    /** exits.try_outlets: departures every 2 blocks along the level run, before any touch the ring makes. */
    private GardensField.Exit tryOutlets(Slab w, Site s, double[][] tab, int g, int iLevel, Hit ring) {
        double sLevel = iLevel * DS, turn = 2 * Math.PI * s.Rh;
        double sRingC = ring.n > 0 ? ring.minI * DS : 1e9;
        for (double sDep = sLevel + 4.0; sDep <= sLevel + turn && sDep + 2.0 < sRingC; sDep += 2.0) {
            double[][] cur = outletCurve(s, tab, sDep, OUT_MAX + 8.0);
            Hit c = outletContacts(w, cur, g);
            if (c.n == 0) continue;
            double tC = c.minI * OUT_STEP;
            if (tC > OUT_MAX) continue;
            double t0 = Math.max(0.0, tC - 2.0);
            int n = (int) Math.ceil(tC + 7.0 - t0);
            double[] at = new double[n];
            boolean[] ok = new boolean[n];
            for (int k = 0; k < n; k++) {
                double t = t0 + k;
                int j = Math.min((int) (t / OUT_STEP), cur.length - 1);
                at[k] = t;
                ok[k] = w.sampleOk((int) Math.floor(cur[j][0]) + gv.ox, (int) Math.floor(cur[j][1]) + gv.oz, g);
            }
            if (!runsOk(at, ok, n, tC, NEED)) continue;
            if (w.lavaNear(c.x, c.y, c.z)) continue;
            double level = sDep - sLevel + 2.0;
            double[][] ftab = s.table(g, level);
            double[][] fcur = outletCurve(s, ftab, sDep, tC + 4.0);
            int[] sg = validate(w, s, ftab, fcur, null, g);
            if (sg[0] > 0 || sg[1] < MIN_GAP) continue;
            return new GardensField.Exit(g, level, sDep, tC + 4.0);
        }
        return null;
    }

    // ================================================================================================ the outlet

    /** exits._tw_th: the table's width and height at centre-line distance s (its noise, carried on past its end). */
    private static double[] twTh(int[] p, double s) {
        double pk = n1(p, s / 31.0 + 50.0);
        double bump = s > 30.0 ? ramp(pk, 0.55, 0.75) : 0.0;
        return new double[]{4.6 + 0.6 * n1(p, s / 9.0 + 3.0) + 2.5 * bump, 5.0 + 0.8 * n1(p, s / 7.0 + 7.0) + 2.0 * bump};
    }

    /** exits._ring_xz: the centre line's (x, z) at helix parameter s, the axis drift included. */
    private static double[] ringXZ(Site s, double[][] tab, double sv) {
        int i = Math.min(Math.max((int) (sv / DS), 0), tab.length - 1);
        double psi = s.phiP + s.d * sv / s.Rh;
        return new double[]{s.cx + tab[i][4] + tab[i][1] * Math.cos(psi), s.cz + tab[i][5] + tab[i][1] * Math.sin(psi)};
    }

    /**
     * exits.outlet_curve: the outlet leaving the ring at sDep, as rows of (x, z, t, width, height) every OUT_STEP. It
     * leaves along the ring's real tangent, keeps the ring's curl fading over 8 blocks (an unwinding arm), then bends
     * steadily against it (an S) and meanders.
     */
    static double[][] outletCurve(Site s, double[][] tab, double sDep, double length) {
        int i0 = Math.min((int) (sDep / DS), tab.length - 1);
        double[] a = ringXZ(s, tab, sDep), b = ringXZ(s, tab, sDep - 1.0);
        double x = a[0], z = a[1];
        double beta = Math.atan2(z - b[1], x - b[0]);
        double r0 = tab[i0][1];
        double arc = -s.d * OUT_ARC * (1.0 + 0.2 * n1(s.p, 7.7));
        int n = (int) (length / OUT_STEP) + 1;
        double[][] out = new double[n][];
        for (int j = 0; j < n; j++) {
            double t = j * OUT_STEP;
            double[] tt = twTh(s.p, sDep + t);
            out[j] = new double[]{x, z, t, tt[0], tt[1]};
            double kappa = s.d * Math.exp(-t / OUT_UNWIND) / r0 + arc * ramp(t, 6.0, 14.0)
                    + OUT_BEND * n1(s.p, (sDep + t) / OUT_BEND_L + 71.0) * ramp(t, 2.0, 8.0);
            beta += kappa * OUT_STEP;
            x += Math.cos(beta) * OUT_STEP;
            z += Math.sin(beta) * OUT_STEP;
        }
        return out;
    }

    /**
     * exits._outlet_air's footprint at one column: the nearest centre-line sample (the first of equals), or -1 where
     * the column is not the outlet's (or is nearest its start, which the ring keeps); {@code out} gets the sample's
     * base height there (before the roof's noise).
     */
    static int outletColumn(double[][] cur, int[] ptube, int fx, int fz, int x, int z, double[] out) {
        double best = 1e18;
        int jb = -1;
        double qx = fx + 0.5, qz = fz + 0.5;
        for (int j = 0; j < cur.length; j++) {
            double dx = qx - cur[j][0], dz = qz - cur[j][1];
            double dd = dx * dx + dz * dz;
            if (dd < best) {
                best = dd;
                jb = j;
            }
        }
        if (jb <= 0) return -1;
        double e = Math.sqrt(best), tw = cur[jb][3], th = cur[jb][4];
        double rough = 0.6 * n2(ptube, (x + 0.5) / 4.5, (z + 0.5) / 4.5);
        if (e >= tw / 2 + rough) return -1;
        double q = e / (tw / 2 + 0.5), q2 = q * q;
        out[0] = th * Math.sqrt(Math.max(0.0, 1.0 - q2 * q2));
        return jb;
    }

    /** exits._outlet_air's rows: the outlet's air at row y of a column whose base height is h0, its floor at g. */
    static boolean outletRow(int[] ptube, double h0, int g, int x, int y, int z) {
        double hh = h0 + 0.5 * n3(ptube, x / 4.5, y / 4.5 + 9.0, z / 4.5);
        return y >= g && y < g + hh;
    }

    /** exits._outlet_contacts: the outlet's blocks (rows g..g+10) that are the Wasteland's air or touch it. */
    private Hit outletContacts(Slab w, double[][] cur, int g) {
        Hit h = new Hit();
        double mnx = Double.MAX_VALUE, mxx = -Double.MAX_VALUE, mnz = Double.MAX_VALUE, mxz = -Double.MAX_VALUE;
        for (double[] c : cur) {
            mnx = Math.min(mnx, c[0]);
            mxx = Math.max(mxx, c[0]);
            mnz = Math.min(mnz, c[1]);
            mxz = Math.max(mxz, c[1]);
        }
        int bx0 = (int) Math.floor(mnx) - 6, bx1 = (int) Math.floor(mxx) + 7, bz0 = (int) Math.floor(mnz) - 6, bz1 = (int) Math.floor(mxz) + 7;
        int nx = bx1 - bx0, nz = bz1 - bz0;
        long rows = ((1L << 11) - 1) << (g + E_OFF);
        long[] mask = new long[nx * nz];
        for (int j = 1; j < cur.length; j++) mark(mask, bx0, bz0, nx, nz, cur[j][0], cur[j][1], cur[j][3] / 2 + 2.5, rows);
        double[] h0 = new double[1];
        for (int a = 0; a < nx; a++)
            for (int c = 0; c < nz; c++) {
                long m = mask[a * nz + c];
                if (m == 0) continue;
                int fx = bx0 + a, fz = bz0 + c, x = fx + gv.ox, z = fz + gv.oz;
                m &= w.touch(x, z);
                if (m == 0) continue;
                int jb = outletColumn(cur, gv.ptube, fx, fz, x, z, h0);
                if (jb < 0) continue;
                while (m != 0) {
                    int e = Long.numberOfTrailingZeros(m);
                    m &= m - 1;
                    int y = e - E_OFF;
                    if (outletRow(gv.ptube, h0[0], g, x, y, z)) h.add(jb, x, y, z);
                }
            }
        return h;
    }

    // ================================================================================================ the winding tunnel

    /**
     * The winding tunnel (0.30.2; Taran, 2026-12-01: "They're just really rare and not the only way down. Can you make
     * them less rare and make it the only way down?"). The search above finds an exit for about one throat in four: the
     * Wasteland's top tunnels lie under the band in a loose net, and a spiral of the ring's size almost always comes
     * down onto one of their roofs first, after which every lower row breaks into it on the way down. So a throat
     * whose search finds nothing comes down to the lowest row at which its spiral, with a level run of ROUTE_LEVEL,
     * still meets nothing, and runs on from there as a tunnel of the outlets' size that winds through the Wasteland's
     * rock, forwards out of the spiral, never up (a row every 3 blocks at the steepest, so it winds about to come down
     * further than it goes) and never back nearer where it set out, by the shortest way to a place where it meets one of the
     * Wasteland's tunnels from the side at that tunnel's floor (NEED floor samples within R_CLEAR of its end, no
     * floor two rows lower within 4 and no lava within 6). On its way it keeps R_CLEAR across from the Wasteland's air
     * over the rows from the one under its floor to R_HEAD over it (its height, its roughness and a block for a
     * touch), MIN_GAP rows of rock under the spiral's earlier turns, and its centre line within ROUTE_REACH of the
     * vent's axis (inside GardensField.UNDER_REACH, less its half width).
     *
     * <p>The way found is a chain of columns; the tunnel follows a smoothed line through every few of them, and its
     * floor comes down that line a row at a time, at most a row every R_RUN blocks and fewer round its bends (whose
     * insides would bunch the steps into a drop), spread as evenly as the rock allows, and level for R_END blocks
     * before it meets the tunnel. Then the whole throat
     * is walked as the other exits are: it may meet the Wasteland only at its end, and no spot of it may have a drop of
     * two or more beside it. A smoothing the rock refuses is tried again closer to the columns; a goal that still
     * fails gives way to the next nearest (ROUTE_GOALS in all), and a start shut in to one ROUTE_RISE rows higher.
     */
    static final double ROUTE_REACH = 76.0, ROUTE_LEVEL = 1.0, ROUTE_STEP = 0.5, R_RUN = 2.0, R_INNER = 1.5, R_END = 3.0, R_FREE = 4.0;
    static final int ROUTE_LO = -68, R_CLEAR = 5, R_HEAD = 7, R_TOP = 6, ROUTE_RISE = 6, ROUTE_GOALS = 5;
    /** The search's floors come in thirds of a row, a third at most each step: a row every 3 blocks at the steepest. */
    static final int SUB = 3;
    /** The most states one route's search settles (a box of 155 x 155 columns by 3 thirds a row). */
    static final int ROUTE_POPS = 3_000_000;
    private static final int[][] STEP8 = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
    /**
     * The lines tried for a goal's way, in turn: its control points (0 the way pulled straight, else every so many of
     * its columns), the cuts round their corners, whether the line meanders and whether steps space out round bends.
     */
    private static final int[][] SMOOTHINGS = {{0, 4, 1, 1}, {0, 4, 0, 1}, {0, 2, 0, 1}, {1, 1, 0, 0}};
    /** The meander laid over a pulled line: its reach to either side and its wavelength (blocks). */
    static final double R_WANDER = 1.3, R_WANDER_L = 9.0;
    /** The columns at the start of a way that are kept as they are when it is pulled straight. */
    static final int PULL_FROM = 6;

    /** The winding tunnel for a throat whose search found nothing, or null (see above). */
    GardensField.Exit route(Slab w, Site s) {
        int gLow = Integer.MIN_VALUE;
        for (int g = G_HI; g >= ROUTE_LO + 4; g--) {
            if (contacts(w, s, s.table(g, ROUTE_LEVEL)).n > 0) break;
            gLow = g;
        }
        if (gLow == Integer.MIN_VALUE) return null;
        for (int t = 0; t < 3; t++) {
            int g = gLow + ROUTE_RISE * t;
            if (g > G_HI) break;
            GardensField.Exit e = routeFrom(w, s, g);
            if (e != null) return e;
        }
        return null;
    }

    /** One route's search: from the end of the spiral's short level run at row g. */
    private GardensField.Exit routeFrom(Slab w, Site s, int g) {
        double[][] tab = s.table(g, ROUTE_LEVEL);
        int nt = tab.length;
        double sEnd = (nt - 1) * DS;
        double[] end = ringXZ(s, tab, sEnd), back = ringXZ(s, tab, sEnd - 1.0);
        double tx = end[0] - back[0], tz = end[1] - back[1];
        // the box (world columns) round the vent's axis
        int R = (int) Math.ceil(ROUTE_REACH) + 1;
        int ax = (int) Math.floor(s.cx) + gv.ox, az = (int) Math.floor(s.cz) + gv.oz;
        int bx0 = ax - R, bz0 = az - R, n = 2 * R + 1;
        int hHi = SUB * g + SUB - 1, hLo = SUB * ROUTE_LO, nh = hHi - hLo + 1;
        int sx = (int) Math.floor(end[0]) + gv.ox - bx0, sz = (int) Math.floor(end[1]) + gv.oz - bz0;
        if (sx < 0 || sz < 0 || sx >= n || sz >= n) return null;
        RouteBox box = new RouteBox(w, s, tab, bx0, bz0, n, sx, sz);
        float[] dist = new float[n * n * nh];
        java.util.Arrays.fill(dist, Float.POSITIVE_INFINITY);
        byte[] prev = new byte[n * n * nh];
        int start = (sx * n + sz) * nh + (hHi - hLo);
        dist[start] = 0;
        prev[start] = -1;
        Heap heap = new Heap();
        heap.push(0f, start);
        boolean[] dead = new boolean[n * n];
        int pops = 0, goals = 0;
        while (heap.size > 0 && pops < ROUTE_POPS) {
            float dq = heap.topKey();
            int q = heap.pop();
            if (dq > dist[q]) continue;
            pops++;
            int col = q / nh, ih = q % nh, ix = col / n, iz = col % n, h = ih + hLo, f = Math.floorDiv(h, SUB);
            if (dead[col]) continue;
            if (q != start && box.touches(ix, iz, f)) {
                // a goal: the first tunnel this way meets, from the side at its floor
                if (!box.goal(ix, iz, f)) continue;
                GardensField.Exit e = finish(w, s, box, tab, g, path(q, prev, n, nh, hLo), f);
                if (e != null) return e;
                if (++goals >= ROUTE_GOALS) return null;
                // try the next nearest place, away from this one
                for (int a = Math.max(0, ix - 6); a <= Math.min(n - 1, ix + 6); a++)
                    for (int b = Math.max(0, iz - 6); b <= Math.min(n - 1, iz + 6); b++) dead[a * n + b] = true;
                continue;
            }
            int r2 = (ix - sx) * (ix - sx) + (iz - sz) * (iz - sz);
            for (int m = 0; m < 8; m++) {
                // out of the spiral forwards: its first step never turns back against the ring's way round
                if (q == start && STEP8[m][0] * tx + STEP8[m][1] * tz <= 0) continue;
                int jx = ix + STEP8[m][0], jz = iz + STEP8[m][1];
                if (jx < 0 || jz < 0 || jx >= n || jz >= n) continue;
                // and ever further from where it set out: it may wind, never loop back over itself
                if ((jx - sx) * (jx - sx) + (jz - sz) * (jz - sz) <= r2) continue;
                float cost = dq + (m < 4 ? 1f : 1.4142135f);
                for (int dh = 0; dh >= -1; dh--) {
                    int h2 = h + dh;
                    if (h2 < hLo) continue;
                    int f2 = Math.floorDiv(h2, SUB);
                    if (!box.allowed(jx, jz, f2)) continue;
                    int q2 = (jx * n + jz) * nh + (h2 - hLo);
                    if (cost < dist[q2]) {
                        dist[q2] = cost;
                        prev[q2] = (byte) (m | (dh < 0 ? 8 : 0));
                        heap.push(cost, q2);
                    }
                }
            }
        }
        return null;
    }

    /** The search's states back from q to the start: rows of (box x, box z, floor row). */
    private static List<int[]> path(int q, byte[] prev, int n, int nh, int hLo) {
        List<int[]> out = new ArrayList<>();
        while (true) {
            int col = q / nh, ih = q % nh, ix = col / n, iz = col % n, h = ih + hLo;
            out.add(new int[]{ix, iz, Math.floorDiv(h, SUB)});
            byte p = prev[q];
            if (p < 0) break;
            int m = p & 7, dh = (p & 8) != 0 ? -1 : 0;
            int px = ix - STEP8[m][0], pz = iz - STEP8[m][1], ph = h - dh;
            q = (px * n + pz) * nh + (ph - hLo);
        }
        java.util.Collections.reverse(out);
        return out;
    }

    /**
     * A goal's route as the throat takes it: on into the tunnel it meets, straight to the nearest column where the
     * route would stand on the tunnel's floor (within a row of its own, and so for 3 blocks round), crossing no
     * column of the tunnel whose floor lies lower; then each smoothing in turn. The exit, or null when there is no
     * such column or no smoothing makes a throat that walks.
     */
    private GardensField.Exit finish(Slab w, Site s, RouteBox box, double[][] tab, int g, List<int[]> nodes, int f) {
        int goal = nodes.size() - 1;
        List<int[]> on = box.onInto(nodes.get(goal), f);
        if (on == null) return null;
        nodes.addAll(on);
        double[] end = ringXZ(s, tab, (tab.length - 1) * DS);
        List<Integer> pulled = pull(box, nodes, goal);
        for (int[] sm : SMOOTHINGS) {
            List<Integer> ctrl = new ArrayList<>();
            if (sm[0] == 0) ctrl = pulled;
            else
                for (int k = 0; k < nodes.size(); k++)
                    if (k % sm[0] == 0 || k == goal || k == nodes.size() - 1) ctrl.add(k);
            double[][] xz = line(box, nodes, end, ctrl, sm[1]);
            if (xz == null) continue;
            if (sm[2] == 1) wander(s, xz);
            int jMeet = nearestSample(xz, nodes.get(goal)[0] + box.bx0 - gv.ox + 0.5, nodes.get(goal)[1] + box.bz0 - gv.oz + 0.5);
            double[][] wh = sizes(s, tab, xz.length);
            int[] fs = floors(box, xz, wh, g, f, jMeet, sm[3] == 1);
            if (fs == null) continue;
            double[][] rt = new double[xz.length][];
            for (int j = 0; j < xz.length; j++) rt[j] = new double[]{xz[j][0], xz[j][1], fs[j], wh[j][0], wh[j][1]};
            int jEntry = Math.max(0, jMeet - (int) Math.round(R_END / ROUTE_STEP));
            if (!meetsOnlyAtItsEnd(w, rt, jEntry)) continue;
            int[] sg = validate(w, s, tab, null, rt, g);
            if (sg[0] > 0 || sg[1] < MIN_GAP) continue;
            return new GardensField.Exit(g, ROUTE_LEVEL, Double.NaN, Double.NaN, rt);
        }
        return null;
    }

    /** The sample of a line nearest a point (the first of equals). */
    private static int nearestSample(double[][] xz, double px, double pz) {
        double best = 1e18;
        int jb = 0;
        for (int j = 0; j < xz.length; j++) {
            double ddx = xz[j][0] - px, ddz = xz[j][1] - pz, dd = ddx * ddx + ddz * ddz;
            if (dd < best) {
                best = dd;
                jb = j;
            }
        }
        return jb;
    }

    /**
     * The way pulled straight: the columns kept (indices into the way, its first and last always) when each straight
     * line from one kept column runs to the farthest later one it can, every block of it where the search could
     * have stood (at the floor of the column it passes at that share of the way) and clear of the Wasteland's air
     * as the search's steps were (but by the goal). Its first PULL_FROM columns stay as they are: where it leaves the
     * spiral the way threads between the turn over it and the Wasteland under it.
     */
    private List<Integer> pull(RouteBox box, List<int[]> nodes, int goal) {
        List<Integer> keep = new ArrayList<>();
        int m = nodes.size(), a = Math.min(PULL_FROM, m - 1);
        for (int k = 0; k <= a; k++) keep.add(k);
        while (a < m - 1) {
            int b = a + 1;
            for (int c = m - 1; c > a + 1; c--)
                if (sees(box, nodes, a, c, goal)) {
                    b = c;
                    break;
                }
            keep.add(b);
            a = b;
        }
        return keep;
    }

    private boolean sees(RouteBox box, List<int[]> nodes, int a, int b, int goal) {
        int[] p = nodes.get(a), q = nodes.get(b);
        double dx = q[0] - p[0], dz = q[1] - p[1];
        int steps = (int) Math.ceil(Math.hypot(dx, dz) / 0.5);
        for (int k = 1; k < steps; k++) {
            double t = k / (double) steps, at = a + (b - a) * t;
            int ix = (int) Math.floor(p[0] + 0.5 + dx * t), iz = (int) Math.floor(p[1] + 0.5 + dz * t);
            int f = nodes.get((int) Math.round(at))[2];
            if (ix < 0 || iz < 0 || ix >= box.n || iz >= box.n || !box.allowed(ix, iz, f)) return false;
            if (at < goal - 1 && at > 2 && box.touches(ix, iz, f)) return false;
        }
        return true;
    }

    /**
     * The route's centre line (table frame) every ROUTE_STEP: from the spiral's end through the given columns of the
     * way, cut round its corners {@code cuts} times (Chaikin's, its two ends held); null when it is too short.
     */
    private double[][] line(RouteBox box, List<int[]> nodes, double[] end, List<Integer> ctrl, int cuts) {
        if (ctrl.size() < 2) return null;
        List<double[]> pts = new ArrayList<>();
        // the first point is the spiral's end, so the two meet whatever the columns
        pts.add(new double[]{end[0], end[1]});
        for (int i = 1; i < ctrl.size(); i++) {
            int[] nd = nodes.get(ctrl.get(i));
            pts.add(new double[]{nd[0] + box.bx0 - gv.ox + 0.5, nd[1] + box.bz0 - gv.oz + 0.5});
        }
        for (int it = 0; it < cuts; it++) {
            List<double[]> nx = new ArrayList<>();
            nx.add(pts.get(0));
            for (int k = 0; k + 1 < pts.size(); k++) {
                double[] a = pts.get(k), b = pts.get(k + 1);
                if (k > 0) nx.add(new double[]{0.75 * a[0] + 0.25 * b[0], 0.75 * a[1] + 0.25 * b[1]});
                if (k + 2 < pts.size()) nx.add(new double[]{0.25 * a[0] + 0.75 * b[0], 0.25 * a[1] + 0.75 * b[1]});
            }
            nx.add(pts.get(pts.size() - 1));
            pts = nx;
        }
        double total = 0;
        double[] cum = new double[pts.size()];
        for (int k = 1; k < pts.size(); k++) {
            total += Math.hypot(pts.get(k)[0] - pts.get(k - 1)[0], pts.get(k)[1] - pts.get(k - 1)[1]);
            cum[k] = total;
        }
        if (total < 2) return null;
        int ns = (int) Math.floor(total / ROUTE_STEP) + 1;
        double[][] out = new double[ns][];
        int k = 1;
        for (int j = 0; j < ns; j++) {
            double t = Math.min(j * ROUTE_STEP, total);
            while (k < pts.size() - 1 && cum[k] < t) k++;
            double[] a = pts.get(k - 1), b = pts.get(k);
            double seg = cum[k] - cum[k - 1], u = seg < 1e-9 ? 0 : (t - cum[k - 1]) / seg;
            out[j] = new double[]{a[0] + (b[0] - a[0]) * u, a[1] + (b[1] - a[1]) * u};
        }
        return out;
    }

    /**
     * Lays a meander over a line in place: each sample moved to the side by up to R_WANDER along a slow noise of
     * wavelength R_WANDER_L, fading in over its first 4 blocks and out over its last 8 (the spiral and the tunnel it
     * meets keep their places).
     */
    private static void wander(Site s, double[][] xz) {
        int n = xz.length;
        double[][] off = new double[n][2];
        double len = (n - 1) * ROUTE_STEP;
        for (int j = 0; j < n; j++) {
            int a = Math.max(0, j - 1), b = Math.min(n - 1, j + 1);
            double tx = xz[b][0] - xz[a][0], tz = xz[b][1] - xz[a][1], tl = Math.hypot(tx, tz);
            if (tl < 1e-9) continue;
            double t = j * ROUTE_STEP, fade = ramp(t, 0.0, 4.0) * ramp(len - t, 0.0, 8.0);
            double o = R_WANDER * fade * n1(s.p, t / R_WANDER_L + 131.0);
            off[j][0] = -tz / tl * o;
            off[j][1] = tx / tl * o;
        }
        for (int j = 0; j < n; j++) {
            xz[j][0] += off[j][0];
            xz[j][1] += off[j][1];
        }
    }

    /**
     * The floor row of each sample of a line, from g at its start to fEnd by jMeet - R_END / ROUTE_STEP: one row at a
     * time, none within R_FREE blocks of the start (where the spiral's own floor comes down beside it), each R_RUN or
     * more along the line from the last and (when {@code bends}) R_INNER or more along the inside of its bends, where
     * a bend of radius r shortens the line by its half width over r (so two steps never fall within one diagonal step
     * of each other there, which would be a drop of two); every stretch clear of the Wasteland's air and under the
     * spiral's turns as the search's steps are (but by the start, where the spiral's end may lie that near the
     * Wasteland, and over the last R_END blocks before the goal, where the route comes up to the tunnel's side: the
     * walk judges both), the steps as near as they can be to evenly spread. Null when no such floor fits.
     */
    private int[] floors(RouteBox box, double[][] xz, double[][] wh, int g, int fEnd, int jMeet, boolean bends) {
        int n = xz.length, D = g - fEnd;
        if (D < 0) return null;
        int run = (int) Math.round(R_RUN / ROUTE_STEP), endRun = (int) Math.round(R_END / ROUTE_STEP);
        int half = (int) Math.round(2.0 / ROUTE_STEP), free = (int) Math.round(R_FREE / ROUTE_STEP);
        // per floor (fEnd + r), the first sample of the clear stretch that ends at each sample (j + 1 where j is shut)
        int[][] runStart = new int[D + 1][n];
        for (int r = 0; r <= D; r++) {
            int f = fEnd + r;
            for (int j = 0; j < n; j++) {
                boolean ok = j >= jMeet - endRun || j <= free || box.clearAt(xz[j][0], xz[j][1], f);
                runStart[r][j] = ok ? (j == 0 ? 0 : Math.min(runStart[r][j - 1], j)) : j + 1;
            }
        }
        int[] fs = new int[n];
        if (D == 0) {
            if (runStart[0][n - 1] > 0) return null;
            java.util.Arrays.fill(fs, g);
            return fs;
        }
        // how much the inside of the line's bend at each sample shortens it: 1 on a straight, 0 where it folds
        double[] sq = new double[n];
        for (int j = 0; j < n; j++) {
            sq[j] = 1.0;
            if (!bends) continue;
            int a = Math.max(0, j - half), b = Math.min(n - 1, j + half);
            double ux = xz[j][0] - xz[a][0], uz = xz[j][1] - xz[a][1], vx = xz[b][0] - xz[j][0], vz = xz[b][1] - xz[j][1];
            double lu = Math.hypot(ux, uz), lv = Math.hypot(vx, vz);
            if (lu < 1e-6 || lv < 1e-6) continue;
            double turn = Math.acos(Math.max(-1, Math.min(1, (ux * vx + uz * vz) / (lu * lv))));
            double kappa = turn / (0.5 * (lu + lv));
            sq[j] = Math.max(0.0, 1.0 - (wh[j][0] / 2 + 0.6) * kappa);
        }
        int lastStep = Math.min(n - 1, jMeet - endRun);
        if (lastStep < free) return null;
        double span = lastStep - free;
        double[][] cost = new double[D + 1][n];
        int[][] from = new int[D + 1][n];
        for (double[] c : cost) java.util.Arrays.fill(c, Double.POSITIVE_INFINITY);
        // a stretch [a, b] clear at floor fEnd + r: runStart[r][b] <= a
        for (int j = free; j <= lastStep; j++) {
            if (sq[j] <= 0 || runStart[D][j - 1] > 0) continue;
            double id = free + 0.5 * span / D;
            cost[1][j] = (j - id) * (j - id);
        }
        for (int k = 2; k <= D; k++) {
            int r = D - (k - 1);
            double id = free + (k - 0.5) * span / D;
            for (int j = free; j <= lastStep; j++) {
                if (sq[j] <= 0) continue;
                int lo = Math.max(free, runStart[r][j - 1]);
                double best = Double.POSITIVE_INFINITY, inside = 1.0;
                int arg = -1;
                for (int i = j - 1; i > j - run; i--) inside = Math.min(inside, sq[i]);
                for (int jp = j - run; jp >= lo; jp--) {
                    inside = Math.min(inside, sq[jp]);
                    if (cost[k - 1][jp] < best && (j - jp) * ROUTE_STEP * inside >= R_INNER) {
                        best = cost[k - 1][jp];
                        arg = jp;
                    }
                }
                if (arg < 0) continue;
                cost[k][j] = best + (j - id) * (j - id);
                from[k][j] = arg;
            }
        }
        double best = Double.POSITIVE_INFINITY;
        int at = -1;
        for (int j = free; j <= lastStep; j++)
            if (cost[D][j] < best && runStart[0][n - 1] <= j) {
                best = cost[D][j];
                at = j;
            }
        if (at < 0) return null;
        int[] steps = new int[D + 1];
        for (int k = D; k >= 1; k--) {
            steps[k] = at;
            at = from[k][at];
        }
        int k = 0;
        for (int j = 0; j < n; j++) {
            while (k < D && steps[k + 1] <= j) k++;
            fs[j] = g - k;
        }
        return fs;
    }

    /**
     * Width and height along a route's line: the outlets' noise (no bulges), the spiral's own at its start fading out
     * over its first 6 blocks.
     */
    private static double[][] sizes(Site s, double[][] tab, int n) {
        double sEnd = (tab.length - 1) * DS;
        double[] tw0 = twTh(s.p, sEnd);
        double b0 = 4.6 + 0.6 * n1(s.p, sEnd / 9.0 + 3.0), b1 = 5.0 + 0.8 * n1(s.p, sEnd / 7.0 + 7.0);
        double[][] out = new double[n][];
        for (int j = 0; j < n; j++) {
            double t = j * ROUTE_STEP, fade = Math.max(0, 1 - t / 6.0);
            out[j] = new double[]{4.6 + 0.6 * n1(s.p, (sEnd + t) / 9.0 + 3.0) + (tw0[0] - b0) * fade,
                    5.0 + 0.8 * n1(s.p, (sEnd + t) / 7.0 + 7.0) + (tw0[1] - b1) * fade};
        }
        return out;
    }

    /**
     * Whether a route's blocks meet the Wasteland (its air, or a face beside it) only from sample jEntry on: nowhere
     * before the place it was looking for.
     */
    private boolean meetsOnlyAtItsEnd(Slab w, double[][] rt, int jEntry) {
        double mnx = Double.MAX_VALUE, mxx = -Double.MAX_VALUE, mnz = Double.MAX_VALUE, mxz = -Double.MAX_VALUE;
        for (double[] c : rt) {
            mnx = Math.min(mnx, c[0]);
            mxx = Math.max(mxx, c[0]);
            mnz = Math.min(mnz, c[1]);
            mxz = Math.max(mxz, c[1]);
        }
        double[] h1 = new double[2];
        for (int fx = (int) Math.floor(mnx) - 5; fx <= (int) Math.floor(mxx) + 5; fx++)
            for (int fz = (int) Math.floor(mnz) - 5; fz <= (int) Math.floor(mxz) + 5; fz++) {
                int x = fx + gv.ox, z = fz + gv.oz;
                int j = routeColumn(rt, gv.ptube, fx, fz, x, z, h1);
                if (j < 0 || j >= jEntry) continue;
                int f = (int) h1[1];
                long t = w.touch(x, z);
                for (int y = f; y <= f + 10; y++) {
                    int e = y + E_OFF;
                    if (e < 0 || e > SLAB) continue;
                    if ((t >>> e & 1) != 0 && outletRow(gv.ptube, h1[0], f, x, y, z)) return false;
                }
            }
        return true;
    }

    /**
     * A route's footprint at one column: its nearest sample (the first of equals), or -1 where the column is off it;
     * {@code out} gets that sample's base height there (before the roof's noise, as an outlet's) and its floor row.
     */
    static int routeColumn(double[][] rt, int[] ptube, int fx, int fz, int x, int z, double[] out) {
        double best = 1e18;
        int jb = -1;
        double qx = fx + 0.5, qz = fz + 0.5;
        for (int j = 0; j < rt.length; j++) {
            double dx = qx - rt[j][0], dz = qz - rt[j][1];
            double dd = dx * dx + dz * dz;
            if (dd < best) {
                best = dd;
                jb = j;
            }
        }
        if (jb < 0) return -1;
        double e = Math.sqrt(best), tw = rt[jb][3], th = rt[jb][4];
        double rough = 0.6 * n2(ptube, (x + 0.5) / 4.5, (z + 0.5) / 4.5);
        if (e >= tw / 2 + rough) return -1;
        double q = e / (tw / 2 + 0.5), q2 = q * q;
        out[0] = th * Math.sqrt(Math.max(0.0, 1.0 - q2 * q2));
        out[1] = rt[jb][2];
        return jb;
    }

    /** A route's footprint box in the table's frame (its samples' reach and the roughness): minX, minZ, maxX, maxZ. */
    static double[] routeBounds(double[][] rt) {
        double[] b = {Double.MAX_VALUE, Double.MAX_VALUE, -Double.MAX_VALUE, -Double.MAX_VALUE};
        for (double[] c : rt) {
            double r = c[3] / 2 + 1.0;
            b[0] = Math.min(b[0], c[0] - r);
            b[1] = Math.min(b[1], c[1] - r);
            b[2] = Math.max(b[2], c[0] + r);
            b[3] = Math.max(b[3], c[1] + r);
        }
        return b;
    }

    /**
     * What one route's search knows of its box (world columns bx0.. and bz0.., n a side): the Wasteland's air near
     * each column, read as the search needs it, and how low the spiral's earlier turns come over each column.
     */
    private final class RouteBox {
        final Slab w;
        final Site s;
        final int bx0, bz0, n, sx, sz;
        /** Per column: the slab rows with the Wasteland's air within R_CLEAR across (bit e), once read; and within a block less. */
        private final long[] near, line;
        private final boolean[] nearDone, lineDone;
        /** Per column: the lowest floor row of the spiral's footprint there (its last few blocks left out), else MAX_VALUE. */
        private final int[] helixLow;
        private final double cx, cz;

        RouteBox(Slab w, Site s, double[][] tab, int bx0, int bz0, int n, int sx, int sz) {
            this.w = w;
            this.s = s;
            this.bx0 = bx0;
            this.bz0 = bz0;
            this.n = n;
            this.sx = sx;
            this.sz = sz;
            near = new long[n * n];
            nearDone = new boolean[n * n];
            line = new long[n * n];
            lineDone = new boolean[n * n];
            helixLow = new int[n * n];
            java.util.Arrays.fill(helixLow, Integer.MAX_VALUE);
            cx = s.cx + gv.ox;
            cz = s.cz + gv.oz;
            // the spiral's rows but its level run and the last few blocks before it, which the route sets out from;
            // its footprint reaches past its own half width by the route's and a block of rock
            int last = Math.max(0, tab.length - (int) ((ROUTE_LEVEL + 4.0) / DS));
            double rh = tab[0][1];
            for (int i = 0; i < last; i++) {
                double psi = s.phiP + s.d * (i * DS) / rh;
                double px = s.cx + tab[i][4] + tab[i][1] * Math.cos(psi) + gv.ox, pz = s.cz + tab[i][5] + tab[i][1] * Math.sin(psi) + gv.oz;
                double r = tab[i][2] / 2 + 3.5, r2 = r * r;
                int yb = (int) Math.floor(tab[i][0] + 0.5);
                for (int a = Math.max(0, (int) Math.floor(px - r) - bx0); a <= Math.min(n - 1, (int) Math.floor(px + r) - bx0); a++)
                    for (int b = Math.max(0, (int) Math.floor(pz - r) - bz0); b <= Math.min(n - 1, (int) Math.floor(pz + r) - bz0); b++) {
                        double ddx = bx0 + a + 0.5 - px, ddz = bz0 + b + 0.5 - pz;
                        if (ddx * ddx + ddz * ddz <= r2 && yb < helixLow[a * n + b]) helixLow[a * n + b] = yb;
                    }
            }
        }

        /** The slab rows from under a floor to R_HEAD over it, as bits. */
        private long rows(int f) {
            int lo = Math.max(0, f - 1 + E_OFF), hi = Math.min(SLAB - 1, f + R_HEAD + E_OFF);
            return lo > hi ? 0 : ((1L << (hi - lo + 1)) - 1) << lo;
        }

        private long near(int ix, int iz) {
            int c = ix * n + iz;
            if (!nearDone[c]) {
                long m = 0;
                int x = bx0 + ix, z = bz0 + iz;
                for (int a = -R_CLEAR; a <= R_CLEAR; a++)
                    for (int b = -R_CLEAR; b <= R_CLEAR; b++)
                        if (a * a + b * b <= R_CLEAR * R_CLEAR) m |= w.col(x + a, z + b)[0];
                near[c] = m;
                nearDone[c] = true;
            }
            return near[c];
        }

        /** Whether the Wasteland's air comes within R_CLEAR of a route standing on floor f at a column. */
        boolean touches(int ix, int iz, int f) { return (near(ix, iz) & rows(f)) != 0; }

        /**
         * Whether the spiral's earlier turns over a column leave MIN_GAP rows of rock over a route on floor f there (its
         * air R_TOP rows high, as most of it is: the walk's own count judges the rest).
         */
        private boolean underTurns(int ix, int iz, int f) {
            int hl = helixLow[ix * n + iz];
            return hl == Integer.MAX_VALUE || f + R_TOP + MIN_GAP <= hl;
        }

        /**
         * Whether a route may stand on floor f at a column (the search's step test, before its touch): within reach of
         * the axis, and the spiral's earlier turns MIN_GAP rows of rock over its roof (but round where it sets out).
         */
        boolean allowed(int ix, int iz, int f) {
            double ddx = bx0 + ix + 0.5 - cx, ddz = bz0 + iz + 0.5 - cz;
            if (ddx * ddx + ddz * ddz > ROUTE_REACH * ROUTE_REACH) return false;
            if ((ix - sx) * (ix - sx) + (iz - sz) * (iz - sz) <= 9) return true;
            return underTurns(ix, iz, f);
        }

        /**
         * Whether a sample of the smoothed line (table frame) may stand on floor f: in the box, clear of the Wasteland's
         * air by a block less across than the search's steps are (the line strays about that far from the way), and
         * under the spiral's turns as they are.
         */
        boolean clearAt(double x, double z, int f) {
            int ix = (int) Math.floor(x) + gv.ox - bx0, iz = (int) Math.floor(z) + gv.oz - bz0;
            if (ix < 0 || iz < 0 || ix >= n || iz >= n) return false;
            return (nearLine(ix, iz) & rows(f)) == 0 && underTurns(ix, iz, f);
        }

        private long nearLine(int ix, int iz) {
            int c = ix * n + iz;
            if (!lineDone[c]) {
                long m = 0;
                int x = bx0 + ix, z = bz0 + iz, r = R_CLEAR - 1;
                for (int a = -r; a <= r; a++)
                    for (int b = -r; b <= r; b++)
                        if (a * a + b * b <= r * r) m |= w.col(x + a, z + b)[0];
                line[c] = m;
                lineDone[c] = true;
            }
            return line[c];
        }

        /**
         * Whether a route touching the Wasteland's air here has come to a tunnel's side at its floor: NEED of its floor
         * samples within R_CLEAR across, no air two or three rows under the floor within 4, no lava within 6, and a
         * column near it where the route would land ({@link #onInto}). A tunnel whose floor dips in its middle is met at
         * the dip's floor (the search goes on down to it), so whoever comes up out of the tunnel never meets a step of
         * two.
         */
        boolean goal(int ix, int iz, int f) {
            int x = bx0 + ix, z = bz0 + iz, ok = 0;
            for (int a = -R_CLEAR; a <= R_CLEAR && ok < NEED; a++)
                for (int b = -R_CLEAR; b <= R_CLEAR && ok < NEED; b++)
                    if (a * a + b * b <= R_CLEAR * R_CLEAR && w.sampleOk(x + a, z + b, f)) ok++;
            if (ok < NEED) return false;
            int lo = f - 3 + E_OFF, hi = f - 2 + E_OFF;
            if (lo >= 0) {
                long deep = ((1L << (hi - lo + 1)) - 1) << lo;
                for (int a = -4; a <= 4; a++)
                    for (int b = -4; b <= 4; b++)
                        if (a * a + b * b <= 16 && (w.col(x + a, z + b)[0] & deep) != 0) return false;
            }
            return !w.lavaNear(x, f, z) && onInto(new int[]{ix, iz, f}, f) != null;
        }

        /**
         * The columns (box coordinates, floor f) from a goal on into its tunnel: straight to the nearest column within
         * R_CLEAR + 2 where the route lands ({@link #lands}) whose way there crosses only rock or more landing; null
         * when there is none.
         */
        List<int[]> onInto(int[] goal, int f) {
            int reach = R_CLEAR + 2;
            List<int[]> cands = new ArrayList<>();
            for (int a = -reach; a <= reach; a++)
                for (int b = -reach; b <= reach; b++) {
                    int d2 = a * a + b * b;
                    if (d2 == 0 || d2 > reach * reach) continue;
                    int ix = goal[0] + a, iz = goal[1] + b;
                    if (ix >= 0 && iz >= 0 && ix < n && iz < n) cands.add(new int[]{ix, iz, d2});
                }
            cands.sort((p, q) -> p[2] != q[2] ? Integer.compare(p[2], q[2]) : p[0] != q[0] ? Integer.compare(p[0], q[0]) : Integer.compare(p[1], q[1]));
            for (int[] c : cands) {
                if (!lands(c[0], c[1], f)) continue;
                double dx = c[0] - goal[0], dz = c[1] - goal[1], len = Math.hypot(dx, dz);
                List<int[]> out = new ArrayList<>();
                boolean ok = true;
                for (int k = 1; k <= (int) Math.ceil(len) && ok; k++) {
                    int ex = (int) Math.round(goal[0] + dx / len * Math.min(k, len)), ez = (int) Math.round(goal[1] + dz / len * Math.min(k, len));
                    int[] pv = out.isEmpty() ? goal : out.get(out.size() - 1);
                    if (ex == pv[0] && ez == pv[1]) continue;
                    int t = tunnelAt(ex, ez, f);
                    if (t < 0 || (t > 0 && !lands(ex, ez, f))) ok = false;
                    else {
                        out.add(new int[]{ex, ez, f});
                        if (t > 0) break;
                    }
                }
                if (ok && !out.isEmpty()) return out;
            }
            return null;
        }

        /** Whether the route lands at a column on floor f: on the tunnel's floor there, with no lower floor within 3. */
        private boolean lands(int ix, int iz, int f) {
            if (tunnelAt(ix, iz, f) != 1) return false;
            for (int a = -3; a <= 3; a++)
                for (int b = -3; b <= 3; b++)
                    if (a * a + b * b <= 9 && ix + a >= 0 && iz + b >= 0 && ix + a < n && iz + b < n && tunnelAt(ix + a, iz + b, f) < 0) return false;
            return true;
        }

        /**
         * A column against the tunnel at floor f: 1 where the route would stand on the tunnel's floor there (rock under
         * a row within one of f, two rows of air over it), -1 where the air it would open into falls to a floor lower
         * than that (a drop off the route), else 0 (rock, or a low gap that is neither).
         */
        int tunnelAt(int ix, int iz, int f) {
            int e = f + E_OFF;
            if (e < 3 || e + 3 >= SLAB) return -1;
            long a = w.col(bx0 + ix, bz0 + iz)[0];
            for (int st = e + 1; st >= e - 1; st--)
                if ((a >>> (st - 1) & 1) == 0 && (a >>> st & 3) == 3) return 1;
            if ((a >>> e & 3) != 0) {
                int st = (a >>> e & 1) != 0 ? e : e + 1;
                while (st > 0 && (a >>> (st - 1) & 1) != 0) st--;
                if (st < e - 1) return -1;
            }
            return 0;
        }
    }

    /** A binary heap of (key, state), the search's queue (stale entries are skipped as they come out). */
    private static final class Heap {
        float[] k = new float[1024];
        int[] v = new int[1024];
        int size;

        void push(float key, int val) {
            if (size == k.length) {
                k = java.util.Arrays.copyOf(k, size * 2);
                v = java.util.Arrays.copyOf(v, size * 2);
            }
            int i = size++;
            while (i > 0) {
                int p = (i - 1) >> 1;
                if (k[p] < key || (k[p] == key && v[p] <= val)) break;
                k[i] = k[p];
                v[i] = v[p];
                i = p;
            }
            k[i] = key;
            v[i] = val;
        }

        float topKey() { return k[0]; }

        int pop() {
            int top = v[0];
            float lk = k[--size];
            int lv = v[size];
            int i = 0;
            while (true) {
                int c = 2 * i + 1;
                if (c >= size) break;
                if (c + 1 < size && (k[c + 1] < k[c] || (k[c + 1] == k[c] && v[c + 1] < v[c]))) c++;
                if (lk < k[c] || (lk == k[c] && lv <= v[c])) break;
                k[i] = k[c];
                v[i] = v[c];
                i = c;
            }
            k[i] = lk;
            v[i] = lv;
            return top;
        }
    }

    // ================================================================================================ the walk-out bars

    /**
     * exits.validate: (side-drop spots, least rock between turns) for a candidate with its final table and outlet (or
     * winding tunnel, {@code rt}), on a box of the slab (and the solid band over it) with the candidate carved in.
     */
    private int[] validate(Slab w, Site s, double[][] tab, double[][] cur, double[][] rt, int g) {
        // as the contacts' box: the lumpy ring, the drift and the marks' reach past the centre line
        double pad = Math.max(s.Rh + 12 + GardensVents.DRIFT_MAX + 1, 1.35 * s.Rh + GardensVents.DRIFT_MAX + 6.85 + 2);
        double mnx = s.cx - pad, mxx = s.cx + pad, mnz = s.cz - pad, mxz = s.cz + pad;
        boolean outlet = cur != null && cur.length > 1;
        if (outlet)
            for (double[] c : cur) {
                mnx = Math.min(mnx, c[0] - 8);
                mxx = Math.max(mxx, c[0] + 8);
                mnz = Math.min(mnz, c[1] - 8);
                mxz = Math.max(mxz, c[1] + 8);
            }
        if (rt != null)
            for (double[] c : rt) {
                mnx = Math.min(mnx, c[0] - 8);
                mxx = Math.max(mxx, c[0] + 8);
                mnz = Math.min(mnz, c[1] - 8);
                mxz = Math.max(mxz, c[1] + 8);
            }
        int bx0 = (int) Math.floor(mnx), bx1 = (int) Math.floor(mxx) + 1, bz0 = (int) Math.floor(mnz), bz1 = (int) Math.floor(mxz) + 1;
        int e1 = Math.min(SLAB + 16, g + E_OFF + 48);
        int nx = bx1 - bx0, nz = bz1 - bz0, ne = e1;
        boolean[] thr = new boolean[nx * ne * nz];
        boolean[] cand = new boolean[nx * ne * nz];
        // the throat's candidate blocks near its centre line, then the exact rule on each
        double rh = s.Rh;
        for (int i = 0; i < tab.length; i++) {
            int yb = (int) Math.floor(tab[i][0] + 0.5);
            int lo = Math.max(yb, -E_OFF), hi = Math.min(yb + 9, e1 - 1 - E_OFF);
            if (lo > hi) continue;
            double psi = s.phiP + s.d * (i * DS) / tab[0][1];
            double px = s.cx + tab[i][4] + tab[i][1] * Math.cos(psi), pz = s.cz + tab[i][5] + tab[i][1] * Math.sin(psi);
            markBox(cand, bx0, bz0, nx, ne, nz, px, pz, tab[i][2] / 2 + 3.0, lo + E_OFF, hi + E_OFF);
        }
        if (outlet)
            for (int j = 1; j < cur.length; j++)
                markBox(cand, bx0, bz0, nx, ne, nz, cur[j][0], cur[j][1], cur[j][3] / 2 + 2.5, Math.max(0, g + E_OFF), Math.min(ne - 1, g + 10 + E_OFF));
        if (rt != null)
            for (double[] c : rt) {
                int f = (int) c[2];
                markBox(cand, bx0, bz0, nx, ne, nz, c[0], c[1], c[3] / 2 + 2.5, Math.max(0, f + E_OFF), Math.min(ne - 1, f + 10 + E_OFF));
            }
        double[] h0 = new double[1], h1 = new double[2];
        for (int a = 0; a < nx; a++)
            for (int c = 0; c < nz; c++) {
                int fx = bx0 + a, fz = bz0 + c, x = fx + gv.ox, z = fz + gv.oz;
                int jb = -2, jr = -2;
                for (int b = 0; b < ne; b++) {
                    int q = (a * ne + b) * nz + c;
                    if (!cand[q]) continue;
                    int y = b - E_OFF;
                    boolean in = gv.tubeHit(tab, s.cx, s.cz, s.phiP, s.d, tab[0][1], x, y, z) >= 0;
                    if (!in && outlet && y >= g && y <= g + 10) {
                        if (jb == -2) jb = outletColumn(cur, gv.ptube, fx, fz, x, z, h0);
                        in = jb >= 0 && outletRow(gv.ptube, h0[0], g, x, y, z);
                    }
                    if (!in && rt != null) {
                        if (jr == -2) jr = routeColumn(rt, gv.ptube, fx, fz, x, z, h1);
                        in = jr >= 0 && outletRow(gv.ptube, h1[0], (int) h1[1], x, y, z);
                    }
                    thr[q] = in;
                }
            }
        // least rock between turns: per column, between consecutive runs of throat
        int gap = 999;
        for (int a = 0; a < nx; a++)
            for (int c = 0; c < nz; c++) {
                int lastTop = -1, b = 0;
                while (b < ne) {
                    if (thr[(a * ne + b) * nz + c]) {
                        int st = b;
                        while (b < ne && thr[(a * ne + b) * nz + c]) b++;
                        if (lastTop >= 0) gap = Math.min(gap, st - lastTop - 1);
                        lastTop = b - 1;
                    } else b++;
                }
            }
        // side drops: a throat spot of the level run or outlet with a walk-off drop of 2 or more beside it
        int side = 0;
        for (int a = 0; a < nx; a++)
            for (int c = 0; c < nz; c++)
                for (int b = 1; b <= Math.min(ne - 3, g + 2 + E_OFF); b++) {
                    if (!thr[(a * ne + b) * nz + c]) continue;
                    if (!solid(w, thr, bx0, bz0, nx, ne, nz, a, b - 1, c) || solid(w, thr, bx0, bz0, nx, ne, nz, a, b + 1, c)) continue;
                    if (dropBeside(w, thr, bx0, bz0, nx, ne, nz, a, b, c)) side++;
                }
        return new int[]{side, gap};
    }

    /** Marks rows lo..hi (box indices) of every column whose middle lies within r of (px, pz). */
    private static void markBox(boolean[] cand, int bx0, int bz0, int nx, int ne, int nz, double px, double pz, double r, int lo, int hi) {
        int a0 = Math.max(0, (int) Math.floor(px - r) - bx0), a1 = Math.min(nx - 1, (int) Math.floor(px + r) - bx0);
        int c0 = Math.max(0, (int) Math.floor(pz - r) - bz0), c1 = Math.min(nz - 1, (int) Math.floor(pz + r) - bz0);
        double r2 = r * r;
        for (int a = a0; a <= a1; a++) {
            double dx = bx0 + a + 0.5 - px;
            for (int c = c0; c <= c1; c++) {
                double dz = bz0 + c + 0.5 - pz;
                if (dx * dx + dz * dz > r2) continue;
                for (int b = lo; b <= hi; b++) cand[(a * ne + b) * nz + c] = true;
            }
        }
    }

    private boolean solid(Slab w, boolean[] thr, int bx0, int bz0, int nx, int ne, int nz, int a, int b, int c) {
        if (thr[(a * ne + b) * nz + c]) return false;
        return w.solidRaw(bx0 + a + gv.ox, b, bz0 + c + gv.oz);
    }

    /** walk.neighbours' walk-off moves from a standing spot: whether any drops 2 or more (at most 60). */
    private boolean dropBeside(Slab w, boolean[] thr, int bx0, int bz0, int nx, int ne, int nz, int a, int b, int c) {
        for (int[] dir : DIRS) {
            int dx = dir[0], dz = dir[1], na = a + dx, nc = c + dz;
            if (na < 0 || nc < 0 || na >= nx || nc >= nz) continue;
            if (b + 1 >= ne || solid(w, thr, bx0, bz0, nx, ne, nz, na, b, nc) || solid(w, thr, bx0, bz0, nx, ne, nz, na, b + 1, nc)) continue;
            if (dx != 0 && dz != 0 && (solid(w, thr, bx0, bz0, nx, ne, nz, a + dx, b, c) || solid(w, thr, bx0, bz0, nx, ne, nz, a + dx, b + 1, c)
                    || solid(w, thr, bx0, bz0, nx, ne, nz, a, b, c + dz) || solid(w, thr, bx0, bz0, nx, ne, nz, a, b + 1, c + dz))) continue;
            int ny = b;
            while (ny >= 1 && !solid(w, thr, bx0, bz0, nx, ne, nz, na, ny - 1, nc)) {
                ny--;
                if (b - ny > 60) break;
            }
            if (ny < 1 || b - ny > 60) continue;
            if (ny - b <= -2) return true;
        }
        return false;
    }
}
