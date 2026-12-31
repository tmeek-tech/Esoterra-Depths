package com.explorationremix.world.surface.land;

import com.explorationremix.world.DeepWorld;
import com.explorationremix.world.gen.SurfaceOracle;
import com.explorationremix.world.structure.BuiltLand;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import javax.annotation.Nullable;
import java.util.List;

/**
 * {@code esoterra_depths:blown_sand} (0.50.8): how the wind has laid the dry lands' sand ({@link BlownSand}). One run a chunk over its own columns, after
 * the ground has its shape and before anything grows:
 * <ul>
 *     <li>where the ground is sand it climbs to the next ledge in a slope and not in a step;</li>
 *     <li>over the badlands' bare rock lie sheets of red sand, thin on the flats, deeper in the hollows and under the cliffs, with the red rock swept
 *     bare between them. Round a city that is buried in red sand (another mod's, {@link BuiltLand}) it lies nearly everywhere, less and less
 *     over a hundred blocks from its walls.</li>
 * </ul>
 * Whole blocks are laid here and now; what is left over in thin layers comes last of all ({@link FineSand}).
 */
public final class BlownSandFeature extends Feature<BlownSandFeature.Config> implements LaysGround<BlownSandFeature.Config> {
    /**
     * @param slopes the lands whose sand lies in slopes
     * @param sheets the lands whose bare rock red sand blows over
     */
    public record Config(HolderSet<Biome> slopes, HolderSet<Biome> sheets) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("slopes").forGetter(Config::slopes),
                Biome.LIST_CODEC.fieldOf("sheets").forGetter(Config::sheets)
        ).apply(i, Config::new));
    }

    public BlownSandFeature() { super(Config.CODEC); }

    private static final int M = BlownSand.REACH, W = 16 + 2 * M;
    /** The lattice on which the share of the red lands round a column is read: every 8 blocks, three points out from the chunk on every side. */
    private static final int STEP = 8, OUT = 3, LAT = 2 + 2 * OUT + 1;

    private static volatile BlownSand blown;

    private static BlownSand blown(long seed) {
        BlownSand b = blown;
        if (b == null || b.seed != seed) blown = b = new BlownSand(seed);
        return b;
    }

    @Override
    public BlockState laid(Config config, Holder<Biome> biome, BlockState top, Column at) {
        if (!top.is(BlockTags.TERRACOTTA) || !config.sheets().contains(biome)) return top;
        double hollow = 0;
        for (int far = 3; far <= 6; far += 3)
            for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) if ((dx | dz) != 0) hollow += BlownSand.near(at.round().over(dx * far, dz * far)) / 16;
        return BlownSand.over(blown(at.seed()).sheet(at.x(), at.z()), 0.3, hollow) > 0.12 ? Blocks.RED_SAND.defaultBlockState() : top;
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        SurfaceOracle oracle = DeepWorld.subBiomeOracle();
        if (oracle == null || !oracle.isSourceOf(ctx.chunkGenerator().getBiomeSource())) return false;
        WorldGenLevel level = ctx.level();
        Config config = ctx.config();
        ChunkPos chunk = new ChunkPos(ctx.origin());
        int x0 = chunk.getMinBlockX(), z0 = chunk.getMinBlockZ();
        boolean[][] red = new boolean[LAT][LAT];
        boolean reds = false;
        for (int a = 0; a < LAT; a++)
            for (int b = 0; b < LAT; b++) reds |= red[a][b] = config.sheets().contains(oracle.biome(x0 + (a - OUT) * STEP, z0 + (b - OUT) * STEP));
        boolean fine = FineSand.known();
        if (!fine && !reds) return false;
        int[][] h = new int[W][W];
        for (int a = 0; a < W; a++) for (int b = 0; b < W; b++) h[a][b] = LandBlocks.before(level, x0 + a - M, z0 + b - M);
        List<BoundingBox> built = DryGroundFeature.structures(level, x0, z0);
        BuiltLand.Town town = BuiltLand.near(level, x0 - BlownSand.CITY, z0 - BlownSand.CITY, x0 + 15 + BlownSand.CITY, z0 + 15 + BlownSand.CITY);
        FineSand kept = FineSand.of(chunk);
        BlownSand blown = blown(level.getSeed());
        boolean changed = false;
        for (int i = 0; i < 16; i++) {
            for (int j = 0; j < 16; j++) {
                int x = x0 + i, z = z0 + j, a = i + M, b = j + M;
                // a dune has its own already, and where the ground was moved or cut away since it does not lie as the wind found it
                if (kept.deep(x, z) > 0) continue;
                BlockPos top = LandBlocks.ground(level, x, z);
                if (top.getY() != h[a][b] || !level.getFluidState(top).isEmpty()) continue;
                BlockState s = level.getBlockState(top);
                boolean sand = s.is(Blocks.SAND) || s.is(Blocks.RED_SAND), rock = s.is(BlockTags.TERRACOTTA);
                if (!sand && !rock) continue;
                Holder<Biome> land = level.getBiome(top.above());
                boolean sheets = config.sheets().contains(land);
                if (!sheets && !(sand && config.slopes().contains(land))) continue;
                double out = town == null ? Double.MAX_VALUE : town.outside(x, z);
                if (out <= 0 || inside(built, top)) continue;
                double lean = BlownSand.lean(h, a, b), deep = sand ? lean : 0;
                if (sheets && !s.is(Blocks.SAND)) {
                    double sheet = blown.sheet(x, z) + (town == null ? 0 : BlownSand.round(out) * town.sand()) - 1.6 * (1 - DuneField.smooth((share(red, i, j) - 0.42) / 0.43));
                    deep = Math.max(deep, BlownSand.over(sheet, lean, BlownSand.hollow(h, a, b)));
                }
                changed |= lay(level, kept, top, deep, rock, fine);
            }
        }
        return changed;
    }

    private static boolean lay(WorldGenLevel level, FineSand kept, BlockPos top, double deep, boolean rock, boolean fine) {
        // without thin layers what is most of a block is one
        int eighths = fine ? (int) Math.floor(deep * 8) : 8 * (int) Math.floor(deep + 0.35);
        if (eighths <= 0) return false;
        int whole = eighths >> 3;
        if (whole > 0) {
            int done = DryGroundFeature.raise(level, top, whole, Blocks.RED_SAND.defaultBlockState());
            if (done == whole) kept.lay(top.above(done), eighths & 7, false);
            return done > 0;
        }
        kept.lay(top, eighths, rock);
        // under more than a dusting the ground is sand too, for what grows there
        if (!rock || eighths < 3 || level.getBlockState(top.below()).isAir()) return false;
        return level.setBlock(top, Blocks.RED_SAND.defaultBlockState(), Block.UPDATE_CLIENTS);
    }

    /** Whether a structure takes up a place, or will: what it stands on is its own business. */
    private static boolean inside(List<BoundingBox> built, BlockPos top) {
        for (BoundingBox b : built)
            if (top.getX() >= b.minX() - 1 && top.getX() <= b.maxX() + 1 && top.getZ() >= b.minZ() - 1 && top.getZ() <= b.maxZ() + 1 && top.getY() + 1 >= b.minY() - 1 && top.getY() <= b.maxY()) return true;
        return false;
    }

    /** How much of the land within 22 blocks of a column is red. */
    private static double share(boolean[][] red, int i, int j) {
        double sum = 0, hit = 0;
        for (int a = 0; a < LAT; a++) {
            for (int b = 0; b < LAT; b++) {
                double d = Math.hypot((a - OUT) * STEP - i, (b - OUT) * STEP - j);
                if (d > 22) continue;
                double w = 1 - d / 24;
                sum += w;
                if (red[a][b]) hit += w;
            }
        }
        return hit / sum;
    }
}
