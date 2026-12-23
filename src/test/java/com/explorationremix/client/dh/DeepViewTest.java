package com.explorationremix.client.dh;

import com.explorationremix.world.terrain.Shape;
import com.explorationremix.world.terrain.TerrainSettings;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Distant Horizons' far land in the deep world (DeepView, client.dh.DhLink): the zones of height drawn on their own,
 * which zone a camera is in, which points of a far column are kept, and the fog that carries on past the edge.
 */
class DeepViewTest {
    private static final Shape SHAPE = new Shape(TerrainSettings.defaults(), -64);
    private static final List<DeepView.Zone> ZONES = DeepView.zones(SHAPE);
    /** Distant Horizons' point layout (FullDataPointUtil, 3.3.0 to its development head). */
    private static final int HEIGHT_SHIFT = 32, HEIGHT_MASK = 4095, BOTTOM_SHIFT = 44, BOTTOM_MASK = 4095;

    @Test
    void theDefaultWorldHasThreeZonesSharingTheirBands() {
        // Blue Reaches with the bands over and under it; the Deep Gardens likewise; the Wasteland and the Galleries,
        // with no band between them, as one
        assertEquals(3, ZONES.size());
        assertZone(ZONES.get(0), 0, 0, -288, -65);
        assertZone(ZONES.get(1), 1, 1, -496, -273);
        assertZone(ZONES.get(2), 2, 3, SHAPE.floorY, -481);
        assertEquals(-784, SHAPE.floorY);
        for (int i = 0; i < SHAPE.layerCount; i++) {
            DeepView.Zone z = ZONES.get(DeepView.zoneOfLayer(ZONES, i));
            assertTrue(z.contains(SHAPE.top(i)) && z.contains(SHAPE.bottom(i)), "layer " + i + " inside its zone");
        }
        for (int b = 1; b <= SHAPE.layerCount; b++) {
            if (SHAPE.bandThickness(b) == 0) continue;
            int inBand = SHAPE.bandTop(b);
            long holding = ZONES.stream().filter(z -> z.contains(inBand)).count();
            assertEquals(b == 1 ? 1 : 2, holding, "band " + b + " is in the zones over and under it");
        }
    }

    private static void assertZone(DeepView.Zone z, int first, int last, int lo, int hi) {
        assertEquals(first, z.firstLayer());
        assertEquals(last, z.lastLayer());
        assertEquals(lo, z.lo());
        assertEquals(hi, z.hi());
    }

    @Test
    void aZonesFarChunksStartInTheBandUnderIt() {
        assertEquals(-288, DeepView.madeFrom(SHAPE, ZONES.get(0)));
        assertEquals(-496, DeepView.madeFrom(SHAPE, ZONES.get(1)));
        assertEquals(SHAPE.floorY, DeepView.madeFrom(SHAPE, ZONES.get(2)), "the last zone has no band under it");
        // whatever the bands' thickness: on a section's boundary with a noise cell of band rock under the layer, and no more
        // than a section lower than the zone
        TerrainSettings d = TerrainSettings.defaults();
        for (int thickness = 8; thickness <= 64; thickness++) {
            Shape s = new Shape(new TerrainSettings(thickness, d.gateSpacing(), d.passageRadius(), d.landingRadius(), d.layers()), -64);
            for (DeepView.Zone z : DeepView.zones(s)) {
                if (z.lastLayer() == s.layerCount - 1) continue;
                int from = DeepView.madeFrom(s, z);
                assertEquals(0, Math.floorMod(from, 16));
                assertTrue(from + 7 < s.bottom(z.lastLayer()), from + " for " + z);
                assertTrue(from > z.lo() - 16, from + " for " + z);
            }
        }
    }

    @Test
    void theCameraKeepsItsZoneWhileInABand() {
        assertEquals(DeepView.SURFACE, DeepView.zoneAt(SHAPE, ZONES, 70, DeepView.SURFACE));
        assertEquals(DeepView.SURFACE, DeepView.zoneAt(SHAPE, ZONES, -64, 0), "the pack's own floor is the surface");
        // band 1, under the pack's old floor: whichever side the camera came from
        assertEquals(DeepView.SURFACE, DeepView.zoneAt(SHAPE, ZONES, -72, DeepView.SURFACE));
        assertEquals(0, DeepView.zoneAt(SHAPE, ZONES, -72, 0));
        assertEquals(0, DeepView.zoneAt(SHAPE, ZONES, -150.5, DeepView.SURFACE));
        // band 2, between the Blue Reaches and the Deep Gardens
        assertEquals(0, DeepView.zoneAt(SHAPE, ZONES, -280, 0));
        assertEquals(1, DeepView.zoneAt(SHAPE, ZONES, -280, 1));
        assertEquals(1, DeepView.zoneAt(SHAPE, ZONES, -280, DeepView.SURFACE), "arriving in a band from elsewhere: the layer under it");
        assertEquals(1, DeepView.zoneAt(SHAPE, ZONES, -400, 0));
        // the Wasteland and the Galleries share a zone
        assertEquals(2, DeepView.zoneAt(SHAPE, ZONES, -560, 1));
        assertEquals(2, DeepView.zoneAt(SHAPE, ZONES, -700, 2));
        assertEquals(2, DeepView.zoneAt(SHAPE, ZONES, -800, 2), "under the floor");
    }

