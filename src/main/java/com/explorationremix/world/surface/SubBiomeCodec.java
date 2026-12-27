package com.explorationremix.world.surface;

import com.explorationremix.ExplorationRemix;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;

import java.util.List;
import java.util.Optional;

import com.explorationremix.world.surface.SubBiome.Inherit;
import com.explorationremix.world.surface.SubBiome.Kind;
import com.explorationremix.world.surface.SubBiome.Range;
import com.explorationremix.world.surface.SubBiome.Seat;

/**
 * The datapack registry of {@link SubBiome}s, {@code esoterra_depths:sub_biome} (biome overhaul, 0.39.8), and how a
 * file of it reads. Apart from the record, which tests build without the game's registries.
 */
public final class SubBiomeCodec {
    private SubBiomeCodec() {}

    public static final ResourceKey<Registry<SubBiome>> REGISTRY =
            ResourceKey.createRegistryKey(new ResourceLocation(ExplorationRemix.MOD_ID, "sub_biome"));

    /** Here for the same reason: a codec that names biomes needs the registries, and a seat's rules are tested without them. */
    private static final Codec<Seat> SEAT = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.optionalFieldOf("lands").forGetter(Seat::lands),
            Biome.LIST_CODEC.optionalFieldOf("beside").forGetter(Seat::beside),
            Codec.intRange(0, 256).optionalFieldOf("reach", 0).forGetter(Seat::reach),
            Codec.intRange(-Seat.ANY, Seat.ANY).optionalFieldOf("low", -Seat.ANY).forGetter(Seat::low),
            Codec.intRange(-Seat.ANY, Seat.ANY).optionalFieldOf("high", Seat.ANY).forGetter(Seat::high),
            Codec.intRange(0, 256).optionalFieldOf("room", 0).forGetter(Seat::room),
            Codec.intRange(0, 256).optionalFieldOf("level", 0).forGetter(Seat::level),
            Codec.intRange(0, 256).optionalFieldOf("rise", 0).forGetter(Seat::rise)
    ).apply(i, Seat::new));

    /** The last of a file's fields, read together: a record's codec takes sixteen and a sub-biome has more (0.45.0). */
    private record More(int warp, int from, Optional<Seat> seat, float warmest, Optional<Holder<Biome>> groundOf) {
        static final MapCodec<More> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                Codec.intRange(0, 256).optionalFieldOf("warp", 0).forGetter(More::warp),
                Codec.intRange(0, 512).optionalFieldOf("from", 0).forGetter(More::from),
                SEAT.optionalFieldOf("seat").forGetter(More::seat),
                Codec.floatRange(-SubBiome.ANY_WARMTH, SubBiome.ANY_WARMTH).optionalFieldOf("warmest", SubBiome.ANY_WARMTH).forGetter(More::warmest),
                Biome.CODEC.optionalFieldOf("ground_of").forGetter(More::groundOf)
        ).apply(i, More::new));
    }

    public static final Codec<SubBiome> CODEC = RecordCodecBuilder.<SubBiome>create(i -> i.group(
            Biome.CODEC.fieldOf("biome").forGetter(SubBiome::biome),
            Biome.CODEC.fieldOf("parent").forGetter(SubBiome::parent),
            Biome.LIST_CODEC.optionalFieldOf("within").forGetter(SubBiome::within),
            Kind.CODEC.fieldOf("kind").forGetter(SubBiome::kind),
            Codec.floatRange(0.0F, 1.0F).optionalFieldOf("weight", 0.0F).forGetter(SubBiome::weight),
            HeightBands.Band.CODEC.listOf().optionalFieldOf("bands", List.of()).forGetter(SubBiome::bands),
            Biome.LIST_CODEC.optionalFieldOf("edge_with").forGetter(SubBiome::edgeWith),
            Range.CODEC.optionalFieldOf("width", Range.NONE).forGetter(SubBiome::width),
            Codec.intRange(0, 1 << 16).optionalFieldOf("spacing", 0).forGetter(SubBiome::spacing),
            Range.CODEC.optionalFieldOf("size", Range.NONE).forGetter(SubBiome::size),
            Codec.STRING.listOf().optionalFieldOf("not_tags", List.of()).forGetter(SubBiome::notTags),
            Inherit.CODEC.listOf().optionalFieldOf("inherit", Inherit.ALL).forGetter(SubBiome::inherit),
            SubBiome.Tell.CODEC.optionalFieldOf("tell").forGetter(SubBiome::tell),
            Codec.BOOL.optionalFieldOf("parent_ground", false).forGetter(SubBiome::parentGround),
            More.CODEC.forGetter(s -> new More(s.warp(), s.from(), s.seat(), s.warmest(), s.groundOf()))
    ).apply(i, (biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround, more) ->
            new SubBiome(biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround,
                    more.warp(), more.from(), more.seat(), more.warmest(), more.groundOf()))).flatXmap(SubBiomeCodec::check, SubBiomeCodec::check);

    static DataResult<SubBiome> check(SubBiome s) {
        if (s.biome().unwrapKey().isPresent() && s.biome().unwrapKey().equals(s.parent().unwrapKey()))
            return DataResult.error(() -> "a sub-biome cannot be its own parent");
        if (s.warmest() < SubBiome.ANY_WARMTH && s.kind() != Kind.BAND) return DataResult.error(() -> "only a band has a warmest climate");
        if (s.seat().isPresent() && s.kind() != Kind.HIDDEN) return DataResult.error(() -> "only a hidden landscape has a seat");
        return switch (s.kind()) {
            case BAND -> !s.bands().isEmpty() ? DataResult.success(s) : DataResult.error(() -> "a band needs height bands");
            case PART -> s.weight() > 0 ? DataResult.success(s) : DataResult.error(() -> "a part needs a weight above 0");
            case EDGE -> s.edgeWith().isPresent() && s.width().max() > 0 ? DataResult.success(s)
                    : DataResult.error(() -> "an edge needs edge_with and a width");
            case HIDDEN -> s.spacing() > 0 && s.size().max() > 0 && s.size().max() <= s.spacing() ? DataResult.success(s)
                    : DataResult.error(() -> "a hidden landscape needs a spacing and a size no wider than its spacing");
            case TELL -> s.tell().isPresent() ? DataResult.success(s) : DataResult.error(() -> "a tell needs a tell: the caves' field and how strong");
            case ZONE -> s.within().isEmpty() && s.bands().isEmpty() ? DataResult.success(s)
                    : DataResult.error(() -> "a zone lies where the land layout puts it, so it has no within and no bands");
        };
    }
}
