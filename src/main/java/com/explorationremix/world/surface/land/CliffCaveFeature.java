package com.explorationremix.world.surface.land;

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
 * caves in the mountains' cliffs ({@link CliffCaves}) are made of, by land. One run a chunk over the chunk's own columns, after
 * the land's own ground:
 * <ul>
 *     <li><b>Scree</b>: loose rock in patches, fine at the top of a fan and coarse at its toe, as it comes to rest; earth, grass
 *     or snow has settled in some of it, and boulders lie at its foot.</li>
 *     <li><b>Ice</b> down the walls and under the roof of an ice cave, blue in the heart of its thickest flows, and snow blown in
 *     over its floor ({@link CliffCaves#skin}).</li>
 *     <li>The <b>floor</b> of a cave without ice, worn to gravel, earth or moss in patches as far in as the weather comes.</li>
 *     <li>The land's <b>rock</b> instead of turf and earth further in: under high mountains the game takes even a cave's floor for
 *     the ground, and lays grass on it.</li>
 * </ul>
 * What hangs from its brow and grows on its floor comes with the plants of the other ways in ({@link CaveRimPlantsFeature}). All
 * of it reads the shapes and seeded noise, so a cave is the same whichever of its chunks is made first.
 */
public final class CliffCaveFeature extends Feature<CliffCaveFeature.Config> {
    /** At most one boulder in each cell this wide. */
    private static final int CELL = 5;
    /** How deep the loose rock of a fan is dressed under its top; how far under the land's top a cave's soil is no longer the land's. */
    private static final int SCREE = 4, ROOF = 3;

    /**
     * The caves of some lands. {@code scree}: the loose rock, from the finest to the coarsest; {@code settled}: what has settled in
     * it, over a share {@code settles} of it; {@code floor}: what a floor without ice is worn to, over a share {@code floored}.
     */
    public record Style(HolderSet<Biome> biomes, List<BlockState> scree, Optional<BlockStateProvider> settled, float settles,
                        Optional<BoulderFeature.Config> boulder, float boulders, Optional<BlockStateProvider> floor, float floored) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                BlockState.CODEC.listOf().fieldOf("scree").forGetter(Style::scree),
                BlockStateProvider.CODEC.optionalFieldOf("settled").forGetter(Style::settled),
                Codec.floatRange(0, 1).optionalFieldOf("settles", 0F).forGetter(Style::settles),
                BoulderFeature.Config.CODEC.optionalFieldOf("boulder").forGetter(Style::boulder),
                Codec.floatRange(0, 1).optionalFieldOf("boulders", 0F).forGetter(Style::boulders),
                BlockStateProvider.CODEC.optionalFieldOf("floor").forGetter(Style::floor),
                Codec.floatRange(0, 1).optionalFieldOf("floored", 0F).forGetter(Style::floored)
        ).apply(i, Style::new));
    }

    public record Config(List<Style> lands) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands)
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
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                CliffCaves.At first = sh.cliffAt(x, z);
                if (first == null) continue;
                Style style = ctx.config().of(land, first, x, z);
                if (style == null) continue;
                for (CliffCaves.At at = first; at != null; at = at.next()) {
                    any |= scree(level, r, style, patches, at, x, z);
                    any |= walls(level, r, style, patches, sh, at, x, z);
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

    /** The loose rock of a fan where it lies bare, a few blocks deep. */
    private static boolean scree(WorldGenLevel level, RandomSource r, Style style, Perlin patches, CliffCaves.At at, int x, int z) {
        if (!(at.scree() == at.scree()) || style.scree().isEmpty()) return false;
        BlockPos top = new BlockPos(x, (int) Math.ceil(at.scree() - 0.5) - 1, z);
        // (the land may stand a little over it, or be worn a little under it)
        for (int k = 0; k < 2 && !open(level, top.above()); k++) top = top.above();
        for (int k = 0; k < 2 && open(level, top); k++) top = top.below();
        if (!open(level, top.above()) || !natural(level.getBlockState(top))) return false;
        double patch = 0.5 + 0.62 * UpperShapes.K2 * patches.noise2(x / 4.2, z / 4.2);
        double settled = 0.5 + 0.5 * UpperShapes.K2 * patches.noise2(x / 5.6 + 40, z / 5.6 - 40);
        boolean any = false;
        for (int k = 0; k < SCREE; k++) {
            BlockPos q = top.below(k);
            if (!natural(level.getBlockState(q))) break;
            BlockState s;
            if (k == 0 && style.settled().isPresent() && settled + 0.12 * (r.nextDouble() - 0.5) < style.settles()) s = style.settled().get().getState(r, q);
            else {
                double v = patch + 0.34 * (r.nextDouble() - 0.5) + 0.4 * (at.down() - 0.45);
                s = style.scree().get((int) Math.max(0, Math.min(style.scree().size() - 1, v * style.scree().size())));
                // gravel only where it lies on something
                if (s.getBlock() instanceof FallingBlock && open(level, q.below())) s = style.scree().get(style.scree().size() - 1);
            }
            level.setBlock(q, s, Block.UPDATE_CLIENTS);
            any = true;
        }
        if (any) LandBlocks.checkPlants(level, top);
        return any;
    }

    /** The cave's walls, roof and floor at a column: ice and snow where the cold reaches, worn ground where it does not. */
    private static boolean walls(WorldGenLevel level, RandomSource r, Style style, Perlin patches, UpperShapes sh, CliffCaves.At at, int x, int z) {
        CliffCaves caves = sh.cliffs();
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        // the lowest the land's own turf lies: under a roof, past the light of a warm land
        int turf = at.in() < (at.cold() ? 0 : at.brow() + 2) ? Integer.MIN_VALUE : LandBlocks.ground(level, x, z).getY() - ROOF;
        for (int y = at.bottom(); y <= at.top(); y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (!natural(s)) continue;
            if (y < turf && (LandBlocks.soil(s) || s.getBlock() instanceof FallingBlock)) {
                level.setBlock(p, s = rock(level, p), Block.UPDATE_CLIENTS);
                any = true;
            }
            boolean up = open(level, q.setWithOffset(p, Direction.UP)), edge = up, under = open(level, q.setWithOffset(p, Direction.DOWN));
            for (Direction d : Direction.Plane.HORIZONTAL) edge = edge || open(level, q.setWithOffset(p, d));
            if (!edge && !under || caves.dist(at, x, y, z) > 2.2) continue;
            int skin = caves.skin(at, x, y, z, up);
            BlockState to = skin == CliffCaves.ICE ? Blocks.PACKED_ICE.defaultBlockState() : skin == CliffCaves.BLUE_ICE ? Blocks.BLUE_ICE.defaultBlockState()
                    : skin == CliffCaves.SNOW ? Blocks.SNOW_BLOCK.defaultBlockState() : null;
            if (to == null && up) to = floor(r, style, patches, at, p);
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

    /** What the weather has worn a floor without ice to, in patches that thin out inward; null for the bare rock. */
    private static BlockState floor(RandomSource r, Style style, Perlin patches, CliffCaves.At at, BlockPos p) {
        if (style.floor().isEmpty() || at.cold() || at.in() < 0 || p.getY() < at.scree()) return null;
        double worn = style.floored() * Math.min(1, 1.6 - (at.in() - at.brow()) / 14);
        double v = 0.5 + 0.5 * UpperShapes.K2 * (patches.noise2(p.getX() / 5.0 + 15, p.getZ() / 5.0) + 0.4 * patches.noise2(p.getX() / 2.1, p.getZ() / 2.1 + 15));
        return v < worn ? style.floor().get().getState(r, p) : null;
    }

    /** Thin snow on a floor's snow, in low drifts. */
    private static void drift(WorldGenLevel level, Perlin patches, BlockPos p) {
        int layers = (int) Math.floor(1.4 + 3.4 * UpperShapes.K2 * patches.noise2(p.getX() / 4.6 - 25, p.getZ() / 4.6));
        BlockPos up = p.above();
        if (layers > 0 && level.getBlockState(up).isAir())
            level.setBlock(up, Blocks.SNOW.defaultBlockState().setValue(SnowLayerBlock.LAYERS, Math.min(4, layers)), Block.UPDATE_CLIENTS);
    }

    /** The rock over or under a block of loose ground. */
    private static BlockState rock(WorldGenLevel level, BlockPos p) {
        for (int k = 1; k <= 8; k++)
            for (int side = 1; side >= -1; side -= 2) {
                BlockState s = level.getBlockState(p.above(k * side));
                if (s.is(BlockTags.BASE_STONE_OVERWORLD)) return s;
            }
        return Blocks.STONE.defaultBlockState();
    }

    /** The rocks at the foot of the scree and beside the way in: one at most in each cell. */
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
                // the toe of a fan, or the ground before the mouth, but never in the way of someone walking in
                boolean toe = at.scree() == at.scree() && at.down() > 0.45, before = at.in() < 0 && at.in() > -14 && Math.abs(at.side()) < at.wide() + 6;
                if (!toe && !before || Math.abs(at.side()) < 0.45 * at.wide() + 1.5) continue;
                Style style = ctx.config().of(land, at, x, z);
                if (style == null || style.boulder().isEmpty()) continue;
                if (Hashing.unit(Hashing.mix(k, 2, 0, 0)) >= style.boulders() * (toe ? 1 : 0.6)) continue;
                any |= BoulderFeature.lay(level, RandomSource.create(k), style.boulder().get(), LandBlocks.ground(level, x, z).above());
            }
        }
        return any;
    }
}
