package com.explorationremix.world.surface.tree;

import com.mojang.serialization.Codec;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;

import javax.annotation.Nullable;
import java.util.Locale;

/**
 * A tree kind's shape as {@link TreePlan} reads it: its numbers, each drawn for every tree (from its config's providers,
 * {@link TreeConfig#form()}, or given outright in tests, which build trees without the game's registries).
 */
public record TreeForm(Draw height, int width, DrawF lean, double bend, double twist, @Nullable Fork fork, @Nullable Branches branches,
                       Crown crown, @Nullable Roots roots, int maxLogs) {
    /** A tree whose trunk climbs without winding. */
    public TreeForm(Draw height, int width, DrawF lean, double bend, @Nullable Fork fork, @Nullable Branches branches, Crown crown,
                    @Nullable Roots roots, int maxLogs) {
        this(height, width, lean, bend, 0, fork, branches, crown, roots, maxLogs);
    }

    /** A whole number drawn for each tree. */
    public interface Draw {
        int draw(RandomSource r);
    }

    /** A number drawn for each tree. */
    public interface DrawF {
        float draw(RandomSource r);
    }

    public static Draw fixed(int v) { return r -> v; }

    public static Draw between(int lo, int hi) { return r -> lo + r.nextInt(hi - lo + 1); }

    public static DrawF fixed(float v) { return r -> v; }

    public record Fork(float chance, DrawF at, Draw leaders, float spread) {}

    public record Branches(Draw count, float from, Draw length, float rise, float droop, boolean twigs, float twist) {
        /** Branches that grow straight out. */
        public Branches(Draw count, float from, Draw length, float rise, float droop, boolean twigs) {
            this(count, from, length, rise, droop, twigs, 0);
        }
    }

    public record Crown(Shape shape, Draw radius, Draw height, float gaps, int tipRadius, int tiers) {}

    /** Flutes, knees and buttresses are null on a tree that has none, and then draw nothing from its random source. */
    public record Roots(Draw count, Draw length, boolean flare, @Nullable Draw flutes, @Nullable Draw knees, @Nullable Draw buttress, boolean grip) {
        public Roots(Draw count, Draw length, boolean flare) { this(count, length, flare, null, null, null, false); }
    }

    public enum Shape implements StringRepresentable {
        /** Rounded clusters on the tops and branch tips (oaks, birches, most broadleaves). */
        ROUND,
        /** A cone round the trunk, widest at its foot, in tiers (spruces and firs). */
        CONE,
        /** A narrow column round the trunk (poplars, cypresses). */
        COLUMN,
        /** Flat pads on the tops and branch tips (acacias, umbrella pines, windbent crowns). */
        FLAT,
        /** The trunk and short shelves of needles all reach downwind at the tree line. */
        SWEPT,
        /** A winding stem with separate, arching mounds of flowers at the ends of its boughs (wisteria). */
        CASCADE,
        /** Rounded clusters with strands hanging from their undersides (willow-like). */
        WEEPING,
        /**
         * Fronds arching out from the top and down again, each a single file of leaves with a hanging tip (0.42.0, the
         * dry lands' date palms): {@code radius} is a frond's length and {@code height} how far its tip droops. Short
         * boughs at the top (the config's branches) make the boss the fronds spring from.
         */
        PALM,
        /** No leaves at all: a dead tree still holding its limbs up (0.43.3, the cypress swamps). */
        BARE;

        public static final Codec<Shape> CODEC = StringRepresentable.fromEnum(Shape::values);

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }
}
