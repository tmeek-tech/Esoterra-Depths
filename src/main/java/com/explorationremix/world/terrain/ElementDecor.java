package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Net.Chamber;
import com.explorationremix.world.terrain.Net.Kind;

/**
 * What stands in the element caves of the Blue Reaches and the Deep Gardens (0.47.0) besides their rock, chunk by chunk and a pure function of the seed
 * but for the blocks it looks at: the Kunzite Halls' great crystals ({@link GreatCrystals}) and the small ones round their
 * feet, the Lepidolite Grottoes' books of mica and the block of pollucite at their heart, and the Pitchblende Hollows' needles
 * and plates on the ore and the natural reactor in the bed of their pool. {@code world.feature.ElementCavesFeature} puts the
 * blocks down; nothing here knows Minecraft, so tests can draw a cave without the game.
 */
public final class ElementDecor {
    private ElementDecor() {}

    /** What to put down. What is not a whole block grows away from the rock on side {@code dir ^ 1}. */
    public enum What {
        KUNZITE_CRYSTAL, HIDDENITE_CRYSTAL, SPODUMENE_CRYSTAL, SMALL_KUNZITE, MEDIUM_KUNZITE, LARGE_KUNZITE, KUNZITE, HIDDENITE,
        MICA_BOOKS, POLLUCITE, LEPIDOLITE, NEEDLES, PLATES, CRUST, REACTOR, CLAY, PITCHBLENDE, GUMMITE, CLEAVELANDITE, GRAPHIC_GRANITE,
        // the Galleries' halls of metal (ReefDecor)
        RUBY_BUD, RUBY, UVAROVITE, PENTLANDITE, MOLTEN_PENTLANDITE, NICKEL_BLOOM, COBALT_BLOOM, COBALT_CRUST
    }

    /** The blocks as they stand: what is at a place, and putting something down there. */
    public interface World {
        int AIR = 0, WATER = 1, ROCK = 2, ORE = 3;

        /** AIR, WATER, ORE for the uranium, chromium, nickel and cobalt ores, ROCK for any other full block, -1 for anything else. */
        int at(int x, int y, int z);

        void put(int x, int y, int z, What what, int dir);
    }

