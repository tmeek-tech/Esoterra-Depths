package com.explorationremix.world.structure;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.world.terrain.Hashing;
import com.explorationremix.world.terrain.RuinRoads;
import com.explorationremix.world.terrain.RuinShapes;
import com.explorationremix.world.terrain.RuinTowns;
import com.explorationremix.world.terrain.SurfaceRuins;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

import static com.explorationremix.world.terrain.RuinShapes.*;

/**
 * Lays one surface ruin (or path) into the chunk being decorated, from its design ({@link RuinShapes}): the standing
 * layer by rows from its base, footing filled under it where the ground falls away (up to three blocks; past that the
 * column is left out, as if it had fallen), the lying layer by rows from each column's own ground; then the ruin is
 * dressed for its land: moss on its tops and vines down its walls in the wet woods, sand heaped against it in the
 * deserts. Columns under water, and columns a tree's trunk stands in, are left alone.
 *
 * <p>Every choice is the design's or a hash of the block's position, so a ruin over several chunks comes out the same
 * whichever chunk is built first. Each chunk writes only its own columns.
 */
final class RuinWriter {
    private RuinWriter() {}

    /** The loot of the ruins' chests: modest scraps (tools/surface_ruins.py). */
    static final ResourceLocation LOOT = new ResourceLocation(ExplorationRemix.MOD_ID, "chests/surface_ruin");
    /** A column's ground when none is found, when water lies over it, and when a trunk stands in it. */
    static final int NO_GROUND = Integer.MIN_VALUE, WET = Integer.MIN_VALUE + 1, TREE = Integer.MIN_VALUE + 2;
    /** How far the ground may fall under a standing ruin's base before its column is left out. */
    static final int MAX_FOOTING = 3;
    private static final Direction[] SIDES = {Direction.EAST, Direction.SOUTH, Direction.WEST, Direction.NORTH};

