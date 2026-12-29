package com.explorationremix.world.gen;

import com.explorationremix.world.terrain.Overhead;
import com.explorationremix.world.terrain.RootKind;
import net.minecraft.SharedConstants;
import net.minecraft.server.Bootstrap;
import net.minecraft.util.valueproviders.ConstantFloat;
import net.minecraft.util.valueproviders.TrapezoidFloat;
import net.minecraft.util.valueproviders.UniformFloat;
import net.minecraft.world.level.levelgen.carver.CanyonCarverConfiguration;
import net.minecraft.world.level.levelgen.carver.CarverDebugSettings;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Checks of which of vanilla's ravines are left out (0.48.5, {@link SurfaceRavines}; Taran: "remove vanilla surface ravines"): those
 * that come through the ground on land, wherever along their way, and neither those deep under it nor those in the sea's floor.
 */
class SurfaceRavinesTest {
    private static CanyonCarverConfiguration vanilla;

    @BeforeAll
    static void vanillasRavine() {
        SharedConstants.tryDetectVersion();
        try {
            Bootstrap.bootStrap();
        } catch (ExceptionInInitializerError e) {
            // Its last step, Forge's network, needs the mod loader, which no test has; the registries it began with are filled.
        }
        vanilla = new CanyonCarverConfiguration(0.01F, null, ConstantFloat.of(3), null, CarverDebugSettings.DEFAULT, null, UniformFloat.of(-0.125F, 0.125F),
                new CanyonCarverConfiguration.CanyonShapeConfiguration(UniformFloat.of(0.75F, 1), TrapezoidFloat.of(0, 6, 2), 3, UniformFloat.of(0.75F, 1), 1, 0));
    }

    private interface Ground { int at(int x, int z); }

    private static SurfaceRavines over(Ground g, boolean sea) {
        return new SurfaceRavines(new Overhead() {
            @Override
            public Surface at(int x, int z) { return new Surface(g.at(x, z), RootKind.NONE, sea, true, Cover.PLAINS, false, sea); }
        });
    }

    /** A ravine heading along x from 0 0, as one in the middle of vanilla's range. */
    private static SurfaceRavines.Ravine ravine(long seed, double y) { return new SurfaceRavines.Ravine(seed, 0, y, 0, 3, 0, 0, 100, 3); }

    private static boolean opens(SurfaceRavines r, long seed, double y) { return r.opens(vanilla, 1088, ravine(seed, y)); }

    @Test
    void thoseThroughTheGroundOnLandAreLeftOut() {
        Random random = new Random(5);
        for (int i = 0; i < 200; i++) {
            long seed = random.nextLong();
            assertTrue(opens(over((x, z) -> 66, false), seed, 60), "a ravine at y 60 under ground at 66 stays shut");
            assertFalse(opens(over((x, z) -> 110, false), seed, 60), "a ravine at y 60 opens through ground at 110");
            assertFalse(opens(over((x, z) -> 40, true), seed, 45), "a ravine in the sea's floor counts as one on land");
        }
    }

    @Test
    void oneValleyAlongItsWayIsEnough() {
        int open = 0;
        Random random = new Random(6);
        for (int i = 0; i < 200; i++) if (opens(over((x, z) -> x > 40 && x < 70 ? 62 : 120, false), random.nextLong(), 58)) open++;
        assertTrue(open > 150, "only " + open + " of 200 ravines open in the valley they cross");
    }

    @Test
    void theSameAnswerTwice() {
        SurfaceRavines r = over((x, z) -> 74 + (int) (6 * Math.sin(x / 20.0)), false);
        int open = 0;
        for (long seed = 0; seed < 300; seed++) {
            boolean first = opens(r, seed, 56);
            assertEquals(first, opens(r, seed, 56));
            assertEquals(first, opens(over((x, z) -> 74 + (int) (6 * Math.sin(x / 20.0)), false), seed, 56));
            if (first) open++;
        }
        assertTrue(open > 20 && open < 290, open + " of 300 open");
    }
}
