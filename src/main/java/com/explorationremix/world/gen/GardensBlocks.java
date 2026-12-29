package com.explorationremix.world.gen;

import com.explorationremix.ExplorationRemix;
import com.explorationremix.block.BlacklightCapBlock;
import com.explorationremix.block.GiantBlacklightCapBlock;
import com.explorationremix.block.GlowCapBlock;
import com.explorationremix.block.GlowwormsBlock;
import com.explorationremix.block.Neon;
import com.explorationremix.block.NeonBlock;
import com.explorationremix.block.NeonMushroomsBlock;
import com.explorationremix.block.TubeWormsBlock;
import com.explorationremix.block.WallBlacklightCapBlock;
import com.explorationremix.block.WallTubeWormsBlock;
import com.explorationremix.registry.ERBlocks;
import com.explorationremix.registry.ERElements;
import com.explorationremix.world.terrain.GardensField;
import com.explorationremix.world.terrain.GardensHollow;
import com.explorationremix.world.terrain.Terrain;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.DripstoneThickness;
import net.minecraftforge.registries.ForgeRegistries;

import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static com.explorationremix.world.terrain.GardensField.*;

/**
 * The Deep Gardens' blocks (round 2, 0.18.10): the vent field's codes ({@link GardensField}) as block states, decided
 * while the noise is filled, so the surface pass leaves them alone (it only dresses the default stone).
 *
 * <p>Taran's picks: the cave walls are plain deepslate (no tuff, 2026-11-19) with black dripstone over much of their
 * surface, the rubble cobbled deepslate; the vents and spires vanilla blackstone ("Vents should be blackstone",
 * 2026-11-19), dithered into the deepslate round each vent's foot; the neon blocks glow in the vent's colour. The seep pools
 * hold Esoterra: Core's crude oil ("mcremix has oil now. Can you use that?"), one block deep ("Knee-deep, one block": rock
 * fills each pool to a block under its surface), as still source blocks that only flow once a block beside them
 * changes; without Esoterra: Core the dips stay dry.
 *
 * <p>0.20.2's plant life (GardensDress.plants) by colour, each piece read from its own column: filament tufts or, with
 * the plant bit, the grass; tall grass's upper half over its lower; a glowworm thread's tip at the bottom of its run;
 * a seep reed one block or the two halves of a tall one; one or two small mushrooms, or three with the bit.
 *
 * <p>0.20.6's tube worms: a clump's thick middle with the bit, its thin edge without; standing on the block under them
 * if that holds them, else on a wall beside them (the first of the four sides that holds them, from a side picked
 * per block), leaning out from it.
 *
 * <p>0.48.2's Blacklight Caps (GardensGroves): the small ones by how many share a block, on the floor or, with the plant
 * bit, on a wall found as the tube worms find theirs; the giants' caps by the way their gills run, which takes the plant
 * bit too, and whether the block is the lower edge. The giant glow caps are made the same way (0.48.3), the way of their
 * gills above their colour ({@link GardensField#GILLS_AT}). Under some Blacklight Caps lies Esoterra: Core's scheelite,
 * which glows in their light, plain deepslate without that mod. A glowworm thread's code with another colour than a
 * thread's holds glowworms.
 */
public final class GardensBlocks {
    private static final BlockState[][] STATES = new BlockState[32][4];
    /** Pointed black dripstone by direction (0 hanging, 1 standing) and thickness. */
    private static final BlockState[][] POINTED = new BlockState[2][DripstoneThickness.values().length];
    private static BlockState deepslate, oil;
    /** 0.20.2's plants: by colour (and the mushrooms by count); the threads and reeds are light blue alone. */
    private static final BlockState[] TUFT = new BlockState[4], GRASS = new BlockState[4], TALL_LOWER = new BlockState[4],
            TALL_UPPER = new BlockState[4];
    /** 0.20.6's tube worms: standing, by thickness (0 a clump's middle, 1 its edge) and colour; on a wall, by the way they lean too. */
    private static final BlockState[][] WORMS = new BlockState[2][4];
    private static final BlockState[][][] WALL_WORMS = new BlockState[4][2][4];
    private static final BlockState[][] SHROOMS = new BlockState[4][3];
    /** 0.48.2's Blacklight Caps by their number, on the floor and by the way they face; the giants' by their gills, inside and at the edge. */
    private static final BlockState[] BLACKLIGHT = new BlockState[3];
    private static final BlockState[][] WALL_BLACKLIGHT = new BlockState[4][3], GIANT = new BlockState[8][2];
    /** The giant glow caps' the same way (0.48.3), by their colour first. */
    private static final BlockState[][][] GLOW = new BlockState[4][8][2];
    /** The glowworms, by their handfuls. */
    private static final BlockState[] LIGHTS = new BlockState[3];
    private static BlockState threadTip, threadBody, reed, reedLower, reedUpper;
    /** Esoterra: Core's ore that glows under the caps, a blue-white (powellite's yellow made the groves busy, 0.48.3). */
    private static final ResourceLocation ORE = new ResourceLocation("esoterra_core", "deepslate_scheelite_ore");
    /** Every block {@link #state} can give, once resolved (world.gen.ColumnQuery's test); empty before. */
    private static volatile List<BlockState> palette = List.of();

