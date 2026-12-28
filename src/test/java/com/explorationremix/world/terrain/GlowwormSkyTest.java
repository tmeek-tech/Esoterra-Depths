package com.explorationremix.world.terrain;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** How the glowworms lie over their ceilings ({@link GlowwormSky}): lone lights nearly everywhere, a crowded band, dark lanes. */
class GlowwormSkyTest {
    @Test
    void aSkyWithABandInIt() {
        for (long seed : new long[]{8675309L, 12345L, -42L}) {
            GlowwormSky sky = new GlowwormSky(seed);
            double sum = 0, in = 0, out = 0;
            int n = 0, thin = 0, thick = 0, inN = 0, outN = 0;
            for (int x = -1500; x < 1500; x += 5) for (int z = -1500; z < 1500; z += 5) {
                int y = -44 + Math.floorMod(x + z, 9);
                double v = sky.at(x, y, z), band = sky.band(x, y, z);
                assertTrue(v >= GlowwormSky.LONE && v <= GlowwormSky.MOST, "" + v);
                assertTrue(band >= 0 && band <= 1, "" + band);
                sum += v;
                n++;
                if (v < 0.08) thin++;
                if (v > 0.3) thick++;
                if (band > 0.7) { in += v; inN++; }
                if (band == 0) { out += v; outN++; }
            }
            String who = "seed " + seed + ": mean " + sum / n + ", thin " + thin / (double) n + ", thick " + thick / (double) n + ", in the band "
                    + in / inN + " of " + inN / (double) n + ", outside " + out / outN + " of " + outN / (double) n;
            System.out.println(who);
            // most of a ceiling is dark rock, with lights all over it
            assertTrue(sum / n > 0.09 && sum / n < 0.26, who);
            assertTrue(thin / (double) n > 0.2 && thick / (double) n > 0.08 && thick / (double) n < 0.35, who);
            // the band crosses every stretch of the caverns, and stands out
            assertTrue(inN / (double) n > 0.12 && inN / (double) n < 0.5, who);
            assertTrue(in / inN > 2.2 * out / outN, who);
        }
    }
}
