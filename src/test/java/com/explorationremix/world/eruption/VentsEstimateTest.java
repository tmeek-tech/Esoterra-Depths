package com.explorationremix.world.eruption;

import com.explorationremix.world.lava.LavaFlood;
import com.explorationremix.world.terrain.Net;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A far vent whose chunk is not loaded is taken from the field (Vents.estimate, 0.29.2): its crater floor the crater's
 * depth under the stack's top, its rim that top just outside the crater, its mouth over both, no lava in it, the room
 * over it counted as the most; and every stack the field makes reads within the rows a world read accepts.
 */
class VentsEstimateTest {
    private static final LavaFlood.Band BAND = new LavaFlood.Band(-780, 40, -641, -800, -593);

    private static Net.Vent vent(double height, double depth, double r, double stackR) {
        Net.Vent v = new Net.Vent();
        v.x = 100.7;
        v.z = -50.2;
        v.height = height;
        v.depth = depth;
        v.r = r;
        v.stackR = stackR;
        v.y = Double.NaN;
        return v;
    }

    @Test
    void aFarVentIsTakenFromTheField() {
        Vents.Read r = Vents.estimate(BAND, vent(50, 4, 2, 7));
        assertEquals(100, r.x());
        assertEquals(-51, r.z());
        assertEquals(-780 + 46, r.top());
        // just outside the crater the stack's top is 2 (3 / 7)^2 = 0.37 rows lower than its middle
        assertEquals(-780 + 49, r.rim());
        assertEquals(-780 + 50, r.mouthY());
        assertEquals(Vents.NONE, r.lavaTop());
        assertEquals(r.mouthY(), r.startY());
        assertEquals(Vents.ROOM_CAP, r.room());
    }

    @Test
    void everyStackTheFieldMakesReadsWithinTheRows() {
        // the field's stacks: 47 to 62 rows over the table, craters 1.6 to 3 across and 3 to 6 deep, feet 5 to 9
        for (double h : new double[]{47, 54.5, 62}) {
            for (double depth : new double[]{3, 6}) {
                for (double cr : new double[]{1.6, 3}) {
                    for (double sr : new double[]{5, 9}) {
                        Vents.Read r = Vents.estimate(BAND, vent(h, depth, cr, sr));
                        int over = r.top() - BAND.tableY();
                        String at = "height " + h + ", depth " + depth + ", crater " + cr + ", foot " + sr;
                        assertTrue(over >= Vents.TOP_LO && over <= Vents.TOP_HI, "floor " + over + " over the table, " + at);
                        assertTrue(r.mouthY() > r.top() && r.mouthY() > r.rim(), "mouth not over the floor and the rim, " + at);
                        assertTrue(r.mouthY() - r.top() <= depth + 1, "mouth too high over the floor, " + at);
                    }
                }
            }
        }
    }
}