    static void write(WorldGenLevel level, BoundingBox box, SurfaceRuins.Site site) {
        if (site.kind == SurfaceRuins.Kind.PATH) {
            path(level, box, site);
            return;
        }
        if (site.kind == SurfaceRuins.Kind.ROAD) {
            road(level, box, site);
            return;
        }
        RuinShapes.Design d = site.design();
        int ax = Math.max(box.minX(), site.x0), bx = Math.min(box.maxX(), site.x1());
        int az = Math.max(box.minZ(), site.z0), bz = Math.min(box.maxZ(), site.z1());
        if (ax > bx || az > bz) return;
        Palette pal = new Palette(site.look, site.seed);
        int w = bx - ax + 1, n = bz - az + 1, base = site.base;
        int[] ground = new int[w * n];
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                int lx = x - site.x0, lz = z - site.z0;
                boolean near = d.used(lx, lz) || d.used(lx + 1, lz) || d.used(lx - 1, lz) || d.used(lx, lz + 1) || d.used(lx, lz - 1);
                ground[(x - ax) * n + (z - az)] = near ? ground(level, x, z) : NO_GROUND;
            }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // the standing layer, with its footing
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                int lx = x - site.x0, lz = z - site.z0;
                int g = ground[(x - ax) * n + (z - az)];
                if (g <= TREE || !d.standing(lx, lz) || base - g > MAX_FOOTING) continue;
                int topAir = Integer.MIN_VALUE;
                for (int row = d.lo; row <= d.hi; row++) {
                    byte c = d.rigid(lx, row, lz);
                    if (c == NONE) continue;
                    p.set(x, base + row, z);
                    if (c == AIR) {
                        clear(level, p);
                        if (row >= 0) topAir = row;
                    } else {
                        put(level, p, pal.state(c, x, base + row, z));
                    }
                }
                if (solid(d.rigid(lx, 0, lz)))
                    for (int y = g + 1; y < base; y++) put(level, p.set(x, y, z), pal.state(FOOTING, x, y, z));
                // an opening to a stair down: open up to the ground over it where that lies higher, and take what lay
                // on that ground (a laid slab, snow, a plant), which would hang over the opening
                if (topAir != Integer.MIN_VALUE) {
                    for (int y = base + topAir + 1; y <= g; y++) clear(level, p.set(x, y, z));
                    for (int y = Math.max(g, base + topAir) + 1, end = y + 3; y < end; y++) {
                        BlockState s = level.getBlockState(p.set(x, y, z));
                        if (s.isAir() || !lying(s) || s.is(BlockTags.LEAVES)) break;
                        clear(level, p);
                    }
                }
            }
        // the lying layer, on each column's own ground
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                int lx = x - site.x0, lz = z - site.z0;
                int g = ground[(x - ax) * n + (z - az)];
                if (g <= TREE) continue;
                for (int r = DLO; r <= DHI; r++) {
                    byte c = d.drape(lx, r, lz);
                    if (c == NONE) continue;
                    int y = g + r;
                    // what stands wins over what lies, and nothing lies down where something stands in the way
                    if (r >= 0 && d.rigid(lx, y - base, lz) != NONE && base - g <= MAX_FOOTING) continue;
                    p.set(x, y, z);
                    if (r >= 1 && !open(level.getBlockState(p))) continue;
                    if (c == AIR) clear(level, p);
                    else put(level, p, pal.state(c, x, y, z));
                }
            }
        dress(level, site, d, pal, ground, ax, az, bx, bz, n);
    }

    // ================================================================================================ the ground

    /**
     * The ground at a column: the top block of the land, under the leaves, plants, snow and laid slabs on it;
     * {@link #WET} where water (or ice) lies over it, {@link #TREE} where a trunk, a giant mushroom or a cactus stands.
     */
    static int ground(WorldGenLevel level, int x, int z) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
        for (int y = top, end = Math.max(level.getMinBuildHeight(), top - 48); y > end; y--) {
            BlockState s = level.getBlockState(p.setY(y));
            if (s.isAir()) continue;
            if (!s.getFluidState().isEmpty() || s.is(BlockTags.ICE)) return WET;
            if (s.is(BlockTags.LOGS) || s.is(Blocks.MUSHROOM_STEM) || s.is(Blocks.BROWN_MUSHROOM_BLOCK) || s.is(Blocks.RED_MUSHROOM_BLOCK)
                    || s.is(Blocks.CACTUS) || s.is(Blocks.BAMBOO)) return TREE;
            if (lying(s)) continue;
            return y;
        }
        return NO_GROUND;
    }

    /** Whether a block only lies on the ground or grows from it: leaves, plants, snow, carpets, a slab laid on a step. */
    static boolean lying(BlockState s) {
        return s.is(BlockTags.LEAVES) || s.is(BlockTags.REPLACEABLE) || s.is(BlockTags.REPLACEABLE_BY_TREES) || s.is(BlockTags.FLOWERS)
                || s.is(BlockTags.SAPLINGS) || s.is(Blocks.SNOW) || s.is(Blocks.MOSS_CARPET) || s.is(BlockTags.WOOL_CARPETS)
                || s.getBlock() instanceof BushBlock || s.getBlock() instanceof SlabBlock && s.getValue(SlabBlock.TYPE) == SlabType.BOTTOM;
    }

    /** Whether something may be set in place of a block over the ground: air, or what only lies or grows there. */
    static boolean open(BlockState s) {
        return s.isAir() || lying(s) && !s.is(BlockTags.LEAVES);
    }

    // ================================================================================================ setting blocks

    static void put(WorldGenLevel level, BlockPos.MutableBlockPos p, BlockState s) {
        level.setBlock(p, s, 2);
        if (s.getBlock() instanceof ChestBlock)
            RandomizableContainerBlockEntity.setLootTable(level, RandomSource.create(Hashing.mix(level.getSeed(), p.getX(), p.getY(), p.getZ())), p, LOOT);
        unseat(level, p);
    }

    static void clear(WorldGenLevel level, BlockPos.MutableBlockPos p) {
        level.setBlock(p, Blocks.AIR.defaultBlockState(), 2);
        unseat(level, p);
    }

    /** A plant left on what was just set (grass on stone, a flower over a hole) goes, the top of a tall one with it. */
    static void unseat(WorldGenLevel level, BlockPos p) {
        BlockPos up = p.above();
        BlockState over = level.getBlockState(up);
        if (over.isAir() || !(over.getBlock() instanceof BushBlock || over.is(BlockTags.REPLACEABLE) && !over.is(Blocks.WATER))) return;
        if (over.canSurvive(level, up)) return;
        level.setBlock(up, Blocks.AIR.defaultBlockState(), 2);
        if (over.getBlock() instanceof DoublePlantBlock && level.getBlockState(up.above()).is(over.getBlock()))
            level.setBlock(up.above(), Blocks.AIR.defaultBlockState(), 2);
    }

    // ================================================================================================ dressing

    /**
     * Dresses the ruin for its land, in this chunk's columns: moss carpets on its tops and its fallen stones (most in
     * the wet woods, a few elsewhere, none where it is cold or dry), vines down its walls in the wet woods, and sand
     * heaped at the feet of its walls in the deserts and badlands.
     */
    static void dress(WorldGenLevel level, SurfaceRuins.Site site, RuinShapes.Design d, Palette pal, int[] ground, int ax, int az, int bx, int bz, int n) {
        boolean lush = (site.look & SurfaceRuins.LUSH) != 0, dry = (site.look & SurfaceRuins.DRY) != 0, cold = (site.look & SurfaceRuins.COLD) != 0;
        boolean sandy = (site.look & SurfaceRuins.MATERIAL) != SurfaceRuins.STONE;
        double moss = cold || dry || sandy ? 0 : lush ? 0.3 : 0.08;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int base = site.base;
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                int lx = x - site.x0, lz = z - site.z0;
                int g = ground[(x - ax) * n + (z - az)];
                if (g <= TREE) continue;
                boolean stands = d.standing(lx, lz) && base - g <= MAX_FOOTING;
                // moss on the top of what stands or lies here
                if (moss > 0) {
                    int top = topSet(level, p, x, z, stands ? base + d.top(lx, lz) : g + 3, g);
                    if (top > g && pal.unit(x, top, z, 11) < moss && level.getBlockState(p.set(x, top + 1, z)).isAir()
                            && Block.isFaceFull(level.getBlockState(p.set(x, top, z)).getCollisionShape(level, p), Direction.UP))
                        level.setBlock(p.set(x, top + 1, z), Blocks.MOSS_CARPET.defaultBlockState(), 2);
                }
                if (!stands) {
                    // sand heaped against a wall's foot
                    if (sandy && d.drape(lx, 1, lz) == NONE && besideWall(d, lx, lz) && pal.unit(x, g, z, 12) < 0.45
                            && open(level.getBlockState(p.set(x, g + 1, z))) && Block.isFaceFull(level.getBlockState(p.set(x, g, z))
                            .getCollisionShape(level, p), Direction.UP))
                        level.setBlock(p.set(x, g + 1, z), pal.sand(), 2);
                    continue;
                }
                // vines down the wall's faces where nothing stands beside them
                if (!lush) continue;
                int t = d.top(lx, lz);
                if (t < 2) continue;
                for (int k = 0; k < 4; k++) {
                    Direction dir = SIDES[k];
                    int nx = x + dir.getStepX(), nz = z + dir.getStepZ();
                    if (nx < ax || nx > bx || nz < az || nz > bz) continue;
                    if (pal.unit(x, k, z, 13) >= 0.3) continue;
                    int ng = ground[(nx - ax) * n + (nz - az)];
                    if (ng <= TREE) continue;
                    int len = 1 + (int) (pal.unit(x, k, z, 14) * t);
                    for (int row = t; row > t - len && row >= 1; row--) {
                        int y = base + row;
                        if (y <= ng || !full(d.rigid(lx, row, lz))) break;
                        if (d.rigid(nx - site.x0, row, nz - site.z0) != NONE || !level.getBlockState(p.set(nx, y, nz)).isAir()) break;
                        level.setBlock(p, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(dir.getOpposite()), true), 2);
                    }
                }
            }
    }

    /** The highest block set in a column from {@code from} down to the ground. */
    private static int topSet(WorldGenLevel level, BlockPos.MutableBlockPos p, int x, int z, int from, int g) {
        for (int y = from; y > g; y--) if (!open(level.getBlockState(p.set(x, y, z)))) return y;
        return g;
    }

    private static boolean besideWall(RuinShapes.Design d, int lx, int lz) {
        return d.top(lx + 1, lz) >= 1 || d.top(lx - 1, lz) >= 1 || d.top(lx, lz + 1) >= 1 || d.top(lx, lz - 1) >= 1;
    }

    /** Whether a code sets a whole block (a vine can hang on its face). */
    static boolean full(byte c) {
        return c == BRICK || c == COBBLE || c == PAVE || c == CHISELED || c == GLYPH || c == COLUMN || c == RUBBLE || c == FOOTING;
    }

    // ================================================================================================ the paths

    /**
     * A faint path between two ruins: stones and gravel set flush into the ground along a line that wanders a little,
     * one or two wide, with runs of it gone and single stones missing. Only natural ground takes it (grass, dirt, sand,
     * gravel), never a ruin's own stones.
     */
    static void path(WorldGenLevel level, BoundingBox box, SurfaceRuins.Site s) {
        int ax = Math.max(box.minX(), s.x0), bx = Math.min(box.maxX(), s.x1());
        int az = Math.max(box.minZ(), s.z0), bz = Math.min(box.maxZ(), s.z1());
        if (ax > bx || az > bz) return;
        double sx = s.ax + 0.5, sz = s.az + 0.5, len = Math.hypot(s.bx - s.ax, s.bz - s.az);
        if (len < 1) return;
        double dx = (s.bx - s.ax) / len, dz = (s.bz - s.az) / len;
        Palette pal = new Palette(s.look, s.seed);
        double half = s.width >= 2 ? 1.05 : 0.6;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                double px = x + 0.5 - sx, pz = z + 0.5 - sz;
                double t = px * dx + pz * dz;
                if (t < 0 || t > len) continue;
                double across = -px * dz + pz * dx;
                double wander = (pal.line(t / 9.0, 0) - 0.5) * 2.4;
                if (Math.abs(across - wander) > half) continue;
                // gone in runs of a few blocks, single stones missing, thinning out at its ends
                if (pal.line(t / 4.0, 1) < 0.32 || pal.unit(x, 0, z, 15) < 0.3) continue;
                if (Math.min(t, len - t) < 2 && pal.unit(x, 1, z, 15) < 0.5) continue;
                int g = ground(level, x, z);
                if (g <= TREE) continue;
                BlockState at = level.getBlockState(p.set(x, g, z));
                if (!(at.is(BlockTags.DIRT) || at.is(BlockTags.SAND) || at.is(Blocks.GRAVEL) || at.is(Blocks.SNOW_BLOCK))) continue;
                put(level, p, pal.pathStone(x, g, z));
            }
    }

    // ================================================================================================ the roads

    /**
     * A piece of an old road between two towns (0.39.1): three blocks wide, set flush into the ground, its ends rounded
     * so the pieces run on as one road. Worn by a coarse noise over the world (so its gaps run across the pieces' joins):
     * stretches of it gone to grass, single stones missing, more of them toward its edges. Only natural ground takes it
     * (grass, dirt, sand, gravel, snow), never a ruin's own stones.
     */
    static void road(WorldGenLevel level, BoundingBox box, SurfaceRuins.Site s) {
        int ax = Math.max(box.minX(), s.x0), bx = Math.min(box.maxX(), s.x1());
        int az = Math.max(box.minZ(), s.z0), bz = Math.min(box.maxZ(), s.z1());
        if (ax > bx || az > bz) return;
        double sx = s.ax + 0.5, sz = s.az + 0.5, ex = s.bx + 0.5, ez = s.bz + 0.5;
        Palette pal = new Palette(s.look, s.seed);
        long world = Hashing.mix(level.getSeed(), 0x524F4144L, 0, 0);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = ax; x <= bx; x++)
            for (int z = az; z <= bz; z++) {
                double across = RuinTowns.toSegment(x + 0.5, z + 0.5, sx, sz, ex, ez);
                if (across > RuinRoads.HALF_WIDTH) continue;
                double edge = across / RuinRoads.HALF_WIDTH;
                double worn = wear(world, x, z);
                // gone to grass where the wear is deep, the edges first; single stones missing besides
                if (worn < 0.2 + 0.14 * edge) continue;
                if (Hashing.unit(Hashing.mix(world, x, 7, z)) < 0.1 + 0.22 * edge * edge) continue;
                int g = ground(level, x, z);
                if (g <= TREE) continue;
                BlockState at = level.getBlockState(p.set(x, g, z));
                if (!(at.is(BlockTags.DIRT) || at.is(BlockTags.SAND) || at.is(Blocks.GRAVEL) || at.is(Blocks.SNOW_BLOCK))) continue;
                put(level, p, pal.roadStone(x, g, z, worn, edge));
            }
    }

    /** The roads' wear: a value noise over about seven blocks, 0 to 1, the same for every piece. */
    static double wear(long world, int x, int z) {
        double fx = x / 7.0, fz = z / 7.0;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double v00 = Hashing.unit(Hashing.mix(world, ix, 0, iz)), v10 = Hashing.unit(Hashing.mix(world, ix + 1, 0, iz));
        double v01 = Hashing.unit(Hashing.mix(world, ix, 0, iz + 1)), v11 = Hashing.unit(Hashing.mix(world, ix + 1, 0, iz + 1));
        return (v00 * (1 - tx) + v10 * tx) * (1 - tz) + (v01 * (1 - tx) + v11 * tx) * tz;
    }

    // ================================================================================================ the stone

    /**
     * The ruins' stone for one look: worn stone bricks (mossy and cracked, patched here and there with cobblestone and
     * andesite), cut sandstone in the deserts, red sandstone in the badlands; mossier in the wet woods, more cracked where
     * it is cold or dry. Each block is picked by a hash of its position; the patches follow a coarse noise, so mended
     * stretches and mossy ones run over several blocks.
     */
    static final class Palette {
        final int material;
        final long seed;
        final double moss, crack;

        Palette(int look, long seed) {
            this.material = look & SurfaceRuins.MATERIAL;
            this.seed = seed;
            boolean lush = (look & SurfaceRuins.LUSH) != 0, dry = (look & SurfaceRuins.DRY) != 0, cold = (look & SurfaceRuins.COLD) != 0;
            this.moss = lush ? 0.36 : dry ? 0.04 : cold ? 0.1 : 0.2;
            this.crack = dry || cold ? 0.3 : 0.22;
        }

        double unit(int x, int y, int z, int salt) { return Hashing.unit(Hashing.mix(seed ^ salt * 0x9E3779B97F4A7C15L, x, y, z)); }

        /** A smooth noise along a line (for the paths), 0 to 1. */
        double line(double t, int salt) {
            int i = (int) Math.floor(t);
            double f = t - i;
            f = f * f * (3 - 2 * f);
            double a = unit(i, salt, 7, 16), b = unit(i + 1, salt, 7, 16);
            return a + (b - a) * f;
        }

        /** The coarse patches: a value noise over about four blocks across and three up, 0 to 1. */
        double patch(int x, int y, int z) {
            double fx = x / 4.0, fy = y / 3.0, fz = z / 4.0;
            int ix = (int) Math.floor(fx), iy = (int) Math.floor(fy), iz = (int) Math.floor(fz);
            double tx = s(fx - ix), ty = s(fy - iy), tz = s(fz - iz);
            double v = 0;
            for (int a = 0; a < 2; a++)
                for (int b = 0; b < 2; b++)
                    for (int c = 0; c < 2; c++)
                        v += (a == 0 ? 1 - tx : tx) * (b == 0 ? 1 - ty : ty) * (c == 0 ? 1 - tz : tz) * unit(ix + a, iy + b, iz + c, 17);
            return v;
        }

        private static double s(double f) { return f * f * (3 - 2 * f); }

        BlockState state(byte c, int x, int y, int z) {
            double h = unit(x, y, z, 1);
            if (RuinShapes.stairs(c)) return stairs(c, h);
            if (RuinShapes.chest(c)) return (material == SurfaceRuins.STONE ? ERBlocks.MOSSY_STONE_BRICK_CHEST : ERBlocks.SANDSTONE_CHEST).get()
                    .defaultBlockState().setValue(ChestBlock.FACING, SIDES[(c - CHEST) & 3]);
            return switch (c) {
                case BRICK -> brick(h, patch(x, y, z));
                case COBBLE -> cobble(h);
                case PAVE -> pave(h, patch(x, y, z));
                case CHISELED -> pick(Blocks.CHISELED_STONE_BRICKS, Blocks.CHISELED_SANDSTONE, Blocks.CHISELED_RED_SANDSTONE);
                case GLYPH -> pick(ERBlocks.GLYPH_STONE.get(), ERBlocks.GLYPH_SANDSTONE.get(), ERBlocks.GLYPH_RED_SANDSTONE.get());
                case COLUMN -> column(h, patch(x, y, z));
                case SLAB -> slab(h, SlabType.BOTTOM);
                case SLAB_TOP -> slab(h, SlabType.TOP);
                case WALL -> wall(h);
                case RUBBLE -> rubble(h);
                case GRAVEL -> pick(Blocks.GRAVEL, Blocks.SAND, Blocks.RED_SAND);
                case COBWEB -> Blocks.COBWEB.defaultBlockState();
                case CANDLE -> Blocks.CANDLE.defaultBlockState().setValue(CandleBlock.CANDLES, 1 + (int) (h * 3)).setValue(CandleBlock.LIT, false);
                case FOOTING -> footing(h);
                default -> Blocks.AIR.defaultBlockState();
            };
        }

        private BlockState pick(Block stone, Block sand, Block red) {
            return (material == SurfaceRuins.SANDSTONE ? sand : material == SurfaceRuins.RED_SANDSTONE ? red : stone).defaultBlockState();
        }

        BlockState sand() { return (material == SurfaceRuins.RED_SANDSTONE ? Blocks.RED_SAND : Blocks.SAND).defaultBlockState(); }

        private BlockState brick(double h, double patch) {
            if (material == SurfaceRuins.STONE) {
                if (patch > 0.78) return (h < moss * 1.4 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
                if (patch < 0.12) return Blocks.ANDESITE.defaultBlockState();
                if (h < moss) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
                if (h < moss + crack) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            if (patch > 0.75) return (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
            if (h < 0.42) return (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            return (red ? Blocks.CUT_RED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
        }

        private BlockState cobble(double h) {
            if (material == SurfaceRuins.STONE) return (h < moss * 1.6 ? Blocks.MOSSY_COBBLESTONE : Blocks.COBBLESTONE).defaultBlockState();
            return pick(Blocks.COBBLESTONE, Blocks.SANDSTONE, Blocks.RED_SANDSTONE);
        }

        private BlockState pave(double h, double patch) {
            if (material == SurfaceRuins.STONE) {
                if (moss > 0.3 && h > 0.94) return Blocks.MOSS_BLOCK.defaultBlockState();
                if (patch > 0.8) return Blocks.COBBLESTONE.defaultBlockState();
                if (patch < 0.15) return Blocks.POLISHED_ANDESITE.defaultBlockState();
                if (h < moss) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
                if (h < moss + crack + 0.08) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            if (h < 0.18) return sand();
            if (patch > 0.6) return (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
            if (h < 0.45) return (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            return (red ? Blocks.CUT_RED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
        }

        private BlockState column(double h, double patch) {
            if (material == SurfaceRuins.STONE) return (patch < 0.3 || h < 0.12 ? Blocks.ANDESITE : Blocks.POLISHED_ANDESITE).defaultBlockState();
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            return (h < 0.25 ? (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE) : (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE))
                    .defaultBlockState();
        }

        private BlockState slab(double h, SlabType type) {
            Block b;
            if (material == SurfaceRuins.STONE) b = h < moss ? Blocks.MOSSY_STONE_BRICK_SLAB : h < moss + 0.15 ? Blocks.COBBLESTONE_SLAB
                    : Blocks.STONE_BRICK_SLAB;
            else if (material == SurfaceRuins.SANDSTONE) b = h < 0.3 ? Blocks.SANDSTONE_SLAB : h < 0.5 ? Blocks.SMOOTH_SANDSTONE_SLAB : Blocks.CUT_SANDSTONE_SLAB;
            else b = h < 0.3 ? Blocks.RED_SANDSTONE_SLAB : h < 0.5 ? Blocks.SMOOTH_RED_SANDSTONE_SLAB : Blocks.CUT_RED_SANDSTONE_SLAB;
            return b.defaultBlockState().setValue(SlabBlock.TYPE, type);
        }

        private BlockState stairs(byte c, double h) {
            Block b;
            if (material == SurfaceRuins.STONE) b = h < moss ? Blocks.MOSSY_STONE_BRICK_STAIRS : h < moss + 0.12 ? Blocks.COBBLESTONE_STAIRS
                    : Blocks.STONE_BRICK_STAIRS;
            else if (material == SurfaceRuins.SANDSTONE) b = h < 0.4 ? Blocks.SANDSTONE_STAIRS : Blocks.SMOOTH_SANDSTONE_STAIRS;
            else b = h < 0.4 ? Blocks.RED_SANDSTONE_STAIRS : Blocks.SMOOTH_RED_SANDSTONE_STAIRS;
            int k = c - STAIRS;
            return b.defaultBlockState().setValue(StairBlock.FACING, SIDES[k & 3]).setValue(StairBlock.HALF, (k & 4) != 0 ? Half.TOP : Half.BOTTOM);
        }

        private BlockState wall(double h) {
            if (material == SurfaceRuins.STONE) return (h < moss ? Blocks.MOSSY_STONE_BRICK_WALL : h < moss + 0.2 ? Blocks.COBBLESTONE_WALL
                    : Blocks.STONE_BRICK_WALL).defaultBlockState();
            return pick(Blocks.STONE_BRICK_WALL, Blocks.SANDSTONE_WALL, Blocks.RED_SANDSTONE_WALL);
        }

        private BlockState rubble(double h) {
            if (material == SurfaceRuins.STONE) {
                if (h < 0.12) return (h < 0.06 ? Blocks.COBBLESTONE_SLAB : Blocks.STONE_BRICK_SLAB).defaultBlockState();
                if (h < 0.12 + moss) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                if (h < 0.45 + moss * 0.5) return Blocks.COBBLESTONE.defaultBlockState();
                if (h < 0.62 + moss * 0.5) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                if (h < 0.86) return Blocks.STONE_BRICKS.defaultBlockState();
                return Blocks.ANDESITE.defaultBlockState();
            }
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            if (h < 0.15) return (red ? Blocks.RED_SANDSTONE_SLAB : Blocks.SANDSTONE_SLAB).defaultBlockState();
            if (h < 0.55) return (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            if (h < 0.8) return (red ? Blocks.CUT_RED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
            return (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
        }

        private BlockState footing(double h) {
            if (material == SurfaceRuins.STONE) return (h < moss * 1.3 ? Blocks.MOSSY_COBBLESTONE : h < 0.8 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS)
                    .defaultBlockState();
            return pick(Blocks.COBBLESTONE, Blocks.SANDSTONE, Blocks.RED_SANDSTONE);
        }

        /**
         * A road's stone (0.39.1): the old paving's stone bricks and cobbles, cracked and mossy, mended with andesite, with
         * gravel and bare dirt where it wore through (more where it is worn and toward its edges); cut and plain sandstone
         * in the deserts, red in the badlands, with sand blown over it.
         */
        BlockState roadStone(int x, int y, int z, double worn, double edge) {
            double h = unit(x, y, z, 19), tired = Math.max(0, 0.55 - worn) + edge * 0.25;
            if (material == SurfaceRuins.STONE) {
                if (h < tired * 0.5) return (unit(x, y, z, 20) < 0.6 ? Blocks.GRAVEL : Blocks.COARSE_DIRT).defaultBlockState();
                h = unit(x, y, z, 21);
                if (h < moss * 1.2) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                if (h < 0.4) return Blocks.COBBLESTONE.defaultBlockState();
                if (h < 0.5) return Blocks.ANDESITE.defaultBlockState();
                if (h < 0.5 + moss) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
                if (h < 0.72) return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                return Blocks.STONE_BRICKS.defaultBlockState();
            }
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            if (h < tired * 0.6) return sand();
            h = unit(x, y, z, 21);
            if (h < 0.4) return (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            if (h < 0.7) return (red ? Blocks.CUT_RED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
            return (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
        }

        /** A path's stone: gravel and cobbles in the green lands, sandstone bits in the deserts and badlands. */
        BlockState pathStone(int x, int y, int z) {
            double h = unit(x, y, z, 18);
            if (material == SurfaceRuins.STONE) {
                if (h < 0.34) return Blocks.GRAVEL.defaultBlockState();
                if (h < 0.34 + moss * 0.8) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
                if (h < 0.72) return Blocks.COBBLESTONE.defaultBlockState();
                if (h < 0.86) return Blocks.COARSE_DIRT.defaultBlockState();
                return Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
            }
            boolean red = material == SurfaceRuins.RED_SANDSTONE;
            if (h < 0.45) return (red ? Blocks.RED_SANDSTONE : Blocks.SANDSTONE).defaultBlockState();
            if (h < 0.75) return (red ? Blocks.SMOOTH_RED_SANDSTONE : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
            return (red ? Blocks.CUT_RED_SANDSTONE : Blocks.CUT_SANDSTONE).defaultBlockState();
        }
    }
}
