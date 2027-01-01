package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.config.ERConfig;
import com.explorationremix.mixin.accessor.MultiNoiseBiomeSourceAccessor;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.terrain.DeepBiome;
import com.explorationremix.world.terrain.Entrances;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;

import javax.annotation.Nullable;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Biome holders for the deep world, the Upper Caves' entrances and plant caves, resolved once per server start. */
public final class DeepBiomes {
    public static final ResourceLocation ROOTVAULTS = new ResourceLocation(ExplorationRemix.MOD_ID, "rootvaults");
    public static final ResourceLocation FROZEN_ROOTVAULTS = new ResourceLocation(ExplorationRemix.MOD_ID, "frozen_rootvaults");
    public static final ResourceLocation SINKHOLE = new ResourceLocation(ExplorationRemix.MOD_ID, "sinkhole");
    public static final ResourceLocation OASIS_HOLLOW = new ResourceLocation(ExplorationRemix.MOD_ID, "oasis_hollow");
    public static final ResourceLocation FROST_FERN_GROTTO = new ResourceLocation(ExplorationRemix.MOD_ID, "frost_fern_grotto");
    /** The Silver Fern Rift and the Ivory Root Cavern under jungles (0.44.2). */
    public static final ResourceLocation LUSH_FERN_RIFT = new ResourceLocation(ExplorationRemix.MOD_ID, "lush_fern_rift");
    public static final ResourceLocation LUSH_ROOT_CAVERN = new ResourceLocation(ExplorationRemix.MOD_ID, "lush_root_cavern");

    /** The caves in the dry lands' painted rock, and the glowworms' halls in the dark rock under every land (0.46.3). */
    public static final ResourceLocation PAINTED_CAVES = new ResourceLocation(ExplorationRemix.MOD_ID, "painted_caves");
    public static final ResourceLocation GLOWWORM_CAVERNS = new ResourceLocation(ExplorationRemix.MOD_ID, "glowworm_caverns");

    /**
     * The caves close under the swamps (0.49.3), and those along the rivers as they were until 0.51.3: since then a river's
     * caves are those of its climate ({@link DeepBiomeResolver}), and the biome stays for the chunks that hold it.
     */
    public static final ResourceLocation FOXFIRE_HOLLOWS = new ResourceLocation(ExplorationRemix.MOD_ID, "foxfire_hollows");
    public static final ResourceLocation RIVERWORN_CAVES = new ResourceLocation(ExplorationRemix.MOD_ID, "riverworn_caves");

    private static final EnumMap<DeepBiome, Holder<Biome>> HOLDERS = new EnumMap<>(DeepBiome.class);
    private static Set<Holder<Biome>> all = Set.of();
    @Nullable private static Holder<Biome> fallback;
    @Nullable private static Holder<Biome> rootvaults;
    private static final EnumMap<Entrances.Area, Holder<Biome>> AREAS = new EnumMap<>(Entrances.Area.class);
    @Nullable private static Holder<Biome> frostGrotto, lushCaves, lushRift, lushCavern, paintedCaves, glowwormCaverns, foxfireHollows, riverwornCaves, none;
    private static boolean replaceCaveBiomes = true;
    /** Placements of the surface biome's ores let into the Upper Caves' biomes since the world loaded (for checks). */
    public static final java.util.concurrent.atomic.AtomicLong SURFACE_ORES = new java.util.concurrent.atomic.AtomicLong();
    private static Set<Holder<Biome>> lastBase, lastUnion;
    /** The sub-biomes that may take a surface biome's place (biome overhaul, 0.39.8), in a fixed order. */
    private static Set<Holder<Biome>> surface = Set.of();
    @Nullable private static volatile Climate.ParameterList<Holder<Biome>> withoutDeepDark;

    private DeepBiomes() {}

    public static ResourceLocation id(DeepBiome b) {
        return b.id.indexOf(':') >= 0 ? new ResourceLocation(b.id) : new ResourceLocation(ExplorationRemix.MOD_ID, b.id);
    }

