package com.explorationremix.world.surface;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The land's height bands ({@link HeightBands}, biome overhaul 0.39.8): higher ground lies in the same band or a higher
 * one, warmer climates lift the bands and colder ones sink them, the edges wander but no further than told, and each
 * band starts where {@link HeightBands#floorOf} says.
 */
class HeightBandsTest {
    private final HeightBands bands = new HeightBands(8675309L);

    @Test
    void higherGroundNeverLiesInALowerBand() {
        for (int x = -4000; x <= 4000; x += 401) {
            for (int z = -4000; z <= 4000; z += 397) {
                for (double t = -1; t <= 1; t += 0.5) {
                    int last = -1;
                    for (int h = -40; h <= 320; h++) {
                        int b = bands.band(x, z, h, t).ordinal();
                        assertTrue(b >= last, "band fell at " + h);
                        last = b;
                    }
                }
            }
        }
    }

    @Test
    void warmthLiftsTheBandsAndColdSinksThem() {
        for (int x = -4000; x <= 4000; x += 401) {
            for (int z = -4000; z <= 4000; z += 397) {
                for (int h = 0; h <= 260; h += 5) {
                    assertTrue(bands.band(x, z, h, 0.8).ordinal() <= bands.band(x, z, h, 0).ordinal());
                    assertTrue(bands.band(x, z, h, -0.8).ordinal() >= bands.band(x, z, h, 0).ordinal());
                }
            }
        }
    }

    @Test
    void edgesWanderNoFurtherThanTold() {
        double lo = 0, hi = 0;
        for (int x = -6000; x <= 6000; x += 37) {
            for (int z = -6000; z <= 6000; z += 41) {
                double j = bands.jitter(x, z);
                assertTrue(Math.abs(j) <= HeightBands.JITTER + 1e-9);
                lo = Math.min(lo, j);
                hi = Math.max(hi, j);
            }
        }
        assertTrue(hi - lo > HeightBands.JITTER, "the edges hardly wander: " + lo + " to " + hi);
    }

    @Test
    void eachBandStartsAtItsFloor() {
        for (int x = -2000; x <= 2000; x += 211) {
            for (int z = -2000; z <= 2000; z += 223) {
                for (double t : new double[]{-0.7, 0, 0.6}) {
                    for (HeightBands.Band b : HeightBands.Band.values()) {
                        if (b == HeightBands.Band.LOWLAND) continue;
                        double f = bands.floorOf(b, x, z, t);
                        assertEquals(b, bands.band(x, z, (int) Math.ceil(f), t), b + " at its floor " + f);
                        assertEquals(b.ordinal() - 1, bands.band(x, z, (int) Math.ceil(f) - 1, t).ordinal(), "just under " + b);
                    }
                }
            }
        }
    }
}
