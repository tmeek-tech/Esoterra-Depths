package com.explorationremix.world.lava;

import com.explorationremix.world.terrain.GalleriesField;
import net.minecraft.world.phys.AABB;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The lava plane (0.21.6): where its surface stands at a game time between two settings, and how deep it stands over
 * an entity's box (the fluid height the entity mixin gives it). Since 0.25.4 it climbs in one go to the brim of the
 * lower Galleries, which in the layer's default shape (bottom -784, 144 rows, the table 10 over the bottom) is 127
 * blocks over the table.
 */
class LavaPlaneTest {
    private static final int TABLE = -774, TOP = -641, BOTTOM = -784;
    private static final int RISE = GalleriesField.floodBrim(TOP) - TABLE;
    private static final LavaCycle STD = LavaCycle.standard(RISE);
    private static final int R0 = 18900, F0 = 22500;
    private final LavaPlane plane = LavaPlane.SERVER;

    @AfterEach
    void off() { plane.off(); }

    @Test
    void theFloodClimbsToABlockUnderTheLipsOfTheWaysUp() {
        assertEquals(127, RISE);
        assertEquals(R0, STD.start(LavaCycle.Phase.RISE));
        assertEquals(F0, STD.start(LavaCycle.Phase.FULL));
        plane.set(STD, TABLE, TOP, BOTTOM, F0, 0, true);
        double full = plane.surface(0, 0);
        assertEquals(TOP - 6 - LavaCycle.SURFACE_DROP, full, 1e-9, "full: as a lava source's surface in the row under the brim");
        // the crater floors round the holes up into the Wasteland have their top rock in row TOP - 6 and are walked on
        // from TOP - 5: the lava stops under that rock, so the crater floors and the ramps' heads stay dry
        assertTrue(full < TOP - 6, "the lava's surface is under the crater floors' top rock row");
        assertTrue(TOP - 5 - full > 1, "more than a block between the lava and the feet of a player on a crater floor");
    }

    @Test
    void theSurfaceCountsOnWithTheGameTime() {
        assertFalse(plane.on());
        assertTrue(Double.isNaN(plane.surface(0, 0)), "no plane before it is set");
        // set at game time 1000 with the cycle at the start of the rise
        plane.set(STD, TABLE, TOP, BOTTOM, R0, 1000, false);
        assertTrue(plane.on());
        assertTrue(Double.isNaN(plane.surface(1000, 0)), "down at its table: the table's own lava blocks are the surface");
        assertEquals(STD.height(R0 + 1800), plane.height(2800, 0), 1e-12);
        assertEquals(TABLE - LavaCycle.SURFACE_DROP + RISE / 2.0, plane.surface(2800, 0), 1e-9, "halfway up the rise at half its time");
        assertEquals(STD.height(R0 + 1800.5), plane.height(2800, 0.5F), 1e-12, "between ticks for drawing");
        assertTrue(plane.height(2800, 0.5F) > plane.height(2800, 0), "still climbing between ticks");
        assertEquals(TABLE - LavaCycle.SURFACE_DROP + RISE, plane.surface(1000 + F0 - R0, 0), 1e-9, "full: at the brim");
        assertEquals(TABLE - LavaCycle.SURFACE_DROP, plane.floor(), 1e-12);
        assertSame(STD, plane.cycle());
        assertEquals(TABLE, plane.tableY());
        // a held clock stays where it was set
        plane.set(STD, TABLE, TOP, BOTTOM, R0 + 1800, 5000, true);
        assertEquals(RISE / 2.0, plane.height(5000, 0), 1e-9);
        assertEquals(RISE / 2.0, plane.height(90_000, 0.7F), 1e-9);
        plane.off();
        assertEquals(0, plane.height(5000, 0), 0);
        assertNull(plane.cycle());
    }

    @Test
    void anEntityUnderTheSurfaceIsInItsLavaAsDeepAsItStands() {
        int at = STD.tickForLevel(10);
        plane.set(STD, TABLE, TOP, BOTTOM, at, 0, true);           // held early in the rise, about 10 blocks up
        double h = STD.height(at);
        assertTrue(h > 9.5 && h < 10.5, "about 10 blocks up: " + h);
        double s = TABLE - LavaCycle.SURFACE_DROP + h;
        // a player standing on the floor of the band, 1.8 tall: in lava up to the surface
        AABB feet = new AABB(0.2, TABLE, 0.2, 0.8, TABLE + 1.8, 0.8);
        assertEquals(s - TABLE, plane.depth(feet, 0), 1e-9);
        // wading at the edge: the feet just under the surface
        AABB wading = feet.move(0, s - TABLE - 0.3, 0);
        assertEquals(0.3, plane.depth(wading, 0), 1e-9);
        // standing on a ledge over it: dry
        assertEquals(0, plane.depth(feet.move(0, h + 0.5, 0), 0), 0);
        // wholly under the plane's floor (in the table's own lava, or a hollow under it): the blocks there answer
        assertEquals(0, plane.depth(feet.move(0, -3, 0), 0), 0);
        // the plane down at its table: nothing
        plane.set(STD, TABLE, TOP, BOTTOM, 0, 0, true);
        assertEquals(0, plane.depth(feet, 0), 0);
        assertFalse(plane.under(TABLE + 0.5, 0, 0));
    }

    @Test
    void underTellsAPointInTheLavaFromOneOverOrUnderIt() {
        plane.set(STD, TABLE, TOP, BOTTOM, F0, 0, true);               // full
        double s = TABLE - LavaCycle.SURFACE_DROP + RISE;
        assertTrue(plane.under(s - 0.01, 0, 0));
        assertFalse(plane.under(s + 0.01, 0, 0));
        assertTrue(plane.under(TABLE - LavaCycle.SURFACE_DROP, 0, 0), "its floor is in it");
        assertFalse(plane.under(TABLE - 1, 0, 0), "the table's own lava is blocks");
    }

    @Test
    void settingTheSameClockAgainKeepsItsPlace() {
        // the server sets it every tick with the clock one tick on: nothing changes, the height cache stays good
        plane.set(STD, TABLE, TOP, BOTTOM, R0 + 100, 500, false);
        double h = plane.height(600, 0);
        for (int k = 1; k <= 50; k++) plane.set(STD, TABLE, TOP, BOTTOM, R0 + 100 + k, 500 + k, false);
        assertEquals(h, plane.height(600, 0), 0);
        assertEquals(STD.height(R0 + 200), h, 1e-12);
        // a clock set elsewhere moves it at once
        plane.set(STD, TABLE, TOP, BOTTOM, F0, 600, false);
        assertEquals(RISE, plane.height(600, 0), 1e-12);
    }
}