    public static synchronized void resolve(Registry<Biome> registry) {
        HOLDERS.clear();
        SURFACE_ORES.set(0);
        Set<Holder<Biome>> set = new LinkedHashSet<>();
        fallback = registry.getHolder(Biomes.DRIPSTONE_CAVES).orElse(null);
        for (DeepBiome b : DeepBiome.values()) {
            Holder<Biome> h = registry.getHolder(ResourceKey.create(Registries.BIOME, id(b))).orElse(null);
            if (h == null) {
                ExplorationRemix.LOGGER.error("Deep biome {} is missing from the biome registry; its areas fall back to dripstone caves", id(b));
                continue;
            }
            HOLDERS.put(b, h);
            set.add(h);
        }
        rootvaults = registry.getHolder(ResourceKey.create(Registries.BIOME, ROOTVAULTS)).orElse(null);
        if (rootvaults == null) ExplorationRemix.LOGGER.error("Biome {} is missing; the deep dark stays above the first band", ROOTVAULTS);
        replaceCaveBiomes = ERConfig.INSTANCE.replaceVanillaCaveBiomes.get();
        if (rootvaults != null && replaceCaveBiomes) set.add(rootvaults);
        AREAS.clear();
        ResourceLocation[] ids = {ROOTVAULTS, FROZEN_ROOTVAULTS, SINKHOLE, OASIS_HOLLOW};
        for (Entrances.Area a : Entrances.Area.values()) {
            Holder<Biome> h = registry.getHolder(ResourceKey.create(Registries.BIOME, ids[a.ordinal()])).orElse(null);
            if (h == null) {
                ExplorationRemix.LOGGER.error("Biome {} is missing; those entrances keep the pack's biomes", ids[a.ordinal()]);
                continue;
            }
            AREAS.put(a, h);
            if (replaceCaveBiomes) set.add(h);
        }
        frostGrotto = registry.getHolder(ResourceKey.create(Registries.BIOME, FROST_FERN_GROTTO)).orElse(null);
        if (frostGrotto == null) ExplorationRemix.LOGGER.error("Biome {} is missing; lush caves stay under cold ground", FROST_FERN_GROTTO);
        else if (replaceCaveBiomes) set.add(frostGrotto);
        lushCaves = registry.getHolder(Biomes.LUSH_CAVES).orElse(null);
        lushRift = registry.getHolder(ResourceKey.create(Registries.BIOME, LUSH_FERN_RIFT)).orElse(null);
        lushCavern = registry.getHolder(ResourceKey.create(Registries.BIOME, LUSH_ROOT_CAVERN)).orElse(null);
        none = registry.getHolder(Biomes.THE_VOID).orElse(null);
        if (lushRift == null || lushCavern == null)
            ExplorationRemix.LOGGER.error("Biome {} or {} is missing; the caves under jungles keep their usual look", LUSH_FERN_RIFT, LUSH_ROOT_CAVERN);
        if (lushRift != null) set.add(lushRift);
        if (lushCavern != null) set.add(lushCavern);
        paintedCaves = registry.getHolder(ResourceKey.create(Registries.BIOME, PAINTED_CAVES)).orElse(null);
        glowwormCaverns = registry.getHolder(ResourceKey.create(Registries.BIOME, GLOWWORM_CAVERNS)).orElse(null);
        if (paintedCaves == null || glowwormCaverns == null)
            ExplorationRemix.LOGGER.error("Biome {} or {} is missing; those caves keep the pack's biomes", PAINTED_CAVES, GLOWWORM_CAVERNS);
        if (paintedCaves != null && replaceCaveBiomes) set.add(paintedCaves);
        if (glowwormCaverns != null && replaceCaveBiomes) set.add(glowwormCaverns);
        foxfireHollows = registry.getHolder(ResourceKey.create(Registries.BIOME, FOXFIRE_HOLLOWS)).orElse(null);
        riverwornCaves = registry.getHolder(ResourceKey.create(Registries.BIOME, RIVERWORN_CAVES)).orElse(null);
        if (foxfireHollows == null || riverwornCaves == null)
            ExplorationRemix.LOGGER.error("Biome {} or {} is missing; the caves under swamps keep their usual look, and chunks from before 0.51.3 lose a biome", FOXFIRE_HOLLOWS, RIVERWORN_CAVES);
        if (foxfireHollows != null && replaceCaveBiomes) set.add(foxfireHollows);
        set.addAll(surface); // the sub-biomes, after the deep biomes: their features are placed too
        all = Collections.unmodifiableSet(set); // insertion order: see union()
        lastBase = null;
        lastUnion = null;
    }

    /** The sub-biomes the overworld's biome source may give, before {@link #resolve} (see {@code SubBiomes#all}). */
    public static synchronized void setSurfaceBiomes(Set<Holder<Biome>> subBiomes) {
        surface = Collections.unmodifiableSet(new LinkedHashSet<>(subBiomes));
    }

    public static Holder<Biome> holder(@Nullable DeepBiome b) {
        Holder<Biome> h = b == null ? null : HOLDERS.get(b);
        return h != null ? h : fallback;
    }

    /** The Rootvaults, or null when they are switched off or missing. */
    @Nullable
    public static Holder<Biome> rootvaults() { return replaceCaveBiomes ? rootvaults : null; }

    /** The biome of an entrance's area, or null when the entrances are switched off or the biome is missing. */
    @Nullable
    public static Holder<Biome> area(Entrances.Area a) { return replaceCaveBiomes ? AREAS.get(a) : null; }

    /** The Frost Fern Grotto, or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> frostGrotto() { return replaceCaveBiomes ? frostGrotto : null; }

    /** The Silver Fern Rift under a jungle, or null when it is missing. */
    @Nullable
    public static Holder<Biome> lushRift() { return lushRift; }