    private GardensBlocks() {}

    /** The layer's plain rock (what a column search that keeps no column reads there, world.gen.ColumnQuery). */
    public static BlockState rock() { return deepslate != null ? deepslate : Blocks.DEEPSLATE.defaultBlockState(); }

    /** Looks the blocks up once the registries are ready (with {@link DeepMaterials#resolve}). */
    public static void resolve() {
        deepslate = Blocks.DEEPSLATE.defaultBlockState();
        for (BlockState[] row : STATES) Arrays.fill(row, Blocks.CAVE_AIR.defaultBlockState());
        plain(C_ROCK, deepslate);
        plain(C_SEALROCK, deepslate);
        plain(C_TALUS, Blocks.COBBLED_DEEPSLATE.defaultBlockState());
        BlockState blackstone = Blocks.BLACKSTONE.defaultBlockState();
        plain(C_DEAD, blackstone);
        plain(C_VDEAD, blackstone);
        plain(C_LIVE, blackstone);
        plain(C_VLIVE, blackstone);
        plain(C_VBASE, blackstone);
        plain(C_DRIP, ERBlocks.BLACK_DRIPSTONE.get().defaultBlockState());
        plain(C_SKIN, ERBlocks.BLACK_DRIPSTONE.get().defaultBlockState());
        for (int d = 0; d < 2; d++)
            for (DripstoneThickness th : DripstoneThickness.values())
                POINTED[d][th.ordinal()] = ERBlocks.POINTED_BLACK_DRIPSTONE.get().defaultBlockState()
                        .setValue(PointedDripstoneBlock.TIP_DIRECTION, d == 0 ? Direction.DOWN : Direction.UP)
                        .setValue(PointedDripstoneBlock.THICKNESS, th);
        plain(C_STEM, ERBlocks.PALE_STEM.get().defaultBlockState());
        plain(C_SEEP, ERBlocks.SEEP_CRUST.get().defaultBlockState());
        neon(C_MAT, ERBlocks.GLOW_MAT.get());
        neon(C_CROWN, ERBlocks.VENT_CROWN.get());
        neon(C_TIP, ERBlocks.VENT_BEADS.get());
        neon(C_STREAK, ERBlocks.VENT_BEADS.get());
        neon(C_MATE, ERBlocks.THIN_GLOW_MAT.get());
        for (Neon n : Neon.values()) {
            int o = n.ordinal();
            TUFT[o] = ERBlocks.FILAMENT_TUFT.get().defaultBlockState().setValue(NeonBlock.NEON, n);
            GRASS[o] = ERBlocks.FILAMENT_GRASS.get().defaultBlockState().setValue(NeonBlock.NEON, n);
            BlockState tall = ERBlocks.TALL_FILAMENT_GRASS.get().defaultBlockState().setValue(NeonBlock.NEON, n);
            TALL_LOWER[o] = tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER);
            TALL_UPPER[o] = tall.setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
            for (int th = 0; th < 2; th++) {
                WORMS[th][o] = ERBlocks.TUBE_WORMS.get().defaultBlockState().setValue(NeonBlock.NEON, n).setValue(TubeWormsBlock.OUT, true)
                        .setValue(TubeWormsBlock.SPARSE, th == 1);
                for (int f = 0; f < 4; f++)
                    WALL_WORMS[f][th][o] = ERBlocks.WALL_TUBE_WORMS.get().defaultBlockState().setValue(NeonBlock.NEON, n)
                            .setValue(TubeWormsBlock.OUT, true).setValue(TubeWormsBlock.SPARSE, th == 1)
                            .setValue(WallTubeWormsBlock.FACING, Direction.from2DDataValue(f));
            }
            for (int k = 0; k < 3; k++)
                SHROOMS[o][k] = ERBlocks.NEON_MUSHROOMS.get().defaultBlockState().setValue(NeonBlock.NEON, n).setValue(NeonMushroomsBlock.MUSHROOMS, k + 1);
        }
        for (int k = 0; k < 3; k++) {
            BLACKLIGHT[k] = ERElements.BLACKLIGHT_CAP.get().defaultBlockState().setValue(BlacklightCapBlock.CAPS, k + 1);
            for (int f = 0; f < 4; f++)
                WALL_BLACKLIGHT[f][k] = ERElements.WALL_BLACKLIGHT_CAP.get().defaultBlockState().setValue(WallBlacklightCapBlock.CAPS, k + 1)
                        .setValue(WallBlacklightCapBlock.FACING, Direction.from2DDataValue(f));
            LIGHTS[k] = ERBlocks.GLOWWORMS.get().defaultBlockState().setValue(GlowwormsBlock.WORMS, k + 1);
        }
        for (int k = 0; k < 8; k++)
            for (int e = 0; e < 2; e++) {
                GIANT[k][e] = ERElements.GIANT_BLACKLIGHT_CAP.get().defaultBlockState().setValue(GiantBlacklightCapBlock.GILLS, k)
                        .setValue(GiantBlacklightCapBlock.RIM, e == 1);
                for (Neon n : Neon.values())
                    GLOW[n.ordinal()][k][e] = ERBlocks.GLOW_CAP.get().defaultBlockState().setValue(NeonBlock.NEON, n).setValue(GlowCapBlock.GILLS, k)
                            .setValue(GlowCapBlock.RIM, e == 1);
            }
        Block ore = ForgeRegistries.BLOCKS.getValue(ORE);
        plain(C_ORE, ore != null && ore != Blocks.AIR ? ore.defaultBlockState() : deepslate);
        threadTip = ERBlocks.GLOWWORM_THREADS.get().defaultBlockState();
        threadBody = ERBlocks.GLOWWORM_THREADS_PLANT.get().defaultBlockState();
        reed = ERBlocks.SEEP_REEDS.get().defaultBlockState();
        reedLower = ERBlocks.TALL_SEEP_REEDS.get().defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.LOWER);
        reedUpper = ERBlocks.TALL_SEEP_REEDS.get().defaultBlockState().setValue(DoublePlantBlock.HALF, DoubleBlockHalf.UPPER);
        Block b = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("esoterra_core", "crude_oil"));
        oil = b instanceof LiquidBlock ? b.defaultBlockState() : null;
        if (oil == null) ExplorationRemix.LOGGER.info("Esoterra: Core's crude oil is not installed: the Deep Gardens' seep pools stay dry");
        Set<BlockState> all = new LinkedHashSet<>();
        all.add(deepslate);
        all.add(DeepMaterials.CAVE_AIR);
        if (oil != null) all.add(oil);
        for (BlockState[] row : STATES) all.addAll(Arrays.asList(row));
        for (BlockState[] row : POINTED) all.addAll(Arrays.asList(row));
        for (BlockState[] a : new BlockState[][] {TUFT, GRASS, TALL_LOWER, TALL_UPPER}) all.addAll(Arrays.asList(a));
        for (BlockState[] row : WORMS) all.addAll(Arrays.asList(row));
        for (BlockState[][] side : WALL_WORMS) for (BlockState[] row : side) all.addAll(Arrays.asList(row));
        for (BlockState[] row : SHROOMS) all.addAll(Arrays.asList(row));
        for (BlockState[][] t : new BlockState[][][] {WALL_BLACKLIGHT, GIANT, {BLACKLIGHT, LIGHTS}}) for (BlockState[] row : t) all.addAll(Arrays.asList(row));
        for (BlockState[][] t : GLOW) for (BlockState[] row : t) all.addAll(Arrays.asList(row));
        all.addAll(Arrays.asList(threadTip, threadBody, reed, reedLower, reedUpper));
        all.remove(null);
        palette = List.copyOf(all);
    }

    /** Every block of the layer {@link #state} can give (empty until {@link #resolve}). */
    public static List<BlockState> palette() { return palette; }

    private static void plain(int code, BlockState s) { Arrays.fill(STATES[code], s); }

    private static void neon(int code, Block b) {
        for (Neon n : Neon.values()) STATES[code][n.ordinal()] = b.defaultBlockState().setValue(NeonBlock.NEON, n);
    }

    /**
     * Pointed black dripstone's state from its run in the column, by vanilla's rules: a lone block is a tip, two are a
     * frustum over a tip, longer runs a base, middles, a frustum and a tip; hanging for C_PDOWN, standing for C_PUP.
     * The dressing never lets a hanging tip meet a standing one, so there is no tip_merge.
     */
    private static BlockState pointed(GardensField g, int x, int row, int z, int c, int rows) {
        int step = c == C_PDOWN ? -1 : 1;                       // towards the tip
        int toTip = 0;
        for (int r = row + step; r >= 0 && r < rows && toTip < 2 && (g.packed(x, r, z) & 31) == c; r += step) toTip++;
        int back = row - step;
        boolean more = back >= 0 && back < rows && (g.packed(x, back, z) & 31) == c;
        DripstoneThickness th = toTip == 0 ? DripstoneThickness.TIP
                : (toTip == 1 ? DripstoneThickness.FRUSTUM : (more ? DripstoneThickness.MIDDLE : DripstoneThickness.BASE));
        return POINTED[c == C_PDOWN ? 0 : 1][th.ordinal()];
    }

    /**
     * The way a plant on a wall at row {@code row} of column (x, z) faces: away from the first of the four sides that holds
     * it, from a side picked per block; -1 with none (the dressing leaves none so).
     */
    private static int outward(GardensField g, int x, int row, int z) {
        int first = (int) ((Mth.getSeed(x, row, z) >>> 24) & 3);
        for (int k = 0; k < 4; k++) {
            Direction side = Direction.from2DDataValue((first + k) & 3);
            if (holds(g.packed(x + side.getStepX(), row, z + side.getStepZ()) & 31)) return side.getOpposite().get2DDataValue();
        }
        return -1;
    }

    /** Tube worms at row {@code row} of column (x, z): on the floor if the block under holds them, else on a wall beside them. */
    private static BlockState worms(GardensField g, int x, int row, int z, int colour, boolean middle) {
        int th = middle ? 0 : 1, out = row == 0 || holds(g.packed(x, row - 1, z) & 31) ? -1 : outward(g, x, row, z);
        return out < 0 ? WORMS[th][colour] : WALL_WORMS[out][th][colour];
    }

    /** Whether the block at row r of the column is code c (false outside the layer). */
    private static boolean is(GardensField g, int x, int r, int z, int rows, int c) {
        return r >= 0 && r < rows && (g.packed(x, r, z) & 31) == c;
    }

    /** The block at (x, y, z) of the Deep Gardens. */
    public static BlockState state(Terrain t, int x, int y, int z) {
        GardensField g = t.gardens;
        int row = y - t.shape.bottom(Terrain.GARDENS), rows = t.shape.height(Terrain.GARDENS);
        int p = g.packed(x, row, z), c = p & 31, colour = (p >> 5) & 3;
        boolean bit = (p & PLANT_BIT) != 0;
        switch (c) {
            case C_GRASS:
                return (bit ? GRASS : TUFT)[colour];
            case C_TALLG:
                return (is(g, x, row - 1, z, rows, C_TALLG) ? TALL_UPPER : TALL_LOWER)[colour];
            case C_WORM:
                return worms(g, x, row, z, colour, bit);
            case C_THREAD:
                if (colour != GardensField.SILK) return LIGHTS[colour];
                return is(g, x, row - 1, z, rows, C_THREAD) ? threadBody : threadTip;
            case C_BLCAP: {
                int out = bit ? outward(g, x, row, z) : -1, many = Math.min(2, colour);
                return out < 0 ? BLACKLIGHT[many] : WALL_BLACKLIGHT[out][many];
            }
            case C_BCAP:
                return GIANT[(p >> 5) & 7][is(g, x, row - 1, z, rows, C_BCAP) ? 0 : 1];
            case C_CAP:
                return GLOW[colour][(p >> GILLS_AT) & 7][is(g, x, row - 1, z, rows, C_CAP) ? 0 : 1];
            case C_REED:
                if (is(g, x, row - 1, z, rows, C_REED)) return reedUpper;
                return is(g, x, row + 1, z, rows, C_REED) ? reedLower : reed;
            case C_SHROOM:
                // crowded, three; else one or two by the spot
                return SHROOMS[colour][bit ? 2 : (int) ((Mth.getSeed(x, row, z) >>> 20) & 1L)];
            case C_ROCK:
                // the walls of a Pitchblende Hollow
                return switch (colour) {
                    case GardensHollow.PITCHBLENDE -> ERElements.PITCHBLENDE.get().defaultBlockState();
                    case GardensHollow.GUMMITE -> ERElements.GUMMITE.get().defaultBlockState();
                    case GardensHollow.TUFF -> Blocks.TUFF.defaultBlockState();
                    default -> deepslate;
                };
            case C_OIL:
                if (isWater(p)) return Blocks.WATER.defaultBlockState();
                // knee-deep: only a pool's top block holds oil, rock fills it under that
                if (row + 1 < t.shape.height(Terrain.GARDENS) && (g.packed(x, row + 1, z) & 31) == C_OIL) return deepslate;
                return oil != null ? oil : DeepMaterials.CAVE_AIR;
            case C_PDOWN:
            case C_PUP:
                return pointed(g, x, row, z, c, t.shape.height(Terrain.GARDENS));
            default:
                return STATES[c][(p >> 5) & 3];
        }
    }
}
