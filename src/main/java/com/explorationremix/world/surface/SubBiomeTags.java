package com.explorationremix.world.surface;

import com.explorationremix.ExplorationRemix;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Every sub-biome joins every biome tag that holds its parent, from any mod or datapack, but those its {@code not_tags}
 * name (biome overhaul, Phase 1). So a sub-biome of the plains is in {@code minecraft:has_structure/village_plains},
 * {@code forge:is_plains}, Esoterra's own tags and every other mod's that list the plains, and gets what goes by them
 * (their villages, their ores, their mobs) without anyone listing it. The tags are joined on the server as they are bound
 * ({@code MappedRegistryMixin}, while {@code ReloadableServerResourcesMixin} holds the registries being bound), at every
 * load and {@code /reload}; the client is sent the joined tags.
 */
public final class SubBiomeTags {
    private SubBiomeTags() {}

    /** The registries whose tags are being bound on this thread, while the server binds them. */
    private static final ThreadLocal<RegistryAccess> BINDING = new ThreadLocal<>();

    public static void beginBinding(RegistryAccess access) { BINDING.set(access); }

    public static void endBinding() { BINDING.remove(); }

    /**
     * The biome registry's tags with each sub-biome added to its parent's (see the class notes), or the same map when no
     * sub-biome is in the datapacks or no binding is under way.
     */
    public static Map<TagKey<Biome>, List<Holder<Biome>>> augment(Map<TagKey<Biome>, List<Holder<Biome>>> tags) {
        RegistryAccess access = BINDING.get();
        if (access == null) return tags;
        Optional<Registry<SubBiome>> reg = access.registry(SubBiomeCodec.REGISTRY);
        if (reg.isEmpty() || reg.get().size() == 0) return tags;
        List<SubBiome> subs = new ArrayList<>();
        reg.get().entrySet().stream().sorted(Comparator.comparing(e -> e.getKey().location())).forEach(e -> subs.add(e.getValue()));
        Map<TagKey<Biome>, List<Holder<Biome>>> out = new LinkedHashMap<>(tags.size());
        int joined = 0;
        for (Map.Entry<TagKey<Biome>, List<Holder<Biome>>> e : tags.entrySet()) {
            List<Holder<Biome>> list = e.getValue();
            List<Holder<Biome>> more = null;
            for (SubBiome s : subs) {
                if (s.keepsOutOf(e.getKey().location()) || !holds(list, s.parent()) || holds(list, s.biome())) continue;
                if (more == null) more = new ArrayList<>(list);
                if (!holds(more, s.biome())) {
                    more.add(s.biome());
                    joined++;
                }
            }
            out.put(e.getKey(), more != null ? more : list);
        }
        ExplorationRemix.LOGGER.info("Sub-biomes: {} joined their parents' biome tags ({} places)", subs.size(), joined);
        return out;
    }

    private static boolean holds(List<Holder<Biome>> list, Holder<Biome> h) {
        @Nullable ResourceKey<Biome> k = h.unwrapKey().orElse(null);
        for (Holder<Biome> o : list) {
            if (o == h || k != null && o.unwrapKey().map(k::equals).orElse(false)) return true;
        }
        return false;
    }
}
