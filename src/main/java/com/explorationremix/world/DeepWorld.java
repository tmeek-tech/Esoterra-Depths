package com.explorationremix.world;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.HostRock;
import com.explorationremix.world.terrain.Entrances;
import com.explorationremix.world.terrain.LandCaves;
import com.explorationremix.world.terrain.PaintedRock;
import com.explorationremix.world.terrain.PlantCaves;
import com.explorationremix.world.terrain.Shape;
import com.explorationremix.world.terrain.Terrain;
import com.explorationremix.world.terrain.TerrainSettings;
import com.explorationremix.world.terrain.UpperShapes;
import com.explorationremix.world.terrain.WetCaves;
import net.minecraft.world.level.biome.BiomeSource;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * The game-side handle on the deep world: the terrain for the running server's seed, and which generator and biome
 * source were deepened. Rebuilt every time a server starts.
 */
public final class DeepWorld {
    private static volatile Terrain terrain;
    private static volatile Entrances entrances;
    private static volatile PlantCaves plants;
    private static volatile UpperShapes shapes;
    private static volatile SurfaceOracle oracle;
    /** Which ravines open to the sky (0.48.5), over the same land as the oracle; null without one. */
    private static volatile com.explorationremix.world.gen.SurfaceRavines ravines;
    /** The oracle, when the world's biome source gives sub-biomes (biome overhaul, 0.39.8); else null. */
    private static volatile SurfaceOracle subOracle;
    /** The land's height bands for this world's seed (biome overhaul, 0.39.8). */
    private static volatile com.explorationremix.world.surface.HeightBands bands;
    private static volatile HostRock host;
    private static volatile LandCaves landCaves;
    private static volatile WetCaves wetCaves;
    private static volatile boolean installed = false;
    private static final Set<BiomeSource> DEEP_SOURCES = Collections.newSetFromMap(new WeakHashMap<>());
    private static final Set<Object> DEEP_GENERATORS = Collections.newSetFromMap(new WeakHashMap<>());

    private DeepWorld() {}

    public static boolean enabled() { return ERConfig.INSTANCE.worldEnabled.get(); }
    public static boolean installed() { return installed && terrain != null; }
    public static void setInstalled(boolean v) { installed = v; }

    /** The terrain of the running world, or null before the deep world is installed. */
    @Nullable
    public static Terrain terrain() { return terrain; }
    @Nullable
    public static Shape shape() { Terrain t = terrain; return t == null ? null : t.shape; }

    /**
     * The entrances to the Upper Caves of the running world (the Root Vaults, sinkholes and oasis hollows), or null when
     * they are switched off or the deep world is not installed.
     */
    @Nullable
    public static Entrances entrances() { return installed ? entrances : null; }

    /**
     * The Upper Caves grown from noise (warrens, rifts, halls and sinkholes) of the running world, or null where the
     * planned entrances and set pieces build them instead, or before install.
     */
    @Nullable
    public static UpperShapes shapes() { return installed ? shapes : null; }

    /** Where the Upper Caves grow plants, or null when the cave biomes are left to the pack or before install. */
    @Nullable
    public static PlantCaves plants() { return installed ? plants : null; }

    /**
     * The host rock the caves near the surface are carved into, with the soil over it (see {@code DeepSurfaceRules.HostRule}),
     * or null when switched off or before install.
     */
    @Nullable
    public static HostRock host() { return installed ? host : null; }

    public static void setHost(@Nullable HostRock h) { host = h; }

    /** Which caves take the look of their land (0.46.3: painted caves, glowworm caverns), or null when switched off or before install. */
    @Nullable
    public static LandCaves landCaves() { return installed ? landCaves : null; }

    /** The dry lands' painted rock, or null when switched off or before install. */
    @Nullable
    public static PaintedRock painted() { LandCaves l = landCaves(); return l == null ? null : l.paintedRock(); }

    public static void setLandCaves(@Nullable LandCaves l) { landCaves = l; }

