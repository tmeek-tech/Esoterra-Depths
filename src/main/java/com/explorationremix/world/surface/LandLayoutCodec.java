package com.explorationremix.world.surface;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.surface.LandLayout.Climb;
import com.explorationremix.world.surface.LandLayout.Drying;
import com.explorationremix.world.surface.LandLayout.Place;
import com.explorationremix.world.surface.LandLayout.Ragged;
import com.explorationremix.world.surface.LandLayout.Rule;
import com.explorationremix.world.surface.LandLayout.Side;
import com.explorationremix.world.surface.LandLayout.Span;
import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;

import javax.annotation.Nullable;
import java.util.List;
import java.util.Set;

/**
 * How a {@link LandLayout} reads from the datapacks (0.46.0): the registry {@code esoterra_depths:land_layout}, of which the
 * overworld takes {@code esoterra_depths:overworld}. Apart from the record, which tests build without the game's registries.
 */
public final class LandLayoutCodec {
    private LandLayoutCodec() {}

    public static final ResourceKey<Registry<LandLayout>> REGISTRY =
            ResourceKey.createRegistryKey(new ResourceLocation(ExplorationRemix.MOD_ID, "land_layout"));
    public static final ResourceKey<LandLayout> OVERWORLD = ResourceKey.create(REGISTRY, new ResourceLocation(ExplorationRemix.MOD_ID, "overworld"));

    private static final Codec<Climb> CLIMB = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("from").forGetter(Climb::from),
            Codec.DOUBLE.fieldOf("per_block").forGetter(Climb::perBlock),
            Codec.DOUBLE.fieldOf("ease_from").forGetter(Climb::easeFrom),
            Codec.DOUBLE.fieldOf("ease").forGetter(Climb::ease)
    ).apply(i, Climb::new));

    private static final Codec<Drying> DRYING = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("from").forGetter(Drying::from),
            Codec.DOUBLE.fieldOf("to").forGetter(Drying::to),
            Codec.DOUBLE.fieldOf("most").forGetter(Drying::most),
            Codec.DOUBLE.fieldOf("fade").forGetter(Drying::fade)
    ).apply(i, Drying::new));

    private static final Codec<Ragged> RAGGED = RecordCodecBuilder.create(i -> i.group(
            Codec.DOUBLE.fieldOf("size").forGetter(Ragged::size),
            Codec.DOUBLE.fieldOf("warm").forGetter(Ragged::warm),
            Codec.DOUBLE.fieldOf("wet").forGetter(Ragged::wet)
    ).apply(i, Ragged::new));

    /** Two numbers, from and to. */
    private static final Codec<Span> SPAN = Codec.DOUBLE.listOf().comapFlatMap(
            l -> l.size() == 2 && l.get(0) < l.get(1) ? DataResult.success(new Span(l.get(0), l.get(1))) : DataResult.error(() -> "expected [from, to], got " + l),
            s -> List.of(s.from(), s.to()));

    private static final Codec<Set<Place>> PLACES = StringRepresentable.fromEnum(Place::values).listOf().xmap(Set::copyOf, List::copyOf);

    private static final Codec<Rule> RULE = RecordCodecBuilder.create(i -> i.group(
            PLACES.fieldOf("places").forGetter(Rule::places),
            SPAN.optionalFieldOf("warm", Span.ANY).forGetter(Rule::warm),
            SPAN.optionalFieldOf("cold", Span.ANY).forGetter(Rule::cold),
            SPAN.optionalFieldOf("wet", Span.ANY).forGetter(Rule::wet),
            SPAN.optionalFieldOf("rain", Span.ANY).forGetter(Rule::rain),
            StringRepresentable.fromEnum(Side::values).optionalFieldOf("side", Side.ANY).forGetter(Rule::side),
            Biome.CODEC.fieldOf("land").forGetter(Rule::land)
    ).apply(i, Rule::new));

    public static final Codec<LandLayout> CODEC = RecordCodecBuilder.create(i -> i.group(
            Biome.LIST_CODEC.fieldOf("covers").forGetter(LandLayout::covers),
            CLIMB.fieldOf("climb").forGetter(LandLayout::climb),
            DRYING.fieldOf("drying").forGetter(LandLayout::drying),
            RAGGED.fieldOf("ragged").forGetter(LandLayout::ragged),
            RULE.listOf().fieldOf("rules").forGetter(LandLayout::rules)
    ).apply(i, LandLayout::new));

    /** The overworld's chart over a world of this seed, or null when the datapacks hold none or {@code on} is false. */
    @Nullable
    public static LandLayout.Chart chart(RegistryAccess access, long seed, boolean on) {
        LandLayout l = on ? access.registry(REGISTRY).map(r -> r.get(OVERWORLD)).orElse(null) : null;
        ExplorationRemix.LOGGER.info("Land layout: {}", l != null ? l.rules().size() + " rules" : on ? "none in the datapacks" : "switched off (surface.landLayout)");
        return l == null ? null : new LandLayout.Chart(l, seed);
    }
}
