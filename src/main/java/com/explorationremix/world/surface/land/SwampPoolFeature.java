package com.explorationremix.world.surface.land;

import com.explorationremix.block.CypressKneeBlock;
import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.surface.tree.TreeBuilderFeature;
import com.explorationremix.world.surface.tree.TreeConfig;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.SwampPools;
import com.explorationremix.world.terrain.UpperShapes;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.levelgen.feature.ConfiguredFeature;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * {@code esoterra_depths:swamp_pools} (0.45.9, Taran: "Can you build all three of those cave entrance ideas please?"): what the
 * swamps' ways into the caves ({@link SwampPools}) are dressed with, by land. One run a chunk, after the land's own ground:
 * <ul>
 *     <li>Mud and moss on the <b>bank</b>, mossy rocks at the water's edge on one side of a pool, and the knees of cypresses.</li>
 *     <li>The <b>shaft</b>: mud, clay and moss on its ledges, moss and roots in its walls, seagrass where light still reaches, and
 *     glow lichen that grows thicker the deeper it is, so from the edge of the water a glimmer shows where the way goes on.</li>
 *     <li>Over about half of the pools a <b>tree</b> raised on arching roots ({@link TreeBuilderFeature#raise}), whose roots go on
 *     from the bank down the shaft to the passage at its foot.</li>
 * </ul>
 * The first two shape a chunk's own columns only and read the shapes and seeded noise, so a pool is the same whichever of its
 * chunks is made first; the tree is planted from the chunk its pool's middle lies in.
 */
public final class SwampPoolFeature extends Feature<SwampPoolFeature.Config> {
    /** At most one rock and one knee in each cell this wide. */
    private static final int CELL = 3;

    /**
     * The pools of some lands. {@code trees}: the kinds that stand over them, one drawn for each; {@code bank}: the wet ground at
     * their edge; {@code bed}: what lies on their ledges; {@code wall}: what grows in their walls, over a share {@code walled} of them;
     * {@code roots}: what the walls show under a tree; {@code knee}: the knees of the trees round them.
     */
    public record Style(HolderSet<Biome> biomes, List<Holder<ConfiguredFeature<?, ?>>> trees, BlockStateProvider bank, BlockStateProvider bed,
                        BlockStateProvider wall, float walled, BlockStateProvider roots, Optional<BoulderFeature.Config> boulder, float boulders,
                        Optional<BlockStateProvider> knee) {
        public static final Codec<Style> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Style::biomes),
                ConfiguredFeature.CODEC.listOf().fieldOf("trees").forGetter(Style::trees),
                BlockStateProvider.CODEC.fieldOf("bank").forGetter(Style::bank),
                BlockStateProvider.CODEC.fieldOf("bed").forGetter(Style::bed),
                BlockStateProvider.CODEC.fieldOf("wall").forGetter(Style::wall),
                Codec.floatRange(0, 1).fieldOf("walled").forGetter(Style::walled),
                BlockStateProvider.CODEC.fieldOf("roots").forGetter(Style::roots),
                BoulderFeature.Config.CODEC.optionalFieldOf("boulder").forGetter(Style::boulder),
                Codec.floatRange(0, 1).optionalFieldOf("boulders", 0F).forGetter(Style::boulders),
                BlockStateProvider.CODEC.optionalFieldOf("knee").forGetter(Style::knee)
        ).apply(i, Style::new));
    }

    public record Config(List<Style> lands) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Style.CODEC.listOf().fieldOf("lands").forGetter(Config::lands)
        ).apply(i, Config::new));

        /** The style of a pool: its middle's land's. */
        Style of(SurfaceOracle land, SwampPools.At at) {
            Holder<Biome> b = land.biome((int) Math.floor(at.x()), (int) Math.floor(at.z()));
            for (Style s : lands) if (s.biomes().contains(b)) return s;
            return null;
        }
    }

    public SwampPoolFeature() { super(Config.CODEC); }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        WorldGenLevel level = ctx.level();
        UpperShapes sh = CaveMouths.shapes(level);
        SurfaceOracle land = DeepWorld.oracle();
        if (sh == null || land == null) return false;
        int x0 = ctx.origin().getX() & ~15, z0 = ctx.origin().getZ() & ~15;
        if (!sh.poolsIn(x0, z0)) return false;
        RandomSource r = ctx.random();
        Perlin patches = LandBlocks.noise(level.getSeed(), 72);
        boolean any = false;
        for (int x = x0; x < x0 + 16; x++) {
            for (int z = z0; z < z0 + 16; z++) {
                for (SwampPools.At at = sh.poolAt(x, z); at != null; at = at.next()) {
                    Style style = ctx.config().of(land, at);
                    if (style == null) continue;
                    any |= bank(level, r, style, patches, at, x, z);
                    any |= shaft(level, r, style, patches, at, x, z);
                }
            }
        }
        any |= stones(ctx, sh, land, x0, z0);
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++)
                for (SwampPools.At at = sh.poolAt(x, z); at != null; at = at.next())
                    if (at.rooted() && (int) Math.floor(at.x()) == x && (int) Math.floor(at.z()) == z) any |= tree(level, ctx.config().of(land, at), at);
        return any;
    }

    /** The ground a pool may be dressed in: the land's own, never wood, ores or what someone built. */
    private static boolean natural(BlockState s) {
        return CliffCaveFeature.natural(s) || s.is(Blocks.MUD) || s.is(Blocks.CLAY) || s.is(Blocks.SAND);
    }

    private static boolean water(WorldGenLevel level, BlockPos p) { return level.getFluidState(p).isSourceOfType(Fluids.WATER); }

    /** Seeded patches some {@code size} blocks wide, 0 to 1. */
    private static double patch(Perlin n, double x, double y, double z, double size) { return 0.5 + 0.5 * UpperShapes.K3 * n.noise3(x / size, y / size, z / size); }

    // ================================================================================================ the bank and the shaft

    /** Mud and moss at the water's edge, in patches that thin out over a few blocks. */
    private static boolean bank(WorldGenLevel level, RandomSource r, Style style, Perlin patches, SwampPools.At at, int x, int z) {
        if (at.out() < 0.2 || at.out() > 4.5) return false;
        BlockPos top = LandBlocks.ground(level, x, z);
        for (int k = 0; k < 4 && water(level, top); k++) top = top.below();
        if (!natural(level.getBlockState(top)) || patch(patches, x, 0, z, 3.4) + 0.2 * (r.nextDouble() - 0.5) > 0.86 - 0.19 * at.out()) return false;
        level.setBlock(top, style.bank().getState(r, top), Block.UPDATE_CLIENTS);
        LandBlocks.checkPlants(level, top);
        return true;
    }

    /** The shaft and the passage at a column: what lies on the ledges, what grows in the walls, and the lichen in the water. */
    private static boolean shaft(WorldGenLevel level, RandomSource r, Style style, Perlin patches, SwampPools.At at, int x, int z) {
        boolean any = false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(), q = new BlockPos.MutableBlockPos();
        int water = at.water();
        double deep = water - at.floor();
        for (int y = at.base() - 1; y <= water; y++) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            double depth = water - y;
            if (at.wet(y)) {
                if (!s.is(Blocks.WATER)) continue;
                if (depth > 5 && patch(patches, x + 40, y, z, 4.5) > 0.42 && r.nextDouble() < 0.02 + 0.15 * (depth - 5) / (deep - 5)) any |= lichen(level, r, p.immutable());
                else if (depth > 0 && depth < 13 && r.nextDouble() < 0.3 - 0.02 * depth && soft(level.getBlockState(q.setWithOffset(p, Direction.DOWN))))
                    any |= level.setBlock(p, Blocks.SEAGRASS.defaultBlockState(), Block.UPDATE_CLIENTS);
                continue;
            }
            if (!natural(s)) continue;
            boolean ledge = at.wet(y + 1), side = false;
            for (Direction d : Direction.Plane.HORIZONTAL) side |= at.out() < 4 && water(level, q.setWithOffset(p, d));
            if (!ledge && !side) continue;
            double v = patch(patches, x, y, z, 3.8), further = Math.min(1, depth / deep);
            BlockState to = null;
            if (ledge) {
                if (v < 0.75 - 0.3 * further) to = style.bed().getState(r, p);
            } else if (depth > 0) {
                if (at.rooted() && depth < 9 && patch(patches, x, y / 2.0, z + 70, 3) < 0.62 - 0.05 * depth) to = style.roots().getState(r, p);
                else if (v < style.walled() * (1 - 0.5 * further)) to = style.wall().getState(r, p);
            }
            // nothing that would fall over open water
            if (to == null || to.getBlock() instanceof FallingBlock && level.getBlockState(q.setWithOffset(p, Direction.DOWN)).is(Blocks.WATER)) continue;
            level.setBlock(p, to, Block.UPDATE_CLIENTS);
            any = true;
        }
        return any;
    }

    /** Ground that seagrass takes root in. */
    private static boolean soft(BlockState s) { return s.is(Blocks.MUD) || s.is(Blocks.CLAY) || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.GRAVEL) || LandBlocks.soil(s); }

    /** Glow lichen on the rock beside a block of water, or over it. */
    private static boolean lichen(WorldGenLevel level, RandomSource r, BlockPos p) {
        BlockState s = Blocks.GLOW_LICHEN.defaultBlockState().setValue(BlockStateProperties.WATERLOGGED, true);
        boolean any = false;
        for (Direction d : Direction.values()) {
            BlockPos at = p.relative(d);
            if (d == Direction.DOWN && r.nextInt(3) > 0 || !level.getBlockState(at).isFaceSturdy(level, at, d.getOpposite())) continue;
            s = s.setValue(MultifaceBlock.getFaceProperty(d), true);
            any = true;
        }
        return any && level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    // ================================================================================================ the rocks and the knees

    /** The rocks at a pool's edge, most of them on one side of it, and the knees that stand in its shallows: one at most in each cell. */
    private static boolean stones(FeaturePlaceContext<Config> ctx, UpperShapes sh, SurfaceOracle land, int x0, int z0) {
        WorldGenLevel level = ctx.level();
        boolean any = false;
        for (int cx = Math.floorDiv(x0, CELL); cx * CELL < x0 + 16; cx++) {
            for (int cz = Math.floorDiv(z0, CELL); cz * CELL < z0 + 16; cz++) {
                long k = Hashing.mix(level.getSeed(), 0x5A7D, cx, cz);
                int x = cx * CELL + (int) (CELL * Hashing.unit(k)), z = cz * CELL + (int) (CELL * Hashing.unit(Hashing.mix(k, 1, 0, 0)));
                if (x < x0 || x >= x0 + 16 || z < z0 || z >= z0 + 16) continue;
                SwampPools.At at = sh.poolAt(x, z);
                if (at == null || at.out() < -1.5 || at.out() > 5) continue;
                Style style = ctx.config().of(land, at);
                if (style == null) continue;
                double toward = Math.cos(Math.atan2(z - at.z(), x - at.x()) - 2 * Math.PI * at.trait(40)), draw = Hashing.unit(Hashing.mix(k, 2, 0, 0));
                BlockPos bed = LandBlocks.ground(level, x, z);
                int depth = 0;
                while (depth < 5 && water(level, bed)) {
                    bed = bed.below();
                    depth++;
                }
                if (style.boulder().isPresent() && at.out() > -0.3 && at.out() < 2.6 && depth < 3 && draw < style.boulders() * (0.35 + Math.max(0, 1.3 * toward)))
                    any |= BoulderFeature.lay(level, RandomSource.create(k), style.boulder().get(), bed.above(1 + depth / 2));
                else if (style.knee().isPresent() && depth < 4 && draw > 0.74) any |= knee(level, RandomSource.create(k), style.knee().get(), bed.above(), depth + 1);
            }
        }
        return any;
    }

    /** One knee of a cypress on its bed, {@code high} blocks tall or a block taller. */
    private static boolean knee(WorldGenLevel level, RandomSource r, BlockStateProvider knee, BlockPos foot, int high) {
        if (!soft(level.getBlockState(foot.below()))) return false;
        high += r.nextInt(3) == 0 ? 1 : 0;
        for (int k = 0; k < high; k++) {
            BlockPos p = foot.above(k);
            if (!LandBlocks.open(level.getBlockState(p)) && !level.getBlockState(p).is(Blocks.WATER) && !level.getBlockState(p).is(Blocks.SEAGRASS)) return false;
            for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(p.relative(d)).getBlock() instanceof CypressKneeBlock) return false;
        }
        for (int k = 0; k < high; k++) {
            BlockPos p = foot.above(k);
            BlockState s = knee.getState(r, p);
            if (s.hasProperty(CypressKneeBlock.PART)) s = s.setValue(CypressKneeBlock.PART, CypressKneeBlock.Part.of(k > 0, k < high - 1));
            if (s.hasProperty(BlockStateProperties.WATERLOGGED)) s = s.setValue(BlockStateProperties.WATERLOGGED, water(level, p));
            level.setBlock(p, s, Block.UPDATE_CLIENTS);
        }
        return true;
    }

    // ================================================================================================ the tree

    /** The tree over a pool, and two of its roots on down the shaft. */
    private static boolean tree(WorldGenLevel level, Style style, SwampPools.At at) {
        if (style == null || style.trees().isEmpty()) return false;
        ConfiguredFeature<?, ?> kind = style.trees().get((int) (style.trees().size() * at.trait(41))).value();
        if (!(kind.config() instanceof TreeConfig tree)) return false;
        RandomSource r = RandomSource.create(Double.doubleToLongBits(at.trait(42)) ^ level.getSeed());
        List<BlockPos> feet = new ArrayList<>();
        for (int[] f : at.feet()) {
            BlockPos p = LandBlocks.ground(level, f[0], f[1]);
            for (int k = 0; k < 6 && water(level, p); k++) p = p.below();
            feet.add(p);
        }
        BlockPos o = new BlockPos((int) Math.floor(at.x()), at.water() + 5 + (int) (2.99 * at.trait(43)), (int) Math.floor(at.z()));
        if (!TreeBuilderFeature.raise(level, r, tree, o, feet)) return false;
        int first = (int) (feet.size() * at.trait(44));
        for (int k = 0; k < 2; k++) taproot(level, r, tree, at, feet.get((first + k * (feet.size() / 2)) % feet.size()), k == 0 ? 1 : -1);
        return true;
    }

    /**
     * One root from where it came down on the bank over the edge and down the shaft, along its wall and round it, to one side
     * ({@code hand}) of where the passage begins.
     */
    private static void taproot(WorldGenLevel level, RandomSource r, TreeConfig tree, SwampPools.At at, BlockPos from, int hand) {
        BlockStateProvider bark = tree.bark().orElse(tree.trunk());
        double a = Math.atan2(from.getZ() + 0.5 - at.z(), from.getX() + 0.5 - at.x()), end = Math.atan2(at.inZ(), at.inX()) + hand * 0.95;
        double turn = Math.IEEEremainder(end - a, 2 * Math.PI);
        int foot = (int) Math.ceil(at.floor()) + 1;
        BlockPos last = from;
        for (int y = at.water(); y >= foot; y--) {
            double t = (at.water() - y) / (double) Math.max(1, at.water() - foot), th = a + turn * t * t * (3 - 2 * t), c = Math.cos(th), s = Math.sin(th);
            BlockPos wall = null;
            for (double d = 0; d < 16; d += 0.5) {
                BlockPos q = BlockPos.containing(at.midX(y) + d * c, y, at.midZ(y) + d * s);
                if (!water(level, q)) break;
                wall = q;
            }
            if (wall == null) return;
            while (!last.equals(wall)) {
                int dx = Integer.signum(wall.getX() - last.getX()), dy = Integer.signum(wall.getY() - last.getY()), dz = Integer.signum(wall.getZ() - last.getZ());
                Direction d = dx != 0 && (dz == 0 || Math.abs(wall.getX() - last.getX()) >= Math.abs(wall.getZ() - last.getZ())) ? (dx > 0 ? Direction.EAST : Direction.WEST)
                        : dz != 0 ? (dz > 0 ? Direction.SOUTH : Direction.NORTH) : dy > 0 ? Direction.UP : Direction.DOWN;
                last = last.relative(d);
                BlockState here = level.getBlockState(last), b = bark.getState(r, last);
                if (!natural(here) && !water(level, last) && !LandBlocks.open(here)) continue;
                level.setBlock(last, b.hasProperty(RotatedPillarBlock.AXIS) ? b.setValue(RotatedPillarBlock.AXIS, d.getAxis()) : b, Block.UPDATE_CLIENTS);
            }
        }
    }
}
