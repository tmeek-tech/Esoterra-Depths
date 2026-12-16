package com.explorationremix.world.structure;

import com.explorationremix.world.terrain.RuinShapes;
import com.explorationremix.world.terrain.SurfaceRuins;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * A surface ruin's piece (0.38.7) keeps only what planned it; saved and read back, it draws the same ruin, so a pocket
 * built over several sittings (its chunks made on different days) comes out whole.
 */
class RuinPieceTest {
    static final SurfaceRuins.Probe GENTLE = new SurfaceRuins.Probe() {
        public int ground(int x, int z) { return 70 + (int) Math.floor(3 * Math.sin(x / 23.0) * Math.cos(z / 29.0)); }

        public int land(int x, int z) { return x < 0 ? SurfaceRuins.STONE | SurfaceRuins.LUSH : SurfaceRuins.SANDSTONE | SurfaceRuins.DRY; }

        public boolean solid(int x, int y, int z) { return y <= ground(x, z); }
    };

    @Test
    void aPieceDrawsTheSameRuinAfterSaving() {
        int pieces = 0, roads = 0;
        for (int i = 0; i < 12; i++) {
            // half lone pockets, half towns with a road each way (0.39.1)
            SurfaceRuins.Pocket p = i % 2 == 0 ? SurfaceRuins.plan(4242L + i, i * 37 - 200, i * 11, GENTLE, SurfaceRuins.Settings.DEFAULT)
                    : SurfaceRuins.plan(4242L + i, i * 37 - 200, i * 11, GENTLE, SurfaceRuins.Settings.MAIN,
                    java.util.List.of(new SurfaceRuins.RoadEnd(i * 37 - 200 + 190, i * 11, 77L + i), new SurfaceRuins.RoadEnd(i * 37 - 200, i * 11 - 170, 99L + i)));
            assertNotNull(p, "no pocket on gentle land");
            for (SurfaceRuins.Site s : p.sites()) {
                CompoundTag tag = new CompoundTag();
                RuinSave.save(s, tag);
                SurfaceRuins.Site back = RuinSave.read(tag);
                assertEquals(s.describe(), back.describe());
                assertEquals(s.flags, back.flags);
                assertEquals(s.groundMin, back.groundMin);
                if (s.kind.way()) {
                    assertEquals(s.width, back.width);
                    assertEquals(s.ax + " " + s.az + " " + s.bx + " " + s.bz, back.ax + " " + back.az + " " + back.bx + " " + back.bz);
                    // the piece's box (RuinPiece.box) comes from these
                    assertEquals(s.x0 + " " + s.z0 + " " + s.w + " " + s.d + " " + s.groundMax, back.x0 + " " + back.z0 + " " + back.w + " " + back.d + " " + back.groundMax);
                    if (s.kind == SurfaceRuins.Kind.ROAD) roads++;
                    continue;
                }
                RuinShapes.Design a = s.design(), b = back.design();
                assertEquals(a.count(), b.count(), s.describe());
                for (int x = 0; x < a.w; x++)
                    for (int z = 0; z < a.d; z++)
                        for (int y = a.lo; y <= a.hi; y++) assertEquals(a.rigid(x, y, z), b.rigid(x, y, z), s.describe());
                pieces++;
            }
        }
        assertEquals(true, pieces > 60, "ruins checked: " + pieces);
        assertEquals(true, roads > 20, "road pieces checked: " + roads);
    }
}