    /** The six ways a thing can grow: down, up, north, south, west, east, as Minecraft numbers them. */
    static final int[][] DIRS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};

    /** An element cave as its decor sees it: a round room, the ways through it, and how far a block lies into its walls. */
    interface Room {
        long hash();
        double x();
        double z();
        double rx();
        double rz();
        double cos();
        double sin();
        double R();
        /** Its height and the height of its shore or floor. */
        double tall();
        double floor();
        /** The rows its decor can reach. */
        int low();
        int high();
        /** 0 in the middle, 1 at the rim. */
        double e(double x, double z);
        /** How far a block lies into the rock, negative in the open. */
        double wallDepth(int x, int y, int z);
        boolean onWalk(int x, int y, int z);
        /** Whether a block lies in the room kept for a way, with a little to spare; and in that very room. */
        boolean inWay(int x, int y, int z);
        boolean inRoom(int x, int y, int z);
    }

    /** A chamber of the Blue Reaches' network as a room. */
    private record Planned(Terrain t, Chamber c) implements Room {
        public long hash() { return c.hash; }
        public double x() { return c.x; }
        public double z() { return c.z; }
        public double rx() { return c.rx; }
        public double rz() { return c.rz; }
        public double cos() { return c.cos; }
        public double sin() { return c.sin; }
        public double R() { return c.R(); }
        public double tall() { return c.h; }
        public double floor() { return c.lake() ? c.lakeY : c.f0; }
        public int low() { return ElementDecor.low(c); }
        public int high() { return ElementDecor.high(c); }
        public double e(double x, double z) { return t.network.e(c, x, z); }
        public double wallDepth(int x, int y, int z) { return t.gemDepth(c, x, y, z); }
        public boolean onWalk(int x, int y, int z) { return t.network.onWalk(Terrain.BLUE, x, y, z); }
        public boolean inWay(int x, int y, int z) { return t.network.inWay(Terrain.BLUE, x, y, z); }
        public boolean inRoom(int x, int y, int z) { return t.network.inRoom(Terrain.BLUE, x, y, z); }
    }

    /** Dresses the part of any element cave that lies in chunk (cx, cz). Returns how many blocks it put down. */
    public static int chunk(Terrain t, int cx, int cz, World w) {
        int x0 = cx << 4, z0 = cz << 4, made = 0;
        Net n = t.network.net(Terrain.BLUE, t.network.cellOf(x0 + 8), t.network.cellOf(z0 + 8));
        for (Chamber c : n.ch) {
            if (!c.gem() || !c.keep) continue;
            double r = c.R() + 5;
            if (c.x + r < x0 || c.x - r > x0 + 16 || c.z + r < z0 || c.z - r > z0 + 16) continue;
            made += switch (c.kind) {
                case KUNZITE -> hall(t, c, x0, z0, w);
                default -> grotto(t, c, x0, z0, w);
            };
        }
        // a cell's hollow keeps inside it, so the four corners of a chunk name every one that reaches it
        java.util.Set<PitchblendeHollow> hollows = new java.util.LinkedHashSet<>();
        if (t.wasteland != null) for (int q = 0; q < 4; q++) {
            PitchblendeHollow h = t.wasteland.hollowNear(x0 + 15 * (q & 1), z0 + 15 * (q >> 1));
            if (h != null) hollows.add(h);
        }
        for (PitchblendeHollow h : hollows) made += hollow(h, h.lakeRow, x0, z0, w);
        return made;
    }

    private static int low(Chamber c) { return (int) Math.floor(c.f0) - 5; }
    private static int high(Chamber c) { return (int) Math.ceil(c.f0 + c.h + 5); }

    /** 0 to 1 by place, one draw for each {@code k}. */
    private static double roll(Chamber c, int x, int y, int z, int k) { return roll(c.hash, x, y, z, k); }

    private static double roll(long hash, int x, int y, int z, int k) { return Hashing.unit(Hashing.mix(hash ^ (0x9E3779B97F4A7C15L * k), x, y, z)); }

    /** A side of an open block with rock or crystal on it to grow from, the direction away from it, or -1; which of several is by hash. */
    private static int side(World w, GreatCrystals g, Chamber c, int x, int y, int z) {
        int from = (int) (roll(c, x, y, z, 1) * 6);
        for (int i = 0; i < 6; i++) {
            int d = (from + i) % 6;
            int[] v = DIRS[d];
            int bx = x - v[0], by = y - v[1], bz = z - v[2];
            if (g != null && g.at(bx, by, bz) != 0 || w.at(bx, by, bz) >= World.ROCK) return d;
        }
        return -1;
    }

    // ------------------------------------------------------------------------------------------------ the halls
    private static int hall(Terrain t, Chamber c, int x0, int z0, World w) {
        GreatCrystals g = GreatCrystals.of(t, c).within(x0 - 1, z0 - 1, x0 + 16, z0 + 16);
        int made = blocks(new Planned(t, c), x0, z0, w, 90, 4.6, What.CLEAVELANDITE, What.GRAPHIC_GRANITE, 0.3);
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) for (int y = low(c); y <= high(c); y++) {
            int k = g.at(x, y, z);
            if (k != 0) {
                w.put(x, y, z, switch (k) { case GreatCrystals.KUNZITE -> What.KUNZITE_CRYSTAL; case GreatCrystals.HIDDENITE -> What.HIDDENITE_CRYSTAL; default -> What.SPODUMENE_CRYSTAL; }, 1);
                made++;
                continue;
            }
            int here = w.at(x, y, z);
            if (here != World.AIR && here != World.WATER) continue;
            double crust = g.druse(x, y, z), roll = roll(c, x, y, z, 2);
            // away from the nests a few grow by themselves on the walls and along the great crystals
            if (roll > Math.max(0.012, crust * 0.62)) continue;
            int d = side(w, g, c, x, y, z);
            if (d < 0) continue;
            int on = g.at(x - DIRS[d][0], y - DIRS[d][1], z - DIRS[d][2]);
            // the shore is walked on: only the nests' own crust stands on it
            if (on == 0 && d == 1 && crust < 0.35) continue;
            double size = crust + 0.5 * (roll(c, x, y, z, 3) - 0.5);
            boolean green = on == GreatCrystals.HIDDENITE || on == 0 && g.greenAt(x, y, z);
            w.put(x, y, z, green ? What.HIDDENITE : size > 0.72 ? What.KUNZITE : size > 0.5 ? What.LARGE_KUNZITE : size > 0.25 ? What.MEDIUM_KUNZITE : What.SMALL_KUNZITE, d);
            made++;
        }
        return made;
    }

    // ------------------------------------------------------------------------------------------------ the grottoes
    private static int grotto(Terrain t, Chamber c, int x0, int z0, World w) {
        Heart heart = Heart.of(t, c);
        Perlin n = new Perlin(Hashing.mix(c.hash, 0x6D696361L, 0, 0));
        int made = blocks(new Planned(t, c), x0, z0, w, 60, 3.0, What.LEPIDOLITE, What.CLEAVELANDITE, 0.14);
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) for (int y = low(c); y <= high(c); y++) {
            if (t.gemDepth(c, x, y, z) > 2) continue;
            if (heart.has(x, y, z) && !heart.inWay(x, y, z)) {
                w.put(x, y, z, What.POLLUCITE, 1);
                made++;
                continue;
            }
            int here = w.at(x, y, z);
            if (here != World.AIR && here != World.WATER) continue;
            // books of mica in thick patches, and kunzite in ones of its own, about the heart's foot too
            double books = 0.16 + 1.2 * n.noise3(x * 0.12, y * 0.12, z * 0.12), pink = 1.1 * (n.noise3(x * 0.15 + 40, y * 0.15, z * 0.15) - 0.2);
            if (heart.near(x, y, z)) pink = 0.3;
            double roll = roll(c, x, y, z, 2);
            boolean kunzite = roll < Math.max(0.012, pink);
            if (!kunzite && roll > Math.max(0.03, books)) continue;
            int d = side(w, null, c, x, y, z);
            if (d < 0 || heart.has(x - DIRS[d][0], y - DIRS[d][1], z - DIRS[d][2])) continue;
            if (d == 1 && t.network.onWalk(Terrain.BLUE, x, y, z)) continue;
            double size = roll(c, x, y, z, 3);
            w.put(x, y, z, !kunzite ? What.MICA_BOOKS : size < 0.4 ? What.KUNZITE : size < 0.7 ? What.LARGE_KUNZITE : What.MEDIUM_KUNZITE, d);
            made++;
        }
        return made;
    }

    // ------------------------------------------------------------------------------------------------ the hollows
    private static int hollow(Room c, double lakeY, int x0, int z0, World w) {
        Perlin n = new Perlin(Hashing.mix(c.hash(), 0x70697463L, 0, 0));
        int made = blocks(c, x0, z0, w, 70, 4.6, What.PITCHBLENDE, What.GUMMITE, 0.3);
        for (int x = x0; x < x0 + 16; x++) for (int z = z0; z < z0 + 16; z++) {
            double e = c.e(x, z) + 0.05 * n.noise2(x / 5.0, z / 5.0);
            if (e > 1.4) continue;
            for (int y = c.low(); y <= c.high(); y++) {
                int here = w.at(x, y, z);
                if (here >= World.ROCK && y < lakeY) {
                    // the reactor: the ore in the deepest of the pool's bed, in a ring of the clay its heat made of the rock
                    int over = w.at(x, y + 1, z), over2 = w.at(x, y + 2, z);
                    boolean top = over == World.WATER, second = over >= World.ROCK && over2 == World.WATER;
                    if (e < 0.23 && (top || second)) { w.put(x, y, z, What.REACTOR, 1); made++; }
                    else if (e < 0.29 && (top || second)) { w.put(x, y, z, What.CLAY, 1); made++; }
                    continue;
                }
                if (here != World.AIR) continue;
                // needles in thick patches here, plates in others there, and a thin crust between them
                double kind = n.noise3(x * 0.13, y * 0.13, z * 0.13), roll = roll(c.hash(), x, y, z, 2);
                double much = Math.abs(kind) < 0.14 ? 0.05 : 1.5 * (Math.abs(kind) - 0.12);
                boolean crust = roll > much;
                if (crust && roll > much + 0.12) continue;
                int from = (int) (roll(c.hash(), x, y, z, 1) * 6);
                for (int i = 0; i < 6; i++) {
                    int d = (from + i) % 6;
                    if (w.at(x - DIRS[d][0], y - DIRS[d][1], z - DIRS[d][2]) != World.ORE) continue;
                    // nothing at a walker's feet or head, from the side either
                    if ((d == 1 || w.at(x, y - 1, z) >= World.ROCK || w.at(x, y - 2, z) >= World.ROCK) && c.onWalk(x, y, z)) break;
                    w.put(x, y, z, crust ? What.CRUST : kind > 0 ? What.NEEDLES : What.PLATES, d);
                    made++;
                    break;
                }
            }
        }
        return made;
    }

    /**
     * Square-cut blocks of the vein's own stone standing out of the walls and the ceiling, as big as a cart to as big as a
     * house ({@code big}), a {@code share} of them of a second stone: a hollow in such a rock is lined with its crystals, never
     * smooth. They keep off the walks.
     */
    private static int blocks(Room c, int x0, int z0, World w, int tries, double big, What most, What some, double share) {
        int made = 0;
        double floor = c.floor();
        for (int i = 0; i < tries; i++) {
            long h = Hashing.mix(c.hash(), 0x626C6B, i, 0);
            // from inside the hollow out to its surface
            double a = Hashing.range(Hashing.mix(h, 1, 0, 0), 0, Math.PI * 2), q = Math.sqrt(Hashing.unit(Hashing.mix(h, 2, 0, 0))) * 0.98, up = Hashing.unit(Hashing.mix(h, 3, 0, 0));
            double u = Math.cos(a) * q * c.rx(), v = Math.sin(a) * q * c.rz();
            int x = (int) Math.floor(c.x() + u * c.cos() - v * c.sin()), z = (int) Math.floor(c.z() + u * c.sin() + v * c.cos());
            double size = Hashing.range(Hashing.mix(h, 4, 0, 0), 1.6, big);
            if (x + 8 < x0 || x - 8 > x0 + 16 || z + 8 < z0 || z - 8 > z0 + 16) continue;
            int y = (int) Math.floor(floor + 3 + up * c.tall());
            boolean ceiling = Hashing.unit(Hashing.mix(h, 5, 0, 0)) < 0.55;
            if (c.wallDepth(x, y, z) > 0) continue;
            for (int k = 0; k < 60 && c.wallDepth(x, y, z) <= 0; k++) {
                if (ceiling) y++;
                else if (Math.abs(Math.cos(a)) > Math.abs(Math.sin(a))) x += Math.cos(a) > 0 ? 1 : -1;
                else z += Math.sin(a) > 0 ? 1 : -1;
            }
            if (c.wallDepth(x, y, z) <= 0) continue;
            Faceted f = Faceted.block(h, x + 0.5, y + 0.5, z + 0.5, size);
            if (!f.clear(c)) continue;
            What what = Hashing.unit(Hashing.mix(h, 6, 0, 0)) < share ? some : most;
            for (int bx = Math.max(x0, x - 8); bx < Math.min(x0 + 16, x + 9); bx++) for (int bz = Math.max(z0, z - 8); bz < Math.min(z0 + 16, z + 9); bz++) for (int by = y - 8; by <= y + 8; by++) {
                if (!f.has(bx, by, bz) || w.at(bx, by, bz) != World.AIR || c.inRoom(bx, by, bz)) continue;
                w.put(bx, by, bz, what, 1);
                made++;
            }
        }
        return made;
    }

    /**
     * A grotto's pollucite: a heap of square, glassy crystals as big as carts grown through one another, on its floor to one
     * side, clear of the ways through it.
     */
    static final class Heart {
        private final Faceted[] cubes = new Faceted[8];
        private double x, z;
        private final double y;
        /** The rooms of the ways through the grotto, a column to each (x0, z0 and on, n a side): from, to, from, to... */
        private final double[][] rooms;
        private final int x0, z0, n;

        /** A grotto's heap, worked out once. */
        static Heart of(Terrain t, Chamber c) {
            Heart h = c.heart;
            if (h != null) return h;
            synchronized (c) {
                if (c.heart == null) c.heart = new Heart(t, c);
                return c.heart;
            }
        }

        private Heart(Terrain t, Chamber c) {
            y = c.f0 + 2;
            int r = (int) Math.ceil(c.R()) + 2;
            x0 = (int) Math.floor(c.x) - r;
            z0 = (int) Math.floor(c.z) - r;
            n = 2 * r + 1;
            rooms = new double[n * n][];
            for (int q = 0; q < n * n; q++) rooms[q] = t.network.rooms(Terrain.BLUE, x0 + q / n, z0 + q % n, 0.5);
            // round the middle, then farther and farther out: the first place with none of it in a way, or else the best
            double turn = Hashing.range(Hashing.mix(c.hash, 41, 0, 0), 0, Math.PI * 2);
            int best = 0, least = Integer.MAX_VALUE;
            for (int i = 0; i < 72 && least > 0; i++) {
                stand(c, turn, i);
                int in = blocksInWay(least);
                if (in < least) {
                    least = in;
                    best = i;
                }
            }
            stand(c, turn, best);
        }

        /** How many of its blocks are in a way, counted no further than {@code enough}. */
        private int blocksInWay(int enough) {
            int in = 0;
            for (int q = 0; q < n * n && in < enough; q++) for (int k = 0; k < rooms[q].length; k += 2)
                for (int by = (int) Math.floor(rooms[q][k]); by < rooms[q][k + 1]; by++) if (has(x0 + q / n, by, z0 + q % n)) in++;
            return in;
        }

        /** Whether a block is in the room of a way, where none of it is put down. */
        boolean inWay(int bx, int by, int bz) {
            if (bx < x0 || bx >= x0 + n || bz < z0 || bz >= z0 + n) return false;
            double[] room = rooms[(bx - x0) * n + bz - z0];
            for (int k = 0; k < room.length; k += 2) if (by > room[k] - 1 && by < room[k + 1]) return true;
            return false;
        }

        /** Sets the heap down at the i-th place: 24 round the grotto's middle, then 24 farther out, and 24 farther yet. */
        private void stand(Chamber c, double turn, int place) {
            double way = turn + place * Math.PI / 12, off = Math.min(c.rx, c.rz) * (0.46 + 0.1 * (place / 24));
            x = c.x + Math.cos(way) * off;
            z = c.z + Math.sin(way) * off;
            for (int i = 0; i < cubes.length; i++) {
                long h = Hashing.mix(c.hash, 45, i, 0);
                // the biggest in the middle, the rest leaning out of it all round, each a little lower
                double b = turn + i * 2.4, r = i == 0 ? 0 : Hashing.range(Hashing.mix(h, 1, 0, 0), 2.4, 4.6), up = i == 0 ? 2.2 : Hashing.range(Hashing.mix(h, 2, 0, 0), -0.5, 4.2 - 0.5 * r);
                cubes[i] = Faceted.block(h, x + Math.cos(b) * r, y + up, z + Math.sin(b) * r, i == 0 ? 3.5 : Hashing.range(Hashing.mix(h, 3, 0, 0), 1.5, 2.7));
            }
        }

        boolean has(int bx, int by, int bz) {
            if (Math.abs(bx - x) > 10 || Math.abs(bz - z) > 10 || by < y - 4) return false;
            for (Faceted f : cubes) if (f.has(bx, by, bz)) return true;
            return false;
        }

        /** Whether a block is about its foot. */
        boolean near(int bx, int by, int bz) { return by < y + 4 && Math.hypot(bx + 0.5 - x, bz + 0.5 - z) < 8.5; }
    }

    /** A lump of crystal or rock cut by flat faces. */
    static final class Faceted {
        final double x, y, z;
        final double[][] cut;

        private Faceted(double x, double y, double z, double[][] cut) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.cut = cut;
        }

        /** A square-cut block: three pairs of faces nearly at right angles, turned any way, and a corner off. */
        static Faceted block(long h, double x, double y, double z, double size) {
            double yaw = Hashing.range(Hashing.mix(h, 11, 0, 0), 0, Math.PI), tilt = Hashing.range(Hashing.mix(h, 12, 0, 0), -0.6, 0.6);
            double cy = Math.cos(yaw), sy = Math.sin(yaw), ct = Math.cos(tilt), st = Math.sin(tilt);
            double[][] ax = {{cy * ct, st, sy * ct}, {-cy * st, ct, -sy * st}, {-sy, 0, cy}};
            double[][] cut = new double[7][];
            for (int i = 0; i < 6; i++) {
                double[] v = ax[i >> 1];
                double s = (i & 1) == 0 ? 1 : -1;
                cut[i] = new double[]{v[0] * s, v[1] * s, v[2] * s, size * Hashing.range(Hashing.mix(h, 13, i, 0), 0.6, 1.15)};
            }
            double s0 = Hashing.unit(Hashing.mix(h, 14, 0, 0)) < 0.5 ? 1 : -1, s2 = Hashing.unit(Hashing.mix(h, 15, 0, 0)) < 0.5 ? 1 : -1, k = 1 / Math.sqrt(3);
            cut[6] = new double[]{(ax[0][0] * s0 + ax[1][0] + ax[2][0] * s2) * k, (ax[0][1] * s0 + ax[1][1] + ax[2][1] * s2) * k, (ax[0][2] * s0 + ax[1][2] + ax[2][2] * s2) * k, size * 0.95};
            return new Faceted(x, y, z, cut);
        }

        /** Whether it stands clear of every walk and tunnel, with room over them. */
        boolean clear(Room c) {
            for (int dx = -6; dx <= 6; dx += 2) for (int dz = -6; dz <= 6; dz += 2) for (int dy = -7; dy <= 7; dy += 2) {
                int bx = (int) Math.floor(x) + dx, by = (int) Math.floor(y) + dy, bz = (int) Math.floor(z) + dz;
                if (has(bx, by, bz) && c.inWay(bx, by, bz)) return false;
            }
            return true;
        }

        boolean has(int bx, int by, int bz) {
            double px = bx + 0.5 - x, py = by + 0.5 - y, pz = bz + 0.5 - z;
            if (py < -9 || Math.abs(px) > 9 || Math.abs(pz) > 9 || py > 12) return false;
            for (double[] c : cut) if (px * c[0] + py * c[1] + pz * c[2] > c[3]) return false;
            return true;
        }
    }
}
