package com.explorationremix.world.terrain;

import java.util.Arrays;

import static com.explorationremix.world.terrain.GardensMath.clipF;
import static com.explorationremix.world.terrain.GardensMath.pull;
import static com.explorationremix.world.terrain.GardensMath.rampF;
import static com.explorationremix.world.terrain.GardensPlan.*;

/**
 * {@link GardensPlan#column} for a whole row of columns at a time (one x, neighbours along z), bit for bit: the tiles and
 * windows of the Deep Gardens ask for every column of a square, and their noise was more than a third of all the work
 * the layer takes. Every sum is column's own, in its own order; {@link GardensRowNoise} tells what makes a row cheaper.
 * A change to either must be made to the other ({@code GardensRowsTest} holds the two against each other).
 *
 * <p>Holds a row's results and its scratch, so each thread needs its own.
 */
final class GardensRows {
    private final GardensPlan plan;
    private final GardensRowNoise noise;

    /** The row's results, by column: {@link GardensPlan.Col}'s fields. */
    final float[] hl, hot, mound, lb, hb, big, cap6;
    final float[][] f, wd, wh, wb, td, tw, m0, cv, mb, pil, col, hn;

    private final double[] z, v, az, ax, bz, wa90, wb90, wa110, wb110, wB1, wB2, far1, far2;
    private final float[] stack, tilt;
    private final float[][] f0, merge;
    /** The nearest landings of each column, or null where the row lies near none. */
    private GardensGates.Gate[] entry, exit;
    private boolean gates;

    /** Rows of at most {@code cap} columns. */
    GardensRows(GardensPlan plan, int cap) {
        this.plan = plan;
        noise = new GardensRowNoise(cap);
        hl = new float[cap];
        hot = new float[cap];
        mound = new float[cap];
        lb = new float[cap];
        hb = new float[cap];
        big = new float[cap];
        cap6 = new float[cap];
        stack = new float[cap];
        tilt = new float[cap];
        f = new float[K][cap];
        wd = new float[K][cap];
        wh = new float[K][cap];
        wb = new float[K][cap];
        td = new float[K][cap];
        tw = new float[K][cap];
        m0 = new float[K][cap];
        cv = new float[K][cap];
        mb = new float[K][cap];
        pil = new float[K][cap];
        col = new float[K][cap];
        hn = new float[K][cap];
        f0 = new float[K][cap];
        merge = new float[K - 1][cap];
        z = new double[cap];
        v = new double[cap];
        az = new double[cap];
        ax = new double[cap];
        bz = new double[cap];
        wa90 = new double[cap];
        wb90 = new double[cap];
        wa110 = new double[cap];
        wb110 = new double[cap];
        wB1 = new double[cap];
        wB2 = new double[cap];
        far1 = new double[cap];
        far2 = new double[cap];
    }

    // ============================================================================================ the noises of a row

    /** v = n2 at (x / s + ox, z / s + oz). */
    private void n2(int[] p, double x, double s, double ox, double oz, int n, double[] out) {
        for (int j = 0; j < n; j++) az[j] = z[j] / s + oz;
        noise.n2(p, x / s + ox, az, 0, n, out);
    }

    /** v = fbm2 at (x / s, z / s), over the columns from..to. */
    private void fbm2(int[] p, double x, double s, int octaves, int from, int to) {
        for (int j = from; j < to; j++) az[j] = z[j] / s;
        noise.fbm2(p, x / s, az, octaves, from, to, v);
    }

    /** v = fbm2 at ((x + a wa) / s, (z + a wb) / s), over the columns from..to. */
    private void warped(int[] p, double x, double a, double[] wa, double[] wb, double s, int octaves, int from, int to) {
        for (int j = from; j < to; j++) ax[j] = (x + a * wa[j]) / s;
        for (int j = from; j < to; j++) az[j] = (z[j] + a * wb[j]) / s;
        noise.fbm2(p, ax, az, octaves, from, to, v);
    }

    // ============================================================================================ the frame

