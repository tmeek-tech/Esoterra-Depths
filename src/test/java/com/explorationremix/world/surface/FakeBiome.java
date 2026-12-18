package com.explorationremix.world.surface;

import com.mojang.datafixers.util.Either;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderOwner;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.biome.Biome;

import java.util.Optional;
import java.util.function.Predicate;
import java.util.stream.Stream;

/**
 * A biome holder for tests: a name, no key, no biome and no tags. Even a biome's key needs the game's registries
 * bootstrapped, which unit tests never do; the sub-biomes go by holders alone.
 */
final class FakeBiome implements Holder<Biome> {
    final String name;

    FakeBiome(String name) { this.name = name; }

    @Override public Biome value() { throw new UnsupportedOperationException("no biome in tests"); }
    @Override public boolean isBound() { return false; }
    @Override public boolean is(ResourceLocation id) { return false; }
    @Override public boolean is(ResourceKey<Biome> k) { return false; }
    @Override public boolean is(Predicate<ResourceKey<Biome>> p) { return false; }
    @Override public boolean is(TagKey<Biome> tag) { return false; }
    @Override public Stream<TagKey<Biome>> tags() { return Stream.empty(); }
    @Override public Either<ResourceKey<Biome>, Biome> unwrap() { return Either.right(null); }
    @Override public Optional<ResourceKey<Biome>> unwrapKey() { return Optional.empty(); }
    @Override public Kind kind() { return Kind.DIRECT; }
    @Override public boolean canSerializeIn(HolderOwner<Biome> owner) { return true; }
    @Override public String toString() { return name; }
}