    @Test
    void aColumnKeepsThePointsThatReachIntoTheZone() {
        int minY = SHAPE.floorY;
        // top down: sky, grass, stone down into the first band, the Blue Reaches' air, its floor rock running down
        // through band 2 into the Deep Gardens, their air, and rock to the floor
        long[] column = {
                point(1, 70, 320), point(2, 64, 70), point(3, -76, 64),
                point(0, -250, -76), point(4, -300, -250),
                point(0, -470, -300), point(5, minY, -470)};
        DeepView.Zone blue = ZONES.get(0);
        long[] out = new long[column.length];
        int kept = DeepView.trim(column, column.length, out, blue.lo() - minY, blue.hi() - minY, HEIGHT_SHIFT, HEIGHT_MASK, BOTTOM_SHIFT, BOTTOM_MASK);
        // the stone reaching down into band 1, the air and the rock that runs past the zone's bottom, kept whole
        assertArrayEquals(new long[]{column[2], column[3], column[4]}, java.util.Arrays.copyOf(out, kept));
        DeepView.Zone gardens = ZONES.get(1);
        kept = DeepView.trim(column, column.length, out, gardens.lo() - minY, gardens.hi() - minY, HEIGHT_SHIFT, HEIGHT_MASK, BOTTOM_SHIFT, BOTTOM_MASK);
        assertArrayEquals(new long[]{column[4], column[5], column[6]}, java.util.Arrays.copyOf(out, kept));
        // a point ending right at a zone's edge stays out; one block over it comes in
        long touching = point(9, -64, 0);
        long reaching = point(9, -65, 0);
        assertEquals(0, DeepView.trim(new long[]{touching}, 1, out, blue.lo() - minY, blue.hi() - minY, HEIGHT_SHIFT, HEIGHT_MASK, BOTTOM_SHIFT, BOTTOM_MASK));
        assertEquals(1, DeepView.trim(new long[]{reaching}, 1, out, blue.lo() - minY, blue.hi() - minY, HEIGHT_SHIFT, HEIGHT_MASK, BOTTOM_SHIFT, BOTTOM_MASK));
    }

    /** A point of block {@code id} from {@code bottom} up to (not into) {@code top}, as Distant Horizons packs it. */
    private static long point(int id, int bottom, int top) {
        int relBottom = bottom - SHAPE.floorY;
        return (id & 0xFFFFFFFFL) | (long) (top - bottom) << HEIGHT_SHIFT | (long) relBottom << BOTTOM_SHIFT;
    }

    @Test
    void theFarLandsFogMeetsVanillasAtTheEdge() {
        // the Basalt Galleries' fog (reach 1.45 of 160) at render distance 12
        float near = 0.3F * 232, far = 232, edge = 192;
        float[] fog = DeepView.lodFog(near, far, edge);
        assertNotNull(fog);
        assertEquals(far, fog[1], 0);
        assertEquals(DeepView.vanillaFog(near, far, edge), DeepView.linearFog(fog[0], fog[1], edge), 1e-5F);
        assertTrue(fog[0] < edge);
        // and one that reaches far past the edge starts as vanilla's does
        float[] wide = DeepView.lodFog(300, 1000, 192);
        assertNotNull(wide);
        assertArrayEquals(new float[]{300, 1000}, wide, 0);
    }

    @Test
    void fogThatEndsAtTheEdgeHidesTheFarLand() {
        // the default fog distance, 160, inside render distance 12: nothing past the edge would show but fog
        assertNull(DeepView.lodFog(48, 160, 192));
        assertNull(DeepView.lodFog(57.6F, 192, 192));
        // all but a sliver of fog at the edge counts as hidden
        float near = 60, edge = 192;
        float far = edge + 0.5F;
        assertTrue(DeepView.vanillaFog(near, far, edge) > DeepView.HIDDEN_AT);
        assertNull(DeepView.lodFog(near, far, edge));
    }

    @Test
    void theFogClosesInSteadily() {
        assertEquals(4096, DeepView.blend(0, 4096, 160), 0);
        assertEquals(160, DeepView.blend(1, 4096, 160), 0);
        float last = Float.MAX_VALUE;
        for (int i = 0; i <= 20; i++) {
            float f = DeepView.blend(i / 20F, 4096, 160);
            assertTrue(f <= last, "never backs off");
            last = f;
        }
        // halfway in, the fog is within twice the cave's own distance, not halfway out to the far land's edge
        assertTrue(DeepView.blend(0.5F, 4096, 160) < 320);
    }

    @Test
    void sectionsPastTheFogAreLeftUndrawn() {
        // a 512-block section whose near edge is 300 blocks east of the camera
        assertTrue(DeepView.pastFog(0.5, 0.5, 300, -256, 512, 232));
        assertFalse(DeepView.pastFog(0.5, 0.5, 240, -256, 512, 232), "within the fog's end and the margin");
        assertFalse(DeepView.pastFog(0.5, 0.5, -256, -256, 512, 232), "the camera's own section");
        assertEquals(0, DeepView.groundDistance(10, 10, 0, 0, 64), 0);
        assertEquals(5, DeepView.groundDistance(-3, -4, 0, 0, 64), 1e-9);
    }
}