    /** Each storey's floor, the borders and the style weights: what every mode needs. */
    private void frame(int wx, int z0, int n) {
        double x = wx;
        for (int j = 0; j < n; j++) z[j] = z0 + j;
        n2(plan.W, x, 90.0, 0.0, 0.0, n, wa90);
        n2(plan.W, x, 90.0, 41.0, -17.0, n, wb90);
        n2(plan.W, x, 110.0, 0.0, 0.0, n, wa110);
        n2(plan.W, x, 110.0, 41.0, -17.0, n, wb110);
        n2(plan.WB, x, 120.0, 0.0, 0.0, n, wB1);
        n2(plan.WB, x, 120.0, 41.0, -17.0, n, wB2);
        fbm2(plan.P610, x, 95.0, 2, 0, n);
        for (int j = 0; j < n; j++) hl[j] = (float) v[j];
        warped(plan.P1201, x, 20.0, wB1, wB2, 150.0, 2, 0, n);
        for (int j = 0; j < n; j++) lb[j] = clipF(LB0 + LB_SWING * (float) v[j] + 18f * (hl[j] - 0.13f), LB_LO, LB_HI);
        warped(plan.P1202, x, 20.0, wB1, wB2, 165.0, 2, 0, n);
        for (int j = 0; j < n; j++) hb[j] = clipF(Math.max(lb[j] + HB_GAP, HB0 + 12f * (float) v[j] + 12f * (hl[j] - 0.13f)), HB_LO, HB_HI);
        fbm2(plan.P601, x, 280.0, 2, 0, n);
        for (int j = 0; j < n; j++) stack[j] = 14f * (float) v[j];
        fbm2(plan.P730, x, 260.0, 2, 0, n);
        for (int j = 0; j < n; j++) tilt[j] = 16f * (float) v[j];
        for (int k = 0; k < K; k++) {
            fbm2(plan.PUND[k], x, 60.0, 2, 0, n);
            float b = BASES[k], sg = SIG[k], ta = TAU[k], un = UND[k];
            float[] o = f0[k];
            for (int j = 0; j < n; j++) o[j] = b + sg * stack[j] + ta * tilt[j] + un * (float) v[j];
        }
        for (int k = 0; k < K - 1; k++) {
            fbm2(plan.PR[k], x, k < 3 ? 220.0 : 170.0, 2, 0, n);
            double hi = k < 3 ? 0.4 : 0.45;
            float[] o = merge[k];
            for (int j = 0; j < n; j++) o[j] = rampF((float) v[j], 0.0, hi);
        }
        gates(wx, z0, n);
        for (int k = 0; k < K; k++) {
            float[] fk = f[k], base = f0[k], over = k < K - 1 ? f0[k + 1] : null, under = k > 0 ? f0[k - 1] : null;
            float[] r = k < K - 1 ? merge[k] : null, q = k > 0 ? merge[k - 1] : null, wdK = wd[k], wbK = wb[k], whK = wh[k];
            for (int j = 0; j < n; j++) {
                float up = over != null ? 0.5f * (over[j] - base[j]) * r[j] : 0f;
                float dn = under != null ? 0.5f * (base[j] - under[j]) * q[j] : 0f;
                fk[j] = base[j] + up - dn;
            }
            if (gates && (k == K - 1 || k == 0))
                for (int j = 0; j < n; j++) {
                    GardensGates.Gate g = k == K - 1 ? entry[j] : exit[j];
                    if (g == null) continue;
                    float p = k == K - 1 ? pull(x, z[j], g.x(), g.z(), 20.0, 70.0) : pull(x, z[j], g.x(), g.z(), 22.0, 80.0);
                    fk[j] = fk[j] + ((float) g.floor() - fk[j]) * p;
                }
            for (int j = 0; j < n; j++) {
                float a = 1f - rampF(fk[j] - lb[j], -5, 5), b = rampF(fk[j] - hb[j], -5, 5);
                wdK[j] = a;
                wbK[j] = b;
                whK[j] = clipF(1f - a - b, 0f, 1f);
            }
        }
    }

    /** How far a column looks for its landings. */
    private static final double GATE_REACH = 90;

    /** Each column's nearest landing of either kind, where the row lies near any at all (few do). */
    private void gates(int wx, int z0, int n) {
        gates = !plan.gates.near(wx, z0 + 0.5 * n, GATE_REACH + 0.5 * n + 1).isEmpty();
        if (!gates) return;
        if (entry == null) {
            entry = new GardensGates.Gate[z.length];
            exit = new GardensGates.Gate[z.length];
        }
        double x = wx;
        for (int j = 0; j < n; j++) {
            entry[j] = null;
            exit[j] = null;
            double de = 1e9, dx = 1e9;
            for (GardensGates.Gate g : plan.gates.near(x, z[j], GATE_REACH)) {
                double d = Math.hypot(g.x() - x, g.z() - z[j]);
                if (g.entry() && d < de) { de = d; entry[j] = g; }
                if (!g.entry() && d < dx) { dx = d; exit[j] = g; }
            }
        }
    }

    // ============================================================================================ the rooms

    /** Whether storey k works out a style anywhere on the row, and from where to where ({@link #from}, {@link #to}). */
    private boolean span(boolean always, boolean never, float[] weight, int n) {
        if (always) {
            from = 0;
            to = n;
            return n > 0;
        }
        from = n;
        to = 0;
        if (never) return false;
        for (int j = 0; j < n; j++)
            if (weight[j] > 0f) {
                if (from == n) from = j;
                to = j + 1;
            }
        return to > 0;
    }

