package com.explorationremix.world.compat;

import com.explorationremix.mixin.accessor.LevelChunkSectionAccessor;
import com.mojang.serialization.Codec;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerRO;

/** Reads the biomes of a saved chunk (0.49.9), which Distant Horizons leaves out ({@code mixin.compat.DhSavedBiomesMixin}). */
public final class SavedBiomes {
    private SavedBiomes() {}

    /** Gives each of a chunk's sections, already made from {@code saved}, the biomes saved with it. One that has none, or none that can be read, keeps what it has. */
    public static void read(LevelHeightAccessor level, Registry<Biome> biomes, CompoundTag saved, LevelChunkSection[] sections) {
        Codec<PalettedContainerRO<Holder<Biome>>> codec = PalettedContainer.codecRO(biomes.asHolderIdMap(), biomes.holderByNameCodec(),
                PalettedContainer.Strategy.SECTION_BIOMES, biomes.getHolderOrThrow(Biomes.PLAINS));
        ListTag parts = saved.getList("sections", Tag.TAG_COMPOUND);
        for (int i = 0; i < parts.size(); i++) {
            CompoundTag part = parts.getCompound(i);
            int at = level.getSectionIndexFromSectionY(part.getByte("Y"));
            if (at < 0 || at >= sections.length || sections[at] == null || !part.contains("biomes", Tag.TAG_COMPOUND)) continue;
            LevelChunkSection section = sections[at];
            codec.parse(NbtOps.INSTANCE, part.getCompound("biomes")).result().ifPresent(((LevelChunkSectionAccessor) section)::er$setBiomes);
        }
    }
}
