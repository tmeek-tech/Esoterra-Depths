package com.explorationremix.world.terrain;

import java.util.ArrayList;
import java.util.List;

/**
 * Where the Deep Gardens' two kinds of gate land: the way in from the Blue Reaches (band 2's lower landing, on the top
 * storey) and the way down to the Wasteland (band 3's upper landing, on the bottom storey). The fields pull their floors
 * to these landings and keep their vents away from them.
 */
interface GardensGates {
    /** A landing: its centre across, its floor as a row of the layer (0 = the layer's bottom row), and which way it leads. */
    record Gate(double x, double z, double floor, boolean entry, Plans.Gate source) {}

    /** Every landing within {@code r} of (x, z), in a fixed order. */
    List<Gate> near(double x, double z, double r);

    /** The game's gates, as {@link Plans} places them: one of each kind per cell. */
    static GardensGates of(Plans plans, Shape shape) {
        int bottom = shape.bottom(Terrain.GARDENS);
        // the landings of the nine cells round the last cell asked, per thread: every column of a tile asks round the
        // same cell, and looking them up again was a fifth of a column's work (0.39.5)
        ThreadLocal<Ring> rings = ThreadLocal.withInitial(Ring::new);
        return (x, z, r) -> {
            List<Gate> out = new ArrayList<>(2);
            int cx = plans.cellOf(x), cz = plans.cellOf(z);
            Ring ring = rings.get();
            if (!ring.made || ring.cx != cx || ring.cz != cz) ring.fill(plans, bottom, cx, cz);
            for (int q = 0; q < 9; q++) {
                Gate in = ring.in[q];
                if (GardensMath.within(in.x() - x, in.z() - z, r)) out.add(in);
                Gate down = ring.down[q];
                if (GardensMath.within(down.x() - x, down.z() - z, r)) out.add(down);
            }
            return out;
        };
    }

    /** The two landings of each of the nine cells round one, in the order {@link #of} lists them. */
    final class Ring {
        boolean made;
        int cx, cz;
        final Gate[] in = new Gate[9], down = new Gate[9];

        void fill(Plans plans, int bottom, int cx, int cz) {
            int q = 0;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++, q++) {
                    Plans.Gate a = plans.gate(2, cx + dx, cz + dz);
                    in[q] = new Gate(a.lx, a.lz, a.lFloor - bottom, true, a);
                    Plans.Gate b = plans.gate(3, cx + dx, cz + dz);
                    down[q] = new Gate(b.ux, b.uz, b.uFloor - bottom, false, b);
                }
            this.cx = cx;
            this.cz = cz;
            made = true;
        }
    }

    /** Fixed landings (the offline preview's: round 1's spots, with the game's floors). */
    static GardensGates fixed(List<Gate> gates) {
        return (x, z, r) -> {
            List<Gate> out = new ArrayList<>(2);
            for (Gate g : gates) if (Math.hypot(g.x() - x, g.z() - z) <= r) out.add(g);
            return out;
        };
    }
}