    private int from, to;

    /** Where the row has halls on any storey, how big they may be there. */
    private void big(double x, int n) {
        boolean always = false;
        for (int k = 0; k < K; k++) always |= plan.halls[k];
        int lo = always ? 0 : n, hi = always ? n : 0;
        for (int k = 0; k < K && !always; k++)
            if (span(false, false, wh[k], n)) {
                lo = Math.min(lo, from);
                hi = Math.max(hi, to);
            }
        Arrays.fill(big, 0, n, 0f);
        if (hi <= lo) return;
        fbm2(plan.P600, x, 210.0, 2, lo, hi);
        for (int j = lo; j < hi; j++) {
            boolean any = always;
            for (int k = 0; k < K && !any; k++) any = plan.hallsHere(k, wh[k][j]);
            if (any) big[j] = rampF((float) v[j], -0.3, 0.6);
        }
    }

    /** The two distances of storey k's tunnels, as columns' noise lines give them (far1, far2). */
    private void tunnels(int k, double x, int n) {
        for (int j = 0; j < n; j++) ax[j] = x + 12.0 * wa90[j];
        for (int j = 0; j < n; j++) bz[j] = z[j] + 12.0 * wb90[j];
        if (plan.patch) {
            for (int j = 0; j < n; j++) {
                far1[j] = zld(plan.PT1[k], TUN_SCALE, ax[j], bz[j]);
                far2[j] = zld(plan.PT2[k], TUN_SCALE * 92.0 / 70.0, ax[j], bz[j]);
            }
            return;
        }
        noise.zeroLine(plan.PT1[k], TUN_SCALE, ax, bz, 0, n, far1);
        noise.zeroLine(plan.PT2[k], TUN_SCALE * 92.0 / 70.0, ax, bz, 0, n, far2);
    }

    /** A tunnel's half width at a column. */
    private float width(int k, double x, double z) { return 2.4f * (1f + 0.35f * (float) GardensNoise.n2(plan.PTW[k], x / 24.0, z / 24.0)); }

    private static final float NOT_HERE = -9f;

    /** Storey k's room noise. */
    private void halls(int k, double x, int n) {
        float[] o = m0[k], w = wh[k];
        boolean always = plan.halls[k];
        if (!span(always, false, w, n)) {
            Arrays.fill(o, 0, n, NOT_HERE);
            return;
        }
        Arrays.fill(o, 0, from, NOT_HERE);
        Arrays.fill(o, to, n, NOT_HERE);
        warped(plan.PM0[k], x, 16.0, wa90, wb90, 56.0, 3, from, to);
        for (int j = from; j < to; j++)
            o[j] = always || w[j] > 0f ? (float) v[j] - 0.14f + 0.18f * big[j] - 0.6f * (1f - w[j]) : NOT_HERE;
    }

    /** Storey k's bed noise. */
    private void beds(int k, double x, int n) {
        float[] o = mb[k], w = wb[k];
        boolean always = plan.beds[k];
        if (!span(always, k == 0, w, n)) {
            Arrays.fill(o, 0, n, NOT_HERE);
            return;
        }
        Arrays.fill(o, 0, from, NOT_HERE);
        Arrays.fill(o, to, n, NOT_HERE);
        warped(plan.PMB[k], x, 18.0, wa110, wb110, 85.0, 3, from, to);
        for (int j = from; j < to; j++) {
            if (!always && !(w[j] > 0f)) {
                o[j] = NOT_HERE;
                continue;
            }
            float m = (float) v[j] + 0.10f - 0.6f * (1f - w[j]);
            if (k == K - 1) {
                // the top storey's beds fade where its floor rises over its base, under the top's cap
                GardensGates.Gate g = gates ? entry[j] : null;
                if (g != null) {
                    float inner6 = pull(x, z[j], g.x(), g.z(), 10.0, 21.0);
                    float ring6 = pull(x, z[j], g.x(), g.z(), 30.0, 44.0) - inner6;
                    m = m - 0.6f * rampF(f[k][j] - BASES[K - 1], 0, 6) + 0.3f * inner6 - 0.6f * ring6;
                } else m = m - 0.6f * rampF(f[k][j] - BASES[K - 1], 0, 6);
            }
            o[j] = m;
        }
    }

    // ============================================================================================ the two modes

