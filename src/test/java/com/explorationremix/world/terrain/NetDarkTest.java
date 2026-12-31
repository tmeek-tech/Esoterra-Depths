package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** The dark caverns' plan. */
class NetDarkTest {
    /** The distance to a cavern's edge is that of its nearest cell to the last bit, as each cell's own distance has it: the plans of the Blue Reaches hang on it. */
    @Test
    void theNearestCellsDistanceToTheLastBit() {
        Random r = new Random(4);
        NetDark.Plan plan = new NetDark.Plan(-3, 7, 768, 200);
        for (int round = 0; round < 4000; round++) {
            NetDark.Region g = new NetDark.Region();
            plan.bound(g, r.ints(r.nextInt(60), 0, plan.N * plan.N).toArray());
            // some points in the middle between cells, as near to several of them
            boolean even = round % 2 == 0;
            double x = even ? plan.px(r.nextInt(plan.N)) : plan.x0 + r.nextDouble() * 900, z = even ? plan.pz(r.nextInt(plan.N)) : plan.z0 + r.nextDouble() * 900;
            double want = 1e9;
            for (int c : g.boundary) want = Math.min(want, Math.hypot(plan.px(c / plan.N) - x, plan.pz(c % plan.N) - z));
            assertEquals(want, plan.distTo(g, x, z), 0.0);
        }
    }
}
