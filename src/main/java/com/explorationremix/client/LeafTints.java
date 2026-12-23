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
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Birch and spruce leaves coloured by place. Vanilla draws birch leaves one fixed colour everywhere
 * (FoliageColor.getBirchColor), whatever the biome; the doc colours them by land instead: pale silver in the Silverwood,
 * silver-green on the Pale Heath, and gold in one stand in five of the Birch Glades (Taran's card), where the rest keep
 * vanilla's colour. The colours come from {@code assets/esoterra_depths/leaf_tints.json} (tools/surface.py), read with
 * the other resources:
 * <pre>
 * {"birch": {"default": 8431445, "biomes": {"esoterra_depths:silverwood": 12247712},
 *            "stands": {"esoterra_depths:birch_glades": {"color": 16042050, "share": 0.2, "size": 40}}}}
 * </pre>
 * A stand is a ragged patch {@code size} blocks across in a grid of that size; {@code share} of the grid's cells hold
 * one. Drawn through a colour resolver of its own ({@link #BIRCH}), which the game blends across the biomes round a
 * block as it blends grass, so a stand's edge and a land's border fade over a few blocks. Immersive Weathering's birch
 * leaf piles take the leaves' colour where they lie, so the litter under a gold stand is gold too.
 * <p>
 * 0.40.0: in the lands listed under {@code shades} the oak, dark oak and birch leaves are drawn in a mix of greens,
 * crown by crown (Taran, 18 Dec 2026: "It doesn't look as good as WWOO", whose woods mix trees of several colours):
 * the ground is cut into cells about {@code size} blocks across round jittered middles, each lighter and yellower or
 * deeper and cooler than the land's green, fading into its neighbours over a few blocks, and whole stands lean one way
 * or the other ({@code stand}). The client setting
 * {@code lands.leafShades} turns it off.
 * <pre>
 * "shades": {"biomes": ["minecraft:forest", ...], "size": 8, "strength": 1.0, "stand": 0.7}
 * </pre>
 * The optional {@code dry} section uses the same format. Acacia and jungle leaves use it for broader,
 * softer patches in the dry lands. Outside those biomes they keep the ordinary foliage colour. The {@code wet} section
 * (0.44.0) gives the jungles' canopy shades of its own.
 */
public final class LeafTints implements ResourceManagerReloadListener {
    public static final LeafTints INSTANCE = new LeafTints();
    private static final ResourceLocation FILE = new ResourceLocation(ExplorationRemix.MOD_ID, "leaf_tints.json");

    /** One kind of leaves' colours. */
    record Tints(int fallback, Map<ResourceLocation, Integer> biomes, Map<ResourceLocation, Stands> stands) {
        static final Tints BIRCH = new Tints(FoliageColor.getBirchColor(), Map.of(), Map.of());
        static final Tints SPRUCE = new Tints(FoliageColor.getEvergreenColor(), Map.of(), Map.of());

        int at(@Nullable ResourceLocation id, int x, int z) {
            if (id == null) return fallback;
            Integer color = biomes.get(id);
            if (color != null) return color;
            Stands s = stands.get(id);
            return s == null ? fallback : stand(s, fallback, x, z);
        }
    }

    /** Stands of another colour in a land: {@code share} of the cells of a {@code size}-block grid hold one. */
    record Stands(int color, double share, int size) {}

    /**
     * The lands whose leaves are drawn in a mix of shades, the crowns' cells' size, how far a shade strays (1: the full
     * range) and how much whole stands lean together.
     */
    record Shades(Set<ResourceLocation> biomes, int size, double strength, double stand) {
        static final Shades NONE = new Shades(Set.of(), 8, 0, 0);
    }

    private volatile Tints birch = Tints.BIRCH;
    private volatile Tints spruce = Tints.SPRUCE;
    private volatile Shades shades = Shades.NONE;
    private volatile Shades needleShades = Shades.NONE;
    private volatile Shades dryShades = Shades.NONE;
    private volatile Shades wetShades = Shades.NONE;
    // Cache only the registry key. A colour cached by biome alone would leak between birch and spruce.
    private volatile Map<Biome, ResourceLocation> ids = new IdentityHashMap<>();
    private volatile Object level;

    public static final ColorResolver BIRCH = (biome, x, z) -> INSTANCE.leaves(INSTANCE.birch, INSTANCE.shades, biome, x, z);
    public static final ColorResolver SPRUCE = (biome, x, z) -> INSTANCE.leaves(INSTANCE.spruce, INSTANCE.needleShades, biome, x, z);
    public static final ColorResolver FOLIAGE = (biome, x, z) -> INSTANCE.foliage(INSTANCE.shades, biome, x, z);
    /** Acacia and jungle leaves: the dry lands' shades, or the jungles'. */
    public static final ColorResolver HOT = (biome, x, z) -> INSTANCE.foliage(
            INSTANCE.wetShades.biomes().contains(INSTANCE.lookup(biome)) ? INSTANCE.wetShades : INSTANCE.dryShades, biome, x, z);

    private LeafTints() {}

    private int leaves(Tints tints, Shades sh, Biome biome, double x, double z) {
        ResourceLocation id = lookup(biome);
        int bx = (int) Math.floor(x), bz = (int) Math.floor(z);
        int c = tints.at(id, bx, bz);
        return shaded(id, sh) ? shade(c, bx, bz, sh) : c;
    }

    private int foliage(Shades sh, Biome biome, double x, double z) {
        int c = biome.getFoliageColor();
        return shaded(lookup(biome), sh) ? shade(c, (int) Math.floor(x), (int) Math.floor(z), sh) : c;
    }

    private static boolean shaded(@Nullable ResourceLocation id, Shades sh) {
        return id != null && sh.strength() > 0 && sh.biomes().contains(id)
                && com.explorationremix.config.ERClientConfig.INSTANCE.leafShades.get();
    }

    /**
     * A leaf colour shaded by its crown's cell and its stand: the nearest of the jittered middles round the column picks
     * the crown's shade, and near the line between two cells the two meet over about three blocks; a smooth field six
     * cells across leans whole stands lighter or deeper on top (the game's own biome blending softens it all further).
     * Lighter shades lean a touch yellow and deeper ones a touch blue-green, never as far as cyan or brown.
     */
    static int shade(int color, int x, int z, Shades sh) {
        int size = Math.max(4, sh.size());
        int cx = Math.floorDiv(x, size), cz = Math.floorDiv(z, size);
        double d1 = Double.MAX_VALUE, d2 = Double.MAX_VALUE;
        long h1 = 0, h2 = 0;
        for (int i = cx - 1; i <= cx + 1; i++) {
            for (int j = cz - 1; j <= cz + 1; j++) {
                long h = mix(i * 7 + 3, j * 13 + 5);
                double mx = (i + 0.15 + 0.7 * unit(h * 3 + 1)) * size, mz = (j + 0.15 + 0.7 * unit(h * 5 + 2)) * size;
                double d = Math.hypot(x + 0.5 - mx, z + 0.5 - mz);
                if (d < d1) {
                    d2 = d1;
                    h2 = h1;
                    d1 = d;
                    h1 = h;
                } else if (d < d2) {
                    d2 = d;
                    h2 = h;
                }
            }
        }
        double k = 0.5 + 0.5 * Math.min(1.0, (d2 - d1) / 3.0);
        double u = lean(h1) * k + lean(h2) * (1 - k), w = pale(h1) * k + pale(h2) * (1 - k);
        u = Math.max(-1, Math.min(1, 0.7 * u + sh.stand() * smooth(x, z, size * 6)));
        // Leans pushed out toward their ends, so that most crowns read clearly lighter or deeper and few sit in between:
        // the even spread was too faint to see in the game once the biome blending had taken its share.
        u = Math.copySign(Math.pow(Math.abs(u), 0.6), u);
        return tone(color, u, w, sh.strength());
    }

    /** A crown's lean, -1 (deeper) to 1 (lighter), and its saturation's own lean. */
    private static double lean(long h) { return unit(h * 0x5851F42D4C957F2DL + 11) * 2 - 1; }

    private static double pale(long h) { return unit(h * 0x2545F4914F6CDD1DL + 17) * 2 - 1; }

    /** Smooth value noise, -1 to 1, in cells {@code size} blocks across: whole stands leaning one way. */
    static double smooth(int x, int z, int size) {
        double fx = (double) x / size, fz = (double) z / size;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = corner(ix, iz), b = corner(ix + 1, iz), c = corner(ix, iz + 1), d = corner(ix + 1, iz + 1);
        double top = a + (b - a) * tx, bottom = c + (d - c) * tx;
        return top + (bottom - top) * tz;
    }

    private static double corner(int i, int j) { return unit(mix(i * 31 + 77, j * 17 + 231)) * 2 - 1; }

    /**
     * A colour leaned {@code u} (-1 deeper, 1 lighter): brightness up to 28% either way (the game's biome blending, 5 by
     * 5 columns by default, takes some of that off between crowns); the lighter fresher (more saturated, a touch
     * yellower), the deeper bluer, up to about a fourteenth of the colour wheel, which still reads green: brightness
     * alone read as light and shadow in the game, unseen at 16% and faint at 22% (the first pictures of 0.40.0).
     * Saturation leans with {@code w}.
     */
    static int tone(int color, double u, double w, double strength) {
        float[] hsb = java.awt.Color.RGBtoHSB((color >> 16) & 255, (color >> 8) & 255, color & 255, null);
        double hue = hsb[0] - (u > 0 ? 0.02 : 0.07) * u * strength;
        double sat = hsb[1] * (1 + (0.08 * w + 0.12 * u) * strength);
        double val = hsb[2] * (1 + 0.28 * u * strength);
        return java.awt.Color.HSBtoRGB((float) hue, (float) Math.max(0, Math.min(1, sat)), (float) Math.max(0, Math.min(1, val))) & 0xFFFFFF;
    }

    @Nullable
    private ResourceLocation lookup(Biome biome) {
        var current = Minecraft.getInstance().level;
        if (current == null) return null;
        Map<Biome, ResourceLocation> known = ids;
        if (level == current && known.containsKey(biome)) return known.get(biome);
        ResourceLocation id = current.registryAccess().registryOrThrow(Registries.BIOME).getKey(biome);
        synchronized (this) {
            Map<Biome, ResourceLocation> copy = level == current ? new IdentityHashMap<>(ids) : new IdentityHashMap<>();
            copy.put(biome, id);
            ids = copy;
            level = current;
        }
        return id;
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
        Tints t = Tints.BIRCH, needles = Tints.SPRUCE;
        Shades sh = Shades.NONE, dry = Shades.NONE, wet = Shades.NONE;
        Optional<Resource> r = manager.getResource(FILE);
        if (r.isPresent()) {
            try (Reader in = r.get().openAsReader()) {
                JsonObject root = JsonParser.parseReader(in).getAsJsonObject();
                if (root.has("birch")) t = read(root.getAsJsonObject("birch"), FoliageColor.getBirchColor());
                if (root.has("spruce")) needles = read(root.getAsJsonObject("spruce"), FoliageColor.getEvergreenColor());
                if (root.has("shades")) sh = readShades(root.getAsJsonObject("shades"));
                if (root.has("dry")) dry = readShades(root.getAsJsonObject("dry"));
                if (root.has("wet")) wet = readShades(root.getAsJsonObject("wet"));
            } catch (Exception e) {
                ExplorationRemix.LOGGER.warn("Esoterra: Depths' leaf tints ({}) could not be read: {}", FILE, e.toString());
            }
        }
        birch = t;
        spruce = needles;
        shades = sh;
        needleShades = forNeedles(sh, needles);
        dryShades = dry;
        wetShades = wet;
        ExplorationRemix.LOGGER.info("Esoterra: Depths' leaf shades: {} lands, cells of {} blocks, strength {}. Dry palette in {} lands, the jungles' in {}",
                sh.biomes().size(), sh.size(), sh.strength(), dry.biomes().size(), wet.biomes().size());
        ids = new IdentityHashMap<>();
    }

    /** Keep vanilla spruce outside these woods. Restrict the hue shift of cool greens to avoid cyan. */
    static Shades forNeedles(Shades sh, Tints needles) {
        Set<ResourceLocation> lands = new HashSet<>(needles.biomes.keySet());
        lands.addAll(needles.stands.keySet());
        lands.retainAll(sh.biomes);
        return new Shades(Set.copyOf(lands), sh.size, sh.strength * 0.5, sh.stand);
    }

    static Shades readShades(JsonObject o) {
        Set<ResourceLocation> biomes = new HashSet<>();
        if (o.has("biomes")) for (JsonElement e : o.getAsJsonArray("biomes")) biomes.add(new ResourceLocation(e.getAsString()));
        int size = o.has("size") ? o.get("size").getAsInt() : 8;
        double strength = o.has("strength") ? o.get("strength").getAsDouble() : 1.0;
        double stand = o.has("stand") ? o.get("stand").getAsDouble() : 0.7;
        return new Shades(Set.copyOf(biomes), size, Math.max(0, Math.min(2, strength)), Math.max(0, Math.min(1, stand)));
    }

    static Tints read(JsonObject o, int fallback) {
        if (o.has("default")) fallback = o.get("default").getAsInt();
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
