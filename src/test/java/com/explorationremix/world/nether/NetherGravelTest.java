package com.explorationremix.world.nether;

import com.electronwill.nightconfig.core.UnmodifiableConfig;
import com.explorationremix.block.NetherGravelBlock;
import com.explorationremix.config.ERConfig;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraftforge.common.ForgeConfigSpec;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Nether gravel (0.34.3; Taran, 2026-12-02: "Replace gravel in the nether with a new nether gravel. It should have a
 * similar texture to gravel, be the same red as netherack, fall like gravel, and burn forever like netherack."): its
 * look, drops, tags and where it goes, as tools/gen_data.py writes them.
 */
class NetherGravelTest {
    private static final Path RES = Path.of("src/main/resources");
    private static final String ID = "explorationremix:nether_gravel";
    /** Vanilla 1.20.1's gravel: its eight colours, darkest first, and how many of its 256 pixels each covers. */
    private static final int[] GRAVEL = {0x645B5B, 0x726B69, 0x817F7F, 0x89817E, 0x968E8E, 0x979797, 0xB1A2A2, 0xB0AEAE};
    private static final int[] PIXELS = {13, 49, 87, 49, 8, 42, 3, 5};
    /** Vanilla's netherrack's average colour. */
    private static final int NETHERRACK = 0x622626;

    private static JsonObject json(String path) throws IOException {
        return JsonParser.parseString(Files.readString(RES.resolve(path))).getAsJsonObject();
    }

    private static List<String> values(String tag) throws IOException {
        List<String> out = new ArrayList<>();
        // an entry is an id, or an optional one ({"id": ..., "required": false})
        for (JsonElement e : json(tag).getAsJsonArray("values"))
            out.add(e.isJsonObject() ? e.getAsJsonObject().get("id").getAsString() : e.getAsString());
        return out;
    }

    private static int[] row(String palette) throws IOException {
        BufferedImage img = ImageIO.read(RES.resolve("assets/explorationremix/textures/palette/" + palette + ".png").toFile());
        assertEquals(GRAVEL.length, img.getWidth());
        assertEquals(1, img.getHeight());
        int[] out = new int[img.getWidth()];
        for (int i = 0; i < out.length; i++) {
            assertEquals(0xFF, img.getRGB(i, 0) >>> 24, palette + " colour " + i + " is not solid");
            out[i] = img.getRGB(i, 0) & 0xFFFFFF;
        }
        return out;
    }

    private static int channel(int rgb, int shift) { return (rgb >> shift) & 0xFF; }

    @Test
    void itIsVanillasGravelRecolouredToNetherracksReds() throws IOException {
        // the game recolours vanilla's gravel as it loads (the atlas source), so the jar holds no Mojang pixels
        JsonObject source = null;
        for (JsonElement s : json("assets/minecraft/atlases/blocks.json").getAsJsonArray("sources")) {
            JsonArray textures = s.getAsJsonObject().getAsJsonArray("textures");
            if (textures.size() == 1 && textures.get(0).getAsString().equals("minecraft:block/gravel")) source = s.getAsJsonObject();
        }
        assertTrue(source != null, "no atlas source recolours vanilla's gravel");
        assertEquals("paletted_permutations", source.get("type").getAsString());
        assertEquals("explorationremix:palette/gravel", source.get("palette_key").getAsString());
        assertEquals("explorationremix:palette/nether_gravel", source.getAsJsonObject("permutations").get("explorationremix_nether").getAsString());
        assertEquals("minecraft:block/gravel_explorationremix_nether",
                json("assets/explorationremix/models/block/nether_gravel.json").getAsJsonObject("textures").get("all").getAsString());
        assertEquals("minecraft:block/cube_all", json("assets/explorationremix/models/block/nether_gravel.json").get("parent").getAsString());
        // the key is gravel's own colours, so every pixel of it is recoloured
        int[] key = row("gravel"), reds = row("nether_gravel");
        for (int i = 0; i < GRAVEL.length; i++) assertEquals(GRAVEL[i], key[i], "key colour " + i);
        // red: each colour's red well over its green and blue, and darker to lighter as gravel's are
        for (int i = 0; i < reds.length; i++) {
            assertTrue(channel(reds[i], 16) > 1.5 * channel(reds[i], 8) && channel(reds[i], 16) > 1.5 * channel(reds[i], 0), "not red: " + Integer.toHexString(reds[i]));
            if (i > 0) assertTrue(channel(reds[i], 16) >= channel(reds[i - 1], 16), "lighter gravel drawn darker at " + i);
        }
        // its average over the block (gravel's pixels) is netherrack's red, within a few steps, and its falling dust is it
        int avg = 0;
        for (int shift : new int[]{16, 8, 0}) {
            double sum = 0;
            for (int i = 0; i < reds.length; i++) sum += channel(reds[i], shift) * PIXELS[i];
            int c = (int) Math.round(sum / 256.0);
            assertTrue(Math.abs(c - channel(NETHERRACK, shift)) <= 6, "average channel " + shift + ": " + c);
            avg |= c << shift;
        }
        assertEquals(avg, NetherGravelBlock.DUST & 0xFFFFFF, "dust " + Integer.toHexString(NetherGravelBlock.DUST) + " is not the texture's average");
    }

    @Test
    void itDropsAsGravelDoes() throws IOException {
        // itself to Silk Touch; else flint one time in ten (Fortune: one in seven, one in four, always) or itself
        JsonObject pool = json("data/explorationremix/loot_tables/blocks/nether_gravel.json").getAsJsonArray("pools").get(0).getAsJsonObject();
        JsonArray children = pool.getAsJsonArray("entries").get(0).getAsJsonObject().getAsJsonArray("children");
        JsonObject silk = children.get(0).getAsJsonObject();
        assertEquals(ID, silk.get("name").getAsString());
        assertTrue(silk.toString().contains("minecraft:silk_touch"));
        JsonArray rest = children.get(1).getAsJsonObject().getAsJsonArray("children");
        JsonObject flint = rest.get(0).getAsJsonObject();
        assertEquals("minecraft:flint", flint.get("name").getAsString());
        JsonObject bonus = flint.getAsJsonArray("conditions").get(0).getAsJsonObject();
        assertEquals("minecraft:table_bonus", bonus.get("condition").getAsString());
        assertEquals(0.1, bonus.getAsJsonArray("chances").get(0).getAsDouble(), 1e-9);
        assertEquals(ID, rest.get(1).getAsJsonObject().get("name").getAsString());
        assertTrue(children.get(1).toString().contains("minecraft:survives_explosion"));
    }

    @Test
    void itBurnsForeverAndIsDugAsGravel() throws IOException {
        // a fire on it never goes out, in every dimension (the Nether's and the End's tags take in the overworld's)
        assertTrue(values("data/minecraft/tags/blocks/infiniburn_overworld.json").contains(ID));
        assertTrue(values("data/minecraft/tags/blocks/mineable/shovel.json").contains(ID));
        assertFalse(json("data/minecraft/tags/blocks/infiniburn_overworld.json").get("replace").getAsBoolean());
        // gravel's other tags, and the gravel tag of recipes
        for (String t : new String[]{"enderman_holdable", "bamboo_plantable_on", "sculk_replaceable"})
            assertTrue(values("data/minecraft/tags/blocks/" + t + ".json").contains(ID), t);
        assertTrue(values("data/forge/tags/blocks/gravel.json").contains(ID));
        assertTrue(values("data/forge/tags/items/gravel.json").contains(ID));
        // rock to /remix census, never growth
        assertFalse(values("data/explorationremix/tags/blocks/plants.json").contains(ID));
        // it has its name
        assertEquals("Nether Gravel", json("assets/explorationremix/lang/en_us.json").get("block.explorationremix.nether_gravel").getAsString());
    }

    @Test
    void itGoesWhereverTheNetherMadeGravel() throws IOException {
        // every Nether biome (the where card's recommended pick), on unless the config turns it off
        assertEquals(List.of("#minecraft:is_nether"), values("data/explorationremix/tags/worldgen/biome/nether_gravel.json"));
        UnmodifiableConfig spec = ERConfig.SPEC.getSpec();
        assertEquals(true, ((ForgeConfigSpec.ValueSpec) spec.get("nether.gravel")).getDefault());
        // the vein pass still cuts netherrack alone, never the gravel
        assertEquals(List.of("minecraft:netherrack"), values("data/explorationremix/tags/blocks/nether_vein_host.json"));
    }
}
