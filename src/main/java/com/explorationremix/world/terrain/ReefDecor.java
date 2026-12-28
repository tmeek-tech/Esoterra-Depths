package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.ElementDecor.What;
import com.explorationremix.world.terrain.ElementDecor.World;

import java.util.ArrayList;
import java.util.List;

/**
 * What stands on the ore of the Basalt Galleries' halls of metal (0.47.0, {@link GalleriesLandscape#reef}), chunk by chunk and
 * a pure function of the seed but for the blocks it looks at: green garnet and rubies on the Chromite Reefs' black seams; the
 * Nickel Falls' metal, some of it still molten, where it stands proud of the walls, hangs from the vault and lies in heaps at the foot of its falls, and
 * the green crust along its edges; the Cobalt Gardens' sprays and crusts of bloom along their veins. {@code
 * world.feature.ElementCavesFeature} puts the blocks down.
 */
public final class ReefDecor {
    private final Terrain t;
    private final World w;
    private final int x0, z0, lo, hi;
    private final long seed;
    private final Perlin a, b;
    /** What to put down, in fours (x and z packed, y, what, direction): put down once all of it is settled, so nothing grows on what this pass itself adds. */
    private final List<int[]> out = new ArrayList<>();

    private ReefDecor(Terrain t, int cx, int cz, World w) {
        this.t = t;
        this.w = w;
        x0 = cx << 4;
        z0 = cz << 4;
        lo = t.shape.waterY(Terrain.GALLERIES);
        hi = t.shape.top(Terrain.GALLERIES);
        seed = t.seed ^ 0x5265656673L;
        a = new Perlin(Hashing.mix(seed, 1, 0, 0));
        b = new Perlin(Hashing.mix(seed, 2, 0, 0));
    }

    /** Dresses the part of any hall of metal that lies in chunk (cx, cz). Returns how many blocks it put down. */
    public static int chunk(Terrain t, int cx, int cz, World w) {
        if (t.galleries == null) return 0;
        ReefDecor r = null;
        for (int x = cx << 4; x < (cx << 4) + 16; x++) for (int z = cz << 4; z < (cz << 4) + 16; z++) {
            int kind = t.looks.reef(x, z);
            if (kind == GalleriesLandscape.NO_REEF) continue;
            if (r == null) r = new ReefDecor(t, cx, cz, w);
            r.column(kind, x, z);
        }
        return r == null ? 0 : r.write();
    }

    private int write() {
        for (int[] p : out) w.put(p[0], p[1], p[2], What.values()[p[3]], p[4]);
        return out.size();
    }

    private void put(int x, int y, int z, What what, int dir) { out.add(new int[]{x, y, z, what.ordinal(), dir}); }

    /** 0 to 1 by place, one draw for each {@code k}. */
    private double roll(int x, int y, int z, int k) { return Hashing.unit(Hashing.mix(seed ^ (0x9E3779B97F4A7C15L * k), x, y, z)); }

    private void column(int kind, int x, int z) {
        if (kind == GalleriesLandscape.NICKEL) drips(x, z);
        for (int y = lo; y <= hi; y++) {
            if (w.at(x, y, z) != World.AIR) continue;
            switch (kind) {
                case GalleriesLandscape.CHROMITE -> chromite(x, y, z);
                case GalleriesLandscape.NICKEL -> nickel(x, y, z);
                default -> cobalt(x, y, z);
            }
        }
    }

    /** What is on side {@code d ^ 1} of a block: what something in it growing along {@code d} would grow on. */
    private int behind(int x, int y, int z, int d) {
        int[] v = ElementDecor.DIRS[d];
        return w.at(x - v[0], y - v[1], z - v[2]);
    }

    /** Films of {@code what} on every side of a block that has rock of kind {@code on} or more. */
    private void film(int x, int y, int z, What what, int on) {
        for (int d = 0; d < 6; d++) if (behind(x, y, z, d) >= on) put(x, y, z, what, d);
    }

    // ------------------------------------------------------------------------------------------------ chromium
    /** Rubies in small bright patches on the seams, and garnet over broader ones. */
    private void chromite(int x, int y, int z) {
        int from = (int) (roll(x, y, z, 1) * 6), d = -1;
        for (int i = 0; i < 6 && d < 0; i++) if (behind(x, y, z, (from + i) % 6) == World.ORE) d = (from + i) % 6;
        if (d < 0) return;
        double roll = roll(x, y, z, 2), ruby = a.noise3(x * 0.075, y * 0.075, z * 0.075) - 0.36, green = b.noise3(x * 0.085, y * 0.085, z * 0.085);
        if (roll < 3.2 * ruby) put(x, y, z, roll(x, y, z, 3) < 0.55 ? What.RUBY : What.RUBY_BUD, d);
        else if (green > 0.13 && roll(x, y, z, 4) < 5 * (green - 0.13)) film(x, y, z, What.UVAROVITE, World.ORE);
    }

    // ------------------------------------------------------------------------------------------------ nickel
    /** How strong the flow must be to stand a block proud of the rock. */
    private static final double PROUD = 0.27;

