package com.explorationremix.client;

import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.FoliageColor;
import org.junit.jupiter.api.Test;

import java.awt.Color;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The temperate woods' leaf shades (0.40.0, Taran: "It doesn't look as good as WWOO", whose woods mix trees of several
 * colours): over a wood the leaves' brightness spreads well either side of the land's green, its mean stays the land's
 * green, the hue stays green (never towards cyan or brown), and the shade changes softly from column to column, as the
 * game's 5 by 5 biome blending then smooths it.
 */
class LeafShadesTest {
    private static final LeafTints.Shades SHADES = new LeafTints.Shades(Set.of(), 8, 1.0, 0.7);

    @Test
    void silverBirchesAndHighlandSpruceKeepSeparatePalettes() throws IOException {
        var root = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/esoterra_depths/leaf_tints.json"))).getAsJsonObject();
        var birch = LeafTints.read(root.getAsJsonObject("birch"), FoliageColor.getBirchColor());
        var spruce = LeafTints.read(root.getAsJsonObject("spruce"), FoliageColor.getEvergreenColor());
        var sh = LeafTints.forNeedles(LeafTints.readShades(root.getAsJsonObject("shades")), spruce);
        ResourceLocation silver = new ResourceLocation("esoterra_depths:silverwood");
        ResourceLocation fir = new ResourceLocation("esoterra_depths:fir_highlands");
        assertEquals(0xBAE2A0, birch.at(silver, 0, 0));
        assertEquals(FoliageColor.getEvergreenColor(), spruce.at(silver, 0, 0));
        assertEquals(FoliageColor.getBirchColor(), birch.at(fir, 0, 0));
        assertFalse(sh.biomes().contains(silver));
        assertTrue(sh.biomes().contains(fir));
        for (int i = -256; i <= 256; i++) {
            int c = LeafTints.shade(spruce.at(fir, i, 0), i, 0, sh);
            int r = c >> 16, g = c >> 8 & 255, b = c & 255;
            assertTrue(g > b && b > r, "lost blue-green at " + i);
        }
    }

    @Test
    void palmAndAcaciaShadingStaysInTheDryLands() throws IOException {
        var root = JsonParser.parseString(Files.readString(Path.of("src/main/resources/assets/esoterra_depths/leaf_tints.json"))).getAsJsonObject();
        var dry = LeafTints.readShades(root.getAsJsonObject("dry"));
        var woods = LeafTints.readShades(root.getAsJsonObject("shades"));
        for (String biome : new String[]{"esoterra_depths:oasis", "esoterra_depths:baobab_woodland",
                "esoterra_depths:high_steppe", "minecraft:savanna"}) {
            assertTrue(dry.biomes().contains(new ResourceLocation(biome)));
        }
        assertFalse(dry.biomes().contains(new ResourceLocation("minecraft:jungle")));
        assertFalse(dry.biomes().contains(new ResourceLocation("minecraft:forest")));
        assertTrue(dry.size() > woods.size());
        assertTrue(dry.strength() > 0 && dry.strength() < woods.strength());
    }

    private static float[] hsb(int c) {
        return Color.RGBtoHSB((c >> 16) & 255, (c >> 8) & 255, c & 255, null);
    }

    /** The 5 by 5 average round a column, as the game blends a colour resolver's colours. */
    private static int blended(int color, int x, int z) {
        int r = 0, g = 0, b = 0;
        for (int dx = -2; dx <= 2; dx++) {
            for (int dz = -2; dz <= 2; dz++) {
                int c = LeafTints.shade(color, x + dx, z + dz, SHADES);
                r += (c >> 16) & 255;
                g += (c >> 8) & 255;
                b += c & 255;
            }
        }
        return ((r / 25) << 16) | ((g / 25) << 8) | (b / 25);
    }

    @Test
    void woodsSpreadWellEitherSideOfTheirGreenAndStayGreen() {
        for (int green : new int[]{0x4E9E3A, 0x3D8233, 0x5FA845, 0x80A755}) {
            float base = hsb(green)[2];
            double sum = 0, lo = 1, hi = 0;
            int n = 0, light = 0, deep = 0;
            for (int x = 0; x < 256; x += 2) {
                for (int z = 0; z < 256; z += 2) {
                    float[] c = hsb(blended(green, x, z));
                    assertTrue(c[0] > 0.17 && c[0] < 0.42, "hue " + c[0] + " left the greens for " + Integer.toHexString(green));
                    sum += c[2];
                    lo = Math.min(lo, c[2]);
                    hi = Math.max(hi, c[2]);
                    if (c[2] > base * 1.08) light++;
                    if (c[2] < base * 0.92) deep++;
                    n++;
                }
            }
            double mean = sum / n;
            assertTrue(Math.abs(mean / base - 1) < 0.05, "mean brightness " + mean + " against " + base);
            assertTrue(hi / base > 1.15 && lo / base < 0.85, "brightness only " + lo + " to " + hi + " round " + base);
            // a good share of the wood visibly lighter and of it visibly deeper, not a few specks
            assertTrue(light > n / 8 && deep > n / 8, "lighter " + light + ", deeper " + deep + " of " + n);
        }
    }

    @Test
    void shadesChangeSoftlyBetweenNeighbours() {
        int green = 0x4E9E3A;
        int worst = 0;
        long sum = 0;
        int n = 0;
        for (int x = 0; x < 200; x++) {
            for (int z = 0; z < 200; z += 3) {
                int a = blended(green, x, z), b = blended(green, x + 1, z);
                int step = Math.abs(((a >> 8) & 255) - ((b >> 8) & 255));
                worst = Math.max(worst, step);
                sum += step;
                n++;
            }
        }
        // where two crowns meet the shade ramps over several columns (no hard line), and most neighbours share a
        // crown's shade: shades drawn column by column would step about 10 on average
        assertTrue(worst <= 16, "a step of " + worst + " in green between neighbouring columns");
        assertTrue((double) sum / n < 4, "steps of " + ((double) sum / n) + " on average between neighbouring columns");
    }
}
