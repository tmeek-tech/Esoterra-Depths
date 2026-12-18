package com.explorationremix.client;

import com.explorationremix.ExplorationRemix;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.io.Reader;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Birch leaves coloured by place (biome overhaul, Phase 2, 0.39.9). Vanilla draws them one fixed colour everywhere
 * (FoliageColor.getBirchColor), whatever the biome; the doc colours them by land instead: pale silver in the Silverwood,
 * silver-green on the Pale Heath, and gold in one stand in five of the Birch Glades (Taran's card), where the rest keep
 * vanilla's colour. The colours come from {@code assets/esoterra_depths/leaf_tints.json} (tools/surface.py), read with
 * the other resources:
 * <pre>
 * {"birch": {"default": 8431445, "biomes": {"esoterra_depths:silverwood": 12900271},
 *            "stands": {"esoterra_depths:birch_glades": {"color": 14856764, "share": 0.2, "size": 40}}}}
 * </pre>
 * A stand is a ragged patch {@code size} blocks across in a grid of that size; {@code share} of the grid's cells hold
 * one. Drawn through a colour resolver of its own ({@link #BIRCH}), which the game blends across the biomes round a
 * block as it blends grass, so a stand's edge and a land's border fade over a few blocks. Immersive Weathering's birch
 * leaf piles take the leaves' colour where they lie, so the litter under a gold stand is gold too.
 */
public final class LeafTints implements ResourceManagerReloadListener {
    public static final LeafTints INSTANCE = new LeafTints();
    private static final ResourceLocation FILE = new ResourceLocation(ExplorationRemix.MOD_ID, "leaf_tints.json");

    /** One kind of leaves' colours. */
    record Tints(int fallback, Map<ResourceLocation, Integer> biomes, Map<ResourceLocation, Stands> stands) {
        static final Tints NONE = new Tints(FoliageColor.getBirchColor(), Map.of(), Map.of());
    }

    /** Stands of another colour in a land: {@code share} of the cells of a {@code size}-block grid hold one. */
    record Stands(int color, double share, int size) {}

    private volatile Tints birch = Tints.NONE;
    /** Each biome's own colour (or its stands) by the Biome object the game passes, found once per world. */
    private volatile Map<Biome, Object> byBiome = new IdentityHashMap<>();
    private volatile Object level;

    public static final ColorResolver BIRCH = INSTANCE::birch;

    private LeafTints() {}

    int birch(Biome biome, double x, double z) {
        Tints t = birch;
        Object found = lookup(biome, t);
        if (found instanceof Integer c) return c;
        if (found instanceof Stands s) return stand(s, t.fallback, (int) Math.floor(x), (int) Math.floor(z));
        return t.fallback;
    }

    /** The biome's own colour, its stands, or null for the leaves' usual colour. */
    @Nullable
    private Object lookup(Biome biome, Tints t) {
        Minecraft mc = Minecraft.getInstance();
        Object lvl = mc.level;
        Map<Biome, Object> m = byBiome;
        if (lvl != level) {
            m = new IdentityHashMap<>();
            byBiome = m;
            level = lvl;
        }
        Object hit = m.get(biome);
        if (hit != null) return hit == Boolean.FALSE ? null : hit;
        Object v = Boolean.FALSE;
        if (mc.level != null) {
            Optional<ResourceLocation> id = mc.level.registryAccess().registryOrThrow(Registries.BIOME).getResourceKey(biome).map(k -> k.location());
            if (id.isPresent()) {
                if (t.biomes.containsKey(id.get())) v = t.biomes.get(id.get());
                else if (t.stands.containsKey(id.get())) v = t.stands.get(id.get());
            }
        }
        synchronized (this) {
            if (byBiome == m) {
                Map<Biome, Object> copy = new IdentityHashMap<>(m);
                copy.put(biome, v);
                byBiome = copy;
            }
        }
        return v == Boolean.FALSE ? null : v;
    }

    /** The colour at a column of a land with stands: the stand's where one covers it, fading out over its rim. */
    static int stand(Stands s, int fallback, int x, int z) {
        int size = Math.max(8, s.size());
        int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size);
        double best = 0;
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                long h = mix(i, j);
                if (unit(h) >= s.share()) continue;
                double r = size * (0.32 + 0.12 * unit(h * 31 + 7));
                double mx = (i + 0.5 + 0.3 * (unit(h * 17 + 3) - 0.5)) * size, mz = (j + 0.5 + 0.3 * (unit(h * 13 + 5) - 0.5)) * size;
                // a ragged rim: the radius wobbles round the stand
                double a = Math.atan2(z - mz, x - mx);
                double rr = r * (1 + 0.18 * Math.sin(3 * a + unit(h * 7 + 1) * 6.28) + 0.1 * Math.sin(5 * a + unit(h * 11 + 2) * 6.28));
                double d = Math.hypot(x - mx, z - mz);
                double k = d >= rr ? 0 : d <= rr - 5 ? 1 : (rr - d) / 5.0;
                best = Math.max(best, k);
            }
        }
        return best <= 0 ? fallback : best >= 1 ? s.color() : blend(fallback, s.color(), best);
    }

    static int blend(int a, int b, double t) {
        int r = (int) Math.round(((a >> 16) & 255) * (1 - t) + ((b >> 16) & 255) * t);
        int g = (int) Math.round(((a >> 8) & 255) * (1 - t) + ((b >> 8) & 255) * t);
        int bl = (int) Math.round((a & 255) * (1 - t) + (b & 255) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static long mix(int i, int j) {
        long h = i * 0x9E3779B97F4A7C15L ^ j * 0xC2B2AE3D27D4EB4FL ^ 0x5DEECE66DL;
        h ^= h >>> 31;
        h *= 0xBF58476D1CE4E5B9L;
        h ^= h >>> 29;
        return h;
    }

    private static double unit(long h) {
        h ^= h >>> 33;
        h *= 0xFF51AFD7ED558CCDL;
        h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }

    @Override
    public void onResourceManagerReload(ResourceManager manager) {
        Tints t = Tints.NONE;
        Optional<Resource> r = manager.getResource(FILE);
        if (r.isPresent()) {
            try (Reader in = r.get().openAsReader()) {
                JsonObject root = JsonParser.parseReader(in).getAsJsonObject();
                if (root.has("birch")) t = read(root.getAsJsonObject("birch"));
            } catch (Exception e) {
                ExplorationRemix.LOGGER.warn("Esoterra: Depths' leaf tints ({}) could not be read: {}", FILE, e.toString());
            }
        }
        birch = t;
        byBiome = new IdentityHashMap<>();
    }

    static Tints read(JsonObject o) {
        int fallback = o.has("default") ? o.get("default").getAsInt() : FoliageColor.getBirchColor();
        Map<ResourceLocation, Integer> biomes = new HashMap<>();
        if (o.has("biomes")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("biomes").entrySet())
            biomes.put(new ResourceLocation(e.getKey()), e.getValue().getAsInt());
        Map<ResourceLocation, Stands> stands = new HashMap<>();
        if (o.has("stands")) for (Map.Entry<String, JsonElement> e : o.getAsJsonObject("stands").entrySet()) {
            JsonObject s = e.getValue().getAsJsonObject();
            stands.put(new ResourceLocation(e.getKey()), new Stands(s.get("color").getAsInt(), s.get("share").getAsDouble(), s.get("size").getAsInt()));
        }
        return new Tints(fallback, Map.copyOf(biomes), Map.copyOf(stands));
    }
}
