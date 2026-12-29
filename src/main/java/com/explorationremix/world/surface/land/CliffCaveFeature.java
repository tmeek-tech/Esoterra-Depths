package com.explorationremix.world.surface.land;

import com.explorationremix.mixin.accessor.SurfaceSystemBands;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.terrain.CliffCaves;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:cliff_caves} (0.45.9, Taran: "Can you build all three of those cave entrance ideas please?"): what the
 * caves in the hillsides ({@link CliffCaves}) are made of. One run a chunk over the chunk's own columns, after the land's own
 * ground.
 *
 * <p>Since 0.48.9 (Taran: "some of them have different ground cover than what's around them") the ground is the land's own all the
 * way in, and rock shows only where it stands too steep to hold soil:
 * <ul>
 *     <li>The game's own rules lay the land's turf, needles, sand or snow over a hollow's floor and sides
 *     ({@link UpperShapes#landReaches}), and nothing here takes its place there.</li>
 *     <li><b>Rock</b> where a side falls off ({@link #faces}): the soil under the turf's edge goes, and on the sheerest parts the
 *     turf too, in the rock the land bares on its own steep slopes. Nothing is laid over level turf and no block is raised: a ring
 *     of rock round them is what made the mouths look built (0.48.1 to 0.48.8).</li>
 *     <li>The land's <b>soil</b> runs in under the brow and gives out in patches on the cave's floor ({@link #soil}).</li>
 *     <li><b>Loose rock</b> in the bare mountains: on the rubble at the foot of a hollow's sides and in tongues down the slope before
 *     it, which thin out to nothing ({@link #scree}). It lies in the ground, not on it. A few boulders, half sunk.</li>
 *     <li><b>Ice</b> down the walls and under the roof of an ice cave, blue in the heart of its thickest flows, and snow blown in
 *     over its floor ({@link CliffCaves#skin}).</li>
 *     <li>Under the badlands the <b>bands of clay</b> run in round the brow ({@link #bands}), as the cliff outside carries them.</li>
 *     <li>The land's <b>rock</b> instead of turf and earth further in: under high mountains the game takes even a cave's floor for
 *     the ground, and lays grass on it.</li>
 * </ul>
 * What hangs from its brow and grows on its floor comes with the plants of the other ways in ({@link CaveRimPlantsFeature}). All
 * of it reads the shapes and seeded noise, so a cave is the same whichever of its chunks is made first.
 */
public final class CliffCaveFeature extends Feature<CliffCaveFeature.Config> {
    /** At most one boulder in each cell this wide. */
    private static final int CELL = 7;
    /** How far under the land's top a cave's soil is no longer the land's. */
    private static final int ROOF = 3;
    /** How far out from a hollow's rim its rock still shows where the ground falls off, and how far down the slope before it loose rock lies, in blocks. */
    private static final double RIM = 3, TONGUE = 17;

    /**
     * The caves of some lands. {@code soil}: what of the land's own ground lies in the shade under the brow; {@code scree}: loose
     * rock, from the finest to the coarsest, over a share {@code loose} of where it may lie; and the boulders before a mouth.
     */
    public record Style(HolderSet<Biome> biomes, Optional<BlockStateProvider> soil, List<BlockState> scree, float loose,
                        Optional<BoulderFeature.Config> boulder, float boulders) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                BlockStateProvider.CODEC.optionalFieldOf("soil").forGetter(Style::soil),
                BlockState.CODEC.listOf().optionalFieldOf("scree", List.of()).forGetter(Style::scree),
                Codec.floatRange(0, 1).optionalFieldOf("loose", 0F).forGetter(Style::loose),
                BoulderFeature.Config.CODEC.optionalFieldOf("boulder").forGetter(Style::boulder),
                Codec.floatRange(0, 1).optionalFieldOf("boulders", 0F).forGetter(Style::boulders)
        ).apply(i, Style::new));
    }

    public record Config(List<Style> lands, List<CaveRimFeature.Face> faces) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands),
                CaveRimFeature.Face.CODEC.listOf().optionalFieldOf("faces", List.of()).forGetter(Config::faces)
        ).apply(i, Config::new));

        /** The style of a cave's column: its own land's, or, past the mountains' edge, the land's at the cave's mouth. */
        Style of(SurfaceOracle land, CliffCaves.At at, int x, int z) {
            Style s = of(land.biome(x, z));
            return s != null ? s : of(land.biome(at.mouthX(), at.mouthZ()));
        }

        private Style of(Holder<Biome> b) {
            for (Style s : lands) if (s.biomes().contains(b)) return s;
            return null;
        }
    }

    public CliffCaveFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        UpperShapes sh = CaveMouths.shapes(level);
        SurfaceOracle land = DeepWorld.oracle();
        if (sh == null || land == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        if (!sh.cliffsIn(x0, z0)) return false;
        RandomSource r = ctx.random();
        Perlin patches = LandBlocks.noise(level.getSeed(), 71);
        // how high the ground lies before any of it is dressed, two blocks out round the chunk
        int[][] h = new int[20][];
        SurfaceSystemBands clays = level.getLevel().getChunkSource().randomState().surfaceSystem() instanceof SurfaceSystemBands b ? b : null;
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                CliffCaves.At first = sh.cliffAt(x, z);
                if (first == null) continue;
                Style style = ctx.config().of(land, first, x, z);
                if (style == null) continue;
                CliffCaves.At by = first;
                for (CliffCaves.At at = first.next(); at != null; at = at.next()) if (at.out() < by.out()) by = at;
                if (by.out() < RIM) any |= faces(level, r, CaveRimFeature.Face.of(ctx.config().faces(), land.biome(x, z)), patches, by, h, x0, z0, x, z);
                for (CliffCaves.At at = first; at != null; at = at.next()) {
                    any |= scree(level, r, style, patches, at, x, z);
                    any |= walls(level, r, style, patches, sh, at, x, z);
                    if (clays != null && land.parent(x, z).is(BiomeTags.IS_BADLANDS)) any |= bands(level, clays, patches, sh, at, x, z);
                }
            }
        }
        return boulders(ctx, sh, land, x0, z0) || any;
    }

    /** The ground's own blocks, which a cave's dressing may take the place of: never ores, wood or what someone built. */
    static boolean natural(BlockState s) {
        return LandBlocks.earth(s) || s.is(CaveRimFeature.LAND_ROCK) || s.is(Blocks.PACKED_ICE) || s.is(Blocks.COBBLESTONE) || s.is(Blocks.COBBLED_DEEPSLATE);
    }

    private static boolean open(WorldGenLevel level, BlockPos p) { return LandBlocks.open(level.getBlockState(p)); }

    /** The height of the ground's top block at a column, looked up once. */
    private static int height(WorldGenLevel level, int[][] h, int x0, int z0, int x, int z) {
        int i = x - x0 + 2, j = z - z0 + 2;
        if (h[i] == null) java.util.Arrays.fill(h[i] = new int[20], Integer.MIN_VALUE);
        if (h[i][j] == Integer.MIN_VALUE) h[i][j] = LandBlocks.ground(level, x, z).getY();
        return h[i][j];
    }

    /**
     * Rock where the ground falls off beside a mouth. Under the edge of the turf the soil goes, but for a block or two of it here
     * and there; on the ledges of a hollow's rock the turf holds in stretches and is gone in others. What stands bare is all of the
     * one rock the land bares on its own steep slopes, down to the ground before it. Nothing is laid on level turf.
     */
    private static boolean faces(WorldGenLevel level, RandomSource r, BlockStateProvider face, Perlin patches, CliffCaves.At at, int[][] h, int x0, int z0, int x, int z) {
        if (at.in() < -14) return false;
        int y = height(level, h, x0, z0, x, z), near = y;
        for (Direction d : Direction.Plane.HORIZONTAL) near = Math.min(near, height(level, h, x0, z0, x + d.getStepX(), z + d.getStepZ()));
        int drop = y - near;
        boolean ledge = at.hollowed() && at.sheer() > 0.35;
        if (drop < (ledge ? 2 : 3)) return false;
        double ragged = 0.5 + 0.5 * UpperShapes.K2 * patches.noise2(x / 2.9 + 60, z / 2.9 - 60), broad = 0.5 + 0.5 * UpperShapes.K2 * patches.noise2(x / 5.5 - 60, z / 5.5 + 60);
        boolean gone = ledge && 0.7 * broad + 0.3 * ragged < 0.36 + 0.03 * Math.min(6, drop);
        BlockPos top = new BlockPos(x, y, z);
        BlockState own = null;
        int soil = 0;
        for (BlockPos.MutableBlockPos p = top.mutable(); soil <= 14; soil++, p.move(0, -1, 0)) {
            BlockState s = level.getBlockState(p);
            if (CaveRimFeature.loose(s)) continue;
            if (CaveRimFeature.rock(s)) own = s;
            break;
        }
        if (soil > 14) return false;
        if (own == null) own = rock(level, top);
        int kept = gone ? 0 : ledge || ragged < 0.45 ? 1 : ragged < 0.72 ? 2 : 3;
        boolean any = false;
        for (int k = kept; k < soil || face != null && k <= drop; k++) {
            BlockPos q = top.below(k);
            if (k >= soil && !CaveRimFeature.rock(level.getBlockState(q))) break;
            level.setBlock(q, face != null ? face.getState(r, q) : own, Block.UPDATE_CLIENTS);
            any = true;
        }
        if (gone && any) LandBlocks.checkPlants(level, top);
        return any;
    }

    /**
     * The loose rock of the bare mountains: over the rubble at the foot of a hollow's sides, and down the slope before it in
     * tongues that thin out to nothing. It takes the place of the ground's top and lies as high as that did.
     */
    private static boolean scree(WorldGenLevel level, RandomSource r, Style style, Perlin patches, CliffCaves.At at, int x, int z) {
        if (style.scree().isEmpty() || at.in() > at.brow() + 3 || at.in() < -TONGUE) return false;
        double before = Math.max(0, 1 - at.in()) / TONGUE, share;
        if (at.talus() > 0.3) share = UpperShapes.smooth(at.talus() / 1.4) * (1 - 0.6 * before);
        else share = at.in() > 1 ? 0 : 0.7 * (1 - before) * UpperShapes.smooth((1.5 - Math.abs(at.side()) / (at.wide() + 2)) / 0.6);
        if (share <= 0) return false;
        // (by how far down and across the slope a column lies, so the tongues run down it)
        double tongue = 0.5 + 0.5 * UpperShapes.K2 * (patches.noise2(at.side() / 2.7 + at.mouthX(), at.in() / 7.5 + at.mouthZ()) + 0.35 * patches.noise2(x / 1.9, z / 1.9 + 33));
        if (tongue >= share * style.loose()) return false;
        BlockPos top = LandBlocks.ground(level, x, z);
        if (top.getY() > at.floor() + 6 || !natural(level.getBlockState(top))) return false;
        double v = 0.5 + 0.62 * UpperShapes.K2 * patches.noise2(x / 4.2, z / 4.2) + 0.4 * (before - 0.3) + 0.2 * (r.nextDouble() - 0.5);
        for (int k = 0; k < 2; k++) {
            BlockPos q = top.below(k);
            if (!natural(level.getBlockState(q))) break;
            int size = style.scree().size();
            BlockState s = style.scree().get((int) Math.max(0, Math.min(size - 1, v * size)));
            // gravel only where it lies on something
            if (s.getBlock() instanceof FallingBlock && open(level, q.below())) s = style.scree().get(size - 1);
            level.setBlock(q, s, Block.UPDATE_CLIENTS);
        }
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** The cave's walls, roof and floor at a column: ice and snow where the cold reaches, the land's soil where it does not. */
    private static boolean walls(WorldGenLevel level, RandomSource r, Style style, Perlin patches, UpperShapes sh, CliffCaves.At at, int x, int z) {
        CliffCaves caves = sh.cliffs();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        // the lowest the land's own turf lies: under a roof, past the light of a warm land
        int turf = at.in() < at.brow() + (at.cold() ? 0 : 2) ? Integer.MIN_VALUE : LandBlocks.ground(level, x, z).getY() - ROOF;
        for (int y = at.bottom(); y <= at.top(); y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!natural(s)) continue;
            if (y < turf && (LandBlocks.soil(s) || s.getBlock() instanceof FallingBlock)) {
                level.setBlock(p, s = rock(level, p), Block.UPDATE_CLIENTS);
                any = true;
            }
            boolean up = open(level, q.setWithOffset(p, Direction.UP)), edge = up, under = open(level, q.setWithOffset(p, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) edge = edge || open(level, q.setWithOffset(p, d));
            if (!edge && !under || caves.own(at, x, y, z) > 2.2) continue;
            int skin = caves.skin(at, x, y, z, up);
            // (snow blows in only where the land lies under it: a cold wood's needles run in under the brow like any other soil)
            if (skin == CliffCaves.SNOW && style.soil().isPresent()) skin = CliffCaves.ROCK;
            BlockState to = skin == CliffCaves.ICE ? Blocks.PACKED_ICE.defaultBlockState() : skin == CliffCaves.BLUE_ICE ? Blocks.BLUE_ICE.defaultBlockState()
                    : skin == CliffCaves.SNOW ? Blocks.SNOW_BLOCK.defaultBlockState() : null;
            if (to == null && up) to = soil(r, style, patches, at, p);
            // nothing that would fall hangs from a cave's roof
            if (to == null && under && s.getBlock() instanceof FallingBlock) to = rock(level, p);
            if (to == null || to == s || under && to.getBlock() instanceof FallingBlock) continue;
            level.setBlock(p, to, Block.UPDATE_CLIENTS);
            LandBlocks.checkPlants(level, p);
            if (skin == CliffCaves.SNOW && up) drift(level, patches, p);
            any = true;
        }
        return any;
    }

    /**
     * The badlands' bands of clay in the walls and the roof round a cave's brow, each at its own height as in the cliff outside, some
     * blocks in and farther in some places than in others (0.48.9). The game lays them a few blocks deep under the land and no deeper,
     * so the paler rock of the caves behind stood round every mouth like a lining.
     */
    private static boolean bands(WorldGenLevel level, SurfaceSystemBands clays, Perlin patches, UpperShapes sh, CliffCaves.At at, int x, int z) {
        double in = at.in() - at.brow() - 5;
        if (in > 5) return false;
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        for (int y = at.bottom(); y <= at.top(); y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!CaveRimFeature.rock(s) && !s.is(Blocks.SMOOTH_SANDSTONE) && !s.is(Blocks.SMOOTH_RED_SANDSTONE)) continue;
            if (open(level, q.setWithOffset(p, Direction.UP)) || in > 9 * UpperShapes.K3 * patches.noise3(x / 5.0, y / 4.0, z / 5.0)) continue;
            boolean edge = open(level, q.setWithOffset(p, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) edge = edge || open(level, q.setWithOffset(p, d));
            if (!edge || sh.cliffs().own(at, x, y, z) > 2.2) continue;
            BlockState band = clays.er$band(x, y, z);
            if (band == s) continue;
            level.setBlock(p, band, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /**
     * The land's own soil on a cave's floor: bare in some of the turf right before the brow, over nearly all of the floor under it,
     * and in patches that run out within a dozen blocks, further in some places than in others. From there in lies gravel the rain
     * has washed down the low middle of the way (sand where that is the land's soil), in long thin streaks; null for the rock.
     */
    private static BlockState soil(RandomSource r, Style style, Perlin patches, CliffCaves.At at, BlockPos p) {
        double in = at.in() - at.brow();
        if (style.soil().isEmpty() || in < -3 || p.getY() > at.floor() + 3) return null;
        int x = p.getX(), z = p.getZ();
        double share = in < 0 ? 0.5 * UpperShapes.smooth((in + 3) / 4) : 0.95 * (1 - UpperShapes.smooth((in - 2 - 4 * UpperShapes.K2 * patches.noise2(x / 9.0 + 5, z / 9.0 - 5)) / 9));
        double v = 0.5 + 0.5 * UpperShapes.K2 * (patches.noise2(x / 4.6 + 15, z / 4.6) + 0.35 * patches.noise2(x / 2.0, z / 2.0 + 15));
        if (v < share) return style.soil().get().getState(r, p);
        if (in < 1 || at.cold()) return null;
        double streak = 0.5 + 0.5 * UpperShapes.K2 * (patches.noise2(at.side() / 2.3 + at.mouthX(), at.in() / 9.0 + at.mouthZ()) + 0.35 * patches.noise2(x / 1.9 + 33, z / 1.9));
        if (streak >= 0.45 * (1 - UpperShapes.smooth((Math.abs(at.side()) - 1) / 3.5))) return null;
        BlockState own = style.soil().get().getState(r, p);
        return own.getBlock() instanceof FallingBlock ? own : Blocks.GRAVEL.defaultBlockState();
    }

    /** Thin snow on a floor's snow, in low drifts. */
    private static void drift(WorldGenLevel level, Perlin patches, BlockPos p) {
        int layers = (int) Math.floor(1.4 + 3.4 * UpperShapes.K2 * patches.noise2(p.getX() / 4.6 - 25, p.getZ() / 4.6));
        BlockPos up = p.above();
        if (layers > 0 && level.getBlockState(up).isAir())
            level.setBlock(up, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.min(4, layers)), Block.UPDATE_CLIENTS);
    }

    /** The rock over or under a block of loose ground. */
    static BlockState rock(WorldGenLevel level, BlockPos p) {
        for (int k = 1; k <= 8; k++)
            for (int side = 1; side >= -1; side -= 2) {
                BlockState s = level.getBlockState(p.above(k * side));
                if (s.is(BlockTags.BASE_STONE_OVERWORLD)) return s;
            }
        return Blocks.STONE.defaultBlockState();
    }

    /** The rocks that have come down off a hollow's sides, half sunk at their foot and a little way before it: one at most in each cell. */
    private static boolean boulders(FeaturePlaceContext<Config> ctx, UpperShapes sh, SurfaceOracle land, int x0, int z0) {
        WorldGenLevel level = ctx.level();
        boolean any = false;
        for (int cx = Math.floorDiv(x0, CELL); cx * CELL < x0 + 16; cx++) {
            for (int cz = Math.floorDiv(z0, CELL); cz * CELL < z0 + 16; cz++) {
                long k = Hashing.mix(level.getSeed(), 0xB0C5, cx, cz);
                int x = cx * CELL + (int) (CELL * Hashing.unit(k)), z = cz * CELL + (int) (CELL * Hashing.unit(Hashing.mix(k, 1, 0, 0)));
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                CliffCaves.At at = sh.cliffAt(x, z);
                if (at == null) continue;
                // never in the way of someone walking in, nor on a side too steep for it to lie on
                if (at.in() < -13 || at.in() > at.brow() || at.sheer() > 0.4 || at.out() > 5 || Math.abs(at.side()) < 0.5 * at.wide() + 1.5) continue;
                Style style = ctx.config().of(land, at, x, z);
                if (style == null || style.boulder().isEmpty()) continue;
                if (Hashing.unit(Hashing.mix(k, 2, 0, 0)) >= style.boulders() * (at.talus() > 0.3 ? 1 : 0.5)) continue;
                any |= BoulderFeature.lay(level, RandomSource.create(k), style.boulder().get(), LandBlocks.ground(level, x, z).above(), true);
            }
        }
        return any;
    }
}
