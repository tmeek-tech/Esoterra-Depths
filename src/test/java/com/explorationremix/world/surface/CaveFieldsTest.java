package com.explorationremix.world.surface;

import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.*;

/**
 * The caves' fields the temperate tells read ({@link CaveFields}, 0.39.9), on both test seeds: Rootheave Wood takes the
 * forest patches whose heart's share of mouths reaches its {@code min} (tools/surface_temperate.py, 0.42), and the
 * Karst Fields the hidden sites whose sinkhole field peaks at its {@code min} (0.62) near their middle. Rootheave Wood
 * may be neither so rare that a walk never meets it nor so common that it no longer tells anything; the Karst Fields,
 * rare by their spacing, must keep most of their sites.
 */
class CaveFieldsTest {
    private static final long[] SEEDS = {8675309L, -7882295043318416185L};
    private static final double ROOTHEAVE_MIN = 0.42, KARST_MIN = 0.62;

    @Test
    void frostWoodsPreferRegionsWithFullHeightHalls() {
        for (long seed : SEEDS) {
            CaveFields f = new CaveFields(seed);
            int sites = 0;
            double selected = 0, rest = 0;
            for (int i = -10; i <= 10; i++) for (int j = -10; j <= 10; j++) {
                double share = f.share(CaveFields.Field.HALLS, i * 520, j * 520, SubBiomes.TELL_RADIUS);
                if (share >= 0.28) {
                    sites++;
                    selected += share;
                } else rest += share;
            }
            assertTrue(sites >= 10 && sites < 220, "Frost Woods occupy " + sites + " of 441 cells");
            assertTrue(selected / sites > 2 * rest / (441 - sites));
        }
        // Surveyed grotto in the snowy seed. The surface reads the hall field without recursing into worldgen.
        assertTrue(new CaveFields(SEEDS[1]).value(CaveFields.Field.HALLS, -431, -2254) >= 0.18);
    }

    @Test
    void rootheavePatchesAreAFewOfTheForests() {
        for (long seed : SEEDS) {
            CaveFields f = new CaveFields(seed);
            double[] shares = new double[441];
            int k = 0, hit = 0;
            for (int i = -10; i <= 10; i++) {
                for (int j = -10; j <= 10; j++) {
                    double s = f.share(CaveFields.Field.MOUTHS, (i + 0.37) * SubBiomes.PART_SIZE, (j + 0.61) * SubBiomes.PART_SIZE, SubBiomes.TELL_RADIUS);
                    shares[k++] = s;
                    if (s >= ROOTHEAVE_MIN) hit++;
                }
            }
            Arrays.sort(shares);
            double part = hit / (double) shares.length;
            System.out.printf(Locale.ROOT, "seed %d: mouths' share of a patch, quartiles %.2f %.2f %.2f, 90th %.2f; %.0f%% of patches reach %.2f%n",
                    seed, shares[110], shares[220], shares[330], shares[396], 100 * part, ROOTHEAVE_MIN);
            assertTrue(part >= 0.1 && part <= 0.35, "Rootheave Wood would take " + part + " of the forests' patches");
        }
    }

    @Test
    void karstSitesFindASinkholeOftenEnough() {
        for (long seed : SEEDS) {
            CaveFields f = new CaveFields(seed);
            int sites = 0, hit = 0;
            double[] best = new double[400];
            for (int i = 0; i < 20; i++) {
                for (int j = 0; j < 20; j++) {
                    // a site's middle somewhere in its 2200-block cell, then the strongest point of the field near it
                    int mx = i * 2200 + 700 + (i * 37 + j * 91) % 800, mz = j * 2200 + 700 + (i * 53 + j * 17) % 800;
                    double b = -9;
                    for (int dx = -112; dx <= 112; dx += 8) for (int dz = -112; dz <= 112; dz += 8) b = Math.max(b, f.pits(mx + dx, mz + dz));
                    best[sites++] = b;
                    if (b >= KARST_MIN) hit++;
                }
            }
            Arrays.sort(best);
            double part = hit / (double) sites;
            System.out.printf(Locale.ROOT, "seed %d: the sinkholes' field near a site, quartiles %.2f %.2f %.2f; %.0f%% of sites reach %.2f%n",
                    seed, best[100], best[200], best[300], 100 * part, KARST_MIN);
            // the field peaks every hundred blocks or so: most sites find a strong peak, the spacing keeps them rare
            assertTrue(part >= 0.6, "the Karst Fields would keep only " + part + " of their sites");
        }
    }

    @Test
    void theFieldsAreTheCavesOwn() {
        // the same seed gives the same field, a different seed another
        CaveFields a = new CaveFields(1), b = new CaveFields(1), c = new CaveFields(2);
        int same = 0;
        for (int x = 0; x < 2000; x += 97) {
            assertEquals(a.mouths(x, x / 2), b.mouths(x, x / 2));
            assertEquals(a.pits(x, -x), b.pits(x, -x));
            if (a.mouths(x, x / 2) == c.mouths(x, x / 2)) same++;
        }
        assertTrue(same < 3, "two seeds share their mouths' field");
    }
}
