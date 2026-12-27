package com.explorationremix.world.surface;

import com.mojang.serialization.Codec;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Biome;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * One sub-biome of the biome overhaul (Phase 1, 17 Dec 2026): a real biome of its own that takes the place of a part of
 * a parent biome on the land, as the datapack registry {@code esoterra_depths:sub_biome} lists them
 * ({@code data/<namespace>/esoterra_depths/sub_biome/<name>.json}, written by tools/surface.py). Vanilla's biome map stays
 * as the pack makes it, or as {@link LandLayout} lays it out anew (0.46.0); {@link SubBiomes} then splits each parent's land
 * among its sub-biomes, column by column.
 *
 * <p>Five kinds, tried in this order wherever the parent lies:
 * <ul>
 *     <li>{@link Kind#BAND}: an entire height band, for example a summit with its own freezing climate, or all of the
 *     land over a height ({@code from});</li>
 *     <li>{@link Kind#HIDDEN}: a rare landscape, one candidate site in every {@code spacing} by {@code spacing} blocks,
 *     {@code size} blocks across, that appears only where the parent land holds the site's middle;</li>
 *     <li>{@link Kind#EDGE}: a band {@code width} blocks wide along the border with any of {@code edge_with};</li>
 *     <li>{@link Kind#TELL} (0.39.9): the patches whose caves show through ({@code tell}): those over which the Upper
 *     Caves' field it names is strongest, as Rootheave Wood lies over the Root Vaults' mouths;</li>
 *     <li>{@link Kind#PART}: a share ({@code weight}) of the parent's land, in patches a few hundred blocks across; the
 *     parent keeps the rest under its own name.</li>
 * </ul>
 * And one that takes no parent's place: a {@link Kind#ZONE} (0.46.0) is a land of its own that {@link LandLayout} puts between
 * the game's, as the golden grass between the green lands and the savanna; its parent only lends it its tags and settings. Other
 * sub-biomes may take a part of it like of any other land ({@code within}).
 *
 * <p>A hidden landscape with a {@code tell} sits on the strongest point of that field near its site (the Karst Fields
 * over a sinkhole), and only where the field there is strong enough.
 * Any of them only in the given height {@code bands} (all when none are named). Read by {@link SubBiomeCodec}.
 *
 * <p>A sub-biome takes its parent's tags (every mod's, see {@link SubBiomeTags}) but those named in {@code not_tags}
 * (an id, or a prefix ending in "/"), and what {@code inherit} names of its parent's own settings (its features, carvers
 * and mob spawns unless told otherwise; see {@link SubBiomeModifier}), so that it counts as its parent everywhere it is
 * not meant to differ: every mod's features and structures that go by its parent's tags reach it too.
 *
 * @param biome    the sub-biome
 * @param parent   whose tags and settings it takes
 * @param within   the parent lands it may take a part of (its parent alone when left out)
 * @param kind     band, hidden, edge, tell, part or zone
 * @param weight   for a part: its share of each parent land, 0 to 1
 * @param bands    the height bands it may lie in, all when empty
 * @param edgeWith for an edge: the neighbouring lands it lines
 * @param width    for an edge: how far it reaches from the border, at least and at most (it wanders between)
 * @param spacing  for a hidden landscape: one candidate site in every spacing by spacing blocks
 * @param size     for a hidden landscape: how many blocks across, at least and at most
 * @param notTags  tags it does not take from its parent: ids, or prefixes ending in "/"
 * @param inherit  which of its parent's own settings it takes, ahead of its own (its own file's then follow)
 * @param tell     for a tell, or a hidden landscape over the caves: the caves' field it goes by, and how strong
 * @param parentGround 0.42.0: true where the pack's surface rules lay its ground as they lay its parent's (sand in a
 *                 desert, banded terracotta in the badlands). The rules name biomes one by one, so to them a sub-biome
 *                 is unknown land and gets their default, grass on dirt: right for the grasslands, wrong for the dry lands
 * @param warp     for a hidden landscape (0.43.3): how far its outline is pushed about, in blocks, so that it has arms and
 *                 bays; 0 for a round one with a ragged rim, as the sites that a feature shapes as a whole need
 * @param from     0.44.0: the least height it lies at, on the scale of the bands' edges ({@link HeightBands#level}), for one
 *                 that starts inside a band: the Cloud Forest over the lower jungle hills. 0 for none
 * @param seat     0.45.0: for a hidden landscape: where its middle must lie, more narrowly than the lands it takes
 * @param warmest  0.46.0: the warmest climate it lies in, as the game counts a climate's temperature (-1 to 1): a mountain
 *                 over a savanna gets no snow cap, however high it is. {@link #ANY_WARMTH} for any
 * @param groundOf 0.46.0: whose ground the pack's surface rules lay for it where that is not its parent: a red cliff is a
 *                 stony shore made of the badlands' clay
 */
public record SubBiome(Holder<Biome> biome, Holder<Biome> parent, Optional<HolderSet<Biome>> within, Kind kind, float weight,
                       List<HeightBands.Band> bands, Optional<HolderSet<Biome>> edgeWith, Range width, int spacing, Range size,
                       List<String> notTags, List<Inherit> inherit, Optional<Tell> tell, boolean parentGround, int warp, int from, Optional<Seat> seat,
                       float warmest, Optional<Holder<Biome>> groundOf) {
    /** Any climate's temperature is under this. */
    public static final float ANY_WARMTH = 9;

    /** In any climate, on its own ground or its parent's. */
    public SubBiome(Holder<Biome> biome, Holder<Biome> parent, Optional<HolderSet<Biome>> within, Kind kind, float weight,
                    List<HeightBands.Band> bands, Optional<HolderSet<Biome>> edgeWith, Range width, int spacing, Range size,
                    List<String> notTags, List<Inherit> inherit, Optional<Tell> tell, boolean parentGround, int warp, int from, Optional<Seat> seat) {
        this(biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround, warp, from, seat, ANY_WARMTH, Optional.empty());
    }

    /** Without a warp or a least height. */
    public SubBiome(Holder<Biome> biome, Holder<Biome> parent, Optional<HolderSet<Biome>> within, Kind kind, float weight,
                    List<HeightBands.Band> bands, Optional<HolderSet<Biome>> edgeWith, Range width, int spacing, Range size,
                    List<String> notTags, List<Inherit> inherit, Optional<Tell> tell, boolean parentGround) {
        this(biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround, 0);
    }

    /** Without a least height. */
    public SubBiome(Holder<Biome> biome, Holder<Biome> parent, Optional<HolderSet<Biome>> within, Kind kind, float weight,
                    List<HeightBands.Band> bands, Optional<HolderSet<Biome>> edgeWith, Range width, int spacing, Range size,
                    List<String> notTags, List<Inherit> inherit, Optional<Tell> tell, boolean parentGround, int warp) {
        this(biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround, warp, 0);
    }

    /** Without a seat. */
    public SubBiome(Holder<Biome> biome, Holder<Biome> parent, Optional<HolderSet<Biome>> within, Kind kind, float weight,
                    List<HeightBands.Band> bands, Optional<HolderSet<Biome>> edgeWith, Range width, int spacing, Range size,
                    List<String> notTags, List<Inherit> inherit, Optional<Tell> tell, boolean parentGround, int warp, int from) {
        this(biome, parent, within, kind, weight, bands, edgeWith, width, spacing, size, notTags, inherit, tell, parentGround, warp, from, Optional.empty());
    }

    /**
     * Where a hidden landscape's middle must lie (0.45.0). A coast's landscape takes the cliff and the water before it, a
     * reach of land and sea that it could lie anywhere in by its lands alone; its middle belongs on the cliff's edge.
     *
     * @param lands  the lands the middle must lie in (any it takes when left out)
     * @param beside lands of which one must lie within {@code reach} blocks of the middle: the sea off a cliff
     * @param reach  how near one of those must lie
     * @param low    the least height of the pack's ground at the middle, in blocks over the sea; under 0 for a seabed
     * @param high   its greatest
     * @param room   0.45.1: how far round the middle only the lands it takes may lie, 0 for anywhere: an atoll's ring wants
     *               open water all the way round it, or an island cuts half of it off
     * @param level  0.45.4: how many blocks the pack's ground may lie apart across the whole site, from its lowest to its
     *               highest, 0 for any: the Salt Flats and an Oasis bring the ground under them to one height, which on a
     *               slope cut tall walls of sand or left the site standing up as a block
     * @param rise   0.45.6: how many blocks it must lie apart at least, 0 for any: the Calcite Terraces are cut into a slope,
     *               and a site on level ground had none
     */
    public record Seat(Optional<HolderSet<Biome>> lands, Optional<HolderSet<Biome>> beside, int reach, int low, int high, int room, int level, int rise) {
        static final int ANY = 4096;

        /** On ground that need not rise. */
        public Seat(Optional<HolderSet<Biome>> lands, Optional<HolderSet<Biome>> beside, int reach, int low, int high, int room, int level) {
            this(lands, beside, reach, low, high, room, level, 0);
        }

        /** With any land round it, on any slope. */
        public Seat(Optional<HolderSet<Biome>> lands, Optional<HolderSet<Biome>> beside, int reach, int low, int high) { this(lands, beside, reach, low, high, 0, 0); }

        /** Whether it asks for the ground's height: worked out only then, for it costs more than the land's name. */
        boolean measures() { return low > -ANY || high < ANY; }

        /** Whether it leaves only a small part of its land to choose from; a slope alone does not, for most land has one. */
        boolean narrow() { return lands.isPresent() || beside.isPresent() || room > 0 || level > 0 || measures(); }
    }

    /**
     * The caves showing at the surface (0.39.9, the doc's "the land tells you what lies under it"; Taran's card: the
     * lands placed over the caves as they are, the caves unchanged). {@code field}: which of the Upper Caves' own noise
     * fields ({@link CaveFields}); {@code min}: for a tell, the share of a patch the field must cover; for a hidden
     * landscape, the field's least value at the site's middle.
     */
    public record Tell(CaveFields.Field field, float min) {
        public static final Codec<Tell> CODEC = RecordCodecBuilder.create(i -> i.group(
                CaveFields.Field.CODEC.fieldOf("field").forGetter(Tell::field),
                Codec.floatRange(-2, 2).fieldOf("min").forGetter(Tell::min)
        ).apply(i, Tell::new));
    }

    /** A pair of whole numbers, at least and at most, written as [min, max]. */
    public record Range(int min, int max) {
        public static final Codec<Range> CODEC = Codec.INT.listOf().comapFlatMap(
                l -> l.size() == 2 && l.get(0) <= l.get(1) && l.get(0) >= 0
                        ? DataResult.success(new Range(l.get(0), l.get(1)))
                        : DataResult.error(() -> "expected [min, max] with 0 <= min <= max, got " + l),
                r -> List.of(r.min, r.max));
        public static final Range NONE = new Range(0, 0);
    }

    /** What a sub-biome may take of its parent's own settings (as the parent's file has them, before any mod's changes). */
    public enum Inherit implements StringRepresentable {
        /** Its placed features, step by step, ahead of the sub-biome's own. */
        FEATURES,
        /** Its carvers. */
        CARVERS,
        /** Its mob spawns: the sub-biome's own entries for a mob replace the parent's for that mob. */
        SPAWNS,
        /**
         * 0.39.9: its climate (temperature, downfall, rain or snow), in place of the sub-biome's own, so snow and rain
         * stop at no sub-biome's border and the land keeps the parent's climate whatever overhaul sets it.
         */
        CLIMATE;

        public static final Codec<Inherit> CODEC = StringRepresentable.fromEnum(Inherit::values);
        public static final List<Inherit> ALL = List.of(values());

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public enum Kind implements StringRepresentable {
        PART, EDGE, HIDDEN, TELL, BAND, ZONE;

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    /** Whether it may lie in a height band. */
    public boolean inBand(HeightBands.Band b) { return bands.isEmpty() || bands.contains(b); }

    /** Whether it may lie at a height: in one of its bands, and no lower than {@code from} ({@link HeightBands#level}). */
    public boolean fits(double level) { return (from <= 0 || level >= from) && inBand(HeightBands.at(level)); }

    /** The parent lands it may lie in: {@code within}, or its parent alone. */
    public boolean grows(Holder<Biome> land) { return within.map(w -> w.contains(land)).orElse(land == parent || land.equals(parent)); }

    /** Whether it keeps out of the tag with this id (see {@code not_tags}). */
    public boolean keepsOutOf(ResourceLocation tag) {
        String id = tag.toString();
        for (String t : notTags) {
            if (t.endsWith("/") ? id.startsWith(t) : id.equals(t)) return true;
        }
        return false;
    }
}
