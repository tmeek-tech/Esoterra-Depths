package com.explorationremix.rune.effect;

import com.explorationremix.rune.engine.Chain;
import com.explorationremix.rune.engine.Element;
import net.minecraft.world.phys.Vec3;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a Cleave's slash tells the clients (0.27.0): its arc, its place in its chain and its finisher, in one number. */
class FxTest {
    @Test
    void aSlashsArcPlaceAndFinisherComeBackTheSame() {
        float[] halves = {0.0F, 0.96F, 1.92F, 2.97F};
        for (float half : halves) {
            for (int slash = -1; slash < Chain.MOST; slash++) {
                for (boolean finale : new boolean[]{false, true}) {
                    float a = Fx.cleaveA(half, slash, finale);
                    String what = half + " " + slash + " " + finale;
                    assertEquals(half, Fx.cleaveHalf(a), 1.0E-3, what);
                    assertEquals(slash, Fx.cleaveSlash(a), what);
                    assertEquals(finale, Fx.cleaveFinale(a), what);
                    assertTrue(Fx.of(Fx.Kind.CLEAVE, Vec3.ZERO, new Vec3(0, 0, 1), 0xFFFFFF, Element.NONE, 5.0F, a, 1).sane(), what);
                }
            }
        }
        assertFalse(Fx.cleaveFinale(Fx.cleaveA(2.97F, 39, false)));
    }
}
