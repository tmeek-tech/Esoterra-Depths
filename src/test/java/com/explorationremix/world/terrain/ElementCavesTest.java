package com.explorationremix.world.terrain;

import com.explorationremix.world.terrain.Net.Chamber;
import com.explorationremix.world.terrain.Net.Kind;
import org.junit.jupiter.api.Test;

import java.util.EnumMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** The Blue Reaches' element caves (0.47.0): that there are enough of them to find, joined to the network. */
class ElementCavesTest {
    @Test
    void mostCellsHaveOneOfEach() {
        Terrain t = new Terrain(TerrainSettings.defaults(), -64, 12345L);
        int cells = 0;
        Map<Kind, Integer> found = new EnumMap<>(Kind.class);
        for (int cx = -2; cx < 2; cx++) for (int cz = -2; cz < 2; cz++) {
            cells++;
            Net n = t.network.network(Terrain.BLUE, cx, cz);
            for (Chamber c : n.ch) {
                if (!c.gem()) continue;
                System.out.printf("cell %d %d %s keep %s at %.0f %.0f f0 %.0f %.0fx%.0f h %.0f doors %d%n", cx, cz, c.kind, c.keep, c.x, c.z, c.f0, 2 * c.rx, 2 * c.rz, c.h, c.deg);
                if (c.keep) found.merge(c.kind, 1, Integer::sum);
            }
        }
        System.out.println(cells + " cells: " + found);
        System.out.printf("cell W %d T %d B %d%n", (int) t.shape.waterY(Terrain.BLUE), t.shape.top(Terrain.BLUE), t.shape.bottom(Terrain.BLUE));
        for (Kind k : new Kind[]{Kind.KUNZITE, Kind.MICA, Kind.PITCH})
            assertTrue(found.getOrDefault(k, 0) >= cells * 0.6, k + " in " + found.getOrDefault(k, 0) + " of " + cells + " cells");
    }
}
