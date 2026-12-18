package com.explorationremix.mixin;

import com.explorationremix.world.surface.SubBiomeTags;
import net.minecraft.core.Holder;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import java.util.List;
import java.util.Map;

/**
 * As the server binds the biome registry's tags, each sub-biome joins every tag that holds its parent (biome overhaul,
 * 0.39.8; {@link SubBiomeTags}). Only while {@code ReloadableServerResourcesMixin} holds the registries being bound: the
 * client binds the tags the server sends, already joined.
 */
@Mixin(MappedRegistry.class)
public abstract class MappedRegistryMixin<T> {
    @Shadow
    public abstract ResourceKey<? extends Registry<T>> key();

    @SuppressWarnings({"unchecked", "rawtypes"})
    @ModifyVariable(method = "bindTags", at = @At("HEAD"), argsOnly = true)
    private Map<TagKey<T>, List<Holder<T>>> er$joinSubBiomes(Map<TagKey<T>, List<Holder<T>>> tags) {
        if (!Registries.BIOME.equals(key())) return tags;
        return (Map) SubBiomeTags.augment((Map<TagKey<Biome>, List<Holder<Biome>>>) (Map) tags);
    }
}
