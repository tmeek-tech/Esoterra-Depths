package com.explorationremix.world.terrain;

/**
 * What lies over a column: the pack's ground and what grows on it. The game answers from the pack's own noise and
 * biomes ({@code SurfaceOracle}); tests answer from a made-up world. Answers must be deterministic, cheap after the
 * first ask for a column, and safe to ask from any thread.
 */
public interface Overhead {
    /** The surface over (x, z). The game answers per 4x4 column (the biome grid). Never null. */
    Surface at(int x, int z);

    /**
     * The lowest ground anywhere in the 4x4 column over (x, z), for what must stay under the ground in all sixteen of its
     * block columns (the plant caves). The game reads it at the corners of the column's noise cell; a made-up world
     * answers its ground.
     */
    default int low(int x, int z) { return at(x, z).y(); }

    /**
     * The ground at (x, z) for a look at the lie of the land far round a place (0.48.1, {@link CaveCountry}): the same height
     * as {@link #at}'s, worked out without asking which land it is.
     */
    default int level(int x, int z) { return at(x, z).y(); }

    /**
     * The top solid block between grid heights {@code y} (density {@code d > 0}) and {@code y + h} (density
     * {@code up <= 0}), with the density straight between them as the world interpolates it.
     */
    static int topBetween(int y, int h, double d, double up) {
        return y + Math.min(h - 1, (int) Math.ceil(h * d / (d - up)) - 1);
    }

    /**
     * The pack's own final density at a block, before the deep world changed it: positive in rock, negative in the
     * pack's caves (and in the air over the ground). Used to aim tunnels at the pack's caves. Not cached: ask sparingly.
     * A made-up world without caves answers 1 everywhere under its ground.
     */
    default double packDensity(int x, int y, int z) { return y <= at(x, z).y() ? 1.0 : -1.0; }

    /**
     * How softly the rims of the sinkholes slump at (x, z) (0.45.8), by the land: 0 where rock stands sheer round them, 1
     * where deep soil slides into slopes. A made-up world's rims all stand sheer, as every rim did before.
     */
    default double softRims(int x, int z) { return 0; }

    /** The sea level: ground below it lies under water in swamps and wetlands even where no ocean or river is. */
    default int seaLevel() { return 63; }

    /** Whether a swamp lies over (x, z), its ground about as low as its water (0.45.9): the drowned ways in open there. */
    default boolean boggy(int x, int z) { return false; }

    /**
     * Whether the land over (x, z) is one that tells of a way into the caves (0.48.1): the Rootheave Wood over the Root Vaults'
     * mouths, the Karst Fields and the oases over sinkholes. The ways in stay open there, wherever it lies.
     */
    default boolean tells(int x, int z) { return false; }

    /**
     * Whether a dense wood lies over (x, z) (0.48.5; Taran: "make sunken ways in the woods common in densely wooded areas"): the
     * woods whose crowns close over the ground, not their edges and glades. The Root Vaults' mouths are common under them.
     */
    default boolean wooded(int x, int z) { return false; }

    /**
     * The rock the caves near the surface are carved into under (x, z) (see {@link HostRock}), or null for none. The
     * game answers from the surface biome, keeping its rock land's stone; by default it follows the cover.
     */
    default Rock host(int x, int z) { return hostOf(at(x, z)); }

    /**
     * The host rock a surface suggests by its cover: none under water, ochrum under deserts (0.33.1, Taran: "put blobs of
     * ochrum in desert rootvaults in the same way that tropical rootvaults get veridium"; sandstone before), terracotta
     * under badlands, veridium under tropical forests, limestone anywhere else.
     */
    static Rock hostOf(Surface s) {
        if (s.wet()) return null;
        return switch (s.cover()) {
            case DESERT -> Rock.OCHRUM;
            case BADLANDS -> Rock.TERRACOTTA;
            case FOREST -> s.trees().tropical() ? Rock.VERIDIUM : Rock.LIMESTONE;
            default -> Rock.LIMESTONE;
        };
    }

    /**
     * The colours the rock under (x, z) is painted in (0.46.3, {@link PaintedRock}). The game answers from the surface
     * biome, so that a dry land that is no desert has them too; by default it follows the cover.
     */
    default Paint paint(int x, int z) { return paintOf(at(x, z)); }

    /** The paint a surface suggests by its cover: the sand's under deserts, the red one under badlands, none elsewhere. */
    static Paint paintOf(Surface s) {
        return switch (s.cover()) {
            case DESERT -> Paint.SAND;
            case BADLANDS -> Paint.RED;
            default -> Paint.NONE;
        };
    }

    /** The colours the layers of a dry land's rock take ({@link PaintedRock}). */
    enum Paint { NONE, SAND, RED }

    /** What covers the ground, for the entrances into the caves (see {@code Entrances}). */
    enum Cover {
        /** Trees: Root Vault clusters. */
        FOREST,
        /** Grass without trees (plains, meadows, savannas, snowy plains): sinkholes. */
        PLAINS,
        /** Sand: oasis hollows. */
        DESERT,
        /** Red sand and terracotta: oasis hollows in red rock. */
        BADLANDS,
        /** Bare mountains, crags and ice (0.45.9): caves in the faces of their cliffs ({@link CliffCaves}). */
        MOUNTAIN,
        /** Anything else: no entrance of its own. */
        OTHER
    }

    /**
     * @param y        the ground: the top solid block of the pack's terrain (trees and water not counted)
     * @param trees    the kind of trees the surface biome grows, {@link RootKind#NONE} for none
     * @param wet      an ocean, river or beach: nothing is carved under it
     * @param ravineOk a ravine may open to the sky here: dry land well above sea level, not a swamp, and no village or
     *                 other surface structure expected in its biome
     * @param cover    what covers the ground ({@link Cover#FOREST} wherever trees grow)
     * @param cold     the surface biome is cold: snow falls on it (taigas, groves, snowy and frozen biomes)
     * @param sea      the sea or its shore: an ocean or a beach (a river is wet but not the sea). The Root Vaults' tunnels
     *                 keep off it (see {@code UpperShapes.SEA_FAR})
     */
    record Surface(int y, RootKind trees, boolean wet, boolean ravineOk, Cover cover, boolean cold, boolean sea) {
        /** A warm surface whose cover follows its trees: a forest, or nothing in particular; never the sea. */
        public Surface(int y, RootKind trees, boolean wet, boolean ravineOk) {
            this(y, trees, wet, ravineOk, trees.trees() ? Cover.FOREST : Cover.OTHER, false, false);
        }
    }
}
