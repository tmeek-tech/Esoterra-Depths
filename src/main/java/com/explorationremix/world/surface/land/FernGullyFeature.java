package com.explorationremix.world.surface.land;

import com.explorationremix.world.compat.TerrainSlabsCompat;
import com.explorationremix.world.gen.DeepMaterials;
import com.explorationremix.world.terrain.Perlin;
import com.explorationremix.world.terrain.Rock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * {@code esoterra_depths:fern_gullies} (biome overhaul, Phase 5, 0.44.0): the Fern Gullies' ground and water, a run a
 * chunk for each. The first shapes the ground to {@link GullyField}: the hills heaved up, the ravines cut through them,
 * their faces dressed in moss and wet stone. The second, once Terrain Slabs has laid its slabs, fills the streams, lets
 * them fall from reach to reach, sends threads of water down the walls and hangs vines from the ledges. It shapes the
 * chunk's own columns only, and asks the field, not the world, about its neighbours', so no stream has an open side.
 */
public final class FernGullyFeature extends Feature<FernGullyFeature.Config> {
    public enum Stage implements StringRepresentable {
        GROUND, WATER;

        @Override
        public String getSerializedName() { return name().toLowerCase(Locale.ROOT); }
    }

    public record Config(HolderSet<Biome> biomes, Stage stage) implements FeatureConfiguration {
        static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Biome.LIST_CODEC.fieldOf("biomes").forGetter(Config::biomes),
                StringRepresentable.fromEnum(Stage::values).fieldOf("stage").forGetter(Config::stage)
        ).apply(i, Config::new));
    }

    public FernGullyFeature() { super(Config.CODEC); }

    /** The world's noise fields the streams follow (their salts), for {@link GullyFilter} too. */
    static GullyField.Stream stream(long seed, double x, double z, double reach) {
        return GullyField.nearest(LandBlocks.noise(seed, 32), LandBlocks.noise(seed, 33), x, z, reach);
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        LandChunk land = LandChunk.of(ctx, ctx.config().biomes());
        if (land == null) return false;
        Work w = new Work(land, ctx.random());
        return ctx.config().stage() == Stage.GROUND ? w.shape() : w.water();
    }

    /** The chunk's columns and one more on every side. */
    private static final int W = 18;
    private static final Direction[] SIDES = {Direction.NORTH, Direction.SOUTH, Direction.WEST, Direction.EAST};

    private static final class Work {
        final LandChunk land;
        final WorldGenLevel level;
        final RandomSource random;
        final Perlin skin;
        final GullyField.Column[][] at = new GullyField.Column[W][W];
        /** Each column's top block as the world has it, and as it will be. */
        final int[][] was = new int[W][W], top = new int[W][W];
        final boolean[][] wet = new boolean[W][W];

        Work(LandChunk land, RandomSource random) {
            this.land = land;
            this.level = land.level;
            this.random = random;
            skin = LandBlocks.noise(land.seed, 36);
            GullyField field = new GullyField(LandBlocks.noise(land.seed, 32), LandBlocks.noise(land.seed, 33), LandBlocks.noise(land.seed, 34),
                    LandBlocks.noise(land.seed, 35), land.sea - 1, land::ground);
            for (int i = 0; i < W; i++) {
                for (int j = 0; j < W; j++) {
                    int x = x(i), z = z(j);
                    // a hillside too steep to hold a stream's far bank keeps its own ground
                    double share = land.share(x, z) * DuneField.smooth((1.55 - land.steepness(x, z)) / 0.6);
                    at[i][j] = field.column(x, z, share);
                    if (share <= 0) at[i][j] = null;
                    BlockPos p = LandBlocks.ground(level, x, z);
                    was[i][j] = p.getY();
                    wet[i][j] = !level.getFluidState(p).isEmpty();
                    top[i][j] = at[i][j] == null || wet[i][j] ? p.getY() : at[i][j].top(p.getY());
                }
            }
        }

        int x(int i) { return land.x0 + i - 1; }

        int z(int j) { return land.z0 + j - 1; }

        void set(int x, int y, int z, BlockState s) { level.setBlock(new BlockPos(x, y, z), s, Block.UPDATE_CLIENTS); }

        void set(int x, int y, int z, Block b) { set(x, y, z, b.defaultBlockState()); }

        BlockState get(int x, int y, int z) { return level.getBlockState(new BlockPos(x, y, z)); }

        /** The lowest ground on a column's four sides. */
        int low(int i, int j) { return Math.min(Math.min(top[i - 1][j], top[i + 1][j]), Math.min(top[i][j - 1], top[i][j + 1])); }

        // ------------------------------------------------------------------------------------------ the ground

        boolean shape() {
            boolean any = false;
            for (int i = 1; i <= 16; i++) for (int j = 1; j <= 16; j++) if (at[i][j] != null && !wet[i][j]) any |= column(i, j);
            return any;
        }

        boolean column(int i, int j) {
            int x = x(i), z = z(j), y = was[i][j], t = top[i][j];
            GullyField.Column c = at[i][j];
            if (y + 40 >= level.getMaxBuildHeight() || !natural(get(x, y, z))) return false;
            boolean carved = c.off() < c.bank() + 1 || t < Math.max(y, Math.round(c.raise()));
            if (t > y) {
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, y + 1, z);
                for (int yy = y + 1; yy <= t; yy++) if (!yields(level.getBlockState(p.setY(yy)))) { t = yy - 1; break; }
                if (t > y && get(x, y, z).is(Blocks.GRASS_BLOCK)) set(x, y, z, Blocks.DIRT);
                for (int yy = y + 1; yy <= t; yy++) {
                    // a trunk the chunk next door grew here stands on in the raised ground
                    if (yy < t && level.getBlockState(p.setY(yy)).is(BlockTags.LOGS)) continue;
                    set(x, yy, z, yy == t ? Blocks.GRASS_BLOCK : yy >= t - 3 ? Blocks.DIRT : Blocks.STONE);
                }
            } else if (t < y) {
                for (int yy = y + 2; yy > t; yy--) {
                    BlockState s = get(x, yy, z);
                    if (!s.isAir() && (yy <= y || gives(s))) set(x, yy, z, Blocks.AIR);
                }
            }
            // whole ground under what was cut, over whatever cave runs there, and behind the water
            if (t != y || carved) {
                int least = c.off() < c.bank() + 2 ? Math.min(t, c.water()) - 3 : t - 1;
                for (int yy = t; yy >= least; yy--) if (hollow(get(x, yy, z))) set(x, yy, z, Blocks.STONE);
            }
            dress(x, z, i, j, t, carved, c);
            LandBlocks.checkPlants(level, new BlockPos(x, Math.max(t, y), z));
            if (t < y) LandBlocks.checkPlants(level, new BlockPos(x, t, z));
            return t != y || carved;
        }

        /** The stream's bed and banks, the ledges' moss, and wet stone where a face would show bare earth. */
        void dress(int x, int z, int i, int j, int t, boolean carved, GullyField.Column c) {
            double grain = skin.noise3(x / 5.5, t / 5.0, z / 5.5);
            if (c.bed()) set(x, t, z, grain > 0.16 ? Blocks.MOSSY_COBBLESTONE : grain > -0.05 ? Blocks.GRAVEL : grain > -0.22 ? Blocks.STONE : Blocks.CLAY);
            else if (carved && c.off() < c.bank()) set(x, t, z, grain > -0.12 ? Blocks.MOSS_BLOCK : Blocks.MOSSY_COBBLESTONE);
            // the ledges: moss low down where the spray reaches, grass more and more toward the rim, bare rock here and there
            else if (carved) {
                double turf = 0.5 * (skin.noise3(x / 9.0 + 90, t / 6.0, z / 9.0) + 1) + (c.off() - c.bank() - 7) / 16;
                set(x, t, z, turf > 0.5 && t - low(i, j) < 6 ? Blocks.GRASS_BLOCK : face(x, t, z, 0.16));
            }
            int low = low(i, j);
            for (int yy = t - 1; yy > low - 1 && yy > t - 40; yy--) {
                BlockState s = get(x, yy, z);
                if (hollow(s)) set(x, yy, z, face(x, yy, z, 0));
                else if (LandBlocks.soil(s) || s.is(Blocks.STONE)) set(x, yy, z, face(x, yy, z, 0));
            }
        }

        /** Moss in sheets over the stone, mossy cobbles along their edges. {@code more} grows the sheets. */
        Block face(int x, int y, int z, double more) {
            double n = skin.noise3(x / 8.0 + 40, y / 5.0, z / 8.0) + more;
            if (n > 0.02) return Blocks.MOSS_BLOCK;
            // the bare rock broken up too: mossy cobbles along the moss, seams of andesite and tuff in the stone
            double seam = skin.noise3(x / 5.0 + 140, y / 2.2, z / 5.0);
            return n > -0.09 || seam > 0.3 ? Blocks.MOSSY_COBBLESTONE : seam < -0.3 ? Blocks.TUFF : seam < -0.12 ? Blocks.ANDESITE : Blocks.STONE;
        }

        // ------------------------------------------------------------------------------------------ the water

        boolean water() {
            boolean any = false;
            for (int i = 1; i <= 16; i++) for (int j = 1; j <= 16; j++) if (bed(i, j)) any |= fill(i, j);
            for (int i = 1; i <= 16; i++) for (int j = 1; j <= 16; j++) if (bed(i, j)) any |= fall(i, j);
            for (int k = 0, sent = 0; k < 14 && sent < 2; k++) if (thread(1 + random.nextInt(16), 1 + random.nextInt(16))) sent++;
            for (int i = 1; i <= 16; i++) for (int j = 1; j <= 16; j++) if (at[i][j] != null && at[i][j].off() < 14) vines(i, j);
            return any;
        }

        boolean bed(int i, int j) { return at[i][j] != null && at[i][j].bed(); }

        /** Whether water stood over the column before the streams, as high as {@code w} or higher. */
        boolean stands(int i, int j, int w) { return wet[i][j] && was[i][j] >= w; }

        boolean fill(int i, int j) {
            int x = x(i), z = z(j), w = at[i][j].water();
            // the sea, where a stream has run out into it: it needs neither water nor a bed and banks of its own
            if (stands(i, j, w)) return false;
            boolean any = false;
            for (int y = w; y >= w - 1; y--) {
                BlockState s = get(x, y, z);
                if (!gives(s) && !s.getFluidState().is(FluidTags.WATER)) break;
                if (hollow(get(x, y - 1, z)) && y == w - 1) set(x, y - 1, z, Blocks.STONE);
                set(x, y, z, Blocks.WATER);
                any = true;
                // a side that something else has opened, a cave or another feature, is walled up again
                for (Direction d : SIDES) {
                    int a = i + d.getStepX(), b = j + d.getStepZ();
                    if (!inside(a, b) || bed(a, b) || at[a][b] == null || at[a][b].water() < w || stands(a, b, w)) continue;
                    if (hollow(get(x(a), y, z(b)))) set(x(a), y, z(b), Blocks.MOSS_BLOCK);
                }
            }
            // a stone standing in the stream here and there
            if (any && random.nextInt(26) == 0) set(x, w, z, Blocks.MOSSY_COBBLESTONE);
            return any;
        }

        /** Water falling into a column from a higher reach beside it. */
        boolean fall(int i, int j) {
            int x = x(i), z = z(j), w = at[i][j].water(), from = w;
            for (Direction d : SIDES) if (bed(i + d.getStepX(), j + d.getStepZ())) from = Math.max(from, at[i + d.getStepX()][j + d.getStepZ()].water());
            if (from == w) return false;
            return pour(x, z, from, w);
        }

        /** A column of falling water, its lip fed from the side: down to the block over {@code foot}. */
        boolean pour(int x, int z, int from, int foot) {
            BlockState falling = Fluids.WATER.getFlowing(8, true).createLegacyBlock();
            for (int y = from; y > foot; y--) {
                if (!gives(get(x, y, z))) return y < from;
                set(x, y, z, y == from ? Fluids.WATER.getFlowing(7, false).createLegacyBlock() : falling);
            }
            level.scheduleTick(new BlockPos(x, from, z), Fluids.WATER, 0);
            level.scheduleTick(new BlockPos(x, foot + 1, z), Fluids.WATER, 0);
            return true;
        }

        /**
         * A thread of water from a spring high in the wall, down its ledges into the stream: the way the ground falls
         * from the spring, all of it in this chunk, or none.
         */
        boolean thread(int i, int j) {
            GullyField.Column c = at[i][j];
            if (c == null || c.bed() || c.off() < c.bank() + 1 || c.off() > c.bank() + 8) return false;
            int y = solid(i, j);
            if (y < c.water() + 6 || !LandBlocks.earth(get(x(i), y, z(j)))) return false;
            int open = 0;
            for (Direction d : SIDES) if (inside(i + d.getStepX(), j + d.getStepZ()) && solid(i + d.getStepX(), j + d.getStepZ()) < y) open++;
            if (open != 1) return false;
            List<int[]> way = new ArrayList<>();
            boolean[][] been = new boolean[W][W];
            been[i][j] = true;
            int a = i, b = j, h = y;
            boolean there = false;
            for (int s = 0; s < 10 && !there; s++) {
                int na = 0, nb = 0, best = h + 1;
                for (Direction d : SIDES) {
                    int p = a + d.getStepX(), q = b + d.getStepZ();
                    if (!inside(p, q) || at[p][q] == null || been[p][q]) continue;
                    int g = solid(p, q);
                    if (g < best) {
                        best = g;
                        na = p;
                        nb = q;
                    }
                }
                if (best >= h) return false;
                way.add(new int[]{na, nb, h, best});
                been[na][nb] = true;
                there = bed(na, nb);
                a = na;
                b = nb;
                h = best + 1;
            }
            if (!there) return false;
            set(x(i), y, z(j), Blocks.WATER);
            level.scheduleTick(new BlockPos(x(i), y, z(j)), Fluids.WATER, 0);
            for (int[] s : way) if (!pour(x(s[0]), z(s[1]), s[2], bed(s[0], s[1]) ? at[s[0]][s[1]].water() : s[3])) break;
            return true;
        }

        boolean inside(int i, int j) { return i >= 1 && j >= 1 && i <= 16 && j <= 16; }

        /** The top of the ground as it stands now. */
        int solid(int i, int j) { return LandBlocks.ground(level, x(i), z(j)).getY(); }

        /** Vines hung down a face from its ledge. */
        void vines(int i, int j) {
            if (random.nextFloat() > 0.3F) return;
            int x = x(i), z = z(j), y = solid(i, j);
            Direction d = SIDES[random.nextInt(4)];
            int a = i + d.getStepX(), b = j + d.getStepZ();
            if (!inside(a, b) || y - solid(a, b) < 3) return;
            Direction back = d.getOpposite();
            BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(back), true);
            int length = 2 + random.nextInt(7);
            for (int yy = y; yy > y - length; yy--) {
                BlockPos p = new BlockPos(x(a), yy, z(b));
                if (!level.isEmptyBlock(p)) return;
                if (!VineBlock.isAcceptableNeighbour(level, p.relative(back), back) && (yy == y || !level.getBlockState(p.above()).is(Blocks.VINE))) return;
                level.setBlock(p, vine, Block.UPDATE_CLIENTS);
            }
        }
    }

    /**
     * Ground the ravines may shape: earth and rock, and the mossy cobbles and veridium that the land's steep-ground pass
     * lays just before. (Until 0.46.1 those were left as they stood. A chunk whose neighbour had already risen saw a cliff
     * along that border, turned its own first two columns to rock, and then neither raised them nor cut them: a slot two
     * blocks wide and up to 16 deep ran along the chunks' borders, with the walls' ferns hanging in it.)
     */
    static boolean natural(BlockState s) {
        return DryGroundFeature.ground(s) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(DeepMaterials.state(Rock.VERIDIUM).getBlock());
    }

    /** What gives way to raised ground and to water: air, whatever grows, a slab Terrain Slabs laid. */
    private static boolean gives(BlockState s) { return DryGroundFeature.gives(s) || TerrainSlabsCompat.washable(s); }

    /**
     * What rising ground and rock take in: all that gives way, and what the chunk next door had already grown over the
     * border, its trees and the ferns on its walls. (Until 0.46.1 one of those ferns was enough to keep a column down.)
     */
    static boolean yields(BlockState s) { return gives(s) || LandBlocks.growth(s) || LoosePlants.plant(s); }

    /** No ground at all: air, a plant, a laid slab or water where rock should be. */
    private static boolean hollow(BlockState s) { return gives(s) || !s.getFluidState().isEmpty(); }
}