    /** The Ivory Root Cavern under a jungle, or null when it is missing. */
    @Nullable
    public static Holder<Biome> lushCavern() { return lushCavern; }

    /** The Painted Caves of the dry lands, or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> paintedCaves() { return replaceCaveBiomes ? paintedCaves : null; }

    /** The Glowworm Caverns, or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> glowwormCaverns() { return replaceCaveBiomes ? glowwormCaverns : null; }

    /** The Foxfire Hollows close under the swamps, or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> foxfireHollows() { return replaceCaveBiomes ? foxfireHollows : null; }

    /** The Riverworn Caves of chunks from before 0.51.3, or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> riverwornCaves() { return replaceCaveBiomes ? riverwornCaves : null; }

    /** The Void: no biome of the overworld, for the rows a chunk of far land leaves out ({@link FarRows}), or null. */
    @Nullable
    public static Holder<Biome> none() { return none; }

    /** Vanilla's lush caves (the pack's copy), or null when switched off or missing. */
    @Nullable
    public static Holder<Biome> lushCaves() { return replaceCaveBiomes ? lushCaves : null; }

    /**
     * True for the biomes the Upper Caves give the pack's caves and the rock round them, in place of the surface biome
     * carried underground: the entrances' biomes, the Frost Fern Grotto, lush caves, the Painted Caves, the Glowworm
     * Caverns, the Foxfire Hollows and the Riverworn Caves.
     */
    public static boolean upperCave(Holder<Biome> h) {
        if (!replaceCaveBiomes) return false;
        return h == frostGrotto || h == lushCaves || h == paintedCaves || h == glowwormCaverns || h == foxfireHollows || h == riverwornCaves
                || h.is(Biomes.LUSH_CAVES) || AREAS.containsValue(h);
    }

    /**
     * The biome source's own biomes plus the deep ones, so their features are sorted and placed. Kept in a fixed order:
     * the game numbers the features in the order it meets them in this set, and each feature's random seed follows its
     * number, so a set that iterates differently from run to run (Set.copyOf's does) put trees, ores and the rest
     * elsewhere in every new world of the same seed.
     */
    public static synchronized Set<Holder<Biome>> union(Set<Holder<Biome>> base) {
        if (all.isEmpty()) return base;
        if (base == lastBase && lastUnion != null) return lastUnion;
        Set<Holder<Biome>> out = new LinkedHashSet<>(base);
        out.addAll(all);
        lastBase = base;
        lastUnion = Collections.unmodifiableSet(out);
        return lastUnion;
    }

    /**
     * Keeps a copy of the overworld biome source's climate table without the deep dark, so that above the old floor the
     * pack's caves get what the pack would have put there if the deep dark did not exist.
     */
    public static void keepWithoutDeepDark(BiomeSource source) {
        withoutDeepDark = null;
        if (!(source instanceof MultiNoiseBiomeSource m)) {
            ExplorationRemix.LOGGER.warn("The overworld biome source is {}, not multi-noise; above the old floor the deep dark becomes the surface biome", source.getClass().getName());
            return;
        }
        List<Pair<Climate.ParameterPoint, Holder<Biome>>> all = ((MultiNoiseBiomeSourceAccessor) m).er$parameters().values();
        List<Pair<Climate.ParameterPoint, Holder<Biome>>> kept = all.stream().filter(p -> !p.getSecond().is(Biomes.DEEP_DARK)).toList();
        if (kept.isEmpty()) return;
        withoutDeepDark = new Climate.ParameterList<>(kept);
        ExplorationRemix.LOGGER.info("Above the old floor the deep dark gives way to the pack's own caves ({} of {} climate entries kept)", kept.size(), all.size());
    }

    /**
     * What the pack would put at a quart if the deep dark did not exist: the same climate looked up without it, or the
     * surface biome over the column when the biome source has no climate table.
     */
    public static Holder<Biome> withoutDeepDark(Holder<Biome> deepDark, int qx, int qy, int qz, Climate.Sampler sampler, int x, int z) {
        Climate.ParameterList<Holder<Biome>> list = withoutDeepDark;
        if (list != null) return list.findValue(sampler.sample(qx, qy, qz));
        SurfaceOracle o = DeepWorld.oracle();
        return o != null ? o.biome(x, z) : deepDark;
    }

    public static void clear() {
        synchronized (DeepBiomes.class) {
            HOLDERS.clear();
            all = Set.of();
            surface = Set.of();
            fallback = null;
            rootvaults = null;
            AREAS.clear();
            frostGrotto = null;
            lushCaves = null;
            lushRift = null;
            lushCavern = null;
            paintedCaves = null;
            glowwormCaverns = null;
            foxfireHollows = null;
            riverwornCaves = null;
            none = null;
            lastBase = null;
            lastUnion = null;
            withoutDeepDark = null;
        }
    }
}
