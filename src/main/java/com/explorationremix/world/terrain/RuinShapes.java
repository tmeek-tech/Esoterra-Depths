package com.explorationremix.world.terrain;

import java.util.Random;

/**
 * The shapes of the surface ruins (0.38.7, {@link SurfaceRuins}): each kind of ruin drawn block by block from its seed,
 * with no Minecraft, so the planner, the tests and the game all draw the same one.
 *
 * <p>A shape has two layers of blocks over its footprint. The <b>standing</b> layer ({@link Design#rigid}) is set by rows
 * counted from the ruin's base, the ground under its middle: row 0 is the course flush with the ground, the walls rise
 * from it, and the rows under it are the buried room. Where the ground under a standing block lies lower than the base,
 * the game fills the gap with footing (a few blocks at most) and leaves the column out past that; where it lies higher,
 * the bottom of the wall is buried, as a ruin's uphill side is. The <b>lying</b> layer ({@link Design#drape}) is set by
 * rows counted from each column's own ground (0 in the ground's top block, 1 on it): paving, the lines of old
 * foundations, fallen stones and fallen columns, which follow the land wherever it goes.
 *
 * <p>Codes name a part, not a block: the game picks the block from the ruin's stone (worn stone bricks, sandstone in the
 * deserts, red sandstone in the badlands) and wears it there (mossy, cracked), so the shapes hold only the masonry.
 * Facings are 0 east, 1 south, 2 west, 3 north; a stair faces the way it climbs.
 */
public final class RuinShapes {
    private RuinShapes() {}

    public static final byte NONE = 0, AIR = 1, BRICK = 2, COBBLE = 3, PAVE = 4, CHISELED = 5, GLYPH = 6, COLUMN = 7,
            SLAB = 8, SLAB_TOP = 9, WALL = 10, RUBBLE = 11, GRAVEL = 12, COBWEB = 13, CANDLE = 14, FOOTING = 15;
    /** A stair: {@code STAIRS + facing}, {@code + 4} upside down. */
    public static final byte STAIRS = 16;
    /** A chest: {@code CHEST + facing} (the way its front looks). */
    public static final byte CHEST = 24;

    /** The lying layer's rows: from two under the ground's top block to three over it. */
    public static final int DLO = -2, DHI = 3;
    /** The buried room's rows under the base: its floor, its ceiling. */
    public static final int CRYPT_FLOOR = -5, CRYPT_CEIL = -1;

    public static boolean stairs(byte c) { return c >= STAIRS && c < STAIRS + 8; }

    public static boolean chest(byte c) { return c >= CHEST && c < CHEST + 4; }

    /** Whether a code sets a block that stands (not air, a web or a candle, which need something under or beside them). */
    public static boolean solid(byte c) { return c != NONE && c != AIR && c != COBWEB && c != CANDLE; }

    // =================================================================================================== the design

    /** A ruin's blocks, turned as it lies in the world: x east, z south, over its footprint {@code w} by {@code d}. */
    public static final class Design {
        public final int w, d, lo, hi;
        private final byte[] rigid, drape;
        /** The buried room's box in the footprint (x0, z0, x1, z1), or null without one. */
        public int[] crypt;
        /** Where the chest stands (x, row, z, lying 1 or standing 0), or null. */
        public int[] chestAt;

        Design(int w, int d, int lo, int hi) {
            this.w = w;
            this.d = d;
            this.lo = lo;
            this.hi = hi;
            rigid = new byte[w * d * (hi - lo + 1)];
            drape = new byte[w * d * (DHI - DLO + 1)];
        }

        public boolean in(int x, int z) { return x >= 0 && z >= 0 && x < w && z < d; }

        /** The standing block at (x, row, z), {@link #NONE} outside. */
        public byte rigid(int x, int y, int z) {
            if (!in(x, z) || y < lo || y > hi) return NONE;
            return rigid[((y - lo) * d + z) * w + x];
        }

        /** The lying block at (x, z), {@code r} rows over the column's ground ({@link #NONE} outside). */
        public byte drape(int x, int r, int z) {
            if (!in(x, z) || r < DLO || r > DHI) return NONE;
            return drape[((r - DLO) * d + z) * w + x];
        }

        void setRigid(int x, int y, int z, byte c) {
            if (in(x, z) && y >= lo && y <= hi) rigid[((y - lo) * d + z) * w + x] = c;
        }

        void setDrape(int x, int r, int z, byte c) {
            if (in(x, z) && r >= DLO && r <= DHI) drape[((r - DLO) * d + z) * w + x] = c;
        }

        /** Whether anything stands or lies in column (x, z). */
        public boolean used(int x, int z) {
            if (!in(x, z)) return false;
            for (int y = lo; y <= hi; y++) if (rigid(x, y, z) != NONE) return true;
            for (int r = DLO; r <= DHI; r++) if (drape(x, r, z) != NONE) return true;
            return false;
        }

        /** Whether anything stands in column (x, z). */
        public boolean standing(int x, int z) {
            if (!in(x, z)) return false;
            for (int y = lo; y <= hi; y++) if (rigid(x, y, z) != NONE) return true;
            return false;
        }

        /** The highest row a standing block reaches in column (x, z) (row 0 for none), the buried room left out. */
        public int top(int x, int z) {
            for (int y = hi; y >= 0; y--) if (solid(rigid(x, y, z))) return y;
            return 0;
        }

        /** How many blocks stand or lie in it. */
        public int count() {
            int n = 0;
            for (byte b : rigid) if (solid(b)) n++;
            for (byte b : drape) if (solid(b)) n++;
            return n;
        }

        /** This design turned {@code t} quarter turns clockwise (seen from above: east to south). */
        Design turn(int t) {
            t &= 3;
            if (t == 0) return this;
            Design o = (t & 1) == 0 ? new Design(w, d, lo, hi) : new Design(d, w, lo, hi);
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    int[] q = turned(x, z, t);
                    for (int y = lo; y <= hi; y++) o.setRigid(q[0], y, q[1], turnCode(rigid(x, y, z), t));
                    for (int r = DLO; r <= DHI; r++) o.setDrape(q[0], r, q[1], turnCode(drape(x, r, z), t));
                }
            if (crypt != null) {
                int[] a = turned(crypt[0], crypt[1], t), b = turned(crypt[2], crypt[3], t);
                o.crypt = new int[]{Math.min(a[0], b[0]), Math.min(a[1], b[1]), Math.max(a[0], b[0]), Math.max(a[1], b[1])};
            }
            if (chestAt != null) {
                int[] q = turned(chestAt[0], chestAt[2], t);
                o.chestAt = new int[]{q[0], chestAt[1], q[1], chestAt[3]};
            }
            return o;
        }

