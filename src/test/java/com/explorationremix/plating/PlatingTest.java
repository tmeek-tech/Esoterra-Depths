package com.explorationremix.plating;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Set;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Plated armor (0.29.0): a creature holds a blow against its striker while it sees them, forgets them out of sight
 * after {@link Grudge#LOSE} ticks or at once when they are gone; and the shipped files (tools/plating.py): the smithing
 * recipe, each look's textures in vanilla's armor layout, the Mossback Hide's glow, and the words.
 */
class PlatingTest {
    static final Path ASSETS = Path.of("src/main/resources/assets/explorationremix");

    @Test
    void aGrudgeLastsWhileTheStrikerIsSeen() {
        Grudge g = new Grudge();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        assertFalse(g.holds(a));
        g.struck(a, 100);
        assertTrue(g.holds(a));
        assertFalse(g.holds(b));
        // seen all along: kept however long
        for (long t = 101; t < 1000; t++) g.update(t, id -> true, id -> true);
        assertTrue(g.holds(a));
        // out of sight: kept until LOSE ticks after last seen (tick 999), then forgotten
        g.update(999 + Grudge.LOSE, id -> true, id -> false);
        assertTrue(g.holds(a));
        g.update(999 + Grudge.LOSE + 1, id -> true, id -> false);
        assertFalse(g.holds(a));
    }

    @Test
    void aGrudgeEndsWhenTheStrikerIsGone() {
        Grudge g = new Grudge();
        UUID a = UUID.randomUUID(), b = UUID.randomUUID();
        g.struck(a, 0);
        g.struck(b, 0);
        g.update(1, id -> !id.equals(a), id -> true);
        assertFalse(g.holds(a), "gone, dead or far off");
        assertTrue(g.holds(b));
        g.struck(b, 5);
        g.update(5 + Grudge.LOSE, id -> true, id -> false);
        assertTrue(g.holds(b), "a fresh blow starts the count again");
    }

    @Test
    void recipeAndWords() throws IOException {
        try (Reader r = Files.newBufferedReader(Path.of("src/main/resources/data/explorationremix/recipes/plating.json"))) {
            assertEquals("explorationremix:plating", JsonParser.parseReader(r).getAsJsonObject().get("type").getAsString());
        }
        JsonObject lang;
        try (Reader r = Files.newBufferedReader(ASSETS.resolve("lang/en_us.json"))) {
            lang = JsonParser.parseReader(r).getAsJsonObject();
        }
        for (Plating.Kind k : Plating.Kind.values()) {
            assertEquals(k, Plating.Kind.byId(k.id));
            assertTrue(lang.has("plating.explorationremix." + k.id), k.id);
            assertTrue(lang.has("plating.explorationremix." + k.id + ".set"), k.id);
        }
        assertTrue(lang.has("plating.explorationremix.material"));
    }

    @Test
    void looksAreArmorTextures() throws IOException {
        Path dir = ASSETS.resolve("textures/models/plating");
        for (Plating.Kind k : Plating.Kind.values()) {
            for (String layer : new String[] {"outer", "inner"}) {
                BufferedImage img = ImageIO.read(dir.resolve(k.id + "_" + layer + ".png").toFile());
                assertEquals(64, img.getWidth());
                assertEquals(32, img.getHeight());
                // clear in the hat's place (the helmet's second layer is not drawn), painted somewhere else
                int painted = 0;
                for (int y = 0; y < 32; y++) {
                    for (int x = 0; x < 64; x++) {
                        int alpha = img.getRGB(x, y) >>> 24;
                        if (x >= 32 && y < 16) assertEquals(0, alpha, k.id + "_" + layer + " hat " + x + "," + y);
                        if (alpha != 0) painted++;
                    }
                }
                assertTrue(painted > 40, k.id + "_" + layer);
            }
        }
        // the Mossback Hide's markings glow (PlatingLook draws <kind>_<layer>_glow lit), on painted hide only
        for (String layer : new String[] {"outer", "inner"}) {
            BufferedImage img = ImageIO.read(dir.resolve("mossback_" + layer + ".png").toFile());
            BufferedImage glow = ImageIO.read(dir.resolve("mossback_" + layer + "_glow.png").toFile());
            int lit = 0;
            for (int y = 0; y < 32; y++) {
                for (int x = 0; x < 64; x++) {
                    if (glow.getRGB(x, y) >>> 24 == 0) continue;
                    lit++;
                    assertTrue(img.getRGB(x, y) >>> 24 != 0, "glow on bare armor at " + x + "," + y);
                }
            }
            assertTrue(lit > 0, layer);
        }
        assertFalse(Files.exists(dir.resolve("skein_outer_glow.png")));
        assertEquals(Set.of("mossback_outer.png", "mossback_inner.png", "mossback_outer_glow.png", "mossback_inner_glow.png",
                        "skein_outer.png", "skein_inner.png"),
                Set.copyOf(Files.list(dir).map(p -> p.getFileName().toString()).toList()));
    }
}