    private void nickel(int x, int y, int z) {
        boolean floor = w.at(x, y - 1, z) >= World.ROCK, near = floor;
        for (int d = 0; d < 6 && !near; d++) near = behind(x, y, z, d) >= World.ROCK;
        if (!near && !floor) return;
        double flow = t.palette.nickelFlow(x, y, z);
        // the falls themselves, a block out from the wall, and a heap a block or two high where one meets the floor
        for (int d = 2; d < 6; d++) {
            int[] v = ElementDecor.DIRS[d];
            if (flow > PROUD && ore(x - v[0], y, z - v[2]) && open(x, y, z, v) || floor && roll(x, y, z, 5) < 0.75 && heap(x, y, z, v)) {
                put(x, y, z, t.palette.nickelMolten(x, y, z, flow) ? What.MOLTEN_PENTLANDITE : What.PENTLANDITE, 1);
                return;
            }
        }
        // the crust of green along its edges, where the damp gets at it
        if (flow > -0.05 && flow < 0.16 && roll(x, y, z, 6) < 0.18 + 1.6 * a.noise3(x * 0.11, y * 0.11, z * 0.11)) film(x, y, z, What.NICKEL_BLOOM, World.ROCK);
    }

    /** Whether the rock at a place is the falls' metal: by the plan rather than the blocks, which a neighbour chunk may have added to. */
    private boolean ore(int x, int y, int z) {
        return w.at(x, y, z) == World.ORE && ((x >> 4) == (x0 >> 4) && (z >> 4) == (z0 >> 4) || t.rockAt(x, y, z));
    }

    /** Room to pass in front of a block on a wall. */
    private boolean open(int x, int y, int z, int[] v) {
        for (int i = 1; i <= 4; i++) if (w.at(x + v[0] * i, y, z + v[2] * i) != World.AIR) return false;
        return true;
    }

    /** Whether a fall comes down the wall one or two blocks behind a block of floor. */
    private boolean heap(int x, int y, int z, int[] v) {
        if (!open(x, y, z, v)) return false;
        int bx = x - 2 * v[0], bz = z - 2 * v[2];
        return w.at(x - v[0], y, z - v[2]) == World.AIR && w.at(bx, y + 1, bz) == World.ORE && w.at(bx, y + 4, bz) == World.ORE
                && t.palette.nickelFlow(bx, y + 3, bz) > PROUD;
    }

    /** The metal that set as it dripped from the vault: points three to ten blocks long, wide at the root, one or two to a square of eight blocks. */
    private void drips(int x, int z) {
        double most = 0;
        int cx = Math.floorDiv(x, 8), cz = Math.floorDiv(z, 8);
        for (int i = cx - 1; i <= cx + 1; i++) for (int k = cz - 1; k <= cz + 1; k++) for (int n = 0; n < 2; n++) {
            long h = Hashing.mix(seed, i, 77 + n, k);
            double r = Hashing.range(Hashing.mix(h, 3, 0, 0), 1.0, 2.6), len = Hashing.range(Hashing.mix(h, 4, 0, 0), 3, 5.5) * Math.sqrt(r);
            double d = Math.hypot((i + Hashing.unit(Hashing.mix(h, 1, 0, 0))) * 8 - x - 0.5, (k + Hashing.unit(Hashing.mix(h, 2, 0, 0))) * 8 - z - 0.5);
            if (d < r) most = Math.max(most, len * (1 - d / r));
        }
        int long0 = (int) Math.round(most + 1.4 * (roll(x, 0, z, 7) - 0.5));
        if (long0 < 1) return;
        for (int y = hi - 1; y > lo + 6; y--) {
            if (w.at(x, y, z) != World.AIR || w.at(x, y + 1, z) != World.ORE || t.palette.nickelFlow(x, y + 1, z) < 0.2) continue;
            // never low over the ground
            int room = 0;
            while (room < long0 + 6 && w.at(x, y - room, z) == World.AIR) room++;
            // the longest are still dripping
            int n = Math.min(long0, room - 5);
            for (int i = 0; i < n; i++) put(x, y - i, z, i == n - 1 && n > 4 ? What.MOLTEN_PENTLANDITE : What.PENTLANDITE, 1);
            y -= room;
        }
    }

    // ------------------------------------------------------------------------------------------------ cobalt
    /** Beds of bloom, thick at their middles, and a crust on the rock round their edges. */
    private void cobalt(int x, int y, int z) {
        int from = (int) (roll(x, y, z, 1) * 6), d = -1;
        for (int i = 0; i < 6 && d < 0; i++) if (behind(x, y, z, (from + i) % 6) >= World.ROCK) d = (from + i) % 6;
        if (d < 0) return;
        double garden = t.palette.cobaltGarden(x, y, z) + 0.12 * a.noise3(x * 0.2, y * 0.2, z * 0.2), roll = roll(x, y, z, 2);
        if (roll < 1.9 * (garden - 0.12)) put(x, y, z, What.COBALT_BLOOM, d);
        else if (garden > 0.05 && garden < 0.3 && roll(x, y, z, 3) < 0.55) film(x, y, z, What.COBALT_CRUST, World.ROCK);
    }
}
