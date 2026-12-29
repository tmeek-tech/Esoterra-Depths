package com.explorationremix.world.surface.land;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:cave_rims} (0.45.8, Taran: "tune cave entrances to each biome so that caves fit naturally into the
 * landscape"): the ground round the sunken lanes and the sinkholes, as each land would have it. One run a chunk, right after the
 * land's own ground and before anything grows on it, over the chunk's columns within {@link #REACH} blocks of an opening's
 * edge ({@link UpperShapes#rimOut}).
 *
 * <p>Since 0.48.9 (Taran: "I think that they still look like placed features rather than part of the landscape and some of them have
 * different ground cover than what's around them") nothing is laid over the land's turf and no block is raised. Until then beds of
 * rock stood up to three blocks over the rim, a strip of gravel ran along a lane and bare soil, moss and gravel lay in patches
 * round it, and from any distance that was what gave a way in away. Now:
 * <ul>
 *     <li>The game's own rules lay the land's turf over a lane's floor, its banks and a pit's slumped slopes
 *     ({@link UpperShapes#landReaches}), and it stays.</li>
 *     <li>Where the ground falls off, the soil under the turf's edge gives out within a block or three and the rock under it
 *     shows ({@link #edge}): the column's own, or what the land bares on its own steep slopes ({@link Face}).</li>
 *     <li>A lane's walls are lips of <b>earth</b> hung with the turf's roots; in stretches the rock stands up into them ({@link #bared}).
 *     Just inside its brow the roof is rock ({@link #vaulted}).</li>
 *     <li>The floor of a lane turns <b>damp</b> close to its roof ({@link UpperShapes#wayShade}), so the land's grass runs out into
 *     the caves' moss.</li>
 *     <li>A few <b>fallen rocks</b>, half sunk, at the foot of the slopes.</li>
 * </ul>
 * First of all it takes away what ground the openings left hanging in the air ({@link LooseGround}), whatever the land.
 * The first {@link Style} whose biomes hold a column counts, and a land in none is left as it is. All of it reads the shapes and
 * seeded noise, so a rim is the same whichever of its chunks is made first.
 */
public final class CaveRimFeature extends Feature<CaveRimFeature.Config> {
    /** How far out from an opening's edge its rim is dressed, and how far out ground may be left hanging. */
    static final int REACH = 4, LOOSE = 7;
    /** No rim lies this far under the land: that is the cave's floor, not the land's. */
    private static final int DEEPEST = 10;
    /** Fallen rocks: at most one in each cell this wide. */
    private static final int CELL = 7;
    /** The share of a lane's walls where the rock stands up to the turf. */
    private static final double FACES = 0.4;

    /** The ground round the openings in some lands. */
    public record Style(HolderSet<Biome> biomes, Optional<BlockStateProvider> damp, Optional<BoulderFeature.Config> boulder, float boulders) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                BlockStateProvider.CODEC.optionalFieldOf("damp").forGetter(Style::damp),
                BoulderFeature.Config.CODEC.optionalFieldOf("boulder").forGetter(Style::boulder),
                Codec.floatRange(0, 1).optionalFieldOf("boulders", 0F).forGetter(Style::boulders)
        ).apply(i, Style::new));
    }

    /** The rock some lands bare on their steep slopes, where it is another than what lies under their soil. */
    public record Face(HolderSet<Biome> biomes, BlockStateProvider rock) {
        public static final Codec<Face> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Face::biomes),
                BlockStateProvider.CODEC.fieldOf("rock").forGetter(Face::rock)
        ).apply(i, Face::new));

        /** The rock of a biome's steep slopes, or null where it is just what lies under its soil. */
        static BlockStateProvider of(List<Face> faces, Holder<Biome> b) {
            for (Face f : faces) if (f.biomes().contains(b)) return f.rock();
            return null;
        }
    }

    public record Config(List<Style> lands, List<Face> faces) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands),
                Face.CODEC.listOf().optionalFieldOf("faces", List.of()).forGetter(Config::faces)
        ).apply(i, Config::new));

        /** The style of a biome's rims, or null where they are left alone. */
        Style of(Holder<Biome> b) {
            for (Style s : lands) if (s.biomes().contains(b)) return s;
            return null;
        }
    }

    public CaveRimFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        UpperShapes sh = CaveMouths.shapes(level);
        if (sh == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        double[] outs = new double[256];
        boolean near = false;
        for (int i = 0; i < 256; i++) near |= (outs[i] = sh.rimOut(x0 + (i >> 4), z0 + (i & 15))) <= LOOSE;
        if (!near) return false;
        RandomSource r = ctx.random();
        Perlin beds = LandBlocks.noise(level.getSeed(), 68), wear = LandBlocks.noise(level.getSeed(), 69);
        boolean any = loosened(level, outs, x0, z0);
        // how high the ground lies before any of it is dressed, a block out round the chunk
        int[][] h = new int[18][18];
        for (int i = 0; i < 18; i++) for (int j = 0; j < 18; j++) h[i][j] = LandBlocks.ground(level, x0 + i - 1, z0 + j - 1).getY();
        for (int dx = 0; dx < 16; dx++) {
            for (int dz = 0; dz < 16; dz++) {
                int x = x0 + dx, z = z0 + dz, y = h[dx + 1][dz + 1];
                if (outs[dx * 16 + dz] > REACH) continue;
                BlockPos top = new BlockPos(x, y, z);
                double drop = sh.landLevel(x, z) - y;
                if (drop < -4) continue;
                BlockState s = level.getBlockState(top);
                if (!wears(s)) continue;
                // (the land's, up where it lies: from a few blocks down a sinkhole's sides are its cave's)
                Holder<Biome> biome = level.getBiome(top.atY(Math.max(y, (int) Math.floor(sh.landLevel(x, z))) + 1));
                Style style = ctx.config().of(biome);
                if (style == null) continue;
                int west = h[dx][dz + 1], east = h[dx + 2][dz + 1], north = h[dx + 1][dz], south = h[dx + 1][dz + 2];
                int low = Math.min(Math.min(west, east), Math.min(north, south)), high = Math.max(Math.max(west, east), Math.max(north, south));
                // (down all of a sinkhole's shaft, whose every ledge would else show as deep a stripe of soil as the land has)
                if (y - low >= 3) any |= edge(level, r, Face.of(ctx.config().faces(), biome), wear, top, y - low, drop > 2 && (outs[dx * 16 + dz] < 0 || high - y >= 3), sh.bySinkhole(x, z, REACH));
                if (drop > DEEPEST) continue;
                double brow = sh.browNear(x, z);
                any |= damp(level, r, style, wear, sh, top, s);
                any |= bared(level, beds, wear, top, brow);
                if (brow > 0) any |= vaulted(level, beds, top, brow);
            }
        }
        any |= fallen(ctx, sh, x0, z0);
        return any;
    }

    /** Takes away the pieces of ground the openings left hanging in the air ({@link LooseGround}). */
    private static boolean loosened(WorldGenLevel level, double[] outs, int x0, int z0) {
        LooseGround ground = new LooseGround(p -> {
            BlockState s = level.getBlockState(p);
            return !LandBlocks.open(s) && s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES);
        }, x0 - 16, z0 - 16, x0 + 31, z0 + 31);
        boolean any = false;
        for (int i = 0; i < 256; i++) {
            if (outs[i] > LOOSE) continue;
            BlockPos top = LandBlocks.ground(level, x0 + (i >> 4), z0 + (i & 15));
            if (!wears(level.getBlockState(top))) continue;
            LongList piece = ground.at(top);
            for (int k = 0; k < piece.size(); k++) level.setBlock(BlockPos.of(piece.getLong(k)), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int k = 0; k < piece.size(); k++) LandBlocks.checkPlants(level, BlockPos.of(piece.getLong(k)));
            any |= !piece.isEmpty();
        }
        return any;
    }

    /** Ground a rim may change: soil, sand, gravel and the rock itself, never water, wood or what someone built. */
    private static boolean wears(BlockState s) { return LandBlocks.earth(s) || loose(s) || rock(s); }

    /** What lies over a land's rock: soil, sand and gravel, snow, mud and clay. */
    static boolean loose(BlockState s) {
        return s.is(BlockTags.DIRT) || s.getBlock() instanceof FallingBlock || s.is(Blocks.SNOW_BLOCK) || s.is(Blocks.CLAY) || s.is(Blocks.PACKED_MUD);
    }

    /** A land's own rock, as an outcrop may show it: no ores, and nothing that is only a cave's dressing. */
    static boolean rock(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.TERRACOTTA) || s.is(Blocks.SANDSTONE) || s.is(Blocks.RED_SANDSTONE)
                || s.is(Blocks.CALCITE) || s.is(Blocks.TUFF) || s.is(LAND_ROCK);
    }

    /** More rock a land may lie on (Create's stones). */
    static final TagKey<Block> LAND_ROCK = TagKey.create(Registries.BLOCK, new ResourceLocation(ExplorationRemix.MOD_ID, "land_rock"));

    /**
     * The edge of the turf where the ground falls off beside a column ({@code drop} blocks): under it the soil gives out within a
     * block or three, and the rock shows from there down. On a {@code ledge} of an opening's own wall the turf holds in stretches
     * and is gone in others. A lip of soil with nothing but air under it stays earth ({@link #bared}), but in a sinkhole ({@code
     * pit}), where the beds jut out over each other: there it is a bed of rock too.
     */
    private static boolean edge(WorldGenLevel level, RandomSource r, @javax.annotation.Nullable BlockStateProvider face, Perlin wear, BlockPos top, int drop, boolean ledge, boolean pit) {
        BlockState own = null;
        int soil = 0;
        BlockPos.MutableBlockPos p = top.mutable();
        for (; soil <= 10; soil++, p.move(0, -1, 0)) {
            BlockState b = level.getBlockState(p);
            if (loose(b)) continue;
            if (rock(b)) own = b;
            else if (pit && LandBlocks.open(b)) own = beside(level, p);
            break;
        }
        if (own == null || soil == 0) return false;
        double ragged = 0.5 + 0.5 * UpperShapes.K2 * wear.noise2(top.getX() / 3.4 + 60, top.getZ() / 3.4 - 60);
        double broad = 0.5 + 0.5 * UpperShapes.K2 * wear.noise2(top.getX() / 6.0 - 60, top.getZ() / 6.0 + 60);
        boolean gone = ledge && 0.7 * broad + 0.3 * ragged < 0.38 + 0.03 * Math.min(6, drop), any = false;
        for (int k = gone ? 0 : ledge || ragged < 0.42 ? 1 : ragged < 0.62 ? 2 : 3; k < soil || face != null && k <= drop; k++) {
            BlockPos q = top.below(k);
            if (k >= soil && !rock(level.getBlockState(q))) break;
            level.setBlock(q, face != null ? face.getState(r, q) : own, Block.UPDATE_CLIENTS);
            any = true;
        }
        if (gone && any) LandBlocks.checkPlants(level, top);
        return any;
    }

    /**
     * The earth under a column's top where a wall of it lies bare: roots hang down from the turf in tongues up to three blocks deep,
     * and the rock stands up into it from below as far, so no wall is one brown sheet with a straight line of rock under it. In
     * stretches some ten blocks long, over a share {@link #FACES} of the walls and most of those round a way's brow, the soil has
     * come down but for the turf and a block or two under it, and the rock shows (0.48.1).
     */
    private static boolean bared(WorldGenLevel level, Perlin beds, Perlin wear, BlockPos top, double brow) {
        if (!open(level, top.below())) return false;
        int soil = 1;
        BlockState own = null;
        BlockPos.MutableBlockPos p = top.mutable();
        for (; soil <= 12; soil++) {
            BlockState b = level.getBlockState(p.move(0, -1, 0));
            if (loose(b)) continue;
            own = rock(b) ? b : beside(level, p);
            break;
        }
        int x = top.getX(), z = top.getZ();
        double roots = 0.9 + 3 * UpperShapes.K2 * wear.noise2(x / 2.7 + 30, z / 2.7 - 30);
        double tongue = own == null ? 0 : 1 + 3 * UpperShapes.K2 * beds.noise2(x / 2.9 - 15, z / 2.9 + 15), most = 3;
        // (as many of the walls lie under each value of it, 0 to 1)
        double face = 1 / (1 + Math.exp(-5.3 * UpperShapes.K2 * beds.noise2(x / 10.0 + 25, z / 10.0 - 25))) - 0.6 * brow;
        if (own != null && face < FACES) {
            // its upper edge falls away toward the end of the stretch
            tongue = (soil - 1.2 + 0.6 * tongue) * Math.min(1, (FACES - face) / 0.15 + 0.35);
            most = soil - 1;
        }
        boolean any = false;
        for (int k = 1; k < soil; k++) {
            BlockPos q = top.below(k);
            BlockState here = level.getBlockState(q);
            if (!here.is(Blocks.DIRT) && !here.is(Blocks.ROOTED_DIRT) && !here.is(Blocks.COARSE_DIRT) || !open(level, q)) continue;
            BlockState shown = soil - k <= Math.min(most, tongue) ? own : here.is(Blocks.DIRT) && k <= Math.min(3, roots) ? Blocks.ROOTED_DIRT.defaultBlockState() : null;
            if (shown == null) continue;
            level.setBlock(q, shown, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /**
     * The roof just inside a lane's brow: where only soil lies over the way, its underside turns to the rock beside it, all of it at
     * the brow and less and less farther in, so the way goes in under stone and not under a bank of earth.
     */
    private static boolean vaulted(WorldGenLevel level, Perlin beds, BlockPos top, double brow) {
        BlockPos.MutableBlockPos p = top.mutable();
        int soil = 1;
        while (soil <= DEEPEST && loose(level.getBlockState(p.move(0, -1, 0)))) soil++;
        if (soil < 2 || soil > DEEPEST || !LandBlocks.open(level.getBlockState(p))) return false;
        BlockState own = beside(level, p);
        if (own == null) return false;
        double thick = 3.2 * brow + 3 * UpperShapes.K2 * beds.noise2(p.getX() / 4.7 + 55, p.getZ() / 4.7 + 55);
        boolean any = false;
        // (never the turf itself)
        for (int k = 0; k < Math.min(3, soil - 1) && k + 0.5 < thick; k++) {
            level.setBlock(p.move(0, 1, 0), own, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /** The rock nearest beside a spot under a lip of soil, which hangs out over a hollow and has none under it; or null. */
    private static BlockState beside(WorldGenLevel level, BlockPos q) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int r = 1; r <= 4; r++)
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = 0; dy >= -2; dy--) {
                    BlockState s = level.getBlockState(p.set(q.getX() + r * d.getStepX(), q.getY() + dy, q.getZ() + r * d.getStepZ()));
                    if (rock(s)) return s;
                }
        return null;
    }

    /** Whether one side of a block lies open to the air. */
    private static boolean open(WorldGenLevel level, BlockPos q) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(q.relative(d)).isAir()) return true;
        return false;
    }

    /** An open way's floor close to its roof: in broad patches, the more of them the nearer it is. */
    private static boolean damp(WorldGenLevel level, RandomSource r, Style style, Perlin wear, UpperShapes sh, BlockPos top, BlockState s) {
        if (style.damp().isEmpty() || !loose(s)) return false;
        double shade = UpperShapes.smooth((sh.wayShade(top.getX(), top.getZ()) - 0.35) / 0.65);
        if (shade <= 0) return false;
        double v = 0.5 + 0.5 * UpperShapes.K2 * (wear.noise2(top.getX() / 5.5 + 60, top.getZ() / 5.5) + 0.2 * wear.noise2(top.getX() / 2.2, top.getZ() / 2.2 + 60));
        if (v >= 0.1 + 0.85 * shade) return false;
        level.setBlock(top, style.damp().get().getState(r, top), Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** The rocks that have come down off the rims, half sunk on the slopes and the ways' floors: one at most in each cell. */
    private static boolean fallen(FeaturePlaceContext<Config> ctx, UpperShapes sh, int x0, int z0) {
        WorldGenLevel level = ctx.level();
        boolean any = false;
        for (int cx = Math.floorDiv(x0, CELL); cx * CELL < x0 + 16; cx++) {
            for (int cz = Math.floorDiv(z0, CELL); cz * CELL < z0 + 16; cz++) {
                long k = Hashing.mix(level.getSeed(), 0xCA7E, cx, cz);
                int x = cx * CELL + (int) (CELL * Hashing.unit(k)), z = cz * CELL + (int) (CELL * Hashing.unit(Hashing.mix(k, 1, 0, 0)));
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                if (sh.rimOut(x, z) > REACH) continue;
                BlockPos top = LandBlocks.ground(level, x, z);
                double drop = sh.landLevel(x, z) - top.getY();
                // (never on the level turf beside an opening: what comes down lies under where it came from)
                if (drop > DEEPEST || drop < 1.5) continue;
                Style style = ctx.config().of(level.getBiome(top.above()));
                if (style == null || style.boulder().isEmpty() || Hashing.unit(Hashing.mix(k, 2, 0, 0)) >= style.boulders() || !seated(level, top)) continue;
                any |= BoulderFeature.lay(level, RandomSource.create(k), style.boulder().get(), top.above(), true);
            }
        }
        return any;
    }

    /** Whether a rock would lie there with the ground under all of it, not half out over a shaft. */
    private static boolean seated(WorldGenLevel level, BlockPos top) {
        for (int dx = -2; dx <= 2; dx += 2)
            for (int dz = -2; dz <= 2; dz += 2)
                if (LandBlocks.ground(level, top.getX() + dx, top.getZ() + dz).getY() < top.getY() - 3) return false;
        return true;
    }
}