        private int[] turned(int x, int z, int t) {
            int W = w, D = d;
            for (int i = 0; i < t; i++) {
                int nx = D - 1 - z, nz = x;
                x = nx;
                z = nz;
                int s = W;
                W = D;
                D = s;
            }
            return new int[]{x, z};
        }

        private static byte turnCode(byte c, int t) {
            if (stairs(c)) return (byte) (STAIRS + ((c - STAIRS) & 4) + (((c - STAIRS) + t) & 3));
            if (chest(c)) return (byte) (CHEST + (((c - CHEST) + t) & 3));
            return c;
        }
    }

    // =================================================================================================== the kinds

    /** The ruin of a kind drawn from its seed and turned; {@code flags} as {@link SurfaceRuins.Site#flags}. */
    public static Design design(SurfaceRuins.Kind kind, long seed, int turn, int flags, boolean tall) {
        Pen p = new Pen(new Random(seed ^ 0x2545F4914F6CDD1DL), flags, tall);
        Design d = switch (kind) {
            case OUTLINE -> p.outline();
            case STUMPS -> p.stumps();
            case FALLEN_COLUMN -> p.fallenColumn();
            case RUBBLE -> p.rubbleHeap();
            case PAVING -> p.paving();
            case STEPS -> p.steps();
            case WELL -> p.well();
            case WALL_LINE -> p.wallLine();
            case PLINTH -> p.plinth();
            case CORNER -> p.corner();
            case ARCH -> p.arch();
            case DOOR_WALL -> p.doorWall();
            case COLONNADE -> p.colonnade();
            case ROOM -> p.room();
            case SHRINE -> p.shrine();
            case TOWER -> p.tower();
            case HALL -> p.hall();
            case RING -> p.ring();
            case MILESTONE -> p.milestone();
            case PATH, ROAD -> throw new IllegalArgumentException("a way has no design");
        };
        return d.turn(turn);
    }

    /** Draws one ruin: the seed's random choices, the site's flags, and the canvas once its size is known. */
    static final class Pen {
        final Random r;
        final boolean chest, glyph, crypt, tall;
        Design c;

        Pen(Random r, int flags, boolean tall) {
            this.r = r;
            this.chest = (flags & SurfaceRuins.CHEST) != 0;
            this.glyph = (flags & SurfaceRuins.GLYPH) != 0;
            this.crypt = (flags & SurfaceRuins.CRYPT) != 0;
            this.tall = tall;
        }

        int between(int a, int b) { return a + r.nextInt(b - a + 1); }

        boolean chance(double p) { return r.nextDouble() < p; }

        byte carving() { return glyph ? GLYPH : CHISELED; }

        // ------------------------------------------------------------------------------------- drawing helpers

        void up(int x, int y, int z, byte b) { c.setRigid(x, y, z, b); }

        void lie(int x, int r, int z, byte b) { c.setDrape(x, r, z, b); }

        /**
         * Heights along a wall of {@code n} columns: a smooth random line between {@code lo} and {@code hi} with a
         * block's jag, so a broken top steps up and down in runs instead of every column.
         */
        int[] profile(int n, int lo, int hi) {
            int k = n / 3 + 3;
            double[] cp = new double[k];
            for (int i = 0; i < k; i++) cp[i] = lo + r.nextDouble() * (hi - lo + 0.99);
            int[] h = new int[n];
            for (int i = 0; i < n; i++) {
                double t = i / 3.0;
                int a = (int) t;
                double f = t - a;
                f = f * f * (3 - 2 * f);
                double v = cp[a] * (1 - f) + cp[a + 1] * f + (r.nextDouble() - 0.5) * 0.8;
                h[i] = (int) Math.max(lo, Math.min(hi, Math.floor(v)));
            }
            return h;
        }

        /** Heights falling away to {@code end} over the last {@code fall} columns at both ends, as broken walls do. */
        int[] fallOff(int[] h, int end, int fall) {
            for (int i = 0; i < h.length; i++) {
                int e = Math.min(i, h.length - 1 - i);
                if (e < fall) h[i] = Math.min(h[i], end + (int) Math.round((h[i] - end) * (e + 0.5) / fall));
            }
            return h;
        }

        /**
         * A standing wall column at (x, z): the flush course, then {@code h} rows over it; its top worn to a slab or a
         * thin post now and then.
         */
        void wallColumn(int x, int z, int h) {
            up(x, 0, z, BRICK);
            for (int y = 1; y <= h; y++) up(x, y, z, BRICK);
            if (h >= 2) {
                double q = r.nextDouble();
                if (q < 0.2) up(x, h, z, SLAB);
                else if (q < 0.27) up(x, h, z, WALL);
            }
        }

        /** A wall along a line from (x, z), {@code n} columns in steps (dx, dz), with the heights given. */
        void wall(int x, int z, int dx, int dz, int[] h) {
            for (int i = 0; i < h.length; i++) wallColumn(x + dx * i, z + dz * i, h[i]);
        }

        /** Takes the blocks out of rows lo..hi of column (x, z) (a doorway, a window, a breach). */
        void open(int x, int z, int lo, int hi) {
            for (int y = lo; y <= hi; y++) up(x, y, z, NONE);
        }

        /**
         * Stones fallen round the standing columns: on the ground within two blocks of a column, more of them beside
         * taller columns, now and then one sunk into the ground. {@code share} scales them all.
         */
        void rubbleRound(double share) {
            int w = c.w, d = c.d;
            int[][] tops = new int[w][d];
            for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) tops[x][z] = c.standing(x, z) ? c.top(x, z) : -1;
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    if (tops[x][z] >= 0 || c.drape(x, 1, z) != NONE || c.drape(x, 0, z) != NONE) continue;
                    double p = 0;
                    for (int ox = -2; ox <= 2; ox++)
                        for (int oz = -2; oz <= 2; oz++) {
                            int nx = x + ox, nz = z + oz;
                            if (!c.in(nx, nz) || tops[nx][nz] <= 0) continue;
                            int dist = Math.max(Math.abs(ox), Math.abs(oz));
                            p = Math.max(p, tops[nx][nz] * (dist == 1 ? 0.075 : 0.03));
                        }
                    if (p <= 0 || !chance(Math.min(0.55, p * share))) continue;
                    if (chance(0.18)) lie(x, 0, z, COBBLE);
                    else lie(x, 1, z, RUBBLE);
                }
        }

        /** A scatter of fallen stones round (x, z) within radius rad: {@code n} tries. */
        void scatter(int x, int z, int rad, int n) {
            for (int i = 0; i < n; i++) {
                int px = x + between(-rad, rad), pz = z + between(-rad, rad);
                if (!c.in(px, pz) || c.standing(px, pz) || c.drape(px, 1, pz) != NONE) continue;
                lie(px, 1, pz, RUBBLE);
            }
        }

        /** Paving over a rectangle, flush with the ground, with {@code gaps} of it missing where grass took it back. */
        void pave(int x0, int z0, int x1, int z1, double gaps) {
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    if (c.standing(x, z) || chance(gaps)) continue;
                    lie(x, 0, z, PAVE);
                }
        }

        /** A stone chest flush in the ground at (x, z), its front facing {@code f} (when the site holds the chest). */
        void floorChest(int x, int z, int f) {
            if (!chest) return;
            lie(x, 1, z, NONE);
            lie(x, 0, z, (byte) (CHEST + (f & 3)));
            c.chestAt = new int[]{x, 0, z, 1};
        }

        // ------------------------------------------------------------------------------------- low traces

        /** The line of an old house's foundations in the grass, flush with it, broken in runs; a stub or two stands. */
        Design outline() {
            int iw = between(5, 10), id = between(5, 8);
            c = new Design(iw + 2, id + 2, 0, 2);
            int x0 = 1, z0 = 1, x1 = iw, z1 = id;
            int per = 2 * (iw + id) - 4;
            int[] keep = profile(per, 0, 3);
            int k = 0;
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) {
                if (x != x0 && x != x1 && z != z0 && z != z1) continue;
                if (keep[k++ % per] > 0) lie(x, 0, z, chance(0.15) ? COBBLE : BRICK);
            }
            // a doorway's gap in one long side
            int door = between(x0 + 2, x1 - 2);
            lie(door, 0, z1, NONE);
            lie(door + 1 > x1 - 1 ? door - 1 : door + 1, 0, z1, NONE);
            // an inner wall's line across a big one
            if (iw >= 8 && chance(0.5)) {
                int xm = between(x0 + 3, x1 - 3);
                for (int z = z0 + 1; z < z1; z++) if (chance(0.7)) lie(xm, 0, z, BRICK);
            }
            // a stub or two still standing a block or two over the line
            int stubs = between(1, 2);
            for (int i = 0; i < stubs; i++) {
                int x = chance(0.5) ? x0 : x1, z = chance(0.5) ? z0 : z1;
                if (chance(0.5)) { x = between(x0, x1); z = chance(0.5) ? z0 : z1; }
                lie(x, 0, z, BRICK);
                lie(x, 1, z, BRICK);
                if (chance(0.3)) lie(x, 2, z, chance(0.5) ? SLAB : BRICK);
            }
            scatter(c.w / 2, c.d / 2, Math.max(c.w, c.d) / 2, 4);
            if (chest) floorChest(x0 + 1, z0 + 1, 1);
            return c;
        }

        /** Two to four column stumps in a row, a drum fallen by one, on what is left of their paving. */
        Design stumps() {
            int k = between(2, 4), gap = 3, len = gap * (k - 1) + 1;
            c = new Design(len + 4, 5, 0, 2);
            boolean paved = chance(0.5);
            if (paved) pave(1, 1, len + 2, 3, 0.45);
            for (int i = 0; i < k; i++) {
                int x = 2 + gap * i, h = between(1, 2);
                lie(x, 0, 2, BRICK);
                for (int y = 1; y <= h; y++) lie(x, y, 2, COLUMN);
                if (h == 2 && chance(0.35)) lie(x, 2, 2, SLAB);
            }
            // a drum rolled off one of them
            int i = r.nextInt(k), x = 2 + gap * i;
            int side = chance(0.5) ? 1 : 3;
            lie(x + (chance(0.5) ? 1 : -1), 1, side, COLUMN);
            if (chance(0.4)) lie(x, 1, side == 1 ? 0 : 4, RUBBLE);
            return c;
        }

        /** A column broken at its foot and lying in the grass, its drums apart and half sunk, its capital at the end. */
        Design fallenColumn() {
            int len = between(3, 6);
            c = new Design(len + 5, 3, 0, 2);
            int h = between(0, 2);
            lie(1, 0, 1, BRICK);
            for (int y = 1; y <= h; y++) lie(1, y, 1, COLUMN);
            if (h == 0) lie(1, 1, 1, SLAB);
            for (int i = 0; i < len; i++) {
                int x = 3 + i;
                if (i > 0 && chance(0.2)) continue; // the drums came apart
                lie(x, chance(0.3) ? 0 : 1, 1, COLUMN);
            }
            lie(3 + len, chance(0.5) ? 1 : 0, 1, CHISELED);
            if (chance(0.5)) lie(3 + len, 1, chance(0.5) ? 0 : 2, RUBBLE);
            return c;
        }

        /** A low heap of fallen stones in the grass, some of them sunk. */
        Design rubbleHeap() {
            int rad = between(2, 3), n = 2 * rad + 3;
            c = new Design(n, n, 0, 2);
            double cx = (n - 1) / 2.0 + (r.nextDouble() - 0.5), cz = (n - 1) / 2.0 + (r.nextDouble() - 0.5);
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++) {
                    double dd = Math.hypot(x - cx, z - cz) / (rad + 0.5);
                    if (dd > 1) continue;
                    double p = 1 - dd + (r.nextDouble() - 0.5) * 0.5;
                    if (p < 0.25) continue;
                    if (chance(0.25)) lie(x, 0, z, COBBLE);
                    else lie(x, 1, z, RUBBLE);
                    if (p > 0.75 && chance(0.4)) lie(x, 2, z, RUBBLE);
                }
            return c;
        }

        /** A broken stretch of an old floor flush with the grass, worn away at its edges. */
        Design paving() {
            int w = between(6, 10), d = between(5, 9);
            c = new Design(w + 2, d + 2, 0, 2);
            double[] edge = new double[4];
            for (int i = 0; i < 4; i++) edge[i] = r.nextDouble();
            for (int x = 1; x <= w; x++)
                for (int z = 1; z <= d; z++) {
                    // the worn edges: in from each side by a wobbling margin
                    double m = Math.min(Math.min(x - 1, w - x), Math.min(z - 1, d - z));
                    double wob = 0.6 + 1.6 * Math.abs(Math.sin(x * 0.9 + edge[0] * 6) * Math.cos(z * 0.8 + edge[1] * 6));
                    if (m + 0.5 < wob * r.nextDouble() * 1.6) continue;
                    if (chance(0.2)) continue;
                    lie(x, 0, z, PAVE);
                }
            // a slab or a block left lying on it, a stub at one corner
            scatter(c.w / 2, c.d / 2, 3, 2);
            if (chance(0.45)) {
                int x = chance(0.5) ? 1 : w, z = chance(0.5) ? 1 : d;
                lie(x, 0, z, BRICK);
                lie(x, 1, z, chance(0.5) ? BRICK : SLAB);
            }
            if (chance(0.35)) lie(c.w / 2, 0, c.d / 2, CHISELED);
            return c;
        }

        /** A short flight of steps climbing to a landing that leads nowhere now, its cheeks broken. */
        Design steps() {
            int n = between(2, 3), width = between(2, 3);
            int land = 2;
            c = new Design(width + 4, n + land + 3, 0, n + 1);
            int x0 = 2, x1 = x0 + width - 1;
            for (int i = 0; i < n; i++) {
                int z = 1 + i;
                for (int x = x0; x <= x1; x++) {
                    up(x, 0, z, BRICK);
                    for (int y = 1; y <= i; y++) up(x, y, z, BRICK);
                    up(x, i + 1, z, (byte) (STAIRS + 1)); // climbing south
                }
            }
            for (int z = 1 + n; z < 1 + n + land; z++)
                for (int x = x0; x <= x1; x++) {
                    up(x, 0, z, BRICK);
                    for (int y = 1; y <= n; y++) up(x, y, z, BRICK);
                }
            // the cheeks, a block over the steps where they still stand
            for (int z = 1; z < 1 + n + land; z++) {
                int top = Math.min(n, z) + 1;
                for (int x : new int[]{x0 - 1, x1 + 1}) {
                    if (chance(0.35)) continue;
                    up(x, 0, z, BRICK);
                    int h = Math.max(0, top - (chance(0.5) ? 1 : 0));
                    for (int y = 1; y <= h; y++) up(x, y, z, BRICK);
                }
            }
            // a step broken away
            if (chance(0.5)) {
                int x = between(x0, x1), i = r.nextInt(n);
                up(x, i + 1, 1 + i, NONE);
                lie(x, 1, 0, RUBBLE);
            }
            rubbleRound(0.6);
            return c;
        }

        /** An old well filled in: its ring of stones round a dip of gravel, a post of its frame standing. */
        Design well() {
            c = new Design(5, 5, 0, 2);
            for (int x = 1; x <= 3; x++)
                for (int z = 1; z <= 3; z++) {
                    if (x == 2 && z == 2) {
                        lie(x, 0, z, AIR);
                        lie(x, -1, z, GRAVEL);
                        continue;
                    }
                    lie(x, 0, z, chance(0.2) ? COBBLE : BRICK);
                    if (chance(0.55)) lie(x, 1, z, chance(0.25) ? SLAB : BRICK);
                }
            if (chance(0.6)) {
                int x = chance(0.5) ? 1 : 3, z = chance(0.5) ? 1 : 3;
                lie(x, 1, z, WALL);
                lie(x, 2, z, WALL);
            }
            scatter(2, 2, 2, 3);
            return c;
        }

        /** A buried wall's line: mostly flush with the grass, a block over it here and there, jogging once. */
        Design wallLine() {
            int len = between(6, 12);
            c = new Design(len + 2, 4, 0, 2);
            int jog = chance(0.5) ? between(2, len - 2) : len + 9, z = 1;
            int[] h = profile(len, 0, 2);
            for (int i = 0; i < len; i++) {
                if (i == jog) z = 2;
                int x = 1 + i;
                if (chance(0.15)) continue;
                lie(x, 0, z, chance(0.2) ? COBBLE : BRICK);
                if (h[i] >= 1) lie(x, 1, z, BRICK);
                if (h[i] >= 2 && chance(0.4)) lie(x, 2, z, chance(0.5) ? SLAB : BRICK);
            }
            for (int i = 0; i < len; i++) if (chance(0.12)) lie(1 + i, 1, chance(0.5) ? 0 : 3, RUBBLE);
            return c;
        }

        /** A plinth or altar stone on its own on a ring of old paving. */
        Design plinth() {
            c = new Design(5, 5, 0, 3);
            pave(1, 1, 3, 3, 0.3);
            lie(2, 0, 2, BRICK);
            lie(2, 1, 2, carving());
            if (chance(0.5)) lie(2, 2, 2, SLAB);
            scatter(2, 2, 2, 2);
            if (chest) floorChest(chance(0.5) ? 1 : 3, 3, 1);
            return c;
        }

        /**
         * A milestone by an old road (0.39.1): a short post of dressed stone on its footing, its carved head on top (a
         * glyph stone now and then); some broken off at the foot, the post lying in the grass beside it, a few only a
         * stub with the head lying by it.
         */
        Design milestone() {
            double q = r.nextDouble();
            if (q < 0.6) {
                c = new Design(3, 3, 0, 3);
                lie(1, 0, 1, BRICK);
                int h = between(1, 2);
                for (int y = 1; y <= h; y++) lie(1, y, 1, chance(0.75) ? COLUMN : BRICK);
                lie(1, h + 1, 1, carving());
                if (chance(0.4)) lie(chance(0.5) ? 0 : 2, 1, chance(0.5) ? 0 : 2, RUBBLE);
                return c;
            }
            if (q < 0.88) {
                // fallen: the stub at one end, the post lying from it, its head at the far end, half sunk now and then
                c = new Design(5, 3, 0, 2);
                lie(0, 0, 1, BRICK);
                lie(0, 1, 1, chance(0.5) ? COLUMN : SLAB);
                lie(1, chance(0.3) ? 0 : 1, 1, COLUMN);
                if (chance(0.75)) lie(2, chance(0.3) ? 0 : 1, 1, COLUMN);
                lie(3, chance(0.4) ? 0 : 1, 1, carving());
                if (chance(0.4)) lie(4, 1, chance(0.5) ? 0 : 2, RUBBLE);
                return c;
            }
            // only a stub, its post gone, its head lying in the grass beside it
            c = new Design(3, 3, 0, 2);
            lie(1, 0, 1, BRICK);
            lie(1, 1, 1, chance(0.5) ? COLUMN : SLAB);
            int side = r.nextInt(4);
            lie(side == 0 ? 2 : side == 2 ? 0 : 1, chance(0.5) ? 0 : 1, side == 1 ? 2 : side == 3 ? 0 : 1, carving());
            scatter(1, 1, 1, 2);
            return c;
        }

        // ------------------------------------------------------------------------------------- broken walls

        /** Two walls meeting at a corner, highest there and falling away along both arms; a window in the long one. */
        Design corner() {
            int a = between(4, 7), b = between(4, 7);
            int hc = between(3, 4);
            c = new Design(a + 3, b + 3, 0, hc + 1);
            int[] ha = profile(a, 1, hc), hb = profile(b, 1, hc);
            // highest at the corner, falling to the arms' ends
            for (int i = 0; i < a; i++) ha[i] = Math.max(1, Math.min(ha[i], hc - i * hc / (a + 1) + (i == 0 ? 0 : r.nextInt(2))));
            for (int i = 0; i < b; i++) hb[i] = Math.max(1, Math.min(hb[i], hc - i * hc / (b + 1) + (i == 0 ? 0 : r.nextInt(2))));
            ha[0] = hb[0] = hc;
            wall(1, 1, 1, 0, ha);
            wall(1, 1, 0, 1, hb);
            int[] arm = a >= b ? ha : hb;
            int win = between(2, arm.length - 2);
            if (arm[win] >= 3) {
                if (a >= b) open(1 + win, 1, 2, 2);
                else open(1, 1 + win, 2, 2);
            }
            // a short inner wall off one arm
            if (chance(0.3)) {
                int at = between(2, a - 1);
                int[] h = fallOff(profile(2, 1, 2), 1, 1);
                wall(1 + at, 2, 0, 1, h);
            }
            rubbleRound(1.0);
            if (chest) floorChest(2, 2, 1);
            return c;
        }

        /** An archway standing on its own, sometimes half fallen; low stubs of the walls it stood in. */
        Design arch() {
            int h = between(3, 4);
            c = new Design(9, 5, 0, h + 2);
            int z = 2, xl = 2, xr = 6;
            for (int y = 0; y <= h; y++) {
                up(xl, y, z, BRICK);
                up(xr, y, z, BRICK);
            }
            // the arch: upside-down stairs at its shoulders, the keystone, the course over it
            up(xl + 1, h, z, (byte) (STAIRS + 4 + 2));
            up(xr - 1, h, z, (byte) (STAIRS + 4 + 0));
            byte key = chance(0.5) || glyph ? carving() : SLAB_TOP;
            up(xl + 2, h, z, key);
            for (int x = xl; x <= xr; x++) if (chance(0.7)) up(x, h + 1, z, chance(0.25) ? SLAB : BRICK);
            if (chance(0.45)) {
                // half fallen: one pier broken low, the arch gone over it, its stones on the ground
                boolean left = chance(0.5);
                int px = left ? xl : xr, sx = left ? xl + 1 : xr - 1;
                int keep = between(1, 2);
                for (int y = keep + 1; y <= h + 1; y++) up(px, y, z, NONE);
                up(sx, h, z, NONE);
                up(sx, h + 1, z, NONE);
                up(xl + 2, h, z, NONE);
                up(xl + 2, h + 1, z, NONE);
                // a carved keystone lies where it fell, face up in the grass
                lie(xl + 2, 1, z + (chance(0.5) ? 1 : -1), key == SLAB_TOP ? RUBBLE : key);
                lie(px + (left ? -1 : 1), 1, z + 1, RUBBLE);
            }
            // the walls' stubs either side
            for (int x : new int[]{1, 0}) if (chance(0.6)) { up(x, 0, z, BRICK); if (x == 1) up(x, 1, z, BRICK); }
            for (int x : new int[]{7, 8}) if (chance(0.6)) { up(x, 0, z, BRICK); if (x == 7) up(x, 1, z, BRICK); }
            rubbleRound(0.8);
            return c;
        }

        /** A straight wall with a doorway and its lintel, its top broken. */
        Design doorWall() {
            int len = between(7, 10);
            c = new Design(len + 2, 5, 0, 5);
            int[] h = fallOff(profile(len, 1, 4), 1, 2);
            int door = between(2, len - 3);
            h[door] = Math.max(h[door], 3);
            h[door + 1] = Math.max(h[door + 1], 3);
            wall(1, 2, 1, 0, h);
            open(1 + door, 2, 1, 2);
            if (chance(0.5)) open(2 + door, 2, 1, 2);
            else up(2 + door, 3, 2, BRICK);
            up(1 + door, 3, 2, chance(0.5) || glyph ? carving() : BRICK);
            rubbleRound(1.0);
            return c;
        }

        /** A row of columns of every height on a strip of old paving, one fallen beside them, a beam still across two. */
        Design colonnade() {
            int k = between(3, 5), gap = 3, len = gap * (k - 1) + 1;
            c = new Design(len + 4, 7, 0, 6);
            pave(1, 2, len + 2, 4, 0.35);
            int[] h = new int[k];
            int tallest = r.nextInt(k);
            for (int i = 0; i < k; i++) h[i] = i == tallest ? between(4, 5) : between(1, 4);
            int fallen = chance(0.7) ? r.nextInt(k) : -1;
            if (fallen == tallest) fallen = -1;
            for (int i = 0; i < k; i++) {
                int x = 2 + gap * i;
                up(x, 0, 3, BRICK);
                if (i == fallen) {
                    up(x, 1, 3, COLUMN);
                    int len2 = between(2, 4), dir = chance(0.5) ? 1 : -1;
                    for (int j = 0; j < len2; j++) if (j == 0 || !chance(0.2)) lie(x, chance(0.25) ? 0 : 1, 3 + dir * (j + 2), COLUMN);
                    continue;
                }
                for (int y = 1; y <= h[i]; y++) up(x, y, 3, COLUMN);
                if (h[i] >= 4) up(x, h[i] + 1, 3, chance(0.6) ? CHISELED : SLAB);
            }
            // a beam still lying across two tall neighbours
            for (int i = 0; i + 1 < k; i++) {
                if (i == fallen || i + 1 == fallen || h[i] < 4 || h[i + 1] < 4 || !chance(0.7)) continue;
                int y = Math.min(h[i], h[i + 1]) + 1, xa = 2 + gap * i;
                for (int x = xa; x <= xa + gap; x++) up(x, y, 3, x == xa || x == xa + gap ? CHISELED : SLAB_TOP);
                break;
            }
            rubbleRound(0.6);
            if (chest) floorChest(2 + gap * r.nextInt(k), 2, 1);
            return c;
        }

        /** A small room's walls, low and broken, its doorway, a paved floor gone to grass in places. */
        Design room() {
            int iw = between(4, 6), id = between(4, 6);
            int ox = 2, oz = 2, x1 = ox + iw + 1, z1 = oz + id + 1;
            int w = iw + 6, d = id + 6;
            if (crypt) d = Math.max(d, 14);
            c = new Design(w, d, crypt ? CRYPT_FLOOR : 0, 4);
            perimeter(ox, oz, x1, z1, 1, 3);
            // the doorway in the south wall
            int door = between(ox + 1, x1 - 1);
            open(door, z1, 1, 3);
            up(door, 0, z1, NONE);
            lie(door, 0, z1, PAVE);
            pave(ox + 1, oz + 1, x1 - 1, z1 - 1, 0.35);
            scatter(ox + 1, oz + 1, 1, 3);
            rubbleRound(0.9);
            if (crypt) crypt(x1 - 1 - (iw > 4 ? 1 : 0), oz + 1);
            else if (chest) floorChest(x1 - 1, oz + 1, 1);
            return c;
        }

        /** A stepped platform with an altar stone, a low back wall and two column stumps at its front. */
        Design shrine() {
            int n = 7, ox = 2, oz = 2;
            int w = n + 4, d = n + 4;
            if (crypt) d = n + 13;
            c = new Design(w, d, crypt ? CRYPT_FLOOR : 0, 5);
            int x1 = ox + n - 1, z1 = oz + n - 1;
            for (int x = ox; x <= x1; x++)
                for (int z = oz; z <= z1; z++) {
                    boolean rim = x == ox || x == x1 || z == oz || z == z1;
                    up(x, 0, z, BRICK);
                    if (rim) {
                        if (!chance(0.25)) up(x, 1, z, SLAB);
                    } else {
                        up(x, 1, z, chance(0.15) ? COBBLE : BRICK);
                    }
                }
            // the altar on the upper step, the back wall behind it, two stumps at the front corners
            int ax = ox + n / 2, az = oz + 2;
            up(ax, 2, az, carving());
            if (chance(0.5)) up(ax, 3, az, SLAB);
            int[] h = fallOff(profile(n - 2, 1, 3), 1, 1);
            for (int i = 0; i < n - 2; i++) {
                int x = ox + 1 + i;
                for (int y = 2; y <= 1 + h[i]; y++) up(x, y, oz + 1, BRICK);
            }
            for (int x : new int[]{ox + 1, x1 - 1}) {
                int sh = between(1, 3);
                for (int y = 2; y <= 1 + sh; y++) up(x, y, z1 - 1, COLUMN);
            }
            // the steps up at the front, a few gone
            for (int x = ax - 1; x <= ax + 1; x++) if (!chance(0.2)) lie(x, 1, z1 + 1, (byte) (STAIRS + 3));
            rubbleRound(0.7);
            if (crypt) crypt(ax + 2, z1 + 1);
            else if (chest) {
                up(ax, 1, az + 1, (byte) (CHEST + 1));
                c.chestAt = new int[]{ax, 1, az + 1, 0};
            }
            return c;
        }

        /** A rectangle of standing walls round an inside, their heights from a profile run round it. */
        void perimeter(int x0, int z0, int x1, int z1, int lo, int hi) {
            int per = 2 * (x1 - x0 + z1 - z0);
            int[] h = profile(per + 1, lo, hi);
            int k = 0;
            for (int x = x0; x < x1; x++) wallColumn(x, z0, h[k++]);
            for (int z = z0; z < z1; z++) wallColumn(x1, z, h[k++]);
            for (int x = x1; x > x0; x--) wallColumn(x, z1, h[k++]);
            for (int z = z1; z > z0; z--) wallColumn(x0, z, h[k++]);
        }

        // ------------------------------------------------------------------------------------- taller shells

        /**
         * A tower's stump: a square or cut-cornered shell with a jagged top, a doorway, arrow slits, one side fallen in a
         * slope of rubble spilling out, and the first steps of a stair inside. Under 8 blocks tall unless the pocket's
         * centre is a landmark ({@code tall}: 12 to 18).
         */
        Design tower() {
            int n = chance(0.5) ? 5 : 7;
            int lo = tall ? 11 : 4, hiH = tall ? 17 : 7;
            int ox = 4, oz = 4, x1 = ox + n - 1, z1 = oz + n - 1;
            int w = n + 8, d = n + 8;
            if (crypt) d = Math.max(d, 16);
            c = new Design(w, d, crypt ? CRYPT_FLOOR : 0, hiH + 1);
            boolean cut = n == 7;
            int per = 4 * (n - 1);
            int[] h = profile(per + 1, lo - 2, hiH);
            // the fallen side: a run of the perimeter broken down to its course
            int breach = r.nextInt(per), blen = between(3, n);
            int k = 0;
            int[][] ring = new int[per][];
            for (int x = ox; x < x1; x++) ring[k++] = new int[]{x, oz};
            for (int z = oz; z < z1; z++) ring[k++] = new int[]{x1, z};
            for (int x = x1; x > ox; x--) ring[k++] = new int[]{x, z1};
            for (int z = z1; z > oz; z--) ring[k++] = new int[]{ox, z};
            for (int i = 0; i < per; i++) {
                int x = ring[i][0], z = ring[i][1];
                boolean corner = (x == ox || x == x1) && (z == oz || z == z1);
                if (cut && corner) continue;
                int dist = Math.floorMod(i - breach, per);
                int hh = h[i];
                if (dist < blen) hh = Math.min(hh, Math.abs(dist - blen / 2) / 2);
                else if (dist < blen + 2 || per - dist <= 2) hh = Math.min(hh, lo - 1);
                wallColumn(x, z, hh);
            }
            if (cut) {
                // the cut corners joined by a block set in at each
                up(ox + 1, 0, oz + 1, BRICK);
                up(x1 - 1, 0, oz + 1, BRICK);
                up(ox + 1, 0, z1 - 1, BRICK);
                up(x1 - 1, 0, z1 - 1, BRICK);
                for (int[] q : new int[][]{{ox + 1, oz + 1}, {x1 - 1, oz + 1}, {ox + 1, z1 - 1}, {x1 - 1, z1 - 1}}) {
                    int hh = Math.min(h[0], lo);
                    for (int y = 1; y <= hh; y++) up(q[0], y, q[1], BRICK);
                }
            }
            // the rubble spilling out of the breach
            int[] mid = ring[(breach + blen / 2) % per];
            int ex = Integer.signum(mid[0] - (ox + n / 2)), ez = Integer.signum(mid[1] - (oz + n / 2));
            for (int s = 1; s <= 4; s++)
                for (int t = -2; t <= 2; t++) {
                    int x = mid[0] + ex * s + (ez != 0 ? t : 0), z = mid[1] + ez * s + (ex != 0 ? t : 0);
                    if (!c.in(x, z) || c.standing(x, z)) continue;
                    double p = 0.85 - s * 0.17 - Math.abs(t) * 0.18;
                    if (!chance(p)) continue;
                    lie(x, 1, z, RUBBLE);
                    if (s <= 2 && Math.abs(t) <= 1 && chance(0.5)) lie(x, 2, z, RUBBLE);
                }
            // the doorway opposite the breach, slits higher up
            int[] dpos = ring[(breach + per / 2) % per];
            open(dpos[0], dpos[1], 1, 2);
            up(dpos[0], 3, dpos[1], chance(0.5) || glyph ? carving() : BRICK);
            for (int s = 0; s < 2; s++) {
                int[] q = ring[(breach + per / 4 + s * per / 2) % per];
                if (c.top(q[0], q[1]) >= 4) open(q[0], q[1], 3, 3);
            }
            // the floor and the stair's first steps along one inside wall
            pave(ox + 1, oz + 1, x1 - 1, z1 - 1, 0.4);
            int sx = ox + 1 + (cut ? 1 : 0), sz = z1 - 1;
            for (int i = 0; i < 3 && sx + i < x1; i++) {
                for (int y = 1; y <= i; y++) up(sx + i, y, sz, BRICK);
                up(sx + i, i + 1, sz, (byte) (STAIRS + 0));
            }
            scatter(ox + n / 2, oz + n / 2, n / 2 - 1, 4);
            rubbleRound(0.8);
            if (crypt) crypt(ox + n / 2, oz + 1);
            else if (chest) floorChest(x1 - 1 - (cut ? 1 : 0), oz + 1 + (cut ? 1 : 0), 1);
            return c;
        }

        /**
         * A roofless hall: long walls worn down to their courses for stretches, column stumps down both aisles, a dais
         * at the far end with its altar stone, the floor's paving gone to grass towards the door.
         */
        Design hall() {
            int iw = 7, id = between(9, 11);
            int ox = 2, oz = 2, x1 = ox + iw + 1, z1 = oz + id + 1;
            int w = iw + 6, d = id + 6;
            if (crypt) d = Math.max(d, 17);
            c = new Design(w, d, crypt ? CRYPT_FLOOR : 0, 6);
            perimeter(ox, oz, x1, z1, 0, 5);
            // the great doorway at the south end, three wide
            int mx = ox + (iw + 1) / 2;
            for (int x = mx - 1; x <= mx + 1; x++) {
                open(x, z1, 0, 5);
                lie(x, 0, z1, PAVE);
            }
            if (c.top(mx - 2, z1) >= 3 && c.top(mx + 2, z1) >= 3 && chance(0.5))
                for (int x = mx - 1; x <= mx + 1; x++) up(x, 3, z1, x == mx ? carving() : BRICK);
            // the aisles' column stumps
            for (int z = oz + 3; z < z1 - 1; z += 3)
                for (int x : new int[]{ox + 2, x1 - 2}) {
                    int h = between(0, 4);
                    up(x, 0, z, BRICK);
                    for (int y = 1; y <= h; y++) up(x, y, z, COLUMN);
                }
            // the dais and its altar
            for (int x = ox + 1; x < x1; x++) {
                up(x, 0, oz + 1, BRICK);
                up(x, 1, oz + 1, chance(0.2) ? NONE : BRICK);
                if (!chance(0.3)) up(x, 1, oz + 2, (byte) (STAIRS + 3));
            }
            up(mx, 2, oz + 1, carving());
            // the floor, more of it gone nearer the door
            for (int z = oz + 3; z < z1; z++) pave(ox + 1, z, x1 - 1, z, 0.2 + 0.45 * (z - oz) / id);
            rubbleRound(0.9);
            scatter(mx, oz + id / 2, 3, 5);
            if (crypt) crypt(ox + 2, oz + 4);
            else if (chest) floorChest(mx + 1, oz + 3, 1);
            return c;
        }

        /** A ring of columns of every height round a paved circle and its altar, one or two fallen outward. */
        Design ring() {
            int rad = between(4, 5), k = rad == 4 ? 7 : 8;
            int n = 2 * rad + 7;
            int w = n, d = n;
            if (crypt) d = n / 2 + 11;
            c = new Design(w, d, crypt ? CRYPT_FLOOR : 0, 7);
            int cx = n / 2, cz = n / 2;
            for (int x = 0; x < n; x++)
                for (int z = 0; z < n; z++)
                    if (Math.hypot(x - cx, z - cz) <= rad - 0.8 && !chance(0.3)) lie(x, 0, z, PAVE);
            double a0 = r.nextDouble() * Math.PI * 2;
            int falls = between(1, 2);
            int[] hs = new int[k];
            int[][] at = new int[k][];
            for (int i = 0; i < k; i++) {
                double a = a0 + i * Math.PI * 2 / k;
                int x = cx + (int) Math.round(Math.cos(a) * rad), z = cz + (int) Math.round(Math.sin(a) * rad);
                at[i] = new int[]{x, z};
                up(x, 0, z, BRICK);
                if (i < falls) {
                    // fallen outward, its drums in a line on the grass
                    up(x, 1, z, COLUMN);
                    int len = between(2, 4);
                    for (int j = 0; j < len; j++) {
                        int fx = cx + (int) Math.round(Math.cos(a) * (rad + 2 + j)), fz = cz + (int) Math.round(Math.sin(a) * (rad + 2 + j));
                        if (c.in(fx, fz) && !chance(0.15)) lie(fx, chance(0.25) ? 0 : 1, fz, COLUMN);
                    }
                    continue;
                }
                hs[i] = between(1, 5);
                for (int y = 1; y <= hs[i]; y++) up(x, y, z, COLUMN);
                if (hs[i] >= 4 && chance(0.6)) up(x, hs[i] + 1, z, CHISELED);
            }
            // a lintel still across two tall neighbours
            for (int i = falls; i + 1 < k; i++) {
                if (hs[i] < 4 || hs[i + 1] < 4 || !chance(0.6)) continue;
                int y = Math.min(hs[i], hs[i + 1]) + 1;
                line(at[i][0], at[i][1], at[i + 1][0], at[i + 1][1], y);
                break;
            }
            up(cx, 0, cz, BRICK);
            up(cx, 1, cz, carving());
            if (chance(0.5)) up(cx, 2, cz, SLAB);
            rubbleRound(0.5);
            if (crypt) crypt(cx + 2, cz);
            else if (chest) floorChest(cx + 1, cz + 1, 1);
            return c;
        }

        /** A beam of slabs between two columns' tops (the columns themselves keep their capitals' place). */
        void line(int xa, int za, int xb, int zb, int y) {
            int steps = Math.max(Math.abs(xb - xa), Math.abs(zb - za));
            for (int i = 0; i <= steps; i++) {
                int x = xa + Math.round((float) (xb - xa) * i / steps), z = za + Math.round((float) (zb - za) * i / steps);
                up(x, y, z, i == 0 || i == steps ? CHISELED : SLAB_TOP);
            }
        }

        // ------------------------------------------------------------------------------------- the buried room

        /**
         * A stair from the ground at (ex, ez) down southward to a small room under it: four steps, the first two open to
         * the sky, then the room, four by four inside and three high, its doorway at the stair's foot. Its ceiling has
         * fallen in at one corner and the earth over it has poured down onto the floor; the chest, when the site holds
         * it, stands against the far wall with a candle by it and a carving over it; webs hang in the corners. The canvas
         * must reach a row north of ez and nine south of it, three columns west of ex and two east.
         */
        void crypt(int ex, int ez) {
            for (int s = 0; s < 4; s++) {
                int z = ez + s, step = -1 - s, top = s < 2 ? 1 : -1;
                up(ex, step - 1, z, BRICK);
                up(ex, step, z, (byte) (STAIRS + 3)); // climbing north, back to the opening
                for (int y = step + 1; y <= top; y++) up(ex, y, z, AIR);
                for (int y = step - 1; y <= 0; y++) {
                    lining(ex - 1, y, z);
                    lining(ex + 1, y, z);
                }
                if (s >= 2) lining(ex, 0, z);
                for (int r = 0; r <= DHI; r++) lie(ex, r, z, NONE);
            }
            for (int x = ex - 1; x <= ex + 1; x++) for (int y = -2; y <= 0; y++) lining(x, y, ez - 1);
            // the landing round the top step: where nothing of the ruin stands over the lining, it is opened to the sky
            // (the writer clears the ground over an opening), so the step is never more than a block under the floor
            // beside it, even where the ground lies a block over the ruin's base
            for (int[] q : new int[][]{{ex - 1, ez}, {ex + 1, ez}, {ex - 1, ez - 1}, {ex, ez - 1}, {ex + 1, ez - 1}})
                if (c.in(q[0], q[1]) && c.rigid(q[0], 1, q[1]) == NONE && c.rigid(q[0], 2, q[1]) == NONE) {
                    up(q[0], 1, q[1], AIR);
                    up(q[0], 2, q[1], AIR);
                    for (int r = 0; r <= DHI; r++) lie(q[0], r, q[1], NONE);
                }
            // the room, its doorway in the north wall at the stair's foot
            int rz0 = ez + 5, rz1 = rz0 + 3, rx0 = ex - 2, rx1 = ex + 1;
            for (int x = rx0 - 1; x <= rx1 + 1; x++)
                for (int z = rz0 - 1; z <= rz1 + 1; z++)
                    for (int y = CRYPT_FLOOR; y <= CRYPT_CEIL; y++) {
                        boolean open = y > CRYPT_FLOOR && y < CRYPT_CEIL
                                && (x >= rx0 && x <= rx1 && z >= rz0 && z <= rz1 || x == ex && z == rz0 - 1);
                        up(x, y, z, open ? AIR : chance(0.2) ? COBBLE : BRICK);
                    }
            // the fallen corner: the earth over the room shows where its ceiling was, heaped to it and spread round
            int bz = rz0 + r.nextInt(2);
            up(rx0, CRYPT_CEIL, bz, NONE);
            for (int y = CRYPT_FLOOR + 1; y < CRYPT_CEIL; y++) up(rx0, y, bz, GRAVEL);
            if (chance(0.7)) up(rx0 + 1, CRYPT_FLOOR + 1, bz, GRAVEL);
            if (chance(0.6)) up(rx0, CRYPT_FLOOR + 1, bz + 1, GRAVEL);
            if (chance(0.4)) up(rx0 + 1, CRYPT_FLOOR + 1, bz + 1, RUBBLE);
            // the far wall: the chest, a candle by it, a carving over it; webs in the corners
            int cx = rx0 + 1 + r.nextInt(2);
            if (chest) {
                up(cx, CRYPT_FLOOR + 1, rz1, (byte) (CHEST + 3));
                c.chestAt = new int[]{cx, CRYPT_FLOOR + 1, rz1, 0};
            }
            up(cx == rx0 + 1 ? cx + 1 : cx - 1, CRYPT_FLOOR + 1, rz1, CANDLE);
            up(cx, CRYPT_FLOOR + 3, rz1 + 1, carving());
            up(rx1, CRYPT_CEIL - 1, rz1, COBWEB);
            if (chance(0.6)) up(rx1, CRYPT_CEIL - 1, rz0, COBWEB);
            c.crypt = new int[]{rx0 - 1, ez - 1, rx1 + 1, rz1 + 1};
        }

        /** A lining block at (x, y, z) unless something of the ruin is set there already. */
        void lining(int x, int y, int z) {
            if (c.rigid(x, y, z) == NONE) up(x, y, z, chance(0.2) ? COBBLE : BRICK);
        }
    }
}