    /** The caves close under the swamps and along the rivers (0.49.3), or null when both are switched off or before install. */
    @Nullable
    public static WetCaves wetCaves() { return installed ? wetCaves : null; }

    public static void setWetCaves(@Nullable WetCaves w) { wetCaves = w; }

    /** What is over each column of the running world (the pack's ground and surface biome), or null before install. */
    @Nullable
    public static SurfaceOracle oracle() { return oracle; }

    @Nullable
    public static com.explorationremix.world.gen.SurfaceRavines ravines() { return ravines; }

    /**
     * The surface oracle when the overworld's biome source gives sub-biomes in place of their parents (the deep world
     * installed, sub-biomes in the datapacks and switched on), else null: the biome source's mixin asks it, so it must be
     * cheap.
     */
    public static SurfaceOracle subBiomeOracle() { return subOracle; }

    public static void setSubBiomeOracle(@Nullable SurfaceOracle o) { subOracle = o; }

    /** The land's height bands, or null before the deep world is installed. */
    @Nullable
    public static com.explorationremix.world.surface.HeightBands bands() { return bands; }

    public static void setBands(@Nullable com.explorationremix.world.surface.HeightBands b) { bands = b; }

    public static void setUpper(@Nullable Entrances e, @Nullable PlantCaves p, @Nullable SurfaceOracle o) {
        setUpper(e, null, p, o);
    }

    public static void setUpper(@Nullable Entrances e, @Nullable UpperShapes s, @Nullable PlantCaves p, @Nullable SurfaceOracle o) {
        entrances = e;
        shapes = s;
        plants = p;
        oracle = o;
        ravines = o == null ? null : new com.explorationremix.world.gen.SurfaceRavines(o);
    }

    public static int packFloor() { Terrain t = terrain; return t == null ? -64 : t.shape.packFloor; }
    public static int floorY() { Terrain t = terrain; return t == null ? -64 : t.shape.floorY; }

    /** Build the terrain for a world: the pack's floor as found at install time, the world seed and the config. */
    public static synchronized Terrain build(int packFloor, long seed) {
        TerrainSettings settings = ERConfig.INSTANCE.toSettings();
        Terrain t = new Terrain(settings, packFloor, seed);
        // each den gate a deep rift down to the Blue Reaches through plain rock, or the old passage through band stone
        t.denRifts = ERConfig.INSTANCE.upperDenRifts.get();
        terrain = t;
        Shape s = t.shape;
        ExplorationRemix.LOGGER.info("Deep world: pack floor {}, new floor {}, {} layers", s.packFloor, s.floorY, s.layerCount);
        for (int i = 0; i < s.layerCount; i++) {
            ExplorationRemix.LOGGER.info("  {}: y {} to {} ({} blocks), {} table at y {}", s.id(i), s.top(i), s.bottom(i), s.height(i),
                    s.lava(i) ? "lava" : "water", s.waterY(i));
        }
        return t;
    }

    public static boolean isDeep(int y) { Terrain t = terrain; return t != null && y < t.shape.packFloor; }

    public static void markDeepGenerator(Object generator) { synchronized (DEEP_GENERATORS) { DEEP_GENERATORS.add(generator); } }
    public static boolean isDeepGenerator(Object generator) { synchronized (DEEP_GENERATORS) { return DEEP_GENERATORS.contains(generator); } }
    public static void markDeepBiomeSource(BiomeSource source) { synchronized (DEEP_SOURCES) { DEEP_SOURCES.add(source); } }
    public static boolean isDeepBiomeSource(BiomeSource source) { synchronized (DEEP_SOURCES) { return DEEP_SOURCES.contains(source); } }

    public static void clear() {
        synchronized (DEEP_GENERATORS) { DEEP_GENERATORS.clear(); }
        synchronized (DEEP_SOURCES) { DEEP_SOURCES.clear(); }
        installed = false;
        entrances = null;
        shapes = null;
        plants = null;
        oracle = null;
        ravines = null;
        subOracle = null;
        bands = null;
        host = null;
        landCaves = null;
        wetCaves = null;
    }
}