    /** What {@link #columns} works out: every field of {@link GardensPlan.Col}, for every storey. */
    void columns(int wx, int z0, int n) {
        double x = wx;
        frame(wx, z0, n);
        n2(plan.P611, x, 17.0, 0.0, 0.0, n, v);
        for (int j = 0; j < n; j++) hot[j] = hl[j] + 0.5f * (float) v[j];
        fbm2(plan.P602, x, 80.0, 2, 0, n);
        for (int j = 0; j < n; j++) mound[j] = (float) v[j];
        n2(plan.P603, x, 26.0, 0.0, 0.0, n, v);
        for (int j = 0; j < n; j++) mound[j] = (float) Math.pow(rampF(mound[j] + 0.45f * (float) v[j], -0.05, 0.55), (double) 1.4f);
        big(x, n);
        for (int k = 0; k < K; k++) {
            tunnels(k, x, n);
            n2(plan.PTW[k], x, 24.0, 0.0, 0.0, n, v);
            for (int j = 0; j < n; j++) tw[k][j] = 2.4f * (1f + 0.35f * (float) v[j]);
            for (int j = 0; j < n; j++) td[k][j] = Math.min((float) far1[j], (float) far2[j] + 0.5f);
            halls(k, x, n);
            Arrays.fill(cv[k], 0, n, 1f);
            if (span(plan.halls[k], false, wh[k], n)) {
                fbm2(plan.PCV[k], x, 20.0, 2, from, to);
                for (int j = from; j < to; j++) if (plan.hallsHere(k, wh[k][j])) cv[k][j] = 1f + 0.25f * (float) v[j];
            }
            beds(k, x, n);
            Arrays.fill(pil[k], 0, n, 1f);
            Arrays.fill(col[k], 0, n, 0f);
            Arrays.fill(hn[k], 0, n, 4.6f);
            if (span(plan.beds[k], k == 0, wb[k], n)) {
                int a = from, b = to;
                fbm2(plan.PPIL[k], x, 10.0, 2, a, b);
                for (int j = a; j < b; j++) if (plan.bedsHere(k, wb[k][j])) pil[k][j] = (float) v[j];
                if (COLONNADES[k]) {
                    fbm2(plan.PCOL[k], x, 120.0, 2, a, b);
                    for (int j = a; j < b; j++) if (plan.bedsHere(k, wb[k][j])) col[k][j] = rampF((float) v[j], 0.22, 0.55);
                }
                fbm2(plan.PHN[k], x, 50.0, 2, a, b);
                for (int j = a; j < b; j++) if (plan.bedsHere(k, wb[k][j])) hn[k][j] = 4.6f + 5.9f * rampF((float) v[j], -0.35, 0.45);
            }
        }
        n2(plan.P3958, x, 9.0, 0.0, 0.0, n, v);
        for (int j = 0; j < n; j++) cap6[j] = CAP_TOP + 1.5f * (float) v[j];
    }

    /** The widest a tunnel's half width can get ({@link GardensRock#N3_MAX}, the 2D noise's gain and the width's own), a hair over. */
    private static final float WIDEST = 2.4f * (1f + 0.35f * 1.25f * (float) GardensRock.N3_MAX) + 0.01f;

    /**
     * The three bits a storey that the tier-0 tiles keep of a row's columns, into {@code bits[o..]} (storey k's room noise
     * above zero at bit k, a tunnel at bit 8 + k, a bed sheet at bit 16 + k), and into {@code rooms[k][o..]}, where it is
     * not null, storey k's room noise itself. What cannot change them is left out: a tunnel's width where no width would
     * make one, pillars and colonnades where the bed noise is not above zero.
     */
    void bits(int wx, int z0, int n, int[] bits, int o, float[][] rooms) {
        double x = wx;
        frame(wx, z0, n);
        big(x, n);
        Arrays.fill(bits, o, o + n, 0);
        for (int k = 0; k < K; k++) {
            tunnels(k, x, n);
            for (int j = 0; j < n; j++) {
                float near = Math.min((float) far1[j], (float) far2[j] + 0.5f);
                if (near < WIDEST && near < width(k, x, z[j])) bits[o + j] |= 1 << (8 + k);
            }
            halls(k, x, n);
            float[] m = m0[k];
            for (int j = 0; j < n; j++) if (m[j] > 0f) bits[o + j] |= 1 << k;
            if (rooms[k] != null) System.arraycopy(m, 0, rooms[k], o, n);
            beds(k, x, n);
            float[] b = mb[k];
            for (int j = 0; j < n; j++) {
                if (!(b[j] > 0f)) continue;
                if ((float) GardensNoise.fbm2(plan.PPIL[k], x / 10.0, z[j] / 10.0, 2) < 0.42f
                        || COLONNADES[k] && rampF((float) GardensNoise.fbm2(plan.PCOL[k], x / 120.0, z[j] / 120.0, 2), 0.22, 0.55) > 0.35f)
                    bits[o + j] |= 1 << (16 + k);
            }
        }
    }
}
