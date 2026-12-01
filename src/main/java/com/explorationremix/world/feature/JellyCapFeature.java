package com.explorationremix.world.feature;

import com.explorationremix.block.JellyfishCapBlock;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderSet;
import net.minecraft.core.RegistryCodecs;
import net.minecraft.core.registries.Registries;
import net.minecraft.util.RandomSource;
import net.minecraft.util.valueproviders.ConstantInt;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * The Ivory Root Cavern's jellyfish caps (0.30.4; Taran, 2026-12-01: "Can you make the glowing jellyfish caps?", from
 * Taran's picture of the halls): wide ivory caps, domed on top and glowing white-gold underneath, with long glowing
 * strands hanging from them, on the halls' walls and on stems over their ledges (Taran's card: "Walls, and on stems on
 * ledges"). A cap is shaped by {@link JellyCap} (3 to 7 across, its dome in half blocks) and built of {@code
 * block.JellyfishCapBlock}'s parts.
 *
 * <p>Mode {@code wall}: a placement picks the cap's width and makes {@code tries} tries round its spot in the hall's
 * open air; a try looks each way in turn for a wall within {@value #WALL_REACH} blocks and sets a cap against it at the
 * try's height, as close to the wall as it fits, and the placement builds the widest cap its tries found room for (up to
 * the width it picked: the first try with room for that ends the search). A cap fits on its wall with at least {@value
 * #FREE_SHARE} of its columns in the open and at least {@value #ROCK_SHARE} running into the rock (so the cap grows out
 * of the wall, not round a thin spike), one in the open against the rock, {@code min_drop} blocks of air under its
 * middle, and, of its columns in the open, at least {@value #UNDER_SHARE} with two blocks of air under them and as many
 * with air over their top: the rest rest on a step of the wall or run under an overhang, which cuts their dome off, as
 * a bracket fungus grows into the folds of the rock. A cap is always one piece: columns in the open that rock cuts off
 * from its middle are left out (and count as neither). Blocks of {@code replaceable} (the ivory brackets) count as air:
 * a cap grows over them. Mode {@code stem}: a cap on a pale stem standing on a floor or a ledge, all of it in the open,
 * with two blocks or more under its underside but for the stem and air over its top.
 *
 * <p>Every cap keeps out of the ways' corridors ({@link Walkway#near}, as the giant lantern fungi it replaces did) and
 * keeps {@code spacing} blocks between caps (Taran's card: "One every 12 blocks of wall"): no block of another cap
 * within {@code spacing} - 3 of its middle, level with it or up to {@value #SPACING_RISE} blocks above or below, so no
 * cap's strands hang onto the cap under it. Its strands (fine threads of glowing gold, {@code jellyfish_strands}) hang
 * from half its columns and always from the middle, as long as {@link JellyCap#strand} says or as the room under them
 * allows, and always end a block or more over the floor (Taran's card: "never touching the floor").
 *
 * <p>Everything a cap reads or writes lies in the chunk being decorated or one beside it, as features may.
 */
public final class JellyCapFeature extends Feature<JellyCapFeature.Config> {
    /** How far a wall try looks for its wall. */
    static final int WALL_REACH = 10;
    /** The share of a wall cap's columns that must be in the open, and that must run into the rock it grows from. */
    static final double FREE_SHARE = 0.7, ROCK_SHARE = 0.1;
    /**
     * The share of a wall cap's columns in the open that must have two blocks of air under them, and that must have air
     * over their top (the others rest on a step of the wall, or have their dome cut off by an overhang).
     */
    static final double UNDER_SHARE = 0.75, OVER_SHARE = 0.75;
    /** The share of a cap's columns that hang a strand (the middle always does). */
    static final double STRAND_SHARE = 0.5;
    /** The side of the square of columns {@link #plan} maps a cap's columns on (the widest cap, 7, and a column round it). */
    private static final int GRID = 9;
    /** How far round the placement's spot a wall cap's tries wander, sideways and up or down. */
    private static final int TRY_SPREAD = 4, TRY_RISE = 6;
    /**
     * How far up and down the spacing looks for other caps: a cap's longest strand and its dome, so no cap's strands
     * hang onto a cap under it.
     */
    private static final int SPACING_RISE = 10;

    public record Config(String mode, BlockState cap, BlockState strand, BlockState strandTip, BlockState stem, IntProvider width,
                         IntProvider stemHeight, HolderSet<Block> on, HolderSet<Block> replaceable, int tries, int spacing,
                         int minDrop) implements FeatureConfiguration {
        public static final Codec<Config> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("mode").forGetter(Config::mode),
                BlockState.CODEC.fieldOf("cap").forGetter(Config::cap),
                BlockState.CODEC.fieldOf("strand").forGetter(Config::strand),
                BlockState.CODEC.fieldOf("strand_tip").forGetter(Config::strandTip),
                BlockState.CODEC.optionalFieldOf("stem", Blocks.MUSHROOM_STEM.defaultBlockState()).forGetter(Config::stem),
                IntProvider.codec(3, 7).fieldOf("width").forGetter(Config::width),
                IntProvider.codec(1, 12).optionalFieldOf("stem_height", ConstantInt.of(4)).forGetter(Config::stemHeight),
                RegistryCodecs.homogeneousList(Registries.BLOCK).fieldOf("on").forGetter(Config::on),
                RegistryCodecs.homogeneousList(Registries.BLOCK).optionalFieldOf("replaceable", HolderSet.direct()).forGetter(Config::replaceable),
                Codec.intRange(1, 64).optionalFieldOf("tries", 12).forGetter(Config::tries),
                Codec.intRange(0, 19).optionalFieldOf("spacing", 12).forGetter(Config::spacing),
                Codec.intRange(2, 24).optionalFieldOf("min_drop", 5).forGetter(Config::minDrop)
        ).apply(i, Config::new));
    }

    public JellyCapFeature(Codec<Config> codec) { super(codec); }

    /** The blocks a feature decorating the origin's chunk may read and write: that chunk and the eight round it. */
    private record Bounds(int minX, int maxX, int minZ, int maxZ, int minY, int maxY) {
        static Bounds of(WorldGenLevel level, BlockPos origin) {
            int cx = origin.getX() >> 4, cz = origin.getZ() >> 4;
            return new Bounds((cx - 1) << 4, ((cx + 1) << 4) + 15, (cz - 1) << 4, ((cz + 1) << 4) + 15, level.getMinBuildHeight(),
                    level.getMaxBuildHeight() - 1);
        }

        boolean contains(int x, int y, int z) { return x >= minX && x <= maxX && z >= minZ && z <= maxZ && y >= minY && y <= maxY; }

        boolean contains(BlockPos p) { return contains(p.getX(), p.getY(), p.getZ()); }
    }

    @Override
    public boolean place(FeaturePlaceContext<Config> ctx) {
        Config c = ctx.config();
        WorldGenLevel level = ctx.level();
        RandomSource random = ctx.random();
        Bounds b = Bounds.of(level, ctx.origin());
        if (c.mode().equals("stem")) return onStem(level, random, ctx.origin(), c, b);
        int want = c.width().sample(random);
        double puff = 0.85 + 0.3 * random.nextDouble();
        Fit best = null;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < c.tries() && (best == null || best.width() < want); i++) {
            p.setWithOffset(ctx.origin(), random.nextInt(2 * TRY_SPREAD + 1) - TRY_SPREAD, random.nextInt(2 * TRY_RISE + 1) - TRY_RISE,
                    random.nextInt(2 * TRY_SPREAD + 1) - TRY_SPREAD);
            Fit f = onWall(level, random, p.immutable(), c, b, best == null ? 3 : best.width() + 1, want, puff);
            if (f != null) best = f;
        }
        return best != null && build(level, random, c, b, best.width(), best.anchor(), best.plan(), null);
    }

    /** A cap that fits: its width, the block its middle is set round, and its plan. */
    private record Fit(int width, BlockPos anchor, Plan plan) {}

    // ---------------------------------------------------------------------------------------------- the two modes

    /**
     * The widest cap from {@code least} to {@code want} across that fits on a wall at the try's spot {@code o}, looking
     * each way in turn (from a random one) for the wall, or null.
     */
    private static Fit onWall(WorldGenLevel level, RandomSource random, BlockPos o, Config c, Bounds b, int least, int want, double puff) {
        if (!b.contains(o) || !open(level.getBlockState(o), c)) return null;
        Fit best = null;
        int first = random.nextInt(4);
        for (int k = 0; k < 4; k++) {
            Direction d = Direction.from2DDataValue(first + k & 3);
            BlockPos wall = wall(level, c, b, o, d);
            if (wall == null) continue;
            BlockPos beside = wall.relative(d.getOpposite());
            widths:
            for (int width = want; width >= least; width--) {
                List<JellyCap.Cell> cells = JellyCap.cells(width, puff);
                // as close to the wall as fits: the cap's middle on the open block beside it, then a block further out ...
                for (int off = 0; off <= width / 2; off++) {
                    BlockPos anchor = beside.relative(d.getOpposite(), off);
                    Plan plan = plan(level, c, cells, anchor, b);
                    if (plan == null || !plan.onWall(cells.size()) || drop(level, plan.middle(anchor), c.minDrop(), b) < c.minDrop()) continue;
                    // the spot is taken (or a way runs by): no cap of any width goes here
                    if (!room(level, c, b, width, anchor, anchor.getY() - JellyCap.maxStrand(width) - 1)) break widths;
                    best = new Fit(width, anchor, plan);
                    if (width == want) return best;
                    least = width + 1;
                    break widths;
                }
            }
        }
        return best;
    }

    /**
     * The first rock of the wall's kind, with a sturdy face towards {@code o}, that a line from {@code o} going {@code d}
     * meets within {@value #WALL_REACH} blocks across open blocks, or null (nothing there, or something else first: a
     * plant, water, a cap).
     */
    private static BlockPos wall(WorldGenLevel level, Config c, Bounds b, BlockPos o, Direction d) {
        BlockPos.MutableBlockPos p = o.mutable();
        for (int k = 1; k <= WALL_REACH; k++) {
            p.move(d);
            if (!b.contains(p)) return null;
            BlockState s = level.getBlockState(p);
            if (open(s, c)) continue;
            return s.is(c.on()) && s.isFaceSturdy(level, p, d.getOpposite()) ? p.immutable() : null;
        }
        return null;
    }

    private static boolean onStem(WorldGenLevel level, RandomSource random, BlockPos o, Config c, Bounds b) {
        if (!b.contains(o) || !level.getBlockState(o).isAir()) return false;
        BlockPos below = o.below();
        if (!level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)) return false;
        int stem = c.stemHeight().sample(random);
        for (int y = 0; y < stem; y++) {
            BlockPos s = o.above(y);
            if (!b.contains(s) || !level.getBlockState(s).isAir()) return false;
        }
        BlockPos anchor = o.above(stem);
        double puff = 0.85 + 0.3 * random.nextDouble();
        for (int width = c.width().sample(random); width >= 3; width--) {
            List<JellyCap.Cell> cells = JellyCap.cells(width, puff);
            Plan plan = plan(level, c, cells, anchor, b);
            if (plan == null || !plan.whole(cells.size())) continue;
            return room(level, c, b, width, anchor, o.getY()) && build(level, random, c, b, width, anchor, plan, o);
        }
        return false;
    }

    // ---------------------------------------------------------------------------------------------- planning

    /**
     * A cap's columns in the open, how many run into the rock instead, whether one in the open stands against the rock
     * (a cap on a wall grows out of a stretch of rock, not round a thin spike through it), and how many of those in the
     * open have two blocks of air under them, and air over their top.
     */
    private record Plan(List<JellyCap.Cell> free, int rock, boolean anchored, int under, int over) {
        /** The open column nearest the cap's middle. */
        BlockPos middle(BlockPos anchor) {
            JellyCap.Cell m = free.get(0);
            for (JellyCap.Cell cell : free) if (cell.t() < m.t()) m = cell;
            return anchor.offset(m.dx(), 0, m.dz());
        }

        /** Whether a cap of {@code cells} columns fits on its wall so. */
        boolean onWall(int cells) {
            return free.size() >= FREE_SHARE * cells && rock >= ROCK_SHARE * cells && anchored && under >= UNDER_SHARE * free.size()
                    && over >= OVER_SHARE * free.size();
        }

        /** Whether all of a cap of {@code cells} columns is in the open, with room under and over every column. */
        boolean whole(int cells) {
            return free.size() == cells && under == cells && over == cells;
        }
    }

    /** Air, or a block a cap grows over (an ivory bracket). */
    private static boolean open(BlockState s, Config c) {
        return s.isAir() || s.is(c.replaceable());
    }

    /**
     * Sorts a cap's columns round {@code anchor}: in the open (the underside's block is open; the two blocks under it and
     * those up to a block over its top are open or rock of the wall's kind), or rock (the underside's block is rock of
     * the wall's kind: the column is left out). Of the columns in the open only those joined to the one nearest the
     * middle count, so a cap is one piece, never cut in two by a fin of rock (the others are left out too). Null if any
     * column holds anything else (another plant, water, a cap) or reaches outside the decorated chunks.
     */
    private static Plan plan(WorldGenLevel level, Config c, List<JellyCap.Cell> cells, BlockPos anchor, Bounds b) {
        int n = cells.size(), rock = 0, middle = -1, y0 = anchor.getY();
        boolean[] under = new boolean[n], over = new boolean[n];
        int[][] grid = new int[GRID][GRID];
        for (int[] row : grid) Arrays.fill(row, -1);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < n; i++) {
            JellyCap.Cell cell = cells.get(i);
            int x = anchor.getX() + cell.dx(), z = anchor.getZ() + cell.dz();
            int top = y0 + (cell.halves() > 2 ? 1 : 0) + 1;
            if (!b.contains(x, y0 - 2, z) || !b.contains(x, top, z)) return null;
            BlockState base = level.getBlockState(p.set(x, y0, z));
            if (!open(base, c)) {
                if (!base.is(c.on())) return null;
                rock++;
                continue;
            }
            under[i] = over[i] = true;
            for (int y = y0 - 2; y <= top; y++) {
                if (y == y0) continue;
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (open(s, c)) continue;
                if (!s.is(c.on())) return null;
                if (y < y0) under[i] = false;
                else over[i] = false;
            }
            grid[cell.dx() + GRID / 2][cell.dz() + GRID / 2] = i;
            if (middle < 0 || cell.t() < cells.get(middle).t()) middle = i;
        }
        if (middle < 0) return null;
        List<JellyCap.Cell> free = new ArrayList<>();
        int clearUnder = 0, clearOver = 0;
        boolean anchored = false;
        boolean[] seen = new boolean[n];
        ArrayDeque<Integer> queue = new ArrayDeque<>();
        seen[middle] = true;
        queue.add(middle);
        while (!queue.isEmpty()) {
            int i = queue.poll();
            JellyCap.Cell cell = cells.get(i);
            free.add(cell);
            if (under[i]) clearUnder++;
            if (over[i]) clearOver++;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int x = anchor.getX() + cell.dx() + d.getStepX(), z = anchor.getZ() + cell.dz() + d.getStepZ();
                if (!anchored && level.getBlockState(p.set(x, y0, z)).is(c.on())) anchored = true;
                int gx = cell.dx() + d.getStepX() + GRID / 2, gz = cell.dz() + d.getStepZ() + GRID / 2;
                if (gx < 0 || gz < 0 || gx >= GRID || gz >= GRID) continue;
                int j = grid[gx][gz];
                if (j >= 0 && !seen[j]) {
                    seen[j] = true;
                    queue.add(j);
                }
            }
        }
        return new Plan(free, rock, anchored, clearUnder, clearOver);
    }

    /** How many blocks of air lie under {@code under}, counting no further than {@code enough}. */
    private static int drop(WorldGenLevel level, BlockPos under, int enough, Bounds b) {
        BlockPos.MutableBlockPos p = under.mutable();
        for (int n = 0; n < enough; n++) {
            p.move(Direction.DOWN);
            if (!b.contains(p) || !level.getBlockState(p).isAir()) return n;
        }
        return enough;
    }

    // ---------------------------------------------------------------------------------------------- building

    /**
     * Whether a cap {@code width} across round {@code anchor}, reaching down to {@code lowest} (its strands, or its
     * stem's foot), keeps out of the ways' corridors and away from other caps.
     */
    private static boolean room(WorldGenLevel level, Config c, Bounds b, int width, BlockPos anchor, int lowest) {
        return !Walkway.near(anchor.getX(), anchor.getZ(), lowest, anchor.getY() + 2, JellyCap.radius(width) + 1)
                && !crowded(level, anchor, c.spacing(), b);
    }

    /**
     * Builds the planned cap round {@code anchor} (and the stem under it from {@code foot}, for a cap on a stem), with its
     * strands: its dome only where it is open (a cap on a wall may run under an overhang).
     */
    private static boolean build(WorldGenLevel level, RandomSource random, Config c, Bounds b, int width, BlockPos anchor, Plan plan,
                                 BlockPos foot) {
        int y0 = anchor.getY();
        if (foot != null) for (int y = foot.getY(); y < y0; y++) level.setBlock(new BlockPos(foot.getX(), y, foot.getZ()), c.stem(), 2);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (JellyCap.Cell cell : plan.free) {
            for (int lv = 0; lv <= 1; lv++) {
                JellyfishCapBlock.Part part = JellyfishCapBlock.Part.of(cell.halves(), lv);
                if (part == null || !open(level.getBlockState(p.set(anchor.getX() + cell.dx(), y0 + lv, anchor.getZ() + cell.dz())), c)) break;
                BlockState s = c.cap().hasProperty(JellyfishCapBlock.PART) ? c.cap().setValue(JellyfishCapBlock.PART, part) : c.cap();
                level.setBlock(p, s, 2);
            }
        }
        // the strands, the middle's always and half of the rest (none under a stem)
        BlockPos middle = plan.middle(anchor);
        for (JellyCap.Cell cell : plan.free) {
            int x = anchor.getX() + cell.dx(), z = anchor.getZ() + cell.dz();
            if (foot != null && x == foot.getX() && z == foot.getZ()) continue;
            boolean mid = x == middle.getX() && z == middle.getZ();
            if (!mid && random.nextDouble() >= STRAND_SHARE) continue;
            hang(level, c, b, x, y0, z, JellyCap.strand(width, cell.t(), random.nextInt(3) - 1));
        }
        return true;
    }

    /**
     * Hangs a strand under the underside at (x, y0, z): {@code length} blocks, or as many as there is air for with a
     * block of air left under its tip, so it never touches the floor.
     */
    private static void hang(WorldGenLevel level, Config c, Bounds b, int x, int y0, int z, int length) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int n = 0;
        while (n < length && b.contains(x, y0 - n - 2, z) && level.getBlockState(p.set(x, y0 - n - 1, z)).isAir()) n++;
        while (n > 0 && !level.getBlockState(p.set(x, y0 - n - 1, z)).isAir()) n--;
        for (int k = 1; k <= n; k++) level.setBlock(p.set(x, y0 - k, z), k == n ? c.strandTip() : c.strand(), 2);
    }

    /**
     * Whether a block of another cap lies within {@code spacing} - 3 blocks of {@code at} sideways and {@value
     * #SPACING_RISE} up or down (a cap's own blocks reach about three from its middle, so caps' middles end up about
     * {@code spacing} apart).
     */
    private static boolean crowded(WorldGenLevel level, BlockPos at, int spacing, Bounds b) {
        int reach = spacing - 3;
        if (reach <= 0) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                if (dx * dx + dz * dz > reach * reach) continue;
                for (int dy = -SPACING_RISE; dy <= SPACING_RISE; dy++) {
                    int x = at.getX() + dx, y = at.getY() + dy, z = at.getZ() + dz;
                    if (b.contains(x, y, z) && level.getBlockState(p.set(x, y, z)).getBlock() instanceof JellyfishCapBlock) return true;
                }
            }
        }
        return false;
    }
}
